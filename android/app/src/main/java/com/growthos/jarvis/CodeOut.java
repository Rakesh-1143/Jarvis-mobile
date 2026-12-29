package com.growthos.jarvis;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/** Where Jarvis's code can go: the clipboard, Downloads, another app the owner picks, or a notification that opens it. */
final class CodeOut {
    private CodeOut() { }

    private static final String CHANNEL = "kalki_code";
    private static final int NOTICE = 47031;

    /** Copies the code; returns what to say. */
    static String copy(Context c, CodeDesk.Version v) {
        try {
            ((ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText(v.name, v.code));
            return "Copied, Boss.";
        } catch (RuntimeException e) { ErrorLog.ignored("CodeOut.copy", e); return "Boss, I couldn't copy it."; } // too big for the clipboard
    }

    /** The share sheet with the code as text; the owner picks the app and sends it. */
    static Intent share(CodeDesk.Version v) {
        return Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, v.name).putExtra(Intent.EXTRA_TEXT, v.code), "Share " + v.name);
    }

    /** Saves the file in Downloads; said gets the result on the main thread. */
    static void save(Context c, CodeDesk.Version v, Consumer<String> said) {
        final Context app = c.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        if (Build.VERSION.SDK_INT < 29) { said.accept("Boss, this Android version can't save it to Downloads. Use share instead."); return; }
        new Thread(() -> {
            String words;
            Uri at = null;
            try {
                ContentValues f = new ContentValues();
                f.put(MediaStore.Downloads.DISPLAY_NAME, v.name);
                f.put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream"); // a text type would turn "app.py" into "app.py.txt"
                at = app.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, f);
                if (at == null) throw new java.io.IOException("no Downloads folder");
                try (OutputStream o = app.getContentResolver().openOutputStream(at)) {
                    if (o == null) throw new java.io.IOException("can't write");
                    o.write(v.code.getBytes(StandardCharsets.UTF_8));
                }
                words = "Saved in Downloads as " + v.name + ", Boss.";
            } catch (java.io.IOException | RuntimeException e) {
                ErrorLog.ignored("CodeOut.save", e);
                if (at != null) try { app.getContentResolver().delete(at, null, null); } catch (RuntimeException ex) { ErrorLog.ignored("CodeOut.save", ex); }
                words = "Boss, I couldn't save it. Check the free space on your phone.";
            }
            final String result = words;
            main.post(() -> said.accept(result));
        }, "jarvis-code-download").start();
    }

    /** "Your code is ready", for when the code screen isn't open. False when Jarvis may not show notifications. */
    static boolean notice(Context c, CodeDesk.Version v) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null || !nm.areNotificationsEnabled()) return false;
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Code Jarvis wrote", NotificationManager.IMPORTANCE_DEFAULT));
            PendingIntent open = PendingIntent.getActivity(c, 0, CodeTalk.screen(c), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            nm.notify(NOTICE, new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_jarvis).setColor(Look.EMBER_DEEP).setContentTitle("Your code is ready")
                    .setContentText(v.name).setContentIntent(open).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).build());
            return true;
        } catch (RuntimeException e) { ErrorLog.ignored("CodeOut.notice", e); return false; }
    }

    static void clearNotice(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(NOTICE);
    }
}
