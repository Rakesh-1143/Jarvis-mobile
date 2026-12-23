package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** A speech model removed while Jarvis is using it must be freed later, exactly once, never under the running call. */
public class NativeHoldTest {
    private int freed;

    @Test public void freesAtOnceWhenNobodyUsesIt() {
        NativeHold h = new NativeHold();
        h.free(() -> freed++);
        assertEquals(1, freed);
        assertTrue(h.idle());
    }

    @Test public void waitsForTheLastUser() {
        NativeHold h = new NativeHold();
        h.begin();
        h.begin();
        h.free(() -> freed++);
        assertEquals(0, freed);
        h.end();
        assertEquals("one reply is still being made", 0, freed);
        assertFalse(h.idle());
        h.end();
        assertEquals(1, freed);
        h.begin();
        h.end();
        assertEquals("never freed twice", 1, freed);
    }

    @Test public void aFailedFreeDoesNotStopTheNext() {
        NativeHold h = new NativeHold();
        h.begin();
        h.free(() -> { throw new IllegalStateException("native"); });
        h.free(() -> freed++);
        h.end();
        assertEquals(1, freed);
    }

    @Test public void anExtraEndIsHarmless() {
        NativeHold h = new NativeHold();
        h.end();
        h.begin();
        assertFalse(h.idle());
        h.free(() -> freed++);
        assertEquals(0, freed);
    }
}
