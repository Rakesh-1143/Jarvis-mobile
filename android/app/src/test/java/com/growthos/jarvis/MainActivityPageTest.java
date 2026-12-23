package com.growthos.jarvis;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** When Android stops the page's process, KALKI builds the page again, but not in an endless loop. */
public class MainActivityPageTest {
    @Test public void rebuildsTheFirstTimeAndAfterAWhile() {
        assertFalse(MainActivity.pageLoops(0, 5_000));
        assertFalse(MainActivity.pageLoops(1_000, 60_000));
    }

    @Test public void stopsWhenItEndsAgainWithinSeconds() {
        assertTrue(MainActivity.pageLoops(60_000, 62_000));
    }
}
