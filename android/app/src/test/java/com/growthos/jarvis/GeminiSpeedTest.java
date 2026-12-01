package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Gemini 3 thinks at "high" unless told otherwise; spoken replies ask for little thinking. */
public class GeminiSpeedTest {
    @Test public void lowThinkingForGemini3() {
        assertArrayEquals(new String[]{"thinkingLevel", "low"}, GeminiClient.thinkingFor("gemini-3.6-flash"));
        assertArrayEquals(new String[]{"thinkingLevel", "low"}, GeminiClient.thinkingFor("gemini-3.1-flash-lite"));
    }

    @Test public void noThinkingForGemini25Flash() {
        assertArrayEquals(new String[]{"thinkingBudget", "0"}, GeminiClient.thinkingFor("gemini-2.5-flash"));
        assertArrayEquals(new String[]{"thinkingBudget", "0"}, GeminiClient.thinkingFor("gemini-2.5-flash-lite"));
    }

    @Test public void unknownModelsGetNothing() {
        assertNull(GeminiClient.thinkingFor("gemini-flash-latest"));
        assertNull(GeminiClient.thinkingFor("gemini-2.5-pro"));
        assertNull(GeminiClient.thinkingFor(null));
    }
}
