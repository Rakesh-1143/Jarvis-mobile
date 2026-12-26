package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.os.Bundle;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * "Hey Jarvis" on real sound, not typed words: the app's own wake-word engine (WakeWordEngine, fed 80 ms chunks as the
 * always-on listener feeds it) hears synthetic clips from assets/hearing (made by scripts/make-hearing-clips.sh with
 * espeak-ng; see the README there). Clips that say "hey Jarvis" must mostly wake it, clean and with noise mixed in at
 * 20, 10 and 5 dB; noise alone and speech without the name (clean or in noise) must not. A computer voice may
 * score lower than a person, so the bars leave room; every count goes to the test log ("jarvis-perf" lines and logcat
 * tag JarvisWakeAudio).
 */
@RunWith(AndroidJUnit4.class)
public class WakeWordOnAudioTest {
    private static final String TAG = "JarvisWakeAudio";
    private static final double[] SNRS = {20, 10, 5};
    private final Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final Context test = InstrumentationRegistry.getInstrumentation().getContext();

    private static void report(String key, long value) {
        Log.i(TAG, key + "=" + value);
        Bundle b = new Bundle();
        b.putString("jarvis-perf", key + "=" + value);
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
    }

    private static byte[] read(Context c, String name) throws Exception {
        try (InputStream in = c.getAssets().open(name)) { return HearingWav.readAll(in); }
    }

    /** The clips whose names start with prefix, as 16 kHz samples. */
    private List<short[]> clips(String prefix, List<String> names) throws Exception {
        List<short[]> out = new ArrayList<>();
        String[] all = test.getAssets().list("hearing");
        Arrays.sort(all);
        for (String n : all) {
            if (!n.startsWith(prefix) || !n.endsWith(".wav")) continue;
            HearingWav.Clip c = HearingWav.decode(read(test, "hearing/" + n));
            assertEquals(n + " is not 16 kHz", HearingWav.RATE, c.rate);
            out.add(c.pcm);
            names.add(n);
        }
        return out;
    }

    private String wakeModel() throws Exception {
        for (String n : app.getAssets().list("wakeword")) if (n.startsWith("hey_jarvis") && n.endsWith(".onnx")) return n;
        throw new AssertionError("no \"Hey Jarvis\" model in the app");
    }

    /** Highest wake score over the clip, from a fresh start (as after each command). */
    private static float best(WakeWordEngine e, short[] pcm) throws Exception {
        e.reset();
        float best = 0;
        for (int i = 0; i + WakeWordEngine.CHUNK <= pcm.length; i += WakeWordEngine.CHUNK) best = Math.max(best, e.process(Arrays.copyOfRange(pcm, i, i + WakeWordEngine.CHUNK)));
        return best;
    }

    private static boolean wakes(WakeWordEngine e, short[] pcm) throws Exception { return best(e, pcm) >= WakeGate.DEFAULT_THRESHOLD; }

    @Test public void wakeWordOnRealAudio() throws Exception {
        List<String> wakeNames = new ArrayList<>(), speechNames = new ArrayList<>(), noiseNames = new ArrayList<>();
        List<short[]> wake = clips("wake_", wakeNames), speech = clips("speech_", speechNames), noise = clips("noise_", noiseNames);
        assertTrue("too few clips: " + wake.size() + " " + speech.size() + " " + noise.size(), wake.size() >= 4 && speech.size() >= 3 && noise.size() >= 2);
        try (WakeWordEngine e = new WakeWordEngine(read(app, "wakeword/melspectrogram.onnx"), read(app, "wakeword/embedding_model.onnx"), read(app, "wakeword/" + wakeModel()))) {
            int clean = 0;
            for (int i = 0; i < wake.size(); i++) {
                float s = best(e, wake.get(i));
                Log.i(TAG, wakeNames.get(i) + " score=" + s);
                if (s >= WakeGate.DEFAULT_THRESHOLD) clean++;
            }
            report("wake_clean_detected", clean);
            report("wake_clean_total", wake.size());

            int[] noisy = new int[SNRS.length];
            int perSnr = wake.size() * noise.size();
            for (int k = 0; k < SNRS.length; k++) {
                for (short[] w : wake) for (short[] n : noise) if (wakes(e, HearingNoise.mix(w, n, SNRS[k]))) noisy[k]++;
                report("wake_snr" + (int) SNRS[k] + "_detected", noisy[k]);
            }
            report("wake_noisy_total_each", perSnr);

            int noiseFalse = 0;
            for (int i = 0; i < noise.size(); i++) if (wakes(e, noise.get(i))) { noiseFalse++; Log.w(TAG, "woke on noise " + noiseNames.get(i)); }
            // 30 s of noise in one go (no reset), so the engine's own background learning and quiet skipping run too.
            short[] longNoise = new short[HearingWav.RATE * 30];
            int at = 0;
            while (at < longNoise.length) for (short[] n : noise) { int m = Math.min(n.length, longNoise.length - at); System.arraycopy(n, 0, longNoise, at, m); at += m; if (at >= longNoise.length) break; }
            int longFalse = 0;
            e.reset();
            for (int i = 0; i + WakeWordEngine.CHUNK <= longNoise.length; i += WakeWordEngine.CHUNK)
                if (e.process(Arrays.copyOfRange(longNoise, i, i + WakeWordEngine.CHUNK)) >= WakeGate.DEFAULT_THRESHOLD) longFalse++;
            report("wake_false_on_noise", noiseFalse);
            report("wake_false_chunks_in_30s_noise", longFalse);

            int speechFalse = 0, speechNoisyFalse = 0;
            for (int i = 0; i < speech.size(); i++) if (wakes(e, speech.get(i))) { speechFalse++; Log.w(TAG, "woke on " + speechNames.get(i)); }
            for (short[] s : speech) for (short[] n : noise) if (wakes(e, HearingNoise.mix(s, n, 10))) speechNoisyFalse++;
            report("wake_false_on_speech", speechFalse);
            report("wake_false_on_speech_snr10", speechNoisyFalse);
            report("wake_speech_total", speech.size());

            // A computer voice is not a person, so the bars leave room (Dec 26 with CloseLook: 8/8, 31, 29 and 17 of 32).
            assertTrue("\"hey Jarvis\" heard in only " + clean + " of " + wake.size() + " clean clips", clean * 8 >= wake.size() * 7);
            assertTrue("at 20 dB only " + noisy[0] + " of " + perSnr, noisy[0] * 8 >= perSnr * 7);
            assertTrue("at 10 dB only " + noisy[1] + " of " + perSnr, noisy[1] * 8 >= perSnr * 7);
            assertTrue("at 5 dB only " + noisy[2] + " of " + perSnr, noisy[2] * 8 >= perSnr * 3);
            assertEquals("woke on noise alone", 0, noiseFalse + longFalse);
            assertEquals("woke on speech without the name", 0, speechFalse);
            assertEquals("woke on speech without the name in noise", 0, speechNoisyFalse);
        }
    }
}
