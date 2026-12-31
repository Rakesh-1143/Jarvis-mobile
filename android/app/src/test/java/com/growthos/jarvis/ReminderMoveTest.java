package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

import org.json.JSONObject;
import org.junit.Test;

/** "move my 5 pm reminder to 6", "change my reminder about the gas bill to 7 pm", "push my call ravi reminder to tomorrow at 9". */
public class ReminderMoveTest {
    private static String payload(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + c.message; }

    private static long at(int day, int h, int mi) {
        Calendar c = Calendar.getInstance();
        c.set(2026, Calendar.DECEMBER, day, h, mi, 0); c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    @Test public void heard() {
        assertEquals("INFO|moto14:remmove|at:17:00|06:00||0", payload("move my 5 pm reminder to 6"));
        assertEquals("INFO|moto14:remmove|the gas bill|07:00|pm|0", payload("change my reminder about the gas bill to 7 pm"));
        assertEquals("INFO|moto14:remmove|call ravi|09:00||1", payload("push my call ravi reminder to tomorrow at 9"));
        assertEquals("INFO|moto14:remmove|call amma|08:30|pm|0", payload("reschedule my reminder to call amma to 8:30 pm"));
        assertEquals("REMINDER", VoiceCommand.parse("remind me to move the car at 5").type.name());
        assertNull(ReminderMove.parse("move my car"));
    }

    @Test public void staysInTheSameHalfOfTheDay() {
        long now = at(15, 10, 0);
        assertEquals(at(15, 18, 0), ReminderMove.newAt(at(15, 17, 0), "06:00", "", false, now)); // 5 PM -> 6 PM
        assertEquals(at(15, 11, 0), ReminderMove.newAt(at(15, 10, 30), "11:00", "", false, now)); // 10:30 AM -> 11 AM
        assertEquals(at(15, 19, 0), ReminderMove.newAt(at(15, 17, 0), "07:00", "pm", false, now));
        assertEquals(at(16, 9, 0), ReminderMove.newAt(at(15, 17, 0), "09:00", "", true, now)); // tomorrow at 9 is the morning
        assertEquals(at(16, 16, 0), ReminderMove.newAt(at(15, 10, 30), "04:00", "", true, now));
    }

    @Test public void passedTimeGoesToTheNextOne() {
        long now = at(15, 20, 0);
        assertEquals(at(16, 7, 0), ReminderMove.newAt(at(15, 21, 0), "07:00", "am", false, now));
        assertEquals(at(16, 18, 0), ReminderMove.newAt(at(15, 21, 0), "18:00", "", false, now));
    }

    @Test public void findsByWordsOrTime() throws Exception {
        long now = at(15, 10, 0);
        List<JSONObject> rs = new ArrayList<>();
        rs.add(new JSONObject().put("id", "a").put("text", "pay the gas bill").put("at", at(15, 17, 0)).put("repeat", "none"));
        rs.add(new JSONObject().put("id", "b").put("text", "call ravi").put("at", at(15, 19, 0)).put("repeat", "none"));
        assertEquals("a", ReminderMove.find(rs, "the gas bill", now).get(0).optString("id"));
        assertEquals("b", ReminderMove.find(rs, "at:19:00", now).get(0).optString("id"));
        assertEquals("a", ReminderMove.find(rs, "at:05:00;12h", now).get(0).optString("id"));
        assertEquals(0, ReminderMove.find(rs, "dentist", now).size());
    }

    @Test public void toAnotherDate() throws Exception {
        java.time.LocalDate today = java.time.LocalDate.now(), next = today.plusDays(40);
        String month = next.getMonth().getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH).toLowerCase(), on = next.getDayOfMonth() + " " + month;
        assertEquals("INFO|moto14:remmove|rent|||on:" + next, payload("move my rent reminder to " + on));
        assertEquals("INFO|moto14:remmove|rent|06:00|pm|on:" + next, payload("move my rent reminder to " + on + " at 6 pm"));
        assertEquals("INFO|moto14:remmove|rent|||on:" + next, payload("rent reminder " + on + " ko kar do"));
        assertEquals("INFO|moto14:remmove|gym|||1", payload("move my gym reminder to tomorrow"));
        assertEquals("INFO|moto14:remmove|gym|||1", payload("gym reminder repu marchu"));
        assertEquals("INFO|moto14:remmove|gym|||on:" + today.plusDays(2), payload("move my gym reminder to the day after tomorrow"));
        assertEquals("the day of a monthly one", "INFO|moto14:remmove|rent|||dom:10", payload("change my rent reminder to the 10th"));
        assertEquals("INFO|moto14:remmove|*|06:00||0", payload("move my reminder to 6"));
        assertEquals("INFO|moto14:remmove|*|||1", payload("move my reminder to tomorrow"));
        long now = at(15, 10, 0);
        JSONObject rent = new JSONObject().put("id", "a").put("text", "pay rent").put("at", at(15, 17, 0)).put("repeat", "none");
        assertEquals("its own clock time", at(28, 17, 0), ReminderMove.once(rent, "rent|||on:2026-12-28".split("\\|", -1), now).optLong("at"));
        assertEquals(at(28, 18, 30), ReminderMove.once(rent, "rent|06:30|pm|on:2026-12-28".split("\\|", -1), now).optLong("at"));
        assertEquals(at(16, 17, 0), ReminderMove.once(rent, "rent|||1".split("\\|", -1), now).optLong("at"));
        assertNull("a day that is over", ReminderMove.once(rent, "rent|||on:2026-12-10".split("\\|", -1), now));
        List<JSONObject> rs = new ArrayList<>(); rs.add(rent);
        assertEquals("a", ReminderMove.find(rs, "*", now).get(0).optString("id"));
    }

    /** The reminder or the alarm that was just set: "it" has no words to find it by. */
    @Test public void itByAnHour() {
        for (Object[] s : new Object[][]{{"postpone it by 1 hour", 60}, {"push it back 30 minutes", 30}, {"delay it by half an hour", 30}, {"extend it by 10 minutes", 10}, {"make it 1 hour later", 60}, {"make it 10 minutes earlier", -10},
                {"prepone it by 15 minutes", -15}, {"no move it 1 day later", 1440}, {"1 ghanta baad kar do", 60}, {"isko 1 ghanta aage karo", 60}, {"oka ganta tarvata ki marchu", 60}, {"oka ganta mundu pettu", -60}})
            assertEquals((String) s[0], (int) (Integer) s[1], ReminderMove.minutes((String) s[0]));
        for (String t : new String[]{"make it 10 minutes", "make it 7", "postpone it", "postpone it to 6", "move it to friday", "in 10 minutes call ravi", "postpone my alarm by 30 minutes"}) assertEquals(t, 0, ReminderMove.minutes(t));
    }

    @Test public void byAnHour() throws Exception {
        assertEquals("INFO|moto14:remmove|call priya|||by:60", payload("postpone my call priya reminder by 1 hour"));
        assertEquals("INFO|moto14:remmove|call priya|||by:-30", payload("bring my call priya reminder forward by 30 minutes"));
        assertEquals("INFO|moto14:remmove|gym|||by:-60", payload("prepone my gym reminder by an hour"));
        assertEquals("INFO|moto14:remmove|ravi|||by:2880", payload("push the ravi reminder by 2 days"));
        assertEquals("INFO|moto14:remmove|pay rent|||by:30", payload("delay my reminder to pay rent by half an hour"));
        assertEquals("INFO|moto14:remmove|*|||by:15", payload("postpone my reminder by 15 minutes"));
        assertEquals("INFO|moto14:remmove|gym|||by:60", payload("gym wala reminder 1 ghanta aage karo"));
        assertEquals("INFO|moto14:remmove|gym|||by:-60", payload("gym reminder 1 ganta mundu pettu"));
        long now = at(15, 10, 0);
        JSONObject call = new JSONObject().put("id", "a").put("text", "call priya").put("at", at(15, 17, 0)).put("repeat", "none");
        assertEquals(at(15, 18, 0), ReminderMove.once(call, "call|||by:60".split("\\|", -1), now).optLong("at"));
        assertEquals(at(15, 16, 30), ReminderMove.once(call, "call|||by:-30".split("\\|", -1), now).optLong("at"));
        assertEquals(at(17, 17, 0), ReminderMove.once(call, "call|||by:2880".split("\\|", -1), now).optLong("at"));
        JSONObject daily = new JSONObject().put("id", "d").put("text", "gym").put("at", at(16, 7, 0)).put("repeat", "daily").put("clock", "07:00");
        JSONObject once = ReminderMove.once(daily, "gym|||by:60".split("\\|", -1), now);
        assertEquals("just this once", at(16, 8, 0), once.optLong("at"));
        assertEquals("then as before", at(17, 7, 0), ClockTimes.nextFor(once, once.getLong("at"), java.util.TimeZone.getDefault()));
        assertEquals("from now on", "06:30", ReminderMove.always(daily, "gym|||by:-30|always".split("\\|", -1), now, java.util.TimeZone.getDefault()).optString("clock"));
    }

    @Test public void oneOnALaterDayIsFoundByItsTime() throws Exception {
        long now = at(15, 10, 0);
        List<JSONObject> rs = new ArrayList<>();
        rs.add(new JSONObject().put("id", "sat").put("text", "bank").put("at", at(19, 17, 0)).put("repeat", "none"));
        assertEquals("sat", ReminderMove.find(rs, "at:17:00", now).get(0).optString("id"));
        rs.add(new JSONObject().put("id", "today").put("text", "call").put("at", at(15, 17, 0)).put("repeat", "none"));
        assertEquals("the one today wins", "today", ReminderMove.find(rs, "at:17:00", now).get(0).optString("id"));
        assertEquals(1, ReminderMove.find(rs, "at:17:00", now).size());
    }
}
