package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.concurrent.CompletableFuture;
import org.junit.Test;

/** The rules that make Jarvis answer sooner (see Speed). */
public class SpeedTest {
    @Test public void liveQuestionsSearchTheWebAtOnce() {
        assertTrue(Speed.likelyLive("who won the match today"));
        assertTrue(Speed.likelyLive("what is the gold rate in Hyderabad"));
        assertTrue(Speed.likelyLive("what's the latest news about ISRO"));
        assertTrue(Speed.likelyLive("tell me today's headlines"));
        assertTrue(Speed.likelyLive("is the metro open now?"));
    }

    @Test public void phoneJobsAndPlainQuestionsDoNot() {
        assertFalse("a job on the phone", Speed.likelyLive("open the news app"));
        assertFalse(Speed.likelyLive("play the latest song by Anirudh"));
        assertFalse(Speed.likelyLive("send the cricket score to Ravi"));
        assertFalse("no fresh facts needed", Speed.likelyLive("what is the capital of France"));
        assertFalse(Speed.likelyLive("who wrote Ramayana"));
        assertFalse("too short", Speed.likelyLive("news"));
        assertFalse(Speed.likelyLive(null));
    }

    @Test public void shortSingleRequestsThinkBriefly() {
        assertFalse(Speed.needsDeepThought("what is the capital of France", false));
        assertFalse(Speed.needsDeepThought("make the screen a bit brighter", false));
        assertFalse(Speed.needsDeepThought("", false));
        assertFalse(Speed.needsDeepThought(null, true));
    }

    @Test public void longMultiPartAndFollowUpsThinkHarder() {
        assertTrue("two jobs", Speed.needsDeepThought("set an alarm at 6 and turn on the torch", false));
        assertTrue("Hinglish two jobs", Speed.needsDeepThought("alarm lagao phir torch on karo", false));
        assertTrue("long", Speed.needsDeepThought("can you please tell my brother Ravi that I will be late for dinner tonight", false));
        assertTrue("follow-up right after a turn", Speed.needsDeepThought("call him", true));
        assertTrue(Speed.needsDeepThought("make it 7", true));
        assertFalse("no earlier turn to refer to", Speed.needsDeepThought("call him", false));
        assertFalse("a new request after a turn", Speed.needsDeepThought("what time is it in London", true));
    }

    @Test public void warmsOnlyWhenTheConnectionIsCold() {
        long min = 60_000L;
        assertTrue("never connected", Speed.shouldWarm(10 * min, 0, true, true));
        assertTrue("idle too long", Speed.shouldWarm(10 * min, 5 * min, true, true));
        assertFalse("still open", Speed.shouldWarm(10 * min, 9 * min, true, true));
        assertFalse("no key", Speed.shouldWarm(10 * min, 0, false, true));
        assertFalse("offline", Speed.shouldWarm(10 * min, 0, true, false));
    }

    @Test public void warmUpAsksTheSameServerAsTheRealCall() {
        assertEquals("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.6-flash", Speed.warmUrl(false, "gemini-3.6-flash"));
        assertTrue(Speed.warmUrl(true, "x").startsWith("https://api.anthropic.com/v1/models/"));
    }

    @Test public void backgroundResults() {
        assertEquals("yes", Speed.result(CompletableFuture.completedFuture("yes"), 100));
        assertNull("too slow", Speed.result(new CompletableFuture<String>(), 50));
        CompletableFuture<String> failed = new CompletableFuture<>();
        failed.completeExceptionally(new RuntimeException("boom"));
        assertNull(Speed.result(failed, 100));
        assertNull(Speed.result(null, 100));
    }
}
