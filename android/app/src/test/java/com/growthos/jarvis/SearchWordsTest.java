package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "search amazon for headphones", travel searches, PNR status and what's trending: the right app and the whole query. */
public class SearchWordsTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void appThenQuery() {
        assertEquals("SEARCH|amazon|headphones", said("search amazon for headphones"));
        assertEquals("SEARCH|youtube|lofi music", said("search youtube for lofi music"));
        assertEquals("SEARCH|flipkart|shoes", said("search flipkart for shoes"));
    }

    @Test public void travelAndStatus() {
        assertEquals("SEARCH||cheap flights to goa", said("find cheap flights to goa"));
        assertEquals("SEARCH||hotels in goa", said("search for hotels in goa"));
        assertEquals("SEARCH||trains from hyderabad to delhi", said("find trains from hyderabad to delhi"));
        assertEquals("SEARCH||pnr status 1234567890", said("pnr status 1234567890"));
        assertEquals("SEARCH|x|trending", said("what is trending on twitter"));
    }
}
