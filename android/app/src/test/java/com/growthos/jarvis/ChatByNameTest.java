package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "open ravi chat" opens Ravi's WhatsApp chat; chat apps keep opening as apps. */
public class ChatByNameTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target; }

    @Test public void chatByName() {
        assertEquals("OPEN_CHAT|ravi", said("open ravi chat"));
        assertEquals("OPEN_CHAT|amma", said("open amma whatsapp chat"));
        assertEquals("OPEN_CHAT|ravi kumar", said("open ravi kumar chat"));
        assertEquals("OPEN_CHAT|ravi", said("open ravi's chat"));
    }

    @Test public void chatAppsStayApps() {
        assertEquals("OPEN_APP|google chat", said("open google chat"));
        assertEquals("OPEN_APP|snap chat", said("open snap chat"));
        assertEquals("OPEN_APP|chat gpt", said("open chat gpt"));
    }
}
