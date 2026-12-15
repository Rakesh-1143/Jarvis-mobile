package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Calendar;
import org.json.JSONObject;
import org.junit.Test;

/** Reminders must not be lost or land on the wrong day. */
public class ReminderReliabilityTest {
    private static long at(int year, int month, int day, int hour, int minute) {
        Calendar c = Calendar.getInstance(); c.clear(); c.set(year, month, day, hour, minute, 0); return c.getTimeInMillis();
    }
    private static String fmt(long t) {
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(t);
        return String.format("%04d-%02d-%02d %02d:%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    @Test public void datesThatDoNotExistAreRefused() {
        assertNull(Reminders.parse("remind me on 31 april to pay rent"));
        assertNull(Reminders.parse("remind me on 30 february to pay rent"));
        assertNull(Reminders.parse("remind me on june 31st to pay rent"));
        assertEquals("date:04-30 09:00", Reminders.parse("remind me on 30 april to pay rent")[0]);
        assertEquals("date:02-29 09:00", Reminders.parse("remind me on 29 february to wish ravi")[0]);
    }

    @Test public void leapDayWaitsForALeapYearInsteadOfBecomingFirstMarch() {
        long now = at(2026, Calendar.DECEMBER, 8, 10, 0);
        assertEquals("2028-02-29 09:00", fmt(Reminders.next("date:02-29 09:00", now)[0]));
    }

    @Test public void datesStillRollToNextYearWhenPassed() {
        long now = at(2026, Calendar.DECEMBER, 8, 10, 0);
        assertEquals("2026-12-25 09:00", fmt(Reminders.next("date:12-25 09:00", now)[0]));
        assertEquals("2027-01-14 07:30", fmt(Reminders.next("date:01-14 07:30", now)[0]));
        assertEquals("2027-12-08 09:00", fmt(Reminders.next("date:12-08 09:00", now)[0])); // 9 AM today already passed
        assertEquals("2026-12-31 09:00", fmt(Reminders.next("date:12-31 09:00", at(2026, Calendar.NOVEMBER, 30, 10, 0))[0]));
    }

    @Test public void aReminderMissedWhilePhoneWasOffIsShownLate() throws Exception {
        long now = at(2026, Calendar.DECEMBER, 8, 10, 0);
        JSONObject plain = new JSONObject().put("id", "voice-1").put("text", "call ravi").put("at", now - 60 * 60 * 1000L).put("repeat", "none");
        assertTrue(AutomationStore.deliverLate(plain, now));
        plain.put("at", now - 2 * 24 * 60 * 60 * 1000L);
        assertFalse("too old to still be useful", AutomationStore.deliverLate(plain, now));
        plain.put("at", now + 60_000L);
        assertFalse("not due yet", AutomationStore.deliverLate(plain, now));
    }

    @Test public void onlyPlainOneTimeRemindersAreShownLate() throws Exception {
        long now = at(2026, Calendar.DECEMBER, 8, 10, 0), due = now - 60_000L;
        assertFalse(AutomationStore.deliverLate(new JSONObject().put("at", due).put("repeat", "daily"), now));
        assertFalse(AutomationStore.deliverLate(new JSONObject().put("at", due).put("repeat", "none").put("kind", Automations.KIND), now));
        assertFalse(AutomationStore.deliverLate(new JSONObject().put("at", due).put("repeat", "none").put("kind", ScheduledMessages.KIND), now));
        assertFalse(AutomationStore.deliverLate(null, now));
    }

    @Test public void lateNoteSaysWhenItWasDue() {
        long now = at(2026, Calendar.DECEMBER, 8, 10, 0);
        assertEquals(" (This was due at 9:00 AM but couldn't be shown on time.)", ReminderReceiver.lateNote(at(2026, Calendar.DECEMBER, 8, 9, 0), now));
        assertEquals(" (This was due yesterday at 9:30 PM but couldn't be shown on time.)", ReminderReceiver.lateNote(at(2026, Calendar.DECEMBER, 7, 21, 30), now));
        assertEquals(" (This was due on Fri 4 Dec at 9:30 PM but couldn't be shown on time.)", ReminderReceiver.lateNote(at(2026, Calendar.DECEMBER, 4, 21, 30), now));
    }

    @Test public void aSecondRestartKeepsTheFirstDueTimeAndItsDayLimit() throws Exception {
        long now = at(2026, Calendar.DECEMBER, 8, 10, 0);
        // Shown late once (at moved to just after the first boot), then the phone restarted again before it fired.
        JSONObject r = new JSONObject().put("text", "call Ravi").put("repeat", "none")
                .put("dueAt", now - 2 * 3600_000L).put("at", now - 60_000L);
        assertTrue(AutomationStore.deliverLate(r, now));
        r.put("dueAt", now - AutomationStore.LATE_LIMIT_MS - 60_000L);
        assertFalse(AutomationStore.deliverLate(r, now)); // over a day after it was really due
    }
}
