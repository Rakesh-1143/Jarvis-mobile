package com.growthos.jarvis;

import static org.junit.Assert.*;
import com.growthos.jarvis.GeminiClient.Problem;
import com.growthos.jarvis.GeminiClient.Streamed;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Several saved AI keys: when the one in use fails, the next saved one answers, quickly and without a word about it. No network. */
public class NextKeyTest {
    private static final AiProvider ROUTER = AiProvider.OPENROUTER, GEMINI = AiProvider.GEMINI, CLAUDE = AiProvider.CLAUDE, GROQ = AiProvider.GROQ, OWN = AiProvider.CUSTOM;

    private long now = 1_000_000;
    private boolean online = true;
    /** What each service does: its words, or the problem it fails with; and how long that takes. */
    private final Map<AiProvider, Object> does = new EnumMap<>(AiProvider.class);
    private final Map<AiProvider, Long> takes = new EnumMap<>(AiProvider.class);
    /** When a service's limit is over, for those that say so. */
    private final Map<AiProvider, Long> clears = new EnumMap<>(AiProvider.class);
    private final List<AiProvider> asked = new ArrayList<>();
    private final List<Long> given = new ArrayList<>();
    /** The waits for a limit: heard of by the caller, and really waited. */
    private final List<Long> waited = new ArrayList<>(), paused = new ArrayList<>();
    private final java.util.function.LongPredicate usualPause = NextKey.pause;

    @Before public void fresh() {
        NextKey.clock = () -> now;
        NextKey.pause = ms -> { now += ms; paused.add(ms); return true; };
        NextKey.startOver();
        AiVoice.clearNote();
    }

    @After public void leaveNothingBehind() {
        fresh();
        NextKey.clock = android.os.SystemClock::elapsedRealtime;
        NextKey.pause = usualPause;
    }

    private void works(AiProvider p, String words, long ms) { does.put(p, words); takes.put(p, ms); }
    private void fails(AiProvider p, Problem why, long ms) { does.put(p, why); takes.put(p, ms); }

    /** A question asked the usual way with these saved keys, the first one in use. */
    private String ask(long budgetMs, AiProvider inUse, AiProvider... others) { return ask(budgetMs, false, inUse, others); }

    private String ask(long budgetMs, boolean search, AiProvider inUse, AiProvider... others) {
        asked.clear(); given.clear(); waited.clear(); paused.clear();
        return NextKey.ask(inUse, Arrays.asList(others), search, 20_000, budgetMs, () -> online, waited::add, (p, readMs, budget, alone) -> {
            asked.add(p); given.add(budget);
            assertEquals("only a key that is alone waits for its own limit", others.length == 0, alone);
            Long limit = clears.get(p);
            if (!alone && limit != null) assertTrue(NextKey.goesOn(NextKey.NO_WAIT, limit - now));
            now += Math.min(takes.get(p), Math.min(readMs, budget));
            Object d = does.get(p);
            boolean slow = takes.get(p) > Math.min(readMs, budget);
            GeminiClient.lastProvider = p;
            GeminiClient.lastProblem = d instanceof Problem ? (Problem) d : slow ? Problem.TIMEOUT : Problem.NONE;
            return d instanceof Problem || slow ? null : (String) d;
        });
    }

    /** The same question streamed: the words that arrived. A failure of Gemini is left to the usual call, as in NextKey.stuck. */
    private String stream(AiProvider inUse, AiProvider... others) {
        asked.clear();
        LiveText out = new LiveText();
        NextKey.stream(inUse, Arrays.asList(others), out, 15_000, (p, to, another) -> {
            asked.add(p);
            Streamed s = new Streamed();
            long wait = NextKey.patience(15_000, another, false);
            boolean slow = takes.get(p) > wait;
            now += Math.min(takes.get(p), wait);
            Object d = does.get(p);
            if (!slow && d instanceof String) { to.add((String) d); s.got = true; s.code = 200; }
            Problem why = slow ? Problem.TIMEOUT : d instanceof Problem ? (Problem) d : null;
            return new NextKey.Tried(s, p == GEMINI && !slow ? null : why);
        });
        return out.text();
    }

    private static List<AiProvider> list(AiProvider... p) { return Arrays.asList(p); }

    // ---- Which key ----

    @Test public void everyFailureMovesToTheNextKeyAndGeminiComesFirst() {
        works(GEMINI, "Hello Boss.", 1000);
        for (Problem why : Problem.values()) {
            if (why == Problem.NONE || why == Problem.NO_KEY || why == Problem.OFFLINE) continue;
            NextKey.startOver();
            fails(ROUTER, why, 500);
            assertEquals(why.name(), "Hello Boss.", ask(24_000, ROUTER, GROQ, CLAUDE, GEMINI));
            assertEquals(why.name(), list(ROUTER, GEMINI), asked);
        }
    }

    @Test public void everySavedKeyIsTriedUntilOneAnswers() {
        fails(ROUTER, Problem.BAD_KEY, 400);
        fails(GEMINI, Problem.DAILY_LIMIT, 400);
        fails(CLAUDE, Problem.NO_CREDIT, 400);
        works(GROQ, "Still here.", 900);
        assertEquals("Still here.", ask(24_000, ROUTER, GEMINI, CLAUDE, GROQ));
        assertEquals(list(ROUTER, GEMINI, CLAUDE, GROQ), asked);
    }

    @Test public void anOwnAddressIsOnlyAskedWhenItIsTheOneInUse() {
        assertEquals(list(ROUTER, GEMINI), NextKey.order(ROUTER, list(GEMINI, OWN)));
        assertEquals(list(OWN, GEMINI), NextKey.order(OWN, list(GEMINI)));
    }

    @Test public void aKeyThatCantBeReadIsPassedOver() {
        fails(ROUTER, Problem.TIMEOUT, 500);
        fails(GEMINI, Problem.NO_KEY, 0);
        works(CLAUDE, "Hi.", 500);
        assertEquals("Hi.", ask(24_000, ROUTER, GEMINI, CLAUDE));
        assertNull("nothing is known about a key nobody asked", NextKey.restsBecause(GEMINI));
    }

    @Test public void withoutInternetNoOtherKeyIsTried() {
        online = false;
        fails(ROUTER, Problem.OFFLINE, 100);
        works(GEMINI, "never", 100);
        assertNull(ask(24_000, ROUTER, GEMINI));
        assertEquals(list(ROUTER), asked);
        assertEquals("Boss, internet is unavailable.", GeminiClient.problemText());
        // Connected, but this one service can't be found: the next key answers. Two that can't be found: it is the connection.
        online = true;
        assertEquals("never", ask(24_000, ROUTER, GEMINI));
        NextKey.startOver();
        fails(GEMINI, Problem.OFFLINE, 100);
        assertNull(ask(24_000, ROUTER, GEMINI, CLAUDE));
        assertEquals(list(ROUTER, GEMINI), asked);
        assertEquals("Boss, internet is unavailable.", GeminiClient.problemText());
    }

    // ---- Quick ----

    @Test public void aStuckServiceDoesntUseUpTheTime() {
        works(ROUTER, "too late", 60_000);
        works(GEMINI, "In time.", 2000);
        long start = now;
        assertEquals("In time.", ask(24_000, ROUTER, GEMINI));
        assertEquals(8000, now - start); // a quarter of the time, then Gemini's two seconds
        assertEquals("the last one gets all that is left", Arrays.asList(6000L, 18_000L), given);
        // Every one stuck: the first two still get their turn, and it ends in reasonable time.
        for (AiProvider p : list(GEMINI, CLAUDE, GROQ)) works(p, "too late", 60_000);
        NextKey.startOver();
        start = now;
        assertNull(ask(8000, ROUTER, GEMINI, CLAUDE, GROQ));
        assertEquals(list(ROUTER, GEMINI), asked);
        assertEquals(10_000, now - start);
    }

    /** The phone test of December 2026: with Gemini in use a sentence took 19.5 seconds, with Groq alone 0.8. */
    @Test public void aServiceThatIsTooSlowCostsAFewSecondsOnce() {
        works(GEMINI, "too late", 19_500);
        works(GROQ, "Done.", 800);
        long start = now;
        assertEquals("Done.", stream(GEMINI, GROQ));
        assertEquals(5800, now - start);
        start = now;
        assertEquals("Done.", stream(GEMINI, GROQ));
        assertEquals("straight to Groq the next time", 800, now - start);
    }

    @Test public void aCommandGoesToTheMuchFasterService() {
        works(GEMINI, "Done.", 4500);
        works(GROQ, "Done.", 800);
        command(GEMINI, GROQ, ROUTER);
        assertEquals("the owner's choice first", list(GEMINI), asked);
        for (int i = 0; i < 3; i++) command(GEMINI, GROQ);
        assertEquals("Groq needs a fifth of the time", list(GROQ), asked);
        assertEquals("answers to hear or read stay with the owner's choice", GEMINI, NextKey.order(GEMINI, list(GROQ)).get(0));
        now += NextKey.TOOK_COUNTS_MS + 1;
        works(GEMINI, "Done.", 1500);
        command(GEMINI, GROQ);
        assertEquals("after a while it gets another chance", list(GEMINI), asked);
        command(GEMINI, GROQ);
        assertEquals("fast enough: it stays", list(GEMINI), asked);
    }

    /** What to do next on the phone, asked the usual way. */
    private void command(AiProvider inUse, AiProvider... others) {
        asked.clear();
        assertEquals("Done.", NextKey.ask(inUse, Arrays.asList(others), false, true, 20_000, 24_000, () -> online, waited::add, (p, readMs, budget, alone) -> {
            asked.add(p);
            now += takes.get(p);
            GeminiClient.lastProblem = Problem.NONE;
            return (String) does.get(p);
        }));
    }

    @Test public void onlyWhatToDoNextCountsAsACommand() throws Exception {
        org.json.JSONObject json = new org.json.JSONObject().put("generationConfig", new org.json.JSONObject().put("responseMimeType", "application/json"));
        assertTrue(NextKey.isCommand(json));
        assertFalse("words to hear", NextKey.isCommand(new org.json.JSONObject().put("generationConfig", new org.json.JSONObject())));
        assertFalse(NextKey.isCommand(null));
        assertFalse("not every service sees pictures", NextKey.isCommand(json.put("contents", new org.json.JSONArray().put(GeminiClient.withImage("look", new byte[] {1})))));
    }

    @Test public void silenceIsGivenUpSoonerWhenAnotherKeyIsReady() {
        assertEquals(5000, NextKey.patience(15_000, true, false));
        assertEquals("a long piece of work", 30_000, NextKey.patience(60_000, true, false));
        assertEquals("a model that thinks first gets its time", 15_000, NextKey.patience(15_000, true, true));
        assertEquals("nobody else to ask", 15_000, NextKey.patience(15_000, false, false));
    }

    @Test public void theNextQuestionGoesStraightToTheKeyThatWorks() {
        works(ROUTER, "too late", 60_000);
        works(GEMINI, "Hi.", 1000);
        assertEquals("Hi.", stream(ROUTER, GEMINI));
        assertEquals(list(ROUTER, GEMINI), asked);
        now += 60_000;
        assertEquals("Hi.", stream(ROUTER, GEMINI));
        assertEquals("nobody waits for the slow one again", list(GEMINI), asked);
        assertEquals("Hi.", ask(24_000, ROUTER, GEMINI));
        assertEquals(list(GEMINI), asked);
        // After a few minutes the owner's own choice is asked first again, and stays when it works.
        now += NextKey.restMs(Problem.TIMEOUT);
        works(ROUTER, "Back again.", 1000);
        assertEquals("Back again.", stream(ROUTER, GEMINI));
        assertEquals(list(ROUTER), asked);
    }

    @Test public void aRestingKeyIsStillAskedWhenNothingElseAnswers() {
        fails(ROUTER, Problem.RATE_LIMIT, 300);
        works(GEMINI, "Hi.", 300);
        assertEquals("Hi.", ask(24_000, ROUTER, GEMINI));
        fails(GEMINI, Problem.BUSY, 300);
        works(ROUTER, "Me again.", 300);
        assertEquals("Me again.", ask(24_000, ROUTER, GEMINI));
        assertEquals(list(GEMINI, ROUTER), asked);
        assertNull(NextKey.restsBecause(ROUTER));
    }

    @Test public void aNewKeyServiceOrModelIsAskedAtOnce() {
        fails(ROUTER, Problem.BAD_KEY, 300);
        works(GEMINI, "Hi.", 300);
        ask(24_000, ROUTER, GEMINI);
        assertEquals(Problem.BAD_KEY, NextKey.restsBecause(ROUTER));
        NextKey.startOver();
        assertEquals(list(ROUTER, GEMINI), NextKey.order(ROUTER, list(GEMINI)));
    }

    @Test public void aFreeKeysSearchLimitSaysNothingAboutOtherQuestions() {
        fails(GEMINI, Problem.RATE_LIMIT, 300);
        works(CLAUDE, "Found it.", 300);
        assertEquals("Found it.", ask(18_000, true, GEMINI, CLAUDE));
        assertEquals("Gemini is still asked first", list(GEMINI, CLAUDE), NextKey.order(GEMINI, list(CLAUDE)));
    }

    // ---- Streamed ----

    @Test public void theNextKeysWordsAreStreamedAfterAQuickRefusal() {
        fails(ROUTER, Problem.BAD_KEY, 300);
        works(GEMINI, "Good morning.", 700);
        assertEquals("Good morning.", stream(ROUTER, GEMINI));
        assertEquals("Boss, your OpenRouter key isn't working: it was refused. Using your Gemini key for now. Check the OpenRouter key in setup under AI service and key. Good morning.",
                AiVoice.withNote("Good morning."));
    }

    @Test public void afterAFailedStreamTheUsualCallGoesOnWithTheNextKey() {
        works(ROUTER, "too late", 60_000);
        fails(GEMINI, Problem.BUSY, 300); // left to the usual call: another Gemini model may answer
        assertEquals("", stream(ROUTER, GEMINI));
        works(GEMINI, "From another model.", 1000);
        assertEquals("From another model.", ask(16_000, ROUTER, GEMINI));
        assertEquals(list(GEMINI), asked);
    }

    @Test public void whichFailedStreamsMeanTheNextKey() {
        AiProvider.Choice free = new AiProvider.Choice(ROUTER, "", ""), claude = new AiProvider.Choice(CLAUDE, "", ""), haiku = new AiProvider.Choice(CLAUDE, "claude-haiku-5-5", "");
        assertEquals(Problem.TIMEOUT, NextKey.stuck(free, failed(-2)));
        assertEquals("not reached", Problem.BUSY, NextKey.stuck(free, failed(-1)));
        assertEquals(Problem.BAD_KEY, NextKey.stuck(free, failed(401)));
        assertEquals(Problem.NO_CREDIT, NextKey.stuck(free, failed(402)));
        assertEquals("its other free models were asked already", Problem.RATE_LIMIT, NextKey.stuck(free, failed(429)));
        assertEquals(Problem.BUSY, NextKey.stuck(claude, failed(529)));
        assertNull("Claude's usual model is asked first", NextKey.stuck(haiku, failed(529)));
        assertEquals(Problem.BAD_KEY, NextKey.stuck(haiku, failed(401)));
        assertNull("a setting was refused: asked again without it", NextKey.stuck(claude, failed(400)));
        assertEquals("too long for a free Groq key", Problem.EMPTY, NextKey.stuck(new AiProvider.Choice(AiProvider.GROQ, "", ""), failed(413)));
        assertNull("each Gemini model has its own limits", NextKey.stuck(new AiProvider.Choice(GEMINI, "", ""), failed(429)));
        assertEquals("but silence costs time with every model", Problem.TIMEOUT, NextKey.stuck(new AiProvider.Choice(GEMINI, "", ""), failed(-2)));
        Streamed words = failed(500);
        words.got = true;
        assertNull("words arrived", NextKey.stuck(free, words));
        assertNull(NextKey.stuck(free, failed(200)));
    }

    private static Streamed failed(int code) { Streamed s = new Streamed(); s.code = code; return s; }

    // ---- What Jarvis says ----

    @Test public void aBusyKeyOrOneAtItsLimitIsPassedOverSilently() {
        works(GEMINI, "Hi.", 300);
        for (Problem why : Arrays.asList(Problem.RATE_LIMIT, Problem.DAILY_LIMIT, Problem.BUSY, Problem.TIMEOUT, Problem.EMPTY)) {
            NextKey.startOver();
            fails(GROQ, why, 300);
            assertEquals("Hi.", ask(24_000, GROQ, GEMINI));
            assertEquals(why.name(), "Hi.", AiVoice.withNote("Hi."));
            NextKey.startOver();
            assertTrue(stream(GROQ, GEMINI).equals("Hi."));
            assertEquals("streamed: " + why, "Hi.", AiVoice.withNote("Hi."));
        }
        assertEquals("asked which AI is used, Jarvis still says it", " Groq isn't answering: it didn't answer, so your Gemini key answers for now.", AiVoice.standInWords(GROQ, GEMINI));
    }

    @Test public void aKeyTheOwnerHasToFixIsToldOnce() {
        fails(ROUTER, Problem.NO_CREDIT, 300);
        works(GEMINI, "Hi.", 300);
        ask(24_000, ROUTER, GEMINI);
        assertEquals("Boss, your OpenRouter key isn't working: the account is out of credit. Using your Gemini key for now. Check the OpenRouter key in setup under AI service and key. Hi.", AiVoice.withNote("Hi."));
        ask(24_000, ROUTER, GEMINI);
        assertEquals("not with every answer", "Hi.", AiVoice.withNote("Hi."));
        assertEquals(" OpenRouter isn't answering: the account is out of credit, so your Gemini key answers for now.", AiVoice.standInWords(ROUTER, GEMINI));
        assertTrue(AiVoice.savedLine(ROUTER, list(GEMINI, ROUTER)).startsWith("Saved keys: Gemini, OpenRouter (the account is out of credit) · say \"switch to Gemini\""));
        NextKey.startOver();
        assertEquals("", AiVoice.standInWords(ROUTER, ROUTER));
        assertTrue("one key only", AiVoice.savedLine(ROUTER, list(ROUTER)).contains("Save another AI's key too"));
    }

    // ---- Every key busy or at its limit ----

    @Test public void theKeyWhoseLimitClearsFirstIsWaitedFor() {
        fails(GROQ, Problem.RATE_LIMIT, 200);
        fails(GEMINI, Problem.RATE_LIMIT, 200);
        fails(ROUTER, Problem.DAILY_LIMIT, 200);
        long start = now;
        clears.put(GROQ, start + 40_000);
        clears.put(GEMINI, start + 7000);
        NextKey.pause = ms -> { now += ms; paused.add(ms); works(GEMINI, "Hi.", 200); return true; };
        assertEquals("Hi.", ask(24_000, GROQ, GEMINI, ROUTER));
        assertEquals("nobody waited before every key was asked", list(GROQ, GEMINI, ROUTER, GEMINI), asked);
        assertEquals(1, paused.size());
        assertEquals("the caller hears of the wait", paused, waited);
        assertTrue("it was back after 7 seconds: " + (now - start), now - start >= 7000 && now - start < 8000);
        assertEquals("nothing is said about it", "Hi.", AiVoice.withNote("Hi."));
    }

    @Test public void nothingIsWaitedForLongerThanThereIsTime() {
        fails(GROQ, Problem.RATE_LIMIT, 200);
        fails(GEMINI, Problem.DAILY_LIMIT, 200);
        clears.put(GROQ, now + 40_000);
        assertNull(ask(24_000, GROQ, GEMINI));
        assertEquals(list(GROQ, GEMINI), asked);
        assertTrue(paused.isEmpty());
        assertEquals("Boss, all your AI keys are busy or at their limit right now: Groq and Gemini. Please try again in a minute.", GeminiClient.problemText());
    }

    @Test public void aBusyServiceIsAskedAgainWhileThereIsTime() {
        fails(GROQ, Problem.BUSY, 200);
        fails(GEMINI, Problem.BAD_KEY, 200);
        assertNull(ask(24_000, GROQ, GEMINI));
        assertEquals("a refused key isn't asked twice", list(GROQ, GEMINI, GROQ, GROQ), asked);
        assertEquals("a second and a half after it failed, then twice that", Arrays.asList(1300L, 3000L), paused);
        assertEquals("a short pause isn't worth telling", Arrays.asList(3000L), waited);
        assertEquals("Boss, I couldn't reach Groq right now. Your Gemini key didn't answer either.", GeminiClient.problemText());
    }

    @Test public void allLimitsUsedUpForToday() {
        for (AiProvider p : list(GROQ, GEMINI, ROUTER)) fails(p, Problem.DAILY_LIMIT, 200);
        assertNull(ask(24_000, GROQ, GEMINI, ROUTER));
        assertEquals("Boss, today's limit is used up for all your AI keys: Groq, Gemini and OpenRouter. They answer again tomorrow.", GeminiClient.problemText());
    }

    @Test public void theOnlyKeyAtItsLimitAsksForAnotherOne() {
        fails(GROQ, Problem.RATE_LIMIT, 200);
        assertNull(ask(24_000, GROQ));
        String said = "Boss, Groq has too many requests right now. Try again in a minute.";
        assertEquals(said + " Only your Groq key is saved. Add another AI's key in Jarvis setup, and I'll switch to it by myself.", GeminiClient.problemText());
        assertNull(ask(24_000, GROQ));
        assertEquals("not every time", said, GeminiClient.problemText());
        GeminiClient.lastProblem = Problem.OFFLINE;
        assertEquals("the call after that never reached a key", "Boss, internet is unavailable.", GeminiClient.problemText());
    }

    @Test public void whenNothingAnswersTheKeyInUseIsNamedFirst() {
        fails(ROUTER, Problem.TIMEOUT, 300);
        fails(GEMINI, Problem.DAILY_LIMIT, 300);
        fails(CLAUDE, Problem.NO_CREDIT, 300);
        assertNull(ask(24_000, ROUTER, GEMINI, CLAUDE));
        assertEquals("Boss, OpenRouter is too slow right now. Your Gemini and Claude keys didn't answer either.", GeminiClient.problemText());
        assertEquals("Hi.", AiVoice.withNote("Hi."));
        now += NextKey.JUST_FAILED_MS;
        assertEquals("no key is known to work, so the owner's choice is first again", ROUTER, NextKey.order(ROUTER, list(GEMINI, CLAUDE)).get(0));
        assertNull(ask(24_000, ROUTER));
        assertEquals("Boss, OpenRouter is too slow right now.", GeminiClient.problemText());
        assertEquals("Gemini, Claude and Groq", AiVoice.names(list(GEMINI, CLAUDE, GROQ)));
        assertEquals("", AiVoice.names(Collections.emptyList()));
    }
}
