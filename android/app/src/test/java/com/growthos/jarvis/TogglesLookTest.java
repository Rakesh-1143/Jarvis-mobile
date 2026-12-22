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

    @Test public void neverTapsTheSwitchOfAnotherSetting() {
        org.junit.Assert.assertTrue(Toggles.titleMatches("bluetooth", "Use Bluetooth"));
        org.junit.Assert.assertTrue(Toggles.titleMatches("bluetooth", "Bluetooth"));
        org.junit.Assert.assertTrue(Toggles.titleMatches("wifi", "Wi\u2011Fi"));
        org.junit.Assert.assertTrue(Toggles.titleMatches("hotspot", "Use Wi-Fi hotspot"));
        org.junit.Assert.assertTrue(Toggles.titleMatches("airplane mode", "Airplane mode"));
        org.junit.Assert.assertTrue(Toggles.titleMatches("night light", "Eye Comfort Shield"));
        org.junit.Assert.assertFalse(Toggles.titleMatches("bluetooth", "Bluetooth scanning"));
        org.junit.Assert.assertFalse(Toggles.titleMatches("bluetooth", "Nearby Share"));
        org.junit.Assert.assertFalse(Toggles.titleMatches("bluetooth", "Bluetooth tethering"));
        org.junit.Assert.assertFalse(Toggles.titleMatches("wifi", "Wi-Fi calling"));
        org.junit.Assert.assertFalse(Toggles.titleMatches("wifi", "Wi-Fi scanning"));
        org.junit.Assert.assertFalse(Toggles.titleMatches("wifi", "Wi-Fi hotspot"));
        org.junit.Assert.assertFalse(Toggles.titleMatches("location", "Google Location Accuracy"));
        org.junit.Assert.assertFalse(Toggles.titleMatches("mobile data", "Data Saver"));
        // the old whole-row words matched these, since the summary names Bluetooth
        org.junit.Assert.assertTrue(Toggles.rowMatches("bluetooth", "Bluetooth scanning Allow apps to scan for nearby devices even when Bluetooth is off"));
        // a page's only switch is tapped from the page's words only when the switch itself names nothing
        org.junit.Assert.assertTrue(Toggles.plainSwitchBar("On"));
        org.junit.Assert.assertTrue(Toggles.plainSwitchBar(""));
        org.junit.Assert.assertFalse(Toggles.plainSwitchBar("Use Nearby Share"));
    }
}
