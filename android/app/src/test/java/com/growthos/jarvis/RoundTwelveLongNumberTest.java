package com.growthos.jarvis;

import static org.junit.Assert.*;

import org.junit.Test;

/** A spoken number far too long for a timer or a picker must not crash the voice loop. */
public class RoundTwelveLongNumberTest {
    @Test public void hugeNumbersDoNotCrash() {
        for (String t : new String[]{"pick a number between 1 and 99999999999999999999",
                "set a timer for 99999999999999999999 minutes", "remind me in 99999999999999999999 minutes to drink water",
                "call ravi in 99999999999999999999 minutes", "count down from 99999999999999999999"}) {
            VoiceCommand c = VoiceCommand.parse(t);
            assertNotNull(t, c);
        }
    }

    @Test public void phoneNumbersStillCall() {
        VoiceCommand c = VoiceCommand.parse("call 9876543210");
        assertEquals(VoiceCommand.Type.CALL, c.type);
    }
}
