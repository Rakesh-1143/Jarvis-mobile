package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** WaitUntil.next: a step goes as soon as what it needs is there, and never later than the old fixed pause. */
public class WaitUntilTest {
    @Test public void goesAsSoonAsReady() {
        assertEquals(WaitUntil.GO, WaitUntil.next(150, 2500, true));
        assertEquals(WaitUntil.GO, WaitUntil.next(0, 2500, true));
    }

    @Test public void looksAgainSoonWhileNotReady() {
        assertEquals(WaitUntil.STEP_MS, WaitUntil.next(150, 2500, false));
        assertEquals(WaitUntil.STEP_MS, WaitUntil.next(0, 1800, false));
    }

    @Test public void neverPastTheOldPause() {
        assertEquals(WaitUntil.GO, WaitUntil.next(2500, 2500, false));
        assertEquals(WaitUntil.GO, WaitUntil.next(9999, 2500, false));
        assertEquals(50, WaitUntil.next(2450, 2500, false));
        for (long t = 0; t < 2500; t += 37) assertTrue(t + WaitUntil.next(t, 2500, false) <= 2500);
    }

    @Test public void aZeroPauseGoesAtOnce() { assertEquals(WaitUntil.GO, WaitUntil.next(0, 0, false)); }
}
