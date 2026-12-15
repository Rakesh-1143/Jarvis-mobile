package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

/** Round 12 leftovers: reminders with a time but no task, "call me boss", and travel-time questions. */
public class RoundTwelveLeftovers3Test {

    private static VoiceCommand p(String s) { return VoiceCommand.parse(s); }

    @Test public void reminderWithPmTimeAndNoTaskIsAt17() {
        VoiceCommand c = p("remind me at 5 pm");
        assertEquals(VoiceCommand.Type.REMINDER, c.type);
        assertEquals("17:00", c.target);
        assertEquals("reminder", c.message);
    }

    @Test public void reminderWithMinutesAndNoTask() {
        VoiceCommand c = p("remind me at 5:30 pm");
        assertEquals("17:30", c.target);
        assertEquals("reminder", c.message);
        assertEquals("17:00", p("remind me at 5 pm please").target);
    }

    @Test public void tomorrowReminderWithNoTaskKeepsTheDay() {
        VoiceCommand c = p("remind me tomorrow at 9 am");
        assertEquals(VoiceCommand.Type.REMINDER_PLAN, c.type);
        assertEquals("tomorrow 09:00", c.target);
        assertEquals("reminder", c.message);
        assertEquals("dow:5 15:00", p("remind me on friday at 3 pm").target);
    }

    @Test public void reminderWithTaskUnchanged() {
        VoiceCommand c = p("remind me at 5 pm to call mom");
        assertEquals("17:00", c.target);
        assertEquals("call mom", c.message);
        assertEquals("call mom", p("remind me tomorrow at 9 am to call mom").message);
    }

    @Test public void oClockSaidAsTwoWordsIsNotTheTask() {
        VoiceCommand c = p("remind me at 7 o clock");
        assertEquals("07:00", c.target);
        assertEquals("reminder", c.message);
    }

    @Test public void reminderWithoutClockStillUnknown() {
        assertEquals(VoiceCommand.Type.UNKNOWN, p("remind me tomorrow").type);
        assertEquals(VoiceCommand.Type.UNKNOWN, p("remind me tonight").type);
        assertEquals(VoiceCommand.Type.UNKNOWN, p("remind me").type);
    }

    @Test public void callMeBossSetsTheName() {
        VoiceCommand c = p("call me boss");
        assertEquals(VoiceCommand.Type.SET_NAME, c.type);
        assertEquals("boss", c.target);
        assertEquals(VoiceCommand.Type.SET_NAME, p("please call me boss").type);
        assertEquals("sir", p("call me sir").target);
    }

    @Test public void callMeJarvisDoesNotRenameTheUser() {
        assertNotEquals(VoiceCommand.Type.SET_NAME, p("call me jarvis").type);
        assertEquals(VoiceCommand.Type.CALL, p("call mom boss").type);
        assertEquals("mom", p("call mom boss").target);
    }

    @Test public void howLongToGetHomeIsARouteHome() {
        VoiceCommand c = p("how long will it take to get home");
        assertEquals(VoiceCommand.Type.MAP_SEARCH, c.type);
        assertEquals("dir:home", c.target);
        assertEquals("dir:work", p("how long does it take to get to work").target);
        assertEquals("dir:home", p("how long to reach home").target);
    }

    @Test public void howLongToGoNamesNoPlace() {
        assertEquals(VoiceCommand.Type.UNKNOWN, p("how long to go").type);
        assertEquals(VoiceCommand.Type.UNKNOWN, p("how long will it take to get there").type);
    }
}
