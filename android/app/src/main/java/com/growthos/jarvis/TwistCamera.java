package com.growthos.jarvis;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;
import java.util.regex.Pattern;

/**
 * Motorola-style "twist twice for the camera": two quick twists of the wrist open the camera, from anywhere.
 * Off by default, because the turning sensor has to stay on to notice the twist; "turn on twist for camera" starts it
 * and "turn off twist for camera" stops it and the sensor with it. Phones without a turning sensor (gyroscope) say so.
 */
final class TwistCamera {
    private TwistCamera() { }

    static final String KEY = "twist_camera";
    /** A twist: turning faster than this around the phone's long side, in radians a second (about a third of a turn). */
    static final float TWIST = 5.5f;
    /** Turning has to slow below this before the next twist counts. */
    static final float STILL = 2.0f;
    /** Twists back and forth: this many, each the other way from the last, all within WINDOW milliseconds. */
    static final int TWISTS = 3;
    static final long WINDOW = 1200, REST = 2500;

    private static final String WHAT = "(?:twist(?:\\s+twist)?|twist twice|double twist|quick capture)";
    private static final String FOR = "(?:\\s+(?:(?:for|to open|to)\\s+(?:the\\s+)?)?camera)?";
    private static final Pattern ON = Pattern.compile("^(?:turn on|switch on|enable|start)\\s+(?:the\\s+)?" + WHAT + FOR + "(?:\\s+feature)?$"
            + "|^" + WHAT + FOR + "\\s+(?:on|chalu karo|on karo|on cheyi|start karo|enable karo)$");
    private static final Pattern OFF = Pattern.compile("^(?:turn off|switch off|disable|stop)\\s+(?:the\\s+)?" + WHAT + FOR + "(?:\\s+feature)?$"
            + "|^" + WHAT + FOR + "\\s+(?:off|band karo|off karo|off cheyi|aapu|disable karo)$");

    /** {"INFO", "moto14:twist", "on" | "off"}, else null. */
    static String[] parse(String t) {
        if (t == null || !(t.contains("twist") || t.contains("quick capture"))) return null;
        if (ON.matcher(t).matches()) return new String[]{"INFO", "moto14:twist", "on"};
        if (OFF.matcher(t).matches()) return new String[]{"INFO", "moto14:twist", "off"};
        return null;
    }

    /** Saves the choice, starts or stops the sensor, and gives the words to say. */
    static String set(Context c, boolean on) {
        SensorManager sm = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
        if (on && (sm == null || sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE) == null))
            return "Boss, this phone has no turning sensor, so twisting it can't open the camera.";
        WakeWordService.prefs(c).edit().putBoolean(KEY, on).apply();
        if (on) start(c); else stop(c);
        return on ? "Done Boss. Twist your wrist twice, quickly, to open the camera."
                : "Done Boss. Twisting the phone won't open the camera now.";
    }

    /** Pure logic, fed the turning speed around the long side: true once a quick back-and-forth twist is done. */
    static final class Twists {
        private int count;
        private int lastSign;
        private long start;
        private boolean inTwist;
        private long restUntil;

        boolean feed(float speed, long now) {
            if (now < restUntil) return false;
            if (count > 0 && now - start > WINDOW) count = 0;
            if (Math.abs(speed) < STILL) { inTwist = false; return false; }
            if (Math.abs(speed) < TWIST || inTwist) return false;
            inTwist = true;
            int sign = speed > 0 ? 1 : -1;
            if (count == 0 || sign == lastSign) { count = 1; start = now; }
            else count++;
            lastSign = sign;
            if (count >= TWISTS) { count = 0; restUntil = now + REST; return true; }
            return false;
        }
    }

    private static SensorEventListener listening;

    /** From the always-on notification listener: starts watching when the feature is on. Safe to call again. */
    static void start(Context c) {
        if (listening != null || !WakeWordService.prefs(c).getBoolean(KEY, false)) return;
        Context app = c.getApplicationContext();
        SensorManager sm = (SensorManager) app.getSystemService(Context.SENSOR_SERVICE);
        Sensor gyro = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        if (gyro == null) return;
        Twists twists = new Twists();
        listening = new SensorEventListener() {
            @Override public void onSensorChanged(SensorEvent e) {
                if (e.values.length > 1 && twists.feed(e.values[1], e.timestamp / 1_000_000L)) {
                    try { AppOpener.open(app, PhoneActions.camera(false)); }
                    catch (Exception x) { ErrorLog.ignored("TwistCamera.open", x); }
                }
            }
            @Override public void onAccuracyChanged(Sensor s, int accuracy) { }
        };
        try { sm.registerListener(listening, gyro, SensorManager.SENSOR_DELAY_UI, new Handler(Looper.getMainLooper())); }
        catch (Exception e) { listening = null; ErrorLog.ignored("TwistCamera.start", e); }
    }

    /** Sensor off. */
    static void stop(Context c) {
        SensorManager sm = (SensorManager) c.getApplicationContext().getSystemService(Context.SENSOR_SERVICE);
        if (listening != null && sm != null) sm.unregisterListener(listening);
        listening = null;
    }
}
