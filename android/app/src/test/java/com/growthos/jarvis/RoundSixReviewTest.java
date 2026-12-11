package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.TimeZone;
import org.junit.Test;

/** Review fixes: all-day events on the phone's own clock, cancelled or declined events, meeting questions for the AI, older Android. */
public class RoundSixReviewTest {
    private static final ZoneId NY = ZoneId.of("America/New_York");
    private static final TimeZone NY_TZ = TimeZone.getTimeZone(NY);
    private static long ny(int day, int h) { return ZonedDateTime.of(2026, 12, day, h, 0, 0, 0, NY).toInstant().toEpochMilli(); }
    private static long utcMidnight(int day) { return ZonedDateTime.of(2026, 12, day, 0, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli(); }

    @Test public void allDayEventsLastTheirWholeLocalDay() {
        long evening = ny(11, 20); // 8 PM on the 11th in New York is already the 12th in UTC
        List<NextEvent.Ev> evs = Arrays.asList(new NextEvent.Ev("Holiday", utcMidnight(11), true));
        assertEquals("Holiday", NextEvent.pick(evs, "holiday", evening, NY_TZ).title);
        assertNull(NextEvent.pick(evs, "holiday", ny(12, 0) + 1, NY_TZ));
    }

    @Test public void multiDayAllDayEventCountsOnItsLaterDays() {
        NextEvent.Ev trip = new NextEvent.Ev("Goa trip", utcMidnight(10), utcMidnight(13), true); // 10th to 12th
        assertEquals("Goa trip", NextEvent.pick(Arrays.asList(trip), "goa", ny(12, 18), NY_TZ).title);
        assertNull(NextEvent.pick(Arrays.asList(trip), "goa", ny(13, 1), NY_TZ));
    }

    @Test public void tomorrowsAllDayEventDoesNotComeBeforeTonightsMeeting() {
        List<NextEvent.Ev> evs = Arrays.asList(new NextEvent.Ev("Ravi birthday", utcMidnight(12), true),
                new NextEvent.Ev("Call with Ravi", ny(11, 21), false));
        assertEquals("Call with Ravi", NextEvent.pick(evs, "ravi", ny(11, 18), NY_TZ).title);
    }

    @Test public void cancelledAndDeclinedEventsAreSkipped() {
        assertTrue(NextEvent.skipped(2, -1));   // Events.STATUS_CANCELED
        assertTrue(NextEvent.skipped(1, 2));    // Attendees.ATTENDEE_STATUS_DECLINED
        assertFalse(NextEvent.skipped(1, 1));
        assertFalse(NextEvent.skipped(-1, -1)); // unknown
    }

    @Test public void generalMeetingQuestionsStayWithTheAi() {
        for (String t : new String[]{"when is the best time for a meeting", "what is the next good day for a call", "when is the right time to have an interview"}) {
            VoiceCommand c = VoiceCommand.parse(t);
            assertFalse(t, c.type == VoiceCommand.Type.CALENDAR && "next".equals(c.target));
        }
        VoiceCommand c = VoiceCommand.parse("when is my dentist appointment");
        assertEquals(VoiceCommand.Type.CALENDAR, c.type);
        assertEquals("dentist appointment", c.message);
    }

    @Test public void olderAndroidNeverSetsAlarmsAgain() {
        assertFalse(ExactAlarms.shouldReschedule(30, ExactAlarms.UNKNOWN, true));
        assertFalse(ExactAlarms.shouldReschedule(26, ExactAlarms.NOT_ALLOWED, true));
        assertTrue(ExactAlarms.shouldReschedule(31, ExactAlarms.NOT_ALLOWED, true));
    }
}
