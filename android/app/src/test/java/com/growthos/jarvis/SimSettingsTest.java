package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "switch to sim 2", "use sim 1 for data", "sim settings": Android keeps the SIM choice to you, so Jarvis opens the SIM page. */
public class SimSettingsTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target; }

    @Test public void opensTheSimPage() {
        for (String s : new String[]{"switch to sim 2", "use sim 1 for data", "change default sim", "sim settings", "open sim settings",
                "switch data to sim two", "set sim 2 for calls"}) {
            assertEquals(s, "SETTINGS|sim", said(s));
        }
        assertEquals("SETTINGS|sim card", said("open sim card settings"));
    }

    @Test public void othersStay() {
        assertEquals("SETTINGS|data usage", said("open data usage settings"));
        assertEquals("TOGGLE|mobile data", said("turn off mobile data").replaceAll("\\|off$", ""));
    }
}
