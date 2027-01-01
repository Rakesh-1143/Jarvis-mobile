package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import org.junit.Test;

/** Alarms and timers on the phone without the AI: an alarm for a few days, timers by name, and the phrasings that already worked. */
public class AlarmsTimersTest {
    private static String read(String t) {
        VoiceCommand v = VoiceCommand.parse(t);
        return v.type + " " + v.target + (v.message == null || v.message.isEmpty() ? "" : " " + v.message);
    }

    // ---------- timers by name ----------

    @Test public void namedTimerIsSetWhicheverWayItIsSaid() {
        for (String t : new String[]{"set a tea timer for 5 minutes", "set a 5 minute tea timer", "start a 5 minute tea timer", "start a five minute tea timer", "set a timer named tea for 5 minutes",
                "set a timer for 5 minutes for tea", "start a tea timer for 5 minutes", "tea timer 5 minutes", "5 minute tea timer"})
            assertEquals(t, "INFO fun:timer:300 tea", read(t));
        assertEquals("INFO fun:timer:420 egg", read("set an egg timer for 7 minutes"));
        assertEquals("INFO fun:timer:600 rice", read("put a 10 minute timer for the rice"));
    }

    @Test public void namedTimerIsStopped() {
        for (String t : new String[]{"cancel the tea timer", "stop the tea timer", "delete the tea timer", "cancel my tea timer", "turn off the tea timer", "remove the tea timer", "end the tea timer",
                "turn the tea timer off", "tea timer band karo", "tea timer hatao"})
            assertEquals(t, "INFO " + TimerByName.JOB + " tea", read(t));
        for (String t : new String[]{"chai ka timer band karo", "chai ka timer hatao", "mera chai wala timer band kar do"}) assertEquals(t, "INFO " + TimerByName.JOB + " chai", read(t));
    }

    @Test public void timeLeftOnANamedTimer() {
        for (String t : new String[]{"how long is left on the tea timer", "how much time is left on the tea timer", "how much longer on the tea timer", "time left on the tea timer", "tea timer kitna bacha",
                "is the tea timer done"})
            assertEquals(t, "INFO timer_left tea", read(t));
        assertEquals("INFO timer_left rice", read("when will the rice timer go off"));
        assertEquals("INFO timer_left", read("how much longer on the timer"));
        assertEquals("INFO timer_left", read("how much time is left on the timer"));
    }

    @Test public void theOneTimerStaysAsItWas() {
        for (String t : new String[]{"cancel my timer", "cancel the timer", "stop the timer", "stop my timer", "timer band karo", "stop the kitchen timer"}) assertEquals(t, "ALARM_CONTROL timer", read(t));
        assertEquals("TIMER 600", read("set a timer for 10 minutes"));
        assertEquals("TIMER 300", read("timer for 5 minutes"));
        assertEquals("TIMER 600", read("set a pasta timer"));
    }

    @Test public void noNameIsMadeUp() {
        for (String t : new String[]{"cancel the running timer", "cancel the 5 minute timer", "stop the sleep timer", "cancel all timers"}) {
            VoiceCommand r = TimerByName.parse(t, new VoiceCommand(VoiceCommand.Type.UNKNOWN, t));
            assertTrue(t, r == null || !TimerByName.JOB.equals(r.target));
        }
        assertNull(TimerByName.parse("cancel the tea timer", new VoiceCommand(VoiceCommand.Type.ALARM_CONTROL, "timer"))); // read as something else already: left alone
        assertEquals("AUTOMATION_SAVE once:in:1800 stop the music", read("set a sleep timer for 30 minutes"));
    }

    private static final String LOG_ONE = "10:00 \"set a tea timer for 5 minutes\" -> timer 5 minutes\n09:50 \"what time is it\" -> time";
    private static final String LOG_TWO = "10:01 \"set a rice timer for 20 minutes\" -> timer 20 minutes\n" + LOG_ONE;

    @Test public void stoppingANamedTimerSaysWhatAndroidCanDo() {
        assertEquals(TimerByName.Kind.ONLY, TimerByName.plan(LOG_ONE, LocalTime.of(10, 2), "tea").kind);
        TimerByName.Plan many = TimerByName.plan(LOG_TWO, LocalTime.of(10, 2), "tea");
        assertEquals(TimerByName.Kind.MANY, many.kind);
        assertEquals("Boss, you have 2 timers running, and Android doesn't let me stop one Clock timer by its name, so I haven't stopped any. Shall I open the Clock app's timers?", many.words);
        TimerByName.Plan none = TimerByName.plan(LOG_ONE, LocalTime.of(10, 2), "pasta");
        assertEquals(TimerByName.Kind.NONE, none.kind);
        assertTrue(none.words, none.words.startsWith("Boss, I didn't set a pasta timer") && none.words.endsWith("Shall I open the Clock app's timers?"));
        assertEquals("Boss, your tea timer has already finished.", TimerByName.plan(LOG_ONE, LocalTime.of(10, 30), "tea").words);
        assertEquals("Boss, your tea timer was already stopped.", TimerByName.plan("10:03 \"stop the timer\" -> alarm timer\n" + LOG_ONE, LocalTime.of(10, 4), "tea").words);
        assertEquals(1, TimerByName.running(LOG_TWO, LocalTime.of(10, 10))); // the tea timer has rung by then
        assertEquals(0, TimerByName.running("", LocalTime.of(10, 10)));
    }

    // ---------- an alarm for a few days ----------

    private static final LocalDateTime FRIDAY = LocalDateTime.of(2027, 1, 1, 14, 0);

    @Test public void aFewDaysAreThoseDaysOfTheWeek() {
        assertEquals(Arrays.asList(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY), AlarmSpan.days(6, 0, null, LocalDate.of(2027, 1, 4), FRIDAY));
        assertEquals(Arrays.asList(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY), AlarmSpan.days(18, 0, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 2), FRIDAY)); // 6 pm still rings today
        assertEquals(Arrays.asList(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), AlarmSpan.days(6, 0, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 3), FRIDAY)); // 6 am today has gone
        assertNull(AlarmSpan.days(6, 0, null, LocalDate.of(2027, 1, 2), FRIDAY)); // one day: a plain alarm
        assertNull(AlarmSpan.days(6, 0, null, LocalDate.of(2027, 1, 9), FRIDAY)); // a week: it would ring every day
    }

    @Test public void theAnswerSetsARealAlarm() {
        AskUnclear.Ask a = AlarmSpan.few(6, 0, null, LocalDate.of(2027, 1, 4), FRIDAY, "remind me every day at 6:00 am until 4 january 2027 to wake up");
        assertEquals("Boss, the Clock app can't stop an alarm after a few days. Shall I set a 6:00 AM alarm that repeats every Saturday, Sunday and Monday? It comes back the next week, so switch it off in the Clock app after Monday. Or say remind me, and I'll remind you those days instead.", a.question);
        String yes = a.complete("yes");
        assertEquals("set an alarm for 6:00 am every saturday, sunday and monday", yes);
        VoiceCommand v = VoiceCommand.parse(yes);
        assertEquals(VoiceCommand.Type.ALARM, v.type);
        assertEquals("06:00", v.target);
        assertEquals(" every Monday, Saturday and Sunday", AlarmDays.words(v.message)); // said when it is set, in the order of the week
        assertEquals("remind me every day at 6:00 am until 4 january 2027 to wake up", a.complete("no, remind me"));
        assertNull(a.complete("no"));
        assertEquals(" on weekends", AlarmDays.words(VoiceCommand.parse(AlarmSpan.few(7, 30, null, LocalDate.of(2027, 1, 3), FRIDAY, "").complete("haan")).message));
    }

    @Test public void theNextDaysAreAskedAboutWithoutTheAi() {
        for (String t : new String[]{"set an alarm for 6 for the next 3 days", "set an alarm for 6 am for the next 3 days", "wake me up at 6 for the next 3 days", "agle 3 din subah 6 baje ka alarm lagao"}) {
            AskUnclear.Ask a = AskUnclear.of(t, VoiceCommand.parse(t), FRIDAY);
            assertTrue(t, a != null && a.question.contains("Shall I set a 6:00 AM alarm that repeats every Saturday, Sunday and Monday?"));
        }
    }

    // ---------- alarms that already worked ----------

    @Test public void alarmsThatAlreadyWorkedStay() {
        String[][] all = {{"set an alarm for 6 am", "ALARM 06:00"}, {"wake me up at 7", "ALARM 07:00"}, {"alarm for 6 am every monday", "ALARM 06:00 weekly:2"}, {"change my alarm to 7", "INFO moto14:alarm to||7"},
                {"cancel my monday alarm", "INFO moto14:alarm off|monday|"}, {"delete the 7 am alarm", "ALARM_CONTROL cancel:07:00"}, {"turn off tomorrow's alarm", "INFO moto14:alarm off|tomorrow|"},
                {"delete all alarms", "ALARM_CONTROL all"}, {"snooze the alarm", "ALARM_CONTROL snooze"}, {"snooze the alarm for 10 minutes", "ALARM_CONTROL snooze:10"}, {"alarm snooze karo", "ALARM_CONTROL snooze"},
                {"kal subah 6 baje ka alarm hatao", "ALARM_CONTROL cancel:06:00"}, {"kal ka alarm hatao", "INFO moto14:alarm off|tomorrow|"}, {"somvar ka alarm hatao", "INFO moto14:alarm off|monday|"},
                {"7 baje wala alarm delete karo", "ALARM_CONTROL cancel:07:00"}, {"remove the 7:30 alarm", "ALARM_CONTROL cancel:07:30"}, {"cancel the alarm for tomorrow morning", "INFO moto14:alarm off|tomorrow morning|"},
                {"what alarms do i have", "NEXT_ALARM "}};
        for (String[] s : all) assertEquals(s[0], s[1], read(s[0]));
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("cancel my alarm").type); // asked first: "your next alarm at ...?" (AskMissing)
        assertEquals(AskMissing.Kind.CANCEL_ALARM, AskMissing.bare("cancel my alarm"));
    }
}
