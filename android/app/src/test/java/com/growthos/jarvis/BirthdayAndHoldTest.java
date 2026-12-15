package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "what's ravi's birthday" looks up what Ali saved; "put the call on hold" presses Hold on the call screen. */
public class BirthdayAndHoldTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target; }

    @Test public void birthdays() {
        assertEquals("RECALL|ravi's birthday", said("what's ravi's birthday"));
        assertEquals("RECALL|ravi's birthday", said("whats ravis birthday"));
        assertEquals("RECALL|amma's anniversary", said("what's amma's anniversary"));
    }

    @Test public void hold() {
        assertEquals("TAP|hold", said("put the call on hold"));
        assertEquals("TAP|hold", said("hold the call"));
    }
}
