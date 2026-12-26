package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

/** The AI's reply: confidence and its own question are read, and bad values never become commands. */
public class BrainPlanTest {
    @Test public void readsConfidenceAndQuestion() {
        GeminiClient.Brain b = GeminiClient.parseBrain("{\"actions\":[{\"action\":\"CALL\",\"target\":\"Ravi\",\"message\":\"\"}],\"answer\":\"\",\"live\":false,\"confidence\":0.4,\"question\":\"Which Ravi?\"}");
        assertNotNull(b);
        assertEquals(0.4, b.confidence, 0.001);
        assertEquals("Which Ravi?", b.question);
        assertEquals(1, b.actions.size());
    }

    @Test public void questionAloneIsAUsableReply() {
        GeminiClient.Brain b = GeminiClient.parseBrain("{\"actions\":[],\"answer\":\"\",\"question\":\"For how long, Boss?\",\"confidence\":0.3}");
        assertNotNull(b);
        assertTrue(b.actions.isEmpty());
        assertEquals("For how long, Boss?", b.question);
    }

    @Test public void oldRepliesWithoutConfidenceCountAsSure() {
        GeminiClient.Brain b = GeminiClient.parseBrain("{\"actions\":[{\"action\":\"TORCH\",\"target\":\"on\"}],\"answer\":\"\"}");
        assertEquals(1.0, b.confidence, 0.001);
        assertEquals("", b.question);
        b = GeminiClient.parseBrain("```json\n{\"action\":\"TIME\"}\n```");
        assertEquals(1, b.actions.size());
        assertEquals(1.0, b.confidence, 0.001);
    }

    @Test public void confidenceIsKeptBetweenZeroAndOne() {
        assertEquals(1.0, GeminiClient.parseBrain("{\"answer\":\"hi\",\"confidence\":7}").confidence, 0.001);
        assertEquals(0.0, GeminiClient.parseBrain("{\"answer\":\"hi\",\"confidence\":-2}").confidence, 0.001);
        assertEquals(1.0, GeminiClient.parseBrain("{\"answer\":\"hi\",\"confidence\":\"high\"}").confidence, 0.001);
    }

    @Test public void emptyReplyIsNotUsable() {
        assertNull(GeminiClient.parseBrain("{\"actions\":[],\"answer\":\"\",\"question\":\"\"}"));
        assertNull(GeminiClient.parseBrain("no json here"));
    }

    @Test public void promptAsksForConfidenceAndNoInventedValues() {
        assertTrue(GeminiClient.BRAIN.contains("\"confidence\""));
        assertTrue(GeminiClient.BRAIN.contains("question"));
        assertTrue(GeminiClient.BRAIN.contains("never fill in a value that was not said"));
        assertTrue(GeminiClient.BRAIN.contains("subah = morning"));
        assertTrue(GeminiClient.BRAIN.contains("repu = tomorrow"));
        // The %s for the user's name is still the only format field.
        assertEquals(String.format(java.util.Locale.ROOT, GeminiClient.BRAIN, "Ali").indexOf("Ali") > 0, true);
    }

    @Test public void badValuesFromTheAiAreRefused() {
        assertNull(BrainCommands.fromBrain("ALARM", "25:00", ""));
        assertNull(BrainCommands.fromBrain("ALARM", "7", ""));
        assertNull(BrainCommands.fromBrain("ALARM", "", ""));
        assertNull(BrainCommands.fromBrain("TIMER", "0", ""));
        assertNull(BrainCommands.fromBrain("TIMER", "five minutes", ""));
        assertNull(BrainCommands.fromBrain("TIMER", "999999", ""));
        assertNull(BrainCommands.fromBrain("VOLUME_SET", "150", ""));
        assertNull(BrainCommands.fromBrain("BRIGHTNESS", "set:101", ""));
        assertNull(BrainCommands.fromBrain("REMINDER", "18:00", ""));           // nothing to remind
        assertNull(BrainCommands.fromBrain("REMINDER", "+0", "x"));
        assertNull(BrainCommands.fromBrain("EXPENSE_ADD", "-50", "food"));
        assertNull(BrainCommands.fromBrain("EXPENSE_ADD", "lots", "food"));
        assertNull(BrainCommands.fromBrain("CALL", "", ""));
        assertNull(BrainCommands.fromBrain("SEND_MESSAGE", "", "hi"));
        assertNull(BrainCommands.fromBrain("TOGGLE", "wifi", "maybe"));
        assertNull(BrainCommands.fromBrain("TYPE_IN", "", "my password is hunter2"));
        assertNull(BrainCommands.fromBrain("TRANSFER_MONEY", "ravi", "500"));
        assertNull(BrainCommands.fromBrain("UNKNOWN", "", ""));
        assertNull(BrainCommands.fromBrain(null, "", ""));
        assertNotNull(BrainCommands.fromBrain("alarm", "7:05", ""));            // case and a one-digit hour are fine
        assertEquals("07:05", BrainCommands.fromBrain("alarm", "7:05", "").target);
    }

    /** One finger swipe, the online AI's way to do what no rule knows ("take me to the one before that"). */
    @Test public void theAiCanSwipe() {
        for (String[] w : new String[][] {{"next", "down", ScrollWords.ITEM}, {"previous", "up", ScrollWords.ITEM}, {"Back", "up", ScrollWords.ITEM}, {"up", "down", ""}, {"down", "up", ""}}) {
            VoiceCommand c = BrainCommands.fromBrain("SWIPE", w[0], "");
            assertEquals(w[0], VoiceCommand.Type.SCROLL, c.type);
            assertEquals(w[0], w[1], c.target);
            assertEquals(w[0], w[2], c.message);
        }
        assertEquals("scroll_right", BrainCommands.fromBrain("SWIPE", "left", "").target);
        assertEquals("scroll_left", BrainCommands.fromBrain("SWIPE", "right", "").target);
        assertNull(BrainCommands.fromBrain("SWIPE", "sideways", ""));
        assertNull(BrainCommands.fromBrain("SWIPE", null, ""));
        assertNull("words that weren't meant for Jarvis are no command", BrainCommands.fromBrain(GeminiClient.NOT_FOR_ME, "", ""));
    }
}
