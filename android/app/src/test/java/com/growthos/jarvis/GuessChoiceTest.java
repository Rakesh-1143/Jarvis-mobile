package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Found on a moto g31: "convert 10 km to miles" ended up as "next track" through a lower guess "skip". */
public class GuessChoiceTest {
    @Test public void farOffGuessDoesNotReplaceALongCommand() {
        assertFalse(VoiceCommand.closeGuess("convert 10 km 2 miles", "skip"));
        assertFalse(VoiceCommand.closeGuess("how many days until christmas", "next"));
    }

    @Test public void nearGuessStillHelps() {
        assertTrue(VoiceCommand.closeGuess("open you tube music", "open youtube music"));
        assertTrue(VoiceCommand.closeGuess("ope whatsapp", "open whatsapp"));
        assertTrue(VoiceCommand.closeGuess("torch", "torch on"));
    }

    @Test public void toHeardAsTwo() {
        assertArrayEquals(new String[]{"10", "km", "mile"}, Convert.parse("convert 10 km 2 miles"));
        assertArrayEquals(new String[]{"5", "kg", "lb"}, Convert.parse("5 kg too pounds"));
    }

    @Test public void wakePhraseDuringAFollowUpIsANewRequest() {
        assertEquals("", VoiceCommand.afterWake("hey jarvis"));
        assertEquals("", VoiceCommand.afterWake("Hey Jarvis."));
        assertEquals("what time is it", VoiceCommand.afterWake("hey jarvis what time is it"));
        assertEquals("flip a coin", VoiceCommand.afterWake("Jarvis, flip a coin"));
        assertEquals("", VoiceCommand.afterWake("hey kalki"));
        assertNull(VoiceCommand.afterWake("and tomorrow"));
        assertNull(VoiceCommand.afterWake("tell jarvis hello"));
        assertNull(VoiceCommand.afterWake("jarvisville"));
    }
}
