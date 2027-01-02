package com.growthos.jarvis;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.LocaleList;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * "Copy my voice": the owner reads five short sentences aloud, or chooses a recording they have, and this phone makes a copy of
 * their voice for Jarvis ({@link CopyVoice}), which speaks Telugu, Hindi and English. The sound stays in memory and is dropped
 * afterwards. What is needed is downloaded first. The always-on listener is paused while this screen records.
 */
public final class VoiceCopyActivity extends Activity {
    private static final int FILE = 31, VOICE = 32;
    /** So much of a chosen recording is used, in seconds. */
    private static final int MOST = 180;
    private static final String[][] LANGUAGES = {{"te", "తెలుగు"}, {"hi", "हिन्दी"}, {"en", "English"}};
    private static final String[][] SENTENCES = {
            {"నమస్తే, ఈ రోజు నుంచి జార్విస్ నా గొంతులో మాట్లాడుతుంది.", "పొద్దున్నే లేచి టీ తాగి, కాసేపు బయట నడిచి వచ్చాను.", "రేపు సాయంత్రం వర్షం పడేలా ఉంది, గొడుగు మర్చిపోకు.", "అయ్యో, అది చాలా బాగుంది! ఇంకోసారి చెప్తావా?", "బస్సు ఎక్కడ ఉందో చూసి, అమ్మకు ఫోన్ చేసి చెప్పు."},
            {"नमस्ते, आज से जार्विस मेरी आवाज़ में बात करेगा।", "सुबह जल्दी उठकर चाय पी, फिर थोड़ी देर बाहर टहलने गए।", "कल शाम को बारिश हो सकती है, छाता ले जाना मत भूलना।", "अरे वाह, यह तो बहुत अच्छा है! एक बार फिर से बताओ।", "बस कहाँ है, यह देखकर माँ को फ़ोन करके बता दो।"},
            {"Hello, from today Jarvis is going to speak in my voice.", "I got up early, had a cup of tea, and went out for a short walk.", "It may rain tomorrow evening, so please don't forget the umbrella.", "Oh wow, that is really good! Can you say it one more time?", "Check where the bus is now, then call my mother and tell her."},
    };

    /** What goes on here. */
    private enum Now { READY, LOADING, RECORDING, LEARNING, DONE }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private VoiceStage stage;
    private LinearLayout card;
    private Now now = Now.READY;
    /** Counts the runs: one that was stopped must not go on when the next one has begun. */
    private volatile int run;
    private boolean wasListening;
    private String why;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        card = Look.card(this);
        stage = new VoiceStage(this, "Copy my voice", "Read five short sentences, and Jarvis speaks like you in Telugu, Hindi and English. The copy is made on this phone: nothing is sent, and the recordings are not kept. "
                + "Copy only your own voice, or the voice of somebody who agreed.", card, "", "", SENTENCES[0].length, this::tapped);
        if (JarvisVoice.mineThere(this)) now = Now.DONE;
        render();
    }

    @Override protected void onResume() { super.onResume(); if (now == Now.READY || now == Now.LOADING) { now = JarvisVoice.copyComing() ? Now.LOADING : Now.READY; render(); } }

    @Override protected void onPause() {
        if (now == Now.RECORDING) stop(null);
        if (now == Now.DONE) JarvisVoice.stop();
        super.onPause();
    }

    @Override protected void onDestroy() { run++; ui.removeCallbacksAndMessages(null); listenAgain(); super.onDestroy(); }

    private SharedPreferences prefs() { return WakeWordService.prefs(this); }

    private boolean metered() {
        ConnectivityManager net = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        return net != null && net.isActiveNetworkMetered();
    }

    /** The language of the sentences: the one chosen before, else what the phone is set to. Telugu, when that says nothing. */
    private String language() {
        String kept = prefs().getString(CopyVoice.KEY_LANGUAGE, "");
        if (!kept.isEmpty()) return kept;
        LocaleList all = LocaleList.getDefault();
        for (int i = 0; i < all.size(); i++) { String l = all.get(i).getLanguage(); if (l.equals("te") || l.equals("hi")) return l; }
        return all.get(0).getCountry().equals("IN") ? "te" : "en";
    }

    private String[] sentences() { for (int i = 0; i < LANGUAGES.length; i++) if (LANGUAGES[i][0].equals(language())) return SENTENCES[i]; return SENTENCES[2]; }

    // ---- What is on the screen ----

    private void render() {
        if (isFinishing() || isDestroyed()) return;
        boolean busy = now == Now.RECORDING || now == Now.LEARNING;
        if (busy) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        card.setVisibility(busy ? View.GONE : View.VISIBLE);
        card.removeAllViews();
        stage.start.setEnabled(true);
        switch (now) {
            case READY:
                languages();
                file();
                stage.learned(0);
                boolean there = JarvisVoice.copyReady(this);
                stage.show(why == null ? "" : "Not finished", why != null ? why : there ? "Ready when you are" : "First, the voice engine",
                        there ? "Speak as you talk to a friend, in a quiet room, with the phone about 20 cm from your mouth." : (metered() ? "You're on mobile data now. " : "") + "One download, then Jarvis speaks in your voice without internet.");
                stage.start.setText(there ? "Start" : "Get the voice engine (" + JarvisVoice.copySize(this) + ")");
                break;
            case LOADING:
                languages();
                stage.start.setText("Stop the download");
                coming();
                break;
            case RECORDING: stage.start.setText("Stop"); break;
            case LEARNING: stage.start.setText("Stop"); break;
            default:
                takes();
                stage.learned(SENTENCES[0].length);
                stage.show("Done", "Jarvis has your voice", "These copies come from different moments of your recording. Listen to each, and keep the one most like you.");
                stage.start.setText("Copy it again");
        }
    }

    private void languages() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Look.dp(this, 16), Look.dp(this, 6), Look.dp(this, 8), Look.dp(this, 6));
        row.addView(Look.strong(this, "I read in", 16, Look.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
        for (String[] l : LANGUAGES) {
            boolean on = l[0].equals(language());
            Button b = Look.button(this, l[1], v -> { prefs().edit().putString(CopyVoice.KEY_LANGUAGE, l[0]).apply(); render(); });
            b.setMinWidth(0);
            b.setMinimumWidth(0);
            Look.ground(b, on ? R.drawable.button_steel : R.drawable.button_plain);
            b.setTextColor(on ? Look.TEXT : Look.MUTED);
            b.setContentDescription(l[1] + (on ? ", chosen" : ""));
            row.addView(b, new LinearLayout.LayoutParams(-2, -2));
        }
        card.addView(row);
    }

    private void file() {
        card.addView(Look.line(this));
        card.addView(Look.row(this, Look.twoLines(this, "Use a recording from this phone", "One voice, no music, 10 seconds or more"), Look.TEXT, v -> choose(FILE, "audio/*", "video/*", "application/ogg")));
        card.addView(Look.line(this));
        card.addView(Look.row(this, Look.twoLines(this, "Open a voice file", "Your voice, learned on a computer: the closest copy"), Look.TEXT, v -> choose(VOICE, "application/octet-stream", "*/*")));
    }

    /** The copies that were kept: a tap says hello with one and keeps it. */
    private void takes() {
        int many;
        try { many = CopyVoice.read(this).size(); } catch (IOException e) { ErrorLog.ignored("VoiceCopyActivity.takes", e); many = 0; }
        for (int i = 0; i < many; i++) {
            final int which = i;
            boolean on = i == CopyVoice.taken(this);
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setMinimumHeight(Look.dp(this, 60));
            r.setPadding(Look.dp(this, 14), Look.dp(this, 6), Look.dp(this, 16), Look.dp(this, 6));
            r.setBackground(Look.press(this));
            r.setOnClickListener(v -> { CopyVoice.take(this, which); hello(); render(); });
            r.addView(Look.image(this, R.drawable.ic_play, Look.TEXT, 22));
            TextView t = Look.text(this, Look.twoLines(this, "Copy " + (i + 1), on ? "Jarvis speaks with this one" : i == 0 ? "The most alike, by the phone's ear" : "Tap to hear it and use it"), 16, Look.TEXT);
            t.setPadding(Look.dp(this, 14), 0, Look.dp(this, 10), 0);
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            if (on) r.addView(Look.image(this, R.drawable.ic_check, Look.TEXT, 22));
            card.addView(r);
        }
        file();
    }

    // ---- Start and stop ----

    private void tapped() {
        why = null;
        if (now == Now.LOADING) { VoicePack.COPY.cancel(); now = Now.READY; ui.postDelayed(this::render, 600); return; }
        if (now == Now.RECORDING || now == Now.LEARNING) { stop(null); return; }
        if (now == Now.DONE) { JarvisVoice.stop(); now = Now.READY; render(); return; }
        if (!JarvisVoice.copyReady(this)) { load(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1); return; }
        record();
    }

    @Override public void onRequestPermissionsResult(int request, String[] names, int[] given) {
        super.onRequestPermissionsResult(request, names, given);
        if (given.length == 0) return;
        if (given[0] == PackageManager.PERMISSION_GRANTED) { record(); return; }
        why = "Jarvis needs the microphone for this";
        render();
    }

    /** Ends what goes on; reason = what went wrong, for the screen. */
    private void stop(String reason) {
        run++;
        stage.quiet();
        listenAgain();
        why = reason;
        now = Now.READY;
        render();
    }

    private void load() {
        now = Now.LOADING;
        JarvisVoice.copyDownload(this, err -> {
            if (isFinishing() || isDestroyed() || now != Now.LOADING) return;
            why = err == null || err.equals("Stopped") ? null : err;
            now = Now.READY;
            render();
        });
        render();
    }

    private void coming() {
        if (isFinishing() || isDestroyed() || now != Now.LOADING) return;
        stage.show("The voice engine is coming", JarvisVoice.copyProgress(this) + "%", "One download, then it works without internet. You can leave this screen meanwhile.");
        ui.postDelayed(this::coming, 500);
    }

    /** The wake word starts to listen again after a recording. */
    private void listenAgain() {
        if (wasListening) WakeWordService.start(this, null);
        wasListening = false;
    }

    // ---- The recording ----

    private void record() {
        now = Now.RECORDING;
        prefs().edit().putString(CopyVoice.KEY_LANGUAGE, language()).apply();
        JarvisVoice.stop();
        wasListening = WakeWordService.running;
        if (wasListening) stopService(new Intent(this, WakeWordService.class)); // it has the microphone
        final int my = ++run;
        final String[] say = sentences();
        render();
        stage.learned(0);
        stage.show("Get ready", "", "");
        new Thread(() -> {
            String err;
            List<float[]> said = new ArrayList<>();
            try { err = listen(say, said, my); }
            catch (Throwable t) { ErrorLog.ignored("VoiceCopyActivity.record", t); err = "The microphone is busy. Close other apps that use it and try again."; }
            final String reason = err;
            ui.post(() -> { if (my != run) return; stage.quiet(); if (reason != null) stop(reason); else learn(CopySound.join(said)); });
        }, "jarvis-copy-record").start();
    }

    /** One sentence after the other; each ends by itself. Null when all are there, else why not. */
    private String listen(String[] say, List<float[]> said, int my) throws InterruptedException {
        Thread.sleep(500); // until the wake word has let go of the microphone
        AudioRecord mic = null;
        int rate = 0;
        for (int r : new int[]{48_000, 44_100, 16_000}) {
            mic = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, r, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(r, AudioRecord.getMinBufferSize(r, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)));
            rate = r;
            if (mic.getState() == AudioRecord.STATE_INITIALIZED) break;
            mic.release();
            mic = null;
        }
        if (mic == null) return "The microphone is busy. Close other apps that use it and try again.";
        try {
            mic.startRecording();
            short[] s = new short[rate / 20];
            for (int i = 0, tries = 0; i < say.length; ) {
                final String words = say[i], step = "Sentence " + (i + 1) + " of " + say.length, note = tries == 0 ? "Read it aloud. The next one comes by itself." : "I didn't hear it well. Once more, a little louder.";
                ui.post(() -> { if (my == run) { stage.show(step, words, note); stage.listening(null); } });
                CopySound.Turn t = new CopySound.Turn(rate);
                boolean over = false;
                for (int got = 0; !over && got < 15 * rate; ) {
                    int n = mic.read(s, 0, s.length);
                    if (my != run) return "";
                    if (n < 0) return "The microphone stopped (" + n + "). Please try again.";
                    got += n;
                    stage.loud(WaveView.loudness(s, 0, n));
                    over = t.more(s, n);
                }
                if (t.speech() > 1.2f && t.clear() > 12) {
                    said.add(t.sound());
                    final int done = ++i;
                    tries = 0;
                    ui.post(() -> { if (my == run) stage.learned(done); });
                } else if (++tries == 3) return t.speech() > 1.2f ? "It is too noisy here. Please try again in a quiet room." : "I can't hear you well. Hold the phone closer and try again.";
            }
            return null;
        } finally {
            try { mic.stop(); } catch (IllegalStateException ex) { ErrorLog.ignored("VoiceCopyActivity.listen", ex); }
            mic.release();
        }
    }

    // ---- A recording that is there already ----

    private void choose(int what, String... types) {
        why = null;
        if (!JarvisVoice.copyReady(this)) { now = Now.READY; why = "First get the voice engine"; render(); return; }
        try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, types), what); }
        catch (android.content.ActivityNotFoundException e) { why = "This phone has no app to choose a file with"; render(); }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != FILE && request != VOICE || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri file = data.getData();
        if (request == VOICE) { open(file); return; }
        final int my = ++run;
        now = Now.LEARNING;
        render();
        stage.show("Reading the recording", "", "");
        new Thread(() -> {
            float[] s = null;
            String err = null;
            try { s = SoundFile.read(this, file, MOST); }
            catch (IOException | RuntimeException e) { ErrorLog.ignored("VoiceCopyActivity.file", e); err = "That recording can't be used: " + e.getMessage(); }
            final float[] sound = s;
            final String reason = err;
            ui.post(() -> { if (my != run) return; if (reason != null) stop(reason); else learn(sound); });
        }, "jarvis-copy-file").start();
    }

    /** A voice file ({@link CopyFile}): nothing is learned here, it only has to be unpacked. */
    private void open(Uri file) {
        make("Opening your voice", "Less than a minute. Please keep this screen open.", (progress, stopped) -> {
            try (java.io.InputStream in = getContentResolver().openInputStream(file)) {
                return in == null ? "That file can't be opened." : CopyVoice.open(getApplicationContext(), in, progress, stopped);
            } catch (IOException | RuntimeException e) { ErrorLog.ignored("VoiceCopyActivity.open", e); return "That file can't be opened."; }
        });
    }

    // ---- The copy ----

    private void learn(float[] recording) { make("Making your voice", "About a minute. Please keep this screen open.", (progress, stopped) -> CopyVoice.learn(getApplicationContext(), recording, progress, stopped)); }

    private interface Work { String run(CopyVoice.Progress progress, java.util.function.BooleanSupplier stopped); }

    private void make(String step, String note, Work work) {
        now = Now.LEARNING;
        final int my = ++run;
        render();
        stage.learned(0);
        stage.show(step, "0%", note);
        listenAgain();
        new Thread(() -> {
            String err = work.run((done, of) -> ui.post(() -> {
                if (my != run) return;
                stage.big.setText(done * 100 / of + "%");
                stage.part(of, done);
            }), () -> my != run);
            ui.post(() -> {
                if (my != run) return;
                if (err != null) { stop(err.isEmpty() ? null : err); return; }
                prefs().edit().putBoolean(JarvisVoice.KEY_EACH, false).apply();
                JarvisVoice.pick(this, JarvisVoice.MINE);
                now = Now.DONE;
                render();
                hello();
            });
        }, "jarvis-copy-learn").start();
    }

    private void hello() {
        WakeWordService.ownSound(15_000); // what is heard here is not for Jarvis's ears
        final int my = run;
        JarvisVoice.speak(this, CopyVoice.hello(this), prefs().getFloat(WakeWordService.KEY_RATE, 1f), JarvisVoice.MINE, new JarvisVoice.Said() {
            @Override public void all() { WakeWordService.ownSound(0); }
            @Override public void rest(String words) { WakeWordService.ownSound(0); if (my == run && now == Now.DONE) stage.info.setText("This copy couldn't be played. Please make it again."); }
            @Override public boolean shown() { return false; }
        });
    }
}
