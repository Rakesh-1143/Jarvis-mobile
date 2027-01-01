package com.growthos.jarvis;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

/**
 * 24/7 watchdog for "Hey Jarvis".
 *
 * While the user has listening turned on, an alarm checks every 15 minutes (and soon after a reboot,
 * an app update, a swipe-away or a crash) that the listening service is really running, and starts
 * it again if it is not. Nothing happens when the user turned listening off.
 *
 * Android rules: since Android 11 an app may switch the microphone on from the background only when
 * it is the default digital assistant, and since Android 14 never straight from the boot message.
 * When Android would not allow it, KALKI shows a notification instead: one tap turns listening back on
 * (a tap is always allowed). It never fails silently.
 */
public final class KeepAlive extends BroadcastReceiver {
    static final String ACTION_CHECK = "com.growthos.jarvis.KEEP_ALIVE_CHECK";
    static final long CHECK_MS = 15 * 60 * 1000L;
    static final String KEY_LAST_CHECK = "keepalive_last_check", KEY_RESTARTS = "keepalive_restarts", KEY_LAST_RESTART = "keepalive_last_restart", KEY_FAILS = "keepalive_fails";
    private static final String CHANNEL = "kalki_keep_alive", EXTRA_WHY = "why";
    private static final int NOTIFICATION_ID = 813, REQUEST = 8130;

    @Override public void onReceive(Context c, Intent i) {
        if (i == null || !ACTION_CHECK.equals(i.getAction())) return;
        check(c, i.getStringExtra(EXTRA_WHY));
    }

    /** Makes sure listening runs if the user wants it; schedules the next check. */
    static void check(Context c, String why) {
        SharedPreferences p = WakeWordService.prefs(c);
        long now = System.currentTimeMillis();
        p.edit().putLong(KEY_LAST_CHECK, now).apply();
        if (!WakeWordService.isEnabled(c)) { cancel(c); return; }
        PlaceWatch.ensure(c);
        JarvisNotifications.ensureConnected(c); // Android dropped the notification listener: messages and calls are read out again by themselves
        if (WakeWordService.running) {
            p.edit().putInt(KEY_FAILS, 0).apply(); // ran fine for a whole check: forget earlier failures
            hideResume(c);
            schedule(c, CHECK_MS, null);
            return;
        }
        if (canStartInBackground(c) && WakeWordService.start(c, null)) {
            p.edit().putInt(KEY_RESTARTS, p.getInt(KEY_RESTARTS, 0) + 1).putLong(KEY_LAST_RESTART, now).apply();
        } else {
            showResume(c, why);
        }
        schedule(c, retryDelay(p.getInt(KEY_FAILS, 0)), null);
    }

    /** Before Android 11 any app could; after that only the default assistant may use the mic from the background. */
    static boolean canStartInBackground(Context c) {
        return Build.VERSION.SDK_INT < 30 || JarvisVoiceInteractionService.isDefaultAssistant(c);
    }

    /** 2, 4, 8 … minutes after repeated failures, never more than the normal 15-minute check. */
    static long retryDelay(int fails) {
        if (fails <= 0) return CHECK_MS;
        long d = 2 * 60 * 1000L << Math.min(fails - 1, 10);
        return Math.min(d, CHECK_MS);
    }

    /** The listening service gave up (for example the microphone was busy for too long): try again later. */
    static void failed(Context c, String why) {
        SharedPreferences p = WakeWordService.prefs(c);
        int fails = p.getInt(KEY_FAILS, 0) + 1;
        p.edit().putInt(KEY_FAILS, fails).apply();
        if (WakeWordService.isEnabled(c)) schedule(c, retryDelay(fails), why);
    }

    /** Listening started: no need for the "tap to resume" notification; keep checking. */
    static void started(Context c) {
        hideResume(c);
        schedule(c, CHECK_MS, null);
    }

    static void schedule(Context c, long delayMs, String why) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long at = System.currentTimeMillis() + Math.max(1000L, delayMs);
        PendingIntent pi = alarm(c, why);
        // An exact alarm also lets Android start the service from the background (Android 12+ rule).
        try {
            // Listening already runs: the routine check needn't be exact, so Android can batch it with other wake-ups (battery).
            if (AutomationStore.canExact(c) && !WakeWordService.running) { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi); return; }
        } catch (SecurityException ex) { ErrorLog.ignored("KeepAlive.schedule", ex); /* exact alarms were turned off */ }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
    }

    static void cancel(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(alarm(c, null));
        hideResume(c);
    }

    private static PendingIntent alarm(Context c, String why) {
        Intent i = new Intent(c, KeepAlive.class).setAction(ACTION_CHECK);
        if (why != null) i.putExtra(EXTRA_WHY, why);
        return PendingIntent.getBroadcast(c, REQUEST, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void showResume(Context c, String why) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "KALKI listening stopped", NotificationManager.IMPORTANCE_DEFAULT));
        boolean mic = c.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED;
        PendingIntent setup = PendingIntent.getActivity(c, REQUEST + 2, new Intent(c, AssistantSetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        // Tapping a notification is always allowed to start the microphone service. Without the permission, open setup instead.
        PendingIntent tap = !mic ? setup : PendingIntent.getForegroundService(c, REQUEST + 1,
                new Intent(c, WakeWordService.class).setAction(WakeWordService.ACTION_RESUME), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String text = (why == null || why.isEmpty() ? "" : why + ". ")
                + (!mic ? "Allow the microphone under Basics to get started in Jarvis setup to turn \"Hey Jarvis\" back on."
                : "Tap to turn \"Hey Jarvis\" back on." + (canStartInBackground(c) ? "" : " Choose KALKI as the default assistant and it restarts by itself."));
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_jarvis).setColor(Look.EMBER_DEEP)
                .setContentTitle("KALKI stopped listening")
                .setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(tap).setAutoCancel(true).setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(null, "Turn on", tap).build())
                .addAction(new Notification.Action.Builder(null, "Setup", setup).build())
                .build();
        try { nm.notify(NOTIFICATION_ID, n); } catch (SecurityException ex) { ErrorLog.ignored("KeepAlive.showResume", ex); /* notifications are off */ }
    }

    static void hideResume(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(NOTIFICATION_ID);
    }
}
