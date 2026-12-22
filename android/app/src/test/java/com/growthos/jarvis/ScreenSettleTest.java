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

    /** A switch flipped (or a tab selected) is a change, though no words or places moved: no "that changed nothing" after it. */
    @Test public void fingerprintSeesASwitchFlipAndATabSelected() {
        assertNotEquals(ScreenSettle.state(true, false, false), ScreenSettle.state(true, true, false));
        assertNotEquals(ScreenSettle.state(false, false, false), ScreenSettle.state(false, false, true));
        assertNotEquals(ScreenSettle.state(true, true, false), ScreenSettle.state(true, false, true));
        assertEquals(0, ScreenSettle.state(false, false, false)); // plain elements count as before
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

    @Test public void jarvisOwnOverlaysDontCountAsScreenChanges() {
        String own = "com.growthos.jarvis";
        assertFalse(ScreenSettle.counts("com.growthos.jarvis", own)); // the Stop button's caption, the green tap outline
        assertTrue(ScreenSettle.counts("com.google.android.youtube", own));
        assertTrue(ScreenSettle.counts(null, own)); // unknown source: counts, to be safe
        assertTrue(ScreenSettle.counts("com.growthos.jarvis", "")); // own package not known yet: everything counts
    }

    @Test public void busyScreenGoesOnOnceItHoldsStillAfterATapChangedIt() {
        int before = 111, after = 222;
        assertTrue(ScreenSettle.busySettled(before, after, ScreenSettle.BUSY_STABLE_MS));
        assertFalse(ScreenSettle.busySettled(before, after, ScreenSettle.BUSY_STABLE_MS - 1)); // not still long enough
        assertFalse(ScreenSettle.busySettled(before, before, 5_000)); // the tap changed nothing: wait as before
        assertFalse(ScreenSettle.busySettled(0, after, 5_000)); // no fingerprint from before the tap
        assertFalse(ScreenSettle.busySettled(before, 0, 5_000)); // no screen now
        // Still well before the old 1.5 second pause for a tap.
        assertTrue(ScreenSettle.MIN_MS + ScreenSettle.BUSY_STABLE_MS + ScreenSettle.POLL_MS < 1500);
    }

    @Test public void appLaunchWaitsForTheAppItselfPastItsSplashScreen() {
        String yt = "com.google.android.youtube";
        assertEquals(ScreenSettle.WAIT, ScreenSettle.launch("com.android.launcher3", yt, 40, 300, 3000)); // still the launcher
        assertEquals(ScreenSettle.WAIT, ScreenSettle.launch(null, yt, 0, 300, 3000));
        assertEquals(ScreenSettle.WAIT, ScreenSettle.launch(yt, yt, 2, 600, 3000)); // a logo on a blank screen
        assertEquals(ScreenSettle.CHECK, ScreenSettle.launch(yt, yt, ScreenSettle.SPLASH_NODES, 900, 3000)); // real screen: settle now
        assertEquals(ScreenSettle.GO, ScreenSettle.launch("com.android.launcher3", yt, 40, 3000, 3000)); // never longer than this
        assertEquals(ScreenSettle.GO, ScreenSettle.launch(yt, yt, 1, 3200, 3000));
    }

    @Test public void aWaitGoesOnOnlyWhenTheScreenReallyChanged() {
        assertTrue(ScreenSettle.changedSince(10, 20));
        assertFalse(ScreenSettle.changedSince(10, 10));
        assertFalse(ScreenSettle.changedSince(0, 20)); // the AI's screen isn't known: wait the full time
        assertFalse(ScreenSettle.changedSince(10, 0)); // no screen now
    }

    @Test public void countStopsAtTheLimit() {
        assertEquals(0, ScreenSettle.count(null, 5));
    }

    /** afterChange: a change seen late used to settle for at least half a second more, past the longest wait. */
    @Test public void settlingAfterAChangeNeverRunsPastTheLongestWait() {
        assertEquals(1080, ScreenSettle.settleLeft(120, 1200));
        assertEquals(100, ScreenSettle.settleLeft(1100, 1200));
        assertEquals(0, ScreenSettle.settleLeft(1300, 1200));
        for (long t = 0; t <= 2000; t += 40) assertTrue(t + ScreenSettle.settleLeft(t, 2000) <= 2000);
    }
}
