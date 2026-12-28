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
        assertEquals("Boss, Holi is tomorrow, Monday, 22 March 2027. Telangana, Delhi, Maharashtra and many other states keep it on Tuesday, 23 March.", Festivals.words("Holi", day(2027, 3, 21)));
        assertEquals("Boss, Eid is expected in 85 days, on Wednesday, 10 March 2027. It depends on the moon, so it can move by a day.", Festivals.words("Eid", day(2026, 12, 15)));
        assertEquals("Boss, I don't have the date for the next Holi yet. Ask me with a search, like: search when is Holi.", Festivals.words("Holi", day(2027, 3, 23)));
    }

    @Test public void theNextHolidays() {
        for (String t : new String[]{"when is the next holiday", "next holiday", "next bank holiday", "what is the next public holiday", "next festival"}) assertArrayEquals(t, new String[]{"INFO", "moto14:fest", "next"}, Festivals.parse(t));
        assertEquals("Boss, next come New Year's Day on Friday, 1 January, Sankranti on Friday, 15 January, and Republic Day on Tuesday, 26 January. Your state or office may have others too.", Festivals.next(day(2026, 12, 28)));
        assertEquals("Boss, next come Independence Day on Sunday, 15 August, Milad un Nabi on Sunday, 15 August, and Raksha Bandhan on Tuesday, 17 August. Your state or office may have others too.".replace("Independence Day on Sunday, 15 August, Milad un Nabi on Sunday, 15 August", "X"),
                Festivals.next(day(2027, 8, 14)).replaceFirst("(?:Independence Day|Milad un Nabi) on Sunday, 15 August, (?:Independence Day|Milad un Nabi) on Sunday, 15 August", "X"));
    }

    @Test public void isItAHoliday() {
        assertArrayEquals(new String[]{"INFO", "moto14:fest", "today"}, Festivals.parse("is today a holiday"));
        assertArrayEquals(new String[]{"INFO", "moto14:fest", "tomorrow"}, Festivals.parse("is tomorrow a bank holiday"));
        assertEquals("Yes Boss. Today is Diwali.", Festivals.words("today", day(2027, 10, 29)));
        assertEquals("Yes Boss. Tomorrow is New Year's Day.", Festivals.words("tomorrow", day(2026, 12, 31)));
        assertEquals("Today isn't on my list of holidays, Boss. Next come New Year's Day on Friday, 1 January, Sankranti on Friday, 15 January, and Republic Day on Tuesday, 26 January. Your state or office may have others too.", Festivals.words("today", day(2026, 12, 28)));
        assertEquals("Today is a Sunday, Boss, but no festival or national holiday on my list.", Festivals.words("today", day(2026, 12, 27)).replaceFirst(" Next come .*", ""));
    }

    @Test public void theDayItself() {
        assertEquals("Boss, Diwali is today! Happy Diwali!", Festivals.words("Diwali", day(2027, 10, 29)));
        assertEquals("a day of mourning isn't a happy one", "Boss, Good Friday is today.", Festivals.words("Good Friday", day(2027, 3, 26)));
        assertEquals("Boss, Muharram is today. It depends on the moon, so it can move by a day.", Festivals.words("Muharram", day(2027, 6, 16)));
        assertEquals("Boss, Holi in Telangana and many other states is today! Happy Holi!", Festivals.words("Holi in Telangana and many other states", day(2027, 3, 23)));
    }

    @Test public void voiceRoutesFestivalsButKeepsChristmas() {
        assertEquals(VoiceCommand.Type.INFO, VoiceCommand.parse("when is diwali").type);
        assertEquals(VoiceCommand.Type.DAYS_UNTIL, VoiceCommand.parse("how many days until christmas").type);
    }
}
