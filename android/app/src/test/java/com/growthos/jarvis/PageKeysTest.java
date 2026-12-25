package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.Map;
import org.junit.Test;

/** The keys pasted on KALKI's page, taken over for voice Jarvis. */
public class PageKeysTest {
    private static final String GEMINI = "AIza-not-a-real-key-0123456789", ROUTER = "sk-or-v1-not-a-real-key-0123456789";

    @Test public void eachKeyGoesUnderTheServiceItsPrefixNames() {
        Map<AiProvider, String> k = PageKeys.read("{\"Gemini\":\"" + GEMINI + "\",\"OpenRouter\":\" " + ROUTER + " \"}");
        assertEquals(2, k.size());
        assertEquals(GEMINI, k.get(AiProvider.GEMINI));
        assertEquals(ROUTER, k.get(AiProvider.OPENROUTER));
        assertEquals("the name beside a key doesn't count", ROUTER, PageKeys.read("{\"Gemini\":\"" + ROUTER + "\"}").get(AiProvider.OPENROUTER));
    }

    @Test public void anythingElseIsLeftOut() {
        for (String s : new String[]{null, "", "{}", "[]", "not json", "{\"Gemini\":5}", "{\"Gemini\":\"\"}", "{\"Gemini\":\"AIza\"}",
                "{\"Claude\":\"sk-ant-admin-0123456789012345678901234567890\"}", "{\"x\":\"sk-0123456789012345678901234567890\"}"})
            assertTrue(String.valueOf(s), PageKeys.read(s).isEmpty());
    }

    @Test public void theCopiedKeysAreRememberedByFingerprint() {
        Map<AiProvider, String> m = PageKeys.marks("GEMINI:1a2b CLAUDE:3c4d NOBODY:5e6f broken");
        assertEquals(2, m.size());
        assertEquals("GEMINI:1a2b CLAUDE:3c4d", PageKeys.words(m));
        assertTrue(PageKeys.marks("").isEmpty());
        assertEquals("", PageKeys.words(PageKeys.marks("")));
    }

    @Test public void bothPageListsAreReadAndCleared() {
        for (String script : new String[]{PageKeys.READ, PageKeys.CLEAR}) assertTrue(script.contains("'jarvis_api_key'") && script.contains("'jarvis_ai_keys'"));
    }
}
