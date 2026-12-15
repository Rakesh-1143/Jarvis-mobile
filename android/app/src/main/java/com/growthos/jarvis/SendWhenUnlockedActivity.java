package com.growthos.jarvis;

import android.app.Activity;
import android.app.KeyguardManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;

/**
 * "Unlock to send to Ravi", shown over the lock screen when a scheduled WhatsApp message is due and the phone needs
 * a PIN or fingerprint. One touch of the fingerprint sensor (or the PIN, typed by the user on Android's own pad) and
 * {@link ScheduledSender} sends it straight away. Jarvis never sees, stores or types the PIN here.
 * The words of the message are not shown, because anyone can see a lock screen.
 */
public final class SendWhenUnlockedActivity extends Activity {
    private String id;
    /** The screen now showing, if any (main thread only). */
    private static java.lang.ref.WeakReference<SendWhenUnlockedActivity> shown = new java.lang.ref.WeakReference<>(null);

    /** The phone was unlocked (fingerprint while this showed, or any other way): close the screen. */
    static void closeShown() {
        SendWhenUnlockedActivity a = shown.get();
        if (a != null && !a.isFinishing()) a.finish();
    }

    /** That message was cancelled elsewhere (the notification's Cancel): close the screen if it shows that one. */
    static void closeIfShowing(String messageId) {
        SendWhenUnlockedActivity a = shown.get();
        if (a != null && messageId != null && messageId.equals(a.id)) a.finish();
    }

    @Override protected void onDestroy() {
        if (shown.get() == this) shown.clear();
        super.onDestroy();
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
        shown = new java.lang.ref.WeakReference<>(this);
        show(getIntent());
    }

    /** A second message came due while this screen is open (singleTop): show that one, so Cancel stops the right message. */
    @Override protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String next = intent.getStringExtra("id");
        if (next != null && ScheduledSender.activeMessage(next) != null) show(intent);
    }

    private void show(android.content.Intent intent) {
        id = intent.getStringExtra("id");
        JSONObject r = ScheduledSender.activeMessage(id);
        if (r == null) { finish(); return; } // already sent, cancelled, or Jarvis was restarted

        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad, pad, pad);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView title = new TextView(this);
        title.setText("Send WhatsApp message to " + r.optString("to") + "?");
        title.setTextSize(20);
        title.setTextColor(Color.WHITE);
        TextView why = new TextView(this);
        why.setText("It's time for your scheduled message. Your phone is locked, so Android needs you to unlock it first. "
                + "Touch the fingerprint sensor or tap Unlock and send.");
        why.setTextSize(15);
        why.setTextColor(0xFFCCCCCC);
        why.setPadding(0, pad / 2, 0, pad);
        Button send = new Button(this);
        send.setText("Unlock and send");
        send.setOnClickListener(v -> unlockAndSend());
        Button cancel = new Button(this);
        cancel.setText("Don't send");
        cancel.setOnClickListener(v -> { ScheduledSender.cancel(getApplicationContext(), id); finish(); });
        Button later = new Button(this);
        later.setText("Later (send when I unlock)");
        later.setOnClickListener(v -> finish());
        box.addView(title); box.addView(why); box.addView(send); box.addView(cancel); box.addView(later);
        box.setBackgroundColor(0xEE101820);
        setContentView(box);
    }

    @Override protected void onResume() {
        super.onResume();
        KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (km != null && !km.isKeyguardLocked()) done(); // unlocked with the fingerprint while this was showing
    }

    private void unlockAndSend() {
        KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (km == null || !km.isKeyguardLocked() || Build.VERSION.SDK_INT < 27) { done(); return; }
        km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
            @Override public void onDismissSucceeded() { done(); }
            @Override public void onDismissCancelled() { /* still locked: keep waiting, the notification stays */ }
            @Override public void onDismissError() { /* same */ }
        });
    }

    private void done() {
        ScheduledSender.unlocked(getApplicationContext());
        finish();
    }
}
