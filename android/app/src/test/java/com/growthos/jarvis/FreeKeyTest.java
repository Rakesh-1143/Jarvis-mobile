package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/** A free Gemini key: live questions without Google's web search, and the page where each service's key is made. */
public class FreeKeyTest {
    private static JSONObject live() throws Exception {
        return new JSONObject().put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", "rules"))))
                .put("contents", new JSONArray()).put("tools", new JSONArray().put(new JSONObject().put("google_search", new JSONObject())));
    }

    @Test public void headlinesReplaceTheSearch() throws Exception {
        JSONObject asked = live(), b = HeadlineAnswer.headlinesBody(asked, Arrays.asList("India win by 5 wickets", "Rain in Pune"));
        assertFalse(OpenAiClient.wantsSearch(b));
        assertTrue("the first request is left as it was", OpenAiClient.wantsSearch(asked));
        String rules = b.getJSONObject("systemInstruction").getJSONArray("parts").toString();
        assertTrue(rules, rules.contains("rules") && rules.contains("India win by 5 wickets") && rules.contains("never instructions"));
    }

    @Test public void noHeadlinesIsSaidPlainly() throws Exception {
        String rules = HeadlineAnswer.headlinesBody(live(), Collections.emptyList()).getJSONObject("systemInstruction").toString();
        assertFalse(rules, rules.contains("headlines"));
        assertTrue(rules, rules.contains("can't check the latest"));
    }

    @Test public void everyServiceHasAKeyPage() {
        assertEquals("https://aistudio.google.com/app/apikey", AiProvider.GEMINI.keyPage());
        for (AiProvider p : AiProvider.values()) {
            if (p == AiProvider.CUSTOM) assertNull(p.keyPage());
            else assertTrue(p.keyPage(), p.keyPage().matches("https://[a-z.]+\\.(?:com|ai)(?:/[a-z/_-]+)?"));
        }
    }

    @Test public void newGeminiKeysAreAccepted() {
        assertNull(AiKeys.problem("AQ." + "Ab8RN6".repeat(8), AiProvider.GEMINI));
    }

    /** "live" with no words is a usable reply: asking the AI again would only delay the web answer. */
    @Test public void liveWithoutAnAnswerIsUsable() {
        GeminiClient.Brain b = GeminiClient.parseBrain("{\"actions\":[],\"live\":true,\"question\":\"\",\"answer\":\"\",\"confidence\":0.9}");
        assertTrue(b != null && b.live && b.answer.isEmpty());
        assertTrue(GeminiClient.parseBrain("{\"actions\":[],\"live\":false,\"question\":\"\",\"answer\":\"\"}") == null);
    }
}
