package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Calendar;
import java.util.TimeZone;
import org.json.JSONObject;
import org.junit.Test;

/** Repeating reminders, the briefing and time automations keep their clock time across travel and daylight saving. */
public class ClockTimesTest {
    private static final TimeZone KOLKATA = TimeZone.getTimeZone("Asia/Kolkata"), LONDON = TimeZone.getTimeZone("Europe/London"),
            NEW_YORK = TimeZone.getTimeZone("America/New_York");
    private static final long HOUR = 3_600_000L;

    private static long at(TimeZone tz, int year, int month, int day, int hour, int minute) {
        Calendar c = Calendar.getInstance(tz); c.clear(); c.set(year, month, day, hour, minute, 0); return c.getTimeInMillis();
    }
    private static String local(long ms, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz); c.setTimeInMillis(ms);
        return String.format("%d-%02d-%02d %02d:%02d dow%d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), ClockTimes.weekdayOf(ms, tz));
    }
    private static JSONObject item(String repeat, long at) throws Exception {
        return new JSONObject().put("id", "voice-1").put("text", "drink water").put("at", at).put("repeat", repeat);
    }

    @Test public void savedItemsGetTheirClockTimeFromTheFirstTime() throws Exception {
        JSONObject daily = item("daily", at(KOLKATA, 2026, Calendar.DECEMBER, 12, 9, 0));
        assertTrue(ClockTimes.ensure(daily, KOLKATA));
        assertEquals("09:00", daily.getString("clock"));
        assertFalse(daily.has("weekday"));
        assertFalse(ClockTimes.ensure(daily, LONDON)); // already has one: kept
        assertEquals("09:00", daily.getString("clock"));

        JSONObject weekly = item("weekly", at(KOLKATA, 2026, Calendar.DECEMBER, 14, 18, 30)); // a Monday
        ClockTimes.ensure(weekly, KOLKATA);
        assertEquals("18:30", weekly.getString("clock"));
        assertEquals(1, weekly.getInt("weekday"));

        JSONObject once = item("none", at(KOLKATA, 2026, Calendar.DECEMBER, 12, 9, 0));
        assertFalse(ClockTimes.ensure(once, KOLKATA)); // one-time reminders need no clock time
        assertFalse(once.has("clock"));
        assertEquals(-1, ClockTimes.nextFor(once, 0, KOLKATA));
        // A caller's own clock time is kept as given.
        JSONObject given = item("daily", at(KOLKATA, 2026, Calendar.DECEMBER, 12, 9, 0)).put("clock", "07:05");
        ClockTimes.ensure(given, KOLKATA);
        assertEquals("07:05", given.getString("clock"));
    }

    @Test public void travelFromKolkataToLondonKeepsNineAm() throws Exception {
        long first = at(KOLKATA, 2026, Calendar.DECEMBER, 12, 9, 0);
        JSONObject r = item("daily", first);
        ClockTimes.ensure(r, KOLKATA);
        long now = at(LONDON, 2026, Calendar.DECEMBER, 11, 20, 0); // landed in London on the evening of the 11th
        assertEquals(-1, ClockTimes.retimed(r, now, KOLKATA)); // same zone: nothing moves
        long moved = ClockTimes.retimed(r, now, LONDON);
        assertEquals("2026-12-12 09:00 dow6", local(moved, LONDON));
        assertEquals(first + 5 * HOUR + 30 * 60_000L, moved); // 5½ hours later than 9 AM Kolkata
        // And it keeps going at 9 AM London after it fires.
        r.put("at", moved);
        assertEquals("2026-12-13 09:00 dow7", local(ClockTimes.nextFor(r, moved, LONDON), LONDON));
        // Far west (Los Angeles): still 9 AM on the 12th there, not the 11th.
        JSONObject west = item("daily", first);
        ClockTimes.ensure(west, KOLKATA);
        TimeZone la = TimeZone.getTimeZone("America/Los_Angeles");
        assertEquals("2026-12-12 09:00 dow6", local(ClockTimes.retimed(west, at(la, 2026, Calendar.DECEMBER, 11, 10, 0), la), la));
        // Without a saved zone it goes to its next clock time from now.
        JSONObject noZone = item("daily", first).put("clock", "09:00");
        assertEquals("2026-12-12 09:00 dow6", local(ClockTimes.retimed(noZone, now, LONDON), LONDON));
        // Saving stamps the zone its time was worked out in.
        ClockTimes.stamp(noZone, KOLKATA);
        assertEquals("Asia/Kolkata", noZone.getString("zone"));
        ClockTimes.place(noZone, moved, LONDON);
        assertEquals("Europe/London", noZone.getString("zone"));
        assertEquals(moved, noZone.getLong("at"));
        // Due or firing right now: left alone, it moves on when it fires.
        assertEquals(-1, ClockTimes.retimed(r, moved + 1, LONDON));
    }

    @Test public void daylightSavingChangeKeepsNineAm() throws Exception {
        // US clocks go forward on Sunday 8 March 2026: the day is 23 hours long.
        long saturday = at(NEW_YORK, 2026, Calendar.MARCH, 7, 9, 0);
        JSONObject r = item("daily", saturday);
        ClockTimes.ensure(r, NEW_YORK);
        long sunday = ClockTimes.nextFor(r, saturday, NEW_YORK);
        assertEquals("2026-03-08 09:00 dow7", local(sunday, NEW_YORK));
        assertEquals(23 * HOUR, sunday - saturday); // a fixed 24-hour step would have said 10 AM
        // And back in November (a 25-hour day).
        long octEnd = at(NEW_YORK, 2026, Calendar.OCTOBER, 31, 9, 0);
        assertEquals("2026-11-01 09:00 dow7", local(ClockTimes.nextFor(r, octEnd, NEW_YORK), NEW_YORK));
        // A weekly one across the change keeps its weekday and 9 AM.
        JSONObject w = item("weekly", at(NEW_YORK, 2026, Calendar.MARCH, 2, 9, 0)); // Monday
        ClockTimes.ensure(w, NEW_YORK);
        long next = ClockTimes.nextFor(w, at(NEW_YORK, 2026, Calendar.MARCH, 2, 9, 0), NEW_YORK);
        assertEquals("2026-03-09 09:00 dow1", local(next, NEW_YORK));
        assertEquals(7 * 24 * HOUR - HOUR, next - at(NEW_YORK, 2026, Calendar.MARCH, 2, 9, 0));
    }

    @Test public void weeklyKeepsItsWeekday() throws Exception {
        JSONObject r = item("weekly", at(KOLKATA, 2026, Calendar.DECEMBER, 14, 10, 0)); // Monday 10 AM
        ClockTimes.ensure(r, KOLKATA);
        long now = at(KOLKATA, 2026, Calendar.DECEMBER, 14, 10, 0);
        assertEquals("2026-12-21 10:00 dow1", local(ClockTimes.nextFor(r, now, KOLKATA), KOLKATA));
        // From mid-week it still lands on the Monday.
        assertEquals("2026-12-21 10:00 dow1", local(ClockTimes.nextFor(r, at(KOLKATA, 2026, Calendar.DECEMBER, 17, 8, 0), KOLKATA), KOLKATA));
        // After travel to London on Saturday it is Monday 10 AM London, not Monday 4:30 AM.
        long sat = at(LONDON, 2026, Calendar.DECEMBER, 12, 12, 0);
        long moved = ClockTimes.retimed(r, sat, LONDON);
        assertEquals("2026-12-14 10:00 dow1", local(moved, LONDON));
    }

    @Test public void oneThatStartsLaterStillStartsThenAfterTravel() throws Exception {
        // Daily from next Thursday at 9: travel today must not pull it forward to tomorrow.
        long start = at(KOLKATA, 2026, Calendar.DECEMBER, 17, 9, 0);
        JSONObject r = item("daily", start);
        ClockTimes.ensure(r, KOLKATA);
        long moved = ClockTimes.retimed(r, at(LONDON, 2026, Calendar.DECEMBER, 11, 12, 0), LONDON);
        assertEquals("2026-12-17 09:00 dow4", local(moved, LONDON));
    }

    @Test public void legacyItemWithoutClockTime() throws Exception {
        // Saved before clock times were kept: on its first reschedule it takes its clock time from its saved time.
        long saved = at(KOLKATA, 2026, Calendar.DECEMBER, 12, 7, 15);
        JSONObject r = item("daily", saved);
        long next = ClockTimes.nextFor(r, saved, KOLKATA);
        assertEquals("07:15", r.getString("clock"));
        assertEquals("2026-12-13 07:15 dow7", local(next, KOLKATA));
        // A time zone change before it had one leaves it as it was (its saved time was worked out in the old zone).
        JSONObject old = item("weekly", saved);
        assertEquals(-1, ClockTimes.retimed(old, saved - HOUR, LONDON));
        assertFalse(old.has("clock"));
        // A weekly one without a weekday gets the weekday of its saved time.
        JSONObject w = item("weekly", saved).put("clock", "07:15");
        assertEquals("2026-12-19 07:15 dow6", local(ClockTimes.nextFor(w, saved, KOLKATA), KOLKATA));
        assertEquals(6, w.getInt("weekday"));
    }

    @Test public void nextIsStrictlyLaterAndHandlesTheSkippedHour() {
        long nine = at(KOLKATA, 2026, Calendar.DECEMBER, 12, 9, 0);
        assertEquals(nine, ClockTimes.next("09:00", 0, nine - 1, KOLKATA));
        assertEquals(nine + 24 * HOUR, ClockTimes.next("09:00", 0, nine, KOLKATA));
        // 2:30 AM doesn't exist in New York on 8 March 2026; the next days are 2:30 again.
        long sat = at(NEW_YORK, 2026, Calendar.MARCH, 7, 2, 30);
        long sun = ClockTimes.next("02:30", 0, sat, NEW_YORK);
        assertEquals("2026-03-08 03:30 dow7", local(sun, NEW_YORK));
        assertEquals("2026-03-09 02:30 dow1", local(ClockTimes.next("02:30", 0, sun, NEW_YORK), NEW_YORK));
        assertFalse(ClockTimes.validClock("25:00"));
        assertFalse(ClockTimes.validClock("9:00"));
        assertTrue(ClockTimes.validClock("23:59"));
    }
}
