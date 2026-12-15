package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class LaterMessagesTest {
    private static String parse(String x) { VoiceCommand v = VoiceCommand.parse(x); return v.type + "|" + v.target + "|" + v.message; }

    @Test public void aTimeBeforeTheWordsSendsThemLater() {
        assertEquals("SEND_LATER|dad|happy birthday", parse("text dad at 12 am happy birthday"));
        assertEquals("SEND_LATER|dad|happy birthday", parse("send a message to dad at midnight saying happy birthday"));
        assertEquals("SEND_LATER|mom|good morning", parse("message mom tomorrow at 9 am good morning"));
        assertEquals("SEND_LATER|ravi|lunch", parse("send a message to ravi at noon saying lunch"));
        assertEquals("SEND_LATER|ravi|hi", parse("send a message to ravi at 9 pm saying hi"));
    }

    @Test public void readTheMessageAgainRepeats() {
        assertEquals("REPEAT||", parse("read the message again"));
    }
}
