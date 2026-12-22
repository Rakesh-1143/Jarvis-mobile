package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class AiVoiceTest {

    private static String what(String said) {
        String[] r = AiVoice.parse(said);
        return r == null ? null : r[2];
    }

    @Test public void asksWhichModel() {
        for (String s : new String[]{"what model are you using", "which ai are you using", "which key are you using", "kaunsa model use kar rahe ho",
                "what's your model", "which model are you using right now", "what ai model are you using", "kon sa ai use kar rahe ho", "which api key are you using?"}) {
            assertEquals(s, "ask", what(s));
        }
        assertNull("the phone's model is another question", what("what model is this phone"));
        assertNull(what("what model is my phone"));
    }

    @Test public void switchesService() {
        assertEquals("use:CLAUDE", what("change to claude"));
        assertEquals("use:OPENAI", what("switch to chatgpt"));
        assertEquals("use:GROK", what("use grok"));
        assertEquals("use:CLAUDE", what("claude pe switch karo"));
        assertEquals("use:GEMINI", what("gemini use karo"));
        assertEquals("use:CLAUDE", what("switch to cloud"));
        assertEquals("use:OPENAI", what("change the model to chat gpt"));
        assertEquals("use:GEMINI", what("switch back to gemini key"));
        assertNull("an app stays an app", what("switch to whatsapp"));
        assertNull(what("use whatsapp"));
        assertNull(what("open chatgpt"));
    }

    @Test public void changesModel() {
        assertEquals("model:gpt 6 luna", what("change the model to gpt 6 luna"));
        assertEquals("model:claude sonnet 5.5", what("use claude sonnet 5.5"));
        assertEquals("model:gemini 3.5 flash", what("set the model to gemini 3.5 flash"));
        Object[] hit = AiVoice.findModel("gpt 6.1 terra", AiProvider.GEMINI);
        assertEquals(AiProvider.OPENAI, hit[0]);
        assertEquals("gpt-6.1-terra", hit[1]);
        hit = AiVoice.findModel("claude sonnet 5.5", AiProvider.OPENROUTER);
        assertEquals("the current service's own name for it first", "anthropic/claude-sonnet-5.5", hit[1]);
        assertNull(AiVoice.findModel("banana", null));
    }

    @Test public void fullParseRoutesHere() {
        for (String s : new String[]{"what model are you using", "switch to claude", "use grok", "gemini use karo", "change the model to gpt 6 luna"}) {
            VoiceCommand c = VoiceCommand.parse(s);
            assertEquals(s, VoiceCommand.Type.INFO, c.type);
            assertEquals(s, "moto14:ai", c.target);
        }
    }

    private static Map<AiProvider, String> models() {
        Map<AiProvider, String> m = new EnumMap<>(AiProvider.class);
        for (AiProvider p : AiProvider.values()) m.put(p, p.defaultModel());
        return m;
    }

    @Test public void decides() {
        List<AiProvider> saved = Arrays.asList(AiProvider.GEMINI, AiProvider.CLAUDE);
        AiVoice.Plan p = AiVoice.decide("ask", AiProvider.GEMINI, models(), saved);
        assertTrue(p.words, p.words.startsWith("I'm using your Gemini key, model gemini-3.6-flash."));
        assertTrue(p.words, p.words.contains("Claude key saved"));
        assertNull(p.to);
        p = AiVoice.decide("use:CLAUDE", AiProvider.GEMINI, models(), saved);
        assertEquals(AiProvider.CLAUDE, p.to);
        assertTrue(p.words, p.words.startsWith("Switched to Claude, using your Claude key"));
        p = AiVoice.decide("use:GROK", AiProvider.GEMINI, models(), saved);
        assertNull(p.to);
        assertEquals("You haven't saved a Grok key yet, Boss. Add it in setup under AI service and key.", p.words);
        assertTrue(AiVoice.decide("use:OPENROUTER", AiProvider.GEMINI, models(), saved).words.contains("an OpenRouter key"));
        p = AiVoice.decide("model:claude haiku 5.5", AiProvider.GEMINI, models(), saved);
        assertEquals(AiProvider.CLAUDE, p.to);
        assertEquals("claude-haiku-5-5", p.model);
        p = AiVoice.decide("model:gemini 3.5 flash", AiProvider.GEMINI, models(), saved);
        assertEquals(AiProvider.GEMINI, p.to);
        assertEquals("gemini-3.5-flash", p.model);
        assertNull(AiVoice.decide("model:gpt 6 luna", AiProvider.GEMINI, models(), saved).to);
        assertTrue(AiVoice.decide("ask", null, models(), Arrays.<AiProvider>asList()).words.contains("haven't saved an AI key"));
    }

    @Test public void fallsBackToAnotherSavedKey() {
        List<AiProvider> saved = Arrays.asList(AiProvider.GEMINI, AiProvider.CLAUDE, AiProvider.CUSTOM);
        assertEquals(AiProvider.CLAUDE, AiVoice.backup(AiProvider.GEMINI, saved));
        assertEquals(AiProvider.GEMINI, AiVoice.backup(AiProvider.CLAUDE, saved));
        assertNull("an own address is never tried on its own", AiVoice.backup(AiProvider.GEMINI, Arrays.asList(AiProvider.GEMINI, AiProvider.CUSTOM)));
        assertTrue(AiVoice.tryOther(GeminiClient.Problem.BAD_KEY));
        assertTrue(AiVoice.tryOther(GeminiClient.Problem.NO_CREDIT));
        assertTrue(AiVoice.tryOther(GeminiClient.Problem.RATE_LIMIT));
        assertFalse("no internet is the phone's problem", AiVoice.tryOther(GeminiClient.Problem.OFFLINE));
        assertEquals("Boss, your Gemini key isn't working: it was refused. Using your Claude key for now. Check the Gemini key in setup under AI service and key.",
                AiVoice.fallbackWords(AiProvider.GEMINI, GeminiClient.Problem.BAD_KEY, AiProvider.CLAUDE));
        assertEquals("Boss, your Grok key isn't working: it was refused. Check it in Jarvis setup under AI service and key.",
                GeminiClient.problemText(GeminiClient.Problem.BAD_KEY, AiProvider.GROK));
    }

    @Test public void notesTheKeyOnce() {
        AiVoice.clearNote();
        assertEquals("Hello", AiVoice.withNote("Hello"));
        assertEquals("AI: Gemini (your key)", AiVoice.label(AiProvider.GEMINI));
        assertEquals("Using your Claude key.", AiVoice.sessionWords(AiProvider.CLAUDE));
        assertTrue(AiVoice.savedLine(AiProvider.GEMINI, Arrays.asList(AiProvider.GEMINI, AiProvider.CLAUDE)).contains("switch to Claude"));
    }
}
