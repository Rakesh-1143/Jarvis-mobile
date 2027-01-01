package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.Test;

/**
 * The live translator in a pretend room: real voice clips for two people, a pretend Google that translates what it hears
 * from the owner (Telugu) and from the other person (Hindi), and a phone whose loudspeaker the microphone hears.
 *
 * The pretend Google does what people measured of the real one: each translation connection sends a quarter of a second of
 * sound four times a second for as long as it is open, silence with a little noise when it has nothing to say; it is some
 * seconds behind the speaker, goes on translating only while sound comes in, and never says that something is complete.
 */
public class InterpretTest {
    private static final int CHUNK = WakeWordEngine.CHUNK;
    private static final String TELUGU = "మీరు ఎలా ఉన్నారు?", HINDI = "आप कैसे हैं?";

    private final VoiceLevel level = new VoiceLevel();
    private final Random random = new Random(7);
    private final List<Object[]> voices = new ArrayList<>();
    private final Speaker speaker = new Speaker();
    private final Phone phone = new Phone();
    private final List<Google> google = new ArrayList<>();
    private Interpret talk;
    private int now;
    private boolean earphones, aloud = true, ended;
    /** What a new connection does: connects after so many chunks, or is refused. */
    private int connects = 3;
    private final ArrayDeque<LiveHearing.Why> refuse = new ArrayDeque<>();
    /** How far behind the speaker Google is, in chunks, and its words for what was said (-1 = half of that); how many of the next connections hear everything and translate nothing, and how many hear nothing. */
    private int lag = 15, words = -1, mutes, deafs;
    /** Louder than this (mean) is a voice for it. */
    private int voiceIs = 60;
    /** What the phone's network takes at once. */
    private long waiting;

    /** One pretend connection. */
    private final class Google implements Interpret.Line {
        final int into, since = now;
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
            assertTrue("nothing goes out before it is connected", now >= since + connects);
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
            if (into == Interpret.BOTH || now < since + connects + 3 || sent >= (now - since - connects) / 3) return null;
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
    private static final int FRAME = 240 * 48;

    /** ms of a loud tone, 24 kHz. */
    private static byte[] tone(int ms) {
        byte[] b = new byte[ms * 48];
        for (int i = 0; i < b.length / 2; i++) { int v = (int) (9000 * Math.sin(i * 0.12) * (0.6 + 0.4 * Math.sin(i * 0.002))); b[2 * i] = (byte) v; b[2 * i + 1] = (byte) (v >> 8); }
        return b;
    }

    private final class Speaker implements Talk.Voice {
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

    private final class Phone implements Interpret.Host {
        final List<String> shown = new ArrayList<>();
        final List<Interpret.State> states = new ArrayList<>();
        final List<LiveHearing.Why> failed = new ArrayList<>();
        boolean goOn = true, closed;
        String owner = "", other = "";
        int paragraphs;
        @Override public Interpret.Line open(int into) { Google g = new Google(into); google.add(g); return g; }
        @Override public boolean failed(int into, LiveHearing.Why why, boolean more) { failed.add(why); return more && (why == LiveHearing.Why.DROPPED || why == LiveHearing.Why.NO_CONNECTION || why == LiveHearing.Why.SLOW || why == LiveHearing.Why.SILENT); }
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

    private void begin(boolean one) { talk = new Interpret(phone, speaker, level, () -> now * 80L, one); }

    /** Someone says a clip now, meaning these words; returns the chunk after its last sound. */
    private int say(String clip, String words) throws Exception { return say(clip, words, 1); }

    private int say(String clip, String words, double loud) throws Exception {
        short[] c = VoiceLevelTest.clip(clip).clone();
        for (int i = 0; i < c.length; i++) c[i] = (short) (c[i] * loud);
        voices.add(new Object[]{now + 1, c, words});
        return now + 1 + c.length / CHUNK;
    }

    private void step() {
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

    private void run(int until) { while (now < until && !ended) step(); }

    private Google line(int into) { return google.stream().filter(g -> g.into == into).reduce((a, b) -> b).get(); }

    private static final String ONE = TELUGU + " | " + HINDI;

    @Test public void piecesOfWords() {
        assertEquals("Where is the station?", Interpret.join(Interpret.join("Where is the", " stat", false), "ion?", false));
        assertEquals("a new sentence comes without a space", "How are you? Where is the station?", Interpret.join("How are you?", "Where is the station?", false));
        assertEquals("आप कैसे हैं? स्टेशन कहाँ है?", Interpret.join("आप कैसे हैं?", "स्टेशन कहाँ है?", false));
        assertEquals("also without a full stop", "okay stop translating", Interpret.join("okay", "stop translating", true));
        assertEquals("3.5 kilometres", Interpret.join("3.", "5 kilometres", false));
        assertEquals("It is late.", Interpret.join("It is late", ".", true));
        assertEquals("the whole text again", "What time is it", Interpret.join("What time", "What time is it", false));
        assertEquals("", Interpret.join("", "", true));
    }

    /** The line for the list in Jarvis setup: what an owner can tell when something is wrong. */
    @Test public void itTellsHowItWent() throws Exception {
        begin(false);
        run(20);
        assertEquals("nobody spoke", "", talk.report());
        run(say("speech_time", TELUGU) + 90);
        assertTrue(talk.report(), talk.report().matches("1 said, 1 translated, spoken after [12]\\.\\d s, 2 connections"));
        mutes = 1;
        line(Interpret.OTHER).news.add(new Object[]{now, 0, Interpret.News.lost(LiveHearing.Why.DROPPED)});
        run(say("speech_hello", TELUGU) + 260);
        assertTrue(talk.report(), talk.report().matches("2 said, 2 translated, spoken after \\d+\\.\\d s, 4 connections, 1 without a translation"));
    }

    @Test public void eachReadsAndHearsTheOtherInTheirOwnLanguage() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(end);
        assertEquals("the words show while the owner still speaks", TELUGU, phone.owner);
        assertTrue("translated, too: " + phone.other, HINDI.startsWith(phone.other) && !phone.other.isEmpty());
        assertEquals("the voice waits: the microphone would hear it", 0, speaker.all);
        run(end + 40);
        assertTrue("spoken once the owner paused, " + (speaker.began - end) * 80 + " ms later", speaker.began > end - 4 && speaker.began < end + 18);
        speaker.said("all of it, once", 800);
        run(end + 70);
        end = say("speech_amma", HINDI);
        run(end + 80);
        assertEquals(Arrays.asList(ONE, ONE), phone.shown);
        speaker.said("both", 1600);
        assertEquals("one connection for each language", 2, google.size());
        for (Google g : google) assertTrue("both hear both people", g.voiced() > 15);
        assertEquals(Interpret.State.CONNECTING, phone.states.get(0));
        assertTrue(phone.states.toString(), phone.states.containsAll(Arrays.asList(Interpret.State.LISTENING, Interpret.State.HEARING, Interpret.State.SPEAKING)));
        assertEquals("one paragraph each", 2, phone.paragraphs);
    }

    /** The fault that made it deaf: the service's endless silence was taken for the phone's own voice. */
    @Test public void theServicesSilenceIsNoVoice() throws Exception {
        begin(false);
        run(150);
        assertTrue("the service sends sound all the time: " + line(Interpret.OWNER).sent, line(Interpret.OWNER).sent > 40);
        assertEquals(Arrays.asList(Interpret.State.CONNECTING, Interpret.State.LISTENING), phone.states);
        assertEquals("nothing of it is played", 0, speaker.all);
        for (int i = 0; i < 4; i++) {
            int end = say(i % 2 == 0 ? "speech_time" : "speech_amma", i % 2 == 0 ? TELUGU : HINDI);
            run(end + 60);
            assertEquals("sentence " + i, i + 1, speaker.voices.size());
            assertEquals("it listens again", Interpret.State.LISTENING, phone.state());
        }
        run(now + 40);
        assertEquals(4, phone.paragraphs);
    }

    @Test public void itNeverTranslatesItsOwnVoice() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        while (speaker.began < 0) step();
        int before = line(Interpret.OWNER).got.size();
        while (speaker.playing()) step();
        run(now + 6);
        List<Integer> during = line(Interpret.OWNER).got.subList(before, line(Interpret.OWNER).got.size());
        assertFalse("the loudspeaker's voice doesn't go out", during.contains(1));
        run(end + 90);
        assertEquals("and isn't translated back", 1, phone.paragraphs);
    }

    @Test public void withEarphonesTheVoiceComesWhileTheySpeak() throws Exception {
        earphones = true;
        begin(false);
        run(12);
        int end = say("speech_youtube", HINDI);
        run(end);
        assertTrue("spoken before they stopped", speaker.began > 0 && speaker.began < end - 5);
        assertTrue("and they are heard on meanwhile", line(Interpret.OWNER).voiced() > 10);
    }

    @Test public void onlyShown() throws Exception {
        aloud = false;
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(end + 90);
        assertEquals("no voice", 0, speaker.all);
        assertEquals(Arrays.asList(ONE), phone.shown);
    }

    /** The voice goes on arriving for seconds after the tap: none of it is said, but the next sentence is. */
    @Test public void aTapSilencesTheVoiceAndTheNextOneIsSpoken() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        while (speaker.began < 0) step();
        line(Interpret.OTHER).voice.addAll(Arrays.asList(tone(240), tone(240), tone(240), tone(240), tone(240), tone(240)));
        talk.hush();
        step();
        assertFalse(speaker.playing());
        long before = speaker.all;
        run(end + 90);
        assertEquals("the rest of it isn't said either", before, speaker.all);
        assertEquals(1, speaker.stops);
        assertEquals("the words stay", 1, phone.paragraphs);
        speaker.began = -1;
        end = say("speech_amma", HINDI);
        run(end + 40);
        assertTrue("the next one is spoken again", speaker.began > 0);
    }

    /** Google translates only while it gets sound, seconds behind the speaker: silence goes out until it is done. */
    @Test public void theEndOfASlowTranslationComes() throws Exception {
        lag = 60;
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(end + 20);
        assertEquals("they see that it works on it", Interpret.State.TRANSLATING, phone.state());
        run(end + 110);
        speaker.said("all of it", 800);
        assertEquals(Arrays.asList(ONE), phone.shown);
        for (Google g : google) {
            assertEquals("told once that nobody speaks any more", 1, g.finished);
            assertFalse("the room isn't heard for longer than two seconds after the voice", g.got.subList(g.got.lastIndexOf(1) + Interpret.AFTER + 1, g.got.size()).contains(0));
        }
        int got = google.get(0).got.size();
        run(end + 300);
        assertEquals("then nothing goes out", got, google.get(0).got.size());
    }

    @Test public void nothingGoesOutWhileNobodySpeaks() throws Exception {
        begin(false);
        run(400);
        assertEquals("a quiet room", 0, line(Interpret.OWNER).got.size());
        int end = say("speech_time", TELUGU);
        run(end + 200);
        Google g = line(Interpret.OWNER);
        long real = g.got.stream().filter(v -> v >= 0).count();
        assertTrue("only the sentence, half a second before it and two seconds after it: " + real, real < VoiceLevelTest.clip("speech_time").length / CHUNK + 6 + 27);
    }

    /** An open connection costs internet the whole time. After a quiet minute there is none, until someone speaks. */
    @Test public void itRestsAfterAQuietMinute() throws Exception {
        begin(false);
        run(700);
        assertFalse(google.get(0).closed || google.get(1).closed);
        run(800);
        assertTrue(google.get(0).closed && google.get(1).closed);
        run(2000);
        assertEquals("and no new one", 2, google.size());
        assertEquals("it still listens", Interpret.State.LISTENING, phone.state());
        connects = 12;
        int end = say("speech_time", TELUGU);
        run(end - 2);
        assertEquals(4, google.size());
        run(end + 90);
        assertEquals("the sentence that woke it isn't lost", Arrays.asList(ONE), phone.shown);
        speaker.said("nor its voice", 800);
        assertFalse("nobody sees the new connections", phone.states.subList(1, phone.states.size()).contains(Interpret.State.CONNECTING));
    }

    @Test public void aSentenceSaidWhileItConnectsIsntLost() throws Exception {
        connects = 45;
        begin(false);
        int end = say("speech_time", TELUGU);
        run(end + 130);
        assertEquals(Arrays.asList(ONE), phone.shown);
        speaker.said("once", 800);
    }

    @Test public void aLostConnectionHearsTheSentenceAgain() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_youtube", TELUGU);
        run(now + 14);
        line(Interpret.OTHER).later(0, Interpret.News.lost(LiveHearing.Why.DROPPED));
        run(end + 110);
        assertEquals("one new connection", 3, google.size());
        assertEquals("it hears the sentence from its beginning", line(Interpret.OWNER).voiced(), line(Interpret.OTHER).voiced());
        assertEquals(ONE, phone.shown.get(0));
        speaker.said("once", 800);
        assertNull(talk.why());
    }

    /** A connection that hears everything and translates nothing: the voice model gets the sentence. */
    @Test public void theVoiceModelTakesOverWhenNothingIsTranslated() throws Exception {
        mutes = 2;
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(now + Interpret.LATE);
        assertEquals("the words as they were spoken show meanwhile", TELUGU, phone.owner);
        assertEquals(Interpret.State.TRANSLATING, phone.state());
        assertEquals(2, google.size());
        run(now + 90);
        assertEquals(Arrays.asList(LiveHearing.Why.SILENT), phone.failed);
        assertEquals(Interpret.BOTH, google.get(2).into);
        assertTrue("the others are closed", google.get(0).closed && google.get(1).closed);
        assertEquals("the sentence is translated after all", Arrays.asList(ONE), phone.shown);
        assertTrue(talk.one());
        speaker.said("and said", 800);
        assertEquals("the change doesn't show", Arrays.asList(Interpret.State.CONNECTING, Interpret.State.LISTENING, Interpret.State.HEARING, Interpret.State.TRANSLATING, Interpret.State.SPEAKING, Interpret.State.LISTENING), phone.states);
        end = say("speech_amma", HINDI);
        run(end + 90);
        assertEquals("it goes on with it", 3, google.size());
        assertEquals(Arrays.asList(ONE, ONE), phone.shown);
        assertFalse(ended);
    }

    /** The phone is put on the table, and half a minute later the first one speaks. */
    @Test public void aKnockLongBeforeTheFirstWord() throws Exception {
        begin(false);
        run(20);
        voices.add(new Object[]{now + 1, Arrays.copyOfRange(VoiceLevelTest.clip("speech_youtube"), 6 * CHUNK, 9 * CHUNK), ""});
        run(now + 400);
        assertTrue("it went out", line(Interpret.OTHER).voiced() > 0);
        run(say("speech_time", TELUGU) + 90);
        assertEquals(2, google.size());
        assertEquals(Arrays.asList(ONE), phone.shown);
    }

    /** Connections that don't even hear: also for someone who says it again and again. */
    @Test public void theVoiceModelTakesOverWhenNothingIsHeard() throws Exception {
        deafs = 2;
        begin(false);
        run(12);
        say("speech_youtube", TELUGU);
        run(now + Interpret.LATE);
        assertEquals("a new connection has 12 s", 2, google.size());
        assertEquals(Interpret.State.TRANSLATING, phone.state());
        run(now + 100);
        assertEquals(Interpret.BOTH, google.get(2).into);
        assertEquals(Arrays.asList(ONE), phone.shown);
    }

    @Test public void sayingItAgainHelpsWhenNothingIsHeard() throws Exception {
        deafs = 2;
        begin(false);
        run(12);
        for (int i = 0; i < 9 && phone.shown.isEmpty(); i++) run(say("speech_time", TELUGU) + 50);
        assertEquals(Interpret.BOTH, google.get(2).into);
        assertTrue("after " + google.get(2).since, google.get(2).since < 12 + Interpret.LATE + Interpret.STUCK + 40);
        assertTrue(phone.shown.get(0), phone.shown.get(0).contains(HINDI));
    }

    /** On a bad day nothing comes for up to a minute, not even the silence. That is no noise in the room. */
    @Test public void aServiceThatIsStuckIsReplaced() throws Exception {
        begin(false);
        run(12);
        run(say("speech_time", TELUGU) + 90);
        for (Google g : google) g.stuck = true;
        int end = say("speech_youtube", TELUGU);
        run(end + Interpret.STUCK + 90);
        assertEquals(Interpret.BOTH, google.get(2).into);
        assertEquals(Arrays.asList(ONE, ONE), phone.shown);
    }

    /** "I want to go to the cinema" came back as "I want to go to the", in English. */
    @Test public void wordsSaidBackAreNoTranslation() throws Exception {
        mutes = 2;
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(now + 14);
        line(Interpret.OTHER).later(1, Interpret.News.said("మీరు ఎలా"));
        line(Interpret.OTHER).later(1, Interpret.News.sound(tone(480)));
        run(end + Interpret.STUCK - 20);
        assertEquals("not said", 0, speaker.all);
        assertEquals(TELUGU, phone.other);
        run(end + Interpret.STUCK + 90);
        assertEquals("the voice model translates it", Arrays.asList(ONE), phone.shown);
        speaker.said("once", 800);
        assertTrue(Interpret.sameWords("Oh, yes.", "Oh yes") && Interpret.sameWords("I want to go to the", "I want to go to the cinema."));
        assertFalse("one word can be the same", Interpret.sameWords("Okay.", "Okay") || Interpret.sameWords("Ravi", "Ravi is here"));
        assertFalse(Interpret.sameWords("Yes, tomorrow", "Yes, kal"));
        assertFalse(Interpret.sameWords("", "I am here") || Interpret.sameWords("... !", "I am here"));
    }

    /** The translation stops half way for some seconds: it is waited for. */
    @Test public void theRestOfATranslationThatPauses() throws Exception {
        mutes = 2;
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(now + 14);
        Google other = line(Interpret.OTHER);
        other.driven(1, Interpret.News.said("आप"));
        other.driven(1, Interpret.News.sound(tone(480)));
        other.driven(end - now + 70, Interpret.News.said(" कैसे हैं?"));
        other.driven(end - now + 70, Interpret.News.sound(tone(480)));
        run(end + 120);
        assertEquals(Arrays.asList(ONE), phone.shown);
        assertTrue("both parts: " + speaker.voices, speaker.all >= 960 * 48 && speaker.voices.size() == 2);
        // most of it is here, and only the last word comes late
        end = say("speech_time", TELUGU);
        run(now + 14);
        other.driven(1, Interpret.News.said("आप कैसे"));
        other.driven(end - now + 40, Interpret.News.said(" हैं?"));
        run(end + 120);
        assertEquals(Arrays.asList(ONE, ONE), phone.shown);
        assertEquals(2, google.size());
    }

    /** The first translation of a new connection can come late; that is no reason to give it up. */
    @Test public void aNewConnectionMayTakeLonger() throws Exception {
        lag = 110;
        begin(false);
        run(20);
        run(say("speech_hello", TELUGU) + 190);
        assertEquals("nothing was made anew", 2, google.size());
        assertEquals(java.util.Collections.singletonList(ONE), phone.shown);
        speaker.said("the translation", 800);
        // and when even the words come late
        words = 100;
        lag = 120;
        line(Interpret.OTHER).news.add(new Object[]{now, 0, Interpret.News.lost(LiveHearing.Why.DROPPED)});
        line(Interpret.OWNER).news.add(new Object[]{now, 0, Interpret.News.lost(LiveHearing.Why.DROPPED)});
        run(say("speech_hello", TELUGU) + 190);
        assertEquals("only the two that were lost", 4, google.size());
        assertEquals(Arrays.asList(ONE, ONE), phone.shown);
        phone.failed.clear();
        // from now on it has to be as quick as any other
        for (Google g : google) g.mute = true;
        lag = 15;
        words = -1;
        run(say("speech_hello", TELUGU) + Interpret.STUCK + 20);
        assertEquals(1, phone.failed.size());
    }

    /** Who gets no answer says it again after a few seconds. That doesn't begin the wait anew. */
    @Test public void sayingItAgainAndAgainHelps() throws Exception {
        mutes = 2;
        begin(false);
        run(12);
        for (int i = 0; i < 9 && phone.shown.isEmpty(); i++) run(say("speech_time", TELUGU) + 50);
        assertEquals("one new connection", 3, google.size());
        assertTrue("after " + google.get(2).since, google.get(2).since < 12 + Interpret.LATE + Interpret.STUCK + 40);
        assertTrue(phone.shown.get(0), phone.shown.get(0).startsWith(TELUGU) && phone.shown.get(0).contains(HINDI));
        assertTrue("and said", speaker.all >= 800 * 48);
    }

    /** One sentence that gets no translation, such as half a word and a laugh, doesn't end the talk. */
    @Test public void theVoiceModelMayLeaveASentenceOut() throws Exception {
        mutes = 2;
        begin(true);
        run(12);
        run(say("speech_time", TELUGU) + 330);
        assertEquals("tried twice", 2, google.size());
        assertEquals("shown as it was spoken", Arrays.asList(TELUGU + " | " + TELUGU), phone.shown);
        assertEquals(Interpret.State.LISTENING, phone.state());
        line(Interpret.BOTH).mute = false;
        run(say("speech_amma", HINDI) + 90);
        assertEquals(Arrays.asList(TELUGU + " | " + TELUGU, ONE), phone.shown);
        assertEquals(2, google.size());
        line(Interpret.BOTH).mute = true;
        run(say("speech_time", TELUGU) + 200);
        assertEquals("the next time it is tried twice again", 3, google.size());
        assertEquals(ONE, phone.shown.get(2));
        assertFalse(ended);
    }

    @Test public void itSaysSoWhenNothingIsEverTranslated() throws Exception {
        mutes = 100;
        begin(false);
        run(12);
        run(say("speech_time", TELUGU) + 700);
        assertFalse("there may have been nothing to translate", ended);
        say("speech_amma", HINDI);
        run(now + 200);
        assertTrue(ended);
        assertEquals(LiveHearing.Why.SILENT, talk.why());
    }

    /** Claps, traffic and music are no words, and "Ravi" is Ravi in every language. */
    @Test public void noiseAndNamesDontCountAsMute() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(end + 90);
        for (String noise : new String[]{"", "", "రవి", "", "రవి"}) { mutes = 1; for (Google g : google) g.mute = true; end = say("speech_youtube", noise); run(end + 220); }
        assertEquals("the name is shown to both", Arrays.asList(ONE, "రవి | రవి", "రవి | రవి"), phone.shown);
        long sent = line(Interpret.OTHER).got.size();
        run(now + 30);
        assertEquals("and no silence goes out for it any more", sent, line(Interpret.OTHER).got.size());
        for (int i = 0; i < 7; i++) run(say("speech_youtube", "")); // a noisy road
        assertEquals("no new connections", 2, google.size());
        assertFalse(ended);
        run(now + 90);
        assertEquals(Interpret.State.LISTENING, phone.state());
        for (Google g : google) g.mute = false;
        run(say("speech_time", TELUGU) + 90);
        assertEquals("the next sentence has all the time it needs", 2, google.size());
        assertEquals(ONE, phone.shown.get(3));
    }

    @Test public void oneConnectionDoesBothWhenTwoAreRefused() throws Exception {
        refuse.add(LiveHearing.Why.LIMIT);
        begin(false);
        int end = say("speech_time", TELUGU);
        run(end + 90);
        assertEquals(Interpret.BOTH, google.get(2).into);
        assertTrue("the others are closed", google.get(0).closed && google.get(1).closed);
        assertEquals("told that the speaker paused", 1, google.get(2).finished);
        end = say("speech_amma", HINDI);
        run(end + 90);
        assertEquals("each translation on the side it is for", Arrays.asList(ONE, ONE), phone.shown);
        speaker.said("both", 1600);
        assertFalse(ended);
    }

    /** An answer that comes the moment the translation has been said is the other person's: a paragraph of its own. */
    @Test public void aQuickAnswerIsANewParagraph() throws Exception {
        begin(true);
        int end = say("speech_time", TELUGU);
        run(end);
        while (speaker.all < 800 * 48 || speaker.playing()) step();
        run(now + 7);
        end = say("speech_amma", HINDI);
        run(end + 90);
        assertEquals(Arrays.asList(ONE, ONE), phone.shown);
    }

    @Test public void oneConnectionFromTheStart() throws Exception {
        begin(true);
        assertEquals(1, google.size());
        int end = say("speech_time", TELUGU);
        run(end + 90);
        assertEquals(Arrays.asList(ONE), phone.shown);
    }

    /** The voice model didn't notice the pause: it is told again. */
    @Test public void theVoiceModelIsToldTwice() throws Exception {
        mutes = 1;
        begin(true);
        run(12);
        int end = say("speech_time", TELUGU);
        run(end + 20);
        assertEquals(1, line(Interpret.BOTH).finished);
        run(end + 50);
        assertEquals(2, line(Interpret.BOTH).finished);
        assertEquals("a second of silence", 12, line(Interpret.BOTH).got.stream().filter(v -> v == -1).count());
    }

    @Test public void itSaysWhyWhenNoneCanBeHad() throws Exception {
        refuse.add(LiveHearing.Why.BAD_KEY);
        refuse.add(LiveHearing.Why.BAD_KEY);
        refuse.add(LiveHearing.Why.BAD_KEY);
        begin(false);
        run(100);
        assertTrue(ended);
        assertEquals(LiveHearing.Why.BAD_KEY, talk.why());
        assertTrue("the speaker is free, and the phone knows", speaker.released && phone.closed);
        for (Google g : google) assertTrue(g.closed);
    }

    @Test public void noInternetIsTriedForAWhile() throws Exception {
        for (int i = 0; i < 40; i++) refuse.add(LiveHearing.Why.NO_CONNECTION);
        begin(false);
        run(100);
        assertFalse("a phone that changes from Wi-Fi to mobile data needs some seconds", ended);
        run(300);
        assertTrue(ended);
        assertEquals(LiveHearing.Why.NO_CONNECTION, talk.why());
        assertTrue("tries: " + google.size(), google.size() <= 2 * Interpret.TRIES);
    }

    /** The internet was gone for a while, and nobody spoke: the next sentence tries again. */
    @Test public void noInternetWhileNobodySpeaks() throws Exception {
        begin(false);
        run(50);
        for (int i = 0; i < 2 * Interpret.TRIES; i++) refuse.add(LiveHearing.Why.NO_CONNECTION);
        for (Google g : google.toArray(new Google[0])) g.later(0, Interpret.News.lost(LiveHearing.Why.DROPPED));
        run(300);
        assertFalse(ended);
        assertEquals(Interpret.State.LISTENING, phone.state());
        refuse.clear();
        int end = say("speech_time", TELUGU);
        run(end + 100);
        assertEquals(Arrays.asList(ONE), phone.shown);
    }

    @Test public void aConnectionThatNeverAnswersIsGivenUp() throws Exception {
        connects = 100_000;
        begin(false);
        run(400);
        assertTrue("after half a minute", ended);
        assertEquals(LiveHearing.Why.SLOW, talk.why());
    }

    /** The sound doesn't get out of the phone fast enough for two connections, then not even for one. */
    @Test public void slowInternet() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(now + 10);
        waiting = Interpret.TOO_MUCH;
        run(now + 50);
        assertEquals("a moment of it does no harm", 2, google.size());
        waiting = 0;
        run(end + 140);
        assertEquals(Arrays.asList(ONE), phone.shown);
        end = say("speech_amma", HINDI);
        run(now + 10);
        waiting = Interpret.TOO_MUCH;
        run(now + 90);
        assertEquals("one connection needs half as much", Interpret.BOTH, google.get(google.size() - 1).into);
        run(now + 400);
        assertTrue(ended);
        assertEquals(LiveHearing.Why.SLOW, talk.why());
    }

    /** A long sentence that is heard again by a new connection goes out in portions, not all at once (that looked like slow internet). */
    @Test public void aLongSentenceIsHeardAgainInPortions() throws Exception {
        lag = 400;
        begin(false);
        run(12);
        int end = 0;
        for (int i = 0; i < 4; i++) { end = say("speech_youtube", TELUGU); run(end); }
        connects = 20;
        lag = 15;
        line(Interpret.OTHER).news.clear();
        line(Interpret.OTHER).later(0, Interpret.News.lost(LiveHearing.Why.DROPPED));
        run(now + connects);
        Google again = line(Interpret.OTHER);
        int before = 0;
        for (int i = 0; i < 20; i++) { step(); assertTrue("at once: " + (again.got.size() - before), again.got.size() - before <= Interpret.BURST); before = again.got.size(); }
        run(end + 150);
        assertEquals(line(Interpret.OWNER).voiced(), again.voiced());
        assertFalse(ended);
    }

    @Test public void stopTranslatingEndsIt() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", "Okay, stop translating");
        run(end + 40);
        assertTrue(ended && talk.stopped());
        assertNull(talk.why());
        assertEquals("nothing more is said", 0, speaker.all);
    }

    @Test public void theScreenIsClosed() throws Exception {
        begin(false);
        run(30);
        phone.goOn = false;
        run(60);
        assertTrue(ended);
        assertFalse(talk.stopped());
        assertNull(talk.why());
        for (Google g : google) assertTrue(g.closed);
    }

    @Test public void aConnectionThatSaysGoodbyeIsReplacedBetweenSentences() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(now + 6);
        line(Interpret.OWNER).later(0, Interpret.News.LEAVING);
        run(end);
        assertEquals("not in the middle of a sentence", 2, google.size());
        run(end + 90);
        assertEquals(3, google.size());
        assertTrue(google.get(0).closed);
        end = say("speech_amma", HINDI);
        run(end + 90);
        assertEquals(Arrays.asList(ONE, ONE), phone.shown);
        assertFalse("and nobody sees it", phone.states.subList(1, phone.states.size()).contains(Interpret.State.CONNECTING));
    }

    @Test public void someoneWhoSpeaksOnAndOnGetsParagraphs() throws Exception {
        aloud = false;
        begin(false);
        run(12);
        Google g = line(Interpret.OWNER);
        g.mute = line(Interpret.OTHER).mute = true;
        for (int i = 0; i < 12; i++) { say("speech_youtube", ""); g.later(0, Interpret.News.heard(i + " यह एक लंबा वाक्य है। ", "hi")); g.later(1, Interpret.News.said(i + " ఇది ఒక పొడవైన వాక్యం, ఇంకా కొనసాగుతూనే ఉంది. ")); run(now + 22); }
        assertTrue("paragraphs: " + phone.paragraphs, phone.paragraphs >= 2);
        for (String p : phone.shown) assertTrue(p.length() + " letters", p.length() < 3 * Interpret.LONG);
    }

    /** The owner mixes in English words: their own side "translates" those. They don't hear their own sentence again. */
    @Test public void mixedWordsArentSaidBackToTheSpeaker() throws Exception {
        begin(false);
        run(12);
        Google own = line(Interpret.OWNER), other = line(Interpret.OTHER);
        int end = say("speech_time", "");
        run(now + 10);
        for (Google g : new Google[]{own, other}) g.later(0, Interpret.News.heard("ఈ meeting ఎప్పుడు?", "te"));
        own.later(1, Interpret.News.said("ఈ సమావేశం ఎప్పుడు?"));
        own.later(1, Interpret.News.sound(tone(480)));
        other.later(1, Interpret.News.said("यह मीटिंग कब है?"));
        other.later(1, Interpret.News.sound(tone(720)));
        run(end + 90);
        speaker.said("only the other person's voice", 720);
        assertEquals(Arrays.asList("ఈ meeting ఎప్పుడు? | यह मीटिंग कब है?"), phone.shown);
    }

    /** A bit of a sentence can come back in the language it was spoken in, as sound without words: it isn't said. */
    @Test public void anEchoOfTheSpeakerIsntSaid() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(now + 14);
        line(Interpret.OWNER).later(0, Interpret.News.sound(tone(480)));
        run(end + 90);
        speaker.said("only the translation", 800);
    }

    /** A third language, which neither speaks: both need it, one after the other and never mixed. */
    @Test public void aThirdLanguageIsSaidToBoth() throws Exception {
        begin(false);
        run(12);
        Google own = line(Interpret.OWNER), other = line(Interpret.OTHER);
        int end = say("speech_time", "");
        run(now + 10);
        for (Google g : new Google[]{own, other}) g.later(0, Interpret.News.heard("The train is late.", "en"));
        own.later(1, Interpret.News.said(TELUGU));
        own.later(1, Interpret.News.sound(tone(480)));
        other.later(1, Interpret.News.said(HINDI));
        other.later(1, Interpret.News.sound(tone(960)));
        run(end + 90);
        speaker.said("the other person's and the owner's", 960 + 480);
        assertEquals(Arrays.asList(ONE), phone.shown);
    }

    /** The translation came, but never what was said: each still reads it, and the next sentence is a new paragraph. */
    @Test public void aTranslationWithoutTheWordsItCameFrom() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", "");
        run(now + 10);
        line(Interpret.OTHER).later(1, Interpret.News.said(HINDI));
        line(Interpret.OTHER).later(1, Interpret.News.sound(tone(480)));
        run(end + 90);
        assertEquals(Arrays.asList(HINDI + " | " + HINDI), phone.shown);
        speaker.said("it is said", 480);
    }

    /** The person opposite is far from the phone, and nothing is said aloud: no voice of the phone separates the two. */
    @Test public void aQuietAnswerIsHeardAfterALoudSentence() throws Exception {
        aloud = false;
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(end + 20);
        int before = (int) line(Interpret.OWNER).voiced();
        end = say("speech_amma", HINDI, 0.05);
        run(end + 90);
        assertTrue("heard, 26 dB quieter", line(Interpret.OWNER).got.size() > 0 && line(Interpret.OWNER).voiced() > before + 10);
        assertEquals("each has a paragraph", Arrays.asList(ONE, ONE), phone.shown);
    }

    /** In a loud place the translation is said in the first lull, or at last without one: it doesn't wait for a silence that never comes. */
    @Test public void aLoudPlace() throws Exception {
        int[] most = {55, 200};
        for (int loud = 0; loud < 2; loud++) {
            speaker.began = -1;
            voices.clear();
            voiceIs = loud == 0 ? 900 : 2400;
            begin(false);
            run(now + 60);
            short[] street = new short[CHUNK * 500];
            for (int i = 0; i < street.length; i++) street[i] = (short) (random.nextGaussian() * (loud == 0 ? 400 : 1300) * (1 + Math.sin(i / 9000.0)));
            voices.add(new Object[]{now + 1, street, ""});
            run(now + 60);
            int end = say("speech_youtube", TELUGU);
            run(end + most[loud]);
            assertTrue("street " + loud + ": not said", speaker.began > 0);
        }
    }

    /** The phone's speaker never says that it is done: nobody would be heard any more. */
    @Test public void aSpeakerThatHangsDoesntMakeItDeaf() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        while (speaker.began < 0) step();
        speaker.hangs = true;
        run(end + 120);
        assertEquals(1, speaker.stops);
        assertEquals(Interpret.State.LISTENING, phone.state());
        end = say("speech_amma", HINDI);
        run(end + 90);
        assertEquals(Arrays.asList(ONE, ONE), phone.shown);
    }
}
