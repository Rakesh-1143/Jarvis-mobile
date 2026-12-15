package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/** The brain's request starts with the parts that rarely change, so the AI can reuse it from its cache. */
public class BrainCacheTest {
    @Test public void sameAppsInAnyOrderGiveTheSameText() {
        String a = GeminiClient.brainSystem("Rules.", Arrays.asList("YouTube", "WhatsApp", "camera"), "");
        String b = GeminiClient.brainSystem("Rules.", Arrays.asList("camera", "YouTube", "WhatsApp"), "");
        assertEquals(a, b);
        assertTrue(a.startsWith("Rules.\nInstalled apps"));
        assertTrue(a.endsWith("camera, WhatsApp, YouTube"));
    }

    @Test public void factsComeAfterTheAppsAndBlanksAreSkipped() {
        String s = GeminiClient.brainSystem("R", Arrays.asList("Maps", " ", null), "My wife is Sita");
        assertTrue(s.contains(": Maps\nFacts the user asked you to remember:\nMy wife is Sita"));
        assertFalse(GeminiClient.brainSystem("R", null, null).contains("Facts"));
    }

    @Test public void claudeRequestsAskForCaching() throws Exception {
        JSONObject g = new JSONObject().put("contents", new JSONArray().put(new JSONObject().put("role", "user")
                .put("parts", new JSONArray().put(new JSONObject().put("text", "hi")))));
        assertEquals("ephemeral", ClaudeClient.fromGemini(g, false).getJSONObject("cache_control").getString("type"));
    }
}
