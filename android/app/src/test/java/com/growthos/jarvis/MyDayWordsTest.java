package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Saying what you're doing: "I'm awake" gets the briefing, "I'm free now" ends Do Not Disturb, "leaving for office" gives the route. */
public class MyDayWordsTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target; }

    @Test public void myDay() {
        assertEquals("BRIEFING|", said("i'm awake"));
        assertEquals("BRIEFING|", said("i woke up"));
        assertEquals("DND|off", said("i'm free now"));
        assertEquals("DND|off", said("i'm out of the meeting"));
        assertEquals("DND|off", said("meeting is over"));
        assertEquals("MAP_SEARCH|dir:office", said("leaving for office"));
        assertEquals("MAP_SEARCH|dir:office", said("heading to the office now"));
        assertEquals("QUIET_FOR|dnd", said("i'm in a meeting"));
    }
}
