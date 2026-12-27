package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;
import org.json.JSONObject;
import org.junit.Test;

/**
 * Review fixes: deleting reminders asks first and only takes the one meant, follow-ups keep "the next 4 o'clock",
 * bare hours on dated reminders lean PM, "on the 11th" rolls to next month, daily items after flying west,
 * short reminders without exact alarms, "alarm for 20 minutes from now", and no CAMERA permission.
 */
public class ReviewFixesTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "] [" + c.message + "]" + (c.when.isEmpty() ? "" : " " + c.when);
    }

    /** The given day of December 2026 (11 = a Friday), in the default zone. */
    private static long dec(int day, int hour, int minute) {
        Calendar c = Calendar.getInstance(); c.clear(); c.set(2026, Calendar.DECEMBER, day, hour, minute, 0); return c.getTimeInMillis();
    }

    private static JSONObject reminder(String id, String text, long at, String repeat) throws Exception {
        return new JSONObject().put("id", id).put("text", text).put("at", at).put("repeat", repeat);
    }

    private static String source(String rel) throws Exception {
        for (String root : new String[]{"src/main/", "app/src/main/", "android/app/src/main/"}) {
            File f = new File(root + rel);
            if (f.exists()) return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        }
        throw new AssertionError("not found: " + rel);
    }

    // 1. "stop" never deletes every reminder, and "delete all reminders" asks "Delete all N reminders?" first.
    @Test public void stopNeverDeletesAllReminders() throws Exception {
        for (String t : new String[]{"stop the reminders", "stop reminders", "stop my reminders", "stop all reminders", "stop the reminder"})
            assertFalse(t, said(t).endsWith("[all]"));
        assertEquals("CANCEL [] []", said("stop")); // a bare "stop" (as while something rings) is unchanged
        assertEquals("REMINDER_DELETE [] [all]", said("clear reminders"));
        assertEquals("REMINDER_DELETE [] [all]", said("delete all reminders"));
        // The delete-all path asks and only deletes on a yes, like clearing a list or the notes.
        String org = source("java/com/growthos/jarvis/OrganizerCommands.java");
        int all = org.indexOf("if (\"all\".equals(c.message)) {");
        assertTrue(all > 0);
        String branch = org.substring(all, org.indexOf("return;\n        }", all));
        assertTrue(branch.contains("\"Delete all \" + mine.size() + \" reminders, Boss?\""));
        assertTrue(branch.indexOf("s.listen(") < branch.indexOf("AutomationStore.remove("));
        assertTrue(branch.contains("if (!yes(r))"));
    }

    // 2. "cancel the reminder at 5 pm": only one due in the next day, the next 5 o'clock for a bare hour, and asks which.
    @Test public void deleteByTimeTakesOnlyTheOneMeant() throws Exception {
        long now = dec(11, 10, 0);
        JSONObject today5pm = reminder("a", "call ravi", dec(11, 17, 0), "none"),
                nextWeek5pm = reminder("b", "pay rent", dec(18, 17, 0), "none"),
                tomorrow5am = reminder("c", "catch the train", dec(12, 5, 0), "none");
        List<JSONObject> all = Arrays.asList(today5pm, nextWeek5pm, tomorrow5am);
        assertEquals(Collections.singletonList(today5pm), Reminders.atTimeSoon(all, "at:17:00", "", now));
        // "at 5" at 10 AM: 5 PM today, not also 5 AM tomorrow.
        assertEquals(Collections.singletonList(today5pm), Reminders.atTimeSoon(all, "at:05:00", "12h", now));
        // Nothing at the next 5 o'clock: the other one in the next day.
        assertEquals(Collections.singletonList(tomorrow5am), Reminders.atTimeSoon(Arrays.asList(nextWeek5pm, tomorrow5am), "at:05:00", "12h", now));
        // Said at 6 PM, "at 5" is 5 AM tomorrow.
        assertEquals(Collections.singletonList(tomorrow5am), Reminders.atTimeSoon(all, "at:05:00", "12h", dec(11, 18, 0)));
        assertTrue(Reminders.atTimeSoon(all, "at:18:00", "", now).isEmpty());
        // Two at 5 PM: the caller asks which, and the words pick one.
        JSONObject alsoToday = reminder("d", "buy milk", dec(11, 17, 0), "none");
        List<JSONObject> two = Reminders.atTimeSoon(Arrays.asList(today5pm, alsoToday), "at:17:00", "", now);
        assertEquals(2, two.size());
        assertSame(alsoToday, Reminders.pick(two, Arrays.asList("the milk one", "buy milk")));
        assertNull(Reminders.pick(two, Collections.singletonList("yes")));
        // A repeating one needs a yes when only its time was said.
        assertTrue(Reminders.repeating(reminder("e", "take medicine", dec(11, 20, 0), "daily")));
        assertFalse(Reminders.repeating(today5pm));
    }

    // 3. "remind me at 3 to call ravi" then "make it 4": still the next 4 o'clock.
    @Test public void makeItFourKeepsTheNextFourOclock() {
        VoiceCommand at3 = VoiceCommand.parse("remind me at 3 to call ravi");
        assertEquals("12h", at3.when);
        List<VoiceCommand> moved = FollowUps.adjust(at3, "make it 4");
        assertEquals(VoiceCommand.Type.REMINDER, moved.get(1).type);
        assertEquals("04:00", moved.get(1).target);
        assertEquals("12h", moved.get(1).when);
        assertEquals(dec(11, 16, 0), Reminders.todayAt(moved.get(1).target, moved.get(1).when, dec(11, 10, 0))); // 4 PM, not 4 AM
        assertEquals("", FollowUps.adjust(at3, "make it 4 pm").get(1).when); // said with PM: just 4 PM
        assertEquals("", FollowUps.adjust(at3, "make it 20 minutes").get(1).when);
    }

    // 4. A bare hour of 1 to 7 on a dated reminder leans PM, as for calendar events.
    @Test public void datedBareHoursLeanPm() {
        assertEquals("REMINDER_PLAN [tomorrow 17:00] [call mom]", said("remind me tomorrow at 5 to call mom"));
        assertEquals("REMINDER_PLAN [dow:5 15:00] [pay rent]", said("remind me on friday at 3 to pay rent"));
        assertEquals("REMINDER_PLAN [tomorrow 09:00] [call mom]", said("remind me tomorrow at 9 to call mom"));
        assertEquals("REMINDER_PLAN [tomorrow 05:00] [call mom]", said("remind me tomorrow at 5 am to call mom"));
        assertEquals("REMINDER_PLAN [tomorrow 05:00] [go running]", said("remind me tomorrow morning at 5 to go running"));
        assertEquals("CAL_ADD [tomorrow 15:00] [Meeting]", said("add a meeting tomorrow at 3")); // events unchanged
    }

    // 5. "on the 11th" said on the 11th after the time: next month, skipping months without that day.
    @Test public void dayOfMonthRollsToNextMonth() {
        long dec11 = dec(11, 10, 0);
        assertEquals("01-11", Reminders.dayOfMonth(11, 9, 0, dec11));
        assertEquals("12-11", Reminders.dayOfMonth(11, 17, 0, dec11));
        assertEquals("12-11", Reminders.dayOfMonth(11, dec11)); // no time: today still counts
        Calendar c = Calendar.getInstance(); c.clear(); c.set(2027, Calendar.JANUARY, 30, 20, 0, 0);
        assertEquals("03-30", Reminders.dayOfMonth(30, 9, 0, c.getTimeInMillis())); // no 30 February
        c.set(2027, Calendar.JANUARY, 29, 20, 0, 0);
        assertEquals("03-29", Reminders.dayOfMonth(29, 9, 0, c.getTimeInMillis())); // 2027 has no 29 February
        String[] p = Reminders.parse("remind me on the 11th to pay rent");
        assertTrue(p[0], p[0].matches("date:\\d\\d-11 09:00"));
    }

    // 6. A daily item after flying west takes its next clock time from now, not the old zone's date.
    @Test public void dailyAfterFlyingWestDoesNotSkipADay() throws Exception {
        TimeZone kolkata = TimeZone.getTimeZone("Asia/Kolkata"), la = TimeZone.getTimeZone("America/Los_Angeles");
        Calendar due = Calendar.getInstance(kolkata); due.clear(); due.set(2026, Calendar.DECEMBER, 12, 10, 0, 0);
        JSONObject r = reminder("w", "drink water", due.getTimeInMillis(), "daily");
        ClockTimes.stamp(r, kolkata);
        Calendar now = Calendar.getInstance(kolkata); now.clear(); now.set(2026, Calendar.DECEMBER, 11, 23, 0, 0); // 9:30 AM in LA
        long moved = ClockTimes.retimed(r, now.getTimeInMillis(), la);
        Calendar m = Calendar.getInstance(la); m.setTimeInMillis(moved);
        assertEquals(11, m.get(Calendar.DAY_OF_MONTH)); // 10 AM on the 11th there, half an hour away, not the 12th
        assertEquals(10, m.get(Calendar.HOUR_OF_DAY));
        assertEquals(30 * 60_000L, moved - now.getTimeInMillis());
    }

    // 7. A reminder under 30 minutes away rings as a Clock timer when exact alarms aren't allowed.
    @Test public void shortRemindersWithoutExactAlarmsUseTheClockTimer() {
        long now = dec(11, 10, 0);
        assertTrue(Reminders.useClockTimer(now + 10 * 60_000L, now, false));
        assertFalse(Reminders.useClockTimer(now + 10 * 60_000L, now, true)); // exact alarms: a KALKI reminder
        assertFalse(Reminders.useClockTimer(now + 45 * 60_000L, now, false)); // further away: a few minutes late is fine
        assertNotEquals(-1, Reminders.todayAt("+600", "", now));
    }

    // 9. "now" is cut from the end before the alarm patterns, so "from" alone must still parse.
    @Test public void alarmMinutesFromNow() {
        assertEquals("TIMER [1200] []", said("alarm for 20 minutes from now"));
        assertEquals("TIMER [1200] []", said("set an alarm for 20 minutes from now"));
        assertEquals("TIMER [3600] []", said("wake me up in 1 hour from now"));
    }

    // 12. Only Jarvis's eyes use the camera directly. Android opens the camera app for an app that declares CAMERA only once
    // the owner allowed it, so the page's "take a photo" asks for it first.
    @Test public void theCameraIsAskedForBeforeAPhotoIsTaken() throws Exception {
        assertTrue(source("AndroidManifest.xml").contains("android.permission.CAMERA"));
        String picker = source("java/com/growthos/jarvis/FilePicker.java");
        assertTrue(picker.indexOf("requestPermissions(new String[]{Eyes.PERMISSION}") > 0);
        assertTrue(source("java/com/growthos/jarvis/MainActivity.java").contains("filePicker.onAnswer(c)"));
    }
}
