package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDateTime;
import java.time.ZoneId;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/** "Delete today's reminder": the ones that ring that day, not one with the word "today" in it. */
public class ReminderDayTest {
    private static long at(int day, int hour) { return LocalDateTime.of(2026, 12, day, hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); }
    private static final long NOW = at(24, 12); // a Thursday

    private static JSONArray set() throws Exception {
        return new JSONArray().put(one("call priya", at(24, 21), "none")).put(one("take medicine", at(25, 8), "daily")).put(one("pay rent", at(28, 9), "weekly")).put(one("buy cake", at(24, 9), "none")).put(one("buy flowers", at(25, 9), "none"));
    }

    private static JSONObject one(String text, long at, String repeat) throws Exception { return new JSONObject().put("id", "r" + at).put("text", text).put("at", at).put("repeat", repeat); }

    private static String on(String words) throws Exception {
        StringBuilder b = new StringBuilder();
        for (JSONObject o : ReminderDay.on(set(), ReminderDay.of(words), NOW)) b.append(b.length() == 0 ? "" : ", ").append(o.getString("text"));
        return b.toString();
    }

    @Test public void theDayAndTheOtherWords() {
        assertEquals("today|", String.join("|", ReminderDay.of("today's")));
        assertEquals("today|", String.join("|", ReminderDay.of("today ka")));
        assertEquals("today|", String.join("|", ReminderDay.of("mera today")));
        assertEquals("tomorrow|call", String.join("|", ReminderDay.of("tomorrow's call")));
        assertEquals("friday|gym", String.join("|", ReminderDay.of("friday gym")));
        assertEquals("monday|", String.join("|", ReminderDay.of("somvar ka")));
        assertNull(ReminderDay.of("call priya"));
        assertNull(ReminderDay.of("kalyan"));
    }

    @Test public void thoseThatRingThatDay() throws Exception {
        assertEquals("this morning's has rung already", "call priya", on("today's"));
        assertEquals("take medicine, buy flowers", on("tomorrow's"));
        assertEquals("buy flowers", on("tomorrow's flowers"));
        assertEquals("take medicine, buy flowers", on("friday"));
        assertEquals("pay rent", on("monday"));
        assertEquals("", on("sunday"));
    }

    @Test public void aRepeatingOneIsOnlyQuietThatDay() throws Exception {
        assertTrue(ReminderDay.stays(one("take medicine", at(25, 8), "daily"), "tomorrow"));
        assertTrue(ReminderDay.stays(one("take medicine", at(25, 8), "daily"), "friday"));
        assertTrue(ReminderDay.stays(one("pay rent", at(28, 9), "weekly"), "today"));
        assertFalse("the Monday reminder is the weekly one", ReminderDay.stays(one("pay rent", at(28, 9), "weekly"), "monday"));
        assertFalse(ReminderDay.stays(one("call priya", at(24, 21), "none"), "today"));
    }

    @Test public void howItIsSaid() {
        for (String t : new String[]{"cancel today's reminders", "delete all of today's reminders", "delete my reminders for today", "aaj ke reminders hatao"}) {
            VoiceCommand v = VoiceCommand.parse(t);
            assertEquals(t, "REMINDER_DELETE today each", v.type + " " + v.target + " " + v.message);
        }
        for (String[] s : new String[][]{{"aaj ka reminder hatao", "today"}, {"kal ka reminder hatao", "tomorrow"}, {"repati reminder teesey", "tomorrow"}, {"delete today's reminder", "today"}, {"aaj ka reminder cancel karo", "today"}, {"kal ka gym ka reminder hatao", "tomorrow gym"}}) {
            VoiceCommand v = VoiceCommand.parse(s[0]);
            assertEquals(s[0], VoiceCommand.Type.REMINDER_DELETE, v.type);
            assertEquals(s[0], s[1], String.join(" ", ReminderDay.of(v.target)).trim());
        }
        assertNull(ReminderDay.all("cancel all medicine reminders"));
        assertNull(ReminderDay.all("cancel all reminders"));
    }
}
