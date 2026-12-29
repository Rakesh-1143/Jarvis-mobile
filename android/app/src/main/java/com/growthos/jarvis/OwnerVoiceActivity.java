package com.growthos.jarvis;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * "Set up voice ID": the owner says 6 short phrases so Jarvis learns their voice and ignores other people. Each
 * recording is turned into a voiceprint (numbers) at once and the sound is dropped; nothing is saved but the numbers.
 * Downloads the speaker model first if needed. The always-on listener is paused while this screen records.
 */
public final class OwnerVoiceActivity extends Activity {
    private static final String[] PHRASES = {
            "Hey Jarvis", "Hey Jarvis", "Hey Jarvis",
            "Hey Jarvis, what's the weather today?",
            "Open WhatsApp and read my new messages.",
            "Call my brother and remind me at seven.",
    };

    private final Handler ui = new Handler(Looper.getMainLooper());
    private VoiceStage stage;
    private volatile boolean cancelled;
    private boolean wasListening;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        stage = new VoiceStage(this, "Voice ID: only my voice", "You will say " + PHRASES.length + " short phrases (about 1 minute). Jarvis then answers \"Hey Jarvis\" only "
                + "when it sounds like you, and in conversation mode it ignores other people talking. "
                + "Recordings are not saved; only numbers that describe your voice stay on this phone.", null,
                "Ready when you are", "Speak in your normal voice, holding the phone as you usually do. A quiet room gives the best result.", PHRASES.length, this::start);
        showReady();
    }

    private void showReady() {
        if (OwnerVoice.installed(this)) { stage.start.setText("Start"); stage.start.setEnabled(true); return; }
        stage.start.setText(OwnerVoice.downloading() ? "Downloading…" : "Download voice ID model (" + (OwnerVoice.MODEL_BYTES / 1_000_000) + " MB) and start");
        stage.start.setEnabled(!OwnerVoice.downloading());
    }

    private void start() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1); return; }
        stage.start.setEnabled(false);
        stage.learned(0);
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
            stage.big.setText(OwnerVoice.progress + "%");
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
                short[] audio = record(ms, "Say: \"" + PHRASES[i] + "\"");
                float[] e = OwnerVoice.voiceprint(this, audio, audio.length);
                if (e != null) { prints.add(e); final int said = ++i; ui.post(() -> stage.learned(said)); tries = 0; }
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
                stage.show("Done", "Voice ID is on", String.format(Locale.US, "Your phrases matched each other at %.2f or better; Jarvis needs %.2f. ", w, need)
                        + (w < 0.45f ? "That is a bit low (noise or different voices while recording?). If Jarvis ignores you, set it up again in a quiet room or choose Relaxed. "
                        : "Say \"Hey Jarvis\" now to try it. ")
                        + "You can change how strict it is, or turn it off, in Jarvis setup under Hey Jarvis and your voice.");
                stage.big.setTextColor(Look.GREEN);
                stage.start.setText("Set up again");
                stage.start.setEnabled(true);
                finishRecording();
            });
        } catch (Throwable t) {
            fail("Voice ID setup failed: " + t.getClass().getSimpleName());
        }
    }

    /** Records {@code ms} of audio, which stays in memory; shows {@code prompt} once the microphone is really on. */
    private short[] record(int ms, String prompt) {
        short[] audio = VoiceSample.record(ms, 600, () -> ui.post(() -> stage.listening(prompt)), () -> cancelled, stage::loud);
        ui.post(stage::quiet);
        return audio;
    }

    private void show(String s, String b, String i) { ui.post(() -> stage.show(s, b, i)); }

    private void fail(String why) {
        ui.post(() -> {
            stage.quiet(); stage.show("Not finished", "", why);
            stage.start.setText("Try again"); stage.start.setEnabled(true);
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

}
