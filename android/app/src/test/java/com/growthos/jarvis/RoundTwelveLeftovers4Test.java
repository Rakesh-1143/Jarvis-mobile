package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Round 12 leftovers: reminders ending on a dangling "to"/"about"/"that", a leading "and", and "ring the bell". */
public class RoundTwelveLeftovers4Test {

    private static VoiceCommand p(String s) { return VoiceCommand.parse(s); }

    @Test public void danglingToIsNoTask() {
        VoiceCommand c = p("remind me at 5 to");
        assertEquals(VoiceCommand.Type.REMINDER, c.type);
        assertEquals("05:00", c.target);
        assertEquals("reminder", c.message);
    }

    @Test public void danglingAboutAfterPmIsNoTask() {
        VoiceCommand c = p("remind me at 5 pm about");
        assertEquals(VoiceCommand.Type.REMINDER, c.type);
        assertEquals("17:00", c.target);
        assertEquals("reminder", c.message);
    }

    @Test public void danglingThatIsNoTask() {
        assertEquals("reminder", p("remind me at 5 that").message);
        assertEquals("reminder", p("remind me tomorrow at 5 that").message);
        assertEquals("reminder", p("remind me tomorrow at 5 to").message);
    }

    @Test public void realTasksAfterThoseWordsUnchanged() {
        assertEquals("call ravi", p("remind me at 5 to call ravi").message);
        assertEquals("the gas is on", p("remind me at 5 pm that the gas is on").message);
        assertEquals("call mom", p("remind me at 5 pm to call mom").message);
    }

    @Test public void leadingAndIsDroppedFromTheTask() {
        VoiceCommand c = p("remind me at 5 and turn on wifi");
        assertEquals(VoiceCommand.Type.REMINDER, c.type);
        assertEquals("turn on wifi", c.message);
        assertEquals("turn on wifi", p("set a reminder at 5 and turn on wifi").message);
        assertEquals("call ravi", p("remind me tomorrow at 5 and call ravi").message);
    }

    @Test public void ringTheBellIsNotACall() {
        assertEquals(VoiceCommand.Type.UNKNOWN, p("ring the bell").type);
        assertEquals(VoiceCommand.Type.UNKNOWN, p("ring a bell").type);
        assertEquals(VoiceCommand.Type.UNKNOWN, p("ring the doorbell").type);
    }

    @Test public void ringingAPersonStillCalls() {
        VoiceCommand c = p("ring ravi");
        assertEquals(VoiceCommand.Type.CALL, c.type);
        assertEquals("ravi", c.target);
    }
}
