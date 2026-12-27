package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.Test;

/** The ears of live typing against a pretend service that behaves as Google's does (see {@link LiveHearingTest}). */
public class TypingEarsTest {
    /** Chunks a guess runs behind the voice, the final words take, and connecting takes. */
    private static final int BEHIND = 6, FINAL = 3, CONNECT = 5;

    /** A sentence: one word every 4 chunks, from that chunk on. */
    private static final class Sentence {
        final int from; final String[] words;
        Sentence(int from, String text) { this.from = from; words = text.split(" "); }
        int to() { return from + words.length * 4 - 1; }
        /** Its words that are over by then. */
        String until(int chunk) { return String.join(" ", Arrays.copyOf(words, Math.max(0, Math.min(words.length, (chunk + 1 - from) / 4)))); }
    }

    private final List<Sentence> said = new ArrayList<>();
    private final List<Line> lines = new ArrayList<>();
    private final List<LiveHearing.Why> failures = new ArrayList<>();
    private final List<String> page = new ArrayList<>();
    private final VoiceLevel level = new VoiceLevel();
    private LiveHearing.Why refuses;
    private int now, doorAt = -1, enoughAt = Integer.MAX_VALUE, worked;
    private long quiet;

    private final class Line implements LiveHearing.Line {
        final int opened = now;
        final List<Integer> got = new ArrayList<>();
        final ArrayDeque<LiveHearing.News> news = new ArrayDeque<>();
        boolean ready, closed, lost;
        int asked = -1, dropAt = Integer.MAX_VALUE, given, late;
        String guess = "";

        @Override public void sound(short[] pcm) { got.add((int) pcm[0]); }
        @Override public void finish() { asked = now; }
        @Override public long waiting() { return got.isEmpty() ? 0 : 3500; } // the newest chunk is always on its way
        @Override public void close() { closed = true; }

        /** The words of all sentences that came and weren't given yet, up to that chunk. */
        private String words(int upTo) {
            StringBuilder b = new StringBuilder();
            for (Sentence s : said) if (s.from >= given && got.contains(s.from + 3)) b.append(b.length() == 0 || s.until(upTo).isEmpty() ? "" : " ").append(s.until(upTo));
            return b.toString();
        }

        @Override public LiveHearing.News next() {
            if (lost) return null;
            if (refuses != null || now >= dropAt) { lost = true; return LiveHearing.News.lost(refuses != null ? refuses : LiveHearing.Why.DROPPED); }
            if (!ready) { if (now - opened < CONNECT) return null; ready = true; return LiveHearing.News.READY; }
            if (!got.isEmpty()) {
                int last = got.get(got.size() - 1);
                if (asked >= 0 && now >= asked + FINAL + late) {
                    asked = -1;
                    String w = words(last);
                    if (!w.isEmpty()) { given = last; guess = ""; news.add(LiveHearing.News.words(w)); }
                    news.add(LiveHearing.News.END);
                } else if (!words(last - BEHIND).equals(guess)) news.add(LiveHearing.News.guess(guess = words(last - BEHIND)));
            }
            return news.poll();
        }
    }

    private final TypingEars.Page typed = new TypingEars.Page() {
        @Override public void guess(String words) { page.add("~" + words); }
        @Override public boolean sentence(String words) { page.add(words); return TypingWords.read(words).what == TypingWords.Say.STOP; }
        @Override public boolean goOn(long quietMs) { quiet = quietMs; return now < enoughAt; }
    };

    private short[] chunk(int k) {
        boolean voice = k == doorAt || k == doorAt + 1 && doorAt >= 0 || k == doorAt + 2 && doorAt >= 0;
        for (Sentence s : said) voice |= k >= s.from && k <= s.to();
        short[] c = new short[WakeWordEngine.CHUNK];
        Random r = new Random(k);
        double a = 32768 * Math.pow(10, (voice ? -25 : -62) / 20.0);
        for (int i = 0; i < c.length; i++) c[i] = (short) Math.max(-32768, Math.min(32767, r.nextGaussian() * a));
        c[0] = (short) k;
        return c;
    }

    private TypingEars ears() {
        for (int i = 0; i < 60; i++) level.hear(chunk(1000 + i)); // the room before
        return new TypingEars(() -> new LiveHearing.Exchange() {
            private boolean again;
            @Override public LiveHearing.Line open() { Line l = new Line(); lines.add(l); return l; }
            @Override public boolean failed(LiveHearing.Why why, boolean more) { failures.add(why); boolean yes = more && !again && why == LiveHearing.Why.DROPPED; again = true; return yes; }
            @Override public void worked() { worked++; }
        }, level, typed, () -> now * 80L);
    }

    /** Listens until it is over; how many chunks that took. */
    private int listen(TypingEars e, int most) {
        for (; now < most; now++) {
            short[] c = chunk(now);
            level.hear(c);
            if (e.feed(c, false)) return now;
        }
        return most;
    }

    private void say(int at, String text) { said.add(new Sentence(at, text)); }

    private List<String> sentences() { List<String> r = new ArrayList<>(); for (String p : page) if (!p.startsWith("~")) r.add(p); return r; }

    @Test public void oneSentenceAfterAnotherOverOneConnection() {
        say(10, "Hello Ravi, how are you?");
        say(60, "I will be late, um, start dinner.");
        say(110, "Stop typing.");
        TypingEars e = ears();
        assertEquals("it connects before the first word", 1, lines.size());
        int end = listen(e, 400);
        assertEquals(Arrays.asList("Hello Ravi, how are you?", "I will be late, um, start dinner.", "Stop typing."), sentences());
        assertTrue("the words come while they are said: " + page, page.contains("~Hello") && page.contains("~Hello Ravi, how") && page.contains("~I will be"));
        assertEquals(1, lines.size());
        assertEquals(3, worked);
        assertEquals("Stop typing.", e.text());
        assertTrue("0.7 s after the last sound, not " + (end - said.get(2).to()) * 80 + " ms", end - said.get(2).to() <= 9);
        assertTrue(e.lastSound().length >= 8 * WakeWordEngine.CHUNK);
        assertFalse(e.gaveUp());
        e.close();
        assertTrue(lines.get(0).closed);
    }

    @Test public void onlyTheVoiceIsSent() {
        say(40, "Hello there.");
        say(100, "Bye.");
        TypingEars e = ears();
        listen(e, 160);
        List<Integer> got = lines.get(0).got;
        assertTrue("from just before the voice: " + got.get(0), got.get(0) >= 40 - LiveHearing.LEAD && got.get(0) < 40);
        assertFalse("nothing of the silence between", got.contains(75));
        assertTrue(got.contains(100));
        assertEquals(Arrays.asList("Hello there.", "Bye."), sentences());
        assertEquals((159 - said.get(1).to()) * 80 / 1000, quiet / 1000, 2);
    }

    @Test public void theBeepBeforeItIsNoWord() {
        doorAt = 0;
        TypingEars e = ears();
        listen(e, 60);
        assertTrue(page.toString(), page.isEmpty());
        assertTrue(lines.get(0).got.isEmpty());
    }

    @Test public void aNoiseIsForgottenAndTheConnectionStays() {
        doorAt = 20;
        say(150, "Go home.");
        TypingEars e = ears();
        listen(e, 25);
        lines.get(0).news.add(LiveHearing.News.guess("Go"));
        listen(e, 27);
        assertEquals(Arrays.asList("~Go"), page);
        lines.get(0).news.add(LiveHearing.News.words("")); // it was no word
        listen(e, 30);
        assertEquals(Arrays.asList("~Go", "~"), page);
        listen(e, 220);
        assertEquals(Arrays.asList("Go home."), sentences());
        assertEquals(1, lines.size());
    }

    /** Google closes a connection after a while: the next sentence gets a new one and loses nothing. */
    @Test public void aConnectionThatWasClosedMeanwhile() {
        say(10, "Hello.");
        say(120, "How are you today?");
        TypingEars e = ears();
        lines.get(0).dropAt = 80;
        listen(e, 200);
        assertEquals(Arrays.asList("Hello.", "How are you today?"), sentences());
        assertEquals(2, lines.size());
        assertTrue(lines.get(0).closed);
        assertTrue("from the first letter", lines.get(1).got.get(0) < 120);
        assertTrue("no failure of a sentence", failures.isEmpty());
    }

    @Test public void droppedInTheMiddleOfASentence() {
        say(10, "Hello.");
        say(60, "How are you today my friend?");
        TypingEars e = ears();
        lines.get(0).dropAt = 72;
        listen(e, 160);
        assertEquals(Arrays.asList("Hello.", "How are you today my friend?"), sentences());
        assertEquals(Arrays.asList(LiveHearing.Why.DROPPED), failures);
    }

    @Test public void noServiceAtAll() {
        refuses = LiveHearing.Why.LIMIT;
        say(20, "Hello there my friend.");
        TypingEars e = ears();
        int end = listen(e, 200);
        assertTrue(e.gaveUp());
        assertEquals(LiveHearing.Why.LIMIT, e.why());
        assertTrue("as soon as someone speaks, not at chunk " + end, end < 26);
        assertEquals("", e.text());
    }

    @Test public void itEndsWhenItsPageHasEnough() {
        say(10, "Hello.");
        enoughAt = 80;
        TypingEars e = ears();
        int end = listen(e, 200);
        assertTrue("" + end, end >= 80 && end < 93);
        assertEquals("", e.text());
        assertFalse(e.gaveUp());
        e.close();
        assertTrue(lines.get(0).closed);
    }

    /** Words that come late for the sentence before aren't part of the next one. */
    @Test public void lateWordsAreNotTypedTwice() {
        say(10, "Hello.");
        say(60, "Bye.");
        TypingEars e = ears();
        listen(e, 45);
        lines.get(0).news.add(LiveHearing.News.words("Hello."));
        listen(e, 120);
        assertEquals(Arrays.asList("Hello.", "Bye."), sentences());
    }

    /** The final words took too long, so the guess was taken: what still comes from that connection isn't wanted. */
    @Test public void wordsThatCameTooLateAreNotTypedAgain() {
        say(10, "Hello there Ravi.");
        say(80, "Bye now.");
        TypingEars e = ears();
        listen(e, 12);
        lines.get(0).late = 60;
        listen(e, 160);
        assertEquals(Arrays.asList("Hello there Ravi.", "Bye now."), sentences());
        assertTrue(lines.get(0).closed);
        assertEquals(2, lines.size());
    }
}
