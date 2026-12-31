package com.growthos.jarvis;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.AudioManager;
import java.util.regex.Pattern;

/**
 * Motorola-style "flip to silence": while a call rings, turning the phone face down mutes the ringer (and Jarvis's
 * announcement) without rejecting the call. The motion sensor is only on while a call rings, at the slowest rate,
 * so it costs no battery or memory the rest of the time. The ringer comes back as soon as the call stops ringing.
 * On by default; "turn off flip to silence" switches it off.
 * Also "pick up to stop ringing": a phone lying flat, face up, that is picked up while it rings goes quiet too
 * (the caller is still ringing through, so the call can be answered). Same sensor, same time; "turn off pick up to
 * stop ringing" switches only that off.
 */
final class FlipToSilence {
    private FlipToSilence() { }

    static final String KEY = "flip_to_silence";

    /** Face down: gravity on the screen side (z below this, in m/s²) for this many readings in a row (about 0.6 s). */
    static final float DOWN_Z = -8.0f;
    static final int DOWN_READINGS = 3;
    /** Face up or held: z above this. A phone already lying face down when the call came isn't "flipped". */
    static final float UP_Z = -3.0f;

    static final String KEY_LIFT = "pickup_to_silence";
    /** Lying flat, face up: z above this with x and y small, for this many readings, arms the pick-up watch. */
    static final float FLAT_Z = 9.0f, FLAT_XY = 1.5f;
    static final int FLAT_READINGS = 3;
    /** Picked up: tilted so z drops below this for this many readings in a row. */
    static final float LIFTED_Z = 7.0f;
    static final int LIFTED_READINGS = 2;
    /** ...with this much of gravity on the phone's sides (held, not lying on a vibrating table). */
    static final float TILT_XY = 5.0f;

    private static final Pattern LIFT = Pattern.compile("^(?:(turn on|switch on|enable|start|turn off|switch off|disable|stop)\\s+(?:the\\s+)?)?"
            + "(?:pick ?up|lift) to (?:stop ringing|silence|silent|mute)(?:\\s+(?:calls|feature))?"
            + "(?:\\s+(on|chalu karo|on karo|on cheyi|start karo|off|band karo|off karo|off cheyi|aapu))?$");
    private static final Pattern ON = Pattern.compile("^(?:turn on|switch on|enable|start)\\s+(?:the\\s+)?flip to (?:silence|silent|mute)(?:\\s+(?:calls|feature))?$"
            + "|^flip to (?:silence|silent|mute)\\s+(?:on|chalu karo|on karo|on cheyi|start karo)$");
    private static final Pattern OFF = Pattern.compile("^(?:turn off|switch off|disable|stop)\\s+(?:the\\s+)?flip to (?:silence|silent|mute)(?:\\s+(?:calls|feature))?$"
            + "|^flip to (?:silence|silent|mute)\\s+(?:off|band karo|off karo|off cheyi|aapu)$");

    /** {"INFO", "moto14:flip", "on" | "off"} for "turn on flip to silence" and the like, else null. */
    static String[] parse(String t) {
        if (t == null) return null;
        if (t.contains(" to ") && (t.contains("pick") || t.contains("lift"))) {
            java.util.regex.Matcher m = LIFT.matcher(t);
            if (m.matches() && (m.group(1) == null) != (m.group(2) == null)) {
                String w = m.group(1) != null ? m.group(1) : m.group(2);
                boolean off = w.contains("off") || w.contains("disable") || w.contains("stop") || w.contains("band") || w.equals("aapu");
                return new String[]{"INFO", "moto14:lift", off ? "off" : "on"};
            }
        }
        if (!t.contains("flip to")) return null;
        if (ON.matcher(t).matches()) return new String[]{"INFO", "moto14:flip", "on"};
        if (OFF.matcher(t).matches()) return new String[]{"INFO", "moto14:flip", "off"};
        return null;
    }

    /** Saves the choice; the words to say. */
    static String set(Context c, boolean on) {
        WakeWordService.prefs(c).edit().putBoolean(KEY, on).apply();
        return on ? "Done Boss. When a call rings, turn the phone face down to silence it."
                : "Done Boss. Turning the phone face down won't silence calls now.";
    }

    /** Saves the pick-up choice; the words to say. */
    static String setLift(Context c, boolean on) {
        WakeWordService.prefs(c).edit().putBoolean(KEY_LIFT, on).apply();
        return on ? "Done Boss. When a call rings with the phone lying face up, picking it up will stop the ringing."
                : "Done Boss. Picking up the phone won't stop the ringing now.";
    }

    /** Pure logic for "pick up to stop ringing": true once, when a phone lying flat face up has just been picked up. */
    static final class Lift {
        private int flat;
        private boolean armed;
        private int lifted;
        private boolean fired;

        boolean feed(float x, float y, float z) {
            if (fired) return false;
            if (z > FLAT_Z && Math.abs(x) < FLAT_XY && Math.abs(y) < FLAT_XY) { if (++flat >= FLAT_READINGS) armed = true; lifted = 0; return false; }
            flat = 0;
            // Tilted: gravity has moved onto the phone's sides, not just a shake from the ringer's own vibration.
            if (armed && z < LIFTED_Z && z > DOWN_Z && x * x + y * y > TILT_XY * TILT_XY) { if (++lifted >= LIFTED_READINGS) { fired = true; return true; } return false; }
            lifted = 0;
            return false;
        }
    }

    /** Pure logic, fed one reading at a time: true once, when the phone has just been turned face down. */
    static final class Watch {
        private boolean seenUp;
        private int down;
        private boolean fired;

        boolean feed(float z) {
            if (fired) return false;
            if (z > UP_Z) { seenUp = true; down = 0; return false; }
            if (z < DOWN_Z && seenUp) { if (++down >= DOWN_READINGS) { fired = true; return true; } return false; }
            down = 0;
            return false;
        }
    }

    private static SensorEventListener listening;
    private static boolean muted;

    /** Main thread, from the notification listener: a call started ringing. */
    static void ringing(Context c) {
        boolean flipOn = WakeWordService.prefs(c).getBoolean(KEY, true), liftOn = WakeWordService.prefs(c).getBoolean(KEY_LIFT, true);
        if (listening != null || (!flipOn && !liftOn)) return;
        SensorManager sm = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
        Sensor acc = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (acc == null) return;
        Context app = c.getApplicationContext();
        Watch w = new Watch();
        Lift l = new Lift();
        listening = new SensorEventListener() {
            @Override public void onSensorChanged(SensorEvent e) {
                if (e.values.length < 3) return;
                boolean flipped = flipOn && w.feed(e.values[2]);
                boolean picked = liftOn && l.feed(e.values[0], e.values[1], e.values[2]);
                if (flipped || picked) silence(app);
            }
            @Override public void onAccuracyChanged(Sensor s, int accuracy) { }
        };
        try { sm.registerListener(listening, acc, SensorManager.SENSOR_DELAY_NORMAL); }
        catch (Exception e) { listening = null; ErrorLog.ignored("FlipToSilence.ringing", e); }
    }

    /** Main thread: the call stopped ringing (answered, rejected or missed). Sensor off, ringer back. */
    static void stopped(Context c) {
        SensorManager sm = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
        if (listening != null && sm != null) sm.unregisterListener(listening);
        listening = null;
        if (!muted) return;
        muted = false;
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        try { if (am != null) am.adjustStreamVolume(AudioManager.STREAM_RING, AudioManager.ADJUST_UNMUTE, 0); }
        catch (Exception e) { ErrorLog.ignored("FlipToSilence.unmute", e); }
    }

    /** "Stop" or "quiet" while a call rings: the ringer is off until it stops ringing ({@link #stopped}). */
    static void quiet(Context c) { silence(c); }

    private static void silence(Context c) {
        if (muted) return;
        WakeWordService.interruptNow(); // stop "Ravi is calling…" too
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        try {
            if (am != null && am.getRingerMode() == AudioManager.RINGER_MODE_NORMAL) {
                am.adjustStreamVolume(AudioManager.STREAM_RING, AudioManager.ADJUST_MUTE, 0);
                muted = true;
            }
        } catch (Exception e) { ErrorLog.ignored("FlipToSilence.mute", e); }
    }
}
