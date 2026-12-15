package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Moving or cancelling a meeting opens the calendar, where the owner changes it; Jarvis doesn't edit events itself. */
public class CalendarEditTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target; }

    @Test public void opensTheCalendar() {
        for (String t : new String[]{"cancel my 5 pm meeting", "move my meeting to 6", "reschedule the meeting with ravi", "cancel my meeting"}) {
            assertEquals(t, "OPEN_APP|calendar", said(t));
        }
    }

    @Test public void othersStay() {
        assertEquals("ALARM_CONTROL|timer", said("cancel the timer"));
        assertEquals("CALENDAR|tomorrow", said("what's on my calendar tomorrow"));
    }
}
