package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.Test;

/**
 * Live hearing against a pretend service that behaves as Google's is measured to: guesses half a second behind the voice,
 * final words a quarter of a second after they are asked for, and a pause noticed by itself after about a second.
 */
public class LiveHearingTest {
    private static final int CHUNK = WakeWordEngine.CHUNK;
    /** Chunks the guesses run behind, the final words take, the service's own pause, and connecting takes. */
    private static final int BEHIND = 6, FINAL = 3, OWN_PAUSE = 12, CONNECT = 5;

    /** A word and the chunks (from the first sound fed) in which it is said. */
    private static final class Word { final String w; final int from, to; Word(String w, int from, int to) { this.w = w; this.from = from; this.to = to; } }

    /** The room and the people in it. */
    private final List<Word> said = new ArrayList<>();
    private int now;
    private final VoiceLevel level = new VoiceLevel();
    private final Service service = new Service();

    private LiveHearingTest say(int at, String... words) {
        for (String w : words) { int len = Math.max(2, w.length() / 2 + 1); said.add(new Word(w, at, at + len - 1)); at += len; }
        return this;
    }

    private int lastSound() { int l = 0; for (Word w : said) l = Math.max(l, w.to); return l; }

    private static short[] noise(double db, int seed) {
        short[] c = new short[CHUNK];
        Random r = new Random(seed);
        double a = 32768 * Math.pow(10, db / 20);
        for (int i = 0; i < CHUNK; i++) c[i] = (short) Math.max(-32768, Math.min(32767, r.nextGaussian() * a));
        c[0] = (short) seed; // which chunk this is
        return c;
    }

    private double roomDb = -62;
    /** So many chunks later than usual the final words come; so many bytes of sound don't get through. */
    private int late, unsent;

    private short[] chunk(int k) {
        for (Word w : said) if (k >= w.from && k <= w.to) return noise(-25, k);
        return noise(roomDb, k);
    }

    private final class Service implements LiveHearing.Exchange {
        final List<Call> calls = new ArrayList<>();
        final List<LiveHearing.Why> failures = new ArrayList<>();
        int connect = CONNECT, retries = 0, worked;
        LiveHearing.Why refuses;
        @Override public LiveHearing.Line open() { Call c = new Call(); calls.add(c); return c; }
        @Override public boolean failed(LiveHearing.Why why, boolean more) { failures.add(why); return more && failures.size() <= retries; }
        @Override public void worked() { worked++; }
        Call last() { return calls.get(calls.size() - 1); }
    }

    private final class Call implements LiveHearing.Line {
        final int opened = now;
        final List<Integer> got = new ArrayList<>();
        int finished, asks, pending = -1, dropAt = -1;
        boolean closed, ready, dead;
        String guess = "";
        final ArrayDeque<LiveHearing.News> news = new ArrayDeque<>();

        @Override public void sound(short[] pcm) { got.add((int) pcm[0]); }
        @Override public void finish() { asks++; pending = now + FINAL + late; }
        @Override public long waiting() { return unsent + (got.isEmpty() ? 0 : 3500); } // the newest chunk is always on its way
        @Override public void close() { closed = true; }

        private String words(int from, int to) { // said in the sound that came, from word number .. up to chunk
            StringBuilder b = new StringBuilder();
            for (int i = from; i < said.size(); i++) if (got.contains(said.get(i).to) && said.get(i).to <= to) b.append(b.length() == 0 ? "" : " ").append(said.get(i).w);
            return b.toString();
        }

        @Override public LiveHearing.News next() {
            if (dead) return null;
            if (service.refuses != null || dropAt >= 0 && now >= dropAt) { dead = true; return LiveHearing.News.lost(service.refuses != null ? service.refuses : LiveHearing.Why.DROPPED); }
            if (!ready) { if (now - opened < service.connect) return null; ready = true; return LiveHearing.News.READY; }
            if (got.isEmpty()) return news.poll();
            int last = got.get(got.size() - 1), wordEnd = 0;
            for (int i = finished; i < said.size(); i++) if (said.get(i).to <= last) wordEnd = said.get(i).to;
            boolean ownPause = pending < 0 && !words(finished, last).isEmpty() && last - wordEnd >= OWN_PAUSE;
            if (pending >= 0 && now >= pending || ownPause) {
                String w = words(finished, last);
                pending = -1;
                if (!w.isEmpty()) {
                    while (finished < said.size() && said.get(finished).to <= last) finished++;
                    guess = "";
                    news.add(LiveHearing.News.words(w + "."));
                }
                news.add(LiveHearing.News.END);
            } else {
                String g = words(finished, last - BEHIND);
                if (!g.isEmpty() && !g.equals(guess)) { guess = g; news.add(LiveHearing.News.guess(g)); }
            }
            return news.poll();
        }
    }

    /** What was heard, and how many chunks after the last sound it was over. */
    private static final class Result { String text; int after, chunks; LiveHearing ears; final List<String> live = new ArrayList<>(); }

    private Result listen(LiveHearing.For what, boolean yesNo, int primed) {
        for (int i = 0; i < 60; i++) level.hear(noise(roomDb, 1000 + i)); // the room before
        LiveHearing h = new LiveHearing(service, level, what, () -> now * 80L);
        for (int i = 0; i < primed; i++, now++) h.prime(chunk(now));
        Result r = new Result();
        r.ears = h;
        for (int start = now; now < start + 500; now++) {
            short[] c = chunk(now);
            level.hear(c);
            boolean over = h.feed(c, yesNo);
            if (r.live.isEmpty() ? !h.text().isEmpty() : !h.text().equals(r.live.get(r.live.size() - 1))) r.live.add(h.text());
            if (over) { r.chunks = now - start + 1; break; }
        }
        h.close();
        r.text = h.text();
        r.after = now - lastSound();
        return r;
    }

    private static final LiveHearing.For COMMAND = LiveHearing.For.COMMAND, MESSAGE = LiveHearing.For.MESSAGE, OPEN = LiveHearing.For.CONVERSATION;

    @Test public void aCommandIsOverWithinASecondAndItsWordsComeWhileItIsSaid() {
        Result r = say(3, "open", "youtube", "and", "search", "arijit", "singh").listen(COMMAND, false, 0);
        assertEquals("open youtube and search arijit singh", r.text);
        assertTrue("0.8 s after the last sound, not " + r.after * 80 + " ms", r.after <= 11);
        assertTrue("words came while speaking: " + r.live, r.live.size() >= 4 && r.live.get(0).startsWith("open"));
        assertFalse(r.ears.gaveUp());
        assertEquals(1, service.worked);
        assertTrue(service.last().closed);
        assertTrue(r.ears.note(), r.ears.note().contains("done 0."));
    }

    /** The final words don't come, though all of the sound went out: the guess counts after 0.8 s. */
    @Test public void lateFinalWordsDontHoldItUp() {
        late = 100;
        Result r = say(3, "turn", "on", "the", "torch").listen(COMMAND, false, 0);
        assertEquals("turn on the torch", r.text);
        assertTrue(r.after * 80 + " ms after the last sound", r.after <= 17);
        assertFalse(r.ears.gaveUp());
    }

    /** Part of the sound is still on the phone: the guess can't hold all that was said, so the final words are waited for. */
    @Test public void aSlowUploadIsWaitedFor() {
        late = 30;
        unsent = 20_000;
        Result r = say(3, "turn", "on", "the", "torch").listen(COMMAND, false, 0);
        assertEquals("turn on the torch", r.text);
        assertTrue(r.after * 80 + " ms after the last sound", r.after >= 30);
    }

    @Test public void clearCommandsAndShortAnswersAreQuicker() {
        assertTrue(say(3, "turn", "on", "the", "torch").listen(COMMAND, false, 0).after <= 9);
        said.clear(); now = 0;
        Result yes = say(6, "yes").listen(COMMAND, true, 0);
        assertEquals("yes", yes.text);
        assertTrue("" + yes.after, yes.after <= 8);
        said.clear(); now = 0;
        Result no = say(6, "no").listen(COMMAND, true, 0);
        assertEquals("no", no.text);
        assertTrue("" + no.after, no.after <= 9);
    }

    @Test public void aPauseInsideTheCommandDoesNotCutIt() {
        Result r = say(3, "call").say(20, "amma").listen(COMMAND, false, 0); // 1.1 s of thinking after "call"
        assertEquals("call amma", r.text);
        said.clear(); now = 0;
        r = say(3, "set", "an", "alarm").say(18, "for", "six", "thirty").listen(COMMAND, false, 0); // 0.6 s
        assertEquals("set an alarm for six thirty", r.text);
        said.clear(); now = 0;
        r = say(3, "i", "will", "be", "late").say(27, "start", "dinner").listen(MESSAGE, false, 0); // 1 s inside a message
        assertEquals("i will be late start dinner", r.text);
    }

    @Test public void theNameAloneIsNotACommand() {
        now = 0;
        Result r = say(2, "hey", "jarvis").say(45, "open", "camera").listen(COMMAND, false, 8);
        assertEquals("hey jarvis open camera", r.text);
        said.clear(); now = 0;
        r = say(2, "hey", "jarvis").listen(COMMAND, false, 8);
        assertEquals("only the name, then nothing", "", r.text);
        assertTrue("" + r.chunks, r.chunks >= LiveHearing.NOTHING && r.chunks <= LiveHearing.NOTHING + LiveHearing.STILL);
        assertFalse(r.ears.gaveUp());
    }

    @Test public void onlyTheNameAndTheCommandAreSentNeverOlderSound() {
        Result r = say(2, "private", "talk").say(24, "hey", "jarvis", "volume", "up").listen(COMMAND, false, 38);
        assertEquals("hey jarvis volume up", r.text);
        assertEquals("the oldest sound sent is " + LiveHearing.NAME + " chunks before the listen", 38 - LiveHearing.NAME, (int) service.last().got.get(0));
        for (int i = 1; i < service.last().got.size(); i++) assertEquals("no gap", service.last().got.get(i - 1) + 1, (int) service.last().got.get(i));
    }

    @Test public void conversationModeSendsNothingBeforeAVoice() {
        Result r = listen(OPEN, false, 0);
        assertEquals("", r.text);
        assertEquals(OPEN.nothing, r.chunks);
        assertTrue("no connection for a quiet room", service.calls.isEmpty());
        now = 0;
        r = say(100, "volume", "up").listen(OPEN, false, 0);
        assertEquals("volume up", r.text);
        assertEquals(1, service.calls.size());
        int first = service.last().got.get(0);
        assertTrue("from just before the voice: " + first, first >= 100 - LiveHearing.LEAD && first < 100);
        assertTrue("" + r.after, r.after <= 12);
    }

    @Test public void aNoiseInConversationModeIsForgotten() {
        said.add(new Word("", 30, 33)); // a door: sound without words
        Result r = say(120, "go", "home").listen(OPEN, false, 0);
        assertEquals("go home", r.text);
        assertEquals("one connection for the noise, one for the command", 2, service.calls.size());
        assertTrue(service.calls.get(0).closed);
        assertTrue("the noise is not sent with the command", service.last().got.get(0) > 100);
    }

    @Test public void aSlowConnectionLosesNothing() {
        service.connect = 25; // 2 s
        Result r = say(3, "what", "is", "the", "time").listen(COMMAND, false, 0);
        assertEquals("what is the time", r.text);
        assertEquals(0, (int) service.last().got.get(0));
    }

    @Test public void noConnectionGivesUpInThreeSeconds() {
        service.connect = 1000;
        Result r = say(3, "what", "is", "the", "time").listen(COMMAND, false, 0);
        assertTrue(r.ears.gaveUp());
        assertEquals(LiveHearing.Why.SLOW, r.ears.why());
        assertTrue(r.ears.heardVoice());
        assertTrue("" + r.chunks, r.chunks * 80 <= LiveHearing.CONNECT_MS + 200);
        assertNull(r.ears.note());
    }

    @Test public void aRefusedKeyGivesUpAtOnceWithoutAskingToSayItAgain() {
        service.refuses = LiveHearing.Why.BAD_KEY;
        Result r = say(20, "open", "camera").listen(COMMAND, false, 0);
        assertTrue(r.ears.gaveUp());
        assertEquals(1, r.chunks);
        assertFalse("nothing was said yet", r.ears.heardVoice());
        assertEquals(java.util.Collections.singletonList(LiveHearing.Why.BAD_KEY), service.failures);
    }

    @Test public void aDroppedConnectionIsMadeAgainAndGetsTheWholeCommand() {
        service.retries = 1;
        say(3, "set", "a", "timer", "for", "ten", "minutes");
        LiveHearing[] h = new LiveHearing[1];
        for (int i = 0; i < 60; i++) level.hear(noise(roomDb, 1000 + i));
        h[0] = new LiveHearing(service, level, COMMAND, () -> now * 80L);
        service.last().dropAt = 14;
        while (now < 200) { short[] c = chunk(now); level.hear(c); if (h[0].feed(c, false)) break; now++; }
        assertEquals("set a timer for ten minutes", h[0].text());
        assertFalse(h[0].gaveUp());
        assertEquals(2, service.calls.size());
        assertEquals("from the very start", 0, (int) service.last().got.get(0));
        assertTrue(h[0].note(), h[0].note().contains("(try 2)"));
    }

    @Test public void aConnectionLostAfterTheWordsIsNoFailure() {
        say(3, "volume", "up");
        for (int i = 0; i < 60; i++) level.hear(noise(roomDb, 1000 + i));
        LiveHearing h = new LiveHearing(service, level, COMMAND, () -> now * 80L);
        while (now < 200) {
            short[] c = chunk(now); level.hear(c);
            if (h.feed(c, false)) break;
            if (!h.text().isEmpty() && service.last().asks > 0 && service.last().pending < 0) service.last().dropAt = now + 1;
            now++;
        }
        assertEquals("volume up", h.text());
        assertFalse(h.gaveUp());
        assertTrue("not counted as a failure", service.failures.isEmpty());
    }

    @Test public void withTheTelevisionOnTheCommandStillEnds() {
        roomDb = -27; // as loud as the owner: no pause can be heard
        Result r = say(10, "open", "the", "calculator").listen(COMMAND, false, 0);
        assertEquals("open the calculator", r.text);
        assertTrue("" + r.after, r.after <= 40);
    }

    @Test public void nothingSaidEndsAfterSixSeconds() {
        Result r = listen(COMMAND, false, 0);
        assertEquals("", r.text);
        assertEquals(LiveHearing.NOTHING, r.chunks);
        assertFalse(r.ears.gaveUp());
    }

    @Test public void aVeryLongMessageIsCutAtTwentyFiveSeconds() {
        for (int i = 0; i < 100; i++) say(3 + i * 5, "word" + i);
        Result r = listen(MESSAGE, false, 0);
        assertEquals(LiveHearing.LONGEST, r.chunks);
        assertTrue(r.text.startsWith("word0 word1 word2"));
    }

    @Test public void theKindOfListenFollowsJarvisQuestion() {
        assertEquals(COMMAND, LiveHearing.For.of(false, false, null));
        assertEquals(COMMAND, LiveHearing.For.of(false, true, "Boss, what volume should I set, in percent?"));
        assertEquals(MESSAGE, LiveHearing.For.of(false, false, "What should the message say?"));
        assertEquals(MESSAGE, LiveHearing.For.of(false, false, "What should I write in the note, Boss?"));
        assertEquals(MESSAGE, LiveHearing.For.of(false, false, "What should I remind you about, Boss?"));
        assertEquals(OPEN, LiveHearing.For.of(true, true, null));
        assertEquals(LiveHearing.For.FOLLOW_UP, LiveHearing.For.of(true, false, null));
    }
}
