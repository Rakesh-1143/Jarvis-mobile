package com.growthos.jarvis;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The phone's recognizer hears commands; fast listening only takes over where the phone's one can't work. */
public class EarsChoiceTest {
    private static final EarsChoice.Failure NONE = EarsChoice.Failure.NONE, NET = EarsChoice.Failure.NO_INTERNET, START = EarsChoice.Failure.DID_NOT_START;

    @Test public void thePhoneRecognizerHearsCommands() {
        assertFalse(EarsChoice.fast(false, false, false, NONE, 0, true));
        assertFalse("it may have an offline language pack, so it is tried first", EarsChoice.fast(false, false, false, NONE, 0, false));
    }

    @Test public void fastListeningInCallsWithVoiceIdOrByChoice() {
        assertTrue(EarsChoice.fast(true, false, false, NONE, 0, true));
        assertTrue(EarsChoice.fast(false, true, false, NONE, 0, true));
        assertTrue(EarsChoice.fast(false, false, true, NONE, 0, true));
    }

    @Test public void fastListeningForAWhileAfterAFailure() {
        assertTrue(EarsChoice.fast(false, false, false, NET, 1000, false));
        assertFalse("internet is back", EarsChoice.fast(false, false, false, NET, 1000, true));
        assertTrue(EarsChoice.fast(false, false, false, START, 1000, true));
        assertFalse("tried again later", EarsChoice.fast(false, false, false, START, EarsChoice.FAILED_MS, true));
    }
}
