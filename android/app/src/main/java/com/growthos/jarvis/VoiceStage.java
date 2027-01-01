package com.growthos.jarvis;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * The screen the voice lessons share ("Train my voice", "Voice ID", "Copy my voice"): what to say in large words, the wave that turns red
 * and moves with the voice while the microphone is on, a blade for each phrase that is done, and Start at the bottom.
 */
final class VoiceStage {
    final TextView step, big, info;
    final Button start;
    private final WaveView wave, done;
    private final int phrases;

    /** extra = a field above the stage, or null. */
    VoiceStage(Activity a, String title, String intro, View extra, String ready, String tip, int phrases, Runnable begin) {
        this.phrases = phrases;
        LinearLayout page = Look.page(a, title), all = Look.column(a);
        all.setPadding(Look.dp(a, 16), Look.dp(a, 4), Look.dp(a, 16), Look.dp(a, 16));
        TextView what = Look.text(a, intro, 15, Look.MUTED);
        what.setPadding(Look.dp(a, 4), 0, Look.dp(a, 4), 0);
        all.addView(what);
        if (extra != null) all.addView(extra, Look.wide(Look.dp(a, 18)));
        LinearLayout stage = Look.card(a);
        stage.setGravity(Gravity.CENTER_HORIZONTAL);
        stage.setPadding(Look.dp(a, 20), Look.dp(a, 22), Look.dp(a, 20), Look.dp(a, 22));
        done = WaveView.meter(a, phrases, 0);
        stage.addView(done, new LinearLayout.LayoutParams(Look.dp(a, 14 * phrases), Look.dp(a, 16)));
        step = centred(Look.strong(a, "", 14, Look.MUTED));
        stage.addView(step, Look.wide(Look.dp(a, 10)));
        big = centred(Look.heading(a, ready, 26));
        big.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        stage.addView(big, Look.wide(Look.dp(a, 18)));
        wave = new WaveView(a);
        LinearLayout.LayoutParams lp = Look.wide(Look.dp(a, 22));
        lp.height = Look.dp(a, 84);
        stage.addView(wave, lp);
        info = centred(Look.text(a, tip, 14, Look.MUTED));
        stage.addView(info, Look.wide(Look.dp(a, 18)));
        all.addView(stage, Look.wide(Look.dp(a, 18)));
        ScrollView scroll = new ScrollView(a);
        scroll.addView(all);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        start = Look.main(Look.button(a, "Start", v -> begin.run()));
        LinearLayout.LayoutParams at = Look.wide(0);
        at.setMargins(Look.dp(a, 12), Look.dp(a, 4), Look.dp(a, 12), Look.dp(a, 12));
        page.addView(start, at);
        a.setContentView(page);
    }

    /** In the middle, its lines about as long as each other. */
    private static TextView centred(TextView t) {
        t.setGravity(Gravity.CENTER);
        t.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_BALANCED);
        return t;
    }

    void show(String s, String b, String i) {
        step.setText(s);
        big.setText(b);
        big.setTextColor(Look.TEXT);
        info.setText(i);
    }

    /** The microphone is on, and this is to be said now. */
    void listening(String words) {
        if (words != null) big.setText(words);
        wave.alive(true);
    }

    void quiet() { wave.alive(false); }

    /** So many phrases are learned. */
    void learned(int n) { part(phrases, n); }

    /** So much of something else is done. */
    void part(int of, int n) { done.progress(of, n); }

    /** How loud it is now. Any thread. */
    void loud(float level) { wave.level(level); }
}
