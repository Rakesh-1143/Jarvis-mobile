package com.growthos.jarvis;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.ArrayList;
import java.util.List;

/**
 * Optional: lets Jarvis read your recent notifications aloud when you ask. The user turns it on in
 * Android's notification access settings. Kept in memory only (last 20), never saved or uploaded.
 * OTPs, codes, bank and payment notifications are never read.
 */
public final class JarvisNotifications extends NotificationListenerService {
    private static volatile JarvisNotifications instance;

    @Override public void onListenerConnected() { instance = this; ChopTorch.start(this); TwistCamera.start(this); FlipForDnd.start(this); }
    @Override public void onListenerDisconnected() {
        if (instance == this) instance = null;
        ChopTorch.stop(this);
        TwistCamera.stop(this);
        FlipForDnd.stop(this);
        // Android unbinds a listener now and then; without this, reading and call announcements stop silently.
        // Not when the user turned access off (then it stays off).
        if (isOn(this)) rebind(this);
    }
    @Override public void onDestroy() { if (instance == this) instance = null; ChopTorch.stop(this); TwistCamera.stop(this); FlipForDnd.stop(this); super.onDestroy(); }

    static boolean isOn(Context c) {
        String on = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        return on != null && on.contains(new ComponentName(c, JarvisNotifications.class).flattenToString());
    }

    static boolean connected() { return instance != null; }

    /**
     * Asks Android to connect the listener again while access is on but it isn't connected (Android drops it after an
     * update or under memory pressure). Returns true when a reconnect was asked for.
     */
    static boolean ensureConnected(Context c) {
        if (connected() || !isOn(c)) return false;
        return rebind(c);
    }

    /** At most one reconnect request per this long: setup redraws every second and Android may drop the listener in a loop. */
    static final long REBIND_GAP_MS = 30_000L;
    private static volatile long lastRebindAt = -REBIND_GAP_MS;

    /** True when a reconnect may be asked for now (none in the last {@link #REBIND_GAP_MS}, or the clock went back). */
    static boolean rebindDue(long last, long now) { return now - last >= REBIND_GAP_MS || now < last; }

    /**
     * Asks Android to reconnect, at most once per {@link #REBIND_GAP_MS}; true when one was asked for (now or just before).
     * requestRebind only undoes a requestUnbind. When the app stopped twice before the listener was connected again, Android gives up
     * on it, and looks again only when something about the app changes. {@link #otherOn} is such a change: about a second later the
     * listener is connected.
     */
    private static synchronized boolean rebind(Context c) {
        long now = android.os.SystemClock.elapsedRealtime();
        if (!rebindDue(lastRebindAt, now)) return true; // asked a moment ago: still on its way
        lastRebindAt = now;
        try {
            ComponentName me = new ComponentName(c, JarvisNotifications.class);
            requestRebind(me);
            PackageManager pm = c.getPackageManager();
            pm.setComponentEnabledSetting(me, otherOn(pm.getComponentEnabledSetting(me)), PackageManager.DONT_KILL_APP);
            return true;
        } catch (Exception e) { ErrorLog.ignored("JarvisNotifications.rebind", e); return false; }
    }

    /** Android's two ways to say that a part of an app is on: "on", and "as installed", which is on here too. Never off: that could cost the owner's notification access. */
    static int otherOn(int state) {
        return state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ? PackageManager.COMPONENT_ENABLED_STATE_DEFAULT : PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
    }

    /**
     * What to say when notification reading can't run now. Access on but not connected: asks Android to reconnect and
     * says so (Jarvis setup shows it as on, so "turn it on" would contradict it). Access off: turn it on in setup.
     */
    static String unavailable(Context c) {
        boolean on = isOn(c), linked = connected();
        return unavailableWords(on, linked, on && !linked && rebind(c));
    }

    static String unavailableWords(boolean on, boolean linked, boolean reconnecting) {
        if (!on) return "Boss, turn on notification reading under Basics to get started in Jarvis setup first.";
        if (linked) return "Boss, I couldn't reach your notifications just now. Ask me again in a moment.";
        return reconnecting ? "Boss, reconnecting to your notifications, ask me again in a moment."
                : "Boss, notification reading is on but not connected. Turn it off and on again under Basics to get started in Jarvis setup.";
    }

    // ---------- incoming calls ----------

    /** Key of the ringing call's notification and when it was announced (one announcement per call). */
    private static volatile String ringingKey;
    private static volatile long ringingAt;

    @Override public void onNotificationPosted(StatusBarNotification n) {
        try {
            Voice13.posted(n); // "read my messages aloud": a new WhatsApp / SMS message is read out
            if (!incoming(n)) return;
            if (n.getKey().equals(ringingKey) && System.currentTimeMillis() - ringingAt < 60000) return; // updated, same call
            ringingKey = n.getKey();
            ringingAt = System.currentTimeMillis();
            Bundle x = n.getNotification().extras;
            String title = x == null ? "" : String.valueOf(x.getCharSequence(Notification.EXTRA_TITLE, ""));
            String text = x == null ? "" : String.valueOf(x.getCharSequence(Notification.EXTRA_TEXT, ""));
            IncomingCalls.incoming(ListenPolicy.caller(title, text));
            FlipToSilence.ringing(this); // turning the phone face down mutes the ringer
        } catch (Exception e) { ErrorLog.ignored("JarvisNotifications.onNotificationPosted", e); }
    }

    @Override public void onNotificationRemoved(StatusBarNotification n) {
        if (n != null && n.getKey().equals(ringingKey)) { ringingKey = null; FlipToSilence.stopped(this); }
    }

    /** A call that is ringing now (phone, WhatsApp, Telegram...), not one already going on. */
    private boolean incoming(StatusBarNotification n) {
        if (n == null || n.getPackageName().equals(getPackageName())) return false;
        Notification no = n.getNotification();
        if (!Notification.CATEGORY_CALL.equals(no.category)) return false;
        Bundle x = no.extras;
        if (android.os.Build.VERSION.SDK_INT >= 31 && x != null && x.containsKey(Notification.EXTRA_CALL_TYPE))
            return x.getInt(Notification.EXTRA_CALL_TYPE) == Notification.CallStyle.CALL_TYPE_INCOMING;
        if (no.actions != null) for (Notification.Action a : no.actions) if (a != null && ListenPolicy.callButton("answer", String.valueOf(a.title))) return true;
        return no.fullScreenIntent != null;
    }

    /** Who the ringing call is from (words to say), or null when no call is ringing. */
    static String ringingCaller() {
        JarvisNotifications s = instance;
        String key = ringingKey;
        if (s == null || key == null) return null;
        try {
            StatusBarNotification[] all = s.getActiveNotifications(new String[]{key});
            if (all == null || all.length == 0) return null;
            Bundle x = all[0].getNotification().extras;
            return ListenPolicy.caller(x == null ? "" : String.valueOf(x.getCharSequence(Notification.EXTRA_TITLE, "")),
                    x == null ? "" : String.valueOf(x.getCharSequence(Notification.EXTRA_TEXT, "")));
        } catch (Exception e) { ErrorLog.ignored("JarvisNotifications.ringingCaller", e); return null; }
    }

    /** True when the ringing call's notification has answer/reject buttons Jarvis can press. */
    static boolean ringingCallActions() { return button("answer") != null; }

    /** Presses the ringing call's "Answer" or "Decline" button (which = "answer" or "reject"). False when there is none. */
    static boolean ringingCall(String which) {
        Notification.Action a = button(which);
        if (a == null || a.actionIntent == null) return false;
        try { a.actionIntent.send(); return true; } catch (Exception e) { ErrorLog.ignored("JarvisNotifications.ringingCall", e); return false; }
    }

    private static Notification.Action button(String which) {
        JarvisNotifications s = instance;
        String key = ringingKey;
        if (s == null || key == null) return null;
        try {
            StatusBarNotification[] all = s.getActiveNotifications(new String[]{key});
            if (all == null || all.length == 0 || all[0].getNotification().actions == null) return null;
            for (Notification.Action a : all[0].getNotification().actions) if (a != null && ListenPolicy.callButton(which, String.valueOf(a.title))) return a;
        } catch (Exception e) { ErrorLog.ignored("JarvisNotifications.button", e); }
        return null;
    }

    /** Do Not Disturb (priority only) on/off. Allowed for an enabled notification listener; no extra permission. */
    static boolean setDnd(boolean on) {
        JarvisNotifications s = instance;
        if (s == null) return false;
        try { s.requestInterruptionFilter(on ? INTERRUPTION_FILTER_PRIORITY : INTERRUPTION_FILTER_ALL); return true; }
        catch (Exception e) { return false; }
    }

    // Whole words only, so "spin", "Cupid", "riverbank" and "work-life balance" are still read; a balance counts
    // when an amount in rupees follows it ("Available balance is Rs 2,000").
    private static final Pattern SECRET = Pattern.compile("(?is).*(\\botp\\b|one[- ]time|verification code|security code|login code|passcode|password|\\bpin\\b|\\bcvv\\b|"
            + "\\bdebited\\b|\\bcredited\\b|\\ba/c\\b|\\bacct\\b|account no|\\bupi\\b|\\btransaction|\\btxn\\b|\\bbal(?:ance)?\\b[^.]{0,30}?(?:rs\\.?|inr|\u20b9)\\s*\\d|\\bbank\\b|card ending|\\bcode\\b.*\\d{4,}|\\d{4,8}\\s+is your).*");

    /** True for codes, passwords and bank messages: Jarvis never reads these aloud or opens them. */
    static boolean secret(CharSequence titleAndText) { return titleAndText != null && SECRET.matcher(titleAndText).matches(); }

    /** Clears every notification that can be swiped away. Returns how many there were, or -1 when reading is off. */
    static int clearAll() {
        JarvisNotifications s = instance;
        if (s == null) return -1;
        int n = 0;
        try { StatusBarNotification[] all = s.getActiveNotifications(); if (all != null) for (StatusBarNotification x : all) if (x.isClearable()) n++; s.cancelAllNotifications(); }
        catch (Exception e) { return -1; }
        return n;
    }

    /** "Boss, 2 messages from Ravi. WhatsApp: on my way. …" for the newest notifications sent by one person. */
    static String readFrom(Context c, String person, int max) {
        JarvisNotifications s = instance;
        if (s == null) return null;
        StatusBarNotification[] all;
        try { all = s.getActiveNotifications(); } catch (Exception e) { return null; }
        if (all == null) all = new StatusBarNotification[0];
        java.util.Arrays.sort(all, (a, b) -> Long.compare(b.getPostTime(), a.getPostTime()));
        PackageManager pm = c.getPackageManager();
        List<String> out = new ArrayList<>();
        int hidden = 0;
        for (StatusBarNotification n : all) {
            if (out.size() >= max) break;
            String pkg = n.getPackageName();
            if (pkg.equals(c.getPackageName()) || pkg.equals("android") || pkg.equals("com.android.systemui")) continue;
            Notification no = n.getNotification();
            if ((no.flags & Notification.FLAG_ONGOING_EVENT) != 0 || (no.flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
            Bundle x = no.extras;
            String title = x == null ? "" : String.valueOf(x.getCharSequence(Notification.EXTRA_TITLE, ""));
            String text = x == null ? "" : String.valueOf(x.getCharSequence(Notification.EXTRA_TEXT, ""));
            if (text.isEmpty() || !AppMatcher.sentBy(person, title, text)) continue;
            if (WhatsAppSender.blocked(pkg) || SECRET.matcher(title + " " + text).matches()) { hidden++; continue; }
            String label;
            try { label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(); } catch (Exception e) { label = pkg; }
            if (text.length() > 160) text = text.substring(0, 160);
            out.add(label + ": " + (message(no) ? Quoted.by(person, text) : text));
        }
        StringBuilder b = new StringBuilder();
        if (out.isEmpty()) b.append(hidden > 0 ? "" : "Boss, no new messages from " + person + ".");
        else { b.append("Boss, ").append(out.size()).append(out.size() == 1 ? " message from " : " messages from ").append(person).append(". "); for (String o : out) b.append(o).append(". "); }
        if (hidden > 0) b.append(" I skipped ").append(hidden).append(hidden == 1 ? " private one" : " private ones").append(", like codes or bank messages.");
        return b.toString().trim();
    }

    /**
     * "open the message from Ravi", "open the WhatsApp notification", "open the latest notification": does what tapping it
     * does. who = a person or an app ("" = newest). Returns its title, "" if none matches, null if reading is off.
     * Never bank, payment or code notifications.
     */
    static String open(Context c, String who) {
        JarvisNotifications s = instance;
        if (s == null) return null;
        StatusBarNotification[] all;
        try { all = s.getActiveNotifications(); } catch (Exception e) { return null; }
        if (all == null) return "";
        java.util.Arrays.sort(all, (a, b) -> Long.compare(b.getPostTime(), a.getPostTime()));
        PackageManager pm = c.getPackageManager();
        for (StatusBarNotification n : all) {
            String pkg = n.getPackageName();
            if (pkg.equals(c.getPackageName()) || pkg.equals("android") || pkg.equals("com.android.systemui")) continue;
            Notification no = n.getNotification();
            if (no.contentIntent == null || (no.flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
            Bundle x = no.extras;
            String title = x == null ? "" : String.valueOf(x.getCharSequence(Notification.EXTRA_TITLE, ""));
            String text = x == null ? "" : String.valueOf(x.getCharSequence(Notification.EXTRA_TEXT, ""));
            if (WhatsAppSender.blocked(pkg) || SECRET.matcher(title + " " + text).matches()) continue;
            if (who != null && !who.isEmpty()) {
                String label;
                try { label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(); } catch (Exception e) { label = pkg; }
                boolean app = AppMatcher.match(who, java.util.Collections.singletonList(new AppMatcher.App(label, pkg))) != null;
                if (!app && !AppMatcher.sentBy(who, title, text)) continue;
            } else if ((no.flags & Notification.FLAG_ONGOING_EVENT) != 0) continue; // "latest": a real message, not music or a download
            try {
                if (android.os.Build.VERSION.SDK_INT >= 34) {
                    android.app.ActivityOptions o = android.app.ActivityOptions.makeBasic()
                            .setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                    no.contentIntent.send(c, 0, null, null, null, null, o.toBundle());
                } else no.contentIntent.send();
            } catch (Exception e) { continue; }
            if ((no.flags & Notification.FLAG_AUTO_CANCEL) != 0) { try { s.cancelNotification(n.getKey()); } catch (Exception ex) { ErrorLog.ignored("JarvisNotifications.open", ex); } }
            return title.isEmpty() ? "it" : title;
        }
        return "";
    }

    /**
     * Sends a scheduled WhatsApp message as a reply to that person's own WhatsApp notification, the same as typing in
     * the notification's Reply box. This is the one way a message can go out while the phone is locked with a PIN:
     * nothing is unlocked and WhatsApp is not opened. Only a one-to-one chat whose title is exactly the contact's
     * name, never a group, and only when exactly one chat matches. Returns false when there is no such notification.
     */
    static boolean replyTo(Context c, String pkg, String name, String number, String text) {
        JarvisNotifications s = instance;
        if (s == null || pkg == null || name == null || text == null || text.trim().isEmpty()) return false;
        StatusBarNotification[] all;
        try { all = s.getActiveNotifications(); } catch (Exception e) { return false; }
        if (all == null) return false;
        java.util.Arrays.sort(all, (a, b) -> Long.compare(b.getPostTime(), a.getPostTime()));
        Notification.Action reply = null;
        String chat = null;
        for (StatusBarNotification n : all) {
            if (!pkg.equals(n.getPackageName())) continue;
            Notification no = n.getNotification();
            if ((no.flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
            Bundle x = no.extras;
            if (x == null || x.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)) continue;
            CharSequence conv = x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE);
            if (conv != null && conv.length() > 0 && !ScheduledMessages.sameChat(conv.toString(), name)) continue; // a group
            if (!ScheduledMessages.sameChat(String.valueOf(x.getCharSequence(Notification.EXTRA_TITLE, "")), name)) continue;
            if (Boolean.FALSE.equals(ScheduledMessages.sameNumber(number, no.getShortcutId(), n.getTag(), n.getKey()))) continue; // same name, other person
            Notification.Action a = replyAction(no);
            if (a == null) continue;
            String key = no.getShortcutId() != null ? no.getShortcutId() : n.getKey();
            if (chat != null && !chat.equals(key)) return false; // two chats with the same name: don't guess
            if (chat == null) { chat = key; reply = a; }
        }
        return reply != null && sendReply(c, reply, text);
    }

    /** Types the words into the action's Reply box and sends it, as a person would in the notification. */
    private static boolean sendReply(Context c, Notification.Action reply, String text) {
        try {
            android.app.RemoteInput[] inputs = reply.getRemoteInputs();
            Bundle words = new Bundle();
            for (android.app.RemoteInput in : inputs) words.putCharSequence(in.getResultKey(), text.trim());
            android.content.Intent fill = new android.content.Intent();
            android.app.RemoteInput.addResultsToIntent(inputs, fill, words);
            reply.actionIntent.send(c, 0, fill);
            return true;
        } catch (Exception e) { ErrorLog.ignored("JarvisNotifications.sendReply", e); return false; }
    }

    /**
     * For "reply to Rahul saying yes" ({@link NotificationReply}): every notification whose title is that person (whole
     * name) and that has a Reply box, newest first, one per person and app, each as {key, the name as shown, the app's
     * name}; empty when there is none, null when reading is off. Two or more means Jarvis asks which one.
     * Never Jarvis's own, the system's, a money or password app's, a group chat or one that looks like a code. Sends nothing.
     */
    static List<String[]> replyableFrom(Context c, String who) {
        JarvisNotifications s = instance;
        if (s == null || who == null || who.trim().isEmpty()) return null;
        StatusBarNotification[] all;
        try { all = s.getActiveNotifications(); } catch (Exception e) { return null; }
        List<String[]> out = new ArrayList<>();
        if (all == null) return out;
        java.util.Arrays.sort(all, (a, b) -> Long.compare(b.getPostTime(), a.getPostTime()));
        for (StatusBarNotification n : all) {
            String pkg = n.getPackageName();
            if (pkg.equals(c.getPackageName()) || pkg.equals("android") || pkg.equals("com.android.systemui") || WhatsAppSender.blocked(pkg)) continue;
            Notification no = n.getNotification();
            String title = replyTitle(no);
            if (title == null || !AppMatcher.sentBy(who, title, "")) continue;
            String label;
            try { PackageManager pm = c.getPackageManager(); label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(); } catch (Exception e) { label = pkg; }
            NotificationReply.addChoice(out, new String[]{n.getKey(), title, label});
        }
        return out;
    }

    /** Presses the first button with these words in a notification of this app ("Exit navigation" in Maps' own); false when there is none or reading is off. */
    static boolean press(String pkg, java.util.function.Predicate<CharSequence> words) {
        JarvisNotifications s = instance;
        if (s == null || pkg == null) return false;
        try {
            StatusBarNotification[] all = s.getActiveNotifications();
            if (all != null) for (StatusBarNotification n : all) {
                Notification.Action[] buttons = pkg.equals(n.getPackageName()) ? n.getNotification().actions : null;
                if (buttons != null) for (Notification.Action a : buttons) if (a.actionIntent != null && words.test(a.title)) { a.actionIntent.send(); return true; }
            }
        } catch (Exception e) { ErrorLog.ignored("JarvisNotifications.press", e); }
        return false;
    }

    /**
     * The same for a clock app: its alarm or timer that rings now (that notification would also fill a locked screen), or
     * with ringing false one that waits or runs, when also stands on another of its buttons ("+1 min" is only on a timer).
     */
    static boolean pressClock(boolean ringing, java.util.function.Predicate<CharSequence> also, java.util.function.Predicate<CharSequence> words) {
        JarvisNotifications s = instance;
        if (s == null) return false;
        try {
            StatusBarNotification[] all = s.getActiveNotifications();
            if (all != null) for (StatusBarNotification n : all) {
                Notification no = n.getNotification();
                if (no.actions == null || !ofClock(s, n, ringing)) continue;
                boolean right = also == null;
                for (Notification.Action a : no.actions) right |= also != null && a.title != null && also.test(a.title);
                if (right) for (Notification.Action a : no.actions) if (a.actionIntent != null && a.title != null && words.test(a.title)) { a.actionIntent.send(); return true; }
            }
        } catch (Exception e) { ErrorLog.ignored("JarvisNotifications.pressClock", e); }
        return false;
    }

    /** A clock app's alarm or timer rings now, also one that only shakes the phone. False too when reading notifications is off. */
    static boolean clockRings() {
        JarvisNotifications s = instance;
        if (s == null) return false;
        try {
            StatusBarNotification[] all = s.getActiveNotifications();
            if (all != null) for (StatusBarNotification n : all) if (ofClock(s, n, true)) return true;
        } catch (Exception e) { ErrorLog.ignored("JarvisNotifications.clockRings", e); }
        return false;
    }

    private static boolean ofClock(JarvisNotifications s, StatusBarNotification n, boolean ringing) {
        Notification no = n.getNotification();
        return (no.fullScreenIntent != null) == ringing && !n.getPackageName().equals(s.getPackageName()) && (n.getPackageName().contains("clock") || ringing && Notification.CATEGORY_ALARM.equals(no.category));
    }

    /** The one-to-one chat's name a notification can be replied to, or null (no Reply box, a group, a code, a summary). */
    private static String replyTitle(Notification no) {
        if (no == null || (no.flags & Notification.FLAG_GROUP_SUMMARY) != 0 || replyAction(no) == null) return null;
        Bundle x = no.extras;
        if (x == null || x.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)) return null;
        CharSequence conv = x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE);
        String title = NotificationReply.chatTitle(String.valueOf(x.getCharSequence(Notification.EXTRA_TITLE, "")), conv == null ? null : conv.toString());
        return title == null || SECRET.matcher(title + " " + x.getCharSequence(Notification.EXTRA_TEXT, "")).matches() ? null : title;
    }

    /**
     * Sends the words through the Reply box of the notification with this key (only after the owner said yes), and only
     * while that notification is still the same person's one-to-one chat: an app may reuse the key for someone else's
     * message, and then nothing is sent (false, as when the notification is gone).
     */
    static boolean replyByKey(Context c, String key, String title, String text) {
        JarvisNotifications s = instance;
        if (s == null || key == null || title == null || text == null || text.trim().isEmpty()) return false;
        StatusBarNotification[] all;
        try { all = s.getActiveNotifications(new String[]{key}); } catch (Exception e) { return false; }
        if (all == null || all.length == 0 || all[0] == null) return false;
        Notification no = all[0].getNotification();
        if (!NotificationReply.samePerson(title, replyTitle(no))) return false;
        Notification.Action a = replyAction(no);
        return a != null && sendReply(c, a, text);
    }

    private static Notification.Action replyAction(Notification no) {
        if (no.actions == null) return null;
        for (Notification.Action a : no.actions) {
            android.app.RemoteInput[] in = a.getRemoteInputs();
            if (a.actionIntent == null || in == null || in.length == 0) continue;
            for (android.app.RemoteInput r : in) if (r.getAllowFreeFormInput()) return a;
        }
        return null;
    }

    /**
     * For "catch me up": one {app, who, count, "chat" when somebody wrote it} per notification that waits (not ongoing, not a group summary, not a call),
     * newest first, at most 30. Returns how many private ones were skipped, or -1 when reading notifications is off.
     */
    static int unseen(Context c, List<String[]> out) {
        JarvisNotifications s = instance;
        if (s == null) return -1;
        StatusBarNotification[] all;
        try { all = s.getActiveNotifications(); } catch (Exception e) { return -1; }
        if (all == null) return 0;
        java.util.Arrays.sort(all, (a, b) -> Long.compare(b.getPostTime(), a.getPostTime()));
        PackageManager pm = c.getPackageManager();
        int hidden = 0;
        for (StatusBarNotification n : all) {
            if (out.size() >= 30) break;
            String pkg = n.getPackageName();
            if (pkg.equals(c.getPackageName()) || pkg.equals("android") || pkg.equals("com.android.systemui")) continue;
            Notification no = n.getNotification();
            if ((no.flags & Notification.FLAG_ONGOING_EVENT) != 0 || (no.flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
            if (Notification.CATEGORY_CALL.equals(no.category) || "missed_call".equals(no.category)) continue; // calls come from call history
            Bundle x = no.extras;
            String title = x == null ? "" : String.valueOf(x.getCharSequence(Notification.EXTRA_TITLE, ""));
            String text = x == null ? "" : String.valueOf(x.getCharSequence(Notification.EXTRA_TEXT, ""));
            if (title.isEmpty() && text.isEmpty()) continue;
            if (WhatsAppSender.blocked(pkg) || SECRET.matcher(title + " " + text).matches()) { hidden++; continue; }
            CharSequence chat = x == null ? null : x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE);
            String who = (chat != null && chat.length() > 0 ? chat.toString() : title).replaceAll("\\s*\\(\\d+[^)]*\\)", "").trim();
            android.os.Parcelable[] msgs = x == null ? null : x.getParcelableArray(Notification.EXTRA_MESSAGES);
            String label;
            try { label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(); } catch (Exception e) { label = pkg; }
            out.add(new String[]{label, who.length() > 40 ? who.substring(0, 40) : who, String.valueOf(msgs == null || msgs.length == 0 ? 1 : msgs.length), message(no) ? "chat" : ""});
        }
        return hidden;
    }

    /** Somebody wrote this (a chat, an SMS): their words are read in another voice than what an app says. */
    private static boolean message(Notification no) { return Notification.CATEGORY_MESSAGE.equals(no.category) || replyAction(no) != null; }

    /** Words to speak for the newest notifications, optionally only from one app (by name). */
    static String readRecent(Context c, String appName, int max) {
        JarvisNotifications s = instance;
        if (s == null) return null;
        StatusBarNotification[] all;
        try { all = s.getActiveNotifications(); } catch (Exception e) { return null; }
        if (all == null) return "";
        java.util.Arrays.sort(all, (a, b) -> Long.compare(b.getPostTime(), a.getPostTime()));
        PackageManager pm = c.getPackageManager();
        List<String> out = new ArrayList<>();
        int hidden = 0;
        for (StatusBarNotification n : all) {
            if (out.size() >= max) break;
            String pkg = n.getPackageName();
            if (pkg.equals(c.getPackageName()) || pkg.equals("android") || pkg.equals("com.android.systemui")) continue;
            Notification no = n.getNotification();
            if ((no.flags & Notification.FLAG_ONGOING_EVENT) != 0 || (no.flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
            String label;
            try { label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(); } catch (Exception e) { label = pkg; }
            if (appName != null && !appName.isEmpty() && AppMatcher.match(appName, java.util.Collections.singletonList(new AppMatcher.App(label, pkg))) == null) continue;
            Bundle x = no.extras;
            String title = x == null ? "" : String.valueOf(x.getCharSequence(Notification.EXTRA_TITLE, ""));
            String text = x == null ? "" : String.valueOf(x.getCharSequence(Notification.EXTRA_TEXT, ""));
            if (title.isEmpty() && text.isEmpty()) continue;
            if (WhatsAppSender.blocked(pkg) || SECRET.matcher(title + " " + text).matches()) { hidden++; continue; }
            if (text.length() > 140) text = text.substring(0, 140);
            out.add(label + ", " + title + (text.isEmpty() ? "" : ": " + (message(no) ? Quoted.by(Quoted.name(title), text) : text)));
        }
        StringBuilder b = new StringBuilder();
        if (out.isEmpty()) b.append(hidden > 0 ? "" : "Boss, you have no new notifications" + (appName == null || appName.isEmpty() ? "" : " from " + appName) + ".");
        else { b.append("Boss, ").append(out.size()).append(out.size() == 1 ? " notification. " : " notifications. "); for (String o : out) b.append(o).append(". "); }
        if (hidden > 0) b.append(" I skipped ").append(hidden).append(hidden == 1 ? " private one" : " private ones").append(", like codes or bank messages.");
        return b.toString().trim();
    }
}
