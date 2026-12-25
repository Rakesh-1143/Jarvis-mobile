package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.k2fsa.sherpa.onnx.OfflineTts;

import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * On a (virtual) phone, with Jarvis's own small speech libraries (android/speech-engine): "my voice" says a sentence,
 * and the wake word, fast listening and voice ID then hear that same sentence. If a library lacks a part one of the
 * models needs, that feature fails here. The script puts a free Piper voice into the app first.
 */
@RunWith(AndroidJUnit4.class)
public class SpeechEngineOnPhoneTest {
    private final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();

    private static void report(String key, long value) {
        Bundle b = new Bundle();
        b.putString("jarvis-perf", key + "=" + value);
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
    }

    private interface Download { void start(Context c, Consumer<String> done); }

    private void fetch(String what, boolean have, Download d) throws Exception {
        if (have) return;
        CountDownLatch done = new CountDownLatch(1);
        String[] err = {null};
        d.start(ctx, e -> { err[0] = e; done.countDown(); });
        Assume.assumeTrue(what + " download took too long", done.await(6, TimeUnit.MINUTES));
        Assume.assumeTrue(what + " download failed: " + err[0], err[0] == null);
    }

    private byte[] asset(String name) throws Exception {
        try (InputStream in = ctx.getAssets().open(name)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[65536];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
            return o.toByteArray();
        }
    }

    /** The one "Hey Jarvis" model the app ships, whatever its version. */
    private String wakeModel() throws Exception {
        for (String n : ctx.getAssets().list("wakeword")) if (n.startsWith("hey_jarvis") && n.endsWith(".onnx")) return n;
        throw new AssertionError("no \"Hey Jarvis\" model in the app");
    }

    /** The sentence in the test voice as 16 kHz sound, with a second of quiet before and after it. */
    private short[] say(String text) {
        OfflineTts tts = MyVoice.engine(ctx);
        assertNotNull("the voice didn't load", tts);
        assertEquals(FastEars.SAMPLE_RATE, tts.sampleRate());
        long t0 = SystemClock.elapsedRealtime();
        float[] f = tts.generate(text, 0, 1f).getSamples();
        report("my_voice_ms", SystemClock.elapsedRealtime() - t0);
        short[] pcm = new short[f.length + 2 * FastEars.SAMPLE_RATE];
        for (int i = 0; i < f.length; i++) pcm[FastEars.SAMPLE_RATE + i] = (short) (Math.max(-1f, Math.min(1f, f[i])) * 32767);
        return pcm;
    }

    @Test public void everyOfflineSpeechFeatureWorks() throws Exception {
        assertTrue("the test voice isn't on the phone", MyVoice.installed(ctx));
        short[] pcm = say("Hey Jarvis, open the calculator.");

        try (WakeWordEngine wake = new WakeWordEngine(asset("wakeword/melspectrogram.onnx"), asset("wakeword/embedding_model.onnx"), asset("wakeword/" + wakeModel()))) {
            float best = 0;
            long t0 = SystemClock.elapsedRealtime();
            for (int i = 0; i + WakeWordEngine.CHUNK <= pcm.length; i += WakeWordEngine.CHUNK) best = Math.max(best, wake.process(Arrays.copyOfRange(pcm, i, i + WakeWordEngine.CHUNK)));
            report("wake_word_ms", SystemClock.elapsedRealtime() - t0);
            report("wake_word_score_pct", Math.round(best * 100));
            assertTrue("\"Hey Jarvis\" wasn't heard: " + best, best >= WakeGate.DEFAULT_THRESHOLD);
            assertEquals("the faster backend is missing", "XNNPACK", wake.backend);
        }

        fetch("listening model", FastEars.installed(ctx), FastEars::download);
        assertNotNull("fast listening didn't load: " + FastEars.lastError, FastEars.recognizer(ctx));
        FastEars.Session s = new FastEars.Session(FastEars.recognizer(ctx));
        long t1 = SystemClock.elapsedRealtime();
        for (int i = 0; i + WakeWordEngine.CHUNK <= pcm.length; i += WakeWordEngine.CHUNK) s.prime(Arrays.copyOfRange(pcm, i, i + WakeWordEngine.CHUNK));
        report("fast_ears_ms", SystemClock.elapsedRealtime() - t1);
        String heard = s.everything();
        s.close();
        assertTrue("fast listening heard \"" + heard + "\"", heard.contains("jarvis") && heard.contains("the calculator"));

        fetch("voice ID model", OwnerVoice.installed(ctx), OwnerVoice::download);
        long t2 = SystemClock.elapsedRealtime();
        float[] print = OwnerVoice.voiceprint(ctx, pcm, pcm.length);
        report("voice_id_ms", SystemClock.elapsedRealtime() - t2);
        assertNotNull("voice ID gave no voiceprint: " + OwnerVoice.lastError, print);
        short[] other = say("Please open the calculator and set an alarm for seven in the morning.");
        float[] again = OwnerVoice.voiceprint(ctx, other, other.length);
        assertNotNull(again);
        float same = 0;
        for (int i = 0; i < print.length; i++) same += print[i] * again[i];
        report("voice_id_same_voice_pct", Math.round(same * 100));
        assertTrue("the same voice didn't match itself: " + same, same > 0.5f);
    }

    /** The whole way a reply is spoken, through the phone's sound output: true means that sound was really made and played. */
    @Test public void myVoiceIsPlayed() throws Exception {
        assertTrue("the test voice isn't on the phone", MyVoice.installed(ctx));
        CountDownLatch done = new CountDownLatch(1);
        boolean[] ok = {false};
        MyVoice.speak(ctx, "Good morning Boss.", 1f, r -> { ok[0] = r; done.countDown(); });
        assertTrue("the reply never finished", done.await(60, TimeUnit.SECONDS));
        assertTrue("nothing was played in \"my voice\"", ok[0]);
        MyVoice.release();
    }
}
