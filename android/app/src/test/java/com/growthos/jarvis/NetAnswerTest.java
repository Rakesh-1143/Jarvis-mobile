package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

/** What Jarvis says when a look-up fails: the real reason, and never "I couldn't find it" for a missing connection. */
public class NetAnswerTest {
    @Test public void theReasonIsNamed() {
        assertEquals(NetAnswer.NO_INTERNET, NetAnswer.why(new UnknownHostException("api.coingecko.com")));
        assertEquals(NetAnswer.TOO_SLOW, NetAnswer.why(new SocketTimeoutException("timeout")));
        assertEquals("Boss, that service isn't answering right now.", NetAnswer.why(new IOException("HTTP 503")));
    }

    @Test public void aPageThatTricklesInIsStopped() throws Exception {
        NetAnswer.checkTime(System.nanoTime()); // just started: goes on
        try {
            NetAnswer.checkTime(System.nanoTime() - (NetAnswer.LIMIT_MS + 1000) * 1_000_000L);
            fail("a page still arriving after the limit must stop");
        } catch (SocketTimeoutException e) { assertEquals(NetAnswer.TOO_SLOW, NetAnswer.why(e)); }
    }

    @Test public void jarvisSpeaksBeforeItsWatchdogEndsTheTurn() {
        assertTrue(NetAnswer.LIMIT_MS < WakeWordService.RESPONSE_WATCHDOG_MS);
        assertTrue(ScreenAgent.STEP_LIMIT_MS < WakeWordService.RESPONSE_WATCHDOG_MS + 30000); // a job's step
        assertTrue(NetAnswer.AI_LIMIT_MS < WakeWordService.RESPONSE_WATCHDOG_MS + 20000); // the brain's watchdog
    }

    @Test public void wordsOnlyTheScreenAgentKnowsNeedJarvisControl() {
        for (String t : new String[]{"show numbers", "agent, open settings and find the android version", "start agent mode"}) assertTrue(t, AgentRules.needsControl(t));
        for (String t : new String[]{"what time is it", "open settings", "call my travel agent", "show my contacts"}) assertFalse(t, AgentRules.needsControl(t));
    }

    @Test public void googlesOtherWordsForARefusedKeyCountToo() {
        assertTrue(GeminiClient.keyProblem(401, "{\"error\":{\"message\":\"Request had invalid authentication credentials.\",\"status\":\"UNAUTHENTICATED\"}}"));
        assertTrue(GeminiClient.keyProblem(401, null));
        assertFalse(GeminiClient.keyProblem(503, "overloaded"));
    }
}
