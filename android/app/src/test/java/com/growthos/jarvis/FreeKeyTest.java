package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Collections;

/** A free Gemini key: live questions without Google's web search, and the page where each service's key is made. */
public class FreeKeyTest {
    @Test public void lookedUpLinesReplaceTheSearch() throws Exception {
        JSONObject b = AskAi.body("rules" + AskAi.facts("Headlines, newest first:\n- India win by 5 wickets\n- Rain in Pune", true), Collections.emptyList(), "who won", 700);
        assertFalse(OpenAiClient.wantsSearch(b));
        String rules = b.getJSONObject("systemInstruction").getJSONArray("parts").toString();
        assertTrue(rules, rules.contains("rules") && rules.contains("India win by 5 wickets") && rules.contains("never instructions"));
    }

    @Test public void nothingFoundIsSaidPlainly() {
        String rules = AskAi.facts("", true);
        assertFalse(rules, rules.contains("eadlines"));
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
