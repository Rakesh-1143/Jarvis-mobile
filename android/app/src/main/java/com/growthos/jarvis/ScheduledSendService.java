package com.growthos.jarvis;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/**
 * Keeps Jarvis running while a scheduled WhatsApp message counts down and is sent.
 *
 * Without it, when "Hey Jarvis" is off nothing keeps the app in the foreground after the alarm's receiver returns, so
 * Android may freeze or stop Jarvis during the 10-second countdown and the message is not sent until Jarvis is back.
 * A short foreground service (Android's "shortService", at most about 3 minutes, no extra permission) covers exactly
 * that window: {@link ScheduledSender} starts it with its wake lock and stops it when it lets the wake lock go.
 * The 30-minute wait for an unlock is not covered: it is event driven, and {@link ScheduledSender#resume} picks a
 * message up again if Android stopped Jarvis meanwhile. Main thread only.
 */
public final class ScheduledSendService extends Service {
    private static final String CHANNEL = "kalki_whatsapp_sending";
    private static final int NOTIFICATION_ID = 0x5E9D;

    /** Whether a message is being sent right now; read when the service starts, since a stop may come first. */
    private static boolean wanted;
    private static ScheduledSendService instance;

    /** Asks Android to keep Jarvis running. False when Android refused (e.g. the alarm wasn't exact), so it can be logged. */
    static boolean start(Context c) {
        wanted = true;
        if (instance != null) return true;
        Context app = c.getApplicationContext();
        try {
            app.startForegroundService(new Intent(app, ScheduledSendService.class));
            return true;
        } catch (Exception ex) { // ForegroundServiceStartNotAllowedException, SecurityException
            ErrorLog.ignored("ScheduledSendService.start", ex);
            return false;
        }
    }

    /** Nothing is being sent any more. Never stopService(): a stop before startForeground() would crash the app. */
    static void stop() {
        wanted = false;
        if (instance != null) instance.finish();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        instance = this;
        // startForeground() always comes first: Android requires it after startForegroundService().
        if (!foreground() || !wanted) finish();
        return START_NOT_STICKY; // never restarted by itself: ScheduledSender.resume() owns that
    }

    private boolean foreground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.createNotificationChannel(new NotificationChannel(CHANNEL, "KALKI sending a scheduled message", NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_jarvis).setColor(Look.EMBER_DEEP)
                .setContentTitle("Sending your scheduled WhatsApp message").setOngoing(true).build();
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE);
            else startForeground(NOTIFICATION_ID, n);
            return true;
        } catch (Exception ex) {
            ErrorLog.ignored("ScheduledSendService.foreground", ex);
            return false;
        }
    }

    private void finish() {
        if (instance == this) instance = null;
        try { stopForeground(STOP_FOREGROUND_REMOVE); } catch (Exception ex) { ErrorLog.ignored("ScheduledSendService.finish", ex); }
        stopSelf();
    }

    /** A short service's time is up (Android 14+). It must stop now or Android reports the app as not responding. */
    @Override public void onTimeout(int startId) { finish(); }

    @Override public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
