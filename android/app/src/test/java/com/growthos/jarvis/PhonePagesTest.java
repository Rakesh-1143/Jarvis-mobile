package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PhonePagesTest {
    private static String which(String t) { String[] p = PhonePages.parse(t); return p == null ? null : p[2]; }

    @Test public void findsThePage() {
        assertEquals("aod", which("turn on always on display"));
        assertEquals("onehand", which("turn on one handed mode"));
        assertEquals("caption", which("turn on live caption"));
        assertEquals("charge", which("stop charging at 80 percent"));
        assertEquals("charge", which("charge limit 80 percent"));
        assertEquals("longshot", which("take a scrolling screenshot"));
        assertEquals("secure", which("is my phone secure"));
        assertEquals("secure", which("security check"));
        assertNull(which("take a screenshot"));
        assertNull(which("turn on captions")); // in a video: tap its subtitles button
        assertEquals("SCREENSHOT", VoiceCommand.parse("take a screenshot").type.name());
    }

    @Test public void saysHowSecureThePhoneIs() {
        assertEquals("November 5, 2026", PhonePages.patchDate("2026-11-05"));
        assertTrue(PhonePages.secureWords(true, "2026-11-05", "14").startsWith("Boss, your screen lock is on, and the last security update is from November 5, 2026, on Android 14."));
        assertTrue(PhonePages.secureWords(false, "2020-01-01", "10").contains("A PIN or fingerprint is under Security in Settings. The last security update is from January 1, 2020, on Android 10. That update is"));
        assertEquals("Boss, your screen lock is on.", PhonePages.secureWords(true, null, null));
    }
}
