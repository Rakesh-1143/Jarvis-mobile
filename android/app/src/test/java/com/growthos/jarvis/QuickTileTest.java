package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class QuickTileTest {
    @Test public void tapOpensTalkOrSetup() {
        assertEquals(QuickTile.Target.TALK, QuickTile.target(true));
        assertEquals(QuickTile.Target.SETUP, QuickTile.target(false)); // no microphone yet: setup asks for it
    }

    @Test public void litOnlyWhileHeyJarvisRuns() {
        assertTrue(QuickTile.active(true, true));
        assertFalse(QuickTile.active(true, false)); // a one-off command from the tile or shortcut
        assertFalse(QuickTile.active(false, true)); // switched on but Android stopped it
        assertFalse(QuickTile.active(false, false));
        assertEquals("Hey Jarvis is on", QuickTile.state(true));
    }

    @Test public void labelsAndLockScreen() {
        assertEquals("KALKI", QuickTile.LABEL);
        assertEquals("Tap to talk", QuickTile.SUBTITLE);
        assertTrue(QuickTile.unlockFirst(true));
        assertFalse(QuickTile.unlockFirst(false));
    }
}
