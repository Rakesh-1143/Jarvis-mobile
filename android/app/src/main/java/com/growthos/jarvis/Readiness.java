package com.growthos.jarvis;

import android.Manifest;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import java.util.ArrayList;
import java.util.List;

/**
 * "Full automation" checklist: everything Android makes the owner allow once, in the order that matters most.
 * Used by the setup screen ("7 of 12 ready", "Fix the next one") and by voice ("what do you still need").
 * The wording is plain Java (unit-tested); the checks read Android.
 */
final class Readiness {
    private Readiness() { }

    static final class Item {
        final String key, label, why;
        final boolean ok;
        Item(String key, String label, String why, boolean ok) { this.key = key; this.label = label; this.why = why; this.ok = ok; }
    }

    static List<Item> check(Context c) {
        List<Item> out = new ArrayList<>();
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        boolean unrestricted = pm != null && pm.isIgnoringBatteryOptimizations(c.getPackageName());
        if (Build.VERSION.SDK_INT >= 28) {
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null && am.isBackgroundRestricted()) unrestricted = false;
        }
        out.add(new Item("mic", "Microphone", "so I can hear you", perm(c, Manifest.permission.RECORD_AUDIO)));
        out.add(new Item("wake", "Hey Jarvis on", "so I listen and run automations by myself", WakeWordService.isEnabled(c)));
        out.add(new Item("assistant", "KALKI as default assistant", "so I restart by myself after a reboot or crash", JarvisVoiceInteractionService.isDefaultAssistant(c)));
        out.add(new Item("battery", "Battery unrestricted", "so Android doesn't stop me in the background", unrestricted));
        // Moto G31 and other phones: Battery Saver, "pause app activity if unused" and Data Saver each quietly stop
        // listening or the AI replies in the background, with no message.
        out.add(new Item("saver", "Battery Saver off", "Battery Saver pauses apps in the background, so Hey Jarvis can stop until you turn it off", !powerSave(c)));
        out.add(new Item("unused", "Keep KALKI's permissions", "Android takes away the microphone and other permissions from apps it thinks are unused", !mayPauseUnused(c)));
        out.add(new Item("data", "Background data allowed", "Data Saver blocks the internet in the background, so AI answers fail when the screen is off", !dataSaverBlocks(c)));
        out.add(new Item("alarms", "Alarms and reminders", "so timed automations and reminders run on time", AutomationStore.canExact(c)));
        JarvisNotifications.ensureConnected(c); // access on but the listener dropped: reconnect it while the setup is checked
        out.add(new Item("notifications", "Notification reading", "for Do Not Disturb, silent mode, reading messages and announcing calls", JarvisNotifications.isOn(c)));
        out.add(new Item("control", "Jarvis control", "so I can flip switches and tap, type and scroll in apps", WhatsAppSender.isOn(c)));
        out.add(new Item("write", "Modify system settings", "for brightness, rotation and screen timeout", DeviceControl.canWrite(c)));
        out.add(new Item("contacts", "Contacts", "so I can call and message people by name", Contacts.allowed(c)));
        out.add(new Item("phone", "Phone calls", "so I can call and answer for you", perm(c, Manifest.permission.CALL_PHONE) && perm(c, Manifest.permission.ANSWER_PHONE_CALLS)));
        out.add(new Item("post", "Show notifications", "for reminders and alerts", Build.VERSION.SDK_INT < 33 || perm(c, Manifest.permission.POST_NOTIFICATIONS)));
        out.add(new Item("gemini", "AI key (Gemini, ChatGPT, Claude, Grok or another)", "so I understand anything you say and can do jobs inside apps", GeminiClient.hasKey(c)));
        return out;
    }

    static boolean powerSave(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isPowerSaveMode();
    }

    /** True when Android may take KALKI's permissions away after a few months unused (Android 11+). */
    static boolean mayPauseUnused(Context c) {
        if (Build.VERSION.SDK_INT < 30) return false;
        try { return !c.getPackageManager().isAutoRevokeWhitelisted(); } catch (Exception e) { return false; }
    }

    /** True when Data Saver is on and KALKI is not on its allowed list. */
    static boolean dataSaverBlocks(Context c) {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            return cm != null && cm.getRestrictBackgroundStatus() == android.net.ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED;
        } catch (Exception e) { return false; }
    }

    private static boolean perm(Context c, String p) { return c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }

    /** The settings page that fixes an item, or null when it needs the setup screen (a permission dialog, the key). */
    static Intent fix(Context c, String key) {
        Uri pkg = Uri.parse("package:" + c.getPackageName());
        switch (key) {
            case "assistant": return new Intent(Settings.ACTION_VOICE_INPUT_SETTINGS);
            case "battery": return new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg);
            case "alarms": return Build.VERSION.SDK_INT >= 31 ? new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg) : null;
            case "notifications": return new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
            case "control": return new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            case "write": return new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkg);
            case "saver": return new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS);
            case "unused": return Build.VERSION.SDK_INT >= 30 ? new Intent(Intent.ACTION_AUTO_REVOKE_PERMISSIONS, pkg) : null;
            case "data": return new Intent(Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS, pkg);
            default: return null;
        }
    }

    /** Spoken summary: "Boss, 9 of 12 are ready. Next: Jarvis control, so I can …". */
    static String speak(List<Item> items) {
        int ok = 0;
        Item next = null;
        for (Item i : items) { if (i.ok) ok++; else if (next == null) next = i; }
        if (next == null) return "Boss, everything is set up. I'm fully automatic.";
        int left = items.size() - ok;
        return "Boss, " + ok + " of " + items.size() + " are ready. " + (left == 1 ? "One thing left: " : left + " things left. Next: ") + next.label + ", " + next.why + ".";
    }

    static Item next(List<Item> items) {
        for (Item i : items) if (!i.ok) return i;
        return null;
    }
}
