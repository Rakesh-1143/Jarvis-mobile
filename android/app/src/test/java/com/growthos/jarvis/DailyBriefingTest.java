package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import java.util.Calendar;
import org.junit.Test;

public class DailyBriefingTest {
    private static long at(int year, int month, int day, int hour, int minute) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year, month, day, hour, minute, 0);
        return c.getTimeInMillis();
    }

    @Test public void nextTimeIsTodayIfStillAhead() {
        assertEquals(at(2026, Calendar.NOVEMBER, 30, 7, 0), DailyBriefing.nextAt(at(2026, Calendar.NOVEMBER, 30, 6, 59), 7, 0));
    }

    @Test public void nextTimeIsTomorrowOnceItPassed() {
        assertEquals(at(2026, Calendar.DECEMBER, 1, 7, 0), DailyBriefing.nextAt(at(2026, Calendar.NOVEMBER, 30, 7, 0), 7, 0));
        assertEquals(at(2027, Calendar.JANUARY, 1, 6, 30), DailyBriefing.nextAt(at(2026, Calendar.DECEMBER, 31, 22, 0), 6, 30));
    }

    @Test public void spokenTimeIsTwelveHour() {
        assertEquals("7:05 AM", DailyBriefing.spokenTime(7, 5));
        assertEquals("12:00 PM", DailyBriefing.spokenTime(12, 0));
        assertEquals("12:30 AM", DailyBriefing.spokenTime(0, 30));
        assertEquals("9:00 PM", DailyBriefing.spokenTime(21, 0));
    }

    @Test public void endsWithTheHeadlines() {
        org.junit.Assert.assertEquals("Good morning. In the news: Rain in Hyderabad. Markets up.",
                DailyBriefing.withNews("Good morning.", java.util.Arrays.asList("Rain in Hyderabad", "Markets up")));
        org.junit.Assert.assertEquals("Good morning.", DailyBriefing.withNews("Good morning.", java.util.Collections.emptyList()));
    }
}
