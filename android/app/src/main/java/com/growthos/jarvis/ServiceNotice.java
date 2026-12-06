package com.growthos.jarvis;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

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
        return new Notification.Builder(s, WakeWordService.CHANNEL).setSmallIcon(R.drawable.kalki_logo)
                .setContentTitle(paused ? "Jarvis is paused" : "Jarvis is on")
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true).setCategory(Notification.CATEGORY_SERVICE).setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(null, paused ? "Resume" : "Pause 30 min", toggle).build())
                .addAction(new Notification.Action.Builder(null, "Stop", stop).build()).build();
    }

    void createChannel() {
        NotificationManager nm = (NotificationManager) s.getSystemService(android.content.Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.createNotificationChannel(new NotificationChannel(WakeWordService.CHANNEL, "Jarvis microphone", NotificationManager.IMPORTANCE_LOW));
    }
}
