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

    @Test public void theBrainThinksHarder() throws Exception {
        assertArrayEquals(new String[]{"thinkingLevel", "medium"}, GeminiClient.thinkingFor("gemini-3.6-flash", true));
        assertArrayEquals(new String[]{"thinkingBudget", "1024"}, GeminiClient.thinkingFor("gemini-2.5-flash", true));
        assertArrayEquals(new String[]{"thinkingBudget", "512"}, GeminiClient.thinkingFor("gemini-2.5-flash-lite", true));
        org.json.JSONObject body = new org.json.JSONObject().put("generationConfig", new org.json.JSONObject().put("maxOutputTokens", 4096).put(GeminiClient.DEEP, true));
        org.json.JSONObject sent = GeminiClient.forModel(body, "gemini-3.6-flash");
        org.json.JSONObject g = sent.getJSONObject("generationConfig");
        org.junit.Assert.assertFalse("the marker never reaches Google", g.has(GeminiClient.DEEP));
        org.junit.Assert.assertEquals("medium", g.getJSONObject("thinkingConfig").getString("thinkingLevel"));
        org.junit.Assert.assertEquals("thinking counts toward the reply's length", 16384, g.getInt("maxOutputTokens"));
        org.junit.Assert.assertEquals("the request itself stays as it was", 4096, body.getJSONObject("generationConfig").getInt("maxOutputTokens"));
        org.junit.Assert.assertFalse(GeminiClient.forModel(body, "gemini-2.5-pro").getJSONObject("generationConfig").has(GeminiClient.DEEP));
    }

    @Test public void shortCommandsNeverSendTheMarker() throws Exception {
        // A short command (DEEP false) on a model with no thinking setting: Google refuses unknown fields with a 400.
        org.json.JSONObject body = new org.json.JSONObject().put("generationConfig", new org.json.JSONObject().put("maxOutputTokens", 4096).put(GeminiClient.DEEP, false));
        for (String m : new String[] {"gemini-flash-latest", "gemini-flash-lite-latest", "gemini-2.0-flash", "gemini-3.6-flash"})
            org.junit.Assert.assertFalse(m, GeminiClient.forModel(body, m).getJSONObject("generationConfig").has(GeminiClient.DEEP));
        org.json.JSONObject plain = new org.json.JSONObject().put("generationConfig", new org.json.JSONObject().put("maxOutputTokens", 10));
        org.junit.Assert.assertSame("a request without the marker is sent as it is", plain, GeminiClient.forModel(plain, "gemini-flash-latest"));
    }

    @Test public void unknownModelsGetNothing() {
        assertNull(GeminiClient.thinkingFor("gemini-flash-latest"));
        assertNull(GeminiClient.thinkingFor("gemini-2.5-pro"));
        assertNull(GeminiClient.thinkingFor(null));
    }
}
