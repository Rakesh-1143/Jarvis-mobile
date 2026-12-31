package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.time.LocalTime;
import org.junit.Test;

/** On now and off again later; quiet from one time to another. */
public class ForAWhileTest {
    private static String two(String t) { return two(t, LocalTime.of(14, 0)); }
    private static String two(String t, LocalTime now) { java.util.List<String> l = ForAWhile.of(t, now); return l == null ? "none" : String.join(" | ", l); }

    @Test public void onForAWhile() {
        for (String t : new String[]{"torch on for 5 minutes", "turn on the torch for 5 minutes", "keep the torch on for 5 minutes", "5 minute ke liye torch on karo", "torch 5 minute ke liye on karo", "torch on karo 5 minute ke liye", "aidu nimishala paatu torch on chey"})
            assertEquals(t, "turn on torch | turn off torch in 5 minutes", two(t));
        assertEquals("turn off wifi | turn on wifi in 10 minutes", two("turn off wifi for 10 minutes"));
        assertEquals("turn off wifi | turn on wifi in 10 minutes", two("wifi off for 10 minutes"));
        assertEquals("turn on hotspot | turn off hotspot in 2 hours", two("turn on hotspot for 2 hours"));
        assertEquals("two jobs for the runner", 2, MultiTask.parts("turn on the torch for 5 minutes").size());
        for (String t : new String[]{"turn on the torch", "turn on the torch in 5 minutes", "silent for 1 hour", "turn on the fan for 5 minutes", "message ravi torch on for 5 minutes", "torch on for ravi"}) assertEquals(t, "none", two(t));
    }

    @Test public void quietBetweenTwoTimes() {
        String night = "at 10 pm put my phone on silent | at 6 am turn off silent mode";
        for (String t : new String[]{"silent the phone from 10 pm to 6 am", "put my phone on silent from 10 pm to 6 am", "raat 10 se subah 6 tak phone silent karo", "ratri 10 nunchi udayam 6 varaku phone silent lo pettu", "keep the phone on silent from 10 to 6 am"}) assertEquals(t, night, two(t));
        assertEquals("every day at 10 pm put my phone on silent | every day at 6 am turn off silent mode", two("silent the phone from 10 pm to 6 am every day"));
        assertEquals("at 2 pm turn on do not disturb | at 4 pm turn off do not disturb", two("do not disturb from 2 to 4 pm", LocalTime.of(9, 0)));
        assertEquals("it has begun already", "turn on do not disturb | at 4 pm turn off do not disturb", two("do not disturb from 2 to 4 pm", LocalTime.of(14, 30)));
        assertEquals("put my phone on silent | at 6 am turn off silent mode", two("silent the phone from 10 pm to 6 am", LocalTime.of(2, 0)));
        assertEquals("no half of the day said", "none", two("silent the phone from 10 to 6"));
    }

    @Test public void quietForAWhile() {
        assertEquals("put my phone on silent for 1 hours", ForAWhile.quiet("phone 1 ghante ke liye silent karo"));
        assertEquals("QUIET_FOR silent +60", said("phone 1 ghante ke liye silent karo"));
        assertEquals("QUIET_FOR silent +60", said("phone ni oka ganta silent lo pettu"));
        assertEquals("RINGER silent ", said("mera phone silent kar dena"));
        assertNull(ForAWhile.quiet("phone silent karo"));
    }

    private static String said(String t) { VoiceCommand v = VoiceCommand.parse(t); return v.type + " " + v.target + " " + v.message; }

    @Test public void atAClockTimeSaidInTheMiddle() {
        assertEquals("AUTOMATION_SAVE once:at:10:00:either phone silent lo pettu", said("10 ki phone silent lo pettu"));
        assertEquals("AUTOMATION_SAVE once:at:10:00:either phone ko silent karo", said("phone ko 10 baje silent karo"));
        assertEquals("AUTOMATION_SAVE once:at:22:00 wifi off karo", said("wifi raat 10 baje off karo"));
        assertEquals("VOLUME_SET 10 ", said("volume 10 ki pettu"));
        assertEquals("BRIGHTNESS set:10 ", said("brightness 10 ki taggichu"));
        assertEquals("put the phone on silent, then turn on torch", Automations.describeSteps(java.util.Arrays.asList("phone silent lo pettu", "turn on torch")));
        assertEquals("turn the sound back on, then stop the music", Automations.describeSteps(java.util.Arrays.asList("silent mode band karo", "gaana band karo")));
        assertEquals("turn on do not disturb, then set brightness to 20 percent", Automations.describeSteps(java.util.Arrays.asList("turn on do not disturb", "set brightness to 20 percent")));
    }

    @Test public void namedTimers() {
        for (String t : new String[]{"rice cooker timer 15 minutes", "set a rice cooker timer 15 minutes", "15 minutes ka rice cooker timer lagao", "rice cooker timer for 15 minutes"}) assertEquals(t, "INFO fun:timer:900 rice cooker", said(t));
        assertEquals("INFO fun:timer:300 egg", said("egg timer 5 minutes"));
        for (String t : new String[]{"start countdown timer 5 minutes", "set a countdown timer for 5 minutes", "timer 5 minutes", "start a new timer 5 minutes"}) assertEquals(t, "TIMER 300 ", said(t));
        assertEquals("the music's", VoiceCommand.Type.AUTOMATION_SAVE, VoiceCommand.parse("sleep timer 20 minutes").type);
        assertEquals("the usual time", "TIMER 1080 ", said("rice timer"));
    }
}
