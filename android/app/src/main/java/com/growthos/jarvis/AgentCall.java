package com.growthos.jarvis;

import android.content.Context;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * One step of the screen agent, asked as fast as it can be: the AI's rules and the current (redacted) screen go out
 * once, streamed (AgentStream: the first step starts while the planned ones still arrive), and only when streaming
 * isn't possible or breaks before a whole reply arrived is the same request asked the usual way, with retries.
 *
 * Speed-ups over asking twice from scratch:
 *  - The request (with its screenshot) is built once for both tries.
 *  - The usual try doesn't repeat what the stream just learned: a model whose free limit is full or that Google
 *    doesn't have is skipped, and a model that was busy or too slow is tried last instead of first.
 *  - A broken or cut-off reply is never acted on: it is asked again at once, instead of a whole new look. A stream
 *    cut off before any step with an action is streamed once more first (AgentCall.restream), then asked the usual way.
 *  - Room for the reply: the thinking that newer models do counts toward the reply length, and a cut-off reply
 *    would cost a whole extra step.
 * Only used while the owner's own screen job runs; see ScreenAgent. Blocking; call off the main thread.
 */
final class AgentCall {
    /** Reply length; a step is about 100 tokens, but thinking counts toward it too. */
    static final int MAX_TOKENS = 1024;
    /** A streamed step: how long to wait for the first words (and between words) before trying the usual way. */
    static final int STREAM_READ_MS = 15000, STREAM_READ_SHOT_MS = 20000;

    private AgentCall() { }

    /**
     * Asks for the next step. early gets the first step as soon as it has fully arrived, if the reply plans more
     * steps after it ("then"). Returns the whole reply (or the part that arrived, when early was called), or null
     * when the AI couldn't be reached (GeminiClient.lastProblem says why). onWait hears of waits for a free limit.
     */
    static String step(Context c, String system, String prompt, byte[] jpeg, Consumer<String> early, GeminiClient.WaitListener onWait) {
        TestHooks.AgentAi fake = TestHooks.agentAi;
        if (fake != null) return scripted(fake, system, prompt, early);
        JSONObject body;
        try { body = body(system, prompt, jpeg); } catch (Exception e) { GeminiClient.lastProblem = GeminiClient.Problem.BUSY; return null; }
        String key = GeminiClient.getKey(c);
        String last = null;
        long started = android.os.SystemClock.elapsedRealtime();
        if (!key.isEmpty() && GeminiClient.online(c)) { // every service streams: Gemini, Claude and the OpenAI-compatible ones
            final boolean[] fired = {false};
            for (int attempt = 0; attempt < 2; attempt++) {
                LiveText out = earlyText(fired, early);
                GeminiClient.Streamed s = AiRoute.stream(c, key, body, out, jpeg == null ? STREAM_READ_MS : STREAM_READ_SHOT_MS);
                String text = out.text();
                if (fired[0] || (s.got && usable(text))) return text;
                if (tryOtherFirst(s.code) && AiProvider.currentProvider(c) == AiProvider.GEMINI) last = s.model;
                if (!restream(attempt, s.got, s.code, text)) break;
            }
        }
        // What the stream used counts toward the budget: with no reply at all the two together outlasted the 60 s a job's
        // turn stays open, and Jarvis stopped without a word.
        long budget = Math.max(8000, (jpeg == null ? 40000 : 45000) - (android.os.SystemClock.elapsedRealtime() - started));
        return GeminiClient.generate(c, body, jpeg == null ? 20000 : 25000, budget, AgentCall::complete, onWait, last);
    }

    /** True when a step can be asked now: a saved AI key and internet (or, in phone tests only, the scripted AI). */
    static boolean canAsk(Context c) { return TestHooks.agentAi != null || (GeminiClient.hasKey(c) && GeminiClient.online(c)); }

    /** Phone tests only: the scripted AI's reply, handed over in small pieces like a stream (so early steps work as live). */
    static String scripted(TestHooks.AgentAi fake, String system, String prompt, Consumer<String> early) {
        String r = fake.reply(system, prompt);
        if (r == null) { GeminiClient.lastProblem = GeminiClient.Problem.BUSY; return null; }
        LiveText out = earlyText(new boolean[] {false}, early);
        for (int i = 0; i < r.length(); i += 12) out.add(r.substring(i, Math.min(r.length(), i + 12)));
        return out.text();
    }

    /**
     * The stream's text, handing early the first step once it has fully arrived. fired is set only when that step will
     * really be acted on (AgentQueue.earlyOk, the caller's own test): a step the caller turns down must not count as
     * acted on, or a reply cut off after it would be used as it is instead of being asked again.
     */
    static LiveText earlyText(boolean[] fired, Consumer<String> early) {
        return new LiveText() {
            @Override synchronized void add(String chunk) {
                super.add(chunk);
                if (fired[0] || early == null) return;
                String first = AgentStream.firstStep(text());
                if (first != null && AgentQueue.earlyOk(first)) { fired[0] = true; early.accept(first); }
            }
        };
    }

    /** The request: the agent's rules, the screen (and screenshot), JSON only, short and steady replies. */
    static JSONObject body(String system, String prompt, byte[] jpeg) throws Exception {
        return new JSONObject()
                .put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", system))))
                .put("contents", new JSONArray().put(jpeg == null ? GeminiClient.turn("user", prompt) : GeminiClient.withImage(prompt, jpeg)))
                .put("generationConfig", new JSONObject().put("maxOutputTokens", MAX_TOKENS).put("temperature", 0.1).put("responseMimeType", "application/json"));
    }

    /** True when the reply holds a whole JSON object (what ScreenAgent reads); a cut-off reply doesn't. */
    static boolean complete(String reply) {
        if (reply == null) return false;
        int a = reply.indexOf('{'), e = reply.lastIndexOf('}');
        if (a < 0 || e <= a) return false;
        try { new JSONObject(reply.substring(a, e + 1)); return true; } catch (Exception ex) { return false; }
    }

    /** True when the reply holds a whole JSON object with an action to take. */
    static boolean usable(String reply) {
        if (!complete(reply)) return false;
        try { return !new JSONObject(reply.substring(reply.indexOf('{'), reply.lastIndexOf('}') + 1)).optString("action", "").trim().isEmpty(); } catch (Exception ex) { return false; }
    }

    /**
     * Whether a streamed reply that was cut off (words arrived, but no whole step with an action) is streamed once
     * more, so the early first step still works on the second try. Only once, and not after a busy or too-slow
     * stream, which the usual way handles by starting with another model.
     */
    static boolean restream(int attempt, boolean got, int code, String text) {
        return attempt == 0 && got && !tryOtherFirst(code) && !usable(text);
    }

    /** After a stream that failed this way (busy server, too slow), the usual try starts with another model. */
    static boolean tryOtherFirst(int code) { return code == -2 || code >= 500; }
}
