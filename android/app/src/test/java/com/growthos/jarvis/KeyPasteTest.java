package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import org.junit.Test;

/** Several AI keys pasted together: each one is filed under its own service, or not at all. Made-up keys. */
public class KeyPasteTest {
    private static final String GEMINI = "AIza" + "SyA0123456789abcdefghijklmnopqrstuv", GROQ = "gsk_" + "0123456789abcdefghijABCDEFGHIJ0123456789abcdefghijAB",
            ROUTER = "sk-or-v1-" + "0123456789abcdef".repeat(4), CLAUDE = "sk-ant-api03-" + "0123456789abcdefghijklmnop_qr-AA",
            PLAIN = "sk-0123456789ABCDEFGHIJKLMNOPQRSTUV", HEX = "sk-0123456789abcdef0123456789abcdef", MISTRAL = "a1b2c3d4e5f6g7h8i9j0k1l2m3n4o5p6";

    private static Map<AiProvider, String> keys(Object... pairs) {
        Map<AiProvider, String> m = new EnumMap<>(AiProvider.class);
        for (int i = 0; i < pairs.length; i += 2) m.put((AiProvider) pairs[i], (String) pairs[i + 1]);
        return m;
    }

    @Test public void everyKeyGoesUnderItsOwnService() {
        Map<AiProvider, String> three = keys(AiProvider.GEMINI, GEMINI, AiProvider.GROQ, GROQ, AiProvider.OPENROUTER, ROUTER);
        for (String text : Arrays.asList(
                GEMINI + "\n" + GROQ + "\n" + ROUTER,
                ROUTER + ", " + GEMINI + "," + GROQ,
                "Gemini: " + GEMINI + "\nGroq - " + GROQ + "\nOpen router = \"" + ROUTER + "\"",
                "1) " + GEMINI + ". 2) " + GROQ + ". 3) " + ROUTER + ".",
                GEMINI + GROQ + ROUTER, // pasted without a space between them
                "My keys from https://aistudio.google.com/apikey (gen-lang-client-0123456789) " + GEMINI + " https://console.groq.com/keys " + GROQ + " https://openrouter.ai/keys " + ROUTER)) {
            KeyPaste.Found f = KeyPaste.read(text);
            assertEquals(text, three, f.keys);
            assertEquals(text, 0, f.unknown);
            assertNull(KeyPaste.problem(text, f));
        }
        assertEquals(keys(AiProvider.CLAUDE, CLAUDE), KeyPaste.read(CLAUDE).keys);
        assertEquals("the newest key of a service counts", keys(AiProvider.GEMINI, GEMINI), KeyPaste.read(GEMINI.replace("0123", "9999") + " " + GEMINI).keys);
        assertEquals("Saved: Gemini, OpenRouter and Groq.", KeyPaste.saved(KeyPaste.read(GEMINI + " " + GROQ + " " + ROUTER)));
    }

    @Test public void aKeyWithoutAnOwnStartNeedsItsServicesName() {
        assertEquals(keys(AiProvider.OPENAI, PLAIN), KeyPaste.read("ChatGPT " + PLAIN).keys);
        assertEquals(keys(AiProvider.DEEPSEEK, PLAIN), KeyPaste.read("deepseek: " + PLAIN).keys);
        assertEquals(keys(AiProvider.DEEPSEEK, HEX), KeyPaste.read(HEX).keys);
        assertEquals(keys(AiProvider.MISTRAL, MISTRAL, AiProvider.GROQ, GROQ), KeyPaste.read("Mistral " + MISTRAL + " " + GROQ).keys);
        // Never guessed: a key is only ever sent to its own service.
        KeyPaste.Found f = KeyPaste.read(PLAIN + " " + GEMINI);
        assertEquals(keys(AiProvider.GEMINI, GEMINI), f.keys);
        assertEquals(1, f.unknown);
        assertEquals("Saved: Gemini. One more doesn't say whose key it is: add it with Change AI service.", KeyPaste.saved(f));
        assertTrue("the name of another service doesn't change it", KeyPaste.read("Claude: " + PLAIN).keys.isEmpty());
        assertEquals("a key with its own start is filed by that, whatever is written before it", keys(AiProvider.GROQ, GROQ), KeyPaste.read("Gemini: " + GROQ).keys);
    }

    @Test public void textWithoutAKeySaysSo() {
        assertTrue(KeyPaste.problem("", KeyPaste.read("")).startsWith("Paste your keys first"));
        assertTrue(KeyPaste.problem("my keys are in the other phone", KeyPaste.read("my keys are in the other phone")).startsWith("There is no AI key in this text"));
        assertTrue(KeyPaste.problem(PLAIN, KeyPaste.read(PLAIN)).contains("which AI this key is for"));
        String cut = "AIzaSyA01234";
        assertTrue("a cut-off key", KeyPaste.problem(cut, KeyPaste.read(cut)).contains("doesn't look like an AI key"));
        assertTrue(KeyPaste.read(null).keys.isEmpty());
        String admin = "sk-ant-admin01-0123456789abcdefghijklmnop";
        assertTrue(KeyPaste.problem(admin, KeyPaste.read(admin)).contains("admin key"));
    }
}
