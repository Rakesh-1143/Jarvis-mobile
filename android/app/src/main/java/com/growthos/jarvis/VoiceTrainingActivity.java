package com.growthos.jarvis;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * "Train my voice": the user says the wake phrase 6 times and reads one sentence.
 * Recordings stay in memory and are dropped; only feature numbers are saved (TemplateMatcher).
 * The always-on listener is paused while this screen records.
 */
public final class VoiceTrainingActivity extends Activity {
    private static final int SAMPLES = 6;
    private static final String SENTENCE = "Today I will check the weather, open my messages, and call my brother in the evening.";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private VoiceStage stage;
    private EditText phraseInput;
    private volatile boolean cancelled;
    private boolean wasListening;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        phraseInput = new EditText(this);
        phraseInput.setText(WakeWordService.prefs(this).getString(WakeWordService.KEY_PHRASE, "Hey Jarvis"));
        phraseInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        LinearLayout phrase = Look.column(this);
        TextView name = Look.strong(this, "Wake phrase", 14, Look.MUTED);
        name.setPadding(Look.dp(this, 4), 0, 0, Look.dp(this, 6));
        phrase.addView(name);
        phrase.addView(phraseInput, Look.wide(0));
        stage = new VoiceStage(this, "Train my voice", "You will say your wake phrase " + SAMPLES + " times, then read one sentence. It takes about 1 minute. "
                + "Recordings are not saved; only numbers that describe your voice stay on this phone.", phrase,
                "Ready when you are", "Use a quiet place. Hold the phone as you normally do.", SAMPLES, this::start);
    }

    private void start() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1); return; }
        String phrase = phraseInput.getText().toString().trim();
        if (phrase.isEmpty()) phrase = "Hey Jarvis";
        final String wake = phrase;
        stage.start.setEnabled(false);
        phraseInput.setEnabled(false);
        stage.learned(0);
        cancelled = false;
        // Free the microphone: pause the always-on listener while training.
        wasListening = WakeWordService.running;
        if (wasListening) stopService(new android.content.Intent(this, WakeWordService.class));
        new Thread(() -> run(wake), "jarvis-train").start();
    }

    private void run(String phrase) {
        try (WakeWordEngine engine = new WakeWordEngine(asset("wakeword/melspectrogram.onnx"), asset("wakeword/embedding_model.onnx"), asset("wakeword/hey_jarvis_in_v2.onnx"))) {
            Thread.sleep(500);
            VoiceTrainer trainer = new VoiceTrainer(engine);
            int i = 1, tries = 0;
            while (i <= SAMPLES && !cancelled) {
                show("Sample " + i + " of " + SAMPLES, "Get ready…", "");
                short[] audio = record(3500, "Say: \"" + phrase + "\"");
                if (trainer.addWakeSample(audio)) { final int said = i++; ui.post(() -> stage.learned(said)); tries = 0; }
                else if (++tries >= 3) { fail("I couldn't hear you. Check the microphone and try again."); return; }
                else show("Sample " + i + " of " + SAMPLES, "Again, a bit louder", "I didn't hear the phrase.");
                Thread.sleep(400);
            }
            if (cancelled) return;
            show("Almost done", "Read aloud:", SENTENCE);
            Thread.sleep(1500);
            trainer.addOtherSpeech(record(7000, null));
            show("Almost done", "Stay quiet…", "");
            trainer.addOtherSpeech(record(2000, null));
            show("Learning your voice…", "", "");
            TemplateMatcher m = trainer.build();
            m.save(TemplateMatcher.file(this));
            WakeWordService.prefs(this).edit().putString(WakeWordService.KEY_PHRASE, phrase).putLong(WakeWordService.KEY_TRAINED_AT, System.currentTimeMillis()).apply();
            ui.post(() -> {
                stage.show("Done", "Learned \"" + phrase + "\"", "Jarvis will now wake when you say it. If it misses you or wakes by mistake, change Sensitivity in Jarvis setup under Hey Jarvis and your voice, or train again.");
                stage.big.setTextColor(Look.GREEN);
                finishTraining();
            });
        } catch (Throwable t) {
            fail("Training failed: " + t.getClass().getSimpleName());
        }
    }

    /** Records {@code ms} of audio, which stays in memory; shows {@code prompt} (or nothing new) once the microphone is really on. */
    private short[] record(int ms, String prompt) {
        short[] audio = VoiceSample.record(ms, 600, () -> ui.post(() -> stage.listening(prompt)), () -> cancelled, stage::loud);
        ui.post(stage::quiet);
        return audio;
    }

    private void show(String s, String b, String i) { ui.post(() -> stage.show(s, b, i)); }

    private void fail(String why) {
        ui.post(() -> { stage.quiet(); stage.show("Not finished", "", why); stage.start.setText("Try again"); stage.start.setEnabled(true); phraseInput.setEnabled(true); finishTraining(); });
    }

    private void finishTraining() {
        if (wasListening || WakeWordService.isEnabled(this)) WakeWordService.start(this, null);
        wasListening = false;
    }

    @Override protected void onDestroy() {
        cancelled = true;
        if (wasListening) finishTraining();
        super.onDestroy();
    }

    private byte[] asset(String name) throws java.io.IOException {
        try (InputStream in = getAssets().open(name); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] b = new byte[65536]; int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
            return out.toByteArray();
        }
    }

}
