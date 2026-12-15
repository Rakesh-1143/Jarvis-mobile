package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Round 12: "an hour and a half" is 90 minutes for reminders, never "in an hour" with the task "a half". */
public class RoundTwelveHalfHourTest {

    private static String said(String s) {
        VoiceCommand c = VoiceCommand.parse(s);
        return c.type + " " + c.target + " " + c.message;
    }

    @Test public void hourAndAHalfWithNoTaskIsAPlainReminder() {
        assertEquals("REMINDER +5400 reminder", said("remind me in an hour and a half"));
        assertEquals("REMINDER +5400 reminder", said("remind me after an hour and a half"));
        assertEquals("REMINDER +5400 reminder", said("remind me in one and a half hours"));
        assertEquals("REMINDER +5400 reminder", said("remind me in 1.5 hours"));
        assertEquals("REMINDER +1800 reminder", said("remind me in half an hour"));
    }

    @Test public void hourAndAHalfKeepsTheTask() {
        assertEquals("REMINDER +5400 call ravi", said("remind me in an hour and a half to call ravi"));
        assertEquals("REMINDER +5400 call ravi", said("remind me in about an hour and a half to call ravi"));
        assertEquals("REMINDER +9000 call mom", said("remind me in 2 and a half hours to call mom"));
        assertEquals("REMINDER +3600 call ravi", said("remind me in an hour to call ravi"));
    }

    @Test public void timersUnchanged() {
        assertEquals("TIMER", VoiceCommand.parse("set a timer for an hour and a half").type.name());
        assertEquals("5400", VoiceCommand.parse("set a timer for an hour and a half").target);
        assertEquals("5400", VoiceCommand.parse("set a timer for one and a half hours").target);
    }

    @Test public void hindiHalfHours() {
        assertEquals("REMINDER +5400 reminder", said("dedh ghante baad yaad dilana"));
        assertEquals("REMINDER +5400 reminder", said("mujhe dedh ghante ke baad yaad dila do"));
        assertEquals("REMINDER +9000 reminder", said("dhai ghante baad yaad dilana"));
        assertEquals("REMINDER +1800 reminder", said("aadha ghanta baad yaad dilana"));
        assertEquals("REMINDER +5400 paani peena", said("dedh ghante baad yaad dilana paani peena"));
    }

    @Test public void wholeDurationsWithNoTaskStillAsk() {
        assertNull(Reminders.today("remind me in 10 minutes"));
        assertNull(Reminders.today("remind me in an hour"));
    }
}
