package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import org.junit.Test;

/** "remind me at lunch to eat", "mute everything until morning", "silent mode for the meeting", and one verb for two jobs. */
public class DayWordsTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void partsOfTheDay() {
        assertEquals("REMINDER|13:00|eat", said("remind me at lunch to eat"));
        assertEquals("REMINDER|20:00|take medicine", said("remind me after dinner to take medicine"));
        assertEquals("QUIET_FOR|dnd|07:00", said("mute everything until morning"));
        assertEquals("QUIET_FOR|dnd|+60", said("silent mode for the meeting"));
    }

    @Test public void oneVerbTwoJobs() {
        assertEquals(Arrays.asList("set an alarm for 6", "set a timer for 10 minutes"), MultiTask.parts("set an alarm for 6 and a timer for 10 minutes"));
        assertEquals(Arrays.asList(), MultiTask.parts("add milk and a dozen eggs"));
    }
}
