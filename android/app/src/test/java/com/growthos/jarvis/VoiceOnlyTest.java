package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.Random;
import org.junit.Test;

/** What of the translation service's endless sound is a voice. */
public class VoiceOnlyTest {
    /** The service sends a quarter of a second at a time. */
    private static final int FRAME = 250 * 48;
    private final Random random = new Random(11);
    private final VoiceOnly sieve = new VoiceOnly();

    /** ms of noise that is so loud (16-bit units), 24 kHz. */
    private byte[] noise(int ms, double loud) {
        byte[] b = new byte[ms * 48];
        for (int i = 0; i < b.length; i += 2) { int v = (int) Math.round(random.nextGaussian() * loud); b[i] = (byte) v; b[i + 1] = (byte) (v >> 8); }
        return b;
    }

    /** A spoken clip as the service would send it. */
    private static byte[] spoken(String clip, double loud) throws Exception {
        short[] s = VoiceLevelTest.clip(clip);
        byte[] b = new byte[s.length / 2 * 3 * 2];
        for (int i = 0; i < b.length / 2; i++) { int v = (int) (s[i * 2 / 3] * loud); b[2 * i] = (byte) v; b[2 * i + 1] = (byte) (v >> 8); }
        return b;
    }

    private static byte[] join(byte[]... all) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (byte[] b : all) o.write(b, 0, b.length);
        return o.toByteArray();
    }

    private byte[] hear(byte[] all, int piece) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (int at = 0; at < all.length; at += piece) { byte[] v = sieve.hear(Arrays.copyOfRange(all, at, Math.min(all.length, at + piece))); o.write(v, 0, v.length); }
        return o.toByteArray();
    }

    private static double energy(byte[] b) { double l = VoiceOnly.loudness(b); return l * l * b.length; }

    @Test public void silenceIsNoVoice() {
        assertEquals("digital silence", 0, hear(new byte[60_000 * 48], FRAME).length);
        assertEquals("the noise that is mixed into silence", 0, hear(noise(60_000, 3), FRAME).length);
        assertFalse(sieve.talking());
        assertEquals("nothing at all", 0, sieve.hear(new byte[0]).length);
    }

    @Test public void aCrackleIsNoVoice() {
        for (int i = 0; i < 40; i++) {
            assertEquals(0, hear(join(new byte[190 * 48], noise(45, 2000), new byte[265 * 48]), FRAME).length);
            assertFalse(sieve.talking());
        }
    }

    /** A hum that never pauses would make the translator believe that it is speaking, for ever. */
    @Test public void aSteadyNoiseIsNoVoice() {
        hear(noise(4000, 300), FRAME); // at its beginning nobody can tell
        assertEquals(0, hear(noise(20_000, 300), FRAME).length);
        assertFalse(sieve.talking());
    }

    @Test public void allOfAVoiceComesOut() throws Exception {
        for (double loud : new double[]{1, 0.15}) for (String clip : new String[]{"speech_hello", "speech_time", "speech_amma", "speech_torch", "speech_youtube"}) {
            byte[] v = spoken(clip, loud), out = hear(join(new byte[1300 * 48], v, new byte[2000 * 48]), FRAME);
            assertTrue(clip + ": what is cut off is silence", energy(out) > 0.995 * energy(v));
            assertTrue(clip + ": and little silence is left around it: " + (out.length - v.length) / 48 + " ms more", out.length < v.length + 400 * 48);
            assertFalse(sieve.talking());
        }
    }

    @Test public void aVoiceOverANoiseFloor() throws Exception {
        byte[] v = spoken("speech_time", 1), all = join(v, new byte[1000 * 48], v, new byte[1000 * 48]);
        byte[] floor = noise(all.length / 48, 60);
        for (int i = 0; i < all.length; i += 2) { int s = (short) (all[i] & 255 | all[i + 1] << 8) + (short) (floor[i] & 255 | floor[i + 1] << 8); all[i] = (byte) s; all[i + 1] = (byte) (s >> 8); }
        byte[] out = hear(all, FRAME);
        assertTrue(energy(out) > 1.95 * energy(v));
        assertTrue("the pause between is shorter: " + (all.length - out.length) / 48 + " ms less", out.length < all.length - 800 * 48);
        assertFalse(sieve.talking());
    }

    /** Words keep their rhythm; the voice is over 0.7 s after the last one. */
    @Test public void pauses() {
        byte[] word = noise(400, 3000);
        byte[] out = hear(join(word, new byte[100 * 48], word), FRAME);
        assertTrue("a short pause stays: " + out.length / 48, out.length >= 880 * 48);
        assertTrue(sieve.talking());
        hear(new byte[500 * 48], FRAME);
        assertTrue("it only took a breath", sieve.talking());
        hear(new byte[250 * 48], FRAME);
        assertFalse(sieve.talking());
    }

    /** However the sound is cut up, the same comes out, also in the middle of a sample. */
    @Test public void piecesOfAnySize() throws Exception {
        byte[] all = join(new byte[700 * 48], spoken("speech_hello", 1), new byte[1500 * 48]), once = hear(all, all.length);
        for (int piece : new int[]{1, 7, 961, 4800, FRAME}) {
            sieve.over();
            assertArrayEquals("pieces of " + piece, once, new VoiceOnlyTest().hear(all, piece));
        }
    }

    @Test public void theServiceSaysThatItIsComplete() {
        hear(noise(400, 3000), FRAME);
        assertTrue(sieve.talking());
        sieve.over();
        assertFalse(sieve.talking());
        assertEquals(0, hear(new byte[500 * 48], FRAME).length);
    }
}
