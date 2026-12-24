package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.TimeZone;
import org.json.JSONObject;
import org.junit.Test;

/** Reminders on weekdays, chosen days, every few days, weeks or months, and the second Saturday. */
public class MoreRepeatsTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 24, 10, 0); // a Thursday

    private static long at(int y, int mo, int d, int h, int mi) { return LocalDateTime.of(y, mo, d, h, mi).atZone(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli(); }

    private static void plan(String said, String spec, String task) { assertArrayEquals(said, new String[]{"REMINDER_PLAN", spec, task}, MoreRepeats.parse(said, NOW)); }

    @Test public void chosenDays() {
        plan("remind me every weekday at 8 am to take lunch", "on:12345 08:00", "take lunch");
        plan("remind me at 8 am every weekday to take lunch", "on:12345 08:00", "take lunch");
        plan("set a reminder every weekday morning to take vitamins", "on:12345 08:00", "take vitamins");
        plan("remind me every monday and thursday at 6 pm to go to the gym", "on:14 18:00", "go to the gym");
        plan("remind me on mondays wednesdays and fridays at 6 am to run", "on:135 06:00", "run");
        plan("remind me on every monday wednesday friday at 6 to swim", "on:135 18:00", "swim");
        plan("remind me on monday and thursday to call ravi", "on:14 09:00", "call ravi");
        plan("remind me to clean the room every weekend", "on:67 09:00", "clean the room");
        plan("remind me every day except sunday at 7 am to walk", "on:123456 07:00", "walk");
        plan("remind me every weekday except friday at 9 to call ravi", "on:1234 09:00", "call ravi");
        plan("har somvar aur guruvar shaam 6 baje gym jana yaad dilana", "on:14 18:00", "gym jana");
        plan("sunday chhod ke roz subah 6 baje yoga karna yaad dilana", "on:123456 06:00", "yoga karna");
    }

    @Test public void everyFew() {
        plan("remind me every 3 months to change the water filter", "each3m:2027-03-24 09:00", "change the water filter");
        plan("remind me every 3 months on the 5th to pay the insurance", "each3m:2027-01-05 09:00", "pay the insurance");
        plan("remind me every 2 weeks starting tomorrow to clean the ac filter", "each2w:2026-12-25 09:00", "clean the ac filter");
        plan("remind me every 2 weeks on friday to pay the maid", "each2w:2026-12-25 09:00", "pay the maid");
        plan("remind me every alternate monday to put out the bins", "each2w:2026-12-28 09:00", "put out the bins");
        plan("remind me every other day at 8 pm to water the plants", "each2d:2026-12-24 20:00", "water the plants"); // still ahead today
        plan("remind me every other day to water the plants", "each2d:2026-12-25 09:00", "water the plants");
        plan("har teen mahine mein filter badalna yaad dilana", "each3m:2027-03-24 09:00", "filter badalna");
        plan("prati moodu nelalaki filter marchali ani gurthu cheyyi", "each3m:2027-03-24 09:00", "filter marchali");
    }

    @Test public void secondSaturday() {
        plan("remind me on the 2nd saturday of every month at 11 am to visit the bank", "nth:2:6 11:00", "visit the bank");
        plan("remind me on the 2nd and 4th saturday of every month to go to the bank", "nth:24:6 09:00", "go to the bank");
        plan("remind me on the last friday of every month to send the report", "nth:5:5 09:00", "send the report");
    }

    @Test public void leavesTheRest() {
        for (String s : new String[]{"remind me every day at 9 to walk", "remind me every monday at 10 to call ravi", "remind me on the 5th of every month to pay rent", "remind me every 2 hours to drink water",
                "remind me on the first monday to call ravi", "remind me on monday to call ravi", "remind me in 3 days to pay rent", "send ravi a message every weekday at 8 saying hi",
                "remind me every 2 weeks from 5 january to pay the maid", "what are my reminders"}) assertNull(s, MoreRepeats.parse(s, NOW));
        assertEquals("on:12345 08:00", VoiceCommand.parse("remind me every weekday at 8 am to take lunch").target);
        assertEquals("on:12345 08:00||take my tablet", VoiceCommand.parse("remind me every weekday at 8 to take my tablet until i do it").message);
    }

    @Test public void nextTimes() {
        long now = at(2026, 12, 24, 10, 0);
        assertEquals(at(2026, 12, 25, 8, 0), MoreRepeats.next("on:12345", "08:00", now, IST));
        assertEquals(at(2026, 12, 28, 8, 0), MoreRepeats.next("on:12345", "08:00", at(2026, 12, 25, 8, 0), IST)); // Friday to Monday
        assertEquals(at(2026, 12, 24, 18, 0), MoreRepeats.next("on:14", "18:00", now, IST));
        assertEquals(at(2027, 3, 31, 9, 0), MoreRepeats.next("each3m:2026-12-31", "09:00", at(2026, 12, 31, 9, 0), IST));
        assertEquals(at(2027, 2, 28, 9, 0), MoreRepeats.next("each1m:2026-12-31", "09:00", at(2027, 1, 31, 9, 0), IST));
        assertEquals(at(2027, 3, 31, 9, 0), MoreRepeats.next("each1m:2026-12-31", "09:00", at(2027, 2, 28, 9, 0), IST)); // back on the 31st
        assertEquals(at(2026, 12, 26, 20, 0), MoreRepeats.next("each2d:2026-12-24", "20:00", at(2026, 12, 24, 20, 0), IST));
        assertEquals(at(2027, 1, 9, 9, 0), MoreRepeats.next("nth:24:6", "09:00", at(2026, 12, 26, 9, 0), IST)); // 26 Dec is the fourth Saturday
        assertEquals(at(2026, 12, 25, 9, 0), MoreRepeats.next("nth:5:5", "09:00", now, IST));
    }

    @Test public void savedAndSaid() throws Exception {
        assertEquals("every weekday", MoreRepeats.name("on:12345"));
        assertEquals("every Monday, Wednesday and Friday", MoreRepeats.name("on:135"));
        assertEquals("every day except Sunday", MoreRepeats.name("on:123456"));
        assertEquals("every 3 months", MoreRepeats.name("each3m:2026-12-24"));
        assertEquals("on the second and fourth Saturday of every month", MoreRepeats.name("nth:24:6"));
        assertEquals("on:14", Reminders.repeatOf("on:14 18:00"));
        assertFalse(MoreRepeats.is("on:0"));
        JSONObject r = new JSONObject().put("at", at(2026, 12, 25, 8, 0)).put("repeat", "on:12345");
        assertTrue(ClockTimes.repeats(r));
        assertEquals(at(2026, 12, 28, 8, 0), ClockTimes.nextFor(r, r.getLong("at"), IST));
        assertEquals(LocalDate.of(2027, 1, 31), MoreRepeats.onThe(31, LocalDate.of(2027, 1, 1)));
        assertNull(MoreRepeats.onThe(32, LocalDate.of(2027, 1, 1)));
    }
}
