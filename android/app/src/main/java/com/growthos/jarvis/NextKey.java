package com.growthos.jarvis;

import android.content.Context;
import android.os.SystemClock;
import com.growthos.jarvis.GeminiClient.Problem;
import com.growthos.jarvis.GeminiClient.Streamed;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import org.json.JSONObject;

/**
 * Several saved AI keys work as one. When the key in use fails (refused, no credit, at its limit, too slow, down, or no
 * answer), the same question goes to the next saved key until one answers: Gemini first, then the others in
 * {@link AiVoice#ORDER}. A key that failed while another one answered rests for a few minutes, so the next question goes
 * straight to the key that works; after that the owner's own choice is asked first again. The choice itself never changes
 * here. Each key is only ever sent to its own service, and an own address is never tried on its own.
 * The order, the waiting and the resting are plain Java (NextKeyTest).
 */
final class NextKey {
    private NextKey() { }

    /** Milliseconds that never jump; NextKeyTest sets its own. */
    static LongSupplier clock = SystemClock::elapsedRealtime;

    // ---- Keys that rest ----

    /** Why and when a key failed, and until when the others are asked before it. */
    private static final class Rest {
        final Problem why; final long at; volatile long until;
        Rest(Problem why, long at, long until) { this.why = why; this.at = at; this.until = until; }
    }

    private static final Map<AiProvider, Rest> resting = new ConcurrentHashMap<>();

    /** How long a key rests that just failed. Once another key has answered, it wasn't the internet, and {@link #restMs} counts. */
    static final long JUST_FAILED_MS = 30_000;

    /** Longest when the owner has to do something about it, shortest for a limit that is counted by the minute. */
    static long restMs(Problem why) {
        switch (why) {
            case RATE_LIMIT: case EMPTY: return 60_000;
            case BAD_KEY: case NO_CREDIT: case DAILY_LIMIT: case NO_MODEL: case PRIVACY: return 10 * 60_000;
            default: return 5 * 60_000; // too slow, busy or down
        }
    }

    /** Why this key rests now, or null when it doesn't. */
    static Problem restsBecause(AiProvider p) {
        Rest r = resting.get(p);
        return r != null && r.until > clock.getAsLong() ? r.why : null;
    }

    /** A new key, service or model: what failed before doesn't count any more. */
    static void startOver() { resting.clear(); AiVoice.tellAgain(); }

    private static void failed(AiProvider p, Problem why) {
        long now = clock.getAsLong();
        Rest was = resting.get(p);
        resting.put(p, new Rest(why, now, Math.max(was == null ? 0 : was.until, now + JUST_FAILED_MS)));
    }

    /** p answered: the ones that failed rest for their whole time, and the owner is told which key stands in. */
    private static void answered(AiProvider p, AiProvider inUse, Problem why) {
        resting.remove(p);
        for (Rest r : resting.values()) r.until = Math.max(r.until, r.at + restMs(r.why));
        alsoFailed = Collections.emptyList();
        if (p != inUse) AiVoice.standsIn(inUse, why, p);
    }

    // ---- The order ----

    /**
     * The services to ask: the one in use, then the others that have a saved key; resting ones come last, so they are still
     * asked when nothing else answers.
     */
    static List<AiProvider> order(AiProvider inUse, List<AiProvider> others) {
        List<AiProvider> order = new ArrayList<>(), last = new ArrayList<>();
        (restsBecause(inUse) == null ? order : last).add(inUse);
        for (AiProvider p : AiVoice.ORDER) if (p != inUse && others.contains(p)) (restsBecause(p) == null ? order : last).add(p);
        order.addAll(last);
        return order;
    }

    /** How many of them don't rest (they come first). */
    private static int ready(List<AiProvider> order) {
        int n = 0;
        for (AiProvider p : order) if (restsBecause(p) == null) n++;
        return n;
    }

    // ---- The usual call ----

    /** One service's whole answer, or null; GeminiClient.lastProblem then says why (NO_KEY: no usable key is saved for it). */
    interface Ask { String ask(AiProvider p, int readMs, long budgetMs); }

    /**
     * Asks the services in turn until one answers. With another key still to try, a service gets half of the time that is
     * left (8 s at least). The first two always get their turn, further and resting ones only while there is time. When
     * nothing answers, null: the problem of the key in use is then the one to tell. search = the question needs the web, and
     * a free key's limit for that says nothing about other questions.
     */
    static String ask(AiProvider inUse, List<AiProvider> others, boolean search, int readMs, long budgetMs, BooleanSupplier online, Ask one) {
        long end = clock.getAsLong() + budgetMs;
        List<AiProvider> order = order(inUse, others);
        int ready = ready(order), unreachable = 0;
        Map<AiProvider, Problem> failed = new EnumMap<>(AiProvider.class);
        alsoFailed = Collections.emptyList();
        for (int i = 0; i < order.size(); i++) {
            AiProvider p = order.get(i);
            long left = end - clock.getAsLong();
            if (left < 4000 && failed.size() > (i < ready ? 1 : 0)) break;
            long share = Math.max(8000, i + 1 < ready ? left / 2 : left);
            String r = one.ask(p, (int) Math.min(readMs, share), share);
            if (r != null) { answered(p, inUse, why(inUse, failed)); return r; }
            Problem x = GeminiClient.lastProblem;
            if (x == Problem.NO_KEY) continue;
            if (x == Problem.OFFLINE) {
                if (others.isEmpty() || !online.getAsBoolean() || ++unreachable > 1) return null; // the phone's connection, not the keys
                x = Problem.BUSY; // only this service can't be reached
            }
            failed.put(p, x);
            if (!search || (x != Problem.RATE_LIMIT && x != Problem.DAILY_LIMIT)) failed(p, x);
        }
        GeminiClient.lastProblem = why(inUse, failed);
        GeminiClient.lastProvider = inUse;
        failed.remove(inUse);
        alsoFailed = new ArrayList<>(failed.keySet());
        return null;
    }

    /** Why the key in use failed: now, or a moment ago (it rests). */
    private static Problem why(AiProvider inUse, Map<AiProvider, Problem> failed) {
        Problem now = failed.get(inUse);
        Rest r = resting.get(inUse);
        return now != null ? now : r != null ? r.why : Problem.BUSY;
    }

    /** The other keys that failed as well the last time nothing answered. */
    private static volatile List<AiProvider> alsoFailed = Collections.emptyList();

    /** "Boss, OpenRouter is too slow right now." and, when other keys were tried too, that they didn't answer either. */
    static String withOthers(String problem) {
        List<AiProvider> o = alsoFailed;
        return o.isEmpty() ? problem : problem + " Your " + AiVoice.names(o) + (o.size() == 1 ? " key" : " keys") + " didn't answer either.";
    }

    // ---- The streamed call ----

    /** One service's streamed request (another = one more key is ready to be asked); null when no usable key is saved for it. */
    interface Stream { Tried ask(AiProvider p, LiveText out, boolean another); }

    /** How it went, and why the next key should be asked now (null = not needed, see {@link #stuck}). */
    static final class Tried {
        final Streamed how; final Problem stuck;
        Tried(Streamed how, Problem stuck) { this.how = how; this.stuck = stuck; }
    }

    /**
     * Streams from the first service whose words arrive. A service that is stuck rests, so the usual call that follows a
     * failed stream goes on with the next key instead of asking it again.
     */
    static Streamed stream(AiProvider inUse, List<AiProvider> others, LiveText out, int readMs, Stream one) {
        long start = clock.getAsLong();
        List<AiProvider> order = order(inUse, others);
        int ready = ready(order);
        Map<AiProvider, Problem> failed = new EnumMap<>(AiProvider.class);
        Streamed last = new Streamed();
        for (int i = 0; i < order.size(); i++) {
            AiProvider p = order.get(i);
            Tried t = one.ask(p, new FirstWords(out, () -> answered(p, inUse, why(inUse, failed))), i + 1 < ready);
            if (t == null) continue;
            last = t.how;
            if (t.stuck == null || last.got || out.cancelled()) return last;
            failed.put(p, t.stuck);
            failed(p, t.stuck);
            if (i + 1 >= ready || clock.getAsLong() - start > readMs * 2 / 3) return last;
        }
        return last;
    }

    /**
     * How long to wait for a service's words. With another key ready, silence is given up after about half of the usual
     * wait; a model that thinks a hard question over first keeps the whole of it.
     */
    static int patience(int readMs, boolean another, boolean thinks) { return another && !thinks ? readMs * 8 / 15 : readMs; }

    /** Passes the words on; the first of them shows that this key works. */
    private static final class FirstWords extends LiveText {
        private final LiveText out;
        private Runnable first;

        FirstWords(LiveText out, Runnable first) { this.out = out; this.first = first; }

        @Override synchronized void add(String chunk) {
            Runnable r = first;
            if (r != null && chunk != null && !chunk.isEmpty()) { first = null; r.run(); }
            out.add(chunk);
        }

        @Override synchronized boolean cancelled() { return out.cancelled(); }
        @Override synchronized boolean isEmpty() { return out.isEmpty(); }
        @Override synchronized String text() { return out.text(); }
    }

    /**
     * Why the next key should be asked at once after this stream failed, or null when the usual call should ask the same
     * service again first: Gemini (each of its models has its own limits), a service with another model to try, and a request
     * refused for a setting, which is left out the second time. OpenRouter's stream has already asked its other models.
     */
    static Problem stuck(AiProvider.Choice ch, Streamed s) {
        if (s.got || s.code == 200 || ch.provider == AiProvider.GEMINI) return null;
        Problem p = ch.provider.kind == AiProvider.Kind.CLAUDE ? ClaudeClient.problemFor(s.code, s.error) : OpenAiClient.problemFor(s.code, s.error);
        if (p == null) p = Problem.BUSY;
        if (ch.provider == AiProvider.OPENROUTER || p == Problem.TIMEOUT || p == Problem.BAD_KEY || p == Problem.NO_CREDIT) return p;
        boolean otherModel = !ch.model.isEmpty() && !ch.model.equals(ch.provider.defaultModel());
        return p == Problem.EMPTY && s.code != 413 || otherModel ? null : p; // 413: too long for this key, on every try
    }

    // ---- With the saved keys ----

    /** The services with their own saved key besides the one in use (nothing is decrypted). */
    private static List<AiProvider> others(Context c, AiProvider inUse) {
        List<AiProvider> out = new ArrayList<>();
        for (AiProvider p : AiVoice.ORDER) if (p != inUse && GeminiClient.hasKeyFor(c, p)) out.add(p);
        return out;
    }

    /** One of the saved keys, or "" when it can't be read or isn't that service's. */
    static String key(Context c, AiProvider p) {
        String k = GeminiClient.keyFor(c, p);
        return AiProvider.fits(k, p) ? k : "";
    }

    /** {@link GeminiClient#generate} with the key in use, then with the other saved ones. */
    static String ask(Context c, String key, JSONObject body, int readMs, long budgetMs, GeminiClient.Check check, GeminiClient.WaitListener onWait, String last) {
        AiProvider.Choice ch = AiProvider.current(c);
        return ask(ch.provider, others(c, ch.provider), OpenAiClient.wantsSearch(body), readMs, budgetMs, () -> GeminiClient.online(c), (p, read, budget) -> {
            boolean inUse = p == ch.provider;
            String k = inUse ? key : key(c, p);
            if (k.isEmpty()) { GeminiClient.lastProblem = Problem.NO_KEY; return null; }
            return GeminiClient.generateWith(c, k, inUse ? ch : AiProvider.choiceFor(c, p), body, read, budget, check, onWait, last);
        });
    }

    /** {@link AiRoute#stream} with the key in use, or with another saved one when that fails. */
    static Streamed stream(Context c, String key, JSONObject body, LiveText out, int readMs) {
        AiProvider.Choice ch = AiProvider.current(c);
        boolean hard = GeminiClient.deep(body);
        return stream(ch.provider, others(c, ch.provider), out, readMs, (p, to, another) -> {
            AiProvider.Choice with = p == ch.provider ? ch : AiProvider.choiceFor(c, p);
            String k = p == ch.provider ? key : key(c, p);
            if (k.isEmpty()) return null;
            // A free model is told not to think (OpenAiClient), so its words come soon or not at all.
            Streamed s = AiRoute.streamFrom(c, with, k, body, to, patience(readMs, another, hard && !AiProvider.free(p, with.model)));
            return new Tried(s, stuck(with, s));
        });
    }

    /** The service that is asked first now: the one in use, or the one that stands in while it rests. */
    static AiProvider.Choice first(Context c) {
        AiProvider.Choice ch = AiProvider.current(c);
        if (restsBecause(ch.provider) == null) return ch;
        AiProvider p = order(ch.provider, others(c, ch.provider)).get(0);
        return p == ch.provider ? ch : AiProvider.choiceFor(c, p);
    }
}
