package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.HashSet;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/** Every AI service gets requests it takes, quick reasoning settings, the right address and a fallback model. */
public class ProviderParityTest {
    private static OpenAiClient.Opts opts(AiProvider p, String model) {
        OpenAiClient.Opts o = new OpenAiClient.Opts();
        o.provider = p;
        o.model = model;
        o.images = AiProvider.seesImages(p, model);
        return o;
    }

    private static JSONObject agentStep() throws Exception {
        return AgentCall.body("You are the screen agent.", "Screen: Settings", null);
    }

    private static JSONObject agentStepWithShot() throws Exception {
        return AgentCall.body("You are the screen agent.", "Screen: Settings", new byte[]{1, 2, 3});
    }

    // ---- Reasoning models get the settings their service requires ----

    @Test public void openAiReasonersOnAnyAddressGetMaxCompletionTokensAndNoTemperature() throws Exception {
        for (String m : new String[]{"o3", "o4-mini", "gpt-5", "gpt-5.4-mini", "gpt-6-luna"}) {
            JSONObject c = OpenAiClient.fromGemini(agentStep(), opts(AiProvider.CUSTOM, m));
            assertTrue(m, c.has("max_completion_tokens"));
            assertFalse(m, c.has("max_tokens"));
            assertFalse(m, c.has("temperature"));
            assertEquals(m, "low", c.getString("reasoning_effort"));
        }
        JSONObject plain = OpenAiClient.fromGemini(agentStep(), opts(AiProvider.CUSTOM, "llama3:8b"));
        assertTrue(plain.has("max_tokens"));
        assertFalse(plain.has("reasoning_effort"));
        assertEquals(0.1, plain.getDouble("temperature"), 1e-9);
    }

    @Test public void olderOpenAiModelsKeepTheirTemperatureAndGetNoEffort() throws Exception {
        for (String m : new String[]{"gpt-4.1", "gpt-4o-mini", "chatgpt-4o-latest", "gpt-5-chat-latest"}) {
            JSONObject c = OpenAiClient.fromGemini(agentStep(), opts(AiProvider.OPENAI, m));
            assertTrue(m, c.has("max_completion_tokens"));
            assertFalse(m + " would be refused with a 400 first", c.has("reasoning_effort"));
            assertEquals(m, 0.1, c.getDouble("temperature"), 1e-9);
            assertEquals(m, 3072, c.getInt("max_completion_tokens"));
        }
    }

    @Test public void grokDeepSeekAndGptOssAreToldToThinkBriefly() throws Exception {
        JSONObject grok = OpenAiClient.fromGemini(agentStep(), opts(AiProvider.GROK, "grok-4.7"));
        assertEquals("grok-4.7 thinks at high unless told", "low", grok.getString("reasoning_effort"));
        assertTrue(grok.has("max_tokens"));
        assertEquals(4096, grok.getInt("max_tokens"));
        assertFalse("grok-4-0709 refuses reasoning_effort", OpenAiClient.fromGemini(agentStep(), opts(AiProvider.GROK, "grok-4-0709")).has("reasoning_effort"));
        assertFalse(OpenAiClient.fromGemini(agentStep(), opts(AiProvider.GROK, "grok-4-1-fast-reasoning")).has("reasoning_effort"));
        assertTrue(OpenAiClient.grokThinks("grok-4.6"));
        assertTrue(OpenAiClient.grokThinks("grok-5"));
        assertTrue(OpenAiClient.grokThinks("grok-3-mini"));
        assertFalse(OpenAiClient.grokThinks("grok-4"));
        assertFalse(OpenAiClient.grokThinks("grok-99999999999999"));

        JSONObject ds = OpenAiClient.fromGemini(agentStep(), opts(AiProvider.DEEPSEEK, "deepseek-flash"));
        assertEquals("DeepSeek thinks at high unless told", "low", ds.getString("reasoning_effort"));
        assertTrue(ds.has("max_tokens"));
        JSONObject deep = new JSONObject(agentStep().toString());
        deep.getJSONObject("generationConfig").put(GeminiClient.DEEP, true);
        assertEquals("DeepSeek has no medium", "high", OpenAiClient.fromGemini(deep, opts(AiProvider.DEEPSEEK, "deepseek-v4-pro")).getString("reasoning_effort"));

        assertEquals("low", OpenAiClient.fromGemini(agentStep(), opts(AiProvider.GROQ, "openai/gpt-oss-120b")).getString("reasoning_effort"));
        assertFalse(OpenAiClient.fromGemini(agentStep(), opts(AiProvider.GROQ, "llama-3.3-70b-versatile")).has("reasoning_effort"));
        assertEquals("Qwen would write its thinking into the answer", "none", OpenAiClient.fromGemini(agentStep(), opts(AiProvider.GROQ, "qwen/qwen3.8-27b")).getString("reasoning_effort"));
        assertFalse(OpenAiClient.fromGemini(agentStep(), opts(AiProvider.MISTRAL, "mistral-small-latest")).has("reasoning_effort"));
    }

    @Test public void openRouterGetsItsOwnReasoningSetting() throws Exception {
        JSONObject c = OpenAiClient.fromGemini(agentStep(), opts(AiProvider.OPENROUTER, "openai/gpt-6-luna"));
        assertEquals("low", c.getJSONObject("reasoning").getString("effort"));
        assertFalse(c.has("reasoning_effort"));
        OpenAiClient.Opts o = opts(AiProvider.OPENROUTER, "openai/gpt-6-luna");
        o.drop = new HashSet<>(Arrays.asList("reasoning"));
        assertFalse(OpenAiClient.fromGemini(agentStep(), o).has("reasoning"));
    }

    @Test public void theRefusedSettingIsTheOneInQuotes() {
        assertEquals("temperature", OpenAiClient.refusedSetting(400, "Reasoning models don't support 'temperature'; unsupported value."));
        assertEquals("reasoning_effort", OpenAiClient.refusedSetting(400, "{\"error\":{\"message\":\"Argument not supported on this model: `reasoning_effort`\"}}"));
        assertEquals("reasoning", OpenAiClient.refusedSetting(400, "Unrecognized request argument supplied: \"reasoning\""));
        assertEquals("max_tokens", OpenAiClient.refusedSetting(400, "Unsupported parameter: 'max_tokens' is not supported with this model. Use 'max_completion_tokens' instead."));
        assertEquals("plain words still work", "temperature", OpenAiClient.refusedSetting(400, "temperature is not supported"));
        assertNull("the word reasoning alone is no setting", OpenAiClient.refusedSetting(400, "invalid request for reasoning models"));
    }

    // ---- Text-only models get text-only requests ----

    @Test public void textOnlyModelsGetNoPicture() throws Exception {
        assertFalse(AiProvider.seesImages(AiProvider.OPENROUTER, "openai/gpt-oss-120b"));
        assertFalse(AiProvider.seesImages(AiProvider.OPENROUTER, "deepseek/deepseek-v4-pro"));
        assertFalse(AiProvider.seesImages(AiProvider.GROK, "grok-code-fast-1"));
        assertFalse(AiProvider.seesImages(AiProvider.GROK, "grok-3-mini"));
        assertFalse(AiProvider.seesImages(AiProvider.OPENAI, "o3-mini"));
        assertFalse(AiProvider.seesImages(AiProvider.CUSTOM, "gpt-oss:20b"));
        assertTrue(AiProvider.seesImages(AiProvider.GROK, "grok-4.7"));
        assertTrue(AiProvider.seesImages(AiProvider.OPENROUTER, "anthropic/claude-sonnet-5.5"));
        assertTrue(AiProvider.seesImages(AiProvider.DEEPSEEK, "deepseek-flash"));
        assertFalse(AiRoute.seesImages(new AiProvider.Choice(AiProvider.GROK, "grok-code-fast-1", "")));
        assertTrue(AiRoute.seesImages(new AiProvider.Choice(AiProvider.CLAUDE, "claude-haiku-5-5", "")));
        JSONObject c = OpenAiClient.fromGemini(agentStepWithShot(), opts(AiProvider.GROK, "grok-code-fast-1"));
        Object content = c.getJSONArray("messages").getJSONObject(1).get("content");
        assertTrue("one plain text turn", content instanceof String);
        assertFalse(content.toString().contains("data:image"));
    }

    // ---- xAI's address ----

    @Test public void grokUsesXaisDocumentedAddressAndOnlyXaisOther() {
        assertEquals("https://api.grok.com/v1", AiProvider.GROK.baseUrl);
        AiProvider.Choice ch = new AiProvider.Choice(AiProvider.GROK, "grok-4.7", "");
        String first = ch.base();
        AiProvider.leaveGrokAddress(first);
        String second = ch.base();
        assertNotEquals(first, second);
        // A second request that failed at the first address at the same time stays on the other one (no flip back).
        AiProvider.leaveGrokAddress(first);
        assertEquals(second, ch.base());
        AiProvider.leaveGrokAddress(second);
        assertEquals(first, ch.base());
        assertEquals(new HashSet<>(Arrays.asList("https://api.grok.com/v1", "https://api.x.ai/v1")), new HashSet<>(Arrays.asList(first, second)));
        assertTrue(OpenAiClient.otherGrokAddress(AiProvider.GROK, -1, true));
        assertTrue("a redirect is never followed with the key", OpenAiClient.otherGrokAddress(AiProvider.GROK, 301, false));
        assertFalse(OpenAiClient.otherGrokAddress(AiProvider.GROK, 401, false));
        assertFalse("other services never switch address", OpenAiClient.otherGrokAddress(AiProvider.OPENAI, 301, false));
        assertFalse(OpenAiClient.otherGrokAddress(AiProvider.CUSTOM, -1, true));
        assertTrue(AiProvider.keyHosts(AiProvider.GROK, "api.grok.com").contains("api.x.ai"));
        assertEquals("api.openai.com", AiProvider.keyHosts(AiProvider.OPENAI, "api.openai.com"));
        assertEquals("https://api.x.ai/v1/models", Speed.warmUrl(new AiProvider.Choice(AiProvider.CUSTOM, "m", "https://api.x.ai/v1"), "g"));
    }

    // ---- Errors: a short reason, and the fallback model once ----

    @Test public void rateLimitsTimeoutsAndBusyServersTryTheFallbackModel() {
        assertTrue(AiRoute.fallsBack(GeminiClient.Problem.RATE_LIMIT, 429));
        assertTrue(AiRoute.fallsBack(GeminiClient.Problem.DAILY_LIMIT, 429));
        assertTrue(AiRoute.fallsBack(GeminiClient.Problem.TIMEOUT, -2));
        assertTrue("busy", AiRoute.fallsBack(null, 503));
        assertTrue("Claude overloaded", AiRoute.fallsBack(ClaudeClient.problemFor(529, "overloaded_error"), 529));
        assertFalse("a refused key fails on every model", AiRoute.fallsBack(GeminiClient.Problem.BAD_KEY, 401));
        assertFalse(AiRoute.fallsBack(GeminiClient.Problem.NO_CREDIT, 402));
        assertFalse(AiRoute.fallsBack(GeminiClient.Problem.EMPTY, 400));
        assertFalse("no connection is the phone's problem", AiRoute.fallsBack(null, -1));
        assertEquals(GeminiClient.Problem.TIMEOUT, OpenAiClient.problemFor(-2, ""));
        assertEquals(GeminiClient.Problem.RATE_LIMIT, OpenAiClient.problemFor(429, "{\"code\":\"slow_down\"}"));
        for (AiProvider p : AiProvider.values()) {
            for (GeminiClient.Problem pr : new GeminiClient.Problem[]{GeminiClient.Problem.BAD_KEY, GeminiClient.Problem.NO_MODEL, GeminiClient.Problem.RATE_LIMIT, GeminiClient.Problem.TIMEOUT}) {
                String said = GeminiClient.problemText(pr, p);
                assertTrue(p + " " + pr + ": " + said, said.split("\\s+").length <= 20);
                assertTrue(p + " " + pr, said.contains(p.label));
            }
        }
    }

    @Test public void theFallbackModelIsTheServicesDefault() {
        // Each Groq model has its own free limit, so there the others follow too.
        assertArrayEquals(new String[]{"llama-3.1-8b-instant", "openai/gpt-oss-120b", "qwen/qwen3.8-27b", "openai/gpt-oss-20b"}, OpenAiClient.models(AiProvider.GROQ, "llama-3.1-8b-instant"));
        assertArrayEquals(new String[]{"openai/gpt-oss-20b", "openai/gpt-oss-120b", "qwen/qwen3.8-27b"}, OpenAiClient.models(AiProvider.GROQ, "openai/gpt-oss-20b"));
        assertArrayEquals(new String[]{"deepseek-v4-pro", "deepseek-flash"}, OpenAiClient.models(AiProvider.DEEPSEEK, "deepseek-v4-pro"));
    }

    /** Groq's models for words can't see: a picture goes to the one that can, and words stay with the picked model. */
    @Test public void aPictureGoesToTheGroqModelThatSees() throws Exception {
        AiProvider.Choice groq = new AiProvider.Choice(AiProvider.GROQ, "openai/gpt-oss-120b", "");
        assertFalse("the screen agent's steps stay with the picked model", AiRoute.seesImages(groq));
        assertTrue(AiRoute.looks(groq));
        assertFalse("a service without such a model", AiRoute.looks(new AiProvider.Choice(AiProvider.GROK, "grok-code-fast-1", "")));
        JSONObject words = new JSONObject().put("contents", new JSONArray().put(GeminiClient.turn("user", "What is this?")));
        assertEquals("openai/gpt-oss-120b", OpenAiClient.asked(groq, words)[0]);
        JSONObject picture = new JSONObject().put("contents", new JSONArray().put(GeminiClient.withImage("What is this?", new byte[]{1, 2, 3})));
        assertArrayEquals(new String[]{"qwen/qwen3.8-27b"}, OpenAiClient.asked(groq, picture));
        JSONObject sent = OpenAiClient.fromGemini(picture, opts(AiProvider.GROQ, "qwen/qwen3.8-27b"));
        assertEquals("data:image/jpeg;base64,AQID", sent.getJSONArray("messages").getJSONObject(0).getJSONArray("content").getJSONObject(1).getJSONObject("image_url").getString("url"));
        assertEquals("another service keeps its models", "gpt-6-luna", OpenAiClient.asked(new AiProvider.Choice(AiProvider.OPENAI, "gpt-6-luna", ""), picture)[0]);
        assertEquals("a request without messages", 3, OpenAiClient.asked(groq, new JSONObject()).length);
    }

    /** A model Groq has switched off is skipped like one that doesn't exist. */
    @Test public void aSwitchedOffModelIsGone() {
        assertEquals(GeminiClient.Problem.NO_MODEL, OpenAiClient.problemFor(400, "{\"error\":{\"message\":\"The model `llama-3.3-70b-versatile` has been decommissioned and is no longer supported.\",\"code\":\"model_decommissioned\"}}"));
        assertTrue(AiProvider.seesImages(AiProvider.GROQ, "qwen/qwen3.8-27b"));
        assertFalse(AiProvider.seesImages(AiProvider.GROQ, "openai/gpt-oss-120b"));
    }

    @Test public void modelsNamesMatchTheServicesLists() {
        assertEquals("grok-4.7", AiProvider.GROK.defaultModel());
        assertTrue(Arrays.asList(AiProvider.GROK.models).contains("grok-4.6"));
        assertEquals("deepseek-flash", AiProvider.DEEPSEEK.defaultModel());
        assertEquals("https://api.deepseek.com", AiProvider.DEEPSEEK.baseUrl);
        assertEquals(OpenAiClient.Think.NONE, OpenAiClient.think(AiProvider.DEEPSEEK, "deepseek-chat"));
        assertEquals(OpenAiClient.Think.ROUTER, OpenAiClient.think(AiProvider.OPENROUTER, "x-ai/grok-4.7"));
        assertEquals("gpt-6-luna", OpenAiClient.bare("openai/GPT-6-Luna"));
    }

    @Test public void voiceAnswersAndScreenQuestionsUseTheSameTranslation() throws Exception {
        JSONObject look = new JSONObject()
                .put("contents", new JSONArray().put(GeminiClient.turn("user", "What is on my screen?")))
                .put("generationConfig", new JSONObject().put("maxOutputTokens", 400).put("temperature", 0.3));
        JSONObject c = OpenAiClient.fromGemini(look, opts(AiProvider.OPENAI, "gpt-6-luna"));
        assertEquals("a reasoner gets room to think", 4096, c.getInt("max_completion_tokens"));
        assertFalse(c.has("temperature"));
        JSONObject m = OpenAiClient.fromGemini(look, opts(AiProvider.MISTRAL, "mistral-small-latest"));
        assertEquals(0.3, m.getDouble("temperature"), 1e-9);
        assertEquals(2048, m.getInt("max_tokens"));
    }
}
