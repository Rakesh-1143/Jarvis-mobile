package com.growthos.jarvis;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

/**
 * The always-on notification that Android requires while Jarvis listens, for {@link WakeWordService}.
 */
final class ServiceNotice {
    private final WakeWordService s;

    ServiceNotice(WakeWordService s) { this.s = s; }

    Notification notification(String text, boolean paused) {
        PendingIntent open = PendingIntent.getActivity(s, 0, new Intent(s, AssistantSetupActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(s, 1, new Intent(s, WakeWordService.class).setAction(WakeWordService.ACTION_STOP), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent toggle = PendingIntent.getService(s, 2, new Intent(s, WakeWordService.class).setAction(paused ? WakeWordService.ACTION_RESUME : WakeWordService.ACTION_PAUSE), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(s, WakeWordService.CHANNEL).setSmallIcon(R.drawable.ic_jarvis).setColor(Look.EMBER_DEEP)
                .setContentTitle(paused ? "Jarvis is paused" : "Jarvis is on")
                .setContentText(text)
                .setSubText(aiLabel())
                .setContentIntent(open)
                .setOngoing(true).setCategory(Notification.CATEGORY_SERVICE).setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(null, paused ? "Resume" : "Pause 30 min", toggle).build())
                .addAction(new Notification.Action.Builder(null, "Stop", stop).build()).build();
    }

    /** "AI: Gemini (your key)", or nothing without a key. */
    private String aiLabel() {
        try { return GeminiClient.hasKey(s) ? AiVoice.label(AiProvider.currentProvider(s)) : null; }
        catch (RuntimeException e) { ErrorLog.ignored("ServiceNotice.aiLabel", e); return null; }
    }

    void createChannel() {
        NotificationManager nm = (NotificationManager) s.getSystemService(android.content.Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.createNotificationChannel(new NotificationChannel(WakeWordService.CHANNEL, "Jarvis microphone", NotificationManager.IMPORTANCE_LOW));
    }
}
