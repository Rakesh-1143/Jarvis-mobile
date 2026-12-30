package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Random;
import org.junit.Test;

/** Telling two voices apart by the parts of their range, on plain tones and noises. */
public class TalkEchoTest {
    private static short[] tone(double hz, double db, int samples, int rate) {
        short[] s = new short[samples];
        for (int i = 0; i < samples; i++) s[i] = (short) Math.round(32767 * Math.pow(10, db / 20) * Math.sin(2 * Math.PI * hz * i / rate));
        return s;
    }

    private static short[] mix(short[]... all) {
        short[] s = new short[all[0].length];
        for (short[] a : all) for (int i = 0; i < s.length; i++) s[i] += a[i];
        return s;
    }

    private static byte[] bytes(short[] s) {
        byte[] b = new byte[s.length * 2];
        for (int i = 0; i < s.length; i++) { b[2 * i] = (byte) s[i]; b[2 * i + 1] = (byte) (s[i] >> 8); }
        return b;
    }

    private static int loudest(float[] db) { int l = 0; for (int b = 1; b < db.length; b++) if (db[b] > db[l]) l = b; return l; }

    @Test public void aToneIsInItsPartAndAsLoudAsItIs() {
        float[] low = SoundBands.of(tone(400, -20, 1280, 16000)), high = SoundBands.of(tone(4000, -20, 1280, 16000));
        assertEquals("375 to 500 Hz", 1, loudest(low));
        assertEquals("3.3 to 4.2 kHz", 9, loudest(high));
        assertEquals(-20, high[9], 2.5);
        assertTrue("and nowhere else", high[2] < -60 && low[8] < -60);
    }

    @Test public void bothRatesAreMeasuredAlike() {
        float[] a = SoundBands.of(tone(1500, -30, 1280, 16000)), b = SoundBands.of24k(bytes(tone(1500, -30, 1920, 24000)), 0, 3840);
        assertEquals(loudest(a), loudest(b));
        assertEquals(a[loudest(a)], b[loudest(b)], 1);
        for (float db : SoundBands.of24k(new byte[3840], 0, 3840)) assertEquals("silence", SoundBands.NONE, db, 0);
        for (float db : SoundBands.of(new short[0])) assertEquals("nothing", SoundBands.NONE, db, 0);
        assertEquals("a part of the sound", b[loudest(b)], SoundBands.of24k(bytes(tone(1500, -30, 1920, 24000)), 960, 1920)[loudest(b)], 1);
    }

    /** Jarvis hums at four heights, 20 dB quieter in the microphone than it is played; the owner at four others. */
    private final double[] jarvis = {300, 900, 2300, 4600}, owner = {440, 1300, 3000, 6000};
    private final TalkEcho echo = new TalkEcho();

    private static short[] hum(double[] hz, double db) {
        short[][] all = new short[hz.length][];
        for (int i = 0; i < hz.length; i++) all[i] = tone(hz[i], db, 1280, 16000);
        return mix(all);
    }

    private final Random random = new Random(3);

    private short[] air() {
        short[] s = new short[1280];
        for (int i = 0; i < s.length; i++) s[i] = (short) Math.round(random.nextGaussian() * 30); // -61 dB
        return s;
    }

    private boolean over(double ownerDb) { return over(owner, ownerDb, 0); }

    private boolean over(double[] who, double db, float volume) {
        float[] played = SoundBands.of(hum(jarvis, -20));
        echo.hear(mix(air(), hum(jarvis, -40 + volume), hum(who, db)));
        return echo.owner(played, volume, -30);
    }

    private void room() { for (int i = 0; i < 20; i++) echo.hear(air()); }

    @Test public void aVoiceIsHeardUnderALouderOne() {
        room();
        for (int i = 0; i < 40; i++) assertFalse(over(-80));
        assertFalse("one loud moment is a cup put down", over(-45));
        for (int i = 0; i < 4; i++) assertFalse(over(-80));
        assertFalse(over(-45) | over(-45));
        assertTrue("quieter than Jarvis, but clearly another voice", over(-45));
    }

    @Test public void theFirstHalfSecondOnlyTeaches() {
        room();
        for (int i = 0; i < TalkEcho.LEARN + 2; i++) assertFalse(over(-45));
        assertTrue("then a voice in other parts is not Jarvis's, even one that was there all the time", over(-45));
    }

    @Test public void aQuietPhoneIsNoReasonToMissTheOwner() {
        room();
        for (int i = 0; i < 20; i++) assertFalse(over(jarvis, -90, -15)); // Jarvis arrives at -55 dB
        assertFalse(over(jarvis, -42, -15) | over(jarvis, -42, -15));
        assertTrue("13 dB louder than Jarvis, in the same parts", over(jarvis, -42, -15));
    }

    @Test public void afterMistakesItAsksForMoreButStillHears() {
        room();
        for (int i = 0; i < 20; i++) over(-80);
        assertFalse(over(-54) | over(-54));
        assertTrue("a soft voice", over(-54));
        for (int i = 0; i < 9; i++) echo.mistaken();
        echo.begin();
        for (int i = 0; i < 6; i++) assertFalse("not after it was wrong so often", over(-54));
        echo.begin();
        assertFalse(over(-35) | over(-35));
        assertTrue(over(-35));
    }

    @Test public void someoneFarAwayIsNotTheOwner() {
        room();
        for (int i = 0; i < 9; i++) echo.hearOwner(-10);
        echo.ownerDone();
        for (int i = 0; i < 20; i++) over(-80);
        for (int i = 0; i < 9; i++) assertFalse("20 dB quieter than the owner was", over(-45));
    }

    @Test public void silenceFromTheSpeakerTeachesNothing() {
        room();
        float[] silence = new float[SoundBands.COUNT];
        Arrays.fill(silence, SoundBands.NONE);
        for (int i = 0; i < 30; i++) { echo.hear(air()); assertFalse(echo.owner(silence, 0, -70)); }
        for (int i = 0; i < 40; i++) assertFalse("its first real words", over(-80));
    }
}
