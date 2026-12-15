package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "how much data is left" says what was used and where to see the plan's balance; fuel and gold prices are searched. */
public class DataLeftTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void dataLeft() {
        for (String t : new String[]{"how much data is left", "check my data balance", "what's my data balance", "kitna data bacha hai", "data entha undi"}) {
            assertEquals(t, "INFO|moto14:data|left", said(t));
        }
        assertEquals("INFO|moto14:data|today", said("how much data have i used today"));
        assertEquals("SETTINGS|data usage|", said("my data usage"));
    }

    @Test public void pricesAreSearched() {
        assertEquals("SEARCH||petrol price today", said("petrol price today"));
        assertEquals("SEARCH||diesel price in hyderabad", said("diesel price in hyderabad"));
        assertEquals("SEARCH||gold rate today", said("what is the gold rate today"));
    }
}
