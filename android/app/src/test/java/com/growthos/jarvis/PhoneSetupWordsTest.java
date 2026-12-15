package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Fingerprint, face unlock and screen lock open Security; two apps side by side; the battery percentage switch. */
public class PhoneSetupWordsTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target; }

    @Test public void lockAndFingerprintOpenSecurity() {
        for (String t : new String[]{"add a fingerprint", "set up fingerprint", "change my screen lock", "turn on face unlock",
                "change lock screen password", "open lock screen settings", "change my phone pin"}) {
            assertEquals(t, "SETTINGS|security", said(t));
        }
        assertEquals("LOCK|", said("lock screen"));
        assertEquals("LOCK|", said("lock the phone"));
        assertEquals("INFO|moto14:page", said("turn on fingerprint gestures"));
    }

    @Test public void twoAppsAndBatteryPercentage() {
        assertEquals("PHONE_ACTION|split_screen", said("open two apps side by side"));
        assertEquals("PHONE_ACTION|split_screen", said("use split screen"));
        assertEquals("SETTINGS|battery", said("show battery percentage in status bar"));
        assertEquals("SETTINGS|battery", said("turn on battery percentage"));
        assertEquals("BATTERY|", said("show battery percentage"));
    }
}
