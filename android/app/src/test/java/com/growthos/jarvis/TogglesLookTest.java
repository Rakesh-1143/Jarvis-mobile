package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Toggles taps a switch as soon as its page shows it steadily, not after a fixed 1.2 s, and never on a first glance. */
public class TogglesLookTest {
    @Test public void waitsForTheSwitchToShowTwice() {
        assertEquals(Toggles.WAIT, Toggles.look(300, true, null));           // first sight
        assertEquals(Toggles.WAIT, Toggles.look(450, false, true));          // its state changed: the page is still filling in
        assertEquals(Toggles.ACT, Toggles.look(600, false, false));          // the same twice: tap now
        assertEquals(Toggles.WAIT, Toggles.look(300, false, false));         // too soon even if steady
    }

    @Test public void givesUpWhereTheOldWaitDid() {
        assertEquals(Toggles.WAIT, Toggles.look(3000, null, null));
        assertEquals(Toggles.GIVE_UP, Toggles.look(Toggles.GIVE_UP_MS, null, null));
        assertEquals(Toggles.ACT, Toggles.look(Toggles.GIVE_UP_MS, true, false)); // seen once at the end: as the old single look did
        assertEquals(Toggles.GIVE_UP_MS, 1200 + 3 * 900);
    }

    @Test public void rowsThatLeadToTheSwitch() {
        // Android 11's Connected devices page has no Bluetooth switch, only this row (and the switch's page says "On").
        org.junit.Assert.assertTrue(Toggles.rowMatches("bluetooth", "Connection preferences Bluetooth, Android Auto "));
        org.junit.Assert.assertFalse(Toggles.rowMatches("bluetooth", "Pair new device "));
        org.junit.Assert.assertFalse(Toggles.rowMatches("bluetooth", "On "));
        assertEquals(2, Toggles.MAX_HOPS);
    }
}
