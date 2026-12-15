package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Calendar;
import org.junit.Test;

public class FestivalsTest {
    private static long day(int y, int m, int d) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, m - 1, d, 10, 0);
        return c.getTimeInMillis();
    }

    @Test public void hearsFestivalAsks() {
        assertArrayEquals(new String[]{"INFO", "moto14:fest", "Diwali"}, Festivals.parse("how many days until diwali"));
        assertEquals("Holi", Festivals.parse("when is holi")[2]);
        assertEquals("Diwali", Festivals.parse("diwali kab hai")[2]);
        assertEquals("Sankranti", Festivals.parse("sankranti ki inka enni rojulu")[2]);
        assertEquals("Ganesh Chaturthi", Festivals.parse("vinayaka chavithi eppudu")[2]);
        assertNull(Festivals.parse("when is christmas"));
        assertNull(Festivals.parse("when is my birthday"));
    }

    @Test public void countsTheDays() {
        assertEquals("Boss, Diwali is in 318 days, on Friday, 29 October 2027.", Festivals.words("Diwali", day(2026, 12, 15)));
        assertEquals("Boss, Holi is tomorrow, Monday, 22 March 2027.", Festivals.words("Holi", day(2027, 3, 21)));
        assertEquals("Boss, Eid is expected in 85 days, on Wednesday, 10 March 2027. It depends on the moon, so it can move by a day.", Festivals.words("Eid", day(2026, 12, 15)));
        assertEquals("Boss, I don't have the date for the next Holi yet. Ask me with a search, like: search when is Holi.", Festivals.words("Holi", day(2027, 3, 23)));
    }

    @Test public void voiceRoutesFestivalsButKeepsChristmas() {
        assertEquals(VoiceCommand.Type.INFO, VoiceCommand.parse("when is diwali").type);
        assertEquals(VoiceCommand.Type.DAYS_UNTIL, VoiceCommand.parse("how many days until christmas").type);
    }
}
