package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Round 13: plain app jobs ("order milk on Blinkit", "book a cab on Uber") start the screen agent; "agent mode ..." too. */
public class RoundThirteenAgentTest {
    @Test public void appJobsForTheAgent() {
        assertEquals("book a cab to the airport on uber", AgentRules.appTask("book a cab to the airport on uber"));
        assertEquals("order milk and bread on blinkit", AgentRules.appTask("Order milk and bread on Blinkit."));
        assertEquals("order a pizza from dominos on swiggy", AgentRules.appTask("Hey Jarvis, order a pizza from Dominos on Swiggy please"));
        assertEquals("buy a phone cover on amazon", AgentRules.appTask("buy a phone cover on amazon"));
        assertEquals("order milk on blinkit", AgentRules.goal("agent mode order milk on blinkit"));
    }

    @Test public void otherWordsAreNotAppJobs() {
        assertNull(AgentRules.appTask("play believer on youtube"));
        assertNull(AgentRules.appTask("search shoes on amazon"));
        assertNull(AgentRules.appTask("order"));
        assertNull(AgentRules.appTask("call ravi"));
    }
}
