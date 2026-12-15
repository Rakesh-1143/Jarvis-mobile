package com.growthos.jarvis;

import android.app.NotificationManager;
import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;
import java.util.regex.Pattern;

/**
 * Motorola-style "flip for Do Not Disturb": laying the phone face down on a table turns Do Not Disturb on, and
 * picking it up again turns it back off (only when Jarvis turned it on, so a Do Not Disturb set by hand stays).
 * Off by default, because the motion sensor has to stay on to notice the flip; "turn on flip for dnd" starts it,
 * "turn off flip for dnd" stops it and the sensor with it. The sensor runs at its slowest rate and keeps no history.
 */
final class FlipForDnd {
    private FlipForDnd() { }

    static final String KEY = "flip_dnd";
    /** Face down: gravity on the screen side (z below this, in m/s²) and the phone still. */
    static final float DOWN_Z = -8.5f;
    /** Face up or held: z above this. */
    static final float UP_Z = -4.0f;
    /** Face down this long (ms) before Do Not Disturb goes on, so a phone turned over in the hand doesn't count. */
    static final long DOWN_FOR = 2000;
    /** Up this long (ms) before it goes off again. */
    static final long UP_FOR = 700;

    private static final String WHAT = "(?:flip (?:for|to) (?:dnd|do not disturb|shh+|silence mode)|flip for quiet|face down for (?:dnd|do not disturb))";
    private static final Pattern ON = Pattern.compile("^(?:turn on|switch on|enable|start)\\s+(?:the\\s+)?" + WHAT + "(?:\\s+feature)?$"
            + "|^" + WHAT + "\\s+(?:on|chalu karo|on karo|on cheyi|start karo|enable karo)$");
    private static final Pattern OFF = Pattern.compile("^(?:turn off|switch off|disable|stop)\\s+(?:the\\s+)?" + WHAT + "(?:\\s+feature)?$"
            + "|^" + WHAT + "\\s+(?:off|band karo|off karo|off cheyi|aapu|disable karo)$");

    /** {"INFO", "moto14:flipdnd", "on" | "off"}, else null. */
    static String[] parse(String t) {
        if (t == null || !(t.contains("flip") || t.contains("face down"))) return null;
        if (ON.matcher(t).matches()) return new String[]{"INFO", "moto14:flipdnd", "on"};
        if (OFF.matcher(t).matches()) return new String[]{"INFO", "moto14:flipdnd", "off"};
        return null;
    }

    /** Saves the choice, starts or stops the sensor, and gives the words to say. */
    static String set(Context c, boolean on) {
        WakeWordService.prefs(c).edit().putBoolean(KEY, on).apply();
        if (on) start(c); else stop(c);
        return on ? "Done Boss. Lay the phone face down to turn on Do Not Disturb, and pick it up to turn it off."
                : "Done Boss. Laying the phone face down won't change Do Not Disturb now.";
    }

    /** Pure logic, fed each reading's z: +1 when the phone has lain face down long enough, -1 when it is up again, else 0. */
    static final class Flips {
        private long downSince = -1, upSince = -1;
        private boolean down;

        int feed(float z, long now) {
            if (z < DOWN_Z) {
                upSince = -1;
                if (downSince < 0) downSince = now;
                if (!down && now - downSince >= DOWN_FOR) { down = true; return 1; }
                return 0;
            }
            downSince = -1;
            if (z > UP_Z) {
                if (upSince < 0) upSince = now;
                if (down && now - upSince >= UP_FOR) { down = false; return -1; }
            } else upSince = -1;
            return 0;
        }
    }

    private static SensorEventListener listening;
    /** Jarvis turned Do Not Disturb on for the flip, so picking up may turn it off. */
    private static boolean ours;

    /** From the always-on notification listener: starts watching when the feature is on. Safe to call again. */
    static void start(Context c) {
        if (listening != null || !WakeWordService.prefs(c).getBoolean(KEY, false)) return;
        final Context app = c.getApplicationContext();
        SensorManager sm = (SensorManager) app.getSystemService(Context.SENSOR_SERVICE);
        Sensor acc = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (acc == null) return;
        final Flips flips = new Flips();
        listening = new SensorEventListener() {
            @Override public void onSensorChanged(SensorEvent e) {
                if (e.values.length < 3) return;
                int f = flips.feed(e.values[2], e.timestamp / 1_000_000L);
                if (f != 0) changed(app, f > 0);
            }
            @Override public void onAccuracyChanged(Sensor s, int accuracy) { }
        };
        try { sm.registerListener(listening, acc, SensorManager.SENSOR_DELAY_NORMAL, new Handler(Looper.getMainLooper())); }
        catch (Exception e) { stop(app); ErrorLog.ignored("FlipForDnd.start", e); }
    }

    /** Sensor off. */
    static void stop(Context c) {
        SensorManager sm = (SensorManager) c.getApplicationContext().getSystemService(Context.SENSOR_SERVICE);
        if (listening != null && sm != null) sm.unregisterListener(listening);
        listening = null;
    }

    private static void changed(Context c, boolean faceDown) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        int now = nm.getCurrentInterruptionFilter();
        if (faceDown) {
            if (now != NotificationManager.INTERRUPTION_FILTER_ALL) return; // already quiet: leave it as the owner set it
            ours = Extras.dnd(c, true) != null;
        } else if (ours) {
            ours = false;
            if (now != NotificationManager.INTERRUPTION_FILTER_ALL) Extras.dnd(c, false);
        }
    }
}
