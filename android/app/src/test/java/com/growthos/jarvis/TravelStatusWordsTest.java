package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Traffic, PNR and flight status, and train or bus searches (booking and paying stay with you). */
public class TravelStatusWordsTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void traffic() {
        assertEquals("MAP_SEARCH|dir:office|", said("is there traffic to office"));
        assertEquals("MAP_SEARCH|dir:the airport|", said("how is the traffic to the airport"));
        assertEquals("OPEN_APP|google maps|", said("what is the traffic like"));
    }

    @Test public void statusAndTickets() {
        assertEquals("SEARCH||pnr status", said("check pnr status"));
        assertEquals("SEARCH||pnr status 4512345678", said("pnr status 4512345678"));
        assertEquals("SEARCH||flight status 6e 123", said("flight status of 6e 123"));
        assertEquals("SEARCH||flight status 6e 123", said("is 6e 123 on time"));
        assertEquals("SEARCH||trains to chennai", said("book a train ticket to chennai"));
        assertEquals("SEARCH||buses from hyderabad to bangalore", said("book a bus from hyderabad to bangalore"));
        assertEquals("UNKNOWN", VoiceCommand.parse("has ravi landed").type.toString());
    }
}
