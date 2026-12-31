package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** Moving or cancelling a meeting opens that event, where the owner changes it; Jarvis doesn't edit events itself. */
public class CalendarEditTest {
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    /** A Thursday. */
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 31);
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target; }
    private static void reads(String... pairs) { for (int i = 0; i < pairs.length; i += 2) { VoiceCommand c = EventPage.parse(pairs[i], TODAY); assertEquals(pairs[i], pairs[i + 1], c == null ? null : c.message); } }
    private static long at(int day, int h, int m) { return LocalDateTime.of(2026, 12, day, h, m).atZone(INDIA).toInstant().toEpochMilli(); }
    private static NextEvent.Ev ev(String title, long begin) { return new NextEvent.Ev(title, begin, begin + 1_800_000L, false); }

    @Test public void cancelledOrMoved() {
        reads("cancel my meeting", "off|meeting||||", "cancel my 5 pm meeting", "off|meeting||17:00||", "cancel my meeting on friday", "off|meeting|2027-01-01|||", "cancel the dentist appointment", "off|dentist appointment||||",
                "repu meeting cancel chey", "off|meeting|2027-01-01|||", "friday ki meeting cancel karo", "off|meeting|2027-01-01|||", "cancel my appointment with dr rao", "off|appointment with dr rao||||",
                "move my meeting to 6", "move|meeting||||6:00?", "push the 5 pm meeting to 6:30", "move|meeting||17:00||6:30?", "move the dentist appointment to friday at 4 pm", "move|dentist appointment|||2027-01-01|16:00",
                "reschedule tomorrow's meeting to monday", "move|meeting|2027-01-01||2027-01-04|", "repu meeting ni 5 ki marchu", "move|meeting|2027-01-01|||5:00?", "postpone my meeting by an hour", "by|meeting|||60|", "prepone the meeting by 30 minutes", "by|meeting|||-30|",
                "reschedule the meeting with ravi", "move|meeting with ravi||||");
        assertEquals("INFO|moto14:event", said("cancel my meeting"));
    }

    @Test public void theRightOne() {
        List<NextEvent.Ev> all = Arrays.asList(ev("Team standup", at(31, 10, 0)), ev("Dentist", at(31, 17, 0)), ev("Review with Ravi", at(31, 15, 0)));
        long now = at(31, 9, 0);
        assertEquals("Team standup", EventPage.pick(all, "meeting", "", "", now, INDIA).title);
        assertEquals("Dentist", EventPage.pick(all, "dentist appointment", "", "", now, INDIA).title);
        assertEquals("Review with Ravi", EventPage.pick(all, "meeting", "2026-12-31", "15:00", now, INDIA).title);
        assertEquals("Review with Ravi", EventPage.pick(all, "meeting", "", "", at(31, 12, 0), INDIA).title); // the standup is over
        assertNull(EventPage.pick(all, "meeting", "2027-01-01", "", now, INDIA));
        assertNull(EventPage.pick(all, "interview with priya", "", "", now, INDIA));
    }

    @Test public void theNewTime() {
        NextEvent.Ev e = ev("Review", at(31, 10, 0)), late = ev("Dinner", at(31, 20, 0));
        long now = at(31, 9, 30);
        assertEquals("2026-12-31T17:00", to(e, "move|review||||5:00?", now)); // never 5 in the morning
        assertEquals("2026-12-31T11:30", to(e, "move|review||||11:30?", now));
        assertEquals("2026-12-31T21:00", to(e, "move|review||||9:00?", now)); // 9 this morning is over
        assertEquals("2027-01-01T09:00", to(e, "move|review|||2027-01-01|9:00?", now));
        assertEquals("2026-12-31T21:00", to(late, "move|dinner||||9:00?", now));
        assertEquals("2026-12-31T12:00", to(e, "move|review||||12:00?", now));
        assertEquals("2027-01-01T10:00", to(e, "move|review|||2027-01-01|", now));
        assertEquals("2027-01-01T09:00", to(e, "move|review|||2027-01-01|09:00", now));
        assertEquals("2026-12-31T09:30", to(e, "by|review|||-30|", now));
    }

    private static String to(NextEvent.Ev e, String payload, long now) { return EventPage.moved(e, payload.split("\\|", -1), now, INDIA).toLocalDateTime().toString(); }

    @Test public void othersStay() {
        assertEquals("ALARM_CONTROL|timer", said("cancel the timer"));
        assertEquals("CALENDAR|tomorrow", said("what's on my calendar tomorrow"));
        assertEquals("REMINDER_DELETE|meeting", said("cancel the meeting reminder"));
        for (String t : new String[]{"cancel all meetings", "remind me to cancel the meeting", "cancel the video call", "move the meeting photos to drive", "change the name of the event", "cancel my order", "move to 5"}) assertNull(t, EventPage.parse(t, TODAY));
    }
}
