package com.growthos.jarvis;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * "Set up voice ID": the owner says 6 short phrases so Jarvis learns their voice and ignores other people. Each
 * recording is turned into a voiceprint (numbers) at once and the sound is dropped; nothing is saved but the numbers.
 * Downloads the speaker model first if needed. The always-on listener is paused while this screen records.
 */
public final class OwnerVoiceActivity extends Activity {
    private static final int RATE = 16000;
    private static final String[] PHRASES = {
            "Hey Jarvis", "Hey Jarvis", "Hey Jarvis",
            "Hey Jarvis, what's the weather today?",
            "Open WhatsApp and read my new messages.",
            "Call my brother and remind me at seven.",
    };
    private static final int TEXT = 0xffe6f7ff, MUTED = 0xff8aa4b4, ACCENT = 0xff00e5ff, GOOD = 0xff4ade80, BAD = 0xfff87171, BG = 0xff02070d;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView step, big, info;
    private Button startButton;
    private volatile boolean cancelled;
    private boolean wasListening;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundColor(BG);
        int p = dp(20);
        l.setPadding(p, p, p, p);
        TextView title = text("Voice ID: only my voice", 24, TEXT); title.setTypeface(Typeface.DEFAULT_BOLD); l.addView(title);
        l.addView(text("You will say " + PHRASES.length + " short phrases (about 1 minute). Jarvis then answers \"Hey Jarvis\" only "
                + "when it sounds like you, and in conversation mode it ignores other people talking. "
                + "Recordings are not saved; only numbers that describe your voice stay on this phone.", 14, MUTED));
        step = text("", 15, ACCENT); step.setPadding(0, dp(16), 0, 0); l.addView(step);
        big = text("", 28, TEXT); big.setGravity(Gravity.CENTER); big.setTypeface(Typeface.DEFAULT_BOLD); big.setPadding(0, dp(24), 0, dp(24)); l.addView(big);
        info = text("Speak in your normal voice, holding the phone as you usually do. A quiet room gives the best result.", 14, MUTED); l.addView(info);
        startButton = new Button(this); startButton.setAllCaps(false);
        startButton.setOnClickListener(v -> start());
        l.addView(startButton);
        setContentView(l);
        showReady();
    }

    private void showReady() {
        if (OwnerVoice.installed(this)) { startButton.setText("Start"); startButton.setEnabled(true); return; }
        startButton.setText(OwnerVoice.downloading() ? "Downloading…" : "Download voice ID model (" + (OwnerVoice.MODEL_BYTES / 1_000_000) + " MB) and start");
        startButton.setEnabled(!OwnerVoice.downloading());
    }

    private void start() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1); return; }
        startButton.setEnabled(false);
        if (!OwnerVoice.installed(this)) {
            show("Downloading the voice ID model", "0%", "One time only. Use Wi-Fi if you can.");
            OwnerVoice.download(this, err -> ui.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (err != null) { fail(err); return; }
                record();
            }));
            pollDownload();
            return;
        }
        record();
    }

    private void pollDownload() {
        ui.postDelayed(() -> {
            if (isFinishing() || isDestroyed() || !OwnerVoice.downloading()) return;
            big.setText(OwnerVoice.progress + "%");
            pollDownload();
        }, 500);
    }

    private void record() {
        cancelled = false;
        // Free the microphone: pause the always-on listener while recording.
        wasListening = WakeWordService.running;
        if (wasListening) stopService(new android.content.Intent(this, WakeWordService.class));
        new Thread(this::run, "jarvis-owner-voice").start();
    }

    private void run() {
        try {
            Thread.sleep(500);
            List<float[]> prints = new ArrayList<>();
            int i = 0, tries = 0;
            while (i < PHRASES.length && !cancelled) {
                String label = "Phrase " + (i + 1) + " of " + PHRASES.length;
                show(label, "Get ready…", "");
                int ms = PHRASES[i].length() > 12 ? 4500 : 3000;
                short[] audio = record(ms, 600, "Say: \"" + PHRASES[i] + "\"");
                float[] e = OwnerVoice.voiceprint(this, audio, audio.length);
                if (e != null) { prints.add(e); i++; tries = 0; }
                else if (++tries >= 3) { fail("I couldn't hear enough of your voice. Check the microphone and try again."); return; }
                else show(label, "Again, a bit louder", "I didn't hear enough speech.");
                Thread.sleep(400);
            }
            if (cancelled) return;
            show("Learning your voice…", "", "");
            float[] self = SpeakerCheck.selfScores(prints);
            float worst = 1f;
            for (float s : self) worst = Math.min(worst, s);
            OwnerVoice.save(this, prints);
            SpeakerCheck.Profile prof = new SpeakerCheck.Profile(prints, OwnerVoice.level(this));
            final float w = worst, need = prof.threshold;
            ui.post(() -> {
                step.setText("Done");
                big.setText("Voice ID is on");
                big.setTextColor(GOOD);
                info.setText(String.format(Locale.US, "Your phrases matched each other at %.2f or better; Jarvis needs %.2f. ", w, need)
                        + (w < 0.45f ? "That is a bit low (noise or different voices while recording?). If Jarvis ignores you, set it up again in a quiet room or choose Relaxed. "
                        : "Say \"Hey Jarvis\" now to try it. ")
                        + "You can change how strict it is, or turn it off, in Jarvis setup under Hey Jarvis and your voice.");
                startButton.setText("Set up again");
                startButton.setEnabled(true);
                finishRecording();
            });
        } catch (Throwable t) {
            fail("Voice ID setup failed: " + t.getClass().getSimpleName());
        }
    }

    /** Records {@code ms} of audio; after {@code promptAfterMs} shows the prompt. Audio stays in memory. */
    private short[] record(int ms, int promptAfterMs, String prompt) throws Exception {
        int total = RATE * ms / 1000;
        short[] out = new short[total];
        int min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        // The same microphone setting the always-on listener uses, so the voiceprints match what it hears later.
        AudioRecord rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, 8192));
        if (rec.getState() != AudioRecord.STATE_INITIALIZED) { rec.release(); throw new IllegalStateException("microphone busy"); }
        try {
            rec.startRecording();
            int got = 0, promptAt = RATE * promptAfterMs / 1000;
            boolean prompted = false;
            while (got < total && !cancelled) {
                int n = rec.read(out, got, Math.min(1600, total - got), AudioRecord.READ_BLOCKING);
                if (n < 0) throw new IllegalStateException("microphone error " + n);
                got += n;
                if (!prompted && got >= promptAt) { prompted = true; ui.post(() -> { big.setText(prompt); big.setTextColor(GOOD); }); }
            }
        } finally { try { rec.stop(); } catch (Exception ex) { ErrorLog.ignored("OwnerVoiceActivity.record", ex); } rec.release(); }
        ui.post(() -> big.setTextColor(TEXT));
        return out;
    }

    private void show(String s, String b, String i) { ui.post(() -> { step.setText(s); big.setText(b); info.setText(i); }); }

    private void fail(String why) {
        ui.post(() -> {
            step.setText("Not finished"); big.setText(""); big.setTextColor(BAD); info.setText(why);
            startButton.setText("Try again"); startButton.setEnabled(true);
            finishRecording();
        });
    }

    private void finishRecording() {
        if (wasListening || WakeWordService.isEnabled(this)) WakeWordService.start(this, null);
        wasListening = false;
    }

    @Override protected void onDestroy() {
        cancelled = true;
        if (wasListening) finishRecording();
        super.onDestroy();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView text(String s, int sp, int color) { TextView t = new TextView(this); t.setText(s); t.setTextSize(sp); t.setTextColor(color); return t; }
}
