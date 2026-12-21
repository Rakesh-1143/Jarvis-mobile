package com.growthos.jarvis;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MicBusyTest {
    @Test public void beforeListening() {
        assertFalse(MicBusy.atStart(ListenPolicy.MODE_NORMAL, false, false, false));
        assertTrue(MicBusy.atStart(ListenPolicy.MODE_NORMAL, true, true, true)); // another app took the mic
        assertTrue(MicBusy.atStart(ListenPolicy.MODE_IN_COMMUNICATION, false, false, true)); // a voice call, no fast listening
        assertTrue(MicBusy.atStart(ListenPolicy.MODE_IN_CALL, false, true, false));
        assertFalse(MicBusy.atStart(ListenPolicy.MODE_IN_CALL, false, true, true)); // fast listening with control hears in calls
        assertFalse(MicBusy.atStart(ListenPolicy.MODE_RINGTONE, false, false, false));
    }

    @Test public void recognizerErrors() {
        assertTrue(MicBusy.busyError(ListenRecovery.ERROR_AUDIO, ListenPolicy.MODE_NORMAL));
        assertTrue(MicBusy.busyError(ListenRecovery.ERROR_RECOGNIZER_BUSY, ListenPolicy.MODE_NORMAL));
        assertFalse(MicBusy.busyError(ListenRecovery.ERROR_CLIENT, ListenPolicy.MODE_NORMAL));
        assertTrue(MicBusy.busyError(ListenRecovery.ERROR_CLIENT, ListenPolicy.MODE_IN_COMMUNICATION));
        assertFalse(MicBusy.busyError(ListenRecovery.ERROR_NO_MATCH, ListenPolicy.MODE_IN_CALL));
        assertFalse(MicBusy.busyError(ListenRecovery.ERROR_NETWORK, ListenPolicy.MODE_NORMAL));
    }

    @Test public void speaksOnlyOutsideCalls() {
        assertTrue(MicBusy.speak(ListenPolicy.MODE_NORMAL));
        assertFalse(MicBusy.speak(ListenPolicy.MODE_IN_CALL));
        assertFalse(MicBusy.speak(ListenPolicy.MODE_IN_COMMUNICATION));
    }

    @Test public void toastNotRepeatedTooOften() {
        assertTrue(MicBusy.toastDue(-MicBusy.TOAST_GAP_MS, 0));
        assertFalse(MicBusy.toastDue(1000, 5000));
        assertTrue(MicBusy.toastDue(1000, 1000 + MicBusy.TOAST_GAP_MS));
        assertTrue(MicBusy.toastDue(5000, 1000)); // clock went back
    }
}
