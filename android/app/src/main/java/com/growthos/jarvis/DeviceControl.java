package com.growthos.jarvis;

import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.net.Uri;
import android.provider.Settings;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Phone settings Jarvis can change itself: brightness (level, up/down, auto), media volume to a level,
 * auto-rotate and screen timeout. Brightness, rotation and timeout need the user to allow "Modify system
 * settings" for KALKI once (Android rule); volume needs nothing. Parsing is plain Java (unit-tested).
 */
final class DeviceControl {
    private DeviceControl() { }

    private static final Pattern BRIGHT_SET = Pattern.compile("^(?:set|change|make|put|turn)?\\s*(?:the\\s+)?(?:screen\\s+|display\\s+)?brightness\\s+(?:to\\s+|at\\s+)?(\\d{1,3})\\s*(?:%|percent|per cent)?$");
    private static final Pattern BRIGHT_UP = Pattern.compile("^(?:increase|raise|turn up|boost)\\s+(?:the\\s+)?(?:screen\\s+)?brightness$|^(?:screen\\s+)?brightness\\s+(?:up|higher|increase|more)$|^(?:make\\s+)?(?:the\\s+)?screen\\s+brighter$");
    private static final Pattern BRIGHT_DOWN = Pattern.compile("^(?:decrease|reduce|lower|turn down|dim)\\s+(?:the\\s+)?(?:screen\\s+)?brightness$|^(?:screen\\s+)?brightness\\s+(?:down|lower|decrease|less)$|^(?:make\\s+)?(?:the\\s+)?screen\\s+(?:dimmer|darker)$|^dim (?:the\\s+)?screen$");
    private static final Pattern BRIGHT_MAX = Pattern.compile("^(?:max|maximum|full|highest)\\s+brightness$|^(?:screen\\s+)?brightness\\s+(?:max|full|maximum|highest)$");
    private static final Pattern BRIGHT_MIN = Pattern.compile("^(?:min|minimum|lowest|low)\\s+brightness$|^(?:screen\\s+)?brightness\\s+(?:min|minimum|lowest|low)$");
    private static final Pattern BRIGHT_AUTO = Pattern.compile("^(?:turn|switch)\\s+(on|off)\\s+(?:the\\s+)?(?:auto|automatic|adaptive)\\s+brightness$|^(?:auto|automatic|adaptive)\\s+brightness\\s+(on|off)$|^(enable|disable)\\s+(?:auto|automatic|adaptive)\\s+brightness$");
    private static final Pattern VOLUME_SET = Pattern.compile("^(?:set|change|make|put|turn)?\\s*(?:the\\s+)?(?:media\\s+|music\\s+)?volume\\s+(?:to\\s+|at\\s+)(\\d{1,3})\\s*(?:%|percent|per cent)?$|^(?:the\\s+)?(?:media\\s+)?volume\\s+(\\d{1,3})\\s*(?:%|percent|per cent)$");
    private static final Pattern ROTATE = Pattern.compile("^(?:turn|switch)\\s+(on|off)\\s+(?:the\\s+)?(?:auto[ -]?rotat(?:e|ion)|screen rotation|rotation)$|^(?:auto[ -]?rotat(?:e|ion)|screen rotation|rotation)\\s+(on|off)$|^(lock|unlock)\\s+(?:the\\s+)?(?:screen\\s+)?(?:rotation|orientation)$|^(enable|disable)\\s+(?:the\\s+)?(?:auto[ -]?rotat(?:e|ion)|screen rotation|rotation)$"
            // "turn auto rotate on", "rotate the screen", "stop the screen rotating", "lock the screen in portrait"
            + "|^(?:turn|switch)\\s+(?:the\\s+)?(?:auto[ -]?rotat(?:e|ion)|screen rotation|rotation)\\s+(on|off)$|^(rotate)\\s+(?:the\\s+|my\\s+)?(?:screen|phone|display)$"
            + "|^(stop)\\s+(?:the\\s+)?(?:screen\\s+)?(?:from\\s+)?(?:auto[ -]?)?rotat(?:e|ing|ion)(?:\\s+(?:the\\s+)?screen)?$"
            + "|^(?:lock|keep)\\s+(?:the\\s+)?(?:screen\\s+|phone\\s+)?(?:in\\s+|to\\s+|on\\s+)?(portrait)(?:\\s+mode)?$|^(portrait)\\s+(?:mode\\s+)?(?:lock|only)$");
    private static final Pattern TIMEOUT = Pattern.compile("^(?:set|change|make)?\\s*(?:the\\s+)?screen\\s+(?:timeout|time out|off time|sleep)\\s+(?:to\\s+)?(\\d{1,2})\\s*(seconds?|secs?|minutes?|mins?)$");

    /** "half volume", "set the volume to half", "brightness half", "half brightness": 50 percent. */
    private static final Pattern VOLUME_HALF = Pattern.compile("^(?:(?:set|put|make|turn|keep|bring)\\s+)?(?:the\\s+)?(?:media\\s+|music\\s+)?volume\\s+(?:to\\s+|at\\s+)?(?:half|half way|halfway|fifty fifty)$|^half\\s+(?:the\\s+)?volume$");
    private static final Pattern BRIGHT_HALF = Pattern.compile("^(?:(?:set|put|make|turn|keep|bring)\\s+)?(?:the\\s+)?(?:screen\\s+)?brightness\\s+(?:to\\s+|at\\s+)?(?:half|half way|halfway)$|^half\\s+(?:the\\s+)?brightness$");

    /** {type, target} or null. type: BRIGHTNESS (set:N, up, down, max, min, auto:on/off), VOLUME_SET (N), ROTATE (on/off), SCREEN_TIMEOUT (seconds, up, down). */
    static String[] parse(String t) {
        Matcher m = BRIGHT_SET.matcher(t);
        if (m.matches()) { int p = Integer.parseInt(m.group(1)); return p <= 100 ? new String[]{"BRIGHTNESS", "set:" + p} : null; }
        if (BRIGHT_HALF.matcher(t).matches()) return new String[]{"BRIGHTNESS", "set:50"};
        if (VOLUME_HALF.matcher(t).matches()) return new String[]{"VOLUME_SET", "50"};
        if (BRIGHT_UP.matcher(t).matches()) return new String[]{"BRIGHTNESS", "up"};
        if (BRIGHT_DOWN.matcher(t).matches()) return new String[]{"BRIGHTNESS", "down"};
        if (BRIGHT_MAX.matcher(t).matches()) return new String[]{"BRIGHTNESS", "max"};
        if (BRIGHT_MIN.matcher(t).matches()) return new String[]{"BRIGHTNESS", "min"};
        m = BRIGHT_AUTO.matcher(t);
        if (m.matches()) { String w = first(m); return new String[]{"BRIGHTNESS", "auto:" + (w.equals("on") || w.equals("enable") ? "on" : "off")}; }
        m = VOLUME_SET.matcher(t);
        if (m.matches()) { int p = Integer.parseInt(first(m)); return p <= 100 ? new String[]{"VOLUME_SET", String.valueOf(p)} : null; }
        m = ROTATE.matcher(t);
        if (m.matches()) { String w = first(m); return new String[]{"ROTATE", w.equals("on") || w.equals("unlock") || w.equals("enable") || w.equals("rotate") ? "on" : "off"}; }
        if (t.equals("screen timeout up") || t.equals("screen timeout down")) return new String[]{"SCREEN_TIMEOUT", t.substring(15)};
        m = TIMEOUT.matcher(t);
        if (m.matches()) {
            int n = Integer.parseInt(m.group(1)), secs = m.group(2).startsWith("m") ? n * 60 : n;
            return secs >= 15 && secs <= 30 * 60 ? new String[]{"SCREEN_TIMEOUT", String.valueOf(secs)} : null;
        }
        return null;
    }

    private static String first(Matcher m) {
        for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) return m.group(g);
        return "";
    }

    /** Brightness 0..255 that looks like this slider percent (screens are not linear: 50% on the slider is far below 128). */
    static int brightnessValue(int pct) { return Math.max(1, Math.min(255, Math.round(255f * (float) Math.pow(pct / 100f, 2.2)))); }
    static int brightnessPercent(int value) { return Math.round(100f * (float) Math.pow(value / 255f, 1 / 2.2)); }

    // ---------- doing it (Android) ----------
    static boolean canWrite(Context c) { return Settings.System.canWrite(c); }

    static Intent writeSettingsPage(Context c) {
        return new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + c.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** Spoken reply; null when "Modify system settings" isn't allowed yet. */
    static String brightness(Context c, String target) {
        if (!canWrite(c)) return null;
        android.content.ContentResolver cr = c.getContentResolver();
        try {
            if (target.startsWith("auto:")) {
                boolean on = target.endsWith("on");
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, on ? Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC : Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                return on ? "Auto brightness is on, Boss." : "Auto brightness is off, Boss.";
            }
            int now = brightnessPercent(Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128));
            int pct = target.startsWith("set:") ? Integer.parseInt(target.substring(4)) : target.equals("up") ? Math.min(100, now + 20)
                    : target.equals("down") ? Math.max(5, now - 20) : target.equals("max") ? 100 : 5;
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, brightnessValue(Math.max(1, pct)));
            return "Brightness " + pct + " percent, Boss.";
        } catch (Exception e) { return "Boss, Android didn't let me change the brightness."; }
    }

    static String rotate(Context c, boolean on) {
        if (!canWrite(c)) return null;
        try { Settings.System.putInt(c.getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, on ? 1 : 0); }
        catch (Exception e) { return "Boss, Android didn't let me change rotation."; }
        return on ? "Auto-rotate is on, Boss." : "Auto-rotate is off. The screen stays upright, Boss.";
    }

    /** The lengths Android's own Display page offers. */
    private static final int[] TIMEOUTS = {15, 30, 60, 120, 300, 600, 1800};

    /** The next longer (or shorter) screen timeout, in seconds; the same length when it is already the last one. */
    static int timeoutStep(int now, boolean longer) {
        if (longer) { for (int t : TIMEOUTS) if (t > now) return t; return now; }
        for (int i = TIMEOUTS.length - 1; i >= 0; i--) if (TIMEOUTS[i] < now) return TIMEOUTS[i];
        return now;
    }

    /** target: seconds, or "up" / "down" for the next length. Spoken reply; null when "Modify system settings" isn't allowed yet. */
    static String timeout(Context c, String target) {
        if (!canWrite(c)) return null;
        boolean longer = target.equals("up");
        if (!longer && !target.equals("down")) return timeout(c, Integer.parseInt(target));
        int now = Settings.System.getInt(c.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, 30_000) / 1000, next = timeoutStep(now, longer);
        return next == now ? "Boss, the screen timeout is already at its " + (longer ? "longest." : "shortest.") : timeout(c, next);
    }

    private static String timeout(Context c, int secs) {
        try { Settings.System.putInt(c.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, secs * 1000); }
        catch (Exception e) { return "Boss, Android didn't let me change the screen timeout."; }
        return "Screen turns off after " + (secs % 60 == 0 ? secs / 60 + (secs == 60 ? " minute" : " minutes") : secs + " seconds") + " now, Boss.";
    }

    static String volume(Context c, int pct) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return "Boss, I can't change the volume.";
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        try { am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(max * pct / 100f), AudioManager.FLAG_SHOW_UI); }
        catch (SecurityException e) { return "Boss, Android didn't let me change the volume (Do Not Disturb may be on)."; }
        return "Volume " + pct + " percent, Boss.";
    }
}
