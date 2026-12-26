package com.growthos.jarvis;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Hearing test: hands one clip to a speech engine and returns what it heard.
 * - Android 13+: the file itself goes to Android's recognizer (RecognizerIntent.EXTRA_AUDIO_SOURCE), online and
 *   preferring offline. Exact: the engine gets the very samples.
 * - Older Android (the Moto G31 is Android 12): the clip is played through the speaker while the recognizer listens
 *   with the microphone, so results are "played through the speaker, less exact". The music volume is put back after.
 * - Jarvis's own fast listening (when downloaded): the samples go straight in, on any Android.
 * Never on the main thread (the recognizer itself is driven on the main thread, as Android requires).
 */
final class HearingReplay {
    private HearingReplay() { }

    static final String FILE_ONLINE = "Android recognizer, file, online", FILE_OFFLINE = "Android recognizer, file, offline preferred",
            SPEAKER = "Android recognizer, played through the speaker, less exact", FAST = "Jarvis fast listening, file";
    /** Short names for the log line. */
    static String shortName(String engine) {
        return FILE_ONLINE.equals(engine) ? "file_online" : FILE_OFFLINE.equals(engine) ? "file_offline" : SPEAKER.equals(engine) ? "speaker" : "fast";
    }

    private static final long TIMEOUT_MS = 20_000;
    private static Handler main;
    private static synchronized Handler main() { if (main == null) main = new Handler(Looper.getMainLooper()); return main; }

    /** What an engine heard ("" = nothing), and how long it took. */
    static final class Heard {
        final String text, engine, error;
        final double seconds;
        Heard(String text, String engine, double seconds, String error) { this.text = text == null ? "" : text; this.engine = engine; this.seconds = seconds; this.error = error; }
    }

    /** The engines this phone can be tested with, the one live listening uses most first. */
    static List<String> engines(Context c) {
        List<String> out = new ArrayList<>();
        if (SpeechRecognizer.isRecognitionAvailable(c)) {
            if (Build.VERSION.SDK_INT >= 33) { out.add(FILE_ONLINE); out.add(FILE_OFFLINE); } else out.add(SPEAKER);
        }
        if (FastEars.installed(c)) out.add(FAST);
        return out;
    }

    static Heard hear(Context c, String engine, short[] pcm) {
        long t0 = SystemClock.elapsedRealtime();
        try {
            if (FAST.equals(engine)) return fast(c, pcm, t0);
            return android(c, engine, pcm, t0);
        } catch (Throwable t) {
            ErrorLog.ignored("HearingReplay.hear", t);
            return new Heard("", engine, secs(t0), t.getClass().getSimpleName());
        }
    }

    private static double secs(long t0) { return (SystemClock.elapsedRealtime() - t0) / 1000.0; }

    /** Jarvis's own offline listening, fed the samples directly (as the phone test SpeechEngineOnPhoneTest does). */
    private static Heard fast(Context c, short[] pcm, long t0) {
        com.k2fsa.sherpa.onnx.OnlineRecognizer r = FastEars.recognizer(c);
        if (r == null) return new Heard("", FAST, secs(t0), "not loaded");
        FastEars.Session s = new FastEars.Session(r);
        try {
            short[] all = java.util.Arrays.copyOf(pcm, pcm.length + HearingWav.RATE); // a second of quiet after the words
            for (int i = 0; i + WakeWordEngine.CHUNK <= all.length; i += WakeWordEngine.CHUNK) s.prime(java.util.Arrays.copyOfRange(all, i, i + WakeWordEngine.CHUNK));
            return new Heard(s.everything(), FAST, secs(t0), null);
        } finally { s.close(); }
    }

    private static Intent intent(Context c, boolean offline) {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN"); // as live listening (PhoneRecognizer)
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, c.getPackageName());
        i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, offline);
        return i;
    }

    private static Heard android(Context c, String engine, short[] pcm, long t0) throws Exception {
        boolean file = FILE_ONLINE.equals(engine) || FILE_OFFLINE.equals(engine);
        if (file && Build.VERSION.SDK_INT < 33) return new Heard("", engine, 0, "needs Android 13");
        Intent i = intent(c, FILE_OFFLINE.equals(engine));
        ParcelFileDescriptor[] pipe = null;
        if (file) {
            pipe = ParcelFileDescriptor.createPipe();
            i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe[0]);
            i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT);
            i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1);
            i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, HearingWav.RATE);
        }
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        int volumeBefore = am == null ? -1 : am.getStreamVolume(AudioManager.STREAM_MUSIC);
        AudioTrack[] track = {null};
        SpeechRecognizer[] rec = {null};
        String[] got = {null, null, null}; // final words, last partial words, error
        CountDownLatch done = new CountDownLatch(1);
        final ParcelFileDescriptor writeEnd = pipe == null ? null : pipe[1];
        try {
            main().post(() -> {
                try {
                    ComponentName pick = firstRecognizer(c);
                    rec[0] = pick != null ? SpeechRecognizer.createSpeechRecognizer(c, pick) : SpeechRecognizer.createSpeechRecognizer(c);
                    rec[0].setRecognitionListener(new Listener(got, done) {
                        private boolean started;
                        @Override public void onReadyForSpeech(Bundle b) {
                            if (started) return; // some engines say "ready" twice: one clip, one AudioTrack
                            started = true;
                            // On the main thread: an AudioTrack Android can't make must end this line, not crash the app.
                            try {
                                if (writeEnd != null) feed(writeEnd, pcm);
                                else track[0] = play(c, am, pcm);
                            } catch (RuntimeException e) { ErrorLog.ignored("HearingReplay.ready", e); got[2] = e.getClass().getSimpleName(); done.countDown(); }
                        }
                    });
                    rec[0].startListening(i);
                } catch (RuntimeException e) { got[2] = e.getClass().getSimpleName(); done.countDown(); }
            });
            if (!done.await(TIMEOUT_MS, TimeUnit.MILLISECONDS)) got[2] = "timed out";
        } finally {
            CountDownLatch gone = new CountDownLatch(1);
            main().post(() -> {
                if (rec[0] != null) { try { rec[0].destroy(); } catch (RuntimeException e) { ErrorLog.ignored("HearingReplay.android", e); } }
                gone.countDown();
            });
            gone.await(3, TimeUnit.SECONDS);
            if (track[0] != null) { try { track[0].stop(); } catch (IllegalStateException e) { ErrorLog.ignored("HearingReplay.android", e); } track[0].release(); }
            if (am != null && volumeBefore >= 0) am.setStreamVolume(AudioManager.STREAM_MUSIC, volumeBefore, 0);
            if (pipe != null) for (ParcelFileDescriptor p : pipe) { try { p.close(); } catch (IOException e) { ErrorLog.ignored("HearingReplay.android", e); } }
        }
        // On a moto g31 the final result sometimes came back empty although partial words were there (as PhoneRecognizer does).
        String text = got[0] != null && !got[0].isEmpty() ? got[0] : got[1];
        return new Heard(text, engine, secs(t0), text == null || text.isEmpty() ? got[2] : null);
    }

    /** The recognizer live listening tries first (QuickRecognizers), or Android's default. */
    private static ComponentName firstRecognizer(Context c) {
        List<ComponentName> l = QuickRecognizers.get(c, SystemClock.elapsedRealtime());
        return l == null || l.isEmpty() ? null : l.get(0);
    }

    /** Writes the samples and two seconds of quiet into the pipe on its own thread, then closes it (the end of the "file"). */
    private static void feed(ParcelFileDescriptor out, short[] pcm) {
        new Thread(() -> {
            try (FileOutputStream o = new FileOutputStream(out.getFileDescriptor())) {
                o.write(HearingWav.bytes(pcm));
                o.write(new byte[HearingWav.RATE * 2 * 2]);
            } catch (IOException e) { ErrorLog.ignored("HearingReplay.feed", e); }
            try { out.close(); } catch (IOException e) { ErrorLog.ignored("HearingReplay.feed", e); }
        }, "jarvis-hearing-feed").start();
    }

    /** Plays the clip on the music stream at about 70% volume (put back by the caller). */
    private static AudioTrack play(Context c, AudioManager am, short[] pcm) {
        if (am != null) am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) * 7 / 10), 0);
        AudioTrack t = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(HearingWav.RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(Math.max(pcm.length * 2, 4096)).build();
        t.write(pcm, 0, pcm.length);
        // A short wait so the recognizer's microphone is really open before the first word.
        main().postDelayed(() -> { try { t.play(); } catch (IllegalStateException e) { ErrorLog.ignored("HearingReplay.play", e); } }, 300);
        return t;
    }

    static String errorName(int e) {
        switch (e) {
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: return "network timeout";
            case SpeechRecognizer.ERROR_NETWORK: return "no network";
            case SpeechRecognizer.ERROR_AUDIO: return "audio error";
            case SpeechRecognizer.ERROR_SERVER: return "server error";
            case SpeechRecognizer.ERROR_CLIENT: return "client error";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: return "no speech heard";
            case SpeechRecognizer.ERROR_NO_MATCH: return "no match";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: return "recognizer busy";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: return "no permission";
            default: return "error " + e;
        }
    }

    /** Collects the final words, the last partial words and the error name. */
    private static class Listener implements RecognitionListener {
        private final String[] got;
        private final CountDownLatch done;
        Listener(String[] got, CountDownLatch done) { this.got = got; this.done = done; }
        private static String first(Bundle b) {
            List<String> l = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            return l == null || l.isEmpty() ? null : l.get(0);
        }
        @Override public void onReadyForSpeech(Bundle b) { /* overridden where it is created */ }
        @Override public void onBeginningOfSpeech() { /* nothing to do */ }
        @Override public void onRmsChanged(float v) { /* nothing to do */ }
        @Override public void onBufferReceived(byte[] b) { /* nothing to do */ }
        @Override public void onEndOfSpeech() { /* the results follow */ }
        @Override public void onError(int e) { got[2] = errorName(e); done.countDown(); }
        @Override public void onResults(Bundle b) { got[0] = first(b); done.countDown(); }
        @Override public void onPartialResults(Bundle b) { String p = first(b); if (p != null && !p.isEmpty()) got[1] = p; }
        @Override public void onEvent(int t, Bundle b) { /* nothing to do */ }
    }
}
