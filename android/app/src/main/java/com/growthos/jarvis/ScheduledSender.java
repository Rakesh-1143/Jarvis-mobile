package com.growthos.jarvis;

import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Sends a scheduled WhatsApp message by itself when its time comes (see {@link ScheduledMessages} for the words).
 *
 * Saved in {@link AutomationStore}, so Android's AlarmManager wakes the phone exactly on time even in Doze and battery
 * saver, and the alarm is set again after a restart. When it fires:
 *  1. a "Sending to Ravi in 10 seconds" notification with Cancel, and Jarvis says it (never the words: others may hear);
 *  2. the screen wakes; a lock screen without a PIN (or with Smart Lock) is dismissed; with a PIN, Jarvis waits for the
 *     user to unlock (up to 30 minutes) and then sends;
 *  3. the WhatsApp chat opens with the words typed, and Jarvis control (accessibility) presses Send only when the box
 *     holds exactly those words;
 *  4. a notification says "Sent", or "Not sent: tap to send" with the chat one tap away. A phone that was locked is
 *     locked again.
 * Main thread only.
 */
final class ScheduledSender {
    private ScheduledSender() { }

    static final String CHANNEL = "kalki_whatsapp_later";
    static final String ACTION_CANCEL = "com.growthos.jarvis.whatsapp_later.CANCEL";
    private static final int HEADS_SECONDS = 10;
    private static final long BUSY_RETRY_MS = 30_000L, UNLOCK_WAIT_MS = 30 * 60_000L, CONTROL_RETRY_MS = 2_000L;
    private static final int BUSY_TRIES = 20, CONTROL_TRIES = 5;
    private static final Handler main = new Handler(Looper.getMainLooper());

    /** Messages whose time has come, by id: already out of AutomationStore, so they can't fire twice. */
    private static final Map<String, JSONObject> active = new ConcurrentHashMap<>();
    /** Waiting for the user to unlock the phone. */
    private static final Set<String> waitingUnlock = ConcurrentHashMap.newKeySet();
    private static BroadcastReceiver unlockReceiver;
    private static PowerManager.WakeLock cpu;

    // ---------- saving ----------

    /** Saves and schedules it. The result has "exact" = false when Android may run it a few minutes late. */
    static JSONObject save(Context c, String to, String number, String pkg, String text, long at) throws Exception {
        long now = System.currentTimeMillis();
        JSONObject r = new JSONObject().put("id", "wa-" + now).put("kind", ScheduledMessages.KIND)
                .put("text", "WhatsApp to " + to + ": " + text).put("to", to).put("number", number).put("pkg", pkg)
                .put("message", text).put("at", at).put("repeat", "none").put("createdAt", now);
        boolean exact = AutomationStore.put(c, r);
        return new JSONObject(r.toString()).put("exact", exact);
    }

    /** Scheduled messages not sent yet, soonest first. */
    static List<JSONObject> pending(Context c) {
        List<JSONObject> out = new ArrayList<>();
        JSONArray a = AutomationStore.all(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && ScheduledMessages.KIND.equals(o.optString("kind"))) out.add(o);
        }
        out.sort((x, y) -> Long.compare(x.optLong("at"), y.optLong("at")));
        return out;
    }

    /** Cancels one, whether it is still waiting for its time or about to be sent. */
    static boolean cancel(Context c, String id) {
        boolean found = AutomationStore.remove(c, id);
        if (active.remove(id) != null) found = true;
        waitingUnlock.remove(id);
        cancelNotification(c, id);
        if (active.isEmpty()) { stopUnlockWait(c); release(); }
        return found;
    }

    /** The Cancel button on the "Sending in 10 seconds" or "Unlock to send" notification. */
    static void onAction(Context c, Intent i) {
        String id = i.getStringExtra("id");
        if (id == null || !ACTION_CANCEL.equals(i.getAction())) return;
        JSONObject r = active.get(id);
        cancel(c, id);
        if (r != null) WakeWordService.announce("Okay Boss, the message to " + r.optString("to") + " is cancelled.");
    }

    // ---------- the time has come ----------

    /** The alarm went off (from {@link ReminderReceiver}). */
    static void fire(Context c, JSONObject r) {
        Context app = c.getApplicationContext();
        String id = r.optString("id");
        AutomationStore.remove(app, id);
        active.put(id, r);
        holdCpu(app);
        if (!WhatsAppSender.isOn(app)) { attempt(app, id, 0); return; } // no countdown: the user taps Send anyway
        notify(app, id, ScheduledMessages.heads(r.optString("to"), HEADS_SECONDS), "Tap Cancel to stop it.", true, null, true);
        if (DailyBriefing.quietToSpeak(app)) WakeWordService.announce("Boss, " + ScheduledMessages.heads(r.optString("to"), HEADS_SECONDS));
        main.postDelayed(() -> attempt(app, id, 0), HEADS_SECONDS * 1000L);
    }

    /** A message whose time passed long ago while the phone was off (from {@link AutomationStore#rescheduleAll}). */
    static void missed(Context c, JSONObject r) {
        String when = DailyBriefing.spokenTime(hourOf(r.optLong("at")), minuteOf(r.optLong("at")));
        tapToSend(c.getApplicationContext(), r, "Not sent at " + when + " because the phone was off. Tap to send it now.");
    }

    private static void attempt(Context c, String id, int tries) {
        JSONObject r = active.get(id);
        if (r == null) return; // cancelled
        String pkg = Contacts.whatsappPackage(c);
        boolean control = WhatsAppSender.running();
        // After Android restarted the app for the alarm, Jarvis control takes a moment to connect again.
        if (!control && WhatsAppSender.isOn(c) && tries < CONTROL_TRIES) { main.postDelayed(() -> attempt(c, id, tries + 1), CONTROL_RETRY_MS); return; }
        KeyguardManager km = (KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
        boolean keyguard = km != null && km.isKeyguardLocked();
        boolean secure = keyguard && km.isDeviceLocked(); // a PIN is needed (Smart Lock or no PIN: not)
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        boolean busy = am != null && ListenPolicy.inCall(am.getMode()) || WakeWordService.talking();
        switch (ScheduledMessages.step(pkg != null, control, keyguard, secure, busy)) {
            case NO_WHATSAPP:
                notFinal(c, r, "WhatsApp is not installed.");
                return;
            case TAP_TO_SEND:
                tapToSend(c, r, "Jarvis control is off, so I couldn't press Send. Tap to open the chat and send it.");
                return;
            case WAIT_BUSY:
                if (tries < BUSY_TRIES) {
                    notify(c, id, "Waiting to send to " + r.optString("to"), "You are in a call or talking to Jarvis. I'll send it right after.", true, null, false);
                    main.postDelayed(() -> attempt(c, id, tries + 1), BUSY_RETRY_MS);
                } else tapToSend(c, r, "You were busy for a long time, so I didn't send it. Tap to send it now.");
                return;
            case WAIT_FOR_UNLOCK:
                waitForUnlock(c, r);
                return;
            case UNLOCK_THEN_SEND:
                wakeScreen(c);
                try { c.startActivity(new Intent(c, UnlockActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION)); }
                catch (Exception ex) { ErrorLog.ignored("ScheduledSender.unlock", ex); }
                main.postDelayed(() -> open(c, id, true), 1500);
                return;
            case SEND:
            default: {
                PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
                boolean screenOff = pm != null && !pm.isInteractive();
                wakeScreen(c);
                main.postDelayed(() -> open(c, id, screenOff), screenOff ? 700 : 0);
            }
        }
    }

    /** Opens the chat with the words typed; Jarvis control presses Send once they are exactly right. */
    private static void open(Context c, String id, boolean lockAfter) {
        JSONObject r = active.get(id);
        if (r == null) return;
        String pkg = r.optString("pkg"), text = r.optString("message");
        if (Contacts.whatsappPackage(c) == null) { notFinal(c, r, "WhatsApp is not installed."); return; }
        if (!pkg.equals(Contacts.whatsappPackage(c)) && !isInstalled(c, pkg)) pkg = Contacts.whatsappPackage(c);
        WhatsAppSender.arm(pkg, text, sent -> result(c, id, sent, lockAfter));
        AppOpener.open(c, Contacts.whatsappChat(pkg, r.optString("number"), text));
    }

    private static void result(Context c, String id, boolean sent, boolean lockAfter) {
        JSONObject r = active.remove(id);
        if (r == null) { release(); return; }
        if (sent) {
            long now = System.currentTimeMillis();
            notify(c, id, "Sent to " + r.optString("to"), "\"" + r.optString("message") + "\" at " + DailyBriefing.spokenTime(hourOf(now), minuteOf(now)) + ".", false, null, false);
            // Leave the phone as it was: locked again, without the chat on screen.
            if (lockAfter) main.postDelayed(() -> {
                WhatsAppSender.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME);
                if (Build.VERSION.SDK_INT >= 28) main.postDelayed(() -> WhatsAppSender.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN), 600);
            }, 2000);
        } else {
            tapToSend(c, r, "I couldn't press Send. Tap to open the chat and send it.");
        }
        if (active.isEmpty()) release();
    }

    // ---------- locked with a PIN ----------

    private static void waitForUnlock(Context c, JSONObject r) {
        String id = r.optString("id");
        if (!waitingUnlock.add(id)) return;
        notify(c, id, "Unlock to send to " + r.optString("to"), "Your phone is locked. I'll send the WhatsApp message as soon as you unlock it.", true, null, true);
        if (DailyBriefing.quietToSpeak(c)) WakeWordService.announce("Boss, unlock your phone and I'll send your WhatsApp message to " + r.optString("to") + ".");
        if (unlockReceiver == null) {
            unlockReceiver = new BroadcastReceiver() {
                @Override public void onReceive(Context x, Intent i) {
                    List<String> ids = new ArrayList<>(waitingUnlock);
                    waitingUnlock.clear();
                    stopUnlockWait(c);
                    holdCpu(c);
                    for (String w : ids) main.postDelayed(() -> attempt(c, w, 0), 1200);
                }
            };
            IntentFilter f = new IntentFilter(Intent.ACTION_USER_PRESENT);
            try {
                if (Build.VERSION.SDK_INT >= 33) c.registerReceiver(unlockReceiver, f, Context.RECEIVER_NOT_EXPORTED);
                else c.registerReceiver(unlockReceiver, f);
            } catch (Exception ex) { ErrorLog.ignored("ScheduledSender.waitForUnlock", ex); unlockReceiver = null; }
        }
        release(); // don't keep the phone awake while it waits in a pocket
        main.postDelayed(() -> {
            if (!waitingUnlock.remove(id)) return;
            JSONObject still = active.get(id);
            if (still != null) tapToSend(c, still, "Not sent: the phone stayed locked for 30 minutes. Tap to send it now.");
            if (waitingUnlock.isEmpty()) stopUnlockWait(c);
        }, UNLOCK_WAIT_MS);
    }

    private static void stopUnlockWait(Context c) {
        if (unlockReceiver == null || !waitingUnlock.isEmpty()) return;
        try { c.getApplicationContext().unregisterReceiver(unlockReceiver); } catch (Exception ex) { ErrorLog.ignored("ScheduledSender.stopUnlockWait", ex); }
        unlockReceiver = null;
    }

    // ---------- results ----------

    /** Not sent: a notification that opens the chat with the words typed, so one tap on Send finishes it. */
    private static void tapToSend(Context c, JSONObject r, String why) {
        String id = r.optString("id");
        active.remove(id);
        waitingUnlock.remove(id);
        String pkg = Contacts.whatsappPackage(c);
        PendingIntent chat = null;
        if (pkg != null) {
            Intent open = Contacts.whatsappChat(pkg, r.optString("number"), r.optString("message")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            chat = PendingIntent.getActivity(c, ("chat-" + id).hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        }
        notify(c, id, "Not sent to " + r.optString("to"), why + "\nMessage: " + r.optString("message"), false, chat, false);
        if (DailyBriefing.quietToSpeak(c)) WakeWordService.announce("Boss, I couldn't send your WhatsApp message to " + r.optString("to") + ". It's in your notifications.");
        if (active.isEmpty()) release();
    }

    private static void notFinal(Context c, JSONObject r, String why) {
        active.remove(r.optString("id"));
        notify(c, r.optString("id"), "Not sent to " + r.optString("to"), why, false, null, false);
        if (active.isEmpty()) release();
    }

    private static void notify(Context c, String id, String title, String text, boolean ongoing, PendingIntent tap, boolean cancelButton) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "KALKI scheduled WhatsApp", NotificationManager.IMPORTANCE_HIGH));
        if (tap == null) tap = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.kalki_logo)
                .setContentTitle(title).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_MESSAGE).setOngoing(ongoing).setAutoCancel(!ongoing).setContentIntent(tap);
        if (cancelButton) {
            Intent cancel = new Intent(c, ReminderReceiver.class).setAction(ACTION_CANCEL).putExtra("id", id)
                    .setData(android.net.Uri.parse("kalki-whatsapp-later://" + android.net.Uri.encode(id)));
            PendingIntent pi = PendingIntent.getBroadcast(c, ("cancel-" + id).hashCode(), cancel, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            b.addAction(new Notification.Action.Builder(null, "Cancel", pi).build());
        }
        try { nm.notify(id.hashCode(), b.build()); } catch (SecurityException ex) { ErrorLog.ignored("ScheduledSender.notify", ex); }
    }

    private static void cancelNotification(Context c, String id) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(id.hashCode());
    }

    // ---------- power ----------

    /** Keeps the processor awake while sending (at most 3 minutes). */
    private static synchronized void holdCpu(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        if (pm == null) return;
        if (cpu == null) { cpu = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kalki:whatsapp_later"); cpu.setReferenceCounted(false); }
        try { cpu.acquire(3 * 60_000L); } catch (Exception ex) { ErrorLog.ignored("ScheduledSender.holdCpu", ex); }
    }

    private static synchronized void release() {
        try { if (cpu != null && cpu.isHeld()) cpu.release(); } catch (Exception ex) { ErrorLog.ignored("ScheduledSender.release", ex); }
    }

    /** Turns the screen on for a short while, so WhatsApp can open. */
    @SuppressWarnings("deprecation")
    private static void wakeScreen(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        if (pm == null || pm.isInteractive()) return;
        try { pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "kalki:whatsapp_later_screen").acquire(30_000L); }
        catch (Exception ex) { ErrorLog.ignored("ScheduledSender.wakeScreen", ex); }
    }

    private static boolean isInstalled(Context c, String pkg) {
        try { c.getPackageManager().getPackageInfo(pkg, 0); return true; } catch (Exception ex) { return false; }
    }

    private static int hourOf(long t) { java.util.Calendar k = java.util.Calendar.getInstance(); k.setTimeInMillis(t); return k.get(java.util.Calendar.HOUR_OF_DAY); }
    private static int minuteOf(long t) { java.util.Calendar k = java.util.Calendar.getInstance(); k.setTimeInMillis(t); return k.get(java.util.Calendar.MINUTE); }
}
