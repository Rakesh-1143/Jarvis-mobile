package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** "block the last caller", "record this call", "how long has my phone been on", "turn on fast charging". */
public class CallBitsTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target; }

    @Test public void blockedNumbers() {
        for (String s : new String[]{"block the last caller", "unblock ravi", "show blocked numbers", "open blocked contacts",
                "unblock ravi kumar", "who have i blocked"}) {
            assertEquals(s, "INFO|moto14:blocked", said(s));
        }
    }

    @Test public void recordingAndUptime() {
        assertEquals("INFO|moto14:callrecord", said("record this call"));
        assertEquals("INFO|moto14:callrecord", said("turn on call recording"));
        assertEquals("INFO|moto14:uptime", said("how long has my phone been on"));
        assertEquals("INFO|moto14:uptime", said("when did my phone last restart"));
        assertEquals("SETTINGS|battery", said("turn on fast charging"));
        assertEquals("SETTINGS|battery", said("set charging limit to 80"));
        assertNull(CallBits.parse("record a voice note"));
        assertEquals("TAP|block", said("block this number"));
        assertEquals("OPEN_SCREEN|screen_record", said("record my screen"));
    }

    @Test public void uptimeWords() {
        assertEquals("Your phone has been on for 1 minute since it last restarted, Boss.", CallBits.uptime(20_000));
        assertEquals("Your phone has been on for 3 hours and 5 minutes since it last restarted, Boss.", CallBits.uptime((3 * 60 + 5) * 60_000L));
        assertEquals("Your phone has been on for 2 days and 1 hour since it last restarted, Boss.", CallBits.uptime((49 * 60) * 60_000L));
        assertEquals("Your phone has been on for 8 days since it last restarted, Boss. A restart now and then keeps it quick.", CallBits.uptime(8 * 1440 * 60_000L));
    }
}
