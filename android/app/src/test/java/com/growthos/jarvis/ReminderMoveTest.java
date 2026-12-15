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
}
