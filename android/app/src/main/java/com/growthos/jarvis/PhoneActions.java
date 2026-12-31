package com.growthos.jarvis;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.telecom.TelecomManager;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Offline phone actions for voice commands. Each returns what Jarvis should say. Only public Android APIs. */
final class PhoneActions {
    private PhoneActions() { }

    static String time() {
        return "Boss, it's " + new SimpleDateFormat("h:mm a", Locale.ENGLISH).format(new Date()) + ".";
    }

    static String date() {
        return "Boss, today is " + new SimpleDateFormat("EEEE, d MMMM yyyy", Locale.ENGLISH).format(new Date()) + ".";
    }

    static String battery(Context c) { return battery(c, ""); }

    /** asked: the question; "is it charging" gets a yes or no first. */
    static String battery(Context c, String asked) {
        BatteryManager bm = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
        if (bm == null) return "Boss, I can't read the battery.";
        return batteryWords(bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY), bm.isCharging(), asked);
    }

    static String batteryWords(int pct, boolean charging, String asked) {
        String q = asked == null ? "" : asked.toLowerCase(java.util.Locale.ROOT).trim();
        if (q.matches("(?:am|is|are)\\b.*\\b(?:charging|plugged in)\\b.*|(?:.*\\s)?(?:charging|charge)\\s+(?:pe\\s+|lo\\s+)?(?:ho\\s+raha|ho\\s+rahi|hai|avuthunda|avuthundha|avutunda|avthunda|undha|unda|ekkutunda|ekkuthunda)\\b.*"))
            return (charging ? "Yes Boss, it's charging. " : "No Boss, it isn't charging. ") + "Battery is at " + pct + " percent.";
        return "Boss, battery is at " + pct + " percent" + (charging ? " and charging." : ".");
    }

    /** up, down, max, mute, unmute on the media volume. */
    static String volume(Context c, String a) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return "Boss, I can't change the volume.";
        int s = AudioManager.STREAM_MUSIC, f = AudioManager.FLAG_SHOW_UI;
        try {
            switch (a) {
                case "up": am.adjustStreamVolume(s, AudioManager.ADJUST_RAISE, f); am.adjustStreamVolume(s, AudioManager.ADJUST_RAISE, f); break;
                case "down": am.adjustStreamVolume(s, AudioManager.ADJUST_LOWER, f); am.adjustStreamVolume(s, AudioManager.ADJUST_LOWER, f); break;
                case "max": am.setStreamVolume(s, am.getStreamMaxVolume(s), f); break;
                case "unmute": am.adjustStreamVolume(s, AudioManager.ADJUST_UNMUTE, f); break;
                default: am.adjustStreamVolume(s, AudioManager.ADJUST_MUTE, f); return "Muted, Boss.";
            }
        } catch (SecurityException e) { return "Boss, Android didn't let me change the volume (Do Not Disturb may be on)."; }
        int pct = Math.round(100f * am.getStreamVolume(s) / Math.max(1, am.getStreamMaxVolume(s)));
        return "Volume " + pct + " percent, Boss.";
    }

    static String torch(Context c, boolean on) {
        if (EyesActivity.light(on)) return on ? "Torch on, Boss." : "Torch off, Boss.";
        CameraManager cm = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
        try {
            for (String id : cm.getCameraIdList()) {
                Boolean flash = cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (Boolean.TRUE.equals(flash)) { cm.setTorchMode(id, on); return on ? "Torch on, Boss." : "Torch off, Boss."; }
            }
            return "Boss, this phone has no torch.";
        } catch (Exception e) { return "Boss, the torch is busy (the camera may be open)."; }
    }

    /** "dim the torch" / "torch full karo": Android 13+ phones whose torch has brightness levels (many Motorola phones do). */
    static String torchLevel(Context c, boolean bright) {
        if (Build.VERSION.SDK_INT < 33) return torch(c, true).replace("Torch on, Boss.", "Boss, this phone can't change torch brightness, so I turned it on.");
        CameraManager cm = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
        try {
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics ch = cm.getCameraCharacteristics(id);
                if (!Boolean.TRUE.equals(ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) continue;
                Integer max = ch.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL);
                if (max == null || max <= 1) { cm.setTorchMode(id, true); return "Boss, this phone's torch has one brightness, so I turned it on."; }
                cm.turnOnTorchWithStrengthLevel(id, torchStep(max, bright));
                return bright ? "Torch at full brightness, Boss." : "Torch dimmed, Boss.";
            }
            return "Boss, this phone has no torch.";
        } catch (Exception e) { return "Boss, the torch is busy (the camera may be open)."; }
    }

    /** Full, or about a quarter of full (never 0, which Android refuses). */
    static int torchStep(int max, boolean bright) { return bright ? max : Math.max(1, Math.round(max / 4f)); }

    static Intent alarm(int hour, int minute) {
        return new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, hour).putExtra(AlarmClock.EXTRA_MINUTES, minute)
                .putExtra(AlarmClock.EXTRA_MESSAGE, "Jarvis").putExtra(AlarmClock.EXTRA_SKIP_UI, true);
    }

    /** A repeating alarm: "daily", "weekdays" or "weekends" (anything else rings once). */
    static Intent alarm(int hour, int minute, String repeat) {
        Intent i = alarm(hour, minute);
        int[] days = "daily".equals(repeat) ? new int[]{1, 2, 3, 4, 5, 6, 7} : "weekdays".equals(repeat) ? new int[]{2, 3, 4, 5, 6} : "weekends".equals(repeat) ? new int[]{7, 1}
                : weekDay(repeat) > 0 ? new int[]{weekDay(repeat)} : null; // "weekly:2": every Monday
        if (days == null) return i;
        java.util.ArrayList<Integer> list = new java.util.ArrayList<>(); // java.util.Calendar.SUNDAY is 1 ... SATURDAY is 7
        for (int d : days) list.add(d);
        return i.putExtra(AlarmClock.EXTRA_DAYS, list);
    }

    /** " every day", " on weekdays", " on weekends", " every Monday" or "" for {@link #alarm(int, int, String)}. */
    static String repeatWords(String repeat) {
        if (weekDay(repeat) > 0) return " every " + DAY_NAMES[weekDay(repeat) - 1];
        return "daily".equals(repeat) ? " every day" : "weekdays".equals(repeat) ? " on weekdays" : "weekends".equals(repeat) ? " on weekends" : "";
    }

    private static final String[] DAY_NAMES = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};

    /** 1 (Sunday) … 7 (Saturday) for "weekly:N", else 0. */
    static int weekDay(String repeat) {
        return repeat != null && repeat.matches("weekly:[1-7]") ? repeat.charAt(7) - '0' : 0;
    }

    static Intent timer(int seconds) {
        return new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                .putExtra(AlarmClock.EXTRA_MESSAGE, "Jarvis").putExtra(AlarmClock.EXTRA_SKIP_UI, true);
    }

    /**
     * Android 10+ does not let normal apps switch wifi, bluetooth, data or airplane mode,
     * so these open the right settings page.
     */
    static Intent settings(String what) {
        String a;
        switch (what) {
            case "wifi": a = Settings.ACTION_WIFI_SETTINGS; break;
            case "bluetooth": a = Settings.ACTION_BLUETOOTH_SETTINGS; break;
            case "mobile data": case "data": a = Settings.ACTION_DATA_ROAMING_SETTINGS; break;
            case "data usage": a = android.os.Build.VERSION.SDK_INT >= 28 ? Settings.ACTION_DATA_USAGE_SETTINGS : Settings.ACTION_DATA_ROAMING_SETTINGS; break;
            case "hotspot": a = Settings.ACTION_WIRELESS_SETTINGS; break;
            case "sim": case "sim card": a = Settings.ACTION_WIRELESS_SETTINGS; break; // the SIM cards sit on Network & internet (Connections on Samsung)
            case "location": case "gps": a = Settings.ACTION_LOCATION_SOURCE_SETTINGS; break;
            case "display": case "brightness": a = Settings.ACTION_DISPLAY_SETTINGS; break;
            case "sound": a = Settings.ACTION_SOUND_SETTINGS; break;
            case "battery": a = Intent.ACTION_POWER_USAGE_SUMMARY; break;
            case "apps": case "app": a = Settings.ACTION_APPLICATION_SETTINGS; break;
            case "storage": a = Settings.ACTION_INTERNAL_STORAGE_SETTINGS; break;
            case "security": a = Settings.ACTION_SECURITY_SETTINGS; break;
            case "date and time": a = Settings.ACTION_DATE_SETTINGS; break;
            case "airplane mode": case "flight mode": a = Settings.ACTION_AIRPLANE_MODE_SETTINGS; break;
            case "about phone": a = Settings.ACTION_DEVICE_INFO_SETTINGS; break;
            case "developer options": case "developer": a = Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS; break;
            default: a = Settings.ACTION_SETTINGS;
        }
        return new Intent(a);
    }

    static boolean canCall(Context c) {
        return c.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED;
    }

    /** Places the call when allowed, else opens the dialer with the number. */
    static Intent call(Context c, String digits) {
        return new Intent(canCall(c) ? Intent.ACTION_CALL : Intent.ACTION_DIAL, Uri.parse("tel:" + dialString(digits)));
    }

    /**
     * What to dial for a stored or spoken number. Contacts keep numbers as digits with the country code but no "+"
     * ("919876543210"), so those get their "+" back. A number dialled within India stays as it is: a leading 0 (STD
     * code, or 00 for abroad), a toll-free 1800/1860 number, or 10 digits or fewer. Any other 11 to 15 digits that start
     * with 2 to 9 can only be a country code and number (no Indian number has that shape). An 11-digit 1800/1860 number
     * is Indian toll-free; any other 11 to 15 digits starting with 1 is a US or Canada number and gets its "+".
     * Plain Java (unit-tested).
     */
    static String dialString(String number) {
        if (number == null) return "";
        String n = number.trim();
        if (n.startsWith("+")) return n;
        String d = n.replaceAll("[^0-9]", "");
        if (d.isEmpty() || !d.equals(n.replaceAll("[\\s()-]", ""))) return n; // star codes like *123# dial as said
        if (d.length() <= 10 || d.startsWith("0")) return d;
        if (d.length() == 11 && (d.startsWith("1800") || d.startsWith("1860"))) return d;
        return d.length() <= 15 ? "+" + d : d;
    }

    /** answer, reject, end. Needs the "phone calls" permission. */
    @SuppressWarnings("deprecation")
    static String callControl(Context c, String a) {
        if (c.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED)
            return "Boss, please allow phone calls under Basics to get started in Jarvis setup.";
        TelecomManager tm = (TelecomManager) c.getSystemService(Context.TELECOM_SERVICE);
        if (tm == null) return "Boss, I can't control calls on this phone.";
        try {
            if ("answer".equals(a)) { tm.acceptRingingCall(); return null; }
            return tm.endCall() ? null : "Boss, there is no call to end.";
        } catch (SecurityException e) { return "Boss, Android didn't allow that."; }
    }

    /** Turn-by-turn directions in Google Maps (or any maps app). */
    static Intent navigate(String place) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(TravelMode.uri(place))); // "by bus": the public transport route
        return i;
    }

    /** Opens the camera ready to take a photo; asks for the front camera for a selfie (not all camera apps honour it). */
    static Intent camera(boolean selfie) {
        Intent i = new Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
        ScreenShare.photoAt = android.os.SystemClock.elapsedRealtime();
        if (selfie) i.putExtra("android.intent.extras.CAMERA_FACING", 1).putExtra("android.intent.extras.LENS_FACING_FRONT", 1).putExtra("android.intent.extra.USE_FRONT_CAMERA", true);
        return i;
    }

    /** Opens an AI app (Claude, ChatGPT, Gemini...) with the question typed in, using Android's normal share. */
    static Intent shareText(String pkg, String text) {
        return new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).setPackage(pkg);
    }
}
