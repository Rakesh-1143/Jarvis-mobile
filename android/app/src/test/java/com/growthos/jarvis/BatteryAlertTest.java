package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BatteryAlertTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "]";
    }

    @Test public void understandsBatteryAlerts() {
        assertEquals("BATTERY_ALERT [up:100]", said("tell me when the battery is full"));
        assertEquals("BATTERY_ALERT [up:100]", said("let me know when charging is done"));
        assertEquals("BATTERY_ALERT [up:100]", said("notify me when my phone is fully charged"));
        assertEquals("BATTERY_ALERT [up:80]", said("alert me when battery reaches 80%"));
        assertEquals("BATTERY_ALERT [up:90]", said("tell me when the battery hits 90 percent"));
        assertEquals("BATTERY_ALERT [down:20]", said("tell me if battery goes below 20 percent"));
        assertEquals("BATTERY_ALERT [down:20]", said("warn me when the battery is low"));
        assertEquals("BATTERY_ALERT [up:100]", said("battery full ayyaka cheppu"));
        assertEquals("BATTERY_ALERT [off]", said("cancel the battery alert"));
        // The battery level question is unchanged
        assertEquals("BATTERY []", said("how much battery do i have"));
        assertEquals("BATTERY []", said("battery entha"));
        assertNull(BatteryAlert.parse("tell me when the battery reaches 150 percent"));
    }

    @Test public void reachedAndWording() {
        assertTrue(BatteryAlert.reached("up:80", 80));
        assertFalse(BatteryAlert.reached("up:80", 79));
        assertTrue(BatteryAlert.reached("down:20", 19));
        assertFalse(BatteryAlert.reached(null, 50));
        assertEquals("Boss, the battery is full. You can unplug the charger.", BatteryAlert.message("up:100", 100, true));
        assertEquals("Boss, the battery is at 80 percent. You can unplug the charger.", BatteryAlert.message("up:80", 80, true));
        assertEquals("Boss, the battery is down to 19 percent. Please charge your phone.", BatteryAlert.message("down:20", 19, false));
        assertEquals("Okay Boss, I'll tell you when the battery is full.", BatteryAlert.confirm("up:100"));
        assertEquals("off", VoiceCommand.fromBrain("BATTERY_ALERT", "off", "").target);
        assertNull(VoiceCommand.fromBrain("BATTERY_ALERT", "up:500", ""));
    }
}
