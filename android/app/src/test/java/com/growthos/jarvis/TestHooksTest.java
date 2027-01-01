package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Test;

/** The phone-test hooks do nothing in the app (both null), and hand over what Jarvis says when a test listens. */
public class TestHooksTest {
    @After public void clear() { TestHooks.said = null; TestHooks.answer = null; TestHooks.agentAi = null; }

    @Test public void nothingHappensWithoutATest() {
        TestHooks.heard("Alarm set for 7:00 AM, Boss."); // no listener: no crash, nothing kept
        assertFalse(TestHooks.answered(null, words -> { }));
    }

    @Test public void aTestHearsWhatJarvisSays() {
        List<String> got = new ArrayList<>();
        TestHooks.said = got::add;
        TestHooks.heard("Tap Send, Boss?");
        TestHooks.heard(null);
        assertEquals(1, got.size());
        assertEquals("Tap Send, Boss?", got.get(0));
    }

    /**
     * The scripted screen-agent AI and the pictures of key boxes are for phone tests only: no app code may ever set them
     * (one would skip the real AI, the other would let screenshots show an AI key).
     */
    @Test public void noAppCodeSetsTheTestSwitches() throws java.io.IOException {
        java.io.File dir = new java.io.File("src/main/java/com/growthos/jarvis");
        java.io.File[] files = dir.listFiles((d, n) -> n.endsWith(".java"));
        org.junit.Assert.assertNotNull("run from android/app", files);
        java.util.regex.Pattern set = java.util.regex.Pattern.compile("(?:agentAi|pictures|TestHooks\\.(?:noted|homeLink))\\s*=[^=]");
        List<String> bad = new ArrayList<>();
        for (java.io.File f : files) {
            String src = new String(java.nio.file.Files.readAllBytes(f.toPath()), java.nio.charset.StandardCharsets.UTF_8);
            if (set.matcher(src).find()) bad.add(f.getName());
        }
        assertEquals("app code sets a TestHooks switch: " + bad, 0, bad.size());
        assertFalse(TestHooks.agentAi != null);
    }

    @Test public void theScriptedAiStreamsItsReplyAndHandsTheFirstStepEarly() {
        TestHooks.agentAi = (system, prompt) -> prompt.contains("Search") ? "{\"action\":\"tap\",\"id\":2,\"sensitive\":false,\"then\":[{\"action\":\"type\",\"id\":3,\"text\":\"jarvis\",\"sensitive\":false}]}" : null;
        List<String> early = new ArrayList<>();
        String all = AgentCall.step(null, "rules", "[2] button \"Search\"", null, early::add, null);
        assertEquals(1, early.size());
        org.junit.Assert.assertTrue(early.get(0).contains("\"id\":2"));
        org.junit.Assert.assertTrue(all.contains("jarvis"));
        assertEquals(null, AgentCall.step(null, "rules", "nothing", null, early::add, null)); // the scripted AI gave no reply
        assertEquals(GeminiClient.Problem.BUSY, GeminiClient.lastProblem);
        org.junit.Assert.assertTrue(AgentCall.canAsk(null));
    }

    @Test public void noAnswerMeansTheMicrophoneListens() {
        TestHooks.answer = () -> null;
        assertFalse(TestHooks.answered(null, words -> { }));
    }
}
