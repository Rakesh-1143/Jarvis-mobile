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

    /** One pretend connection. It translates each sentence it hears: words two chunks after they are said, and the voice with them. */
    private final class Google implements Interpret.Line {
        final int into, since = now;
        final ArrayDeque<Object[]> news = new ArrayDeque<>();
        final List<Integer> got = new ArrayList<>();
        int voiced, silent, finished;
        boolean closed, mute;
        LiveHearing.Why refused = refuse.poll();
        Google(int into) { this.into = into; news.add(new Object[]{now + connects, refused == null ? Interpret.News.READY : Interpret.News.lost(refused)}); }
        void later(int chunks, Interpret.News n) { news.add(new Object[]{now + chunks, n}); }
        @Override public void sound(short[] pcm) {
            assertFalse("nothing goes to a closed connection", closed);
            double l = 0;
            for (short s : pcm) l += Math.abs(s);
            boolean voice = l / pcm.length > 300;
            got.add(voice ? 1 : l == 0 ? -1 : 0);
            if (voice) { silent = 0; if (++voiced == 5 && !mute) begins(); } else if (++silent == 8) voiced = 0;
        }
        /** The sentence that is being said now, from the script. */
        void begins() {
            Object[] says = voices.stream().filter(v -> (Integer) v[0] <= now).reduce((a, b) -> b).get();
            String heard = (String) says[2];
            boolean owner = heard.equals(TELUGU);
            later(2, Interpret.News.heard(heard.substring(0, 5)));
            later(5, Interpret.News.heard(heard.substring(5)));
            if (into == Interpret.BOTH ? finished < 0 : into == (owner ? Interpret.OWNER : Interpret.OTHER)) return; // it is in that language already
            String said = owner ? HINDI : TELUGU;
            later(3, Interpret.News.sound(tone(400)));
            later(3, Interpret.News.said(said.substring(0, 6)));
            later(7, Interpret.News.sound(tone(400)));
            later(7, Interpret.News.said(said.substring(6)));
        }
        @Override public void finish() { finished++; }
        @Override public Interpret.News next() {
            Object[] n = news.peek();
            return n == null || (Integer) n[0] > now ? null : (Interpret.News) news.poll()[1];
        }
        @Override public long waiting() { return 0; }
        @Override public void close() { closed = true; }
        long voiced() { return got.stream().filter(v -> v == 1).count(); }
    }

    /** ms of a loud tone, 24 kHz. */
    private static byte[] tone(int ms) {
        byte[] b = new byte[ms * 48];
        for (int i = 0; i < b.length / 2; i++) { int v = (int) (9000 * Math.sin(i * 0.12) * (0.6 + 0.4 * Math.sin(i * 0.002))); b[2 * i] = (byte) v; b[2 * i + 1] = (byte) (v >> 8); }
        return b;
    }

    private final class Speaker implements Talk.Voice {
        long left, began = -1, all;
        final List<Integer> pieces = new ArrayList<>();
        int stops;
        boolean released;
        @Override public void play(byte[] pcm) { if (left == 0) began = now; left += pcm.length; all += pcm.length; pieces.add(pcm.length / 48); }
        @Override public void stop() { left = 0; stops++; }
        @Override public boolean playing() { return left > 0; }
        @Override public long played() { return 0; }
        @Override public float[] loudness() { return new float[SoundBands.COUNT]; }
        @Override public float volume() { return 0; }
        @Override public void release() { released = true; }
    }

    private final class Phone implements Interpret.Host {
        final List<String> shown = new ArrayList<>();
        final List<Interpret.State> states = new ArrayList<>();
        final List<LiveHearing.Why> failed = new ArrayList<>();
        boolean goOn = true, closed;
        String owner = "", other = "";
        int paragraphs;
        @Override public Interpret.Line open(int into) { Google g = new Google(into); google.add(g); return g; }
        @Override public boolean failed(int into, LiveHearing.Why why, boolean more) { failed.add(why); return more && (why == LiveHearing.Why.DROPPED || why == LiveHearing.Why.NO_CONNECTION || why == LiveHearing.Why.SLOW); }
        @Override public boolean earphones() { return earphones; }
        @Override public boolean aloud() { return aloud; }
        @Override public boolean stops(String words) { return InterpretWords.stop(words); }
        @Override public int whose(String words) { Boolean b = InterpretWords.writtenIn(words, "te", "hi"); return b == null ? -1 : b ? Interpret.OWNER : Interpret.OTHER; }
        @Override public void words(String a, String b, boolean over) { owner = a; other = b; if (over) { paragraphs++; shown.add(a + " | " + b); } }
        @Override public void state(Interpret.State s) { states.add(s); }
        @Override public boolean goOn(long quietMs) { return goOn; }
        @Override public void closed() { closed = true; }
    }

    private void begin(boolean one) { talk = new Interpret(phone, speaker, level, () -> now * 80L, one); }

    /** Someone says a clip now, meaning these words; returns the chunk after its last sound. */
    private int say(String clip, String words) throws Exception {
        short[] c = VoiceLevelTest.clip(clip);
        voices.add(new Object[]{now + 1, c, words});
        return now + 1 + c.length / CHUNK;
    }

    private void step() {
        now++;
        speaker.left = Math.max(0, speaker.left - 80 * 48);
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

    @Test public void eachReadsAndHearsTheOtherInTheirOwnLanguage() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(end - 2);
        assertEquals("the words show while the owner still speaks", TELUGU, phone.owner);
        assertEquals("translated, too", HINDI, phone.other);
        assertEquals("the voice waits: the microphone would hear it", 0, speaker.all);
        run(end + 40);
        assertTrue("spoken once the owner paused, " + (speaker.began - end) * 80 + " ms later", speaker.began > end - 4 && speaker.began < end + 18);
        assertEquals("all of it, once", 800 * 48, speaker.all);
        run(end + 70);
        end = say("speech_amma", HINDI);
        run(end + 70);
        assertEquals(Arrays.asList(TELUGU + " | " + HINDI, TELUGU + " | " + HINDI), phone.shown);
        assertEquals(2 * 800 * 48, speaker.all);
        assertEquals("one connection for each language", 2, google.size());
        for (Google g : google) assertTrue("both hear both people", g.voiced() > 15);
        assertEquals(Interpret.State.CONNECTING, phone.states.get(0));
        assertTrue(phone.states.toString(), phone.states.containsAll(Arrays.asList(Interpret.State.LISTENING, Interpret.State.HEARING, Interpret.State.SPEAKING)));
        assertEquals("one paragraph each", 2, phone.paragraphs);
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
        run(end + 70);
        assertEquals("no voice", 0, speaker.all);
        assertEquals(Arrays.asList(TELUGU + " | " + HINDI), phone.shown);
    }

    @Test public void aTapSilencesTheVoiceAndTheNextOneIsSpoken() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        while (speaker.began < 0) step();
        talk.hush();
        step();
        assertFalse(speaker.playing());
        run(end + 70);
        assertEquals(1, speaker.stops);
        assertEquals("the words stay", 1, phone.paragraphs);
        speaker.began = -1;
        end = say("speech_amma", HINDI);
        run(end + 40);
        assertTrue("the next one is spoken again", speaker.began > 0);
    }

    @Test public void nothingGoesOutWhileNobodySpeaks() throws Exception {
        begin(false);
        run(400);
        assertEquals("a quiet room", 0, line(Interpret.OWNER).got.size());
        run(1100);
        Google g = line(Interpret.OWNER);
        assertEquals("now and then a bit of silence, so that Google doesn't hang up", Arrays.asList(-1, -1), g.got);
        int end = say("speech_time", TELUGU);
        run(end + 200);
        int sent = g.got.size() - 2;
        assertTrue("only the sentence, half a second before it and two seconds after it: " + sent, sent < VoiceLevelTest.clip("speech_time").length / CHUNK + 6 + 27);
    }

    @Test public void aSentenceSaidWhileItConnectsIsntLost() throws Exception {
        connects = 45;
        begin(false);
        int end = say("speech_time", TELUGU);
        run(end + 90);
        assertEquals(Arrays.asList(TELUGU + " | " + HINDI), phone.shown);
        assertEquals(800 * 48, speaker.all);
    }

    @Test public void aLostConnectionHearsTheSentenceAgain() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_youtube", TELUGU);
        run(now + 8);
        line(Interpret.OTHER).later(0, Interpret.News.lost(LiveHearing.Why.DROPPED));
        line(Interpret.OTHER).mute = true;
        run(end + 90);
        assertEquals("one new connection", 3, google.size());
        assertEquals("it hears the sentence from its beginning", line(Interpret.OWNER).voiced(), line(Interpret.OTHER).voiced());
        assertEquals(TELUGU + " | " + HINDI, phone.shown.get(0));
        assertEquals(800 * 48, speaker.all);
        assertNull(talk.why());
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
        assertEquals("each translation on the side it is for", Arrays.asList(TELUGU + " | " + HINDI, TELUGU + " | " + HINDI), phone.shown);
        assertEquals(2 * 800 * 48, speaker.all);
        assertFalse(ended);
    }

    /** An answer that comes the moment the translation has been said is the other person's: a paragraph of its own. */
    @Test public void aQuickAnswerIsANewParagraph() throws Exception {
        begin(true);
        int end = say("speech_time", TELUGU);
        run(end);
        while (speaker.pieces.size() < 2 || speaker.playing()) step();
        run(now + 5);
        end = say("speech_amma", HINDI);
        run(end + 90);
        assertEquals(Arrays.asList(TELUGU + " | " + HINDI, TELUGU + " | " + HINDI), phone.shown);
    }

    @Test public void oneConnectionFromTheStart() throws Exception {
        begin(true);
        assertEquals(1, google.size());
        int end = say("speech_time", TELUGU);
        run(end + 90);
        assertEquals(Arrays.asList(TELUGU + " | " + HINDI), phone.shown);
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

    @Test public void noInternetIsTriedAFewTimesOnly() throws Exception {
        for (int i = 0; i < 40; i++) refuse.add(LiveHearing.Why.NO_CONNECTION);
        begin(false);
        run(300);
        assertTrue(ended);
        assertEquals(LiveHearing.Why.NO_CONNECTION, talk.why());
        assertTrue("tries: " + google.size(), google.size() <= 3 * Interpret.TRIES);
    }

    @Test public void aConnectionThatNeverAnswersIsGivenUp() throws Exception {
        connects = 100_000;
        begin(false);
        run(1500);
        assertTrue(ended);
        assertEquals(LiveHearing.Why.SLOW, talk.why());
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
        assertEquals(Arrays.asList(TELUGU + " | " + HINDI, TELUGU + " | " + HINDI), phone.shown);
    }

    @Test public void someoneWhoSpeaksOnAndOnGetsParagraphs() throws Exception {
        aloud = false;
        begin(false);
        run(12);
        Google g = line(Interpret.OWNER);
        g.mute = line(Interpret.OTHER).mute = true;
        for (int i = 0; i < 12; i++) { say("speech_youtube", HINDI); g.later(0, Interpret.News.heard(i + " यह एक लंबा वाक्य है। ")); g.later(1, Interpret.News.said(i + " ఇది ఒక పొడవైన వాక్యం, ఇంకా కొనసాగుతూనే ఉంది. ")); run(now + 22); }
        assertTrue("paragraphs: " + phone.paragraphs, phone.paragraphs >= 2);
        for (String p : phone.shown) assertTrue(p.length() + " letters", p.length() < 3 * Interpret.LONG);
    }

    /** The owner mixes in English words: their own side "translates" those. They don't hear their own sentence again. */
    @Test public void mixedWordsArentSaidBackToTheSpeaker() throws Exception {
        begin(false);
        run(12);
        Google own = line(Interpret.OWNER), other = line(Interpret.OTHER);
        own.mute = other.mute = true;
        int end = say("speech_time", TELUGU);
        run(now + 10);
        for (Google g : new Google[]{own, other}) g.later(0, Interpret.News.heard("ఈ meeting ఎప్పుడు?"));
        own.later(1, Interpret.News.said("ఈ సమావేశం ఎప్పుడు?"));
        own.later(1, Interpret.News.sound(tone(400)));
        other.later(1, Interpret.News.said("यह मीटिंग कब है?"));
        other.later(1, Interpret.News.sound(tone(700)));
        run(end + 90);
        assertEquals("only the other person's voice", 700 * 48, speaker.all);
        assertEquals(Arrays.asList("ఈ meeting ఎప్పుడు? | यह मीटिंग कब है?"), phone.shown);
    }

    /** A third language, which neither speaks: both need it, one after the other and never mixed. */
    @Test public void aThirdLanguageIsSaidToBoth() throws Exception {
        begin(false);
        run(12);
        Google own = line(Interpret.OWNER), other = line(Interpret.OTHER);
        own.mute = other.mute = true;
        int end = say("speech_time", TELUGU);
        run(now + 10);
        for (Google g : new Google[]{own, other}) g.later(0, Interpret.News.heard("The train is late."));
        own.later(1, Interpret.News.said(TELUGU));
        own.later(1, Interpret.News.sound(tone(400)));
        other.later(1, Interpret.News.said(HINDI));
        other.later(1, Interpret.News.sound(tone(700)));
        run(end + 90);
        assertEquals("the other person's first, then the owner's", Arrays.asList(700, 400), speaker.pieces);
        assertEquals(Arrays.asList(TELUGU + " | " + HINDI), phone.shown);
    }
}
