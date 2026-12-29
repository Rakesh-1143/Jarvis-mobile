package com.growthos.jarvis;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.LeadingMarginSpan;
import android.text.style.ReplacementSpan;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * The conversation with Jarvis, live at the bottom of the screen over any app: the owner's words while they speak,
 * "Thinking…", then the sentence Jarvis is saying, word by word. Touches pass through it. It needs Jarvis control (an
 * accessibility overlay needs no other permission) and never shows on the lock screen, over a money app, or in a
 * screenshot Jarvis takes. {@link CaptionWords} decides what it says. Main thread, except where noted.
 */
final class LiveCaption implements VoiceBus.Listener {
    static final String KEY_ON = "live_caption_on";
    /** A command done at once says its answer sooner than this: no flash of "Thinking…" before it. */
    private static final int THINKING_AFTER_MS = 350;
    /** How often it looks whether a money app came on the screen. */
    private static final int LOOK_MS = 2000;
    /** A screenshot is made within this time: nothing is drawn meanwhile. */
    private static final int SHOT_MS = 1200, GONE_MS = 60;

    private static final LiveCaption ONE = new LiveCaption();

    private final Handler main = new Handler(Looper.getMainLooper());
    private final CaptionWords now = new CaptionWords();
    private final Runnable leave = this::hide, think = () -> { now.thinking(); show(); };
    private volatile FrameLayout box;
    private TextView text;
    private long lookedAt = -LOOK_MS;
    private volatile long notBefore;
    private boolean offLimits, looking;

    private LiveCaption() { }

    static boolean on(Context c) { return WakeWordService.prefs(c).getBoolean(KEY_ON, true); }

    static void setOn(Context c, boolean on) {
        WakeWordService.prefs(c).edit().putBoolean(KEY_ON, on).apply();
        if (!on) ONE.run(ONE::hide);
    }

    static void start() { VoiceBus.addListener(ONE); }

    static void stop() {
        VoiceBus.removeListener(ONE);
        ONE.run(ONE::hide);
    }

    /** The words on the screen now, or null (phone tests ask). */
    static String showing() { return ONE.box == null ? null : ONE.now.line(); }

    /** Runs a screenshot without the caption in it. Any thread; at once when it isn't showing. */
    static void outOf(Runnable shot) {
        ONE.notBefore = SystemClock.elapsedRealtime() + SHOT_MS;
        if (ONE.box == null) { shot.run(); return; }
        ONE.run(() -> { ONE.hide(); ONE.main.postDelayed(shot, GONE_MS); });
    }

    // ---- What happens in a conversation (any thread) ----

    @Override public void onPartial(String words) {
        if (LiveTyping.on()) return; // they are in the box already
        run(() -> { main.removeCallbacks(think); now.heard(words); show(); });
    }

    @Override public void onHeard(String words) { onPartial(words); }

    @Override public void onSaying(String sentence, int saidTo) { run(() -> { main.removeCallbacks(think); now.saying(sentence, saidTo); show(); }); }

    @Override public void onState(String state) {
        run(() -> {
            if (!"Speaking".equals(state)) main.removeCallbacks(think); // "Speaking" comes before the first word is out
            switch (state) {
                case "Listening": now.listening(); break;
                case "Thinking": main.postDelayed(think, THINKING_AFTER_MS); return;
                case "Ready": case "Waiting": now.waiting(); break;
                default: return;
            }
            show();
        });
    }

    private void run(Runnable r) { if (Looper.myLooper() == main.getLooper()) r.run(); else main.post(r); }

    // ---- Drawing ----

    private void show() {
        WhatsAppSender s = WhatsAppSender.service();
        WakeWordService w = WakeWordService.running();
        main.removeCallbacks(leave);
        if (s == null || w == null || now.who() == CaptionWords.Who.NOBODY || !on(w) || w.phoneLocked() || PageVoice.showing() || Eyes.open() || SystemClock.elapsedRealtime() < notBefore) { hide(); return; }
        if (SystemClock.elapsedRealtime() - lookedAt > LOOK_MS) {
            look(s);
            if (box == null) return; // the look draws it
        }
        draw(s);
    }

    /** Looks for a money app on the screen in the background (it reads the windows), then draws what is newest by then. */
    private void look(WhatsAppSender s) {
        if (looking) return;
        looking = true;
        ShotWork.executor().execute(() -> {
            boolean off = true;
            try { off = ScreenGestures.offLimitsOnScreen(s); } catch (RuntimeException e) { ErrorLog.ignored("LiveCaption.look", e); }
            final boolean found = off;
            main.post(() -> { looking = false; offLimits = found; lookedAt = SystemClock.elapsedRealtime(); show(); });
        });
    }

    private void draw(WhatsAppSender s) {
        if (offLimits) { hide(); return; }
        if (box == null && !add(s)) return;
        text.setText(words());
        main.postDelayed(leave, now.keepMs());
    }

    private CharSequence words() {
        String line = now.line();
        CaptionWords.Who who = now.who();
        // Red while the microphone is open, silver while Jarvis speaks.
        int blade = who == CaptionWords.Who.JARVIS ? 0xffffffff : who == CaptionWords.Who.THINKING ? Look.AMBER : Look.EMBER;
        SpannableStringBuilder b = new SpannableStringBuilder("|  ").append(line);
        b.setSpan(new Blade(blade), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        // The lines start under the words, not under the blade.
        int in = (int) text.getPaint().measureText(b, 0, b.length() - line.length()), second = b.toString().indexOf('\n') + 1;
        b.setSpan(new LeadingMarginSpan.Standard(0, in), 0, second == 0 ? b.length() : second, Spanned.SPAN_INCLUSIVE_INCLUSIVE);
        if (second > 0) b.setSpan(new LeadingMarginSpan.Standard(in), second, b.length(), Spanned.SPAN_INCLUSIVE_INCLUSIVE);
        int from = b.length() - line.length();
        if (who == CaptionWords.Who.THINKING) color(b, b.length() - CaptionWords.THINKING.length(), b.length(), Look.AMBER);
        else color(b, from + now.saidOfLine(), b.length(), Look.MUTED);
        return b;
    }

    private static void color(SpannableStringBuilder b, int from, int to, int color) {
        if (from < to) b.setSpan(new ForegroundColorSpan(color), from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    /** A blade of the logo's K before the first word: whose turn it is. */
    private static final class Blade extends ReplacementSpan {
        private final int color;

        Blade(int color) { this.color = color; }

        @Override public int getSize(Paint p, CharSequence t, int from, int to, Paint.FontMetricsInt m) { return Math.round(p.getTextSize() * .28f); }

        @Override public void draw(Canvas c, CharSequence t, int from, int to, float x, int top, int y, int bottom, Paint p) {
            float w = p.getTextSize() * .26f, rise = w * .4f, high = y - p.getTextSize() * .74f, low = y + p.getTextSize() * .06f;
            Path b = new Path();
            b.moveTo(x, high + rise);
            b.lineTo(x + w, high);
            b.lineTo(x + w, low - rise);
            b.lineTo(x, low);
            b.close();
            int was = p.getColor();
            p.setColor(color);
            c.drawPath(b, p);
            p.setColor(was);
        }
    }

    private boolean add(WhatsAppSender s) {
        android.util.DisplayMetrics m = s.getResources().getDisplayMetrics();
        float dp = m.density;
        TextView t = Look.text(s, "", 17, Look.TEXT);
        t.setMaxLines(6);
        t.setPadding((int) (18 * dp), (int) (12 * dp), (int) (20 * dp), (int) (13 * dp));
        t.setBackground(Look.floating(s, 24));
        FrameLayout f = new FrameLayout(s);
        f.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS); // it only repeats what is heard; screen jobs must not read it
        f.addView(t, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
        // One width all the time, so the window isn't laid out again with each word.
        int width = (int) Math.min(m.widthPixels - 24 * dp, 480 * dp);
        WindowManager.LayoutParams lp = ScreenAgent.overlayParams(width, WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        // Above the buttons at the bottom and a chat's message box.
        lp.y = (int) ((s.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE ? 24 : 112) * dp);
        try { ScreenAgent.wm(s).addView(f, lp); }
        catch (Exception e) { ErrorLog.ignored("LiveCaption.add", e); return false; }
        box = f;
        text = t;
        return true;
    }

    private void hide() {
        main.removeCallbacks(leave);
        View v = box;
        box = null;
        text = null;
        WhatsAppSender s = WhatsAppSender.service();
        if (v != null && s != null) try { ScreenAgent.wm(s).removeViewImmediate(v); } catch (Exception e) { ErrorLog.ignored("LiveCaption.hide", e); }
    }
}
