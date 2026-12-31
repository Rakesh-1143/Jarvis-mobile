package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TimeZone;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Several reminders fit: Jarvis asks which one, and understands the answer. */
public class ReminderWhichTest {
    private final TimeZone was = TimeZone.getDefault();
    private final long now = at(24, 10, 0);

    @Before public void zone() { TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata")); }
    @After public void back() { TimeZone.setDefault(was); }

    private static long at(int d, int h, int mi) { return LocalDateTime.of(2026, 12, d, h, mi).atZone(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli(); }
    private static JSONObject r(String text, long at, String repeat) throws Exception { return new JSONObject().put("id", text).put("text", text).put("at", at).put("repeat", repeat); }
    private static List<JSONObject> calls() throws Exception { return Arrays.asList(r("call ravi kumar", at(26, 9, 0), "none"), r("call ravi", at(24, 17, 0), "none"), r("call priya", at(25, 20, 30), "daily")); }

    private String picked(boolean several, String... said) throws Exception {
        List<String> ids = new ArrayList<>();
        for (JSONObject o : ReminderWhich.pick(calls(), Arrays.asList(said), several, now)) ids.add(o.optString("id"));
        return String.join(", ", ids);
    }

    @Test public void asked() throws Exception {
        assertEquals("Boss, 3 reminders fit: call ravi, today at 5:00 PM; call priya, every day at 8:30 PM; and call ravi kumar, Saturday at 9:00 AM. Which one?", ReminderWhich.question(calls(), now));
        List<JSONObject> many = new ArrayList<>();
        for (int i = 0; i < 7; i++) many.add(r("job " + i, at(25, 9 + i, 0), "none"));
        assertEquals("and 2 more. Which one?", ReminderWhich.question(many, now).replaceFirst("(?s).*; (and \\d more)", "$1"));
    }

    @Test public void byItsWords() throws Exception {
        assertEquals("call priya", picked(false, "priya"));
        assertEquals("call priya", picked(false, "the priya one"));
        assertEquals("its own words, though another has them too", "call ravi", picked(false, "call ravi"));
        assertEquals("call ravi kumar", picked(false, "ravi kumar"));
        assertEquals("", picked(false, "ravi"));
    }

    @Test public void byItsTime() throws Exception {
        assertEquals("call ravi", picked(false, "the 5 pm one"));
        assertEquals("call priya", picked(false, "8:30"));
        assertEquals("call ravi kumar", picked(false, "the morning one"));
        assertEquals("call ravi kumar", picked(false, "subah wala"));
        assertEquals("call ravi", picked(false, "today's"));
        assertEquals("call priya", picked(false, "the one tomorrow"));
        assertEquals("call ravi kumar", picked(false, "saturday"));
        assertEquals("call priya", picked(false, "the daily one"));
    }

    @Test public void byItsPlace() throws Exception {
        assertEquals("call ravi", picked(false, "the first one"));
        assertEquals("call priya", picked(false, "2nd one"));
        assertEquals("call ravi kumar", picked(false, "last one"));
        assertEquals("call ravi", picked(false, "pehla wala"));
        assertEquals("call priya", picked(false, "rendodi"));
        assertEquals("call ravi", picked(false, "మొదటిది"));
    }

    @Test public void bothOnlyWhereSeveralCanBe() throws Exception {
        assertEquals("call ravi, call priya, call ravi kumar", picked(true, "all of them"));
        assertEquals("call ravi, call priya, call ravi kumar", picked(true, "sab"));
        assertEquals("", picked(false, "both"));
    }

    @Test public void noChangesNothing() throws Exception {
        for (String no : new String[]{"cancel", "never mind", "none of them", "nahi", "vaddu", "banana", ""}) assertEquals(no, "", picked(true, no));
        assertEquals("the second thing that was heard fits", "call priya", picked(false, "free one", "the priya one"));
    }
}
