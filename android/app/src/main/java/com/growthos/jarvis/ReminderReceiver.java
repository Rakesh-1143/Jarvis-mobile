package com.growthos.jarvis;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import org.json.JSONObject;

/** Shows the reminder notification when its alarm fires. */
public final class ReminderReceiver extends BroadcastReceiver {
    static final String CHANNEL = "kalki_reminders";

    @Override public void onReceive(Context c, Intent intent) {
        String action = intent.getAction();
        if (ScheduledSender.ACTION_CANCEL.equals(action)) { ScheduledSender.onAction(c, intent); return; }
        if (!AutomationStore.ACTION_FIRE.equals(action)) return;
        String id = intent.getStringExtra("id"); if (id == null) return;
        JSONObject r = AutomationStore.find(c, id); if (r == null) return;
        if (Automations.KIND.equals(r.optString("kind"))) { // a time-triggered automation
            AutomationStore.afterFire(c, id);
            JSONObject a = Automations.find(c, r.optString("ref"));
            if (a != null) Automations.fire(c, a);
            return;
        }
        if (ScheduledMessages.KIND.equals(r.optString("kind"))) { ScheduledSender.fire(c, r); return; } // a WhatsApp message for now
        if (Quiet.KIND.equals(r.optString("kind"))) { // quiet time is over: sound back on
            if ("dnd".equals(r.optString("mode"))) Extras.dnd(c, false); else Extras.ringer(c, "normal");
            AutomationStore.afterFire(c, id);
            quietOver(c);
            return;
        }
        if (DailyBriefing.KIND.equals(r.optString("kind"))) {
            AutomationStore.afterFire(c, id); // schedule tomorrow's first, so a slow network can't lose it
            DailyBriefing.fire(c, goAsync());
            return;
        }
        String text = r.optString("text", "Reminder");
        long dueAt = r.optLong("dueAt", 0);
        String late = dueAt > 0 ? lateNote(dueAt, System.currentTimeMillis()) : "";
        notify(c, id, text + late, r.optString("repeat", "none"));
        AutomationStore.afterFire(c, id);
        // Also say it when Jarvis is listening and it won't disturb (not in a call, not on silent or vibrate).
        if (WakeWordService.running && DailyBriefing.quietToSpeak(c)) WakeWordService.announce("Boss, reminder: " + text + "." + late);
    }

    /** " (This was due at 9:00 AM but couldn't be shown on time.)" for a reminder shown late, so it is not mistaken for a new one. */
    static String lateNote(long dueAt, long now) {
        java.util.Calendar c = java.util.Calendar.getInstance(); c.setTimeInMillis(dueAt);
        String time = DailyBriefing.spokenTime(c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE));
        java.util.Calendar n = java.util.Calendar.getInstance(); n.setTimeInMillis(now);
        java.util.Calendar y = (java.util.Calendar) n.clone(); y.add(java.util.Calendar.DAY_OF_YEAR, -1);
        String day = sameDay(c, n) ? "at " : sameDay(c, y) ? "yesterday at "
                : "on " + new java.text.SimpleDateFormat("EEE d MMM", java.util.Locale.ENGLISH).format(c.getTime()) + " at ";
        // Neutral reason: this also runs after an app update or restart, not only when the phone was off.
        return " (This was due " + day + time + " but couldn't be shown on time.)";
    }

    private static boolean sameDay(java.util.Calendar a, java.util.Calendar b) {
        return a.get(java.util.Calendar.YEAR) == b.get(java.util.Calendar.YEAR) && a.get(java.util.Calendar.DAY_OF_YEAR) == b.get(java.util.Calendar.DAY_OF_YEAR);
    }

    /** A silent note that the sound is back on. */
    private static void quietOver(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE); if (nm == null) return;
        nm.createNotificationChannel(new NotificationChannel("kalki_quiet", "KALKI quiet time", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(c, "kalki_quiet").setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle("Quiet time is over").setContentText("KALKI turned the sound back on.").setAutoCancel(true).build();
        try { nm.notify(Quiet.ID.hashCode(), n); } catch (SecurityException ex) { ErrorLog.ignored("ReminderReceiver.quietOver", ex); }
    }

    private static void notify(Context c, String id, String text, String repeat) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE); if (nm == null) return;
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "KALKI reminders", NotificationManager.IMPORTANCE_HIGH));
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent tap = PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("none".equals(repeat) ? "KALKI reminder" : "KALKI routine (" + repeat + ")")
            .setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
            .setCategory(Notification.CATEGORY_REMINDER).setAutoCancel(true).setContentIntent(tap).build();
        try { nm.notify(id.hashCode(), n); } catch (SecurityException ex) { ErrorLog.ignored("ReminderReceiver.notify", ex); /* Notifications are turned off. */ }
    }
}
