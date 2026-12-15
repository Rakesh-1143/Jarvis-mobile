package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "how much is an Uber to the airport" opens the cab app with the place (Ali checks the fare); match schedules and train status search. */
public class FaresAndScheduleTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void fares() {
        assertEquals("RIDE|uber|airport", said("how much is an uber to airport"));
        assertEquals("RIDE|ola|mg road", said("what's the fare for ola to mg road"));
        assertEquals("RIDE|uber|hitech city", said("uber fare to hitech city"));
        assertEquals("RIDE||the airport", said("how much is a cab to the airport"));
        assertEquals("RIDE||station", said("auto fare to station"));
        assertEquals("RIDE|uber|airport", said("ride to airport on uber"));
    }

    @Test public void schedulesAndTrains() {
        assertEquals("SEARCH||ipl schedule today", said("ipl schedule today"));
        assertEquals("SEARCH||india match schedule", said("what's the india match schedule"));
        assertEquals("SEARCH||live train running status", said("is my train on time"));
        assertEquals("SEARCH||live train running status", said("live train status"));
    }
}
