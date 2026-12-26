package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HearingNoiseTest {
    /** A 300 Hz tone of the given loudness, with quiet before and after. */
    private static short[] toneWithQuiet(int quiet, int tone, double amp) {
        short[] s = new short[quiet + tone + quiet];
        for (int i = 0; i < tone; i++) s[quiet + i] = (short) Math.round(amp * Math.sin(2 * Math.PI * 300 * i / 16000.0));
        return s;
    }

    @Test public void rmsOfASine() {
        short[] s = toneWithQuiet(0, 16000, 10000);
        assertEquals(10000 / Math.sqrt(2), HearingNoise.rms(s), 20);
        assertEquals(0, HearingNoise.rms(new short[0]), 0);
    }

    @Test public void speechLevelIgnoresSilencePadding() {
        double tight = HearingNoise.speechRms(toneWithQuiet(0, 16000, 8000));
        double padded = HearingNoise.speechRms(toneWithQuiet(32000, 16000, 8000));
        assertEquals(tight, padded, 5);
        assertTrue(HearingNoise.rms(toneWithQuiet(32000, 16000, 8000)) < tight / 2);
    }

    @Test public void mixesAtTheAskedSnr() {
        short[] speech = toneWithQuiet(8000, 24000, 6000);
        short[] noise = HearingNoise.roomNoise(7000, 5); // shorter than the speech: it loops
        for (double snr : new double[]{20, 10, 5, 0}) {
            short[] mixed = HearingNoise.mix(speech, noise, snr);
            assertEquals(speech.length, mixed.length);
            assertEquals("snr " + snr, snr, HearingNoise.snr(speech, mixed), 0.3);
        }
    }

    @Test public void mixClipsInsteadOfWrapping() {
        short[] loud = new short[1600];
        java.util.Arrays.fill(loud, (short) 32000);
        short[] noise = new short[1600];
        for (int i = 0; i < noise.length; i++) noise[i] = (short) (i % 2 == 0 ? 30000 : -30000);
        short[] m = HearingNoise.mix(loud, noise, 0);
        assertEquals(Short.MAX_VALUE, m[0]); // 32000 + 30000 stays at the top instead of wrapping to a negative number
        assertTrue(m[1] < m[0]);
    }

    @Test public void silentNoiseLeavesSpeechAlone() {
        short[] speech = toneWithQuiet(100, 1000, 3000);
        assertArrayEquals(speech, HearingNoise.mix(speech, new short[500], 10));
        assertArrayEquals(speech, HearingNoise.mix(speech, new short[0], 10));
    }

    @Test public void roomNoiseIsRepeatableAndAudible() {
        assertArrayEquals(HearingNoise.roomNoise(2000, 9), HearingNoise.roomNoise(2000, 9));
        assertTrue(HearingNoise.rms(HearingNoise.roomNoise(16000, 9)) > 500);
    }

    @Test public void trimKeepsTheSpeechAndAMargin() {
        short[] s = toneWithQuiet(16000, 8000, 5000);
        short[] t = HearingNoise.trim(s, 1600);
        assertTrue("trimmed to " + t.length, t.length >= 8000 && t.length <= 8000 + 2 * 1600 + 320);
        assertTrue(HearingNoise.hasSpeech(t));
        short[] quiet = new short[16000];
        assertArrayEquals(quiet, HearingNoise.trim(quiet, 1600));
        assertFalse(HearingNoise.hasSpeech(quiet));
    }
}
