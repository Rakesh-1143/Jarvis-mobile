package com.growthos.jarvis;

import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Handing one step to the owner, like Skyfall's hand_to_user: a password, an OTP, a PIN, a captcha or a sign-in, which
 * Jarvis never types. Jarvis says what to do and the job waits, up to WAIT_MS. It goes on when the owner taps the green
 * Continue button or says "Hey Jarvis, done" (or "carry on"); "Hey Jarvis, stop", the ✕ or two Volume Down presses end it.
 * Jarvis never reads what the owner typed: after Continue it only looks at the screen again.
 */
final class HandOff {
    private HandOff() { }

    static final long WAIT_MS = 3 * 60_000L;
    static final String PASSWORD = "That is a password box. Please type the password yourself";
    static final String CODE = "I don't type codes, PINs or card numbers. Please type that part yourself";

    private static final Pattern FINISHED = Pattern.compile("^(?:i am |i'm |im |ok |okay |all )?(?:done|finished|completed|did it|typed it|entered it|i did it|i typed it|i entered it"
            + "|ho gaya|ho gya|hogaya|kar diya|kar liya|daal diya|dal diya|aayipoyindi|ayipoyindi|mugiyitu|aaytu)(?: now| boss| jarvis| please)*$");

    /** "done", "I'm done", "finished", "ho gaya": the owner finished the step handed to them. */
    static boolean finished(String heard) { return FINISHED.matcher(AgentRules.clean(heard)).matches(); }

    /** What Jarvis says when it hands a step over: what to do (from the AI, or a default), then how to go on. */
    static String speech(String what) {
        String w = what == null ? "" : what.replaceAll("\\s+", " ").trim();
        if (w.length() > 200) w = w.substring(0, 200).trim();
        w = w.replaceAll("[.!?,;:\\s]+$", "");
        if (w.isEmpty()) w = "Please do this step yourself";
        if (!w.toLowerCase(Locale.ROOT).startsWith("boss")) w = "Boss, " + w;
        return w + ". When you're done, tap Continue, or say Hey Jarvis, done.";
    }

    // ---------- the Continue button ----------

    private static Handler main;
    private static View pill;
    private static final Runnable expire = HandOff::hide;

    private static Handler main() {
        if (main == null) main = new Handler(Looper.getMainLooper());
        return main;
    }

    static boolean showing() { return pill != null; }

    /** Shows "▶ Continue" (runs go) with a small "✕" (runs cancel), at the left edge where the Stop button was. */
    static void show(Runnable go, Runnable cancel) {
        main().post(() -> {
            hide();
            WhatsAppSender s = WhatsAppSender.service();
            if (s == null) return;
            float dp = s.getResources().getDisplayMetrics().density;
            android.widget.LinearLayout row = new android.widget.LinearLayout(s);
            row.addView(button(s, "▶ Continue KALKI", 0xE62E7D32, dp, () -> { hide(); go.run(); }));
            row.addView(button(s, "✕", 0xE6616161, dp, () -> { hide(); cancel.run(); }));
            WindowManager.LayoutParams lp = ScreenAgent.overlayParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, 0);
            lp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
            lp.x = (int) (4 * dp);
            try { ScreenAgent.wm(s).addView(row, lp); pill = row; } catch (Exception ex) { ErrorLog.ignored("HandOff.show", ex); }
            main().postDelayed(expire, WAIT_MS);
        });
    }

    private static TextView button(WhatsAppSender s, String label, int color, float dp, Runnable tap) {
        TextView t = new TextView(s);
        t.setText(label);
        t.setTextColor(0xFFFFFFFF);
        t.setTextSize(14);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setPadding((int) (12 * dp), (int) (9 * dp), (int) (12 * dp), (int) (9 * dp));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(20 * dp);
        t.setBackground(bg);
        t.setContentDescription(label.replace("▶ ", "").replace("✕", "Stop"));
        t.setOnClickListener(v -> tap.run());
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = (int) (6 * dp);
        t.setLayoutParams(lp);
        return t;
    }

    /** Takes the Continue button away (the job was resumed, stopped, replaced or timed out). */
    static void hide() {
        Handler h = main;
        if (h != null) h.removeCallbacks(expire);
        View v = pill;
        pill = null;
        WhatsAppSender s = WhatsAppSender.service();
        if (v != null && s != null) try { ScreenAgent.wm(s).removeView(v); } catch (Exception ex) { ErrorLog.ignored("HandOff.hide", ex); }
    }
}
