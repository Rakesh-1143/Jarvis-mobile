package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.ZonedDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.TimeZone;
import org.junit.Test;

/** Next calendar event, newest message, "read it again", "where am I", and alarms set again once exact alarms are allowed. */
public class RoundSixAsksTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "] [" + c.message + "]";
    }

    @Test public void nextEventQuestionsReadTheCalendar() {
        assertEquals("CALENDAR [next] [meeting]", said("what's my next meeting"));
        assertEquals("CALENDAR [next] [meeting]", said("when is my next meeting"));
        assertEquals("CALENDAR [next] [appointment]", said("what's my next appointment"));
        assertEquals("CALENDAR [next] [dentist appointment]", said("when's my dentist appointment"));
        assertEquals("CALENDAR [next] [dentist appointment]", said("Jarvis, when is my next dentist appointment?"));
        assertEquals("CALENDAR [next] [team meeting]", said("when is my team meeting"));
        assertEquals("CALENDAR [next] [meeting with ravi]", said("what time is my meeting with ravi"));
        assertEquals("CALENDAR [next] [doctor's appointment]", said("when is my doctor's appointment"));
    }

    @Test public void otherQuestionsKeepTheirMeaning() {
        assertEquals("CALENDAR [today] []", said("what's my schedule today"));
        assertEquals("CALENDAR [tomorrow] []", said("what's on my schedule tomorrow"));
        assertEquals("NEXT_ALARM [] []", said("when is my next alarm"));
        assertEquals("RECALL [car] []", said("where's my car"));
        assertEquals("RECALL [wife's name] []", said("what's my wife's name"));
        assertEquals("RECALL [amma's birthday] []", said("when is amma's birthday"));
        assertEquals("READ_NOTIFICATIONS [] []", said("read my latest messages"));
    }

    @Test public void keywordIsWhatToFindInTheTitle() {
        assertEquals("", NextEvent.keyword("meeting"));
        assertEquals("", NextEvent.keyword("appointment"));
        assertEquals("dentist", NextEvent.keyword("dentist appointment"));
        assertEquals("doctor", NextEvent.keyword("doctor's appointment"));
        assertEquals("ravi", NextEvent.keyword("meeting with ravi"));
        assertEquals("team", NextEvent.keyword("team meeting"));
    }

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static long at(int day, int h, int m) { return ZonedDateTime.of(2026, 12, day, h, m, 0, 0, IST).toInstant().toEpochMilli(); }
    private static long utcMidnight(int day) { return ZonedDateTime.of(2026, 12, day, 0, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli(); }

    @Test public void picksTheNextMatchingEvent() {
        long now = at(11, 9, 0);
        List<NextEvent.Ev> evs = Arrays.asList(
                new NextEvent.Ev("Breakfast", at(11, 8, 0), false),                // already started
                new NextEvent.Ev("Holiday", utcMidnight(11), true),               // all day: not a meeting
                new NextEvent.Ev("Dentist checkup", at(18, 16, 0), false),
                new NextEvent.Ev("Standup", at(11, 10, 30), false),
                new NextEvent.Ev("Sync with Ravi", at(12, 15, 0), false),
                new NextEvent.Ev("Dr Rao", at(14, 11, 0), false));
        assertEquals("Standup", NextEvent.pick(evs, "", now).title);
        assertEquals("Dentist checkup", NextEvent.pick(evs, "dentist", now).title);
        assertEquals("Sync with Ravi", NextEvent.pick(evs, "ravi", now).title);
        assertEquals("Dr Rao", NextEvent.pick(evs, "doctor", now).title);
        assertEquals("Holiday", NextEvent.pick(evs, "holiday", now).title); // named: all-day counts
        assertNull(NextEvent.pick(evs, "passport", now));
    }

    @Test public void saysTitleTimeAndDay() {
        TimeZone tz = TimeZone.getTimeZone(IST);
        long now = at(11, 9, 0);
        assertEquals("Boss, your next meeting is Standup at 10:30 AM today.",
                NextEvent.words(new NextEvent.Ev("Standup", at(11, 10, 30), false), "meeting", now, tz));
        assertEquals("Boss, your dentist appointment is Dentist checkup at 4:00 PM on Friday 18 December.",
                NextEvent.words(new NextEvent.Ev("Dentist checkup", at(18, 16, 0), false), "dentist appointment", now, tz));
        assertEquals("Boss, your doctor's appointment is Dr Rao at 11:00 AM on Monday.",
                NextEvent.words(new NextEvent.Ev("Dr Rao", at(14, 11, 0), false), "doctor's appointment", now, tz));
        assertEquals("Boss, your next appointment is Eye test at 11:00 AM tomorrow.",
                NextEvent.words(new NextEvent.Ev("Eye test", at(12, 11, 0), false), "appointment", now, tz));
        assertEquals("Boss, your holiday is Holiday, all day on Wednesday 23 December.",
                NextEvent.words(new NextEvent.Ev("Holiday", utcMidnight(23), true), "holiday", now, tz));
    }

    @Test public void lastMessageRepeatAndWhereAmI() {
        assertEquals("READ_NOTIFICATIONS [] [last]", said("read my last message"));
        assertEquals("READ_NOTIFICATIONS [whatsapp] [last]", said("read my last WhatsApp message"));
        assertEquals("READ_NOTIFICATIONS [whatsapp] [last]", said("read the latest whats app message"));
        assertEquals("READ_NOTIFICATIONS [] [last]", said("what was the last notification"));
        assertEquals("REPEAT [] []", said("read it again"));
        assertEquals("REPEAT [] []", said("say that again"));
        assertEquals("REPEAT [] []", said("repeat that"));
        assertEquals("REPEAT [] []", said("tell me again"));
        assertEquals("MAP_SEARCH [here] []", said("where am i"));
        assertEquals("MAP_SEARCH [here] []", said("where am I right now?"));
        assertEquals("MAP_SEARCH [here] []", said("what's my location"));
        assertEquals("READ_SCREEN [] []", said("read it"));
    }

    @Test public void exactAlarmsPermissionChangeIsDecidedPurely() {
        assertTrue(ExactAlarms.isPermissionChange("android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"));
        assertFalse(ExactAlarms.isPermissionChange("android.intent.action.BOOT_COMPLETED"));
        assertFalse(ExactAlarms.isPermissionChange(null));
        assertTrue(ExactAlarms.shouldReschedule(31, ExactAlarms.NOT_ALLOWED, true));   // just allowed
        assertTrue(ExactAlarms.shouldReschedule(31, ExactAlarms.ALLOWED, false));      // taken away: set the inexact way
        assertFalse(ExactAlarms.shouldReschedule(31, ExactAlarms.ALLOWED, true));
        assertFalse(ExactAlarms.shouldReschedule(31, ExactAlarms.NOT_ALLOWED, false));
        assertTrue(ExactAlarms.shouldReschedule(31, ExactAlarms.UNKNOWN, true));
        assertFalse(ExactAlarms.shouldReschedule(31, ExactAlarms.UNKNOWN, false));
    }

    private static String read(String path) throws Exception {
        for (String root : new String[]{"", "app/", "android/app/"}) {
            File f = new File(root + path);
            if (f.exists()) return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        }
        throw new AssertionError("missing " + path);
    }

    @Test public void receiverSetupScreenAndRunnerAreWired() throws Exception {
        String xml = read("src/main/AndroidManifest.xml");
        int r = xml.indexOf("android:name=\".BootReceiver\""), end = xml.indexOf("</receiver>", r);
        assertTrue(xml.substring(r, end).contains("android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"));
        String boot = read("src/main/java/com/growthos/jarvis/BootReceiver.java");
        assertTrue(boot.contains("ExactAlarms.isPermissionChange(a)") && boot.contains("ExactAlarms.allowed(c)"));
        assertTrue(boot.contains("ScheduledSender.resume(c)") && boot.contains("KeepAlive.schedule("));
        String setup = read("src/main/java/com/growthos/jarvis/AssistantSetupActivity.java");
        assertTrue(setup.matches("(?s).*onResume\\(\\) \\{ super\\.onResume\\(\\); ExactAlarms\\.recheck\\(this\\);.*"));
        String exact = read("src/main/java/com/growthos/jarvis/ExactAlarms.java");
        assertTrue(exact.contains("AutomationStore.rescheduleAll(c)") && exact.contains("KeepAlive.schedule("));
        String runner = read("src/main/java/com/growthos/jarvis/CommandRunner.java");
        assertTrue(runner.contains("NextEvent.say(s, c.message)") && runner.contains("\"last\".equals(c.message) ? 1 : 5"));
        assertTrue(read("src/main/java/com/growthos/jarvis/EverydayJobs.java").contains("getLaunchIntentForPackage(\"com.google.android.apps.maps\")"));
    }
}
