package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/** The same reminder said twice stays one. */
public class SaveReminderTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");

    private static JSONObject r(String id, String text, int day, int h, String repeat) throws Exception {
        return new JSONObject().put("id", id).put("text", text).put("at", LocalDateTime.of(2026, 12, day, h, 0).atZone(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli()).put("repeat", repeat);
    }

    @Test public void foundAgain() throws Exception {
        JSONArray all = new JSONArray().put(r("a", "call Ravi", 24, 17, "none")).put(r("b", "take medicine", 24, 20, "daily")).put(r("c", "gym", 28, 18, "weekly")).put(r("d", "drink water", 24, 11, "every:60"));
        assertEquals("a", SaveReminder.same(all, r("x", "call ravi", 24, 17, "none"), IST).optString("id"));
        assertEquals("the same clock time on another day", "b", SaveReminder.same(all, r("x", "take medicine", 25, 20, "daily"), IST).optString("id"));
        assertEquals("c", SaveReminder.same(all, r("x", "gym", 28, 18, "weekly"), IST).optString("id"));
        assertEquals("d", SaveReminder.same(all, r("x", "drink water", 24, 12, "every:60"), IST).optString("id"));
    }

    @Test public void othersStayApart() throws Exception {
        JSONArray all = new JSONArray().put(r("a", "call Ravi", 24, 17, "none")).put(r("b", "take medicine", 24, 20, "daily")).put(r("c", "gym", 28, 18, "weekly")).put(r("snooze-1", "buy milk", 24, 17, "none")).put(r("m", "call Ravi", 24, 18, "none").put("kind", "message"));
        assertNull(SaveReminder.same(all, r("x", "call ravi", 25, 17, "none"), IST));
        assertNull(SaveReminder.same(all, r("x", "call priya", 24, 17, "none"), IST));
        assertNull(SaveReminder.same(all, r("x", "take medicine", 24, 8, "daily"), IST));
        assertNull(SaveReminder.same(all, r("x", "take medicine", 24, 20, "none"), IST));
        assertNull(SaveReminder.same(all, r("x", "gym", 29, 18, "weekly"), IST));
        assertNull("a snoozed ring is not the reminder", SaveReminder.same(all, r("x", "buy milk", 24, 17, "none"), IST));
        assertNull("a message to send is not a reminder", SaveReminder.same(all, r("x", "call ravi", 24, 18, "none"), IST));
    }
}
