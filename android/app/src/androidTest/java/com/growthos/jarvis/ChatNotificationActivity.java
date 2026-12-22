package com.growthos.jarvis;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;

/**
 * Test app only (never part of Jarvis): posts a chat-like notification "Rahul: are you coming?" with a Reply box, as a
 * messaging app would, then closes. A reply typed into that box (by Jarvis, after the owner's yes) reaches
 * {@link Reply}, which shows it in the same notification as "Replied: ..." so the test can see what arrived.
 */
public class ChatNotificationActivity extends Activity {
    static final String CHANNEL = "jarvis_test_chat", KEY = "reply", ACTION = "com.growthos.jarvis.test.REPLY";
    static final int ID = 7301;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (getIntent().getBooleanExtra("cancel", false)) getSystemService(NotificationManager.class).cancel(ID);
        else post(this, getIntent().getStringExtra("title"), getIntent().getStringExtra("text"), true);
        finish();
    }

    static void post(Context c, String title, String text, boolean withReply) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Test chat", NotificationManager.IMPORTANCE_DEFAULT));
        Notification.Builder n = new Notification.Builder(c, CHANNEL).setSmallIcon(android.R.drawable.sym_action_chat)
                .setContentTitle(title == null ? "Rahul" : title).setContentText(text == null ? "are you coming?" : text);
        if (withReply) {
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            PendingIntent pi = PendingIntent.getBroadcast(c, ID, new Intent(ACTION).setClass(c, Reply.class), flags);
            n.addAction(new Notification.Action.Builder(null, "Reply", pi)
                    .addRemoteInput(new RemoteInput.Builder(KEY).setLabel("Reply").build()).build());
        }
        nm.notify(ID, n.build());
    }

    /** Where the Reply box's words arrive. */
    public static class Reply extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            Bundle r = RemoteInput.getResultsFromIntent(i);
            CharSequence words = r == null ? null : r.getCharSequence(KEY);
            post(c, "Rahul", "Replied: " + words, false);
        }
    }
}
