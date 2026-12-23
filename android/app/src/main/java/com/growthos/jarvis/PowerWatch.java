package com.growthos.jarvis;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.BatteryManager;

/**
 * Battery saver, low battery and similar reasons to stop listening for "Hey Jarvis", for {@link WakeWordService}.
 * Main thread only.
 */
final class PowerWatch {
    private final WakeWordService s;

    PowerWatch(WakeWordService s) { this.s = s; }

    /** Why listening should sleep now to save battery, or null. The assist gesture still works while sleeping. */
    String powerReason() {
        SharedPreferences p = WakeWordService.prefs(s);
        android.os.PowerManager pm = (android.os.PowerManager) s.getSystemService(android.content.Context.POWER_SERVICE);
        if (!p.getBoolean(WakeWordService.KEY_SCREEN_OFF, true) && pm != null && !pm.isInteractive()) return "screen is off";
        if (!p.getBoolean(WakeWordService.KEY_SAVE_BATTERY, true)) return null;
        if (pm != null && pm.isPowerSaveMode()) return "Battery Saver is on";
        BatteryManager bm = (BatteryManager) s.getSystemService(android.content.Context.BATTERY_SERVICE);
        if (bm != null && !bm.isCharging() && bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) <= WakeWordService.LOW_BATTERY) return "battery is " + WakeWordService.LOW_BATTERY + "% or less";
        return null;
    }

    void checkPower() {
        if (s.stopping) return;
        String why = powerReason();
        if (why != null && s.mode == WakeWordService.Mode.WAITING) {
            s.powerHold = true;
            s.mode = WakeWordService.Mode.PAUSED; // the audio loop stops and releases the microphone
            WakeWordService.state = "Sleeping: " + why;
            s.updateNotification("Sleeping to save battery (" + why + "). Long-press Home to talk.", false);
            s.models.paused();
        } else if (why == null && s.powerHold && s.mode == WakeWordService.Mode.PAUSED) {
            s.powerHold = false;
            s.startWaiting();
        }
    }
}
