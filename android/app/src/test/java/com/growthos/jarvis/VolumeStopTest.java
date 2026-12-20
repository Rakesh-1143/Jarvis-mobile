package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

public class VolumeStopTest {
    @Test public void twoQuickPressesStop() {
        assertTrue(VolumeStop.doublePress(1_400, 1_000));
        assertTrue(VolumeStop.doublePress(1_600, 1_000));
    }

    @Test public void slowOrSinglePressesDoNot() {
        assertFalse(VolumeStop.doublePress(1_700, 1_000));
        assertFalse(VolumeStop.doublePress(1_000, 0));
    }

    @Test public void aThirdPressStartsFresh() {
        long t = 50_000;
        assertFalse(VolumeStop.press(t));
        assertTrue(VolumeStop.press(t + 300));
        assertFalse(VolumeStop.press(t + 500)); // not a second stop from the same pair
        assertTrue(VolumeStop.press(t + 900));
    }
}
