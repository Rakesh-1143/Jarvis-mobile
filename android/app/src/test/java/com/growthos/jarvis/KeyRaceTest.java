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

/** Two saved AI keys at once: a silent one never keeps the owner waiting. Pretend services in real time; no network. */
public class KeyRaceTest {
    private static final AiProvider GEMINI = AiProvider.GEMINI, GROQ = AiProvider.GROQ, CLAUDE = AiProvider.CLAUDE;
    private static final long ALONE = 120;

    /** What each service does: silent for ms, then its words one after another, or a problem. */
    private static final class Does {
        final long silentMs; final Problem fails; final String[] words;
        /** It doesn't notice that it was told to stop. */
        boolean goesOn;
        Does(long silentMs, Problem fails, String... words) { this.silentMs = silentMs; this.fails = fails; this.words = words; }
        Does goesOn() { goesOn = true; return this; }
    }

    private final Map<AiProvider, Does> does = new EnumMap<>(AiProvider.class);
    private final List<AiProvider> asked = Collections.synchronizedList(new ArrayList<>());
    /** Services that were told to stop. */
    private final List<AiProvider> stopped = Collections.synchronizedList(new ArrayList<>());
    private long tookMs;

    @Before public void fresh() { NextKey.clock = () -> System.nanoTime() / 1_000_000; NextKey.startOver(); AiVoice.clearNote(); }
    @After public void leaveNothingBehind() { NextKey.startOver(); NextKey.clock = android.os.SystemClock::elapsedRealtime; AiVoice.clearNote(); }

    private static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }

    private Streamed stream(LiveText out, boolean command, AiProvider inUse, AiProvider... others) {
        asked.clear();
        stopped.clear();
        long start = System.nanoTime();
        Streamed r = NextKey.stream(inUse, Arrays.asList(others), out, 15_000, command, ALONE, (p, to, another) -> {
            asked.add(p);
            Does d = does.get(p);
            Streamed s = new Streamed();
            s.model = p.name();
            for (long end = System.nanoTime() + d.silentMs * 1_000_000; System.nanoTime() < end; sleep(5)) if (to.cancelled() && !d.goesOn) { stopped.add(p); s.got = true; return new NextKey.Tried(s, null); }
            for (String w : d.words) {
                if (to.cancelled() && !d.goesOn) { stopped.add(p); s.got = true; return new NextKey.Tried(s, null); }
                to.add(w);
                s.got = true; s.code = 200;
                sleep(20);
            }
            return new NextKey.Tried(s, d.fails);
        });
        tookMs = (System.nanoTime() - start) / 1_000_000;
        return r;
    }

    private String hear(boolean command, AiProvider inUse, AiProvider... others) {
        LiveText out = new LiveText();
        assertTrue(stream(out, command, inUse, others).got);
        return out.text();
    }

    private static List<AiProvider> list(AiProvider... p) { return Arrays.asList(p); }

    @Test public void aSilentServiceGetsCompanyAndTheFirstToSpeakIsHeard() {
        does.put(GEMINI, new Does(2500, null, "too late"));
        does.put(GROQ, new Does(60, null, "Torch ", "is ", "on."));
        assertEquals("Torch is on.", hear(true, GEMINI, GROQ));
        assertEquals(list(GEMINI, GROQ), asked);
        assertTrue("about 0.12 + 0.12 s, not 2.5: " + tookMs, tookMs < 1200);
        assertEquals("the reply is told to be Groq's", GROQ, GeminiClient.lastProvider);
        assertEquals("the next command goes straight to the fast one", list(GROQ, GEMINI), NextKey.order(GEMINI, list(GROQ), true));
        assertEquals("answers stay with the owner's choice", list(GEMINI, GROQ), NextKey.order(GEMINI, list(GROQ), false));
        assertNull("slow once isn't a failure: it doesn't rest", NextKey.restsBecause(GEMINI));
        assertEquals("nothing is said about it", "Hi.", AiVoice.withNote("Hi."));
        sleep(100);
        assertEquals("the slow one is dropped", list(GEMINI), stopped);
    }

    @Test public void aQuickServiceIsAskedAlone() {
        does.put(GEMINI, new Does(20, null, "It ", "is ", "five."));
        does.put(GROQ, new Does(0, null, "never"));
        assertEquals("It is five.", hear(true, GEMINI, GROQ));
        sleep(ALONE + 60);
        assertEquals(list(GEMINI), asked);
    }

    @Test public void wordsNeverMix() {
        does.put(GEMINI, new Does(ALONE + 40, null, "a", "a", "a", "a", "a", "a"));
        does.put(GROQ, new Does(40, null, "b", "b", "b", "b", "b", "b"));
        for (int i = 0; i < 12; i++) {
            NextKey.startOver();
            String t = hear(false, GEMINI, GROQ);
            assertTrue(t, t.equals("aaaaaa") || t.equals("bbbbbb"));
        }
    }

    @Test public void wordsOfADroppedOneAreNotHeard() {
        does.put(GEMINI, new Does(ALONE + 100, null, "a", "a").goesOn()); // its words were already on the way
        does.put(GROQ, new Does(40, null, "b", "b", "b", "b", "b", "b", "b", "b"));
        assertEquals("bbbbbbbb", hear(true, GEMINI, GROQ));
        assertEquals("it said them all the same", Collections.emptyList(), stopped);
    }

    @Test public void theFirstOneMayStillWin() {
        does.put(GEMINI, new Does(ALONE + 80, null, "Mine."));
        does.put(GROQ, new Does(2000, null, "late"));
        assertEquals("Mine.", hear(true, GEMINI, GROQ));
        assertEquals(list(GEMINI, GROQ), asked);
        assertEquals("it stays first", GEMINI, NextKey.order(GEMINI, list(GROQ), true).get(0));
    }

    @Test public void aFailureMovesOnAtOnce() {
        does.put(GEMINI, new Does(0, Problem.TIMEOUT));
        does.put(GROQ, new Does(0, Problem.BAD_KEY));
        does.put(CLAUDE, new Does(10, null, "Yes."));
        assertEquals("Yes.", hear(false, GEMINI, CLAUDE, GROQ));
        assertTrue("no waiting between them: " + tookMs, tookMs < 1000);
        assertEquals(Problem.TIMEOUT, NextKey.restsBecause(GEMINI));
        assertNull(NextKey.restsBecause(CLAUDE));
    }

    @Test public void aServiceTheUsualCallShouldAskAgainWaitsForTheOneThatStillRuns() {
        does.put(GEMINI, new Does(ALONE + 60, null)); // ended without a word and without a reason: its other models are left
        does.put(GROQ, new Does(150, null, "Here."));
        assertEquals("Here.", hear(false, GEMINI, GROQ));
        does.put(GROQ, new Does(150, Problem.BUSY));
        NextKey.startOver();
        LiveText out = new LiveText();
        assertFalse(stream(out, false, GEMINI, GROQ).got);
        assertEquals("", out.text());
        does.put(GEMINI, new Does(10, null));
        NextKey.startOver();
        assertFalse(stream(out, false, GEMINI, GROQ).got);
        assertEquals("quick to end: the usual call asks it again before the others", list(GEMINI), asked);
    }

    @Test public void nobodyAnswers() {
        does.put(GEMINI, new Does(0, Problem.TIMEOUT));
        does.put(GROQ, new Does(0, Problem.RATE_LIMIT));
        LiveText out = new LiveText();
        assertFalse(stream(out, true, GEMINI, GROQ).got);
        assertEquals("", out.text());
        assertEquals(Problem.RATE_LIMIT, NextKey.restsBecause(GROQ));
    }

    @Test public void anInterruptionEndsItSoon() {
        does.put(GEMINI, new Does(4000, null, "late"));
        does.put(GROQ, new Does(4000, null, "late"));
        LiveText out = new LiveText();
        Speed.AI.execute(() -> { sleep(300); out.cancel(); });
        stream(out, true, GEMINI, GROQ);
        assertTrue("back within a moment: " + tookMs, tookMs < 1200);
        sleep(100);
        assertEquals("", out.text());
        assertEquals("both are told to stop", 2, stopped.size());
    }

    @Test public void onlyShortJobsAreRaced() throws Exception {
        org.json.JSONObject answer = new org.json.JSONObject().put("generationConfig", new org.json.JSONObject());
        org.json.JSONObject command = new org.json.JSONObject().put("generationConfig", new org.json.JSONObject().put("responseMimeType", "application/json"));
        assertEquals(1500, NextKey.aloneMs(command, 15_000, false));
        assertEquals(3000, NextKey.aloneMs(answer, 15_000, false));
        assertEquals("thinking takes its time", 0, NextKey.aloneMs(command, 15_000, true));
        assertEquals("a long piece of work", 0, NextKey.aloneMs(answer, 60_000, false));
        assertEquals("not every service can search", 0, NextKey.aloneMs(new org.json.JSONObject("{\"tools\":[{\"google_search\":{}}]}"), 15_000, false));
        assertEquals("not every service sees", 0, NextKey.aloneMs(command.put("contents", new org.json.JSONArray().put(GeminiClient.withImage("look", new byte[] {1}))), 15_000, false));
    }
}
