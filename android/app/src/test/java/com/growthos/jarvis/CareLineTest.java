package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CareLineTest {
    private static String parse(String x) { VoiceCommand v = VoiceCommand.parse(x); return v.type + "|" + v.target; }

    @Test public void wordsOfDespairGetTheCareLineNotAnAppAction() {
        for (String w : new String[]{"i want to die", "i want to kill myself", "hey jarvis i want to die", "i don't want to live anymore",
                "i'm thinking of suicide", "mujhe marna hai", "naaku chachipovalani undi", "i feel suicidal"}) {
            assertEquals(w, "INFO|moto14:care", parse(w));
        }
        assertEquals("CLOSE_APP|whatsapp", parse("kill whatsapp"));
        assertTrue(!parse("i want to die laughing").equals("INFO|moto14:care"));
        assertTrue(CareLine.WORDS.contains("1 4 4 1 6"));
        assertEquals("14416", CareLine.NUMBER);
    }

    @Test public void moodsGetAKindWordWithoutAnAiKey() {
        assertTrue(NoKeyAnswer.mood("I'm bored").startsWith("Let's fix that"));
        assertTrue(NoKeyAnswer.mood("i can't sleep").startsWith("Try slow breathing"));
        assertTrue(NoKeyAnswer.mood("i'm feeling sad").startsWith("I'm sorry you're feeling low"));
        assertTrue(NoKeyAnswer.mood("I'm so stressed").startsWith("Let's slow down"));
        assertNull(NoKeyAnswer.mood("i'm going to the market"));
        assertNull(NoKeyAnswer.mood("who is virat kohli"));
    }
}
