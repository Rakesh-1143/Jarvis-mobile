package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Trades and bets are refused in one line; prices are still looked up; "pay ravi 200 on phonepe" is a money ask like any other. */
public class NoTradeTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target; }

    @Test public void refusesTradesAndBets() {
        for (String s : new String[]{"buy 10 reliance shares", "sell my tata shares", "invest 1000 in bitcoin", "buy bitcoin",
                "place a bet on india", "start a sip", "place a buy order for infosys", "reliance shares kharido"}) {
            assertEquals(s, "INFO|moto14:notrade", said(s));
        }
    }

    @Test public void leavesOthersAlone() {
        assertNull(NoTrade.parse("buy milk"));
        assertNull(NoTrade.parse("buy a phone"));
        assertNull(NoTrade.parse("sell my old phone on olx"));
        assertNull(NoTrade.parse("invest in yourself"));
        assertEquals("SEARCH|", said("reliance share price"));
        assertEquals("MONEY|ravi", said("pay ravi 200 on phonepe"));
    }
}
