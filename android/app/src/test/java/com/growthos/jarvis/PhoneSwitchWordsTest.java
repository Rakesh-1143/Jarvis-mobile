package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Stop screen recording, dark mode schedule, ultra power saving, data saver, hotspot with password, disconnect earbuds. */
public class PhoneSwitchWordsTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void pagesAndShade() {
        assertEquals("NOTIFICATIONS||", said("stop screen recording"));
        assertEquals("NOTIFICATIONS||", said("open the notification shade"));
        assertEquals("SETTINGS|display|", said("schedule dark mode"));
        assertEquals("SETTINGS|battery|", said("turn on ultra power saving"));
        assertEquals("SETTINGS|data usage|", said("turn on data saver"));
        assertEquals("SETTINGS|data usage|", said("turn off data saver"));
        assertEquals("SETTINGS|bluetooth|", said("disconnect my earbuds"));
    }

    @Test public void switchesStay() {
        assertEquals("TOGGLE|hotspot|on", said("turn on hotspot with password"));
        assertEquals("TOGGLE|dark mode|on", said("turn on dark mode"));
        assertEquals("TOGGLE|battery saver|on", said("turn on power saving mode"));
    }

    @Test public void musicVolume() {
        assertEquals("VOLUME|up|", said("increase the volume of music"));
        assertEquals("VOLUME|up|", said("music louder"));
        assertEquals("VOLUME|down|", said("turn down the music"));
        assertEquals("VOLUME|down|", said("lower the music"));
    }
}
