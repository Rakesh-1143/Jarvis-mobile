package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "search my email for ticket" searches Gmail (not the web); "find emails from ravi" reads Ravi's newest; "scan and pay" opens the QR scanner. */
public class MailSearchWordsTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void mail() {
        assertEquals("SEARCH|gmail|ticket", said("search my email for ticket"));
        assertEquals("SEARCH|gmail|invoice", said("find invoice in my email"));
        assertEquals("MAIL|from:ravi|", said("find emails from ravi"));
        assertEquals("MAIL|from:amazon|", said("show me emails from amazon"));
    }

    @Test public void scanToPay() {
        assertEquals("OPEN_SCREEN|qr|", said("scan and pay"));
    }
}
