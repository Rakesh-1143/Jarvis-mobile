package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * "tell ravi to call me" sends "please call me"; "send my upi id to ravi"
 * only opens Ravi's chat (Jarvis never sends the words "my upi id" as if they were the id).
 */
public class TellToAndPrivateDetailsTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void tellTo() {
        assertEquals("SEND_MESSAGE|ravi|please call me", said("tell ravi to call me"));
        assertEquals("SEND_MESSAGE|amma|please come home early", said("tell amma to come home early"));
        assertEquals("SEND_MESSAGE|ravi|i'm on my way", said("tell ravi i'm on my way"));
        assertEquals("INFO|moto14:joke|", said("tell me a joke"));
    }

    @Test public void privateDetailsOnlyOpenTheChat() {
        assertEquals("OPEN_CHAT|ravi|", said("send my upi id to ravi"));
        assertEquals("OPEN_CHAT|ravi|", said("send ravi my email id"));
        assertEquals("OPEN_CHAT|ravi|", said("send ravi my address"));
    }
}
