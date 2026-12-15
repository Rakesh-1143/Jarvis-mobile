package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** "how many days in february 2028", "how many weeks until march 1". */
public class MonthDaysTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void parses() {
        assertEquals("INFO|moto14:monthdays|FEBRUARY|2028", said("how many days in february 2028"));
        assertEquals("INFO|moto14:monthdays|FEBRUARY|", said("how many days in february"));
        assertEquals("INFO|moto14:monthdays|SEPTEMBER|", said("how many days does september have"));
        assertEquals("INFO|moto14:monthdays|FEBRUARY|", said("february mein kitne din hote hain"));
        assertNull(MonthDays.parse("how many days until february"));
        assertEquals("DAYS_UNTIL", VoiceCommand.parse("how many weeks until march 1").type.toString());
    }

    @Test public void answers() {
        assertEquals("February 2028 has 29 days, Boss.", MonthDays.words("FEBRUARY|2028", 2026));
        assertEquals("February 2027 has 28 days, Boss.", MonthDays.words("FEBRUARY|2027", 2026));
        assertEquals("February has 28 days this year, Boss. It has 29 in a leap year, and the next one is 2028.", MonthDays.words("FEBRUARY|", 2026));
        assertEquals("February has 29 days this year, Boss, because it's a leap year.", MonthDays.words("FEBRUARY|", 2028));
        assertEquals("September has 30 days, Boss.", MonthDays.words("SEPTEMBER|", 2026));
        assertEquals("December has 31 days, Boss.", MonthDays.words("DECEMBER|", 2026));
    }
}
