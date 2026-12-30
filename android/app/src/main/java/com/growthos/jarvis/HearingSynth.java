package com.growthos.jarvis;

import android.content.Context;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Hearing test without the owner's recordings: the phone's own text-to-speech voice says each line into a file
 * (TextToSpeech.synthesizeToFile), optionally with room noise mixed in at about 10 dB. Results are always labelled
 * "synthetic voice". The files are temporary (cache) and deleted at once. Not on the main thread.
 */
final class HearingSynth {
    private HearingSynth() { }

    static final double NOISE_SNR_DB = 10;

    /** One clip per line (null where the voice failed). */
    static List<short[]> clips(Context c, List<String> lines, boolean noise) throws InterruptedException {
        List<short[]> out = new ArrayList<>();
        CountDownLatch ready = new CountDownLatch(1);
        int[] status = {TextToSpeech.ERROR};
        TextToSpeech tts = new TextToSpeech(c.getApplicationContext(), s -> { status[0] = s; ready.countDown(); });
        File dir = new File(c.getCacheDir(), "hearing-synth");
        try {
            if (!ready.await(15, TimeUnit.SECONDS) || status[0] != TextToSpeech.SUCCESS) throw new IllegalStateException("text to speech is not ready");
            int lang = tts.setLanguage(new Locale("en", "IN"));
            if (lang == TextToSpeech.LANG_MISSING_DATA || lang == TextToSpeech.LANG_NOT_SUPPORTED) tts.setLanguage(Locale.US);
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IllegalStateException("no cache folder");
            for (int i = 0; i < lines.size(); i++) {
                File f = new File(dir, "line_" + i + ".wav");
                short[] pcm = say(tts, lines.get(i), f, "hearing-" + i);
                if (f.isFile() && !f.delete()) ErrorLog.ignored("HearingSynth.clips", new IllegalStateException("could not delete " + f.getName()));
                if (pcm != null) {
                    pcm = HearingNoise.trim(pcm, HearingWav.RATE * 3 / 10);
                    if (noise) pcm = HearingNoise.mix(pcm, HearingNoise.roomNoise(pcm.length, 31 + i), NOISE_SNR_DB);
                }
                out.add(pcm);
            }
        } finally {
            tts.shutdown();
            File[] left = dir.listFiles();
            if (left != null) for (File f : left) if (!f.delete()) ErrorLog.ignored("HearingSynth.clips", new IllegalStateException("could not delete " + f.getName()));
        }
        return out;
    }

    private static short[] say(TextToSpeech tts, String text, File f, String id) throws InterruptedException {
        CountDownLatch done = new CountDownLatch(1);
        boolean[] ok = {false};
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String u) { /* nothing to do */ }
            @Override public void onDone(String u) { if (id.equals(u)) { ok[0] = true; done.countDown(); } }
            @Override @SuppressWarnings("deprecation") public void onError(String u) { if (id.equals(u)) done.countDown(); }
            @Override public void onError(String u, int code) { if (id.equals(u)) done.countDown(); }
        });
        if (tts.synthesizeToFile(text, new Bundle(), f, id) != TextToSpeech.SUCCESS) return null;
        if (!done.await(20, TimeUnit.SECONDS) || !ok[0]) return null;
        try { return HearingWav.to16k(HearingWav.read(f)); }
        catch (java.io.IOException e) { ErrorLog.ignored("HearingSynth.say", e); return null; }
    }
}
