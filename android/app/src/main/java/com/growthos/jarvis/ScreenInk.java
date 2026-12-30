package com.growthos.jarvis;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

/**
 * Drawing on screen, like DroidDive's and Freedive's ink: a box with a short label around an element, over any app,
 * without blocking touches; it goes after SHOW_MS. Also the pill shown while live mode or live typing is on (tap it to stop).
 * Accessibility overlays need no extra permission and are never read as part of the app's screen.
 */
final class ScreenInk {
    static final long SHOW_MS = 4000;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static View ink, livePill;
    private static volatile boolean live, typing;
    private static final Runnable expire = ScreenInk::clear;

    private ScreenInk() { }

    /** Draws a box and label around r (screen coordinates). */
    static void show(Rect r, String label) {
        if (r == null || r.isEmpty()) return;
        final Rect box = new Rect(r);
        final String text = label == null ? "" : (label.length() > 40 ? label.substring(0, 40) + "…" : label);
        main.post(() -> {
            clear();
            WhatsAppSender s = WhatsAppSender.service();
            if (s == null) return;
            View v = new InkView(s, box, text);
            WindowManager.LayoutParams lp = ScreenAgent.overlayParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
            try { ScreenAgent.wm(s).addView(v, lp); ink = v; } catch (Exception ex) { ErrorLog.ignored("ScreenInk.show", ex); }
            main.removeCallbacks(expire); // an older box's timer must not take this one away early (guide mode redraws)
            main.postDelayed(expire, SHOW_MS);
        });
    }

    static void clear() {
        View v = ink;
        ink = null;
        WhatsAppSender s = WhatsAppSender.service();
        if (v != null && s != null) try { ScreenAgent.wm(s).removeView(v); } catch (Exception ex) { ErrorLog.ignored("ScreenInk.clear", ex); }
    }

    /** Shows or hides the LIVE pill. */
    static void live(boolean on) {
        live = on;
        pill();
    }

    /** The same for live typing, which comes first when both are on. */
    static void typing(boolean on) {
        typing = on;
        pill();
    }

    private static void pill() {
        main.post(() -> {
            WhatsAppSender s = WhatsAppSender.service();
            View old = livePill;
            livePill = null;
            if (old != null && s != null) try { ScreenAgent.wm(s).removeView(old); } catch (Exception ex) { ErrorLog.ignored("ScreenInk.live", ex); }
            final boolean types = typing;
            if (!types && !live || s == null) return;
            float dp = s.getResources().getDisplayMetrics().density;
            android.text.SpannableString says = new android.text.SpannableString(types ? "● TYPING  ■" : "● LIVE  ■");
            says.setSpan(new android.text.style.ForegroundColorSpan(Look.EMBER), 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            TextView t = Look.strong(s, says, 12, Look.TEXT);
            t.setPadding((int) (12 * dp), (int) (6 * dp), (int) (12 * dp), (int) (6 * dp));
            t.setBackground(Look.floating(s, 16));
            t.setContentDescription(types ? "Jarvis types what you say. Tap to stop." : "Live mode is on. Tap to stop.");
            t.setOnClickListener(v -> { if (types) { VoiceBus.interrupt(); return; } LiveMode.set(false); VoiceBus.speak("Live mode off, Boss."); });
            WindowManager.LayoutParams lp = ScreenAgent.overlayParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, 0);
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.x = (int) (12 * dp);
            lp.y = (int) (40 * dp);
            try { ScreenAgent.wm(s).addView(t, lp); livePill = t; } catch (Exception ex) { ErrorLog.ignored("ScreenInk.live", ex); }
        });
    }

    private static final class InkView extends View {
        private final Rect box;
        private final String text;
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG), words = new Paint(Paint.ANTI_ALIAS_FLAG);

        InkView(Context c, Rect box, String text) {
            super(c);
            this.box = box;
            this.text = text;
            float dp = c.getResources().getDisplayMetrics().density;
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(3 * dp);
            line.setColor(Look.EMBER);
            fill.setColor(Look.S1);
            words.setColor(Look.TEXT);
            words.setTypeface(Look.face(c, R.font.anek_semibold));
            words.setTextSize(14 * dp);
        }

        @Override protected void onDraw(Canvas c) {
            int[] at = new int[2];
            getLocationOnScreen(at);
            Rect r = new Rect(box);
            r.offset(-at[0], -at[1]);
            c.drawRoundRect(r.left, r.top, r.right, r.bottom, 12, 12, line);
            if (text.isEmpty()) return;
            float w = words.measureText(text) + 28, h = words.getTextSize() + 16;
            float x = Math.max(0, Math.min(r.left, getWidth() - w));
            float y = r.top - h - 6 >= 0 ? r.top - h - 6 : Math.min(r.bottom + 6, getHeight() - h);
            c.drawRoundRect(x, y, x + w, y + h, 14, 14, fill);
            c.drawText(text, x + 14, y + h - 10, words);
        }
    }
}
