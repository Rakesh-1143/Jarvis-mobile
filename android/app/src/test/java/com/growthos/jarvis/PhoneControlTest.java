package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PhoneControlTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "]" + (c.message.isEmpty() ? "" : " [" + c.message + "]");
    }

    @Test public void understandsPhoneSettings() {
        assertEquals("BRIGHTNESS [set:50]", said("brightness 50 percent"));
        assertEquals("BRIGHTNESS [set:30]", said("set the brightness to 30%"));
        assertEquals("BRIGHTNESS [up]", said("increase brightness"));
        assertEquals("BRIGHTNESS [down]", said("make the screen dimmer"));
        assertEquals("BRIGHTNESS [max]", said("full brightness"));
        assertEquals("BRIGHTNESS [auto:on]", said("turn on auto brightness"));
        assertEquals("BRIGHTNESS [up]", said("brightness penchu"));
        assertEquals("VOLUME_SET [40]", said("set volume to 40 percent"));
        assertEquals("VOLUME_SET [70]", said("media volume 70%"));
        assertEquals("ROTATE [off]", said("turn off auto rotate"));
        assertEquals("ROTATE [off]", said("lock screen rotation"));
        assertEquals("ROTATE [on]", said("auto rotation on"));
        assertEquals("SCREEN_TIMEOUT [120]", said("set screen timeout to 2 minutes"));
        // Unchanged
        assertEquals("VOLUME [up]", said("volume up"));
        assertEquals("SETTINGS [display]", said("open display settings"));
        assertNull(DeviceControl.parse("brightness 300 percent"));
    }

    @Test public void understandsSwitches() {
        assertEquals("TOGGLE [bluetooth] [on]", said("turn on bluetooth"));
        assertEquals("TOGGLE [wifi] [off]", said("switch off the wi-fi"));
        assertEquals("TOGGLE [airplane mode] [on]", said("flight mode on"));
        assertEquals("TOGGLE [hotspot] [on]", said("turn on hotspot"));
        assertEquals("TOGGLE [mobile data] [off]", said("turn off mobile data"));
        assertEquals("TOGGLE [battery saver] [on]", said("enable battery saver"));
        assertEquals("TOGGLE [dark mode] [on]", said("turn on dark mode"));
        assertEquals("TOGGLE [location] [off]", said("turn off location"));
        assertEquals("TOGGLE [wifi] [on]", said("wifi on cheyyi"));
        assertEquals("TORCH [on]", said("turn on the torch")); // the torch is still switched directly
        assertEquals("DND [on]", said("turn on do not disturb"));
    }

    @Test public void findsTheRightSwitchRow() {
        assertTrue(Toggles.rowMatches("wifi", "Wi‑Fi"));
        assertTrue(Toggles.rowMatches("wifi", "Use Wi-Fi"));
        assertTrue(Toggles.rowMatches("bluetooth", "Use Bluetooth  On"));
        assertTrue(Toggles.rowMatches("mobile data", "Mobile data Jio"));
        assertFalse(Toggles.rowMatches("mobile data", "Data Saver")); // never flips Data Saver by mistake
        assertTrue(Toggles.rowMatches("battery saver", "Use Battery Saver"));
        assertEquals("Wi-Fi", Toggles.spoken("wifi"));
    }

    @Test public void brightnessLooksRight() {
        assertEquals(255, DeviceControl.brightnessValue(100));
        assertTrue(DeviceControl.brightnessValue(50) < 70); // half on the slider is far below 128
        assertEquals(50, DeviceControl.brightnessPercent(DeviceControl.brightnessValue(50)));
        assertEquals("set:50", VoiceCommand.fromBrain("BRIGHTNESS", "set:50", "").target);
        assertNull(VoiceCommand.fromBrain("TOGGLE", "developer options", "on"));
        assertEquals("bluetooth", VoiceCommand.fromBrain("TOGGLE", "Bluetooth", "on").target);
    }
}
