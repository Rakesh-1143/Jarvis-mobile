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
import java.util.function.LongPredicate;
import java.util.function.LongSupplier;
import org.json.JSONObject;

/**
 * Several saved AI keys work as one. When the key in use fails (refused, no credit, at its limit, too slow, down, or no
 * answer), the same question goes to the next saved key until one answers: Gemini first, then the others in
 * {@link AiVoice#ORDER}. A key that failed while another one answered rests for a few minutes, so the next question goes
 * straight to the key that works; after that the owner's own choice is asked first again. A streamed command or answer
 * doesn't wait for a silent key either: the next one is asked too, and the first to speak is heard ({@link KeyRace}). The choice itself never changes
 * here. A key that is only busy, slow or at its limit is passed over without a word and without waiting for it; Jarvis
 * speaks when none of them answers. Each key is only ever sent to its own service, and an own address is never tried on its own.
 * The order, the waiting and the resting are plain Java (NextKeyTest).
 */
final class NextKey {
    private NextKey() { }

    /** Milliseconds that never jump; NextKeyTest sets its own. */
    static LongSupplier clock = SystemClock::elapsedRealtime;

    /** Waits this many milliseconds; false when it was interrupted. NextKeyTest sets its own. */
    static LongPredicate pause = ms -> {
        try { Thread.sleep(ms); return true; } catch (InterruptedException e) { Thread.currentThread().interrupt(); return false; }
    };

    /** A failure that passes by itself: the owner can do nothing about it, so nothing is said when another key answers. */
    static boolean passes(Problem why) {
        return why == Problem.RATE_LIMIT || why == Problem.DAILY_LIMIT || why == Problem.BUSY || why == Problem.TIMEOUT || why == Problem.EMPTY;
    }

    // ---- Not waiting for one key while another can answer ----

    /** Given to a service instead of a listener when other keys can be asked: it then never waits for its own limit to clear. */
    static final GeminiClient.WaitListener NO_WAIT = ms -> { };

    /** How long the service that was given {@link #NO_WAIT} would have waited, in milliseconds. */
    private static volatile long wouldWaitMs;

    /** A service is about to wait this long: true when it should give up instead, because the other keys are asked first. */
    static boolean goesOn(GeminiClient.WaitListener onWait, long wait) {
        if (onWait != NO_WAIT) return false;
        wouldWaitMs = wait;
        return true;
    }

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
            case RATE_LIMIT: case EMPTY: case UNVERIFIED: return 60_000; // verified in a minute, and it works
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
    static void startOver() { resting.clear(); took.clear(); AiVoice.tellAgain(); }

    private static void failed(AiProvider p, Problem why) {
        long now = clock.getAsLong();
        Rest was = resting.get(p);
        resting.put(p, new Rest(why, now, Math.max(was == null ? 0 : was.until, now + JUST_FAILED_MS)));
    }

    /** p answered: the ones that failed rest for their whole time, and AiVoice tells the owner when there is something to fix. */
    private static void answered(AiProvider p, AiProvider inUse, Problem why) {
        resting.remove(p);
        for (Rest r : resting.values()) r.until = Math.max(r.until, r.at + restMs(r.why));
        lastFailed = Collections.emptyMap();
        if (p != inUse) AiVoice.standsIn(inUse, why, p);
    }

    // ---- The fastest ----

    /** Milliseconds a service took for its last command, and when that was. */
    private static final Map<AiProvider, long[]> took = new ConcurrentHashMap<>();
    /** The owner waits for a command to be done. A service that takes longer than this for one makes way for one that is twice as fast. */
    static final long SLOW_MS = 3000;
    /** After this long the owner's own choice gets another chance. An untried service is taken to need {@link #UNTRIED_MS}. */
    static final long TOOK_COUNTS_MS = 10 * 60_000, UNTRIED_MS = 1500;

    private static void took(AiProvider p, long ms) { took.put(p, new long[] {ms, clock.getAsLong()}); }

    private static long takes(AiProvider p) {
        long[] t = took.get(p);
        return t == null || clock.getAsLong() - t[1] > TOOK_COUNTS_MS ? UNTRIED_MS : t[0];
    }

    /** What to do next on the phone (the command reader, a step of a screen job), not an answer to read or hear, and no picture in it. */
    static boolean isCommand(JSONObject body) {
        JSONObject g = body == null ? null : body.optJSONObject("generationConfig");
        return g != null && "application/json".equals(g.optString("responseMimeType")) && !body.toString().contains("\"inlineData\"");
    }

    // ---- The order ----

    /**
     * The services to ask: the one in use, then the others that have a saved key; resting ones come last, so they are still
     * asked when nothing else answers.
     */
    static List<AiProvider> order(AiProvider inUse, List<AiProvider> others) { return order(inUse, others, false); }

    /** command = see {@link #isCommand}: a much faster service goes before a slow one in use. */
    static List<AiProvider> order(AiProvider inUse, List<AiProvider> others, boolean command) {
        List<AiProvider> order = new ArrayList<>(), last = new ArrayList<>();
        (restsBecause(inUse) == null ? order : last).add(inUse);
        for (AiProvider p : AiVoice.ORDER) if (p != inUse && others.contains(p)) (restsBecause(p) == null ? order : last).add(p);
        if (command && order.size() > 1 && takes(order.get(0)) > SLOW_MS) {
            AiProvider fast = Collections.min(order, java.util.Comparator.comparingLong(NextKey::takes));
            if (takes(fast) * 2 <= takes(order.get(0))) { order.remove(fast); order.add(0, fast); }
        }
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

    /**
     * One service's whole answer, or null; GeminiClient.lastProblem then says why (NO_KEY: no usable key is saved for it).
     * alone = it is the only saved key, so it may wait for its own limit to clear.
     */
    interface Ask { String ask(AiProvider p, int readMs, long budgetMs, boolean alone); }

    /** The least a service gets with another key still to try. */
    static final long FEW_MS = 5000;

    /**
     * Asks the services in turn until one answers. With another key still to try, a service gets only a few seconds: a quarter
     * of the time that is left, or half of it for a long piece of work. The last one gets all of it.
     * The first two always get their turn, further and resting ones only while there is time. When
     * every key failed, the one that can answer again first is waited for, while there is time (onWait hears of it). When
     * nothing answers, null: the problem of the key in use is then the one to tell. search = the question needs the web, and
     * a free key's limit for that says nothing about other questions.
     */
    static String ask(AiProvider inUse, List<AiProvider> others, boolean search, int readMs, long budgetMs, BooleanSupplier online, GeminiClient.WaitListener onWait, Ask one) {
        return ask(inUse, others, search, false, readMs, budgetMs, online, onWait, one);
    }

    static String ask(AiProvider inUse, List<AiProvider> others, boolean search, boolean command, int readMs, long budgetMs, BooleanSupplier online, GeminiClient.WaitListener onWait, Ask one) {
        long end = clock.getAsLong() + budgetMs;
        List<AiProvider> order = order(inUse, others, command);
        int ready = ready(order), unreachable = 0;
        Map<AiProvider, Problem> failed = new EnumMap<>(AiProvider.class);
        Map<AiProvider, Long> back = new EnumMap<>(AiProvider.class); // when each may answer again
        lastFailed = Collections.emptyMap();
        for (int i = 0; i < order.size(); i++) {
            AiProvider p = order.get(i);
            long left = end - clock.getAsLong();
            if (left < 4000 && failed.size() > (i < ready ? 1 : 0)) break;
            long share = Math.max(FEW_MS, i + 1 >= ready ? left : left / (budgetMs <= SHORT_JOB_MS ? 4 : 2)), asked = clock.getAsLong();
            wouldWaitMs = 0;
            String r = one.ask(p, (int) Math.min(readMs, share), share, others.isEmpty());
            if (r != null) {
                if (command) took(p, clock.getAsLong() - asked);
                answered(p, inUse, why(inUse, failed));
                return r;
            }
            Problem x = GeminiClient.lastProblem;
            if (x == Problem.NO_KEY) continue;
            if (x == Problem.OFFLINE) {
                if (others.isEmpty() || !online.getAsBoolean() || ++unreachable > 1) return null; // the phone's connection, not the keys
                x = Problem.BUSY; // only this service can't be reached
            }
            failed.put(p, x);
            comesBack(back, p, x, 1);
            if (!search || (x != Problem.RATE_LIMIT && x != Problem.DAILY_LIMIT)) failed(p, x);
        }
        for (int round = 2; round < 4 && !others.isEmpty() && !back.isEmpty(); round++) {
            AiProvider p = Collections.min(back.entrySet(), Map.Entry.comparingByValue()).getKey();
            long wait = Math.max(0, back.get(p) - clock.getAsLong());
            if (clock.getAsLong() + wait > end - 4000) break;
            if (onWait != null && wait >= 3000) onWait.waiting(wait);
            if (!pause.test(wait)) break;
            long left = end - clock.getAsLong();
            wouldWaitMs = 0;
            String r = one.ask(p, (int) Math.min(readMs, left), left, false);
            if (r != null) { answered(p, inUse, why(inUse, failed)); return r; }
            Problem x = GeminiClient.lastProblem;
            if (x == Problem.OFFLINE || x == Problem.NO_KEY) { if (!online.getAsBoolean()) return null; x = Problem.BUSY; }
            failed.put(p, x);
            comesBack(back, p, x, round);
        }
        GeminiClient.lastProblem = why(inUse, failed);
        GeminiClient.lastProvider = inUse;
        failed.put(inUse, GeminiClient.lastProblem);
        onlyKey = others.isEmpty();
        lastFailed = failed;
        return null;
    }

    /** Notes when a key that failed may answer again; one that needs the owner, or tomorrow, isn't waited for. */
    private static void comesBack(Map<AiProvider, Long> back, AiProvider p, Problem why, int round) {
        if (passes(why) && why != Problem.DAILY_LIMIT) back.put(p, clock.getAsLong() + Math.max(1500L * round, wouldWaitMs));
        else back.remove(p);
    }

    /** Why the key in use failed: now, or a moment ago (it rests). */
    private static Problem why(AiProvider inUse, Map<AiProvider, Problem> failed) {
        Problem now = failed.get(inUse);
        Rest r = resting.get(inUse);
        return now != null ? now : r != null ? r.why : Problem.BUSY;
    }

    /** The keys that failed the last time nothing answered, and why. */
    private static volatile Map<AiProvider, Problem> lastFailed = Collections.emptyMap();
    /** Only one key was saved then. */
    private static volatile boolean onlyKey;

    /**
     * What to say when nothing answered. All keys busy or at their limit: one sentence for all of them. Else the problem of
     * the key in use, and that the others didn't answer either. With one saved key at its limit, now and then: add another.
     */
    static String withOthers(String problem) {
        AiProvider inUse = GeminiClient.lastProvider;
        Map<AiProvider, Problem> f = lastFailed;
        if (f.get(inUse) != GeminiClient.lastProblem) return problem; // no key was asked this time
        List<AiProvider> others = new ArrayList<>(f.keySet());
        others.remove(inUse);
        if (others.isEmpty()) return onlyKey ? problem + AiVoice.addAnother(inUse, f.get(inUse)) : problem;
        boolean allPass = true, allDay = true;
        for (Problem x : f.values()) { allPass &= passes(x); allDay &= x == Problem.DAILY_LIMIT; }
        if (!allPass) return problem + " Your " + AiVoice.names(others) + (others.size() == 1 ? " key" : " keys") + " didn't answer either.";
        others.add(0, inUse);
        return allDay ? "Boss, today's limit is used up for all your AI keys: " + AiVoice.names(others) + ". They answer again tomorrow."
                : "Boss, all your AI keys are busy or at their limit right now: " + AiVoice.names(others) + ". Please try again in a minute.";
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
    static Streamed stream(AiProvider inUse, List<AiProvider> others, LiveText out, int readMs, Stream one) { return stream(inUse, others, out, readMs, false, one); }

    static Streamed stream(AiProvider inUse, List<AiProvider> others, LiveText out, int readMs, boolean command, Stream one) { return stream(inUse, others, out, readMs, command, 0, one); }

    /** aloneMs = after this long without a word from one key the next one is asked too, and the first to speak is heard ({@link KeyRace}); 0 = one after another. */
    static Streamed stream(AiProvider inUse, List<AiProvider> others, LiveText out, int readMs, boolean command, long aloneMs, Stream one) {
        long start = clock.getAsLong();
        List<AiProvider> order = order(inUse, others, command);
        int ready = ready(order);
        Map<AiProvider, Problem> failed = new EnumMap<>(AiProvider.class);
        if (aloneMs > 0 && ready > 1) return new KeyRace(out, one, new KeyRace.Score() {
            @Override public void won(AiProvider p, long ms, List<AiProvider> slower, List<Long> silentMs) {
                GeminiClient.lastProvider = p;
                if (command) took(p, ms);
                for (int i = 0; command && i < slower.size(); i++) took(slower.get(i), SLOW_MS + silentMs.get(i)); // the faster one goes first for a while
                answered(p, inUse, why(inUse, failed));
            }
            @Override public void failed(AiProvider p, Problem why) {
                failed.put(p, why);
                NextKey.failed(p, why);
            }
        }).run(order.subList(0, ready), aloneMs);
        Streamed last = new Streamed();
        for (int i = 0; i < order.size(); i++) {
            AiProvider p = order.get(i);
            long asked = clock.getAsLong();
            Tried t = one.ask(p, new FirstWords(out, () -> { if (command) took(p, clock.getAsLong() - asked); answered(p, inUse, why(inUse, failed)); }), i + 1 < ready);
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
     * How long a service may be silent before the next saved key is asked too: a command waits for nobody, an answer stays a
     * little longer with the owner's own choice. 0 = never: a question for the web, a picture or a long piece of work isn't for
     * just any service.
     */
    static long aloneMs(JSONObject body, int readMs, boolean hard) {
        if (hard || readMs > SHORT_JOB_MS / 2 || OpenAiClient.wantsSearch(body) || body.toString().contains("\"inlineData\"")) return 0;
        return isCommand(body) ? 1500 : 3000;
    }

    /** A job with no more time than this is a command, a screen step or a short answer: the owner is waiting for it. */
    static final long SHORT_JOB_MS = 45_000;

    /**
     * How long to wait for a service's words. With another key ready, silence is given up after a third of the usual wait (five
     * seconds for a command), or half of it for a long piece of work; a model that thinks a hard question over first keeps the
     * whole of it.
     */
    static int patience(int readMs, boolean another, boolean thinks) { return !another || thinks ? readMs : readMs <= SHORT_JOB_MS / 2 ? readMs / 3 : readMs / 2; }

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
     * service again first: Gemini when it answered (each of its models has its own limits), a service with another model to try, and a request
     * refused for a setting, which is left out the second time. OpenRouter's stream has already asked its other models.
     */
    static Problem stuck(AiProvider.Choice ch, Streamed s) {
        if (s.got || s.code == 200) return null;
        if (ch.provider == AiProvider.GEMINI) return s.code == -2 ? Problem.TIMEOUT : null;
        Problem p = ch.provider.kind == AiProvider.Kind.CLAUDE ? ClaudeClient.problemFor(s.code, s.error) : OpenAiClient.problemFor(s.code, s.error);
        if (p == null) p = Problem.BUSY;
        if (ch.provider == AiProvider.OPENROUTER || p == Problem.TIMEOUT || p == Problem.BAD_KEY || p == Problem.NO_CREDIT) return p;
        boolean otherModel = !ch.model.isEmpty() && !ch.model.equals(ch.provider.defaultModel());
        return p == Problem.EMPTY && s.code != 413 || otherModel ? null : p; // 413: too long for this key, on every try
    }

    // ---- With the saved keys ----

    /** The services with their own saved key besides the one in use (nothing is decrypted). */
    static List<AiProvider> others(Context c, AiProvider inUse) {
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
        return ask(ch.provider, others(c, ch.provider), OpenAiClient.wantsSearch(body), isCommand(body), readMs, budgetMs, () -> GeminiClient.online(c), onWait, (p, read, budget, alone) -> {
            boolean inUse = p == ch.provider;
            String k = inUse ? key : key(c, p);
            if (k.isEmpty()) { GeminiClient.lastProblem = Problem.NO_KEY; return null; }
            return GeminiClient.generateWith(c, k, inUse ? ch : AiProvider.choiceFor(c, p), body, read, budget, check, alone ? onWait : NO_WAIT, last);
        });
    }

    /** {@link AiRoute#stream} with the key in use, or with another saved one when that fails. */
    static Streamed stream(Context c, String key, JSONObject body, LiveText out, int readMs) {
        AiProvider.Choice ch = AiProvider.current(c);
        boolean hard = GeminiClient.deep(body);
        return stream(ch.provider, others(c, ch.provider), out, readMs, isCommand(body), aloneMs(body, readMs, hard), (p, to, another) -> {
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
