package com.growthos.jarvis;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * A pretend room for the tests of the live translator: real voice clips for two people, a pretend Google that translates what it hears
 * from the owner (Telugu) and from the other person (Hindi), and a phone whose loudspeaker the microphone hears.
 *
 * The pretend Google does what people measured of the real one: each translation connection sends a quarter of a second of
 * sound four times a second for as long as it is open, silence with a little noise when it has nothing to say; it is some
 * seconds behind the speaker, goes on translating only while sound comes in, and never says that something is complete.
 */
abstract class InterpretRoom {
    static final int CHUNK = WakeWordEngine.CHUNK;
    static final String TELUGU = "మీరు ఎలా ఉన్నారు?", HINDI = "आप कैसे हैं?";

    final VoiceLevel level = new VoiceLevel();
    final Random random = new Random(7);
    final List<Object[]> voices = new ArrayList<>();
    final Speaker speaker = new Speaker();
    final Phone phone = new Phone();
    final List<Google> google = new ArrayList<>();
    Interpret talk;
    int now;
    boolean earphones, aloud = true, ended;
    /** What a new connection does: connects after so many chunks, or is refused. */
    int connects = 3;
    final ArrayDeque<LiveHearing.Why> refuse = new ArrayDeque<>();
    /** How far behind the speaker Google is, in chunks, and its words for what was said (-1 = half of that); how many of the next connections hear everything and translate nothing, and how many hear nothing. */
    int lag = 15, words = -1, mutes, deafs;
    /** Louder than this (mean) is a voice for it. */
    int voiceIs = 60;
    /** What the phone's network takes at once. */
    long waiting;

    /** One pretend connection. */
    final class Google implements Interpret.Line {
        /** up = when it is connected. */
        final int into, since = now, up = now + connects;
        /** News in the order it comes, each with its time and how much sound must have come in until then. */
        final List<Object[]> news = new ArrayList<>();
        final List<Integer> got = new ArrayList<>();
        /** What it still has to say, a quarter of a second at a time. */
        final ArrayDeque<byte[]> voice = new ArrayDeque<>();
        int voiced, silent, finished, sent;
        /** stuck = nothing comes from it any more, not even its silence. */
        boolean closed, mute = mutes-- > 0, deaf = deafs-- > 0, stuck;
        LiveHearing.Why refused = refuse.poll();
        Google(int into) { this.into = into; later(connects, refused == null ? Interpret.News.READY : Interpret.News.lost(refused)); }
        void later(int chunks, Interpret.News n) { news.add(new Object[]{now + chunks, 0, n}); }
        /** Only once so much more sound came in. */
        void driven(int chunks, Interpret.News n) { news.add(new Object[]{now + chunks, got.size() + chunks, n}); }
        @Override public void sound(short[] pcm) {
            assertFalse("nothing goes to a closed connection", closed);
            assertTrue("nothing goes out before it is connected", now >= up);
            double l = 0;
            for (short s : pcm) l += Math.abs(s);
            boolean voice = l / pcm.length > voiceIs;
            got.add(voice ? 1 : l == 0 ? -1 : 0);
            if (voice) { silent = 0; if (++voiced == 5) begins(); } else if (++silent == 8) voiced = 0;
        }
        /** The sentence that is being said now, from the script. */
        void begins() {
            Object[] says = voices.stream().filter(v -> (Integer) v[0] <= now).reduce((a, b) -> b).get();
            String heard = (String) says[2];
            if (heard.isEmpty() || deaf) return; // a noise
            boolean owner = heard.equals(TELUGU);
            driven(words < 0 ? lag / 2 : words, Interpret.News.heard(heard, owner ? "te" : heard.equals(HINDI) ? "hi" : "en"));
            if (mute || into == (owner ? Interpret.OWNER : Interpret.OTHER)) return; // it is in that language already
            String said = owner ? HINDI : TELUGU;
            driven(lag, Interpret.News.said(said.substring(0, 6)));
            driven(lag, Interpret.News.sound(tone(400)));
            driven(lag + 4, Interpret.News.said(said.substring(6)));
            driven(lag + 4, Interpret.News.sound(tone(400)));
            if (into == Interpret.BOTH) driven(lag + 4, Interpret.News.DONE);
        }
        @Override public void finish() { finished++; }
        @Override public Interpret.News next() {
            if (stuck) return null;
            for (Object[] n : news) {
                if ((Integer) n[0] > now || (Integer) n[1] > got.size() && finished == 0) continue;
                news.remove(n);
                Interpret.News is = (Interpret.News) n[2];
                if (into == Interpret.BOTH || is.kind != Interpret.News.Kind.SOUND) return is;
                for (int at = 0; at < is.sound.length; at += FRAME) voice.add(Arrays.copyOfRange(is.sound, at, at + FRAME));
                return next();
            }
            if (into == Interpret.BOTH || now < up + 3 || sent >= (now - up) / 3) return null;
            byte[] frame = new byte[FRAME];
            for (int i = 0; i < FRAME; i += 2) { int v = (int) (random.nextGaussian() * (sent % 9 == 0 ? 20 : sent % 2)); frame[i] = (byte) v; frame[i + 1] = (byte) (v >> 8); }
            sent++;
            return Interpret.News.sound(voice.isEmpty() ? frame : voice.poll());
        }
        @Override public long waiting() { return waiting; }
        @Override public void close() { closed = true; }
        long voiced() { return got.stream().filter(v -> v == 1).count(); }
    }

    /** Bytes of 240 ms of the service's sound. */
    static final int FRAME = 240 * 48;

    /** ms of a loud tone, 24 kHz. */
    static byte[] tone(int ms) {
        byte[] b = new byte[ms * 48];
        for (int i = 0; i < b.length / 2; i++) { int v = (int) (9000 * Math.sin(i * 0.12) * (0.6 + 0.4 * Math.sin(i * 0.002))); b[2 * i] = (byte) v; b[2 * i + 1] = (byte) (v >> 8); }
        return b;
    }

    final class Speaker implements Talk.Voice {
        long left, began = -1, all;
        int stops;
        boolean released, hangs;
        /** How much came between two silences, in ms. */
        final List<Integer> voices = new ArrayList<>();
        @Override public void play(byte[] pcm) {
            if (left == 0) { began = now; voices.add(0); }
            voices.set(voices.size() - 1, voices.get(voices.size() - 1) + pcm.length / 48);
            left += pcm.length;
            all += pcm.length;
        }
        @Override public void stop() { left = 0; stops++; hangs = false; }
        @Override public boolean playing() { return left > 0; }
        @Override public long played() { return 0; }
        @Override public float[] loudness() { return new float[SoundBands.COUNT]; }
        @Override public float volume() { return 0; }
        @Override public void release() { released = true; }
        /** So much was heard: the voice, and little of the silence around it. */
        void said(String what, int ms) { assertTrue(what + ": " + all / 48 + " ms", all / 48 >= ms && all / 48 <= ms + 400 * (1 + ms / 1000)); }
    }

    final class Phone implements Interpret.Host {
        final List<String> shown = new ArrayList<>();
        final List<Interpret.State> states = new ArrayList<>();
        final List<LiveHearing.Why> failed = new ArrayList<>();
        boolean goOn = true, closed;
        String owner = "", other = "";
        /** How often a refused connection can be made in another way. */
        int paragraphs, ways;
        @Override public Interpret.Line open(int into) { Google g = new Google(into); google.add(g); return g; }
        @Override public boolean failed(int into, LiveHearing.Why why, boolean more) { failed.add(why); return more && (why == LiveHearing.Why.REFUSED && ways-- > 0 || why == LiveHearing.Why.DROPPED || why == LiveHearing.Why.NO_CONNECTION || why == LiveHearing.Why.SLOW || why == LiveHearing.Why.SILENT); }
        @Override public boolean earphones() { return earphones; }
        @Override public boolean aloud() { return aloud; }
        @Override public boolean stops(String words) { return InterpretWords.stop(words); }
        @Override public int whose(String words, String language) { Boolean b = InterpretWords.spokenIn(words, language, "te", "hi"); return b == null ? -1 : b ? Interpret.OWNER : Interpret.OTHER; }
        @Override public void words(String a, String b, boolean over) { assertFalse("words don't vanish", a.isEmpty() || b.isEmpty()); owner = a; other = b; if (over) { paragraphs++; shown.add(a + " | " + b); } }
        @Override public void state(Interpret.State s) { states.add(s); }
        @Override public boolean goOn(long quietMs) { return goOn; }
        @Override public void closed() { closed = true; }
        Interpret.State state() { return states.get(states.size() - 1); }
    }

    void begin(boolean one) { talk = new Interpret(phone, speaker, level, () -> now * 80L, one); }

    /** Someone says a clip now, meaning these words; returns the chunk after its last sound. */
    int say(String clip, String words) throws Exception { return say(clip, words, 1); }

    int say(String clip, String words, double loud) throws Exception {
        short[] c = VoiceLevelTest.clip(clip).clone();
        for (int i = 0; i < c.length; i++) c[i] = (short) (c[i] * loud);
        voices.add(new Object[]{now + 1, c, words});
        return now + 1 + c.length / CHUNK;
    }

    void step() {
        now++;
        if (!speaker.hangs) speaker.left = Math.max(0, speaker.left - 80 * 48);
        short[] mic = new short[CHUNK];
        for (int i = 0; i < CHUNK; i++) mic[i] = (short) (random.nextGaussian() * 20 + (speaker.left > 0 && !earphones ? 2500 * Math.sin(i * 0.2) : 0));
        for (Object[] v : voices) {
            short[] c = (short[]) v[1];
            int from = (now - (Integer) v[0]) * CHUNK;
            for (int i = 0; i < CHUNK; i++) if (from + i >= 0 && from + i < c.length) mic[i] += c[from + i];
        }
        level.hear(mic);
        ended |= talk.feed(mic, false);
        if (ended) { talk.close(); }
    }

    void run(int until) { while (now < until && !ended) step(); }

    Google line(int into) { return google.stream().filter(g -> g.into == into).reduce((a, b) -> b).get(); }

    static final String ONE = TELUGU + " | " + HINDI;
}
