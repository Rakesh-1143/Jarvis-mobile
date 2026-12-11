package com.growthos.jarvis;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.net.Uri;
import android.os.Build;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import org.json.JSONObject;

/**
 * window.JarvisAutomation: phone automation for KALKI using only built-in Android
 * features (AlarmManager, the Clock app, torch, settings panels). It never touches
 * payment or bank apps, and it never sends messages or money.
 */
public final class AutomationBridge {
    private static final int NOTIFY_REQUEST = 1301;
    private final Activity activity;
    /** True only while KALKI's own page is shown: other pages may not set alarms or read reminders. */
    private final java.util.function.BooleanSupplier allowed;
    public AutomationBridge(Activity activity, java.util.function.BooleanSupplier allowed) { this.activity = activity; this.allowed = allowed; }
    private boolean ok() { return allowed == null || allowed.getAsBoolean(); }

    /** Saves a reminder. repeat = none | daily | weekly. Returns JSON {ok, exact}. */
    @JavascriptInterface public String addReminder(String id, String text, double atMillis, String repeat) {
        if (!ok()) return "{\"ok\":false,\"error\":\"not allowed\"}";
        try {
            String r = "daily".equals(repeat) || "weekly".equals(repeat) ? repeat : "none";
            String t = text == null ? "" : text.trim(); if (t.isEmpty()) t = "Reminder";
            if (t.length() > 300) t = t.substring(0, 300);
            if (id == null || !id.matches("[A-Za-z0-9_-]{1,64}")) return "{\"ok\":false,\"error\":\"bad id\"}";
            long at = (long) atMillis, now = System.currentTimeMillis();
            if (at <= now && "none".equals(r)) return "{\"ok\":false,\"error\":\"time is in the past\"}";
            JSONObject o = new JSONObject().put("id", id).put("text", t).put("at", at).put("repeat", r).put("createdAt", now);
            // Repeating routine: keep the clock time (and weekday) of the time given, and start from its next time.
            ClockTimes.ensure(o, java.util.TimeZone.getDefault());
            if (at <= now) o.put("at", ClockTimes.nextFor(o, now, java.util.TimeZone.getDefault()));
            boolean exact = AutomationStore.put(activity, o);
            askNotificationPermission();
            return new JSONObject().put("ok", true).put("exact", exact).toString();
        } catch (Exception e) { return "{\"ok\":false,\"error\":\"could not save\"}"; }
    }
    @JavascriptInterface public String listReminders() {
        if (!ok()) return "[]";
        return AutomationStore.reminders(activity).toString(); // not scheduled messages, quiet time or automations
    }
    @JavascriptInterface public boolean removeReminder(String id) {
        if (!ok()) return false;
        if (id == null) return false;
        JSONObject o = AutomationStore.find(activity, id);
        return o != null && (AutomationStore.isReminder(o) || DailyBriefing.KIND.equals(o.optString("kind"))) && AutomationStore.remove(activity, id);
    }
    @JavascriptInterface public int removeAllReminders() {
        if (!ok()) return 0;
        return AutomationStore.removeAll(activity);
    }
    @JavascriptInterface public boolean exactAlarmsAllowed() {
        if (!ok()) return false;
        return AutomationStore.canExact(activity);
    }
    @JavascriptInterface public void openExactAlarmSettings() {
        if (!ok()) return;
        if (Build.VERSION.SDK_INT < 31) return;
        start(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + activity.getPackageName())));
    }

    /** Sets an alarm in the phone's own Clock app. */
    @JavascriptInterface public boolean setAlarm(int hour, int minute, String label) {
        if (!ok()) return false;
        if (hour < 0 || hour > 23 || minute < 0 || minute > 59) return false;
        Intent i = new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, hour).putExtra(AlarmClock.EXTRA_MINUTES, minute).putExtra(AlarmClock.EXTRA_SKIP_UI, true);
        if (label != null && !label.trim().isEmpty()) i.putExtra(AlarmClock.EXTRA_MESSAGE, label.trim());
        return start(i);
    }
    /** Starts a countdown timer in the phone's own Clock app. */
    @JavascriptInterface public boolean setTimer(int seconds, String label) {
        if (!ok()) return false;
        if (seconds < 1 || seconds > 24 * 3600) return false;
        Intent i = new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, seconds).putExtra(AlarmClock.EXTRA_SKIP_UI, true);
        if (label != null && !label.trim().isEmpty()) i.putExtra(AlarmClock.EXTRA_MESSAGE, label.trim());
        return start(i);
    }
    @JavascriptInterface public boolean showAlarms() {
        if (!ok()) return false;
        return start(new Intent(AlarmClock.ACTION_SHOW_ALARMS));
    }

    /** Turns the flashlight on or off. No permission is needed for this. */
    @JavascriptInterface public boolean flashlight(boolean on) {
        if (!ok()) return false;
        try {
            CameraManager cm = (CameraManager) activity.getSystemService(Activity.CAMERA_SERVICE);
            for (String id : cm.getCameraIdList()) {
                Boolean flash = cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (Boolean.TRUE.equals(flash)) { cm.setTorchMode(id, on); return true; }
            }
        } catch (Exception ex) { ErrorLog.ignored("AutomationBridge.flashlight", ex); }
        return false;
    }

    /** Android does not let apps switch Wi-Fi etc. on by themselves, so this opens the quick panel for one tap. */
    @JavascriptInterface public boolean openPanel(String name) {
        if (!ok()) return false;
        String n = name == null ? "" : name;
        Intent i;
        if ("wifi".equals(n)) i = Build.VERSION.SDK_INT >= 29 ? new Intent(Settings.Panel.ACTION_WIFI) : new Intent(Settings.ACTION_WIFI_SETTINGS);
        else if ("internet".equals(n)) i = Build.VERSION.SDK_INT >= 29 ? new Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) : new Intent(Settings.ACTION_WIRELESS_SETTINGS);
        else if ("volume".equals(n)) i = Build.VERSION.SDK_INT >= 29 ? new Intent(Settings.Panel.ACTION_VOLUME) : new Intent(Settings.ACTION_SOUND_SETTINGS);
        else if ("bluetooth".equals(n)) i = new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
        else if ("display".equals(n)) i = new Intent(Settings.ACTION_DISPLAY_SETTINGS);
        else if ("location".equals(n)) i = new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS);
        else if ("battery".equals(n)) i = new Intent(Intent.ACTION_POWER_USAGE_SUMMARY);
        else if ("dnd".equals(n)) i = new Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS);
        else return false;
        return start(i);
    }

    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            activity.runOnUiThread(() -> activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFY_REQUEST));
    }
    private boolean start(Intent i) {
        try { activity.startActivity(i); return true; } catch (Exception e) { return false; }
    }
}
