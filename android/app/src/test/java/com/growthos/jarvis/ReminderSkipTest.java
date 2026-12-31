package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.TimeZone;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Skipping, pausing and moving a reminder that repeats. */
public class ReminderSkipTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 24); // a Thursday
    private final TimeZone was = TimeZone.getDefault();

    @Before public void zone() { TimeZone.setDefault(IST); }
    @After public void back() { TimeZone.setDefault(was); }

    private static long at(int mo, int d, int h) { return LocalDateTime.of(mo == 1 ? 2027 : 2026, mo, d, h, 0).atZone(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli(); }
    private static JSONObject daily(long at, String clock) throws Exception { return new JSONObject().put("id", "a").put("text", "take medicine").put("at", at).put("repeat", "daily").put("clock", clock).put("zone", "Asia/Kolkata"); }
    private static String payload(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.target + "|" + c.message; }

    @Test public void heard() {
        assertEquals("moto14:remskip|skip|tomorrow|gym", payload("skip my gym reminder tomorrow"));
        assertEquals("moto14:remskip|skip|this time|gym", payload("skip my gym reminder"));
        assertEquals("moto14:remskip|skip|for a week|gym", payload("pause my gym reminder for a week"));
        assertEquals("moto14:remskip|skip|until monday|*", payload("pause all my reminders until monday"));
        LocalDate later = LocalDate.now().plusDays(20);
        String month = later.getMonth().getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH).toLowerCase();
        assertEquals("moto14:remskip|skip|until " + later + "|gym", payload("pause my gym reminder until " + later.getDayOfMonth() + " " + month));
        assertEquals("moto14:remskip|skip|tomorrow|medicine", payload("don't remind me about medicine tomorrow"));
        assertEquals("moto14:remskip|skip|tomorrow|medicine", payload("kal medicine wala reminder mat dena"));
        assertEquals("moto14:remskip|skip|tomorrow|gym", payload("repu gym reminder vaddu"));
        assertEquals("moto14:remskip|on||gym", payload("resume my gym reminder"));
        assertEquals("REMINDER_DELETE", VoiceCommand.parse("don't remind me about the bank").type.name());
        assertEquals("REMINDER_PLAN", VoiceCommand.parse("remind me to skip lunch tomorrow").type.name());
        for (String s : new String[]{"skip this song", "pause the music", "resume", "mute reminders", "skip the ad"}) assertNull(s, ReminderSkip.parse(s));
    }

    @Test public void thisMonth() {
        assertEquals("moto14:remskip|skip|this month|rent", payload("skip my rent reminder this month"));
        assertArrayEquals(new LocalDate[]{TODAY, LocalDate.of(2026, 12, 31)}, ReminderSkip.days("this month", TODAY, TODAY));
    }

    @Test public void whichDays() {
        assertArrayEquals(new LocalDate[]{TODAY, TODAY.plusDays(6)}, ReminderSkip.days("for a week", TODAY, TODAY));
        assertArrayEquals(new LocalDate[]{TODAY, TODAY.plusDays(3)}, ReminderSkip.days("until monday", TODAY, TODAY));
        assertArrayEquals(new LocalDate[]{TODAY.plusDays(4), TODAY.plusDays(4)}, ReminderSkip.days("this time", TODAY, TODAY.plusDays(4)));
        assertArrayEquals(new LocalDate[]{TODAY, LocalDate.of(2027, 1, 4)}, ReminderSkip.days("until the 5th", TODAY, TODAY));
        assertArrayEquals("\"until 5 january\"", new LocalDate[]{TODAY, LocalDate.of(2027, 1, 4)}, ReminderSkip.days("until 2027-01-05", TODAY, TODAY));
        assertNull(ReminderSkip.days("", TODAY, TODAY));
        assertNull(ReminderSkip.days("for 900 days", TODAY, TODAY));
    }

    @Test public void staysQuietThenGoesOn() throws Exception {
        long now = at(12, 24, 10);
        JSONObject r = daily(at(12, 24, 20), "20:00");
        ReminderSkip.add(r, TODAY.plusDays(1), TODAY.plusDays(1), now, IST); // tomorrow only: today still rings
        assertEquals(at(12, 24, 20), r.getLong("at"));
        assertEquals(at(12, 26, 20), ClockTimes.nextFor(r, r.getLong("at"), IST));
        ReminderSkip.add(r, TODAY, TODAY.plusDays(6), now, IST);
        assertEquals(at(12, 31, 20), r.getLong("at"));
        assertEquals(", paused until Thursday 31 December", ReminderSkip.note(r, now, IST));
        assertEquals(-1, ClockTimes.retimed(r, now, IST)); // a restart keeps it quiet
        JSONObject water = new JSONObject().put("at", at(12, 24, 11)).put("repeat", "every:60");
        ReminderSkip.add(water, TODAY, TODAY.plusDays(1), now, IST);
        assertEquals(at(12, 26, 8), water.getLong("at"));
    }

    @Test public void ringsOnThatDay() throws Exception {
        JSONObject gym = new JSONObject().put("at", at(12, 28, 18)).put("repeat", "weekly").put("clock", "18:00").put("weekday", 1);
        assertFalse(ReminderSkip.ringsIn(gym, new LocalDate[]{TODAY.plusDays(1), TODAY.plusDays(1)}, at(12, 24, 10), IST));
        assertTrue(ReminderSkip.ringsIn(gym, new LocalDate[]{TODAY.plusDays(11), TODAY.plusDays(11)}, at(12, 24, 10), IST));
    }

    @Test public void movedJustOnceRingsOnceThatDay() throws Exception {
        long now = at(12, 24, 6);
        JSONObject r = ReminderMove.once(daily(at(12, 24, 8), "08:00"), "medicine|07:00||0|once".split("\\|", -1), now);
        assertEquals(at(12, 24, 7), r.getLong("at"));
        assertEquals(-1, ClockTimes.retimed(r, now, IST)); // a restart keeps the moved ring
        assertEquals(at(12, 25, 8), ClockTimes.nextFor(r, r.getLong("at"), IST)); // not 8 AM the same day too
        JSONObject door = ReminderMove.once(daily(at(12, 25, 21), "21:00"), "door|10:00||1".split("\\|", -1), at(12, 24, 22));
        assertEquals(at(12, 25, 22), door.getLong("at")); // a 9 PM reminder at "10" is 10 PM
    }

    @Test public void changedFromNowOn() throws Exception {
        long now = at(12, 24, 10);
        JSONObject r = ReminderMove.always(daily(at(12, 25, 8), "08:00"), "medicine|11:00||0".split("\\|", -1), now, IST);
        assertEquals(at(12, 25, 11), r.getLong("at")); // it already rang today
        assertEquals(at(12, 26, 11), ClockTimes.nextFor(r, r.getLong("at"), IST));
        JSONObject gym = new JSONObject().put("at", at(12, 28, 18)).put("repeat", "weekly").put("clock", "18:00").put("weekday", 1);
        assertEquals(at(12, 29, 19), ReminderMove.always(gym, "gym|07:00||wd:2".split("\\|", -1), now, IST).getLong("at"));
        JSONObject rent = new JSONObject().put("at", at(1, 5, 9)).put("repeat", "monthly:5").put("clock", "09:00");
        assertEquals(at(1, 10, 9), ReminderMove.always(rent, "rent|||dom:10".split("\\|", -1), now, IST).getLong("at"));
        assertNull(ReminderMove.always(daily(at(12, 25, 8), "08:00"), "medicine|||wd:2".split("\\|", -1), now, IST));
        assertArrayEquals(new int[]{13, 0}, ReminderMove.hour("11:00", "01:00", ""));
    }

    @Test public void movesHeard() {
        assertEquals("moto14:remmove|gym|||wd:2", payload("move my gym reminder to tuesday"));
        assertEquals("moto14:remmove|rent|||dom:10", payload("change my rent reminder to the 10th"));
        assertEquals("moto14:remmove|medicine|07:00|am|0", payload("medicine wala reminder subah 7 baje kar do"));
        assertEquals("moto14:remmove|gym|07:00||0", payload("gym reminder 7 gantalaku marchu"));
        assertEquals("moto14:remmove|medicine|06:00|pm|0|always", payload("move my medicine reminder to 6 pm from now on"));
        assertEquals("moto14:remmove|medicine|10:00||0|once", payload("move my medicine reminder to 10 just this once"));
        assertTrue(ReminderMove.justOnce(Arrays.asList("no just this once")));
        assertFalse(ReminderMove.justOnce(Arrays.asList("yes")));
    }
}
