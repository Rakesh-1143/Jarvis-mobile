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
     * True when a failed request is worth asking once of the service's other model (the fallback: its default when the
     * owner picked another one), at once rather than after a wait: too many requests or the day's limit (each model has
     * its own), too slow, or the server busy. A refused key, no credit or a request the service won't take fail the
     * same on any model; a lost connection is the phone's, not the model's. Plain Java.
     */
    static boolean fallsBack(GeminiClient.Problem p, int code) {
        if (p == null) return code >= 500;
        return p == GeminiClient.Problem.RATE_LIMIT || p == GeminiClient.Problem.DAILY_LIMIT || p == GeminiClient.Problem.TIMEOUT;
    }

    /**
     * True when the picked model can see a screenshot. A text-only model gets none: taking one is wasted work, and the
     * screen agent's "a screenshot is attached" note would invite it to guess spots on a picture it never saw.
     */
    static boolean seesImages(Context c) { return seesImages(NextKey.first(c)); }

    static boolean seesImages(AiProvider.Choice ch) { return ch.provider.kind != AiProvider.Kind.OPENAI || OpenAiClient.seesImages(ch); }

    /** True when a question about a picture can be answered: on Groq another model than the picked one looks at it. The screen agent's steps stay with the picked one ({@link #seesImages}). */
    static boolean looks(Context c) { return looks(NextKey.first(c)); }

    static boolean looks(AiProvider.Choice ch) { return ch.provider.kind != AiProvider.Kind.OPENAI || OpenAiClient.looks(ch); }

    /**
     * One streamed request to the picked service, or to the next saved key when that one fails (NextKey); the words go
     * into out as they arrive (out is not finished here).
     */
    static GeminiClient.Streamed stream(Context c, String key, JSONObject body, LiveText out, int readMs) { return NextKey.stream(c, key, body, out, readMs); }

    /**
     * One service's streamed attempt, with its own key. Every service streams: Gemini (streamGenerateContent), Claude
     * (Messages API events) and the OpenAI-compatible ones (chat completions with stream=true).
     */
    static GeminiClient.Streamed streamFrom(Context c, AiProvider.Choice ch, String key, JSONObject body, LiveText out, int readMs) {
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
