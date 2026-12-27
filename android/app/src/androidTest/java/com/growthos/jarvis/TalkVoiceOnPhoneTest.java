package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.os.Bundle;
import android.os.SystemClock;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.function.BooleanSupplier;

/**
 * Jarvis's voice in real-time talk on Android's own sound system: it starts soon, runs in real time to the last word,
 * knows what comes out of the speaker, and is silent at once when the owner speaks.
 */
@RunWith(AndroidJUnit4.class)
public class TalkVoiceOnPhoneTest {
    private TalkVoice voice;

    @Before public void open() { voice = new TalkVoice(InstrumentationRegistry.getInstrumentation().getTargetContext()); }

    @After public void close() {
        voice.release();
        voice.release(); // twice does no harm
        assertFalse(voice.playing());
    }

    private static boolean until(BooleanSupplier ok, long ms) {
        long end = SystemClock.elapsedRealtime() + ms;
        while (!ok.getAsBoolean()) { if (SystemClock.elapsedRealtime() > end) return false; SystemClock.sleep(5); }
        return true;
    }

    private static void report(String key, long value) {
        Bundle b = new Bundle();
        b.putString("jarvis-perf", key + "=" + value);
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
    }

    /** A 440 Hz tone, handed over in 40 ms parts as the service sends them. */
    private void say(int ms) {
        for (int from = 0; from < ms; from += 40) {
            int n = TalkLine.RATE * Math.min(40, ms - from) / 1000;
            byte[] pcm = new byte[n * 2];
            for (int i = 0; i < n; i++) {
                int v = (int) (8000 * Math.sin(2 * Math.PI * 440 * (from * (long) TalkLine.RATE / 1000 + i) / TalkLine.RATE));
                pcm[2 * i] = (byte) v;
                pcm[2 * i + 1] = (byte) (v >> 8);
            }
            voice.play(pcm);
        }
    }

    private static float loudest(float[] bands) {
        float most = SoundBands.NONE;
        for (float b : bands) most = Math.max(most, b);
        return most;
    }

    @Test public void saysItAllInRealTime() {
        assertFalse(voice.playing());
        long from = SystemClock.elapsedRealtime();
        say(1500);
        assertTrue("nothing came out", until(() -> voice.played() > 0, 2000));
        report("talk_voice_starts_ms", SystemClock.elapsedRealtime() - from);
        assertTrue(until(() -> voice.played() >= 700, 2000));
        assertTrue(voice.playing());
        assertTrue("it doesn't know how loud it is: " + loudest(voice.loudness()), loudest(voice.loudness()) > -40);
        assertTrue("the volume is " + voice.volume(), voice.volume() <= 0 && voice.volume() >= -60);
        assertTrue("it never ended", until(() -> !voice.playing(), 4000));
        long took = SystemClock.elapsedRealtime() - from;
        report("talk_voice_1500_ms", took);
        assertEquals(1500, voice.played(), 25);
        assertTrue("1.5 s of speech took " + took + " ms", took > 1300 && took < 3500);
    }

    @Test public void isSilentAtOnceAndThenSpeaksAgain() {
        say(4000);
        assertTrue(until(() -> voice.played() >= 400, 3000));
        long from = SystemClock.elapsedRealtime();
        voice.stop();
        assertFalse(voice.playing());
        assertEquals(0, voice.played());
        report("talk_voice_stops_ms", SystemClock.elapsedRealtime() - from);
        assertTrue(loudest(voice.loudness()) <= SoundBands.NONE);
        SystemClock.sleep(300);
        assertFalse("the old answer went on", voice.playing());
        say(200); // shorter than the speaker's own buffer: it must come out all the same
        assertTrue("the next answer never came", until(() -> voice.played() >= 200, 3000));
        assertTrue(until(() -> !voice.playing(), 1000));
    }
}
