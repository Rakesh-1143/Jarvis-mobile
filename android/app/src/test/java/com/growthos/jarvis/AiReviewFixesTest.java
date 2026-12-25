package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/** Fixes from the review of the AI service code (Claude web search, length caps, picture refusals, model pinning). */
public class AiReviewFixesTest {
    private static JSONObject liveRequest() throws Exception {
        return new JSONObject()
                .put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", "Answer briefly."))))
                .put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", new JSONArray().put(new JSONObject().put("text", "Cricket score?")))))
                .put("tools", new JSONArray().put(new JSONObject().put("google_search", new JSONObject())))
                .put("generationConfig", new JSONObject().put("maxOutputTokens", 1024));
    }

    // ---- Claude: web search turned off by the admin, effort on an older model ----

    @Test public void claudeRefusedPartsAreLeftOutNextTime() throws Exception {
        assertEquals("search", ClaudeClient.refusedPart(400, "{\"type\":\"error\",\"error\":{\"type\":\"invalid_request_error\",\"message\":\"Web search is not enabled for your organization.\"}}"));
        assertEquals("search", ClaudeClient.refusedPart(400, "tools.0: 'web_search_20260318' is not supported for this model"));
        assertEquals("effort", ClaudeClient.refusedPart(400, "output_config.effort: This model does not support the effort parameter."));
        assertNull("other 400s are not a refused part", ClaudeClient.refusedPart(400, "messages: prompt is too long"));
        assertNull(ClaudeClient.refusedPart(429, "web search rate limited"));

        JSONObject full = ClaudeClient.fromGemini(liveRequest(), false, "claude-opus-5-5");
        assertTrue(full.has("tools"));
        assertTrue(full.has("output_config"));
        JSONObject plain = ClaudeClient.fromGemini(liveRequest(), false, "claude-opus-5-5", new HashSet<>(Arrays.asList("search", "effort")));
        assertFalse(plain.has("tools"));
        assertFalse(plain.has("output_config"));
        assertEquals("claude-opus-5-5", plain.getString("model"));
        assertTrue(plain.getInt("max_tokens") >= 2048);
    }

    @Test public void claudeSpeaksOnlyTheAnswerAfterASearch() throws Exception {
        JSONObject r = new JSONObject("{\"stop_reason\":\"end_turn\",\"content\":["
                + "{\"type\":\"text\",\"text\":\"I'll search for the latest score.\"},"
                + "{\"type\":\"server_tool_use\",\"id\":\"s1\",\"name\":\"web_search\",\"input\":{\"query\":\"score\"}},"
                + "{\"type\":\"web_search_tool_result\",\"tool_use_id\":\"s1\",\"content\":[]},"
                + "{\"type\":\"text\",\"text\":\"India won \"},{\"type\":\"text\",\"text\":\"by 5 wickets.\",\"citations\":[]}]}");
        assertEquals("India won by 5 wickets.", ClaudeClient.replyText(r));
        JSONObject noSearch = new JSONObject("{\"content\":[{\"type\":\"text\",\"text\":\"Hello.\"}]}");
        assertEquals("Hello.", ClaudeClient.replyText(noSearch));
        JSONObject onlyBefore = new JSONObject("{\"content\":[{\"type\":\"text\",\"text\":\"Searching.\"},{\"type\":\"web_search_tool_result\",\"content\":[]}]}");
        assertEquals("nothing after the results: keep what there is", "Searching.", ClaudeClient.replyText(onlyBefore));
    }

    private static String delta(String text) throws Exception {
        return new JSONObject().put("type", "content_block_delta").put("index", 0)
                .put("delta", new JSONObject().put("type", "text_delta").put("text", text)).toString();
    }

    private static String start(String type) throws Exception {
        return new JSONObject().put("type", "content_block_start").put("index", 0).put("content_block", new JSONObject().put("type", type)).toString();
    }

    @Test public void claudeStreamHoldsTheLineBeforeASearch() throws Exception {
        ClaudeClient.AfterSearch s = new ClaudeClient.AfterSearch(true);
        StringBuilder said = new StringBuilder();
        for (String e : new String[]{start("text"), delta("I'll look "), delta("that up."), start("server_tool_use"),
                start("web_search_tool_result"), start("text"), delta("India "), delta("won.")}) said.append(s.feed(e));
        said.append(s.rest());
        assertEquals("India won.", said.toString());

        ClaudeClient.AfterSearch noSearch = new ClaudeClient.AfterSearch(true);
        StringBuilder all = new StringBuilder();
        for (String e : new String[]{start("text"), delta("It is "), delta("Monday.")}) all.append(noSearch.feed(e));
        assertEquals("held until the end when it never searched", "", all.toString());
        assertEquals("It is Monday.", noSearch.rest());

        ClaudeClient.AfterSearch agent = new ClaudeClient.AfterSearch(false);
        assertEquals("without search words pass at once", "{\"act", agent.feed(delta("{\"act")));
        assertEquals("", agent.rest());
    }

    // ---- OpenAI-compatible services: length caps and picture refusals ----

    @Test public void lengthCapIsReadFromTheRefusal() {
        assertEquals(8192, OpenAiClient.lengthLimit(400, "{\"error\":{\"message\":\"`max_tokens` must be less than or equal to `8192`, the maximum value for `max_tokens` is less than the `context_window` for this model\",\"type\":\"invalid_request_error\"}}"));
        assertEquals(8192, OpenAiClient.lengthLimit(400, "{\"error\":{\"message\":\"Invalid max_tokens value, the valid range of max_tokens is [1, 8192]\"}}"));
        assertEquals(16384, OpenAiClient.lengthLimit(400, "max_tokens is too large: 12288. This model supports at most 16384 completion tokens, whereas you provided 12288."));
        assertEquals(-1, OpenAiClient.lengthLimit(400, "Unsupported parameter: 'max_tokens' is not supported with this model. Use 'max_completion_tokens' instead."));
        assertEquals(-1, OpenAiClient.lengthLimit(429, "max_tokens <= 8192"));
        assertEquals(3000, OpenAiClient.lengthLimit(402, "{\"error\":{\"message\":\"This request requires more credits, or fewer max_tokens. You requested up to 12288 tokens, but can only afford 3000. To increase, visit https://openrouter.ai/settings/credits\",\"code\":402}}"));
        assertEquals("too little left to answer: out of credit", -1, OpenAiClient.lengthLimit(402, "requires more credits, or fewer max_tokens. You requested up to 2048 tokens, but can only afford 12."));
    }

    @Test public void groqsFreeLimitCountsTheReplyLengthAskedFor() {
        String large = "{\"error\":{\"message\":\"Request too large for model `openai/gpt-oss-120b` in organization `org_x` service tier `on_demand` on tokens per minute (TPM): Limit 8000, Requested 20300, please reduce your message size and try again.\",\"type\":\"tokens\",\"code\":\"rate_limit_exceeded\"}}";
        assertEquals("16384 was asked for, 12300 too many", 3984, OpenAiClient.lengthLeft(413, large, 16384));
        assertEquals("the question alone is too long", -1, OpenAiClient.lengthLeft(413, large, 12000));
        assertEquals("a full minute, not a large request", -1, OpenAiClient.lengthLeft(429, "Rate limit reached for model `x` on tokens per minute (TPM): Limit 8000, Used 3770, Requested 7374. Please try again in 23.5s.", 4096));
        assertEquals(-1, OpenAiClient.lengthLeft(413, "Payload too large", 4096));
        assertEquals("not asked a second time in vain", GeminiClient.Problem.EMPTY, OpenAiClient.problemFor(413, large));
    }

    @Test public void cappedLengthIsSentAndBothRefusedMeansNone() throws Exception {
        OpenAiClient.Opts o = new OpenAiClient.Opts();
        o.provider = AiProvider.GROQ;
        o.model = "llama-3.1-8b-instant";
        o.images = false;
        o.cap = 8192;
        JSONObject brain = new JSONObject().put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", new JSONArray().put(new JSONObject().put("text", "hi")))))
                .put("generationConfig", new JSONObject().put("maxOutputTokens", 4096));
        assertEquals(8192, OpenAiClient.fromGemini(brain, o).getInt("max_tokens"));
        o.drop = new HashSet<>(Arrays.asList("max_tokens", "max_completion_tokens"));
        JSONObject none = OpenAiClient.fromGemini(brain, o);
        assertFalse(none.has("max_tokens"));
        assertFalse(none.has("max_completion_tokens"));
        o.drop = Collections.emptySet();
        o.cap = 0;
        assertEquals(12288, OpenAiClient.fromGemini(brain, o).getInt("max_tokens"));
    }

    @Test public void openRouterTextOnlyModelRefusesPicturesWith404() {
        assertTrue(OpenAiClient.refusedImages(404, "{\"error\":{\"message\":\"No endpoints found that support image input\",\"code\":404}}"));
        assertFalse("a plain unknown model is not a picture refusal", OpenAiClient.refusedImages(404, "{\"error\":{\"message\":\"No endpoints found for x/y.\"}}"));
        assertTrue(OpenAiClient.refusedImages(400, "unknown variant `image_url`, expected `text`"));
    }

    // ---- Gemini: back to "automatic" after a typed model ----

    @Test public void unpinningDropsATypedModelFromTheFront() {
        String[] usual = {"gemini-3.6-flash", "gemini-3.5-flash"};
        String[] pinnedFirst = {"gemini-exp-9", "gemini-3.6-flash", "gemini-3.5-flash"};
        assertArrayEquals(usual, GeminiClient.unpinned(pinnedFirst, "gemini-exp-9", usual));
        assertArrayEquals("a usual model stays in the list", usual, GeminiClient.unpinned(usual, "gemini-3.6-flash", usual));
        assertArrayEquals(usual, GeminiClient.unpinned(usual, "gemini-exp-9", usual));
    }
}
