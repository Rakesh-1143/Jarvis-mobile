package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class KeepAliveTest {
    private static final long MIN = 60 * 1000L;

    @Test public void normalCheckEvery15Minutes() {
        assertEquals(15 * MIN, KeepAlive.CHECK_MS);
        assertEquals(KeepAlive.CHECK_MS, KeepAlive.retryDelay(0));
        assertEquals(KeepAlive.CHECK_MS, KeepAlive.retryDelay(-3));
    }

    @Test public void retriesSoonerAfterFailuresThenBacksOff() {
        assertEquals(2 * MIN, KeepAlive.retryDelay(1));
        assertEquals(4 * MIN, KeepAlive.retryDelay(2));
        assertEquals(8 * MIN, KeepAlive.retryDelay(3));
        assertEquals(15 * MIN, KeepAlive.retryDelay(4)); // never slower than the normal check
        assertEquals(15 * MIN, KeepAlive.retryDelay(500)); // no overflow after many failures
    }
}
