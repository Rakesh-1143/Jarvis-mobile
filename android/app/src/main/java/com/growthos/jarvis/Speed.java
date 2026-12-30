package com.growthos.jarvis;

import android.content.Context;
import android.os.SystemClock;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Makes Jarvis answer sooner after "Hey Jarvis":
 * <ul>
 * <li>While the user is still speaking, a background thread gets ready for the AI call: it unlocks the saved key,
 * reads the app list and opens the secure connection to the AI, so the real request doesn't pay for the handshake.
 * The contacts are read at the same time, so "call amma" doesn't wait for them.</li>
 * <li>A question that clearly needs the internet (news, scores, prices) starts its web search at the same time as the
 * brain, instead of after it.</li>
 * <li>Short, single requests think briefly; only long or multi-part ones (or follow-ups) think harder.</li>
 * </ul>
 * The pure rules are plain Java and unit-tested.
 */
final class Speed {
    private Speed() {}

    /** Threads for AI calls, so the brain and a guessed web search run side by side. */
    static final ExecutorService AI = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "jarvis-ai");
        t.setDaemon(true);
        return t;
    });

    /** One thread for getting ready; a second wake while it works just queues behind it. */
    private static final ExecutorService WARM = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "jarvis-warm");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1); // never slower listening
        return t;
    });

    /** When (elapsedRealtime) Jarvis last talked to the AI server; its connection is then still open. */
    static volatile long lastNetAt;

    /** Android keeps an idle connection for about 5 minutes; after 4 it is opened again. */
    static final long KEEP_ALIVE_MS = 4 * 60 * 1000L;

    /** True when a warm-up connection is worth making now. */
    static boolean shouldWarm(long now, long lastNetAt, boolean hasKey, boolean online) {
        if (!hasKey || !online) return false;
        return lastNetAt <= 0 || now - lastNetAt > KEEP_ALIVE_MS;
    }

    /** Called on "Hey Jarvis": gets the AI call ready while the user is still talking. Never blocks the caller. */
    static void warmUp(Context c) {
        final Context app = c.getApplicationContext() != null ? c.getApplicationContext() : c;
        try {
            WARM.execute(() -> {
                try {
                    WakeWordService.launcherApps(app); // reading every app label is slow on a busy phone; the brain needs them
                    String key = GeminiClient.getKey(app); // unlocking the key with the Keystore takes a moment the first time
                    if (!shouldWarm(SystemClock.elapsedRealtime(), lastNetAt, !key.isEmpty(), GeminiClient.online(app))) return;
                    open(app, key);
                } catch (Throwable t) { ErrorLog.ignored("Speed.warmUp", t); }
            });
            // "Call amma" needs the contacts, and a long list takes a moment to read. Read next to the connection, so neither
            // waits for the other; at normal priority, because a command that comes early waits for this same read.
            AI.execute(() -> {
                try { Contacts.withNumbers(app); } catch (Throwable t) { ErrorLog.ignored("Speed.warmUp contacts", t); }
                try { Facts.get(app); } catch (Throwable t) { ErrorLog.ignored("Speed.warmUp facts", t); } // half a second to read the first time
            });
        } catch (Exception e) { ErrorLog.ignored("Speed.warmUp", e); }
    }

    /** A tiny free request (model info) that leaves the secure connection open for the real one. */
    static String warmUrl(boolean claude, String geminiModel) {
        return claude ? "https://api.anthropic.com/v1/models/" + ClaudeClient.MODEL
                : "https://generativelanguage.googleapis.com/v1beta/models/" + geminiModel;
    }

    /**
     * The same for the picked service; the OpenAI-compatible ones list their models (free) at base/models. OpenRouter's
     * list is hundreds of models long, so it is asked for the key's own details instead.
     */
    static String warmUrl(AiProvider.Choice ch, String geminiModel) {
        switch (ch.provider.kind) {
            case CLAUDE: return "https://api.anthropic.com/v1/models/" + ch.model;
            case OPENAI: return ch.base() + (ch.provider == AiProvider.OPENROUTER ? "/key" : "/models");
            default: return warmUrl(false, geminiModel);
        }
    }

    private static void open(Context c, String key) {
        AiProvider.Choice ch = NextKey.first(c); // the key in use, or the saved one that stands in for it
        if (ch.provider != AiProvider.currentProvider(c)) key = NextKey.key(c, ch.provider);
        if (key.isEmpty()) return;
        HttpURLConnection h = null;
        boolean ok = false;
        try {
            h = (HttpURLConnection) new URL(warmUrl(ch, GeminiClient.firstModel())).openConnection();
            h.setConnectTimeout(8000); h.setReadTimeout(8000);
            h.setInstanceFollowRedirects(false); // the key never follows a redirect to another address
            // Each key goes only to its own service's address (warmUrl is built from the same choice).
            if (ch.provider.kind == AiProvider.Kind.CLAUDE) { h.setRequestProperty("x-api-key", key); h.setRequestProperty("anthropic-version", "2023-06-01"); }
            else if (ch.provider.kind == AiProvider.Kind.OPENAI) h.setRequestProperty("Authorization", "Bearer " + key);
            else h.setRequestProperty("x-goog-api-key", key);
            int code = h.getResponseCode();
            drain(code >= 400 ? h.getErrorStream() : h.getInputStream());
            ok = code > 0;
            if (ok) lastNetAt = SystemClock.elapsedRealtime();
        } catch (Exception e) {
            ErrorLog.ignored("Speed.open", e);
        } finally {
            // Read to the end and closed, the connection goes back to Android's pool for the brain's request.
            // disconnect() would close it, so it is only called after a failure.
            if (h != null && !ok) h.disconnect();
        }
    }

    private static void drain(InputStream in) throws Exception {
        if (in == null) return;
        byte[] buf = new byte[2048];
        try { while (in.read(buf) > 0) { /* only emptied, so the connection can be reused */ } } finally { in.close(); }
    }

    // ---- Search the web at the same time as thinking ----

    private static final Pattern LIVE = Pattern.compile("\\b(?:news|headlines?|latest|today'?s|tonight|right now|currently|this week|scores?|"
            + "who won|won the|winner|match|ipl|cricket|world cup|election|price of|prices?|exchange rate|gold rate|petrol|diesel|stock|share price|"
            + "sensex|nifty|bitcoin|crypto|dollar rate|trending|release date|box office|open now|opening hours|traffic)\\b");
    private static final Pattern ACTION = Pattern.compile("^(?:hey\\s+)?(?:jarvis\\s+)?(?:please\\s+)?(?:open|send|call|message|text|play|set|remind|turn|switch|"
            + "start|stop|show|search|take|add|delete|remove|share|book|order|navigate|note|save|read)\\b");

    /**
     * True when the words are a question that needs fresh facts from the internet ("who won the match today", "what's
     * the gold rate"). Then the web search starts together with the brain instead of after it. A request to do something
     * on the phone ("open the news app") is not.
     */
    static boolean likelyLive(String heard) {
        String q = heard == null ? "" : heard.trim().toLowerCase(Locale.ROOT);
        if (q.split("\\s+").length < 3 || ACTION.matcher(q).find()) return false;
        if (!LIVE.matcher(q).find()) return false;
        return Everyday.isQuestion(q) || q.startsWith("tell me") || q.endsWith("?");
    }

    /**
     * Starts the web search now, on a second thread, when the words are a question that clearly needs the internet
     * ("who won the match today"), so it runs beside the brain instead of after it. Null when it isn't one.
     */
    static LiveText searchEarly(Context c, String heard, String name, String city) {
        return likelyLive(heard) ? startLive(c, heard, "", name, city) : null;
    }

    /** Starts a streamed web answer on a background thread (words = the AI's own search words, or ""); null if it couldn't start. */
    static LiveText startLive(Context c, String heard, String words, String name, String city) {
        LiveText answer = new LiveText();
        try { AI.submit(() -> AskAi.live(c, heard, words, name, city, answer)); return answer; }
        catch (Exception e) { ErrorLog.ignored("Speed.startLive", e); return null; }
    }

    /**
     * The web answer to speak, or null. It is returned as soon as its first sentence has arrived, and the rest keeps
     * streaming in while Jarvis speaks. The early search (if any) is used only when the brain agrees the question is
     * live, or when the brain couldn't answer at all; otherwise it is cancelled. When the brain says live but no search
     * was started, it is done now (searching runs first, so the user can be told). Blocking; call off the main thread.
     */
    static LiveText liveAnswer(Context c, GeminiClient.Brain brain, LiveText early, String heard, String name, String city, Runnable searching) {
        if (brain != null && brain.actions.isEmpty() && brain.live) {
            if (started(early)) return early;
            // No early search, or it failed: search now (once more), so a live question still gets its answer.
            if (searching != null) searching.run();
            LiveText now = startLive(c, heard, brain.search, name, city);
            return started(now) ? now : null;
        }
        if (brain == null) return started(early) ? early : null; // the brain couldn't answer, the web search still can
        if (early != null) early.cancel(); // the brain found a job to do, or knew the answer: the search isn't needed
        return null;
    }

    /** Waits for the answer's first sentence; cancels it if none comes. */
    private static boolean started(LiveText answer) {
        if (answer == null) return false;
        if (answer.awaitStart(25000)) return true;
        answer.cancel();
        return false;
    }

    // ---- Think only as long as needed ----

    /** How long after a turn the next words may still refer to it. */
    static final long FOLLOW_UP_MS = 3 * 60 * 1000L;

    private static final Pattern REFERS = Pattern.compile("\\b(?:him|her|them|those|same|too|instead|again|another|"
            + "one more|change|make it|usko|isko|wahi|adhe|ade)\\b");

    private static final Pattern MANY = Pattern.compile("\\b(?:and|then|also|after that|before|after|aur|phir|fir|tarvata|mariyu)\\b");

    /**
     * True when the brain should think harder: a long sentence, several jobs in one ("set an alarm and turn on the
     * torch"), or a follow-up that refers to the turn just before ("send the same to Ravi", "make it 7"). A short single
     * request is read quickly, which saves a few seconds on most answers.
     * recentTurn = Jarvis had a turn in the last few minutes ({@link #FOLLOW_UP_MS}).
     */
    static boolean needsDeepThought(String heard, boolean recentTurn) {
        String q = heard == null ? "" : heard.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return false;
        if (recentTurn && REFERS.matcher(q).find()) return true;
        if (q.split("\\s+").length > 8) return true;
        return MANY.matcher(q).find();
    }

    /** The result of a background call, or null if it failed or took longer than waitMs. */
    static <T> T result(Future<T> f, long waitMs) {
        if (f == null) return null;
        try { return f.get(waitMs, TimeUnit.MILLISECONDS); }
        catch (Exception e) { f.cancel(true); return null; }
    }
}
