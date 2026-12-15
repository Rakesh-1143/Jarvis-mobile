package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "when will the rain stop", "baarish kab rukegi", "garmi kitni hai", "enda entha undi": today's weather. */
public class RainStopAndHeatTest {
    @Test public void weatherWords() {
        for (String s : new String[]{"when will the rain stop", "baarish kab rukegi", "varsham eppudu aagutundi", "garmi kitni hai", "thand kitni hai", "enda entha undi"}) {
            VoiceCommand c = VoiceCommand.parse(s);
            assertEquals(s, VoiceCommand.Type.WEATHER, c.type);
            assertEquals(s, "", c.message);
        }
    }
}
