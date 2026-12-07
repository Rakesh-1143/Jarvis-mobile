package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

public class PhoneTipsTest {
    @Test public void knowsMotoPhones() {
        assertTrue(PhoneTips.isMoto("motorola"));
        assertTrue(PhoneTips.isMoto("Motorola"));
        assertFalse(PhoneTips.isMoto("samsung"));
        assertFalse(PhoneTips.isMoto(null));
        assertTrue(PhoneTips.MOTO.contains("Unrestricted"));
    }

    @Test public void saysTheMostLikelyReasonFirst() {
        assertTrue(PhoneTips.stopReason(true, false, true, false).startsWith("Battery Saver"));
        assertTrue(PhoneTips.stopReason(false, false, false, true).contains("Unrestricted"));
        assertTrue(PhoneTips.stopReason(false, true, false, false).contains("default assistant"));
        assertTrue(PhoneTips.stopReason(false, true, true, true).contains("Data Saver"));
        assertNull(PhoneTips.stopReason(false, true, false, true));
    }

    @Test public void askingWhyListeningStopped() {
        for (String q : new String[]{"why did you stop listening", "why do you stop listening", "why did you stop working", "why are you not listening",
                "endhuku aagipoyav"})
            assertEquals(q, VoiceCommand.Type.WHY_STOPPED, VoiceCommand.parse(q).type);
    }
}
