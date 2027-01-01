package com.growthos.jarvis;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

/**
 * "Alarms and reminders" (exact alarms) turned on after reminders were already set: those alarms were set the inexact
 * way and may still come minutes late, so every KALKI alarm is set again, on time. Android sends
 * {@link #ACTION_PERMISSION_CHANGED} to {@link BootReceiver} when the user allows it; the setup screen also checks
 * when it comes back to the front, in case the broadcast never came.
 */
final class ExactAlarms {
    private ExactAlarms() { }

    /** AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED (Android 12+), written out for older SDKs. */
    static final String ACTION_PERMISSION_CHANGED = "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED";
    static final String KEY_LAST = "exact_alarms_last";
    static final int UNKNOWN = -1, NOT_ALLOWED = 0, ALLOWED = 1;

    /** The broadcast Android sends when the user allows exact alarms for KALKI. */
    static boolean isPermissionChange(String action) { return ACTION_PERMISSION_CHANGED.equals(action); }

    /**
     * Whether alarms should be set again, given the last value seen ({@link #UNKNOWN} the first time) and the value now.
     * A change either way counts; the first look counts only when exact alarms are allowed (alarms set before may be inexact).
     */
    static boolean shouldReschedule(int last, boolean allowedNow) { return shouldReschedule(Build.VERSION.SDK_INT, last, allowedNow); }

    /** As above for this SDK level: before Android 12 every alarm was always exact, so nothing is ever set again. */
    static boolean shouldReschedule(int sdk, int last, boolean allowedNow) {
        if (sdk < 31) return false;
        if (last == UNKNOWN) return allowedNow;
        return allowedNow != (last == ALLOWED);
    }

    /** From the permission broadcast: set every alarm again now. */
    static void allowed(Context c) {
        boolean now = AutomationStore.canExact(c);
        remember(c, now);
        reschedule(c);
    }

    /** From the setup screen: set every alarm again only when the permission changed since the last look. */
    static void recheck(Context c) {
        try {
            boolean now = AutomationStore.canExact(c);
            int last = prefs(c).getInt(KEY_LAST, UNKNOWN);
            if (!shouldReschedule(last, now)) { if (last != (now ? ALLOWED : NOT_ALLOWED)) remember(c, now); return; }
            remember(c, now);
            reschedule(c);
        } catch (Exception ex) { ErrorLog.ignored("ExactAlarms.recheck", ex); }
    }

    /** After a reboot alarms are set again anyway: only note the value, so the setup screen doesn't do it twice. */
    static void remember(Context c) {
        try { remember(c, AutomationStore.canExact(c)); } catch (Exception ex) { ErrorLog.ignored("ExactAlarms.remember", ex); }
    }

    private static void remember(Context c, boolean now) { prefs(c).edit().putInt(KEY_LAST, now ? ALLOWED : NOT_ALLOWED).apply(); }

    private static SharedPreferences prefs(Context c) { return WakeWordService.prefs(c); }

    /** Reminders, scheduled WhatsApp messages and automations, then the "Hey Jarvis" watchdog, all on exact alarms now. */
    private static void reschedule(Context c) {
        try { AutomationStore.rescheduleAll(c); } catch (Exception ex) { ErrorLog.ignored("ExactAlarms.rescheduleAll", ex); }
        try { PlaceWatch.start(c); } catch (Exception ex) { ErrorLog.ignored("ExactAlarms.places", ex); }
        // The 15-minute watchdog keeps listening (and a WhatsApp message being sent) alive; its exact alarm also lets
        // Android start the service from the background, so it is set again too.
        try {
            if (WakeWordService.isEnabled(c)) KeepAlive.schedule(c, WakeWordService.running ? KeepAlive.CHECK_MS : 15_000L, null);
        } catch (Exception ex) { ErrorLog.ignored("ExactAlarms.keepAlive", ex); }
    }
}
