package com.growthos.jarvis;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.text.InputType;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * "Hearing test" in Jarvis setup: the owner records everyday commands once, then Jarvis replays them to the speech
 * engines and shows how many it understood ("12 of 15 understood"), with expected words, heard words, engine and
 * seconds per line. Without recordings the phone's text-to-speech voice is used ("synthetic voice").
 *
 * While it runs, "Hey Jarvis" listening is stopped so the microphone is free (as voice training does) and started
 * again after. Nothing is run: the heard words are only read, never acted on.
 *
 * adb: am start -n com.growthos.jarvis/.AssistantSetupActivity --es hearing_test run|synthetic [--ez hearing_noise true]
 * runs it without taps and logs one line "JARVIS_HEARING passed=X total=Y mode=..." (scripts/hearing-test.sh).
 */
final class HearingTest {
    static final String EXTRA = "hearing_test", EXTRA_NOISE = "hearing_noise", TAG = "JarvisHearing", KEY_LAST = "hearing_last";
    private static final int TEXT = 0xffe6f7ff, MUTED = 0xff8aa4b4, GOOD = 0xff4ade80, BAD = 0xfffbbf24, BG = 0xff02070d;
    private static volatile boolean busy;

    private final Activity a;
    private LinearLayout lineBox;
    private TextView status, results;
    private EditText listBox;
    private CheckBox noiseBox;
    private volatile boolean cancelled;

    HearingTest(Activity a) { this.a = a; }

    /** The last result for the setup screen, or null. */
    static String last(Context c) { return WakeWordService.prefs(c).getString(KEY_LAST, null); }

    /** Handles --es hearing_test run|synthetic once (the extra is removed so a screen rotation doesn't run it again). */
    static void fromIntent(Activity a, Intent i) {
        String m = i == null ? null : i.getStringExtra(EXTRA);
        if (m == null) return;
        i.removeExtra(EXTRA);
        // Only test builds (the APK the phone tests install) run it from outside; the release app ignores the extra.
        if ((a.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0) return;
        HearingTest t = new HearingTest(a);
        t.show();
        t.run("synthetic".equals(m), i.getBooleanExtra(EXTRA_NOISE, false));
    }

    void show() {
        ScrollView scroll = new ScrollView(a);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        box.setPadding(p, p, p, p);
        box.setBackgroundColor(BG);
        scroll.addView(box);
        box.addView(text("Record each command once in your normal voice, then run the test. Jarvis plays them to the speech engine and counts what it understood. "
                + "Recordings stay on this phone in Jarvis's private storage and are never uploaded. Nothing is run: no call, alarm or message.", 13, MUTED));
        box.addView(text("Commands (one per line, edit and save)", 15, TEXT));
        listBox = new EditText(a);
        listBox.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        listBox.setTextColor(TEXT);
        listBox.setText(String.join("\n", HearingRecorder.commands(a)));
        box.addView(listBox);
        box.addView(button("Save list", v -> saveList()));
        lineBox = new LinearLayout(a);
        lineBox.setOrientation(LinearLayout.VERTICAL);
        box.addView(lineBox);
        status = text("", 14, TEXT);
        box.addView(button("Run the test", v -> run(false, false)));
        noiseBox = new CheckBox(a);
        noiseBox.setText("Add background noise to the computer voice");
        noiseBox.setTextColor(MUTED);
        box.addView(button("Run with a computer voice (synthetic)", v -> run(true, noiseBox.isChecked())));
        box.addView(noiseBox);
        box.addView(button("Delete my recordings", v -> new AlertDialog.Builder(a).setMessage("Delete all your hearing test recordings from this phone?")
                .setPositiveButton("Delete", (d, w) -> { int n = HearingRecorder.deleteAll(a); status.setText(n + " recording(s) deleted."); lines(); })
                .setNegativeButton("Cancel", null).show()));
        box.addView(status);
        results = text(last(a) == null ? "" : "Last result:\n" + last(a), 13, TEXT);
        results.setTextIsSelectable(true);
        box.addView(results);
        lines();
        new AlertDialog.Builder(a).setTitle("Hearing test").setView(scroll).setNegativeButton("Close", null)
                .setOnDismissListener(d -> cancelled = true).show();
    }

    private void saveList() {
        try {
            HearingRecorder.saveCommands(a, HearingScore.lines(listBox.getText().toString()));
            listBox.setText(String.join("\n", HearingRecorder.commands(a)));
            status.setText("List saved. A line whose words changed needs a new recording.");
        } catch (java.io.IOException e) { status.setText("Could not save the list: " + e.getMessage()); }
        lines();
    }

    /** One row per command: its words, whether it is recorded, and a Record button. */
    private void lines() {
        lineBox.removeAllViews();
        List<String> l = HearingRecorder.commands(a);
        for (int i = 0; i < l.size(); i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView t = text((i + 1) + ". " + l.get(i) + (HearingRecorder.has(a, i) ? "  ✓ recorded" : "  · not recorded"), 13, HearingRecorder.has(a, i) ? GOOD : MUTED);
            row.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(button("Record", v -> record(idx, l.get(idx))));
            lineBox.addView(row);
        }
    }

    private void record(int idx, String words) {
        if (busy) { status.setText("Please wait, the test is still busy."); return; }
        busy = true;
        status.setText("Getting the microphone…");
        new Thread(() -> {
            boolean wasOn = pauseWake();
            try {
                double s = HearingRecorder.recordLine(a, idx, () -> ui(() -> status.setText("Say now: \"" + words + "\"")), () -> cancelled);
                ui(() -> status.setText(s > 0 ? String.format(Locale.ROOT, "Saved line %d (%.1f s).", idx + 1, s) : "I didn't hear anything. Try again a bit louder."));
            } catch (Exception e) {
                ErrorLog.ignored("HearingTest.record", e);
                ui(() -> status.setText("Could not record: " + e.getMessage()));
            } finally { resumeWake(wasOn); busy = false; ui(this::lines); }
        }, "jarvis-hearing-record").start();
    }

    /** Stops "Hey Jarvis" listening so the microphone is free; true when it was on. */
    private boolean pauseWake() {
        boolean wasOn = WakeWordService.running;
        if (wasOn) {
            a.stopService(new Intent(a, WakeWordService.class));
            try { Thread.sleep(700); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        return wasOn;
    }

    private void resumeWake(boolean wasOn) { if (wasOn || WakeWordService.isEnabled(a)) WakeWordService.start(a, null); }

    /** Runs the test on its own thread. Always ends with exactly one JARVIS_HEARING log line. */
    void run(boolean synthetic, boolean noise) {
        if (busy) { if (status != null) status.setText("The test is already running."); return; }
        busy = true;
        cancelled = false;
        ui(() -> { status.setText("Starting… please keep the phone quiet."); results.setText(""); });
        new Thread(() -> runNow(synthetic, noise), "jarvis-hearing").start();
    }

    private void runNow(boolean synthetic, boolean noise) {
        boolean wasOn = pauseWake();
        String mode = "none", extra = "";
        int passed = 0, total = 0;
        StringBuilder out = new StringBuilder();
        try {
            List<String> lines = HearingRecorder.commands(a);
            boolean recorded = !synthetic && HearingRecorder.count(a) > 0;
            mode = recorded ? "recorded" : noise ? "synthetic_noise10" : "synthetic";
            List<short[]> clips = new ArrayList<>();
            if (recorded) {
                for (int i = 0; i < lines.size(); i++) {
                    short[] c = null;
                    if (HearingRecorder.has(a, i)) {
                        try { c = HearingWav.to16k(HearingWav.read(HearingRecorder.file(a, i))); } catch (java.io.IOException e) { ErrorLog.ignored("HearingTest.runNow", e); }
                    }
                    clips.add(c);
                }
            } else {
                ui(() -> status.setText("Making the computer voice…"));
                clips = HearingSynth.clips(a, lines, noise);
            }
            List<String> engines = HearingReplay.engines(a);
            if (engines.isEmpty()) out.append("No speech engine on this phone.\n");
            String label = recorded ? "your recordings" : "synthetic voice" + (noise ? " with background noise (about 10 dB)" : "");
            out.append("Tested with ").append(label).append('\n');
            StringBuilder others = new StringBuilder();
            for (int e = 0; e < engines.size() && !cancelled; e++) {
                String engine = engines.get(e);
                int ok = 0, n = 0;
                StringBuilder rows = new StringBuilder();
                for (int i = 0; i < lines.size() && !cancelled; i++) {
                    if (clips.get(i) == null) { rows.append("· ").append(lines.get(i)).append(": ").append(recorded ? "not recorded" : "voice failed").append('\n'); continue; }
                    final String step = (e + 1) + "/" + engines.size() + " · line " + (i + 1) + " of " + lines.size();
                    ui(() -> status.setText("Testing " + step + "…"));
                    HearingReplay.Heard h = HearingReplay.hear(a, engine, clips.get(i));
                    HearingScore.Verdict v = HearingScore.score(lines.get(i), h.text);
                    n++;
                    if (v.pass) ok++;
                    rows.append(v.pass ? "✓ " : "✗ ").append(lines.get(i)).append('\n')
                            .append("   heard: \"").append(h.text).append("\"").append(h.error == null ? "" : " (" + h.error + ")")
                            .append(String.format(Locale.ROOT, " · %.1f s", h.seconds)).append(v.pass ? "" : " · " + v.why).append('\n');
                }
                out.append('\n').append(engine).append(recorded ? "" : " · synthetic voice").append(": ").append(HearingScore.summary(ok, n)).append('\n').append(rows);
                if (e == 0) { passed = ok; total = n; extra = " engine=" + HearingReplay.shortName(engine); }
                else others.append(others.length() == 0 ? " others=" : ",").append(HearingReplay.shortName(engine)).append(':').append(ok).append('/').append(n);
            }
            extra += others;
            if (cancelled) out.append("\nStopped before the end.\n");
        } catch (Throwable t) {
            ErrorLog.ignored("HearingTest.runNow", t);
            out.append("\nThe test stopped: ").append(t.getClass().getSimpleName()).append(t.getMessage() == null ? "" : " " + t.getMessage()).append('\n');
            extra += " error=" + t.getClass().getSimpleName();
        } finally {
            resumeWake(wasOn);
            busy = false;
            String line = HearingScore.logLine(passed, total, mode, extra);
            Log.i(TAG, line);
            String head = HearingScore.summary(passed, total) + " (" + mode + ")";
            String text = head + "\n" + out;
            WakeWordService.prefs(a).edit().putString(KEY_LAST, text.length() > 4000 ? text.substring(0, 4000) : text).apply();
            ui(() -> { status.setText(head); results.setText(out.toString()); });
        }
    }

    private void ui(Runnable r) { a.runOnUiThread(() -> { if (status != null) r.run(); }); }

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setPadding(0, dp(4), 0, dp(4));
        if (sp >= 15) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private Button button(String label, View.OnClickListener l) {
        Button b = new Button(a);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    private int dp(int v) { return Math.round(v * a.getResources().getDisplayMetrics().density); }
}
