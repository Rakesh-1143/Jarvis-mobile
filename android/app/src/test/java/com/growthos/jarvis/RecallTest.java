package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class RecallTest {
    private static final List<String> FACTS = Arrays.asList(
            "My keys are in the top drawer", "My wife's name is Priya", "Amma's birthday is on 12 March",
            "My bike is parked at level 2", "My car is a red Swift", "My keys are on the dining table");

    private static String asked(String q) {
        VoiceCommand c = VoiceCommand.parse(q);
        if (c.type != VoiceCommand.Type.RECALL) return c.type.name();
        return Memory.recall(FACTS, c.target);
    }

    @Test public void answersFromWhatTheOwnerSaid() {
        assertEquals("My keys are on the dining table", asked("where are my keys")); // newest wins
        assertEquals("My wife's name is Priya", asked("what's my wife's name"));
        assertEquals("Amma's birthday is on 12 March", asked("when is amma's birthday"));
        assertEquals("My bike is parked at level 2", asked("where did i park my bike"));
        assertEquals("My car is a red Swift", asked("what is my car"));
        assertEquals("My keys are on the dining table", asked("naa keys ekkada"));
        assertEquals("Amma's birthday is on 12 March", asked("amma birthday eppudu"));
        assertNull(asked("where is my passport"));
    }

    @Test public void builtInCommandsAndKnowledgeQuestionsAreNotRecall() {
        assertEquals("WEATHER", asked("what's the weather"));
        assertEquals("NEXT_ALARM", asked("when is my next alarm"));
        assertEquals("BATTERY", asked("what's my battery"));
        assertEquals("UNKNOWN", asked("who is the prime minister of india"));
        assertEquals("UNKNOWN", asked("what is the capital of france"));
        assertEquals(true, VoiceCommand.isPrivate(VoiceCommand.Type.RECALL));
    }

    @Test public void saysItBackToTheOwner() {
        assertEquals("your keys are in the top drawer", Memory.toYou("My keys are in the top drawer"));
        assertEquals("you are allergic to peanuts", Memory.toYou("I am allergic to peanuts"));
        assertEquals("you're vegetarian", Memory.toYou("I'm vegetarian"));
    }
}
