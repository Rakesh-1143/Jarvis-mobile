package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Internet speed tests, a hot or slow phone and blocking a number, in English, Hindi and Telugu. */
public class SpeedAndHeatWordsTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void speedTest() {
        for (String s : new String[]{"check my internet speed", "run a speed test", "what is my internet speed", "internet speed check karo", "net speed test cheyi"}) {
            assertEquals(s, "SEARCH||internet speed test", said(s));
        }
    }

    @Test public void phoneState() {
        assertEquals("INFO|moto14:uptime|", said("phone kab se on hai"));
        assertEquals("INFO|moto14:status|heat", said("why is my phone heating"));
        assertEquals("INFO|moto14:status|heat", said("phone vedi ga undi"));
        assertEquals("INFO|moto14:status|slow", said("phone slow ga undi"));
        assertEquals("TAP|block|", said("block kar do is number ko"));
        assertEquals("TAP|block|", said("is number ko block karo"));
    }
}
