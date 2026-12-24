package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.HashSet;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class AiProvidersTest {
    private static final String PIC = java.util.Base64.getEncoder().encodeToString(new byte[]{1, 2, 3});

    private static JSONObject turn(String role, String text) throws Exception {
        return new JSONObject().put("role", role).put("parts", new JSONArray().put(new JSONObject().put("text", text)));
    }

    private static JSONObject agentRequest() throws Exception {
        return AgentCall.body("You are the screen agent.", "Screen: Settings", new byte[]{1, 2, 3});
    }

    private static OpenAiClient.Opts opts(AiProvider p, String model) {
        OpenAiClient.Opts o = new OpenAiClient.Opts();
        o.provider = p;
        o.model = model;
        o.images = AiProvider.seesImages(p, model);
        return o;
    }

    // ---- Which service a key belongs to ----

    @Test public void keyPrefixesNameTheirService() {
        assertEquals(AiProvider.CLAUDE, AiProvider.strongDetect("sk-ant-api03-abc"));
        assertEquals(AiProvider.GEMINI, AiProvider.strongDetect("AIzaSyAbc"));
        assertEquals(AiProvider.GROK, AiProvider.strongDetect("xai-abc"));
        assertEquals(AiProvider.GROQ, AiProvider.strongDetect("gsk_abc"));
        assertEquals(AiProvider.OPENROUTER, AiProvider.strongDetect("sk-or-v1-abc"));
        assertEquals(AiProvider.OPENAI, AiProvider.strongDetect("sk-proj-abc"));
        assertNull("plain sk- is shared by OpenAI and DeepSeek", AiProvider.strongDetect("sk-abc"));
        assertNull(AiProvider.strongDetect("abcdefABCDEF1234567890abcdefABCD"));
        assertEquals(AiProvider.DEEPSEEK, AiProvider.guess("sk-0123456789abcdef0123456789abcdef"));
        assertEquals(AiProvider.OPENAI, AiProvider.guess("sk-" + "Ab".repeat(24)));
    }

    @Test public void resolvePrefersTheOwnersChoiceButNeverSendsAClearKeyElsewhere() {
        String sk = "sk-" + "a".repeat(40);
        assertEquals(AiProvider.DEEPSEEK, AiProvider.resolve(sk, AiProvider.DEEPSEEK, true));
        assertEquals("a saved shared-prefix choice still fits a new sk- key", AiProvider.DEEPSEEK, AiProvider.resolve(sk, AiProvider.DEEPSEEK, false));
        assertEquals(AiProvider.OPENAI, AiProvider.resolve(sk, null, false));
        // A Claude key copied from KALKI's page goes to Claude, whatever was picked for an older key.
        assertEquals(AiProvider.CLAUDE, AiProvider.resolve("sk-ant-api03-xyz", AiProvider.MISTRAL, false));
        assertEquals(AiProvider.CLAUDE, AiProvider.resolve("sk-ant-api03-xyz", AiProvider.CUSTOM, false));
        // An own address only gets the very key it was set up with.
        assertEquals(AiProvider.CUSTOM, AiProvider.resolve(sk, AiProvider.CUSTOM, true));
        assertEquals(AiProvider.OPENAI, AiProvider.resolve(sk, AiProvider.CUSTOM, false));
        assertEquals(AiProvider.MISTRAL, AiProvider.resolve("abcdefABCDEF1234567890abcdefABCD", AiProvider.MISTRAL, false));
        assertEquals("unknown shapes stay with Gemini as before", AiProvider.GEMINI, AiProvider.resolve("abcdefABCDEF1234567890abcdefABCD", null, false));
        assertFalse(AiProvider.fits("xai-abc", AiProvider.OPENAI));
        assertTrue(AiProvider.fits("xai-abc", AiProvider.CUSTOM));
    }

    @Test public void keysPastedForAServiceMustFitIt() {
        assertNull(AiKeys.problem("xai-" + "a".repeat(40), AiProvider.GROK));
        assertNull(AiKeys.problem("sk-" + "a".repeat(40), AiProvider.DEEPSEEK));
        assertNull(AiKeys.problem("abcdefABCDEF1234567890abcdefABCD", AiProvider.MISTRAL));
        String wrong = AiKeys.problem("xai-" + "a".repeat(40), AiProvider.OPENAI);
        assertTrue(wrong, wrong.contains("Grok"));
        assertNotNull(AiKeys.problem("abcdefABCDEF1234567890abcdefABCD", AiProvider.CLAUDE));
        assertNotNull(AiKeys.problem("sk-admin-" + "a".repeat(40), AiProvider.OPENAI));
        assertNotNull(AiKeys.problem("has a space in it 1234567890", AiProvider.CUSTOM));
        assertEquals("That isn't a whole Gemini key (it looks like AQ.… or AIza…). Copy it again. Nothing was saved.", AiKeys.problem("AIzaShort", AiProvider.GEMINI));
        assertEquals("That isn't a whole Mistral key. Copy it again. Nothing was saved.", AiKeys.problem("half", AiProvider.MISTRAL));
        assertTrue(AiKeys.problem("sk-admin-1", AiProvider.OPENAI).contains("admin key"));
        assertTrue(AiKeys.problem("", AiProvider.GEMINI).contains("Paste your key first"));
        assertTrue(AiKeys.looksValid("gsk_" + "a".repeat(40)));
        assertFalse(AiKeys.looksValid("AIzaShort"));
    }

    @Test public void ownAddressesAreHttpsOnlyAndTidied() {
        assertEquals("https://api.example.com/v1", AiProvider.cleanBaseUrl(" https://api.example.com/v1/chat/completions/ "));
        assertEquals("https://llm.example.org", AiProvider.cleanBaseUrl("llm.example.org"));
        assertEquals("https://llm.example.org:8443/v1", AiProvider.cleanBaseUrl("https://llm.example.org:8443/v1"));
        assertNull("no plain-text addresses: the key would travel unprotected", AiProvider.cleanBaseUrl("http://api.example.com/v1"));
        assertNull(AiProvider.cleanBaseUrl("https://user@evil.example.com"));
        assertNull(AiProvider.cleanBaseUrl("https://localhost/v1"));
        assertNull(AiProvider.cleanBaseUrl(""));
        assertEquals("api.example.com", AiProvider.host(new AiProvider.Choice(AiProvider.CUSTOM, "m", "https://api.example.com/v1")));
        assertEquals("api.grok.com", AiProvider.host(new AiProvider.Choice(AiProvider.GROK, "grok-4.7", "")));
        assertEquals("api.groq.com", AiSetupDialogs.hostOf(AiProvider.GROQ.baseUrl));
        assertEquals("wxyz", AiSetupDialogs.tail("xai-abcdefghwxyz"));
        assertEquals("short keys show nothing", "", AiSetupDialogs.tail("abc"));
    }

    @Test public void everyServiceHasAnAddressAndModels() {
        for (AiProvider p : AiProvider.values()) {
            if (p == AiProvider.CUSTOM) continue;
            assertTrue(p + " address", p.baseUrl.startsWith("https://"));
            assertFalse(p + " models", p.defaultModel().isEmpty());
        }
        assertEquals(ClaudeClient.MODEL, AiProvider.CLAUDE.defaultModel());
        assertTrue(Arrays.asList(AiProvider.CLAUDE.models).containsAll(Arrays.asList("claude-opus-5-5", "claude-sonnet-5-5", "claude-haiku-5-5")));
        assertFalse(AiProvider.seesImages(AiProvider.GROQ, "llama-3.3-70b-versatile"));
        assertFalse(AiProvider.seesImages(AiProvider.DEEPSEEK, "deepseek-v4-pro"));
        assertTrue(AiProvider.seesImages(AiProvider.DEEPSEEK, "deepseek-flash"));
        assertTrue(AiProvider.seesImages(AiProvider.OPENAI, "gpt-6-luna"));
    }

    // ---- OpenAI-compatible requests ----

    @Test public void translatesTheBrainRequestToChatCompletions() throws Exception {
        JSONObject g = new JSONObject()
                .put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", "You are Jarvis."))))
                .put("contents", new JSONArray().put(turn("user", "Heard: hi")).put(turn("model", "{\"answer\":\"Hello\"}")).put(turn("user", "Heard: play believer")).put(turn("model", "prefill")))
                .put("generationConfig", new JSONObject().put("maxOutputTokens", 1024).put("temperature", 0.2).put("responseMimeType", "application/json").put(GeminiClient.DEEP, true));
        JSONObject c = OpenAiClient.fromGemini(g, opts(AiProvider.GROK, "grok-4.7"));
        assertEquals("grok-4.7", c.getString("model"));
        JSONArray m = c.getJSONArray("messages");
        assertEquals("system", m.getJSONObject(0).getString("role"));
        assertTrue(m.getJSONObject(0).getString("content").startsWith("You are Jarvis."));
        assertTrue(m.getJSONObject(0).getString("content").contains("only the JSON object"));
        assertEquals("the last assistant turn is dropped", 4, m.length());
        assertEquals("assistant", m.getJSONObject(2).getString("role"));
        assertEquals("Heard: play believer", m.getJSONObject(3).getString("content"));
        assertEquals(0.2, c.getDouble("temperature"), 1e-9);
        assertEquals("Grok 4.7 thinks: more room, and a medium effort for a request read deeply", 4096, c.getInt("max_tokens"));
        assertEquals("medium", c.getString("reasoning_effort"));
        assertFalse(c.has("stream"));
        assertFalse("Jarvis's own markers never go out", c.toString().contains(GeminiClient.DEEP));
    }

    @Test public void openAiGetsReasoningSettingsAndNoTemperature() throws Exception {
        JSONObject c = OpenAiClient.fromGemini(agentRequest(), opts(AiProvider.OPENAI, "gpt-6-luna"));
        assertTrue(c.has("max_completion_tokens"));
        assertFalse(c.has("max_tokens"));
        assertFalse(c.has("temperature"));
        assertEquals("low", c.getString("reasoning_effort"));
        OpenAiClient.Opts o = opts(AiProvider.OPENAI, "gpt-6-luna");
        o.drop = new HashSet<>(Arrays.asList("reasoning_effort", "max_completion_tokens"));
        o.stream = true;
        JSONObject again = OpenAiClient.fromGemini(agentRequest(), o);
        assertFalse(again.has("reasoning_effort"));
        assertTrue(again.has("max_tokens"));
        assertTrue(again.getBoolean("stream"));
    }

    @Test public void screenshotsGoAsDataUrlsOrAsANote() throws Exception {
        JSONArray parts = OpenAiClient.fromGemini(agentRequest(), opts(AiProvider.OPENAI, "gpt-6-luna")).getJSONArray("messages").getJSONObject(1).getJSONArray("content");
        assertEquals("text", parts.getJSONObject(0).getString("type"));
        assertEquals("data:image/jpeg;base64," + PIC, parts.getJSONObject(1).getJSONObject("image_url").getString("url"));
        JSONArray mistral = OpenAiClient.fromGemini(agentRequest(), opts(AiProvider.MISTRAL, "mistral-small-latest")).getJSONArray("messages").getJSONObject(1).getJSONArray("content");
        assertEquals("data:image/jpeg;base64," + PIC, mistral.getJSONObject(1).getString("image_url"));
        String blind = OpenAiClient.fromGemini(agentRequest(), opts(AiProvider.GROQ, "llama-3.3-70b-versatile")).getJSONArray("messages").getJSONObject(1).getString("content");
        assertTrue(blind.contains("Screen: Settings"));
        assertTrue(blind.contains(OpenAiClient.NO_IMAGE_NOTE));
        assertFalse(blind.contains(PIC));
    }

    @Test public void liveQuestionsSayThereIsNoSearch() throws Exception {
        JSONObject g = new JSONObject().put("contents", new JSONArray().put(turn("user", "IPL score")))
                .put("tools", new JSONArray().put(new JSONObject().put("google_search", new JSONObject())));
        JSONObject c = OpenAiClient.fromGemini(g, opts(AiProvider.DEEPSEEK, "deepseek-flash"));
        assertFalse(c.has("tools"));
        assertTrue(c.getJSONArray("messages").getJSONObject(0).getString("content").contains("can't search the web"));
    }

    @Test public void readsRepliesAndStreams() throws Exception {
        assertEquals("Hi Boss", OpenAiClient.replyText(new JSONObject("{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"Hi Boss\"}}]}")));
        assertEquals("Hi", OpenAiClient.replyText(new JSONObject("{\"choices\":[{\"message\":{\"content\":[{\"type\":\"thinking\",\"thinking\":[]},{\"type\":\"text\",\"text\":\"Hi\"}]}}]}")));
        try { OpenAiClient.replyText(new JSONObject("{\"choices\":[{\"message\":{\"content\":null,\"refusal\":\"No.\"}}]}")); fail(); } catch (Exception expected) { /* refused */ }
        try { OpenAiClient.replyText(new JSONObject("{\"choices\":[{\"message\":{\"content\":\"  \"}}]}")); fail(); } catch (Exception expected) { /* empty */ }
        assertEquals("{\"act", OpenAiClient.streamedText("{\"choices\":[{\"index\":0,\"delta\":{\"content\":\"{\\\"act\"}}]}"));
        assertEquals("", OpenAiClient.streamedText("{\"choices\":[{\"delta\":{\"reasoning_content\":\"hmm\"}}]}"));
        assertEquals("", OpenAiClient.streamedText("[DONE]"));
        assertEquals("", OpenAiClient.streamedText("{\"choices\":[]}"));
        assertTrue(OpenAiClient.streamedError("{\"error\":{\"message\":\"overloaded\"}}"));
        assertFalse(OpenAiClient.streamedError("{\"choices\":[]}"));
    }

    @Test public void streamedStepIsActedOnEarly() {
        String[] events = {"{\"choices\":[{\"delta\":{\"role\":\"assistant\",\"content\":\"\"}}]}",
                "{\"choices\":[{\"delta\":{\"content\":\"{\\\"action\\\":\\\"tap\\\",\"}}]}",
                "{\"choices\":[{\"delta\":{\"content\":\"\\\"target\\\":\\\"Wi-Fi\\\",\\\"then\"}}]}",
                "{\"choices\":[{\"delta\":{\"content\":\"\\\":[{\\\"action\\\":\\\"back\\\"}]}\"}}]}"};
        LiveText t = new LiveText();
        String first = null;
        for (String e : events) { t.add(OpenAiClient.streamedText(e)); if (first == null) first = AgentStream.firstStep(t.text()); }
        assertNotNull(first);
        assertTrue(first.contains("Wi-Fi"));
        assertTrue(AgentCall.complete(t.text()));
    }

    @Test public void errorRepliesNameTheRightProblem() {
        assertEquals(GeminiClient.Problem.BAD_KEY, OpenAiClient.problemFor(401, "{\"error\":{\"code\":\"invalid_api_key\"}}"));
        assertEquals(GeminiClient.Problem.NO_CREDIT, OpenAiClient.problemFor(429, "{\"error\":{\"code\":\"insufficient_quota\"}}"));
        assertEquals(GeminiClient.Problem.NO_CREDIT, OpenAiClient.problemFor(402, "Insufficient Balance"));
        assertEquals(GeminiClient.Problem.RATE_LIMIT, OpenAiClient.problemFor(429, "Rate limit reached for requests per minute"));
        assertEquals(GeminiClient.Problem.DAILY_LIMIT, OpenAiClient.problemFor(429, "Rate limit reached on tokens per day (TPD)"));
        assertEquals(GeminiClient.Problem.NO_MODEL, OpenAiClient.problemFor(404, "{\"error\":{\"code\":\"model_not_found\"}}"));
        assertEquals(GeminiClient.Problem.NO_MODEL, OpenAiClient.problemFor(400, "The model `gpt-x` does not exist"));
        assertNull(OpenAiClient.problemFor(503, "busy"));
        assertNull(OpenAiClient.problemFor(-1, ""));
        assertEquals("max_tokens", OpenAiClient.refusedSetting(400, "Unsupported parameter: 'max_tokens' is not supported with this model. Use 'max_completion_tokens' instead."));
        assertEquals("temperature", OpenAiClient.refusedSetting(400, "Unsupported value: 'temperature' does not support 0.1 with this model."));
        assertNull(OpenAiClient.refusedSetting(500, "temperature unsupported"));
        assertTrue(OpenAiClient.refusedImages(400, "This model does not support image input"));
        assertFalse(OpenAiClient.refusedImages(401, "image"));
        assertArrayEquals(new String[]{"grok-4.6", "grok-4.7"}, OpenAiClient.models(AiProvider.GROK, "grok-4.6"));
        assertArrayEquals(new String[]{"grok-4.7"}, OpenAiClient.models(AiProvider.GROK, ""));
        assertArrayEquals(new String[]{"my-model"}, OpenAiClient.models(AiProvider.CUSTOM, "my-model"));
    }

    @Test public void problemsNameThePickedService() {
        for (GeminiClient.Problem p : GeminiClient.Problem.values()) {
            for (AiProvider who : AiProvider.values()) {
                String said = GeminiClient.problemText(p, who);
                assertFalse(said.isEmpty());
                if (who != AiProvider.GEMINI && p != GeminiClient.Problem.NO_KEY) assertFalse(who + " " + p + ": " + said, said.contains("Gemini"));
            }
        }
        assertTrue(GeminiClient.problemText(GeminiClient.Problem.BAD_KEY, AiProvider.GROK).contains("Grok"));
    }

    // ---- Claude: picked model and streaming ----

    @Test public void claudeUsesThePickedModel() throws Exception {
        JSONObject g = new JSONObject().put("contents", new JSONArray().put(turn("user", "hi")));
        assertEquals("claude-sonnet-5-5", ClaudeClient.fromGemini(g, true, "claude-sonnet-5-5").getString("model"));
        assertEquals("default", ClaudeClient.fromGemini(g, true, "claude-sonnet-5-5").getString("fallbacks"));
        assertFalse("Haiku has no fallback model", ClaudeClient.fromGemini(g, true, "claude-haiku-5-5").has("fallbacks"));
        assertEquals(ClaudeClient.MODEL, ClaudeClient.fromGemini(g, false, "").getString("model"));
    }

    @Test public void readsClaudeStreamEvents() {
        assertEquals("Hello", ClaudeClient.streamedText("{\"type\":\"content_block_delta\",\"index\":1,\"delta\":{\"type\":\"text_delta\",\"text\":\"Hello\"}}"));
        assertEquals("", ClaudeClient.streamedText("{\"type\":\"content_block_delta\",\"index\":0,\"delta\":{\"type\":\"thinking_delta\",\"thinking\":\"\"}}"));
        assertEquals("", ClaudeClient.streamedText("{\"type\":\"message_start\",\"message\":{}}"));
        assertEquals("", ClaudeClient.streamedText("not json"));
        assertTrue(ClaudeClient.streamedFailure("{\"type\":\"error\",\"error\":{\"type\":\"overloaded_error\"}}"));
        assertTrue(ClaudeClient.streamedFailure("{\"type\":\"message_delta\",\"delta\":{\"stop_reason\":\"refusal\"}}"));
        assertFalse(ClaudeClient.streamedFailure("{\"type\":\"message_delta\",\"delta\":{\"stop_reason\":\"end_turn\"}}"));
    }

    @Test public void warmUpGoesToThePickedService() {
        assertEquals("https://api.grok.com/v1/models", Speed.warmUrl(new AiProvider.Choice(AiProvider.GROK, "grok-4.7", ""), "g"));
        assertEquals("https://api.anthropic.com/v1/models/claude-haiku-5-5", Speed.warmUrl(new AiProvider.Choice(AiProvider.CLAUDE, "claude-haiku-5-5", ""), "g"));
        assertEquals("https://api.example.com/v1/models", Speed.warmUrl(new AiProvider.Choice(AiProvider.CUSTOM, "m", "https://api.example.com/v1"), "g"));
        assertTrue(Speed.warmUrl(new AiProvider.Choice(AiProvider.GEMINI, "", ""), "gemini-3.6-flash").endsWith("/gemini-3.6-flash"));
    }
}
