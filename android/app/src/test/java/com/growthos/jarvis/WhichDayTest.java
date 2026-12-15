package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "what day is it on 26 january", "which day is christmas", "which day is diwali": the weekday of a date or festival. */
public class WhichDayTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target; }

    @Test public void days() {
        assertEquals("DAY_OF|01-26", said("what day is it on 26 january"));
        assertEquals("DAY_OF|12-25", said("which day is christmas"));
        assertEquals("DAY_OF|03-05", said("what day will it be on march 5th"));
        assertEquals("INFO|moto14:fest", said("which day is diwali"));
        assertEquals("DATE|", said("which day is it"));
    }
}
