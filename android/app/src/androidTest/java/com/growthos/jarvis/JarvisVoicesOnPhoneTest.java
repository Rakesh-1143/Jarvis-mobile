package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.os.Bundle;
import android.os.Debug;
import android.os.SystemClock;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Jarvis's ready voices on a (virtual) phone, with the files the owner gets and Jarvis's own small speech library: they are
 * downloaded and checked, what they say is understood by fast listening, they play, stop at once and are let go when idle.
 */
@RunWith(AndroidJUnit4.class)
public class JarvisVoicesOnPhoneTest {
    private final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();

    private static void report(String key, long value) {
        Bundle b = new Bundle();
        b.putString("jarvis-perf", key + "=" + value);
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
    }

    @Before public void getTheVoices() throws Exception {
        WakeWordService.prefs(ctx).edit().putString(JarvisVoice.KEY, "james").remove(JarvisVoice.KEY_EACH).remove(JarvisVoice.KEY_OTHERS).apply();
        if (VoicePack.installed(ctx)) return;
        CountDownLatch done = new CountDownLatch(1);
        String[] err = {null};
        long t = SystemClock.elapsedRealtime();
        JarvisVoice.download(ctx, e -> { err[0] = e; done.countDown(); });
        Assume.assumeTrue("the download took too long", done.await(8, TimeUnit.MINUTES));
        Assume.assumeTrue("the download failed: " + err[0], err[0] == null);
        report("voices_download_ms", SystemClock.elapsedRealtime() - t);
        assertTrue(VoicePack.installed(ctx));
    }

    @After public void quiet() { JarvisVoice.stop(); WakeWordService.prefs(ctx).edit().remove(JarvisVoice.KEY).apply(); }

    /** What an answer came to: "all", "cut" or "rest: " and the words. Waits for it. */
    private static final class End implements JarvisVoice.Said {
        private final CountDownLatch done = new CountDownLatch(1);
        private volatile String how;
        private int ends;
        private void end(String h) { how = h; ends++; done.countDown(); }
        @Override public void all() { end("all"); }
        @Override public void rest(String words) { end("rest: " + words); }
        @Override public void cut() { end("cut"); }
        String wait(int seconds) throws InterruptedException { assertTrue("the answer never ended", done.await(seconds, TimeUnit.SECONDS)); Thread.sleep(150); assertEquals("it ended more than once", 1, ends); return how; }
    }

    /** 44.1 kHz floats as 16 kHz sound for fast listening, with quiet around them. */
    private static short[] forEars(float[] f) {
        int n = (int) (f.length * 160L / 441);
        short[] out = new short[n + 2 * FastEars.SAMPLE_RATE];
        for (int i = 0; i < n; i++) {
            int a = (int) (i * 441L / 160), b = Math.min(f.length, (int) ((i + 1) * 441L / 160));
            float sum = 0;
            for (int k = a; k < b; k++) sum += f[k];
            out[FastEars.SAMPLE_RATE + i] = (short) (Math.max(-1f, Math.min(1f, sum / Math.max(1, b - a) * 2)) * 32767);
        }
        return out;
    }

    @Test public void everyVoiceIsUnderstood() throws Exception {
        JarvisVoice.release();
        Thread.sleep(300);
        long t = SystemClock.elapsedRealtime();
        VoiceModel m = JarvisVoice.model(ctx);
        assertNotNull("the voice engine didn't load: a part is missing in the small library", m);
        report("voices_load_ms", SystemClock.elapsedRealtime() - t);
        if (!FastEars.installed(ctx)) {
            CountDownLatch done = new CountDownLatch(1);
            FastEars.download(ctx, e -> done.countDown());
            Assume.assumeTrue("no listening model", done.await(6, TimeUnit.MINUTES) && FastEars.installed(ctx));
        }
        long work = 0;
        double speech = 0;
        for (VoiceList.Voice v : VoiceList.ALL) {
            long t0 = SystemClock.elapsedRealtime();
            float[] f = m.say("Please open the calculator and set an alarm for seven in the morning.", "en", JarvisVoice.style(ctx, m, v.id), 1f, VoiceModel.ROUNDS, () -> false);
            work += SystemClock.elapsedRealtime() - t0;
            speech += f.length / (double) VoiceModel.RATE;
            FastEars.Session s = new FastEars.Session(FastEars.recognizer(ctx));
            short[] pcm = forEars(f);
            for (int i = 0; i + WakeWordEngine.CHUNK <= pcm.length; i += WakeWordEngine.CHUNK) s.prime(java.util.Arrays.copyOfRange(pcm, i, i + WakeWordEngine.CHUNK));
            String heard = s.everything();
            s.close();
            assertTrue(v.name + " was heard as \"" + heard + "\"", heard.contains("calculator") && heard.contains("alarm") && heard.contains("morning"));
        }
        report("voices_work_per_second_ms", Math.round(work / speech));
    }

    @Test public void anAnswerIsPlayedInThreeVoicesAndStopsAtOnce() throws Exception {
        End end = new End();
        long t = SystemClock.elapsedRealtime();
        JarvisVoice.speak(ctx, "Okay Boss, Ravi wrote: " + Quoted.by("Ravi", "I am on my way.") + " It costs ₹250.", 1f, "lily", end);
        assertTrue("he is talking from the first moment on", JarvisVoice.talking());
        assertEquals("all", end.wait(90));
        report("voices_answer_ms", SystemClock.elapsedRealtime() - t);
        assertFalse(JarvisVoice.talking());

        End cut = new End();
        JarvisVoice.speak(ctx, "This is a very long answer. It goes on and on, sentence after sentence. Nobody wants to hear all of it. That is why it can be stopped.", 1f, "james", cut);
        Thread.sleep(2500);
        long t0 = SystemClock.elapsedRealtime();
        JarvisVoice.stop();
        assertEquals("cut", cut.wait(10));
        report("voices_stop_ms", SystemClock.elapsedRealtime() - t0 - 150);

        End old = new End(), now = new End();
        JarvisVoice.speak(ctx, "The old answer, which is not finished yet when the new one comes.", 1f, "james", old);
        JarvisVoice.speak(ctx, "The new one.", 1f, "sarah", now);
        assertEquals("cut", old.wait(60));
        assertEquals("all", now.wait(60));
    }

    /** The engine can't read Telugu: a Telugu answer is for the phone's voice, and so is the rest of an English one from its first Telugu word on. */
    @Test public void teluguIsForThePhonesVoice() throws Exception {
        End all = new End(), some = new End();
        JarvisVoice.speak(ctx, "Okay Boss, వర్షం పడుతోంది.", 1f, "james", all);
        assertEquals("rest: Okay Boss, వర్షం పడుతోంది.", all.wait(60));
        JarvisVoice.speak(ctx, "Here it is, Boss. The Telugu word for rain is వర్షం. Take an umbrella with you today.", 1f, "james", some);
        assertEquals("rest: The Telugu word for rain is వర్షం. Take an umbrella with you today.", some.wait(60));
    }

    /** The owner's own voice comes as a file in Supertonic's own layout; here one of the ready voices is written as such a file. */
    @Test public void theOwnersVoiceFileIsUsed() throws Exception {
        VoiceStyle s = JarvisVoice.style(ctx, JarvisVoice.model(ctx), "daniel");
        JSONArray tone = new JSONArray(), pace = new JSONArray();
        for (float x : s.tone) tone.put(x);
        for (float x : s.pace) pace.put(x);
        String json = new JSONObject().put("style_ttl", new JSONObject().put("data", tone)).put("style_dp", new JSONObject().put("data", pace)).toString();
        assertEquals("this is not a voice file for Jarvis", JarvisVoice.addMine(ctx, new ByteArrayInputStream("{}".getBytes(StandardCharsets.UTF_8)), "x"));
        assertNull(JarvisVoice.addMine(ctx, new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)), "my voice"));
        WakeWordService.prefs(ctx).edit().putString(JarvisVoice.KEY, JarvisVoice.MINE).apply();
        assertEquals(JarvisVoice.MINE, JarvisVoice.picked(ctx));
        End end = new End();
        JarvisVoice.speak(ctx, "Hello Boss, this is your own voice.", 1f, end);
        assertEquals("all", end.wait(60));
        JarvisVoice.removeMine(ctx);
        assertEquals("the phone's voice again", JarvisVoice.PHONE, JarvisVoice.picked(ctx));
    }

    @Test public void theEngineIsLetGoWhenIdle() throws Exception {
        JarvisVoice.release();
        Thread.sleep(300);
        long before = Debug.getPss();
        assertNotNull(JarvisVoice.model(ctx));
        End end = new End();
        JarvisVoice.speak(ctx, "How much memory does it take to say this sentence, Boss?", 1f, "james", end);
        assertEquals("all", end.wait(60));
        report("voices_memory_kb", Debug.getPss() - before);
        assertTrue(JarvisVoice.loaded());
        JarvisVoice.releaseIfIdle();
        assertFalse("still loaded although nobody talks", JarvisVoice.loaded());
        report("voices_memory_kept_kb", Debug.getPss() - before);
    }
}
