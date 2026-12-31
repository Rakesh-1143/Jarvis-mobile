package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Calendar;
import org.junit.Test;

public class FestivalsTest {
    /** The date for "remind me on diwali": the next one, or none when the list has ended. */
    @Test public void aDayByName() {
        java.time.LocalDate day = java.time.LocalDate.of(2026, 12, 31);
        assertEquals("2027-10-29", String.valueOf(Festivals.on("on diwali", day)));
        assertEquals("2027-01-26", String.valueOf(Festivals.on("republic day ko", day)));
        assertEquals("2028-01-26", String.valueOf(Festivals.on("on republic day", java.time.LocalDate.of(2027, 1, 27))));
        assertEquals("null", String.valueOf(Festivals.on("on diwali", java.time.LocalDate.of(2027, 10, 30))));
    }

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
        for (String t : new String[]{"is tomorrow a public holiday", "is there any holiday tomorrow", "any holiday tomorrow", "is it a holiday tomorrow"}) assertArrayEquals(t, new String[]{"INFO", "moto14:fest", "tomorrow"}, Festivals.parse(t));
        assertEquals("Yes Boss. Today is Diwali.", Festivals.words("today", day(2027, 10, 29)));
        assertEquals("Yes Boss. Tomorrow is New Year's Day.", Festivals.words("tomorrow", day(2026, 12, 31)));
        assertEquals("Today isn't on my list of holidays, Boss. Next come New Year's Day on Friday, 1 January, Sankranti on Friday, 15 January, and Republic Day on Tuesday, 26 January. Your state or office may have others too.", Festivals.words("today", day(2026, 12, 28)));
        assertEquals("Today is a Sunday, Boss, but no festival or national holiday on my list.", Festivals.words("today", day(2026, 12, 27)).replaceFirst(" Next come .*", ""));
    }

    @Test public void whenBanksAreOpen() {
        for (String t : new String[]{"are banks open tomorrow", "is the bank open tomorrow", "will banks be closed tomorrow", "is tomorrow a bank holiday", "bank holiday tomorrow", "kal bank khula hai kya", "repu bank untunda"}) assertArrayEquals(t, new String[]{"INFO", "moto14:fest", "banks tomorrow"}, Festivals.parse(t));
        assertEquals("Banks should be open tomorrow, Boss. Your state may have a holiday that isn't on my list.", Festivals.words("banks tomorrow", day(2026, 12, 28)));
        assertEquals("Banks are closed today, Boss. It's a Sunday.", Festivals.words("banks today", day(2026, 12, 27)));
        assertEquals("Banks are closed tomorrow, Boss. It's the second Saturday of the month.", Festivals.words("banks tomorrow", day(2027, 1, 8)));
        assertEquals("the first Saturday", "Banks should be open today, Boss.", Festivals.words("banks today", day(2027, 1, 2)).replaceFirst(" Your state.*", ""));
        assertEquals("Banks are closed today, Boss. It's Republic Day.", Festivals.words("banks today", day(2027, 1, 26)));
        assertEquals("Boss, today is Ugadi. Banks are closed for it in many states, so ask your branch.", Festivals.words("banks today", day(2027, 4, 7)));
    }

    @Test public void theHolidaysOfAMonth() {
        for (String t : new String[]{"holidays in january", "what are the holidays in january 2027", "how many holidays in january", "festivals in january", "list of public holidays in january"}) assertArrayEquals(t, new String[]{"INFO", "moto14:fest", "in january"}, Festivals.parse(t));
        assertEquals("Boss, in January 2027 there's New Year's Day on Friday, 1, Sankranti on Friday, 15 and Republic Day on Tuesday, 26. Your state or office may have others too.", Festivals.words("in january", day(2026, 12, 28)));
        assertEquals("Boss, in October 2027 there's Gandhi Jayanti on Saturday, 2, Dussehra on Saturday, 9, Karva Chauth on Monday, 18, Diwali on Friday, 29 and Bhai Dooj on Sunday, 31. Your state or office may have others too.", Festivals.words("in october", day(2026, 12, 28)));
        assertEquals("Boss, my list has no festival or national holiday in July. Your state or office may have one.", Festivals.words("in july", day(2026, 12, 28)));
        assertEquals("next month, asked in December", Festivals.words("in january", day(2026, 12, 28)), Festivals.words("in next month", day(2026, 12, 28)));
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
