package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** A streamed answer is handed to the voice in whole sentences, as soon as each one is complete (see LiveText). */
public class LiveTextTest {
    @Test public void handsOutWholeSentencesAsTheyArrive() {
        LiveText t = new LiveText();
        t.add("India won the match by 6 wick");
        assertFalse("half a sentence is not enough to start", t.awaitStart(20));
        t.add("ets. Kohli scored 82");
        assertTrue(t.awaitStart(20));
        assertEquals("India won the match by 6 wickets.", t.next(20));
        t.add(" not out. The next match is on Sunday.");
        assertEquals("Kohli scored 82 not out.", t.next(20));
        t.finish();
        assertEquals("the end of the answer needs no full stop after it", "The next match is on Sunday.", t.next(20));
        assertNull(t.next(20));
        assertEquals("India won the match by 6 wickets. Kohli scored 82 not out. The next match is on Sunday.", t.text());
    }

    @Test public void decimalsAndHindiFullStops() {
        LiveText t = new LiveText();
        t.add("Gold is 7,250.50 rupees a gram");
        assertFalse(t.awaitStart(20));
        t.add("। Kal se badh sakta hai.");
        assertEquals("Gold is 7,250.50 rupees a gram।", t.next(20));
    }

    @Test public void aShortAnswerStartsWhenItEnds() {
        LiveText t = new LiveText();
        t.add("Yes, it is open till 10 pm");
        t.finish();
        assertTrue(t.awaitStart(20));
        assertEquals("Yes, it is open till 10 pm", t.next(20));
        assertNull(t.next(20));
    }

    @Test public void aVeryLongSentenceIsNotWaitedFor() {
        LiveText t = new LiveText();
        StringBuilder words = new StringBuilder();
        while (words.length() <= LiveText.LONGEST_PIECE) words.append("word ");
        t.add(words.toString());
        assertTrue(t.awaitStart(20));
        String piece = t.next(20);
        assertTrue(piece.length() > 0 && piece.length() <= words.length());
    }

    @Test public void emptyCancelledOrStalledAnswersSayNothing() {
        LiveText empty = new LiveText();
        empty.add("   ");
        empty.finish();
        assertFalse(empty.awaitStart(20));

        LiveText cancelled = new LiveText();
        cancelled.add("Something. More.");
        cancelled.cancel();
        assertFalse(cancelled.awaitStart(20));
        assertNull(cancelled.next(20));
        assertTrue(cancelled.cancelled());

        LiveText stalled = new LiveText();
        stalled.add("Still thinking about");
        assertNull("no words for too long ends the answer", stalled.next(30));
        assertTrue("and stops the stream", stalled.cancelled());
    }

    @Test public void nothingIsAddedAfterTheEnd() {
        LiveText t = new LiveText();
        t.add("Done.");
        t.finish();
        t.add(" Late words.");
        assertEquals("Done.", t.text());
    }

    @Test public void waitsForTheStreamOnAnotherThread() throws Exception {
        LiveText t = new LiveText();
        Thread writer = new Thread(() -> {
            try { Thread.sleep(30); } catch (InterruptedException e) { return; }
            t.add("First part. ");
            t.add("Second part.");
            t.finish();
        });
        writer.start();
        assertTrue(t.awaitStart(2000));
        StringBuilder said = new StringBuilder();
        for (String piece; (piece = t.next(2000)) != null; ) said.append(piece).append(' ');
        assertEquals("First part. Second part.", said.toString().trim());
        writer.join();
    }

    @Test public void readsTheWordsOfOneStreamedEvent() {
        assertEquals("India won by 6 wickets.", GeminiClient.streamedText(
                "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"thinking...\",\"thought\":true},{\"text\":\"India won \"},{\"text\":\"by 6 wickets.\"}]}}]}"));
        assertEquals("an event with only search details has no words", "", GeminiClient.streamedText("{\"candidates\":[{\"groundingMetadata\":{}}]}"));
        assertEquals("", GeminiClient.streamedText("not json"));
    }
}
