package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.Test;

public class SpeakerCheckTest {
    private static final int DIM = 192;

    /** A made-up voice: a fixed direction plus some wobble per recording, like real voiceprints of one person. */
    private static float[] voice(long who, long take, float wobble) {
        Random base = new Random(who), noise = new Random(who * 1000 + take);
        float[] v = new float[DIM];
        for (int i = 0; i < DIM; i++) v[i] = (float) base.nextGaussian() + wobble * (float) noise.nextGaussian();
        return v;
    }

    private static List<float[]> enroll(long who, int n, float wobble) {
        List<float[]> out = new ArrayList<>();
        for (int k = 0; k < n; k++) out.add(voice(who, k, wobble));
        return out;
    }

    @Test public void cosineBasics() {
        float[] a = {1, 0, 0}, b = {0, 2, 0}, c = {3, 0, 0};
        assertEquals(1f, SpeakerCheck.cosine(a, c), 1e-6);
        assertEquals(0f, SpeakerCheck.cosine(a, b), 1e-6);
        assertEquals(0f, SpeakerCheck.cosine(a, new float[3]), 1e-6); // silence-like zero vector
        assertEquals(0f, SpeakerCheck.cosine(a, new float[]{1, 0}), 1e-6); // different models
        assertEquals(0f, SpeakerCheck.cosine(null, a), 1e-6);
    }

    @Test public void unitHasLengthOne() {
        float[] u = SpeakerCheck.unit(new float[]{3, 4});
        assertEquals(0.6f, u[0], 1e-6);
        assertEquals(0.8f, u[1], 1e-6);
        assertArrayEquals(new float[2], SpeakerCheck.unit(new float[2]), 0f);
    }

    @Test public void theOwnerPassesAndSomeoneElseDoesNot() {
        SpeakerCheck.Profile p = new SpeakerCheck.Profile(enroll(7, 6, 0.6f), SpeakerCheck.Level.NORMAL);
        float me = p.score(voice(7, 99, 0.6f)), other = p.score(voice(8, 99, 0.6f));
        assertTrue("owner " + me, SpeakerCheck.isOwner(me, p.threshold));
        assertFalse("other " + other, SpeakerCheck.isOwner(other, p.threshold));
        for (long who = 20; who < 40; who++) assertFalse(SpeakerCheck.isOwner(p.score(voice(who, 1, 0.6f)), p.threshold));
    }

    @Test public void strictnessOrdersTheThresholds() {
        List<float[]> s = enroll(3, 6, 0.3f); // a steady voice: every level's own value is reachable
        assertEquals(SpeakerCheck.RELAXED, SpeakerCheck.threshold(s, SpeakerCheck.Level.RELAXED), 1e-6);
        assertEquals(SpeakerCheck.NORMAL, SpeakerCheck.threshold(s, SpeakerCheck.Level.NORMAL), 1e-6);
        assertEquals(SpeakerCheck.STRICT, SpeakerCheck.threshold(s, SpeakerCheck.Level.STRICT), 1e-6);
    }

    @Test public void theThresholdStaysBelowWhatTheOwnersOwnSamplesReach() {
        List<float[]> s = enroll(5, 6, 1.6f); // noisy enrollment: the samples are not very alike
        float[] self = SpeakerCheck.selfScores(s);
        float thr = SpeakerCheck.threshold(s, SpeakerCheck.Level.STRICT);
        int passing = 0;
        for (float x : self) if (x >= thr) passing++;
        assertTrue("threshold " + thr, thr < SpeakerCheck.STRICT);
        assertTrue(passing >= self.length - 1); // all but at most the one ignored worst take
        assertTrue(thr >= SpeakerCheck.FLOOR);
    }

    @Test public void oneBadTakeDoesNotLoosenTheCheck() {
        List<float[]> s = enroll(11, 5, 0.3f);
        s.add(voice(12, 0, 0.3f)); // someone else, or a cough, got recorded
        assertEquals(SpeakerCheck.NORMAL, SpeakerCheck.threshold(s, SpeakerCheck.Level.NORMAL), 1e-6);
    }

    @Test public void neverBelowTheFloor() {
        List<float[]> s = new ArrayList<>();
        for (long who = 0; who < 4; who++) s.add(voice(100 + who, 0, 0f)); // four unrelated voices
        assertEquals(SpeakerCheck.FLOOR, SpeakerCheck.threshold(s, SpeakerCheck.Level.NORMAL), 1e-6);
    }

    @Test public void afterTheOwnersWakeOnlyAClearlyDifferentVoiceIsTurnedAway() {
        assertTrue(SpeakerCheck.commandOk(0.35f, 0.40f, true));
        assertFalse(SpeakerCheck.commandOk(0.25f, 0.40f, true));
        assertFalse(SpeakerCheck.commandOk(0.35f, 0.40f, false)); // conversation mode: full score needed
        assertTrue(SpeakerCheck.commandOk(0.40f, 0.40f, false));
    }

    @Test public void aLoudRoomLowersTheBarALittle() {
        int wake = 16000; // about 1 s of voice, like "Hey Jarvis"
        assertEquals(0.35f, SpeakerCheck.needed(0.35f, -20f, -50f, wake), 1e-6); // 30 dB above the room: full bar
        assertEquals(0.31f, SpeakerCheck.needed(0.35f, -30f, -40f, wake), 1e-6); // 10 dB: loud room
        assertEquals(SpeakerCheck.FLOOR, SpeakerCheck.needed(0.22f, -30f, -40f, wake), 1e-6); // never under the floor
        assertEquals(0.35f, SpeakerCheck.needed(0.35f, -30f, -90f, wake), 1e-6); // room level unknown: full bar
        assertEquals(0.35f, SpeakerCheck.needed(0.35f, -90f, -40f, wake), 1e-6); // no voice measured: full bar
    }

    @Test public void aLongCommandNeedsAHigherScore() {
        assertEquals(0.40f, SpeakerCheck.needed(0.35f, -20f, -50f, 48000), 1e-6); // 3 s of voice
        assertEquals(0.36f, SpeakerCheck.needed(0.35f, -30f, -40f, 48000), 1e-6); // 3 s in a loud room
    }

    @Test public void levelsParseAndCycle() {
        assertEquals(SpeakerCheck.Level.NORMAL, SpeakerCheck.level(null));
        assertEquals(SpeakerCheck.Level.NORMAL, SpeakerCheck.level("nonsense"));
        assertEquals(SpeakerCheck.Level.STRICT, SpeakerCheck.level("STRICT"));
        SpeakerCheck.Level l = SpeakerCheck.Level.NORMAL;
        l = SpeakerCheck.next(l); assertEquals(SpeakerCheck.Level.STRICT, l);
        l = SpeakerCheck.next(l); assertEquals(SpeakerCheck.Level.RELAXED, l);
        l = SpeakerCheck.next(l); assertEquals(SpeakerCheck.Level.NORMAL, l);
    }

    // ---------- sound ----------

    private static short[] tone(int chunks, int amp, int chunk) {
        short[] s = new short[chunks * chunk];
        for (int i = 0; i < s.length; i++) s[i] = (short) (amp * Math.sin(i * 0.3));
        return s;
    }

    @Test public void voicedKeepsSpeechAndDropsTheQuietParts() {
        int c = 1280;
        short[] quiet = tone(10, 30, c), loud = tone(6, 6000, c);
        short[] clip = new short[quiet.length * 2 + loud.length];
        System.arraycopy(quiet, 0, clip, 0, quiet.length);
        System.arraycopy(loud, 0, clip, quiet.length, loud.length);
        System.arraycopy(quiet, 0, clip, quiet.length + loud.length, quiet.length);
        short[] v = SpeakerCheck.voiced(clip, clip.length, c);
        assertEquals(loud.length, v.length);
        assertEquals(0, SpeakerCheck.voiced(tone(10, 30, c), 10 * c, c).length); // only room hum: nothing stands out
        assertEquals(0, SpeakerCheck.voiced(new short[100], 100, c).length);     // shorter than a chunk
    }

    @Test public void loudness() {
        assertEquals(-90f, SpeakerCheck.db(new short[1280], 0, 1280), 1e-3);
        short[] full = new short[1280];
        java.util.Arrays.fill(full, (short) 16384);
        assertEquals(-6.02f, SpeakerCheck.db(full, 0, 1280), 0.05);
    }

    @Test public void nearVoiceMustBeClearlyLouderThanTheRoom() {
        assertTrue(SpeakerCheck.nearVoice(-20f, -45f, SpeakerCheck.NEAR_MARGIN_DB));  // talking into the phone
        assertFalse(SpeakerCheck.nearVoice(-38f, -45f, SpeakerCheck.NEAR_MARGIN_DB)); // someone across a loud room
        assertTrue(SpeakerCheck.nearVoice(-60f, -90f, SpeakerCheck.NEAR_MARGIN_DB));  // room level not known yet
    }

    // ---------- saving ----------

    @Test public void savedVoiceprintsComeBackTheSame() throws Exception {
        List<float[]> s = enroll(1, 4, 0.5f);
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        SpeakerCheck.write(new DataOutputStream(b), s);
        List<float[]> back = SpeakerCheck.read(new DataInputStream(new ByteArrayInputStream(b.toByteArray())));
        assertEquals(4, back.size());
        for (int k = 0; k < 4; k++) assertArrayEquals(s.get(k), back.get(k), 0f);
    }

    @Test public void aFileFromAnotherVersionIsIgnored() throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        DataOutputStream o = new DataOutputStream(b);
        o.writeInt(99); o.writeInt(1); o.writeInt(3);
        assertNull(SpeakerCheck.read(new DataInputStream(new ByteArrayInputStream(b.toByteArray()))));
        b.reset();
        o.writeInt(SpeakerCheck.FORMAT); o.writeInt(1_000_000); o.writeInt(3); // broken count
        assertNull(SpeakerCheck.read(new DataInputStream(new ByteArrayInputStream(b.toByteArray()))));
    }

    // ---------- the sound "Hey Jarvis" is checked on ----------

    @Test public void prerollTailIsTheNewestSoundInOrder() {
        Preroll p = new Preroll(2);
        for (short i = 1; i <= 5; i++) p.add(new short[]{i, (short) -i});
        assertArrayEquals(new short[]{4, -4, 5, -5}, p.tail(2));
        assertArrayEquals(new short[]{1, -1, 2, -2, 3, -3, 4, -4, 5, -5}, p.tail(20)); // fewer kept than asked
        for (int i = 0; i < Preroll.CHUNKS + 3; i++) p.add(new short[]{(short) i, 0}); // wraps around the ring
        short[] t = p.tail(3);
        assertArrayEquals(new short[]{(short) (Preroll.CHUNKS), 0, (short) (Preroll.CHUNKS + 1), 0, (short) (Preroll.CHUNKS + 2), 0}, t);
        p.clear();
        assertEquals(0, p.tail(5).length);
    }

    private static short[] clip(int loudChunks, int quietChunks) {
        short[] pcm = new short[(loudChunks + quietChunks) * 1280];
        Random r = new Random(7);
        for (int i = 0; i < loudChunks * 1280; i++) pcm[i] = (short) (r.nextGaussian() * 6000);
        for (int i = loudChunks * 1280; i < pcm.length; i++) pcm[i] = (short) (r.nextGaussian() * 30);
        return pcm;
    }

    @Test public void tooLittleVoiceCantBeJudgedSoItIsNotLetThrough() {
        short[] quick = clip(3, 17); // 0.24 s of voice in 1.6 s
        assertTrue(SpeakerCheck.tooShortToJudge(quick, quick.length, 1280));
        short[] full = clip(10, 10); // 0.8 s of voice
        assertFalse(SpeakerCheck.tooShortToJudge(full, full.length, 1280));
        short[] silence = clip(0, 20);
        assertFalse(SpeakerCheck.tooShortToJudge(silence, silence.length, 1280));
        // The "too short" score fails every check on its own.
        assertFalse(SpeakerCheck.commandOk(SpeakerCheck.TOO_SHORT, 0.35f, true));
        assertFalse(SpeakerCheck.isOwner(SpeakerCheck.TOO_SHORT, 0.20f));
    }
}
