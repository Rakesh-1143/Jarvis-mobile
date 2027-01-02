package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** With no AI key, "who is X" / "what is X" is answered from Wikipedia's first lines; other questions from the headlines. */
public class NoKeyAnswerTest {
    @Test public void subjectsToLookUp() {
        assertEquals("virat kohli", NoKeyAnswer.subject("Who is Virat Kohli?"));
        assertEquals("photosynthesis", NoKeyAnswer.subject("what is photosynthesis"));
        assertEquals("taj mahal", NoKeyAnswer.subject("tell me about the Taj Mahal"));
        assertEquals("mahatma gandhi", NoKeyAnswer.subject("who was mahatma gandhi"));
        assertEquals("atom", NoKeyAnswer.subject("what is an atom"));
        assertEquals("isro", NoKeyAnswer.subject("what's isro"));
        for (String x : new String[]{"what is the capital of australia", "who is the prime minister of india", "what is my name", "who are you",
                "what is the time", "what is this", "what is the weather today", "what is happening", "who is calling", "what is the difference between a and b",
                "play some music", null})
            assertNull(x, NoKeyAnswer.subject(x));
    }

    @Test public void oneClearPageOnly() {
        assertTrue(NoKeyAnswer.found("{\"type\":\"standard\",\"extract\":\"Virat Kohli is an Indian cricketer.\"}"));
        assertFalse(NoKeyAnswer.found("{\"type\":\"disambiguation\",\"extract\":\"Mercury may refer to:\"}"));
        assertFalse(NoKeyAnswer.found("{\"title\":\"Not found.\"}"));
        assertFalse(NoKeyAnswer.found(null));
        assertFalse(NoKeyAnswer.found("not json"));
    }

    @Test public void translateOpensGoogleTranslate() {
        assertEquals("https://translate.google.com/?sl=auto&tl=hi&op=translate&text=hello", NoKeyAnswer.translateLink("translate hello to hindi"));
        assertEquals("https://translate.google.com/?sl=auto&tl=te&op=translate&text=thank%20you", NoKeyAnswer.translateLink("How do you say thank you in Telugu?"));
        assertEquals("https://translate.google.com/?sl=auto&tl=fr&op=translate&text=good%20morning", NoKeyAnswer.translateLink("what is good morning in french"));
        assertNull(NoKeyAnswer.translateLink("what is the time in london"));
        assertNull(NoKeyAnswer.translateLink("translate this"));
        assertNull(NoKeyAnswer.subject("translate hello to hindi"));
    }
}
