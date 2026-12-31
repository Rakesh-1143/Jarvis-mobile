package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Calendar;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/** "Cancel the medicine reminder" when there are two of them, in the morning and in the evening. */
public class ReminderPickTest {
    private static JSONObject reminder(String text, int hour, int minute) throws Exception {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, hour); c.set(Calendar.MINUTE, minute); c.set(Calendar.SECOND, 0);
        return new JSONObject().put("id", text + hour).put("text", text).put("at", c.getTimeInMillis()).put("repeat", "daily");
    }

    private static String gone(String said) throws Exception {
        JSONArray all = new JSONArray().put(reminder("call ravi", 17, 0)).put(reminder("take medicine", 8, 0)).put(reminder("take medicine", 20, 0)).put(reminder("buy medicine", 18, 30));
        VoiceCommand c = VoiceCommand.parse(said);
        assertEquals(said, VoiceCommand.Type.REMINDER_DELETE, c.type);
        StringBuilder b = new StringBuilder();
        for (JSONObject o : ReminderPick.of(all, c.target, c.message, System.currentTimeMillis())) b.append(b.length() == 0 ? "" : ", ").append(o.optString("id"));
        return b.toString();
    }

    @Test public void allWithTheSameWords() throws Exception {
        for (String said : new String[]{"cancel the medicine reminder", "stop reminding me to take medicine", "delete both reminders to take medicine"})
            assertEquals(said, "take medicine8, take medicine20", gone(said));
        for (String said : new String[]{"cancel all medicine reminders", "delete all reminders about medicine"})
            assertEquals(said, "take medicine8, take medicine20, buy medicine18", gone(said));
        assertEquals("call ravi17", gone("cancel the reminder to call ravi"));
        assertEquals("", gone("cancel the reminder about the bank"));
    }

    @Test public void onlyTheOneAtThatTime() throws Exception {
        assertEquals("take medicine20", gone("cancel the 8 pm medicine reminder"));
        assertEquals("take medicine8", gone("cancel the 8 am medicine reminder"));
        assertEquals("take medicine20", gone("delete the reminder about medicine at 8 pm"));
        assertEquals("take medicine8", gone("cancel the morning medicine reminder"));
        assertEquals("take medicine20", gone("cancel the night medicine reminder"));
    }

    @Test public void oneOfSeveralIsAsked() throws Exception {
        JSONArray all = new JSONArray().put(reminder("call ravi", 17, 0)).put(reminder("call priya", 9, 0)).put(reminder("take medicine", 8, 0)).put(reminder("take medicine", 20, 0)).put(reminder("buy medicine", 18, 30));
        assertEquals("call ravi, call priya", unclear(all, "call"));
        assertEquals("take medicine, take medicine, buy medicine", unclear(all, "medicine"));
        assertEquals("its own words", "", unclear(all, "take medicine"));
        assertEquals("", unclear(all, "to call ravi"));
        assertEquals("", unclear(all, "the bank"));
        VoiceCommand c = VoiceCommand.parse("cancel all call reminders");
        assertEquals("each one, without a question", ReminderPick.EACH, c.message);
        assertEquals("Deleted 2 reminders, Boss: call ravi and call priya.", ReminderPick.words(ReminderPick.of(all, c.target, c.message, System.currentTimeMillis())));
    }

    private static String unclear(JSONArray all, String words) {
        StringBuilder b = new StringBuilder();
        for (JSONObject o : ReminderPick.unclear(all, words, ReminderPick.of(all, words, "", System.currentTimeMillis()))) b.append(b.length() == 0 ? "" : ", ").append(o.optString("text"));
        return b.toString();
    }

    @Test public void allOfThemStaysAllOfThem() {
        for (String said : new String[]{"cancel all my reminders", "delete all reminders", "cancel all the reminders", "delete all of my reminders", "delete all 3 reminders", "cancel all today's reminders"}) assertNull(said, ReminderPick.said(said));
    }
}
