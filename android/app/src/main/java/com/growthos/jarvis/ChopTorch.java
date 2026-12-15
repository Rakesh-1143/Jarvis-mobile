package com.growthos.jarvis;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Handler;
import android.os.Looper;
import java.util.regex.Pattern;

/**
 * Motorola-style "chop twice for the torch": two quick chopping shakes turn the torch on, two more turn it off.
 * Off by default, because the motion sensor has to stay on to notice the chop; "turn on chop for torch" starts it,
 * "turn off chop for torch" stops it and the sensor with it. The sensor runs at a low rate and keeps no history,
 * so it adds no memory; turning the feature off costs nothing.
 */
final class ChopTorch {
    private ChopTorch() { }

    static final String KEY = "chop_torch";
    /** A chop: the whole shake (gravity included) above this, in m/s² (about 2.8 g), well above walking or a bump. */
    static final float CHOP = 27f;
    /** The shake has to settle below this before the next chop counts. */
    static final float CALM = 14f;
    /** Two chops between these many milliseconds apart make one "chop chop". */
    static final long MIN_GAP = 120, MAX_GAP = 900;
    /** After the torch changes, wait this long before another chop chop counts. */
    static final long REST = 1500;

    private static final String WHAT = "(?:chop(?:\\s+chop)?|chop twice|double chop|karate chop|fast flashlight|quick torch)";
    private static final String FOR = "(?:\\s+(?:(?:for|to)\\s+(?:the\\s+)?)?(?:torch|flashlight|flash ?light))?";
    private static final Pattern ON = Pattern.compile("^(?:turn on|switch on|enable|start)\\s+(?:the\\s+)?" + WHAT + FOR + "(?:\\s+feature)?$"
            + "|^" + WHAT + FOR + "\\s+(?:on|chalu karo|on karo|on cheyi|start karo|enable karo)$");
    private static final Pattern OFF = Pattern.compile("^(?:turn off|switch off|disable|stop)\\s+(?:the\\s+)?" + WHAT + FOR + "(?:\\s+feature)?$"
            + "|^" + WHAT + FOR + "\\s+(?:off|band karo|off karo|off cheyi|aapu|disable karo)$");

    /** {"INFO", "moto14:chop", "on" | "off"}, else null. */
    static String[] parse(String t) {
        if (t == null || !(t.contains("chop") || t.contains("fast flash") || t.contains("quick torch"))) return null;
        if (ON.matcher(t).matches()) return new String[]{"INFO", "moto14:chop", "on"};
        if (OFF.matcher(t).matches()) return new String[]{"INFO", "moto14:chop", "off"};
        return null;
    }

    /** Saves the choice, starts or stops the sensor, and gives the words to say. */
    static String set(Context c, boolean on) {
        WakeWordService.prefs(c).edit().putBoolean(KEY, on).apply();
        if (on) start(c); else stop(c);
        return on ? "Done Boss. Chop the phone down twice, quickly, to turn the torch on or off."
                : "Done Boss. Chopping the phone won't change the torch now.";
    }

    /** Pure logic, fed the size of each reading: true when a second chop follows the first in time. */
    static final class Chops {
        private long first = -1;
        private boolean inChop;
        private long restUntil;

        boolean feed(float size, long now) {
            if (now < restUntil) return false;
            if (size < CALM) { inChop = false; if (first >= 0 && now - first > MAX_GAP) first = -1; return false; }
            if (size < CHOP || inChop) return false;
            inChop = true;
            if (first >= 0 && now - first >= MIN_GAP && now - first <= MAX_GAP) { first = -1; restUntil = now + REST; return true; }
            first = now;
            return false;
        }
    }

    private static SensorEventListener listening;
    private static CameraManager.TorchCallback torchWatch;
    private static volatile boolean torchOn;
    private static String torchId;

    /** From the always-on notification listener: starts watching when the feature is on. Safe to call again. */
    static void start(Context c) {
        if (listening != null || !WakeWordService.prefs(c).getBoolean(KEY, false)) return;
        Context app = c.getApplicationContext();
        SensorManager sm = (SensorManager) app.getSystemService(Context.SENSOR_SERVICE);
        Sensor acc = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        CameraManager cm = (CameraManager) app.getSystemService(Context.CAMERA_SERVICE);
        if (acc == null || cm == null) return;
        try {
            for (String id : cm.getCameraIdList())
                if (Boolean.TRUE.equals(cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) { torchId = id; break; }
        } catch (Exception e) { ErrorLog.ignored("ChopTorch.camera", e); }
        if (torchId == null) return;
        Handler main = new Handler(Looper.getMainLooper());
        torchWatch = new CameraManager.TorchCallback() {
            @Override public void onTorchModeChanged(String id, boolean on) { if (id.equals(torchId)) torchOn = on; }
        };
        Chops chops = new Chops();
        listening = new SensorEventListener() {
            @Override public void onSensorChanged(SensorEvent e) {
                if (e.values.length < 3) return;
                float x = e.values[0], y = e.values[1], z = e.values[2];
                if (chops.feed((float) Math.sqrt(x * x + y * y + z * z), e.timestamp / 1_000_000L)) flip(cm);
            }
            @Override public void onAccuracyChanged(Sensor s, int accuracy) { }
        };
        try {
            cm.registerTorchCallback(torchWatch, main);
            sm.registerListener(listening, acc, SensorManager.SENSOR_DELAY_UI, main);
        } catch (Exception e) { stop(app); ErrorLog.ignored("ChopTorch.start", e); }
    }

    /** Sensor off. */
    static void stop(Context c) {
        Context app = c.getApplicationContext();
        SensorManager sm = (SensorManager) app.getSystemService(Context.SENSOR_SERVICE);
        CameraManager cm = (CameraManager) app.getSystemService(Context.CAMERA_SERVICE);
        if (listening != null && sm != null) sm.unregisterListener(listening);
        if (torchWatch != null && cm != null) cm.unregisterTorchCallback(torchWatch);
        listening = null;
        torchWatch = null;
    }

    private static void flip(CameraManager cm) {
        try { cm.setTorchMode(torchId, !torchOn); }
        catch (Exception e) { ErrorLog.ignored("ChopTorch.flip", e); } // the camera app may hold the torch
    }
}
