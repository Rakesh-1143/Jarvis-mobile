package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class ClaudeClientTest {
    private static JSONObject turn(String role, String text) throws Exception {
        return new JSONObject().put("role", role).put("parts", new JSONArray().put(new JSONObject().put("text", text)));
    }

    @Test public void tellsClaudeKeysFromGeminiKeys() {
        assertTrue(ClaudeClient.isClaudeKey("sk-ant-api03-abc"));
        assertFalse(ClaudeClient.isClaudeKey("AIzaSyAbc"));
        assertFalse(ClaudeClient.isClaudeKey(null));
    }

    @Test public void keyShapes() {
        assertTrue(AiKeys.looksValid("AIza" + "a".repeat(30)));
        assertTrue(AiKeys.looksValid("sk-ant-api03-" + "Ab9_-".repeat(18)));
        assertFalse(AiKeys.looksValid("sk-ant-short"));
        assertFalse(AiKeys.looksValid("hello world"));
        assertNotNull(AiKeys.problem(""));
        assertNotNull(AiKeys.problem("sk-ant-admin01-" + "a".repeat(40)));
        assertNull(AiKeys.problem("  sk-ant-api03-" + "a".repeat(40) + " "));
    }

    @Test public void translatesTheBrainRequest() throws Exception {
        JSONObject g = new JSONObject()
                .put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", "You are Jarvis."))))
                .put("contents", new JSONArray().put(turn("user", "Heard: hi")).put(turn("model", "{\"answer\":\"Hello\"}")).put(turn("user", "Heard: play believer")))
                .put("generationConfig", new JSONObject().put("maxOutputTokens", 1024).put("temperature", 0.2).put("responseMimeType", "application/json"));
        JSONObject c = ClaudeClient.fromGemini(g, true);
        assertEquals(ClaudeClient.MODEL, c.getString("model"));
        assertTrue(c.getString("system").startsWith("You are Jarvis."));
        assertTrue(c.getString("system").contains("only the JSON object"));
        JSONArray m = c.getJSONArray("messages");
        assertEquals(3, m.length());
        assertEquals("assistant", m.getJSONObject(1).getString("role"));
        assertEquals("Heard: play believer", m.getJSONObject(2).getJSONArray("content").getJSONObject(0).getString("text"));
        assertFalse("current models refuse temperature", c.has("temperature"));
        assertTrue(c.getInt("max_tokens") >= 2048);
        assertEquals("low", c.getJSONObject("output_config").getString("effort"));
        g.getJSONObject("generationConfig").put(GeminiClient.DEEP, true); // the brain: reading the request thinks more
        assertEquals("medium", ClaudeClient.fromGemini(g, true).getJSONObject("output_config").getString("effort"));
        g.getJSONObject("generationConfig").remove(GeminiClient.DEEP);
        assertEquals("default", c.getString("fallbacks"));
        assertFalse(ClaudeClient.fromGemini(g, false).has("fallbacks"));
    }

    @Test public void imagesSearchAndNoPrefill() throws Exception {
        JSONObject withImage = new JSONObject().put("role", "user").put("parts", new JSONArray()
                .put(new JSONObject().put("text", "what is this"))
                .put(new JSONObject().put("inlineData", new JSONObject().put("mimeType", "image/jpeg").put("data", "AAAA"))));
        JSONObject g = new JSONObject()
                .put("contents", new JSONArray().put(turn("model", "stray")).put(withImage).put(turn("user", "and this")).put(turn("model", "prefill")))
                .put("tools", new JSONArray().put(new JSONObject().put("google_search", new JSONObject())));
        JSONObject c = ClaudeClient.fromGemini(g, false);
        JSONArray m = c.getJSONArray("messages");
        assertEquals("first assistant turn and trailing prefill are dropped; user turns merge", 1, m.length());
        JSONArray content = m.getJSONObject(0).getJSONArray("content");
        assertEquals(3, content.length());
        assertEquals("image", content.getJSONObject(1).getString("type"));
        assertEquals("image/jpeg", content.getJSONObject(1).getJSONObject("source").getString("media_type"));
        assertEquals("web_search", c.getJSONArray("tools").getJSONObject(0).getString("name"));
        assertFalse(c.has("system"));
    }

    @Test public void readsReplies() throws Exception {
        JSONObject r = new JSONObject().put("stop_reason", "end_turn").put("content", new JSONArray()
                .put(new JSONObject().put("type", "thinking").put("thinking", ""))
                .put(new JSONObject().put("type", "text").put("text", "Let me check. "))
                .put(new JSONObject().put("type", "web_search_tool_result"))
                .put(new JSONObject().put("type", "text").put("text", "It is "))
                .put(new JSONObject().put("type", "text").put("text", "sunny.")));
        // The line before the search is not the answer and is not spoken.
        assertEquals("It is sunny.", ClaudeClient.replyText(r));
        JSONObject refused = new JSONObject().put("stop_reason", "refusal").put("content", new JSONArray());
        try { ClaudeClient.replyText(refused); fail(); } catch (Exception expected) { /* refused replies must throw */ }
    }

    @Test public void errorsMapToProblems() {
        assertEquals(GeminiClient.Problem.BAD_KEY, ClaudeClient.problemFor(401, "{\"error\":{\"type\":\"authentication_error\"}}"));
        assertEquals(GeminiClient.Problem.NO_CREDIT, ClaudeClient.problemFor(400, "Your credit balance is too low"));
        assertEquals(GeminiClient.Problem.RATE_LIMIT, ClaudeClient.problemFor(429, ""));
        assertNull(ClaudeClient.problemFor(529, "overloaded_error"));
        assertNull(ClaudeClient.problemFor(500, ""));
        for (GeminiClient.Problem p : GeminiClient.Problem.values()) {
            assertFalse(GeminiClient.problemText(p, true).isEmpty());
            if (p != GeminiClient.Problem.DAILY_LIMIT && p != GeminiClient.Problem.NO_KEY && p != GeminiClient.Problem.NO_CREDIT)
                assertFalse(p + " names Gemini for a Claude key", GeminiClient.problemText(p, true).contains("Gemini"));
        }
    }
}
