package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Everyday jobs said without an app get the usual app; with agent mode off, that app opens. */
public class AppJobsTest {
    @Test public void usualAppForTheJob() {
        String[][] cases = {{"book a movie ticket for tonight", "book a movie ticket for tonight on bookmyshow"},
                {"find me a cheap flight to delhi", "find me a cheap flight to delhi on makemytrip"},
                {"book a train ticket to chennai", "book a train ticket to chennai on irctc"},
                {"check my pnr status", "check my pnr status on irctc"},
                {"book a bus ticket to bangalore", "book a bus ticket to bangalore on redbus"},
                {"order medicines", "order medicines on pharmeasy"},
                {"i want to order medicines from 1mg", "order medicines from 1mg"}};
        for (String[] c : cases) assertEquals(c[0], c[1], AgentRules.appTask(c[0]));
        assertNull(AgentRules.appTask("book a movie ticket on paytm")); // an app the agent doesn't know is left alone
        assertNull(AgentRules.appTask("book a table for two"));
        assertNull(AgentRules.appTask("order a pizza"));
    }

    @Test public void appToOpen() {
        assertEquals("irctc", AppJobs.app("book a train to chennai tomorrow"));
        assertEquals("bookmyshow", AppJobs.app("book two movie tickets for pushpa"));
        assertEquals("swiggy", AppJobs.app("reorder my last order on swiggy"));
        assertEquals("1mg", AppJobs.app("order medicines from 1mg"));
        assertEquals("bookmyshow", AppJobs.app("book a movie ticket on book my show"));
        assertNull(AppJobs.app("what's the time"));
        assertEquals("book a train ticket on irctc", AppJobs.withApp("book a train ticket on irctc"));
    }
}
