package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.TimeZone;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** The first and the last day of a reminder that comes back: "for 5 days", "until march", "from tomorrow", "until 8 pm". */
public class RepeatSpanTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 24); // a Thursday
    private final TimeZone was = TimeZone.getDefault();

    @Before public void zone() { TimeZone.setDefault(IST); }
    @After public void back() { TimeZone.setDefault(was); }

    private static long at(int y, int mo, int d, int h) { return LocalDateTime.of(y, mo, d, h, 0).atZone(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli(); }

    private static String read(String said) {
        VoiceCommand c = RemindWords.read(said, TODAY, s -> VoiceCommand.parse(s));
        return c == null ? "none" : c.target + "|" + c.message + "|" + c.when;
    }

    @Test public void lastDay() {
        assertEquals("daily 20:00|take medicine|last:2026-12-28", read("remind me every day at 8 pm to take medicine for 5 days"));
        assertEquals("daily 09:00|take medicine|last:2026-12-28", read("remind me for 5 days to take medicine"));
        assertEquals("daily 21:00|take tablets|last:2026-12-28", read("remind me to take tablets for the next 5 days at 9 pm"));
        assertEquals("daily 09:00|take medicine|last:2026-12-28", read("remind me to take medicine for 5 days"));
        assertEquals("daily 09:00|walk|last:2027-03-01", read("remind me every day until march to walk"));
        assertEquals("weekly:1 09:00|call the bank|last:2027-01-05", read("remind me every monday until 5 january to call the bank"));
        assertEquals("daily 09:00|study|last:2026-12-27", read("remind me every day this week to study"));
        assertEquals("daily 09:00|save money|last:2026-12-31", read("remind me every day until the end of the month to save money"));
    }

    @Test public void firstDay() {
        assertEquals("daily 06:00|walk|from:2026-12-25", read("remind me every day from tomorrow at 6 am to walk"));
        assertEquals("daily 09:00|study|from:2026-12-28", read("remind me daily from monday to study"));
        assertEquals("daily 09:00|feed the dog|from:2027-01-05 last:2027-01-10", read("remind me every day from 5 january to 10 january to feed the dog"));
        assertEquals("weekly:1 09:00|clean the car|from:2026-12-28", read("remind me every week from monday to clean the car"));
        assertEquals("monthly:5 09:00|pay rent|from:2027-01-05", read("remind me every month from 5 january to pay rent"));
        assertEquals("each3m:2027-01-05 09:00|pay the insurance|from:2027-01-05", read("remind me every 3 months from 5 january to pay the insurance"));
    }

    @Test public void hindiAndTelugu() {
        assertEquals("daily 09:00|dawai|last:2026-12-28", read("5 din tak roz dawai yaad dilana"));
        assertEquals("weekly:1 09:00|gym|last:2027-03-01", read("march tak har somvar gym yaad dilana"));
        assertEquals("daily 07:00|walk|from:2026-12-28", read("somvar se har roz subah 7 baje walk yaad dilana"));
        assertEquals("daily 07:00|walk|last:2026-12-28", read("agle 5 din roz subah 7 baje walk yaad dilana"));
        assertEquals("daily 21:00|mandulu|last:2026-12-28", read("5 rojula patu roju ratri 9 ki mandulu gurthu chey"));
        assertEquals("daily 06:00|nadaka|from:2026-12-25", read("repati nunchi roju udayam 6 ki nadaka gurthu chey"));
        assertEquals("weekly:1 09:00|gym|last:2027-03-01", read("march varaku prati somavaram gym gurthu chey"));
        assertEquals("daily 09:00|mandulu|last:2026-12-28", read("naku 5 rojulu roju mandulu gurthu chey"));
    }

    @Test public void theDaysOfWhatToDoStayThere() {
        for (String s : new String[]{"remind me every month to book the hall for 3 days", "remind me every day at 9 to walk for 30 minutes", "remind me to go from home to office at 9 am every day", "remind me to book the hall for 3 days",
                "remind me on monday to pack for 3 days", "remind me every day from monday to friday at 8 am to take lunch", "har 5 din mein paudhe ko paani yaad dilana", "remind me at 5 to call ravi", "what are my reminders"}) assertEquals(s, "none", read(s));
    }

    @Test public void everyFewHoursEndsAtATime() {
        assertEquals("handy:every:2 hours end:" + at(2026, 12, 24, 20) + "|drink water|", read("remind me every 2 hours until 8 pm to drink water"));
        assertEquals("handy:every:1 hour end:" + at(2026, 12, 24, 3) + "|stretch|", read("remind me every hour for 3 hours to stretch")); // three hours from the start of the day
        assertEquals("handy:every:1 hour last:2026-12-25|drink water|", read("remind me every hour until friday to drink water"));
    }

    @Test public void keptAndOver() throws Exception {
        assertArrayEquals(new LocalDate[]{LocalDate.of(2027, 1, 4), LocalDate.of(2027, 2, 28)}, RepeatSpan.days("from:2027-01-04 last:2027-02-28"));
        assertArrayEquals(new LocalDate[]{null, null}, RepeatSpan.days(""));
        JSONObject r = new JSONObject().put("at", at(2026, 12, 24, 20)).put("repeat", "daily").put("clock", "20:00").put(RepeatSpan.LAST, "2026-12-25");
        assertEquals(at(2026, 12, 25, 20), ClockTimes.nextFor(r, r.getLong("at"), IST));
        assertEquals("nothing after its last day", -1, ClockTimes.nextFor(r, at(2026, 12, 25, 20), IST));
        assertEquals(" until tomorrow", RepeatSpan.note(r, at(2026, 12, 24, 10), IST));
        assertFalse(RepeatSpan.over(r, at(2026, 12, 25, 23), IST));
        assertTrue(RepeatSpan.over(r, at(2026, 12, 26, 1), IST));
        JSONObject water = new JSONObject().put("at", at(2026, 12, 24, 18)).put("repeat", "every:120").put(RepeatSpan.END, at(2026, 12, 24, 20));
        assertFalse(RepeatSpan.over(water, at(2026, 12, 24, 20), IST));
        assertTrue(RepeatSpan.over(water, at(2026, 12, 24, 22), IST));
        assertEquals(" until 8:00 PM", RepeatSpan.note(water, at(2026, 12, 24, 10), IST).replace("at ", ""));
        JSONObject later = new JSONObject().put("at", at(2026, 12, 28, 9)).put("repeat", "daily").put("clock", "09:00");
        assertEquals(" from Monday, 28 December", RepeatSpan.note(later, at(2026, 12, 24, 10), IST));
    }

    @Test public void saidBack() {
        VoiceCommand c = new VoiceCommand(VoiceCommand.Type.REMINDER_PLAN, "daily 06:00", "walk");
        c.when = "from:2026-12-25 last:2027-01-08";
        assertEquals(" from tomorrow until Friday, 8 January", RepeatSpan.words(c, TODAY));
        c.when = "";
        assertEquals("", RepeatSpan.words(c, TODAY));
    }

    @Test public void untilMyExamAsksTheDay() {
        VoiceCommand c = VoiceCommand.parse("remind me every day until my exam to study");
        AskUnclear.Ask a = RepeatSpan.ask("remind me every day until my exam to study", c);
        assertNotNull(a);
        assertEquals("Until which day, Boss?", a.question);
        LocalDate d = LocalDate.now().plusDays(40);
        String on = d.getDayOfMonth() + " " + d.getMonth().getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH).toLowerCase();
        assertEquals("remind me every day until " + on + " " + d.getYear() + " to study", a.complete(on));
        assertEquals("remind me every day to study", a.complete("always"));
        assertNull(a.complete("banana"));
        assertNull(RepeatSpan.ask("remind me every day to study", VoiceCommand.parse("remind me every day to study")));
    }

    @Test public void onTheRealPath() {
        VoiceCommand c = VoiceCommand.parse("remind me every day at 8 pm until 28 december to take medicine");
        assertEquals("REMINDER_PLAN daily 20:00 take medicine", c.type + " " + c.target + " " + c.message);
        assertTrue(c.when, c.when.startsWith("last:20"));
        assertEquals("", VoiceCommand.parse("remind me every day at 8 pm to take medicine").when);
    }
}
