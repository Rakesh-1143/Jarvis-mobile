package com.growthos.jarvis;

import android.content.Context;
import org.json.JSONObject;

/**
 * Sends a Gemini-shaped request to whichever AI service the owner picked (see AiProvider): Gemini directly, Claude
 * through ClaudeClient, every OpenAI-compatible service through OpenAiClient. Callers build one request and don't
 * care which service answers. Blocking; never call on the main thread.
 */
final class AiRoute {
    private AiRoute() { }

    /** A service other than Gemini answers this request (null when Gemini should, with its own model rotation). */
    static String generateOther(AiProvider.Choice ch, String key, JSONObject body, int readMs, long budgetMs, GeminiClient.Check check, GeminiClient.WaitListener onWait) {
        if (ch.provider.kind == AiProvider.Kind.CLAUDE) return ClaudeClient.generate(ch.model, key, body, readMs, budgetMs, check, onWait);
        return OpenAiClient.generate(ch, key, body, readMs, budgetMs, check, onWait);
    }

    /**
     * True when the picked model can see a screenshot. A text-only model gets none: taking one is wasted work, and the
     * screen agent's "a screenshot is attached" note would invite it to guess spots on a picture it never saw.
     */
    static boolean seesImages(Context c) { return seesImages(AiProvider.current(c)); }

    static boolean seesImages(AiProvider.Choice ch) { return ch.provider.kind != AiProvider.Kind.OPENAI || OpenAiClient.seesImages(ch); }

    /**
     * One streamed request to the picked service; the words go into out as they arrive (out is not finished here).
     * Every service streams: Gemini (streamGenerateContent), Claude (Messages API events) and the OpenAI-compatible
     * ones (chat completions with stream=true).
     */
    static GeminiClient.Streamed stream(Context c, String key, JSONObject body, LiveText out, int readMs) {
        AiProvider.Choice ch = AiProvider.current(c);
        GeminiClient.lastProvider = ch.provider;
        switch (ch.provider.kind) {
            case CLAUDE: return ClaudeClient.stream(ch.model, key, body, out, readMs);
            case OPENAI: return OpenAiClient.stream(ch, key, body, out, readMs);
            default:
                // The Gemini model picked in setup is asked first here too, as in GeminiClient.generate.
                GeminiClient.pinModel(c.getSharedPreferences(GeminiClient.PREFS, Context.MODE_PRIVATE).getString(AiProvider.PREF_MODEL + "GEMINI", ""));
                return GeminiClient.streamCall(key, body, out, readMs);
        }
    }
}
