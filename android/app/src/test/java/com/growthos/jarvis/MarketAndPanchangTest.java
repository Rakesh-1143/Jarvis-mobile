package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Market levels and share prices (looking only; Jarvis never trades), today's panchang and "what is today special". */
public class MarketAndPanchangTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.message; }

    @Test public void lookups() {
        assertEquals("SEARCH|sensex today", said("sensex today"));
        assertEquals("SEARCH|nifty today", said("how is nifty doing"));
        assertEquals("SEARCH|stock market today", said("how is the stock market doing today"));
        assertEquals("SEARCH|tata motors share price", said("share price of tata motors"));
        assertEquals("SEARCH|reliance share price", said("reliance share price"));
        assertEquals("SEARCH|what is special about today", said("what is today special"));
        assertEquals("SEARCH|today's panchang", said("aaj ka panchang"));
        assertEquals("SEARCH|today's panchang", said("what is the date today in hindi calendar"));
        assertEquals("SEARCH|today's panchang", said("ivala tithi enti"));
    }
}
