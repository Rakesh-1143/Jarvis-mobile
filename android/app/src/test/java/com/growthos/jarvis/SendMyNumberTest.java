package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "send my number to ravi" opens Ravi's chat to share the contact; before, it sent the words "my number" as the message. */
public class SendMyNumberTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void myNumber() {
        assertEquals("OPEN_CHAT|ravi|contact", said("send my number to ravi"));
        assertEquals("OPEN_CHAT|amma|contact", said("send my phone number to amma"));
        assertEquals("OPEN_CHAT|ravi|contact", said("mera number ravi ko bhejo"));
        assertEquals("OPEN_CHAT|ravi|contact", said("na number ravi ki pampu"));
        assertEquals("INFO|moto14:numsend|ravi|amma", said("send ravi's number to amma"));
    }
}
