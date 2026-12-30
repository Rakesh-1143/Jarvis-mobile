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
 *  2. the screen wakes; a lock screen without a PIN (or with Smart Lock) is dismissed;
 *  3. the WhatsApp chat opens with the words typed, and Jarvis control (accessibility) presses Send only when the box
 *     holds exactly those words;
 *  4. a notification says "Sent", or "Not sent: tap to send" with the chat one tap away. A phone that was locked is
 *     locked again.
 * Locked with a PIN or fingerprint (Android lets no app open WhatsApp behind that lock):
 *  - if that person has a WhatsApp notification on the phone, the message is sent as a reply to it, with nothing
 *    unlocked (needs notification access);
 *  - otherwise the screen turns on with "Unlock to send to Ravi" over the lock screen; one fingerprint touch or the PIN
 *    and it is sent at once (up to 30 minutes, then "tap to send"). Jarvis never stores or types the PIN for this.
 * Every step is written to {@link ScheduledLog}, so a message that didn't go out always says why (Jarvis setup).
 * A message whose time came is kept on disk until it is sent or reported, so if Android stops Jarvis in the middle it
 * carries on when Jarvis is back ({@link #resume}). Main thread only.
 */
final class ScheduledSender {
    private ScheduledSender() { }

    static final String CHANNEL = "kalki_whatsapp_later";
    static final String ACTION_CANCEL = "com.growthos.jarvis.whatsapp_later.CANCEL";
    private static final int HEADS_SECONDS = 10;
    private static final long BUSY_RETRY_MS = 30_000L, UNLOCK_WAIT_MS = ScheduledMessages.UNLOCK_WAIT_MS, CONTROL_RETRY_MS = 2_000L;
    private static final int BUSY_TRIES = 20, CONTROL_TRIES = 5;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final String INFLIGHT = "kalki_wa_later_inflight", KEY_ITEMS = "items";

    /** Messages whose time has come, by id: already out of AutomationStore, so they can't fire twice. */
    private static final Map<String, JSONObject> active = new ConcurrentHashMap<>();
    /** Waiting for the user to unlock the phone. */
    private static final Set<String> waitingUnlock = ConcurrentHashMap.newKeySet();
    /** Read by Jarvis control on every new screen, so it can tell the moment the phone is unlocked. */
    static volatile boolean waitingForUnlock;
    private static BroadcastReceiver unlockReceiver;
    private static PowerManager.WakeLock cpu;

    // ---------- saving ----------

    /** Saves and schedules it. The result has "exact" = false when Android may run it a few minutes late. */
    static JSONObject save(Context c, String to, String number, String pkg, String text, long at) throws Exception { return save(c, to, number, pkg, text, at, null); }

    /** every: a {@link RepeatingMessages} spec ("daily 09:00") for a message that repeats, else null. */
    static JSONObject save(Context c, String to, String number, String pkg, String text, long at, String every) throws Exception { return save(c, to, number, pkg, text, at, every, false); }

    /** chat: {@code to} is the exact title of a WhatsApp chat (a group, or someone not saved), found by that title when it is sent. */
    static JSONObject save(Context c, String to, String number, String pkg, String text, long at, String every, boolean chat) throws Exception {
        long now = System.currentTimeMillis();
        JSONObject r = new JSONObject().put("id", "wa-" + now).put("kind", ScheduledMessages.KIND)
                .put("text", "WhatsApp to " + to + ": " + text).put("to", to).put("number", number).put("pkg", pkg)
                .put("message", text).put("at", at).put("repeat", "none").put("createdAt", now);
        if (chat) r.put("chat", true);
        // "repeat" stays "none": AutomationStore's own daily/weekly stepping must not touch it; the next one is saved when it fires.
        if (RepeatingMessages.isRepeat(every)) r.put("every", every).put("series", r.optString("id"));
        boolean exact = AutomationStore.put(c, r);
        ScheduledLog.add(c, r.optString("id"), to, "scheduled for " + clock(at) + (RepeatingMessages.isRepeat(every) ? ", repeating " + RepeatingMessages.describe(every) : "")
                + (exact ? " (exact alarm)" : " (alarms & reminders not allowed: may be a few minutes late)") + " · " + conditions(c));
        return new JSONObject(r.toString()).put("exact", exact);
    }

    /** Scheduled messages not sent yet, soonest first: also those whose time came (counting down, waiting for unlock). */
    static List<JSONObject> pending(Context c) {
        List<JSONObject> out = new ArrayList<>(active.values());
        JSONArray a = AutomationStore.all(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && ScheduledMessages.KIND.equals(o.optString("kind")) && !active.containsKey(o.optString("id"))) out.add(o);
        }
        out.sort((x, y) -> Long.compare(x.optLong("at"), y.optLong("at")));
        return out;
    }

    /** Cancels one, whether it is still waiting for its time or about to be sent. */
    static boolean cancel(Context c, String id) {
        boolean found = AutomationStore.remove(c, id);
        JSONObject r = active.remove(id);
        if (r != null) found = true;
        if (r != null && r.optBoolean("opened")) WhatsAppSender.cancelArm(r.optString("message")); // WhatsApp is opening: don't press Send
        if (forget(c, id)) found = true;
        waitingUnlock.remove(id);
        waitingForUnlock = !waitingUnlock.isEmpty();
        cancelNotification(c, id);
        SendWhenUnlockedActivity.closeIfShowing(id);
        if (found) ScheduledLog.add(c, id, r == null ? "" : r.optString("to"), "cancelled");
        if (active.isEmpty()) { stopUnlockWait(c); release(); }
        return found;
    }

    /** The Cancel button on the "Sending in 10 seconds" or "Unlock to send" notification. */
    static void onAction(Context c, Intent i) {
        String id = i.getStringExtra("id");
        if (id == null || !ACTION_CANCEL.equals(i.getAction())) return;
        JSONObject r = active.get(id);
        // Its chat was opened and Send is no longer awaited: WhatsApp may already have sent it.
        boolean mayHaveGone = r != null && r.optBoolean("opened") && !WhatsAppSender.armedFor(r.optString("message"));
        cancel(c, id); // a repeating message: only this time, its next one is already saved
        String again = RepeatingMessages.repeats(r) ? " It will still go " + RepeatingMessages.describe(r.optString("every")) + "." : "";
        if (r != null) WakeWordService.announce(mayHaveGone ? "Boss, the message to " + r.optString("to") + " may already have been sent. Please check the chat." + again
                : "Okay Boss, " + (again.isEmpty() ? "the" : "this time's") + " message to " + r.optString("to") + " is cancelled." + again);
    }

    /** For the "Unlock to send" screen. */
    static JSONObject activeMessage(String id) { return id == null ? null : active.get(id); }

    // ---------- the time has come ----------

    /** The alarm went off (from {@link ReminderReceiver}). */
    static void fire(Context c, JSONObject r) {
        Context app = c.getApplicationContext();
        String id = r.optString("id");
        scheduleNext(app, r, System.currentTimeMillis()); // first, so the series survives even if Jarvis is stopped right now
        AutomationStore.remove(app, id);
        try { r.put("firedAt", System.currentTimeMillis()); } catch (Exception ex) { ErrorLog.ignored("ScheduledSender.fire", ex); }
        active.put(id, r);
        keep(app, r);
        log(app, r, "time came · " + conditions(app));
        holdCpu(app, r);
        // Always count down with Cancel: even with Jarvis control off, a reply through that person's notification
        // sends it by itself, so the owner must get the chance to stop it.
        notify(app, id, ScheduledMessages.heads(r.optString("to"), HEADS_SECONDS), "Tap Cancel to stop it.", true, null, true);
        if (DailyBriefing.quietToSpeak(app)) WakeWordService.announce("Boss, " + ScheduledMessages.heads(r.optString("to"), HEADS_SECONDS));
        main.postDelayed(() -> attempt(app, id, 0), HEADS_SECONDS * 1000L);
    }

    /**
     * A repeating message: saves its next time now, before this one is sent, so a send that fails, is cancelled from the
     * countdown, or is cut short when Android stops Jarvis never ends the series. Returns the next one, or null.
     */
    static JSONObject scheduleNext(Context c, JSONObject r, long now) {
        JSONObject next = RepeatingMessages.following(r, now);
        if (next == null) return null;
        boolean exact = AutomationStore.put(c, next);
        log(c, next, "repeating " + RepeatingMessages.describe(next.optString("every")) + ": next one saved for " + clock(next.optLong("at")) + (exact ? "" : " (may be a few minutes late)"));
        return next;
    }

    /** A message whose time passed long ago while the phone was off (from {@link AutomationStore#rescheduleAll}). */
    static void missed(Context c, JSONObject r) {
        String when = DailyBriefing.spokenTime(hourOf(r.optLong("at")), minuteOf(r.optLong("at")));
        tapToSend(c.getApplicationContext(), r, "Not sent at " + when + " because the phone was off or Jarvis was restarted. Tap to send it now.");
    }

    /**
     * Jarvis was started again (Jarvis control reconnected, or the phone restarted) while a message whose time had
     * come was still being sent: go on with it, or, if that was over 30 minutes ago, offer "tap to send" instead of
     * sending it by surprise.
     */
    static void resume(Context c) {
        Context app = c.getApplicationContext();
        JSONArray a = inflight(app);
        long now = System.currentTimeMillis();
        for (int i = 0; i < a.length(); i++) {
            JSONObject r = a.optJSONObject(i);
            if (r == null) continue;
            String id = r.optString("id");
            if (active.containsKey(id)) continue;
            if (ScheduledMessages.tooLate(r.optLong("firedAt"), now)) {
                tapToSend(app, r, "Android stopped Jarvis while it was sending this, so it wasn't sent. Tap to send it now.");
                continue;
            }
            if (r.optBoolean("opened")) {
                // The chat was already open and Send may have been pressed before Jarvis restarted: never risk sending twice.
                tapToSend(app, r, "Jarvis was restarted while sending this, so I'm not sure it went. Check the chat, and tap to send it only if it isn't there.");
                continue;
            }
            active.put(id, r);
            log(app, r, "Jarvis was restarted while sending: carrying on");
            // Check the lock and Jarvis control again: the phone may have been unlocked meanwhile (no unlock event will come).
            r.remove("waitUnlock");
            holdCpu(app, r);
            main.postDelayed(() -> attempt(app, id, 0), 3000);
        }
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
        ScheduledMessages.Step step = ScheduledMessages.step(pkg != null, control, keyguard, secure, busy);
        log(c, r, "step " + step + (tries > 0 ? " (try " + (tries + 1) + ")" : ""));
        switch (step) {
            case NO_WHATSAPP:
                notFinal(c, r, "WhatsApp is not installed.");
                return;
            case TAP_TO_SEND:
                if (viaNotification(c, r)) return; // that person's notification has a Reply box: no control needed
                tapToSend(c, r, ScheduledMessages.controlProblem(WhatsAppSender.isOn(c), control, WhatsAppSender.payOffAgo(c)) + " Tap to open the chat and send it.");
                return;
            case WAIT_BUSY:
                if (tries < BUSY_TRIES) {
                    notify(c, id, "Waiting to send to " + r.optString("to"), "You are in a call or talking to Jarvis. I'll send it right after.", true, null, false);
                    main.postDelayed(() -> attempt(c, id, tries + 1), BUSY_RETRY_MS);
                } else tapToSend(c, r, "You were busy for a long time, so I didn't send it. Tap to send it now.");
                return;
            case WAIT_FOR_UNLOCK:
                if (viaNotification(c, r)) return; // sent from the lock screen without unlocking
                waitForUnlock(c, r);
                return;
            case UNLOCK_THEN_SEND:
                wakeScreen(c);
                try { c.startActivity(new Intent(c, UnlockActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION)); }
                catch (Exception ex) { ErrorLog.ignored("ScheduledSender.unlock", ex); log(c, r, "couldn't show the unlock screen: " + ex); }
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
        String pkg = pkgFor(c, r), text = r.optString("message");
        if (pkg == null) { notFinal(c, r, "WhatsApp is not installed."); return; }
        try { r.put("opened", true); keep(c, r); } catch (Exception ex) { ErrorLog.ignored("ScheduledSender.open", ex); }
        if (r.optBoolean("chat")) { // a group has no number to open: its chat is looked up by title, and Send is pressed only there
            log(c, r, "looking for the chat in WhatsApp" + (lockAfter ? " (will lock again after)" : ""));
            WhatsAppChats.send(c, pkg, r.optString("to"), text, () -> active.containsKey(id), sent -> result(c, id, sent, lockAfter));
            return;
        }
        WhatsAppSender.arm(pkg, text, sent -> result(c, id, sent, lockAfter));
        log(c, r, "opening the WhatsApp chat" + (lockAfter ? " (will lock again after)" : ""));
        AppOpener.open(c, Contacts.whatsappChat(pkg, r.optString("number"), text));
        // WhatsApp should be on screen within a few seconds; if not, say so in the log (Send is still awaited 60 s).
        final String want = pkg;
        main.postDelayed(() -> {
            if (!active.containsKey(id)) return;
            String front = WhatsAppSender.foregroundApp();
            if (front != null && !want.contentEquals(front)) log(c, r, "WhatsApp did not come to the front (on screen: " + front + ")");
        }, 6000);
    }

    /** Sent through that person's WhatsApp notification (Reply), if there is one. */
    private static boolean viaNotification(Context c, JSONObject r) {
        String pkg = pkgFor(c, r);
        if (pkg == null || r.optBoolean("chat")) return false; // never into a group by its notification: a person may have the same name
        if (!JarvisNotifications.connected()) { log(c, r, "no notification access, so I can't reply from the lock screen"); return false; }
        if (!JarvisNotifications.replyTo(c, pkg, r.optString("to"), r.optString("number"), r.optString("message"))) {
            log(c, r, "no WhatsApp notification from " + r.optString("to") + " to reply to");
            return false;
        }
        log(c, r, "sent as a reply to " + r.optString("to") + "'s WhatsApp notification");
        sent(c, r, " (from the lock screen)");
        return true;
    }

    private static void result(Context c, String id, boolean sent, boolean lockAfter) {
        JSONObject r = active.get(id);
        if (r == null) { release(); return; }
        if (sent) {
            log(c, r, "Send pressed");
            sent(c, r, "");
            // Leave the phone as it was: locked again, without the chat on screen.
            if (lockAfter) main.postDelayed(() -> {
                WhatsAppSender.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME);
                if (Build.VERSION.SDK_INT >= 28) main.postDelayed(() -> WhatsAppSender.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN), 600);
            }, 2000);
        } else {
            String front = WhatsAppSender.foregroundApp();
            tapToSend(c, r, "I couldn't press Send" + (front != null && !front.startsWith("com.whatsapp") ? " because WhatsApp didn't open (" + front + " was on screen)" : " (the message box or Send button wasn't found)") + ". Tap to open the chat and send it.");
        }
        if (active.isEmpty()) release();
    }

    private static void sent(Context c, JSONObject r, String how) {
        String id = r.optString("id");
        active.remove(id);
        forget(c, id);
        long now = System.currentTimeMillis();
        notify(c, id, "Sent to " + r.optString("to") + how, "\"" + r.optString("message") + "\" at " + DailyBriefing.spokenTime(hourOf(now), minuteOf(now)) + ".", false, null, false);
        if (active.isEmpty()) release();
    }

    // ---------- locked with a PIN ----------

    private static void waitForUnlock(Context c, JSONObject r) {
        String id = r.optString("id");
        if (!waitingUnlock.add(id)) return;
        waitingForUnlock = true;
        try { r.put("waitUnlock", true); keep(c, r); } catch (Exception ex) { ErrorLog.ignored("ScheduledSender.waitForUnlock", ex); }
        log(c, r, "phone locked with a PIN: waiting for you to unlock");
        wakeScreen(c);
        notifyUnlock(c, r);
        if (DailyBriefing.quietToSpeak(c)) WakeWordService.announce("Boss, unlock your phone and I'll send your WhatsApp message to " + r.optString("to") + ".");
        if (unlockReceiver == null) {
            unlockReceiver = new BroadcastReceiver() {
                @Override public void onReceive(Context x, Intent i) { unlocked(c); }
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
            waitingForUnlock = !waitingUnlock.isEmpty();
            JSONObject still = active.get(id);
            if (still != null) tapToSend(c, still, "Not sent: the phone stayed locked for 30 minutes. Tap to send it now.");
            if (waitingUnlock.isEmpty()) stopUnlockWait(c);
        }, UNLOCK_WAIT_MS);
    }

    /** From Jarvis control: a new screen appeared; if the lock screen is gone, the user has unlocked. */
    static void checkUnlocked(Context c) {
        KeyguardManager km = (KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
        if (km != null && !km.isKeyguardLocked()) unlocked(c);
    }

    /** The phone was unlocked: send what was waiting (or, if it waited too long, offer "tap to send"). */
    static void unlocked(Context c) {
        Context app = c.getApplicationContext();
        SendWhenUnlockedActivity.closeShown(); // its job is done: the phone is open
        if (waitingUnlock.isEmpty()) return;
        List<String> ids = new ArrayList<>(waitingUnlock);
        waitingUnlock.clear();
        waitingForUnlock = false;
        stopUnlockWait(app);
        holdCpu(app, ids.size() == 1 ? active.get(ids.get(0)) : null); // the user just unlocked: Android usually allows it
        long now = System.currentTimeMillis();
        for (String w : ids) {
            JSONObject r = active.get(w);
            if (r == null) continue;
            r.remove("waitUnlock");
            keep(app, r);
            if (ScheduledMessages.tooLate(r.optLong("firedAt"), now)) { tapToSend(app, r, "Not sent: the phone stayed locked for over 30 minutes. Tap to send it now."); continue; }
            log(app, r, "phone unlocked: sending");
            notify(app, w, "Sending to " + r.optString("to"), "Opening WhatsApp…", true, null, true);
            main.postDelayed(() -> attempt(app, w, 0), 1200);
        }
    }

    private static void stopUnlockWait(Context c) {
        if (unlockReceiver == null || !waitingUnlock.isEmpty()) return;
        try { c.getApplicationContext().unregisterReceiver(unlockReceiver); } catch (Exception ex) { ErrorLog.ignored("ScheduledSender.stopUnlockWait", ex); }
        unlockReceiver = null;
    }

    /**
     * "Unlock to send to Ravi" over the lock screen: a full-screen notification turns the screen on and shows
     * {@link SendWhenUnlockedActivity}, where one fingerprint touch (or the PIN, typed by the user) sends it.
     * The words are not shown on the lock screen.
     */
    private static void notifyUnlock(Context c, JSONObject r) {
        String id = r.optString("id");
        Intent screen = new Intent(c, SendWhenUnlockedActivity.class).putExtra("id", id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        PendingIntent full = PendingIntent.getActivity(c, ("unlock-" + id).hashCode(), screen, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        boolean fullScreen = nm != null && (Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent());
        Notification.Builder b = builder(c, "Unlock to send to " + r.optString("to"),
                "Your phone is locked. Touch the fingerprint sensor or unlock, and I'll send the WhatsApp message right away.", true, full);
        addCancel(c, b, id);
        b.setVisibility(Notification.VISIBILITY_PUBLIC);
        if (fullScreen) b.setFullScreenIntent(full, true);
        post(c, id, b);
        if (!fullScreen) { // Android 14+ without "full screen notifications": try to show it directly
            log(c, r, "full-screen notifications not allowed: showing the unlock screen directly");
            try { c.startActivity(screen); } catch (Exception ex) { ErrorLog.ignored("ScheduledSender.notifyUnlock", ex); }
        }
    }

    // ---------- results ----------

    /** Not sent: a notification that opens the chat with the words typed, so one tap on Send finishes it. */
    private static void tapToSend(Context c, JSONObject r, String why) {
        String id = r.optString("id");
        active.remove(id);
        forget(c, id);
        waitingUnlock.remove(id);
        waitingForUnlock = !waitingUnlock.isEmpty();
        log(c, r, "NOT SENT: " + why);
        String pkg = pkgFor(c, r);
        PendingIntent chat = null;
        if (pkg != null) {
            // No link opens a group: WhatsApp's own "send to" list, with the words ready.
            Intent open = (r.optBoolean("chat") ? new Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(pkg).putExtra(Intent.EXTRA_TEXT, r.optString("message"))
                    : Contacts.whatsappChat(pkg, r.optString("number"), r.optString("message"))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            chat = PendingIntent.getActivity(c, ("chat-" + id).hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        }
        notify(c, id, "Not sent to " + r.optString("to"), why + "\nMessage: " + r.optString("message"), false, chat, false);
        if (DailyBriefing.quietToSpeak(c)) WakeWordService.announce("Boss, I couldn't send your WhatsApp message to " + r.optString("to") + ". It's in your notifications.");
        if (active.isEmpty()) release();
    }

    private static void notFinal(Context c, JSONObject r, String why) {
        active.remove(r.optString("id"));
        forget(c, r.optString("id"));
        log(c, r, "NOT SENT: " + why);
        notify(c, r.optString("id"), "Not sent to " + r.optString("to"), why, false, null, false);
        if (active.isEmpty()) release();
    }

    private static void notify(Context c, String id, String title, String text, boolean ongoing, PendingIntent tap, boolean cancelButton) {
        if (tap == null) tap = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = builder(c, title, text, ongoing, tap);
        if (cancelButton) addCancel(c, b, id);
        post(c, id, b);
    }

    private static Notification.Builder builder(Context c, String title, String text, boolean ongoing, PendingIntent tap) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.createNotificationChannel(new NotificationChannel(CHANNEL, "KALKI scheduled WhatsApp", NotificationManager.IMPORTANCE_HIGH));
        return new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_jarvis).setColor(Look.EMBER_DEEP)
                .setContentTitle(title).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_MESSAGE).setOngoing(ongoing).setAutoCancel(!ongoing).setContentIntent(tap);
    }

    private static void addCancel(Context c, Notification.Builder b, String id) {
        Intent cancel = new Intent(c, ReminderReceiver.class).setAction(ACTION_CANCEL).putExtra("id", id)
                .setData(android.net.Uri.parse("kalki-whatsapp-later://" + android.net.Uri.encode(id)));
        PendingIntent pi = PendingIntent.getBroadcast(c, ("cancel-" + id).hashCode(), cancel, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        b.addAction(new Notification.Action.Builder(null, "Cancel", pi).build());
    }

    private static void post(Context c, String id, Notification.Builder b) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        // Android 13+ drops a notification silently (no exception) when KALKI may not show notifications.
        if (!nm.areNotificationsEnabled()) ScheduledLog.add(c, id, "", "notifications are turned off for KALKI, so the Cancel countdown and \"tap to send\" can't be shown");
        try { nm.notify(id.hashCode(), b.build()); }
        catch (SecurityException ex) { ErrorLog.ignored("ScheduledSender.notify", ex); ScheduledLog.add(c, id, "", "notifications are turned off for KALKI, so this step couldn't be shown"); }
    }

    private static void cancelNotification(Context c, String id) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(id.hashCode());
    }

    // ---------- kept on disk while sending ----------

    private static synchronized JSONArray inflight(Context c) {
        try { return new JSONArray(c.getSharedPreferences(INFLIGHT, Context.MODE_PRIVATE).getString(KEY_ITEMS, "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }

    private static synchronized void keep(Context c, JSONObject r) {
        JSONArray a = inflight(c), out = new JSONArray();
        String id = r.optString("id");
        for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (o != null && !id.equals(o.optString("id"))) out.put(o); }
        out.put(r);
        c.getSharedPreferences(INFLIGHT, Context.MODE_PRIVATE).edit().putString(KEY_ITEMS, out.toString()).commit();
    }

    private static synchronized boolean forget(Context c, String id) {
        JSONArray a = inflight(c), out = new JSONArray();
        boolean found = false;
        for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (o == null) continue; if (id.equals(o.optString("id"))) found = true; else out.put(o); }
        if (found) c.getSharedPreferences(INFLIGHT, Context.MODE_PRIVATE).edit().putString(KEY_ITEMS, out.toString()).commit();
        return found;
    }

    // ---------- diagnostics ----------

    private static void log(Context c, JSONObject r, String what) { ScheduledLog.add(c, r.optString("id"), r.optString("to"), what); }

    /** One line about everything that decides whether it can send by itself, for the log. */
    static String conditions(Context c) {
        StringBuilder b = new StringBuilder();
        boolean on = WhatsAppSender.isOn(c), running = WhatsAppSender.running();
        b.append("control ").append(on ? (running ? "on" : "on but not running") : "off");
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) b.append(", notifications ").append(nm.areNotificationsEnabled() ? "allowed" : "OFF");
        KeyguardManager km = (KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
        if (km != null) b.append(", lock ").append(!km.isKeyguardLocked() ? "open" : km.isDeviceLocked() ? "PIN needed" : "no PIN needed");
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        if (pm != null) {
            b.append(", screen ").append(pm.isInteractive() ? "on" : "off");
            b.append(", battery ").append(pm.isIgnoringBatteryOptimizations(c.getPackageName()) ? "unrestricted" : "optimized");
            if (pm.isPowerSaveMode()) b.append(", Battery Saver on");
            if (pm.isDeviceIdleMode()) b.append(", Doze");
        }
        b.append(", exact alarms ").append(AutomationStore.canExact(c) ? "yes" : "no");
        b.append(", notification access ").append(JarvisNotifications.isOn(c) ? "yes" : "no");
        b.append(", WhatsApp ").append(Contacts.whatsappPackage(c) == null ? "not found" : "ok");
        return b.toString();
    }

    private static String clock(long t) { return new java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale.getDefault()).format(new java.util.Date(t)); }

    // ---------- power ----------

    /**
     * Keeps the processor awake and Jarvis running while sending (at most 3 minutes): the wake lock alone doesn't stop
     * Android freezing Jarvis when "Hey Jarvis" is off, so {@link ScheduledSendService} keeps it in the foreground.
     */
    private static synchronized void holdCpu(Context c, JSONObject r) {
        if (!ScheduledSendService.start(c) && r != null) log(c, r, "Android didn't let Jarvis stay open for this, so it may be paused before sending");
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        if (pm == null) return;
        if (cpu == null) { cpu = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kalki:whatsapp_later"); cpu.setReferenceCounted(false); }
        try { cpu.acquire(3 * 60_000L); } catch (Exception ex) { ErrorLog.ignored("ScheduledSender.holdCpu", ex); }
    }

    private static synchronized void release() {
        try { if (cpu != null && cpu.isHeld()) cpu.release(); } catch (Exception ex) { ErrorLog.ignored("ScheduledSender.release", ex); }
        ScheduledSendService.stop();
    }

    /** Turns the screen on for a short while, so WhatsApp can open. */
    @SuppressWarnings("deprecation")
    private static void wakeScreen(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        if (pm == null || pm.isInteractive()) return;
        try { pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "kalki:whatsapp_later_screen").acquire(30_000L); }
        catch (Exception ex) { ErrorLog.ignored("ScheduledSender.wakeScreen", ex); }
    }

    /** The WhatsApp the message was scheduled on (personal or Business) when it is still installed, else the default one; null if none. */
    private static String pkgFor(Context c, JSONObject r) {
        String def = Contacts.whatsappPackage(c), want = r.optString("pkg");
        if (def == null) return null;
        return !want.isEmpty() && (want.equals(def) || isInstalled(c, want)) ? want : def;
    }

    private static boolean isInstalled(Context c, String pkg) {
        try { c.getPackageManager().getPackageInfo(pkg, 0); return true; } catch (Exception ex) { return false; }
    }

    private static int hourOf(long t) { java.util.Calendar k = java.util.Calendar.getInstance(); k.setTimeInMillis(t); return k.get(java.util.Calendar.HOUR_OF_DAY); }
    private static int minuteOf(long t) { java.util.Calendar k = java.util.Calendar.getInstance(); k.setTimeInMillis(t); return k.get(java.util.Calendar.MINUTE); }
}
