package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

import java.util.Calendar;
import org.json.JSONObject;
import org.junit.Test;

/** "in 3 days", "set a reminder for ...", dated reminders from the AI, and the notification's Snooze button. */
public class ReminderPhrasingsTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "] [" + c.message + "]";
    }

    private static String brain(String target, String message) {
        VoiceCommand c = VoiceCommand.fromBrain("REMINDER", target, message);
        return c == null ? null : c.type + " [" + c.target + "] [" + c.message + "]";
    }

    @Test public void remindsInSomeDays() {
        assertEquals("REMINDER_PLAN [in:3 09:00] [call ravi]", said("remind me in 3 days to call ravi"));
        assertEquals("REMINDER_PLAN [in:3 09:00] [call ravi]", said("remind me in three days to call ravi"));
        assertEquals("REMINDER_PLAN [in:2 18:00] [pay rent]", said("remind me to pay rent in 2 days at 6 pm"));
        assertEquals("REMINDER_PLAN [in:7 09:00] [renew the policy]", said("remind me in a week to renew the policy"));
        assertEquals("REMINDER_PLAN [in:14 10:00] [check the results]", said("remind me in 2 weeks at 10 am to check the results"));
        assertEquals("REMINDER_PLAN [in:2 09:00] [visit amma]", said("remind me day after tomorrow to visit amma"));
        assertEquals("REMINDER_PLAN [tomorrow 09:00] [water plants]", said("remind me in 1 day to water plants"));
        // Minutes and hours still use the Clock app.
        assertEquals("REMINDER [+600] [check the oven]", said("remind me in 10 minutes to check the oven"));
        assertEquals("REMINDER [+7200] [call ravi]", said("remind me in 2 hours to call ravi"));
    }

    @Test public void daysAheadAreCountedAndSpoken() {
        Calendar c = Calendar.getInstance(); c.clear(); c.set(2026, Calendar.DECEMBER, 30, 20, 0, 0);
        long now = c.getTimeInMillis();
        Calendar due = Calendar.getInstance(); due.setTimeInMillis(Reminders.next("in:3 09:00", now)[0]);
        assertEquals(2027, due.get(Calendar.YEAR));
        assertEquals(Calendar.JANUARY, due.get(Calendar.MONTH));
        assertEquals(2, due.get(Calendar.DAY_OF_MONTH));
        assertEquals(9, due.get(Calendar.HOUR_OF_DAY));
        assertEquals(0, Reminders.next("in:3 09:00", now)[1]);
        assertEquals("in 3 days at 9 AM", Reminders.describe("in:3 09:00").replace(":00", ""));
        assertEquals("in 1 week at 9 AM", Reminders.describe("in:7 09:00").replace(":00", ""));
        assertNull(Reminders.parse("remind me in 900 days to x"));
    }

    @Test public void setAReminderMeansRemindMe() {
        assertEquals("REMINDER_PLAN [tomorrow 09:00] [call ravi]", said("set a reminder for tomorrow at 9 to call ravi"));
        assertEquals("REMINDER [17:00] [call ravi]", said("set a reminder for 5 pm to call ravi"));
        assertEquals("REMINDER [17:00] [call ravi]", said("set a reminder to call ravi at 5 pm"));
        assertEquals("REMINDER [+600] [stretch]", said("add a reminder for 10 minutes to stretch"));
        assertEquals("REMINDER [+600] [stretch]", said("add a reminder for ten minutes to stretch"));
        assertEquals("REMINDER_PLAN [daily 08:00] [take medicine]", said("create a reminder every day at 8 am to take medicine"));
        assertEquals("REMINDER_PLAN [in:3 09:00] [pay rent]", said("set reminder in 3 days to pay rent"));
        assertEquals("REMINDER [11:00] [pay rent]", said("set a reminder for 11 o'clock to pay rent"));
        assertEquals("REMINDER [17:30] [call ravi]", said("set a reminder for 5:30 pm to call ravi"));
    }

    /** A number that isn't a time or a length of time must not become one: the AI gets these instead. */
    @Test public void numbersThatArentTimesStayUnparsed() {
        assertFalse(said("set a reminder for 3 people meeting").startsWith("REMINDER"));
        assertFalse(said("add a reminder for 2 tablets of paracetamol").startsWith("REMINDER"));
        assertFalse(said("add a reminder for 15 minutes before the meeting").startsWith("REMINDER"));
    }

    @Test public void theAiCanSetADatedReminder() {
        assertEquals("REMINDER [17:00] [call ravi]", brain("17:00", "call ravi"));
        assertEquals("REMINDER [+600] [call ravi]", brain("+600", "call ravi"));
        assertEquals("REMINDER_PLAN [tomorrow 09:00] [call ravi]", brain("tomorrow 09:00", "call ravi"));
        assertEquals("REMINDER_PLAN [dow:5 17:30] [pay rent]", brain("friday 17:30", "pay rent"));
        assertEquals("REMINDER_PLAN [in:3 08:00] [renew insurance]", brain("in 3 days 08:00", "renew insurance"));
        assertEquals("REMINDER_PLAN [daily 08:00] [take medicine]", brain("every day 08:00", "take medicine"));
        assertEquals("REMINDER_PLAN [date:12-25 09:00] [wish amma]", brain("25 december", "wish amma"));
        // Not a day, or the day would come from the message instead: refused.
        assertNull(brain("soon", "call ravi"));
        assertNull(brain("tomorrow", ""));
        assertNull(brain("tomorrow", "call ravi at 5 pm"));
        assertEquals("remind you tomorrow at 9:00 AM to call ravi", PlanCheck.describe(VoiceCommand.fromBrain("REMINDER", "tomorrow 09:00", "call ravi")));
    }

    @Test public void snoozeSavesTheReminderOnceInTenMinutes() throws Exception {
        JSONObject r = ReminderReceiver.snoozed("voice-123", "call ravi", 1_000_000L);
        assertEquals("snooze-voice-123", r.getString("id"));
        assertEquals("call ravi", r.getString("text"));
        assertEquals(1_000_000L + 600_000L, r.getLong("at"));
        assertEquals("none", r.getString("repeat"));
        assertEquals("", r.optString("kind")); // still an ordinary reminder (listed, deletable)
        assertEquals("snooze-voice-123", ReminderReceiver.snoozed("snooze-voice-123", "call ravi", 0).getString("id"));
        assertEquals("Reminder", ReminderReceiver.snoozed("x", " ", 0).getString("text"));
    }
}
