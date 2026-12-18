package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

public class ScreenSettleTest {
    private static final long T = 10_000; // when the wait started

    @Test public void waitsAtLeastTheMinimumAfterAnAction() {
        assertEquals(ScreenSettle.WAIT, ScreenSettle.decide(T + 100, T, 0, 1500));
        assertEquals(ScreenSettle.WAIT, ScreenSettle.decide(T + ScreenSettle.MIN_MS, T, 0, 1500));
    }

    @Test public void quietScreenIsCheckedThenGoes() {
        // No event since the tap: once QUIET_MS has passed, compare the screen.
        assertEquals(ScreenSettle.CHECK, ScreenSettle.decide(T + ScreenSettle.QUIET_MS, T, 0, 1500));
        // An old event from before the tap does not count against the wait.
        assertEquals(ScreenSettle.CHECK, ScreenSettle.decide(T + ScreenSettle.QUIET_MS, T, T - 5_000, 1500));
    }

    @Test public void aChangingScreenKeepsWaiting() {
        long now = T + 900;
        assertEquals(ScreenSettle.WAIT, ScreenSettle.decide(now, T, now - 100, 1500));
        assertEquals(ScreenSettle.CHECK, ScreenSettle.decide(now, T, now - ScreenSettle.QUIET_MS, 1500));
    }

    @Test public void neverWaitsLongerThanTheOldPause() {
        // The screen never stops changing (a video, a spinner): go at the old fixed pause.
        assertEquals(ScreenSettle.GO, ScreenSettle.decide(T + 1500, T, T + 1499, 1500));
        assertEquals(ScreenSettle.GO, ScreenSettle.decide(T + 2600, T, T + 2590, 2500));
        assertEquals(ScreenSettle.WAIT, ScreenSettle.decide(T + 2400, T, T + 2390, 2500));
        assertEquals(ScreenSettle.GO, ScreenSettle.decide(T, T, 0, 0));
    }

    @Test public void shortPausesStayPlainDelays() {
        assertFalse(ScreenSettle.settles(0));
        assertFalse(ScreenSettle.settles(200)); // error retry
        assertTrue(ScreenSettle.settles(900));  // after typing
        assertTrue(ScreenSettle.settles(1500)); // after a tap
        assertTrue(ScreenSettle.settles(2500)); // after opening an app
    }

    @Test public void fingerprintSeesTextAndPlaceChanges() {
        assertEquals(0, ScreenSettle.fingerprint(null));
        int a = ScreenSettle.mix("TextView", "Loading", null, null);
        assertEquals(a, ScreenSettle.mix("TextView", "Loading", null, null));
        assertNotEquals(a, ScreenSettle.mix("TextView", "Results", null, null));
        assertNotEquals(a, ScreenSettle.mix("Button", "Loading", null, null));
        assertNotEquals(a, ScreenSettle.mix("TextView", "Loading", "Search", null));
    }

    @Test public void normalPacingIsFasterThanTheOldFixedPause() {
        // A tap whose screen stops changing 300 ms later can go on well before the old 1.5 seconds.
        long lastEvent = T + 300, first = lastEvent + ScreenSettle.QUIET_MS;
        assertEquals(ScreenSettle.CHECK, ScreenSettle.decide(first, T, lastEvent, 1500));
        assertTrue(first + ScreenSettle.POLL_MS < T + 1500);
    }
}
