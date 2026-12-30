package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** What the live caption says at each moment of a conversation. */
public class CaptionWordsTest {
    private final CaptionWords c = new CaptionWords();

    @Test public void aCommandFromTheFirstWordToTheAnswer() {
        assertEquals("", c.line());
        c.listening();
        assertEquals("Listening…", c.line());
        c.heard("hey jarvis");
        assertEquals("only the name so far", "Listening…", c.line());
        c.heard("hey jarvis turn on");
        assertEquals("Turn on", c.line());
        c.heard("hey jarvis turn on the torch");
        assertEquals("Turn on the torch", c.line());
        c.thinking();
        assertEquals("Turn on the torch\nThinking…", c.line());
        c.saying("Torch is on, Boss.", 0);
        assertEquals("Torch is on, Boss.", c.line());
        c.waiting();
        assertEquals("the answer stays a moment", "Torch is on, Boss.", c.line());
        assertEquals(CaptionWords.OVER_MS, c.keepMs());
    }

    @Test public void waitingShowsNothingByItself() {
        c.waiting();
        assertEquals(CaptionWords.Who.NOBODY, c.who());
        c.listening();
        c.waiting();
        assertEquals("nobody spoke", CaptionWords.Who.NOBODY, c.who());
        c.heard("open youtube");
        c.thinking();
        c.waiting();
        assertEquals("the command is over without a word", CaptionWords.Who.NOBODY, c.who());
        assertEquals(0, c.keepMs());
        c.heard("play music"); // the next command of the conversation
        assertEquals("Play music", c.line());
        assertEquals(CaptionWords.OWNER_MS, c.keepMs());
    }

    @Test public void aNewListenForgetsTheOldWords() {
        c.heard("open youtube");
        c.listening();
        c.thinking();
        assertEquals("Thinking…", c.line());
        c.heard("");
        c.heard(null);
        assertEquals("Thinking…", c.line());
    }

    @Test public void aSpokenPasswordNeverShows() {
        c.listening();
        c.heard("(password, hidden)");
        assertEquals("", c.line());
        assertEquals(CaptionWords.Who.NOBODY, c.who());
    }

    @Test public void wordsAlreadySaidAreBright() {
        String s = "It is 5 o'clock, Boss.";
        c.saying(s, 0);
        assertEquals(0, c.saidOfLine());
        c.saying(s, 5);
        assertEquals(5, c.saidOfLine());
        c.saying(s, 500);
        assertEquals(s.length(), c.saidOfLine());
        c.saying(s, -1);
        assertEquals("a voice that doesn't tell where it is", s.length(), c.saidOfLine());
        c.heard("stop");
        assertEquals("the owner's words are all bright", 4, c.saidOfLine());
    }

    @Test public void aLongMessageShowsItsNewestWords() {
        StringBuilder b = new StringBuilder("tell ravi");
        for (int i = 0; i < 60; i++) b.append(" word").append(i);
        c.heard(b.toString());
        assertTrue(c.line(), c.line().startsWith("…word") && c.line().endsWith("word59"));
        assertTrue(c.line().length() <= CaptionWords.LONGEST + 1);
    }

    @Test public void aLongSentenceTurnsThePageWithTheVoice() {
        StringBuilder b = new StringBuilder("First");
        for (int i = 1; i < 60; i++) b.append(" word").append(i);
        String s = b.toString();
        StringBuilder read = new StringBuilder();
        String page = null;
        for (int at = 0; at <= s.length(); at++) {
            if (at < s.length() && s.charAt(at) != ' ') continue; // the voice tells the ends of words
            c.saying(s, at);
            String line = c.line();
            assertTrue(line.length() <= CaptionWords.LONGEST + 1);
            String word = s.substring(s.lastIndexOf(' ', at - 1) + 1, at);
            assertTrue(word + " in " + line, line.contains(word));
            assertTrue("said up to that word", line.substring(0, c.saidOfLine()).endsWith(word));
            if (!line.equals(page)) read.append(read.length() == 0 ? "" : " ").append(line.replace("…", ""));
            page = line;
        }
        assertEquals("no word is lost between the pages", s, read.toString());
        c.saying("a".repeat(400), 399); // one endless word
        assertEquals(100, c.line().length());
    }

    @Test public void itNeverHangsOnTheScreen() {
        c.listening();
        assertTrue(c.keepMs() > 0 && c.keepMs() <= 8000);
        c.thinking();
        assertTrue(c.keepMs() > 0 && c.keepMs() <= 12_000);
        c.saying("Yes, Boss.", 0);
        assertTrue(c.keepMs() >= 3000 && c.keepMs() < 6000);
        c.saying("a".repeat(500), 480);
        assertEquals(5000, c.keepMs());
    }
}
