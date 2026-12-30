package com.growthos.jarvis;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;

/**
 * A notification while a screen job runs, with a Stop button, like DroidDive's: the job can be ended from the
 * notification shade too, not only with the red Stop button or two Volume Down presses. It goes when the job ends.
 * The Stop button reaches a receiver registered at run time and open only to Jarvis itself (no manifest change,
 * no new permission).
 */
final class JobNotice {
    private JobNotice() { }

    static final String ACTION_STOP = "com.growthos.jarvis.STOP_SCREEN_JOB";
    private static final String CHANNEL = "kalki_screen_job";
    private static final int ID = 47021;
    private static final String INTERNAL = "com.growthos.jarvis.permission.INTERNAL"; // signature permission Jarvis already has
    private static boolean registered;
    private static volatile Context shownBy; // so the notification still goes when Jarvis control was turned off mid-job

    /** The notification's line: the job, shortened, with long numbers hidden (it can show on the lock screen). */
    static String text(String goal) {
        String g = goal == null ? "" : AgentRules.redact(goal.replaceAll("\\(Then the owner said:.*", "").replaceAll("\\s+", " ").trim());
        if (g.length() > 80) g = g.substring(0, 79).trim() + "…";
        return g.isEmpty() ? "Working on your screen job" : g;
    }

    static void show(Context c, String goal) {
        if (c == null) return;
        try {
            Context app = c.getApplicationContext();
            shownBy = app;
            register(app);
            NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Screen jobs", NotificationManager.IMPORTANCE_LOW));
            PendingIntent stop = PendingIntent.getBroadcast(app, 0, new Intent(ACTION_STOP).setPackage(app.getPackageName()),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Notification n = new Notification.Builder(app, CHANNEL).setSmallIcon(R.drawable.ic_jarvis).setColor(Look.EMBER_DEEP)
                    .setContentTitle("Jarvis is working on the screen")
                    .setContentText(text(goal))
                    .setOngoing(true).setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_PROGRESS)
                    .setVisibility(Notification.VISIBILITY_PRIVATE)
                    .addAction(new Notification.Action.Builder(null, "Stop", stop).build()).build();
            nm.notify(ID, n);
        } catch (Exception ex) { ErrorLog.ignored("JobNotice.show", ex); } // no notification permission: the Stop pill still works
    }

    static void hide(Context c) {
        Context app = c != null ? c.getApplicationContext() : shownBy;
        if (app == null) return;
        try {
            NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(ID);
        } catch (Exception ex) { ErrorLog.ignored("JobNotice.hide", ex); }
    }

    private static void register(Context app) {
        if (registered) return;
        BroadcastReceiver r = new BroadcastReceiver() {
            @Override public void onReceive(Context ctx, Intent i) { if (i != null && ACTION_STOP.equals(i.getAction())) ScreenAgent.stopNow(); }
        };
        int flags = android.os.Build.VERSION.SDK_INT >= 33 ? Context.RECEIVER_NOT_EXPORTED : 0;
        app.registerReceiver(r, new IntentFilter(ACTION_STOP), INTERNAL, null, flags); // only Jarvis itself may send it
        registered = true;
    }
}
