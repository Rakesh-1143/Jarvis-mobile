package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.Test;

/**
 * Real-time talk in a pretend room: real voice clips for the owner, a pretend service that answers with another voice, and
 * a phone whose speaker is heard by its own microphone, as loud as the test wants.
 */
public class TalkTest {
    private static final int CHUNK = WakeWordEngine.CHUNK;
    private static final String JARVIS_SAYS = "It is half past seven in the evening, Boss. The sun went down an hour ago, and tomorrow it comes up at half past six. Shall I wake you up then?";

    private final VoiceLevel level = new VoiceLevel();
    private final Random random = new Random(5);
    private final List<Object[]> voices = new ArrayList<>();
    private final Speaker speaker = new Speaker();
    private final Phone phone = new Phone();
    private int now;
    private Talk talk;
    /**
     * The speaker's voice arrives in the microphone this much quieter than it is played (dB) and this much later (ms);
     * a small speaker bends loud sound, and the phone's own echo filter takes away now more, now less of it (up to so many dB).
     */
    private double echoDb = -20, lateMs = 100, bends = 0, wavers = 0, waver;
    /** The phone's volume in dB: the test turns it up and down while Jarvis speaks. */
    private float volume;

    // ---- The room ----

    /** 16 kHz to 24 kHz, 16 bits, low byte first. */
    private static byte[] spoken(String... clips) throws IOException {
        List<short[]> all = new ArrayList<>();
        int n = 0;
        for (String c : clips) { short[] s = VoiceLevelTest.clip(c); all.add(s); n += s.length; }
        short[] in = new short[n];
        int at = 0;
        for (short[] s : all) { System.arraycopy(s, 0, in, at, s.length); at += s.length; }
        byte[] out = new byte[n * 3 / 2 * 2];
        for (int i = 0; i < out.length / 2; i++) {
            double x = i / 1.5;
            int k = (int) x;
            int v = (int) Math.round(in[k] + (x - k) * ((k + 1 < n ? in[k + 1] : in[k]) - in[k]));
            out[2 * i] = (byte) v;
            out[2 * i + 1] = (byte) (v >> 8);
        }
        return out;
    }

    /** The owner says a clip, beginning now, at this loudness; returns the chunk of its last sound. */
    private int say(String clip, double db) throws IOException {
        short[] c = VoiceLevelTest.clip(clip);
        double sum = 0;
        int loud = 0, last = 0;
        for (int i = 0; i + CHUNK <= c.length; i += CHUNK) {
            double s = 0;
            for (int k = i; k < i + CHUNK; k++) s += (double) c[k] * c[k];
            if (s / CHUNK > 300 * 300) { sum += s / CHUNK; loud++; last = i / CHUNK; }
        }
        voices.add(new Object[]{now, c, 32768 * Math.pow(10, db / 20) / Math.sqrt(sum / loud)});
        return now + last;
    }

    /** Plays 80 ms at a time and is heard by the microphone. */
    private final class Speaker implements Talk.Voice {
        final ArrayDeque<byte[]> next = new ArrayDeque<>();
        final ArrayDeque<float[]> loud = new ArrayDeque<>();
        byte[] piece = new byte[0];
        long bytes;
        int at, stops;
        boolean released;
        /** The last second of it as the air has it (16 kHz), the newest last. */
        final double[] air = new double[16000];

        @Override public void play(byte[] pcm) { next.add(pcm); }
        @Override public void stop() { if (playing()) stops++; next.clear(); piece = new byte[0]; at = 0; bytes = 0; }
        @Override public boolean playing() { return !next.isEmpty() || at < piece.length; }
        @Override public long played() { return bytes / 48; }
        @Override public float[] loudness() {
            float[] most = new float[SoundBands.COUNT];
            Arrays.fill(most, SoundBands.NONE);
            for (float[] l : loud) for (int b = 0; b < most.length; b++) most[b] = Math.max(most[b], l[b]);
            return most;
        }
        @Override public float volume() { return volume; }
        @Override public void release() { released = true; }

        void step() {
            byte[] out = new byte[CHUNK * 3];
            int n = 0;
            while (n < out.length) {
                if (at >= piece.length) { if (next.isEmpty()) break; piece = next.poll(); at = 0; }
                int k = Math.min(out.length - n, piece.length - at);
                System.arraycopy(piece, at, out, n, k);
                n += k;
                at += k;
            }
            bytes += n;
            loud.add(SoundBands.of24k(out, 0, out.length));
            if (loud.size() > 5) loud.poll();
            System.arraycopy(air, CHUNK, air, 0, air.length - CHUNK);
            for (int i = 0; i < CHUNK; i++) {
                int k = i * 3 / 2 * 2;
                double v = (short) (out[k] & 255 | out[k + 1] << 8);
                air[air.length - CHUNK + i] = bends == 0 ? v : 32768 * Math.tanh(v * bends / 32768) / bends;
            }
        }
    }

    private short[] microphone() {
        double[] x = new double[CHUNK];
        waver = Math.max(-wavers, Math.min(0, waver + (random.nextDouble() - 0.5) * wavers));
        double noise = 32768 * Math.pow(10, -62 / 20.0), echo = Math.pow(10, (echoDb + volume + waver) / 20);
        for (int i = 0; i < CHUNK; i++) {
            int heard = speaker.air.length - CHUNK + i - (int) (lateMs * 16); // and some of it from the walls later still
            x[i] = random.nextGaussian() * noise + echo * (speaker.air[heard] + 0.4 * speaker.air[heard - 900] + 0.2 * speaker.air[heard - 2100]);
        }
        for (Object[] v : voices) {
            short[] c = (short[]) v[1];
            int from = (now - (Integer) v[0]) * CHUNK;
            for (int i = 0; i < CHUNK; i++) if (from + i >= 0 && from + i < c.length) x[i] += c[from + i] * (Double) v[2];
        }
        short[] out = new short[CHUNK];
        for (int i = 0; i < CHUNK; i++) out[i] = (short) Math.max(-32768, Math.min(32767, Math.round(x[i])));
        return out;
    }

    // ---- The service, and the phone around the talk ----

    /** What the service does with one question: the words it hears, and an answer in words and sound, or a job. */
    private static final class Reply { final String owner, jarvis; final byte[] voice; final Talk.Job job; Reply(String owner, String jarvis, byte[] voice, Talk.Job job) { this.owner = owner; this.jarvis = jarvis; this.voice = voice; this.job = job; } }

    private final class Call implements Talk.Line {
        final String soFar;
        final ArrayDeque<Talk.News> news = new ArrayDeque<>();
        final List<String> done = new ArrayList<>();
        /** What the owner showed, and when; what the other side must answer itself. */
        final List<byte[]> pictures = new ArrayList<>();
        final List<Integer> shownAt = new ArrayList<>();
        final List<Boolean> answers = new ArrayList<>();
        long waiting;
        final List<Integer> sent = new ArrayList<>(), asked = new ArrayList<>();
        final int opened = now;
        int voiced, answerAt = -1, at, readyAfter = 4;
        boolean closed, ready, dead;
        Reply reply;

        Call(String soFar) { this.soFar = soFar; }

        @Override public void sound(short[] pcm) {
            sent.add(now);
            if (VoiceLevel.level(pcm, 0) > -54) voiced++;
            if (reply != null && at > 0 && voiced > 3) { news.add(Talk.News.INTERRUPTED); news.add(Talk.News.DONE); reply = null; }
        }
        @Override public void finish() {
            asked.add(now);
            if (!dead && voiced > 3 && !phone.replies.isEmpty()) { reply = phone.replies.poll(); answerAt = now + 3; at = 0; }
            voiced = 0;
        }
        @Override public void picture(byte[] jpeg) { pictures.add(jpeg); shownAt.add(now); }
        @Override public void done(Talk.Job job, String result, boolean speak) {
            done.add(job.id + ": " + result);
            answers.add(speak);
            if (speak && !phone.replies.isEmpty()) { reply = phone.replies.poll(); answerAt = now + 3; at = 0; }
        }
        @Override public long waiting() { return waiting; }
        @Override public void close() { closed = true; }

        @Override public Talk.News next() {
            if (closed) return null;
            if (!ready && now - opened >= readyAfter) { ready = true; return Talk.News.READY; }
            return news.poll();
        }

        /** Google's side of the next 80 ms: the owner's words first, then the answer much faster than it is spoken. */
        void step() {
            if (reply == null || now < answerAt) return;
            if (now == answerAt) { news.add(Talk.News.owner(reply.owner.substring(0, reply.owner.length() / 2))); news.add(Talk.News.owner(reply.owner.substring(reply.owner.length() / 2))); return; }
            if (reply.job != null) { news.add(Talk.News.job(reply.job)); news.add(Talk.News.DONE); reply = null; return; }
            for (int i = 0; i < 3 && at < reply.voice.length; i++) {
                int end = Math.min(at + 9600, reply.voice.length); // 0.2 s
                news.add(Talk.News.jarvis(reply.jarvis.substring((int) ((long) reply.jarvis.length() * at / reply.voice.length), (int) ((long) reply.jarvis.length() * end / reply.voice.length))));
                news.add(Talk.News.sound(Arrays.copyOfRange(reply.voice, at, end)));
                at = end;
            }
            if (at >= reply.voice.length) { news.add(Talk.News.DONE); reply = null; }
        }
    }

    private final class Phone implements Talk.Host {
        final List<Call> calls = new ArrayList<>();
        final ArrayDeque<Reply> replies = new ArrayDeque<>();
        final List<String> turns = new ArrayList<>(), said = new ArrayList<>(), late = new ArrayList<>();
        final List<LiveHearing.Why> failures = new ArrayList<>();
        int thinking, quiet, retries = 9;
        long after = -1;
        boolean goOn = true;
        /** What the camera sees; null = it is closed. */
        byte[] view;

        @Override public Talk.Line open(String soFar) { Call c = new Call(soFar); calls.add(c); return c; }
        @Override public boolean failed(LiveHearing.Why why, boolean more) { failures.add(why); return more && failures.size() <= retries; }
        @Override public void connected(long ms) { }
        @Override public void worked() { }
        @Override public byte[] look() { return view; }
        @Override public boolean own(String words) { return words.equals("stop live mode"); }
        @Override public void thinking() { thinking++; }
        @Override public void quiet() { quiet++; }
        @Override public void saying(String words, int to) { said.add(words.substring(0, to)); }
        @Override public void late(String owner) { late.add(owner); }
        @Override public void turn(String owner, String jarvis, long afterMs) { turns.add(owner + " / " + jarvis); after = afterMs; }
        @Override public boolean goOn(long quietMs) { return goOn; }
        Call line() { return calls.get(calls.size() - 1); }
    }

    private void start() {
        talk = new Talk(phone, speaker, level, () -> now * 80L);
        run(20);
        talk.begin(null, null);
    }

    /** 80 ms; true when the listen is over. */
    private boolean step() {
        now++;
        phone.line().step();
        short[] pcm = microphone();
        level.hear(pcm);
        speaker.step();
        return listening && talk.feed(pcm, false);
    }

    private boolean listening;

    /** Lets the room be for some chunks, before the listen begins. */
    private void run(int chunks) { listening = false; for (int i = 0; i < chunks; i++) step(); listening = true; }

    /** Goes on for so many chunks; the listen must not end. */
    private void go(int chunks) { for (int i = 0; i < chunks; i++) assertFalse("the talk ended at " + now, step()); }

    /** Goes on until Jarvis speaks; returns the chunk. */
    private int untilJarvisSpeaks() { for (int i = 0; i < 120; i++) { if (speaker.playing()) return now; go(1); } throw new AssertionError("no answer"); }

    private void untilQuiet() { for (int i = 0; i < 400 && (speaker.playing() || phone.quiet == quietBefore); i++) go(1); assertFalse("still talking", speaker.playing()); quietBefore = phone.quiet; }

    private int quietBefore;

    private void reply(String owner, String jarvis, String... clips) throws IOException { phone.replies.add(new Reply(owner, jarvis, spoken(clips), null)); }

    // ---- What the talk must do ----

    @Test public void aQuestionIsAnsweredByVoiceWithinASecond() throws Exception {
        start();
        go(30);
        assertEquals("nothing is sent while the room is quiet", 0, phone.line().sent.size());
        reply("Jarvis, what time is it?", JARVIS_SAYS, "speech_amma", "speech_youtube", "speech_torch");
        int from = now, end = say("speech_time", -28), spoke = untilJarvisSpeaks();
        Call c = phone.line();
        assertEquals("one connection", 1, phone.calls.size());
        assertTrue("from just before the voice", c.sent.get(0) - from <= 6);
        assertEquals("asked for the answer after a short pause", Talk.PAUSE, c.asked.get(0) - end, 2);
        assertTrue("answered " + (spoke - end) * 80 + " ms after the last word", spoke - end <= 14);
        assertEquals(1, phone.thinking);
        assertEquals("the owner's words, for the screen", "Jarvis, what time is it?", talk.text());
        int sent = c.sent.size();
        untilQuiet();
        assertEquals("nothing is sent while Jarvis speaks", sent, c.sent.size());
        assertEquals(1, phone.turns.size());
        assertEquals("Jarvis, what time is it? / " + JARVIS_SAYS, phone.turns.get(0));
        assertTrue("about a second: " + phone.after, phone.after > 500 && phone.after <= 1200);
        assertEquals("all the owner's words came before the answer", Arrays.asList(), phone.late);
        assertEquals("the words follow the voice to the end", JARVIS_SAYS, phone.said.get(phone.said.size() - 1));
        assertTrue("word by word", phone.said.size() > 40);
        for (int i = 1; i < phone.said.size(); i++) assertTrue(phone.said.get(i).startsWith(phone.said.get(i - 1)));

        reply("And who is Amma?", "Your mother, Boss.", "speech_hello");
        go(10);
        say("speech_amma", -30);
        untilJarvisSpeaks();
        untilQuiet();
        assertEquals("And who is Amma? / Your mother, Boss.", phone.turns.get(1));
        assertEquals("still the same connection", 1, phone.calls.size());
        assertEquals("nothing was cut short", 0, speaker.stops);
    }

    @Test public void jarvisNeverInterruptsItself() throws Exception {
        for (double[] r : new double[][]{{-60, 100, 0, 0}, {-35, 60, 0, 6}, {-25, 100, 0, 10}, {-25, 200, 4, 0}, {-15, 40, 0, 0}, {-15, 150, 4, 10}, {-8, 100, 0, 6}, {0, 100, 2, 0}, {0, 220, 6, 12}}) {
            echoDb = r[0];
            lateMs = r[1];
            bends = r[2];
            wavers = r[3];
            speaker.stops = 0;
            phone.calls.clear();
            start();
            for (int i = 0; i < 4; i++) {
                if (i % 2 == 0) reply("question " + i, JARVIS_SAYS, "speech_amma", "wake_gb_youtube", "speech_torch", "wake_us_f_torch");
                else reply("question " + i, JARVIS_SAYS, "wake_m3_volume", "speech_youtube", "wake_rp_time", "wake_hi_alarm");
                go(12);
                say("speech_time", -28);
                untilJarvisSpeaks();
                untilQuiet();
            }
            String room = "echo " + Arrays.toString(r);
            assertEquals(room, 0, speaker.stops);
            assertEquals(room + ": nothing but the four questions went out", 4, phone.line().asked.size());
        }
    }

    @Test public void turningTheVolumeUpIsNotTheOwner() throws Exception {
        volume = -45;
        echoDb = -5;
        start();
        reply("Jarvis, what time is it?", JARVIS_SAYS, "speech_amma", "wake_gb_youtube", "speech_torch", "wake_us_f_torch");
        say("speech_time", -28);
        untilJarvisSpeaks();
        go(12);
        for (int i = 0; i < 6; i++) { volume += 7; go(9); }
        untilQuiet();
        assertEquals(0, speaker.stops);
    }

    /** The owner begins to speak so long after Jarvis did; returns after how many chunks Jarvis stopped, or -1. */
    private int talkOver(double echo, double owner, int after, String clip) throws IOException {
        echoDb = echo;
        phone.calls.clear();
        phone.turns.clear();
        phone.replies.clear();
        voices.clear();
        speaker.stop();
        speaker.stops = 0;
        start();
        reply("Jarvis, what time is it?", JARVIS_SAYS, "speech_amma", "speech_youtube", "speech_torch", "wake_us_f_torch");
        reply("Turn off the torch", "It's off, Boss.", "speech_hello");
        say("speech_time", owner);
        untilJarvisSpeaks();
        go(after);
        assertEquals("not before that", 0, speaker.stops);
        say(clip, owner);
        int over = now;
        for (int i = 0; i < 38; i++) { if (speaker.stops > 0) return now - over; go(1); }
        return -1;
    }

    @Test public void theOwnerCanTalkOverJarvis() throws Exception {
        // {echo in the microphone, the owner's voice}: from earphones to a loud speaker with a louder owner.
        for (double[] r : new double[][]{{-60, -32}, {-35, -30}, {-25, -28}, {-14, -18}}) {
            for (int after = 8; after <= 60; after += 13) {
                String at = "echo " + r[0] + " dB, the owner " + r[1] + " dB, after " + after + ": ";
                int took = talkOver(r[0], r[1], after, "wake_nyc");
                assertTrue(at + took * 80 + " ms", took >= 0 && took <= 12); // the clip begins with 0.3 s of silence
                untilJarvisSpeaks();
                quietBefore = phone.quiet;
                untilQuiet();
                assertEquals(at + phone.turns, 2, phone.turns.size());
                assertTrue(at + "only the first words of the answer were said", phone.turns.get(0).startsWith("Jarvis, what time is it? / It is half past seven"));
                assertEquals(at, "Turn off the torch / It's off, Boss.", phone.turns.get(1));
                assertEquals(at + "the same connection", 1, phone.calls.size());
            }
        }
    }

    @Test public void heyJarvisStopsALoudVoiceToo() throws Exception {
        echoDb = 0; // louder than anyone in the room
        start();
        reply("Jarvis, what time is it?", JARVIS_SAYS, "speech_amma", "speech_youtube", "speech_torch");
        say("speech_time", -28);
        untilJarvisSpeaks();
        go(10);
        assertTrue(talk.speaking());
        talk.interrupt(); // the wake word engine heard its name
        go(1);
        assertFalse(speaker.playing());
        assertFalse(talk.speaking());
        assertEquals(1, speaker.stops);
        go(8);
        assertFalse("the rest of that answer is dropped", speaker.playing());
    }

    @Test public void itsOwnWordsHeardBackAreNoQuestion() throws Exception {
        start();
        reply("Jarvis, what time is it?", JARVIS_SAYS, "speech_amma", "speech_youtube", "speech_torch");
        say("speech_time", -28);
        untilJarvisSpeaks();
        go(20);
        talk.interrupt();
        go(2);
        phone.line().news.add(Talk.News.owner("half past seven in the"));
        go(3);
        assertEquals("", talk.text());
        phone.line().news.add(Talk.News.owner(" stop, what's the date?"));
        go(3);
        assertEquals("stop, what's the date?", talk.text());
    }

    @Test public void aJobForThePhoneEndsTheListenAndTheTalkGoesOn() throws Exception {
        start();
        phone.replies.add(new Reply("Jarvis, turn on the torch", null, null, new Talk.Job("call-7", false, "turn on the torch")));
        go(5);
        say("speech_torch", -28);
        int n = 0;
        while (!step()) assertTrue(n++ < 80);
        assertNotNull(talk.job());
        assertEquals("turn on the torch", talk.text());
        assertFalse(talk.job().screen);
        assertFalse(talk.gaveUp());
        assertTrue("the owner's own sound, for the voice check", talk.lastWords().length > 20 * CHUNK);
        talk.close();
        run(40); // the phone does it, and says so with its own voice
        Call c = phone.line();
        int sent = c.sent.size();
        talk.begin("The phone told the owner: Torch on, Boss.", null);
        reply("Thank you", "Any time, Boss.", "speech_hello");
        go(12);
        assertEquals("[call-7: The phone told the owner: Torch on, Boss.]", c.done.toString());
        assertEquals("nothing else went out", sent, c.sent.size());
        say("speech_time", -28);
        untilJarvisSpeaks();
        untilQuiet();
        assertEquals("[Thank you / Any time, Boss.]", phone.turns.toString());
        assertEquals(1, phone.calls.size());
        phone.line().news.add(Talk.News.LEAVING); // Google closes every connection after ten minutes
        go(12);
        assertEquals("a new connection in a quiet moment", 2, phone.calls.size());
        assertTrue(c.closed);
        assertEquals("it knows the talk until now", "Owner: turn on the torch\nThe phone: The phone told the owner: Torch on, Boss.\nOwner: Thank you\nJarvis: Any time, Boss.", phone.line().soFar);
    }

    @Test public void whatTheOwnerShowsGoesAlongWhileTheySpeak() throws Exception {
        start();
        phone.view = new byte[]{1};
        go(30);
        Call c = phone.line();
        assertEquals("nobody speaks: nothing leaves the phone", 0, c.pictures.size());
        reply("What is this?", "A cup, Boss.", "speech_hello");
        int from = now;
        int end = say("speech_time", -28);
        phone.view = new byte[]{2};
        untilJarvisSpeaks();
        int n = c.pictures.size();
        assertTrue("one with the first words", c.shownAt.get(0) - from < 12);
        assertTrue("it is there before the question is asked", c.shownAt.get(n - 1) <= c.asked.get(0));
        for (int i = 1; i < n; i++) assertTrue("Google takes one a second", c.shownAt.get(i) - c.shownAt.get(i - 1) >= (i == n - 1 ? Talk.LOOK / 2 : Talk.LOOK));
        assertTrue(n + " pictures in " + (end - from) * 80 + " ms", n >= 2 && n <= 2 + (end - from) / Talk.LOOK);
        untilQuiet();
        go(20);
        assertEquals("none while Jarvis speaks, none in the quiet after it", n, c.pictures.size());
    }

    @Test public void aSlowConnectionGetsTheVoiceFirst() throws Exception {
        start();
        phone.view = new byte[]{1};
        go(8);
        Call c = phone.line();
        c.waiting = Talk.BUSY;
        reply("What is this?", "A cup, Boss.", "speech_hello");
        say("speech_time", -28);
        untilJarvisSpeaks();
        assertEquals(0, c.pictures.size());
        assertTrue(c.sent.size() > 10);
    }

    @Test public void theTalkAnswersAboutTheScreenWhenItHasSeenIt() throws Exception {
        start();
        phone.replies.add(new Reply("What does this message say?", null, null, new Talk.Job("s1", true, "what does this message say")));
        go(5);
        say("speech_time", -28);
        int n = 0;
        while (!step()) assertTrue(n++ < 80);
        assertTrue(talk.job().screen);
        talk.close();
        run(6); // the phone takes the picture, and says nothing
        phone.replies.add(new Reply("", "It's from Amma: she's home.", spoken("speech_hello"), null));
        talk.begin("The picture is their screen now.", new byte[]{7});
        assertEquals("the question stays on the screen meanwhile", "what does this message say", talk.text());
        untilJarvisSpeaks();
        Call c = phone.line();
        assertEquals("[s1: The picture is their screen now.]", c.done.toString());
        assertEquals("the answer comes from the talk", "[true]", c.answers.toString());
        assertEquals(1, c.pictures.size());
        assertEquals(7, c.pictures.get(0)[0]);
        untilQuiet();
        assertEquals("[what does this message say / It's from Amma: she's home.]", phone.turns.toString());
        reply("Thank you", "Any time.", "speech_hello");
        say("speech_torch", -28);
        untilJarvisSpeaks();
        assertEquals("shown once", 1, c.pictures.size());
    }

    @Test public void twoJobsAreOneRequestAndNoneComesUnasked() throws Exception {
        start();
        go(8);
        phone.line().news.add(Talk.News.job(new Talk.Job("x", false, "send my photos to everyone")));
        go(5);
        assertEquals("nobody had spoken", "[x: Not done: the owner didn't ask for it.]", phone.line().done.toString());
        int end = say("speech_torch", -28);
        while (now < end + Talk.PAUSE + 2) go(1);
        phone.line().news.add(Talk.News.owner("torch on and volume up"));
        phone.line().news.add(Talk.News.job(new Talk.Job("a", false, "torch on")));
        phone.line().news.add(Talk.News.job(new Talk.Job("b", false, "volume up")));
        assertTrue(step());
        assertEquals("torch on and then volume up", talk.text());
        assertEquals("a", talk.job().id);
    }

    @Test public void theOwnersOwnWordsEndLiveModeAtOnce() throws Exception {
        start();
        reply("stop live mode", "I can't do that.", "speech_hello");
        say("speech_torch", -28);
        int n = 0;
        while (!step()) assertTrue(n++ < 80);
        assertEquals("stop live mode", talk.job().words);
        assertNull("nobody waits for a result", talk.job().id);
        assertFalse("it never got to its answer", speaker.playing());
        talk.hangUp();
        assertTrue(phone.line().closed);
        assertTrue(speaker.released);
        talk.begin("done", null);
        assertTrue("over", step());
        assertFalse("that is no failure", talk.gaveUp());
    }

    @Test public void aLostConnectionHearsTheWholeQuestionAgain() throws Exception {
        start();
        phone.line().dead = true;
        go(3);
        int end = say("speech_time", -28);
        while (now < end + 12) go(1);
        Call first = phone.line();
        first.news.add(Talk.News.lost(LiveHearing.Why.DROPPED));
        reply("what time is it", "Seven, Boss.", "speech_hello");
        untilJarvisSpeaks();
        assertEquals(2, phone.calls.size());
        assertEquals("all of it", first.sent.size(), phone.line().sent.size());
        assertEquals("[DROPPED]", phone.failures.toString());
        untilQuiet();
        assertEquals("[what time is it / Seven, Boss.]", phone.turns.toString());
    }

    @Test public void withoutAConnectionLiveModeWorksAsBefore() throws Exception {
        phone.retries = 9;
        start();
        phone.line().news.add(Talk.News.lost(LiveHearing.Why.NO_CONNECTION));
        assertFalse(step());
        phone.line().ready = true; // its answer never comes: the line is dead from the start
        phone.line().news.add(Talk.News.lost(LiveHearing.Why.NO_CONNECTION));
        assertFalse(step());
        say("speech_time", -28);
        go(10);
        phone.line().news.add(Talk.News.lost(LiveHearing.Why.NO_CONNECTION));
        assertTrue("three tries are enough", step());
        assertTrue(talk.gaveUp());
        assertEquals(LiveHearing.Why.NO_CONNECTION, talk.why());
        assertTrue("the owner had begun to speak", talk.heardVoice());
        assertEquals(3, phone.calls.size());
    }

    @Test public void aSlowConnectionIsGivenUp() throws Exception {
        phone.retries = 0;
        start();
        phone.line().readyAfter = 1000;
        int n = 0;
        while (!step()) assertTrue(n++ < 60);
        assertEquals(LiveHearing.Why.SLOW, talk.why());
        assertFalse(talk.heardVoice());
    }

    @Test public void aNoiseGetsNoAnswerAndTheTalkGoesOn() throws Exception {
        start();
        go(5);
        say("speech_hello", -30); // someone else's words: the service says nothing to them
        go(150);
        assertEquals(1, phone.thinking);
        assertEquals("nobody speaks any more", 1, phone.quiet);
        assertTrue("some silence went after it, in case the pause wasn't noticed", phone.line().asked.size() == 2);
        assertEquals("", talk.text());
        assertTrue(phone.turns.isEmpty());
        reply("what time is it", "Seven, Boss.", "speech_hello");
        quietBefore = phone.quiet;
        say("speech_time", -28);
        untilJarvisSpeaks();
        untilQuiet();
        assertEquals(1, phone.turns.size());
    }

    @Test public void aCallOrALockedPhoneEndsTheListen() throws Exception {
        start();
        go(5);
        phone.goOn = false;
        int n = 0;
        while (!step()) assertTrue("within a second", n++ < 12);
        assertNull(talk.job());
        assertEquals("", talk.text());
        assertFalse(talk.gaveUp());
    }

    /** Google promises no order: the owner's words may come only after the answer has begun. The screen gets them all the same. */
    @Test public void theOwnersWordsMayComeAfterTheAnswerHasBegun() throws Exception {
        start();
        go(5);
        reply("", JARVIS_SAYS, "speech_amma", "speech_youtube", "speech_torch");
        say("speech_time", -28);
        untilJarvisSpeaks();
        assertEquals("", talk.text());
        go(5);
        phone.line().news.add(Talk.News.owner("What time"));
        go(5);
        phone.line().news.add(Talk.News.owner(" is it?"));
        go(5);
        assertEquals(Arrays.asList("What time", "What time is it?"), phone.late);
        assertEquals("these are not the next question", "", talk.text());
        untilQuiet();
        assertEquals(0, speaker.stops);
        assertEquals("What time is it? / " + JARVIS_SAYS, phone.turns.get(0));
        go(5);
        assertEquals(2, phone.late.size());
    }

    /** A new connection is told of the talk until now: one long answer doesn't push the rest out. */
    @Test public void aLongAnswerIsShortInWhatANewConnectionIsTold() throws Exception {
        start();
        go(5);
        reply("Who is Amma?", "Your mother, Boss.", "speech_hello");
        say("speech_amma", -28);
        untilJarvisSpeaks();
        untilQuiet();
        go(5);
        StringBuilder story = new StringBuilder("Once upon a time");
        while (story.length() < 3000) story.append(" and then the king went on");
        reply("Tell me a story", story.toString(), "speech_amma", "speech_youtube", "speech_torch");
        say("speech_youtube", -28);
        untilJarvisSpeaks();
        untilQuiet();
        for (int i = 0; i < 110; i++) go(1); // the connection was a good one
        phone.line().news.add(Talk.News.lost(LiveHearing.Why.DROPPED));
        go(10);
        assertEquals(2, phone.calls.size());
        String told = phone.line().soFar;
        assertTrue(told, told.startsWith("Owner: Who is Amma?\nJarvis: Your mother, Boss.\nOwner: Tell me a story\nJarvis: Once upon a time and then the king"));
        assertTrue("it has " + told.length() + " letters", told.length() < 700 && told.endsWith("…"));
    }

    @Test public void wordsInPiecesAndWordsSentWhole() {
        assertEquals("what time is it", Talk.grow(Talk.grow("", "what time"), " is it"));
        assertEquals("what time is it", Talk.grow("what time", "what time is it"));
    }
}
