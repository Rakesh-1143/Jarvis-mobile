package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** BrainStream.answerSoFar: when a brain reply that is still arriving can already be spoken, and what of it. */
public class BrainStreamTest {
    private static final String HEAD = "{\"actions\":[],\"live\":false,\"question\":\"\",\"answer\":\"";

    @Test public void plainAnswerIsSpokenWhileItArrives() {
        assertEquals("", BrainStream.answerSoFar(HEAD));
        assertEquals("Delhi is the capital", BrainStream.answerSoFar(HEAD + "Delhi is the capital"));
        assertEquals("Delhi is the capital of India.", BrainStream.answerSoFar(HEAD + "Delhi is the capital of India.\",\"confidence\":0.9}"));
    }

    @Test public void growsWithEveryChunk() {
        String full = HEAD + "It is 25 degrees. Carry water, Boss.\",\"confidence\":0.9}";
        String last = "";
        for (int i = 1; i <= full.length(); i++) {
            String a = BrainStream.answerSoFar(full.substring(0, i));
            if (a == null) continue;
            assertTrue("never NOT_ANSWER for a plain answer: " + full.substring(0, i), !BrainStream.NOT_ANSWER.equals(a));
            assertTrue("only grows: " + last + " -> " + a, a.startsWith(last));
            last = a;
        }
        assertEquals("It is 25 degrees. Carry water, Boss.", last);
    }

    @Test public void notKnownUntilTheFieldsBeforeTheAnswerArrive() {
        assertNull(BrainStream.answerSoFar(""));
        assertNull(BrainStream.answerSoFar("```json\n"));
        assertNull(BrainStream.answerSoFar("{"));
        assertNull(BrainStream.answerSoFar("{\"actions\":["));
        assertNull(BrainStream.answerSoFar("{\"actions\":[],\"live\":fal"));
        assertNull(BrainStream.answerSoFar("{\"actions\":[],\"live\":false,\"quest"));
        assertEquals("Hi", BrainStream.answerSoFar("```json\n{ \"actions\" : [ ] , \"live\" : false , \"question\" : \"\" , \"answer\" : \"Hi"));
    }

    @Test public void anythingButAPlainAnswerIsReadWhole() {
        String n = BrainStream.NOT_ANSWER;
        assertEquals(n, BrainStream.answerSoFar("{\"actions\":[{\"action\":\"TORCH\""));
        assertEquals(n, BrainStream.answerSoFar("{\"actions\":[],\"live\":true,"));
        assertEquals(n, BrainStream.answerSoFar("{\"actions\":[],\"live\":false,\"question\":\"Which Ravi?\""));
        eq(n, BrainStream.answerSoFar("{\"actions\":[],\"answer\":\"Hello"), "the old order: live and question not known yet");
        assertEquals(n, BrainStream.answerSoFar("{\"answer\":\"hi\"}"));
        assertEquals(n, BrainStream.answerSoFar("{\"action\":\"OPEN_APP\",\"target\":\"YouTube\"}"));
        assertEquals(n, BrainStream.answerSoFar("{\"actions\":[],\"live\":false,\"question\":\"\",\"confidence\":0.9}"));
        assertEquals(n, BrainStream.answerSoFar("Sure! Here you go"));
    }

    private static void eq(String want, String got, String why) { org.junit.Assert.assertEquals(why, want, got); }

    @Test public void escapesAreDecodedAndAHalfEscapeWaits() {
        assertEquals("He said \"hi\"", BrainStream.answerSoFar(HEAD + "He said \\\"hi\\\""));
        assertEquals("a b", BrainStream.answerSoFar(HEAD + "a\\nb"));
        eq("Rs ", BrainStream.answerSoFar(HEAD + "Rs \\u20"), "half a unicode escape waits");
        assertEquals("Rs \u20B9", BrainStream.answerSoFar(HEAD + "Rs \\u20B9"));
        eq("one", BrainStream.answerSoFar(HEAD + "one\\"), "a lone backslash at the end waits");
        assertEquals("a\\", BrainStream.answerSoFar(HEAD + "a\\\\"));
    }

    @Test public void otherFieldsInBetweenDontMatter() {
        assertEquals("Yes", BrainStream.answerSoFar("{\"actions\":[ ],\"confidence\":0.8,\"live\":false,\"note\":{\"x\":[1,\"]\"]},\"question\":\"\",\"answer\":\"Yes"));
    }

    @Test public void valueEnds() {
        assertEquals(4, BrainStream.valueEnd("\"ab\",", 0));
        assertEquals(-1, BrainStream.valueEnd("\"ab", 0));
        assertEquals(5, BrainStream.valueEnd("false,", 0));
        assertEquals(-1, BrainStream.valueEnd("fals", 0));
        assertEquals(7, BrainStream.valueEnd("[\"]\",1]}", 0));
    }

    /** An empty answer used to start "speaking" at once: Jarvis said nothing instead of "I didn't understand". */
    @Test public void anEmptyAnswerIsReadWholeNotSpoken() {
        LiveText spoken = new LiveText();
        BrainStream.Watch w = new BrainStream.Watch(spoken);
        w.add(HEAD);
        w.add("\",\"confidence\":0.9}");
        assertFalse("nothing to say yet: the whole reply decides", w.speaking);
        LiveText spoken2 = new LiveText();
        BrainStream.Watch w2 = new BrainStream.Watch(spoken2);
        w2.add(HEAD + "  ");
        assertFalse("spaces are not words", w2.speaking);
        w2.add("Delhi.");
        assertTrue(w2.speaking);
        assertEquals("Delhi.", spoken2.text());
    }
}
