package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** "clear my RAM" checks free memory (nothing is closed without asking); "show my recent files" opens Files. */
public class PhoneMemoryWordsTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void clearRam() {
        for (String s : new String[]{"clear my ram", "free up ram", "clean memory", "clear the phone memory"})
            assertEquals(s, "INFO|moto14:status|slow", said(s));
    }

    @Test public void recentFiles() {
        assertTrue(AppMatcher.isKnownApp("my recent files"));
        assertTrue(AppMatcher.isKnownApp("my documents"));
    }
}
