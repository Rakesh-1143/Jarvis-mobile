package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "start a 25 minute focus session" and "start pomodoro" turn on Do Not Disturb for that long; "set a bedtime reminder at 11" is 11 PM. */
public class FocusAndBedtimeTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void focus() {
        assertEquals("QUIET_FOR|dnd|+25", said("start a 25 minute focus session"));
        assertEquals("QUIET_FOR|dnd|+45", said("start a 45 minute study session"));
        assertEquals("QUIET_FOR|dnd|+25", said("start pomodoro"));
    }

    @Test public void bedtime() {
        assertEquals("REMINDER|23:00|go to bed", said("set a bedtime reminder at 11"));
        assertEquals("REMINDER|22:30|go to bed", said("set a bedtime reminder at 10:30"));
    }
}
