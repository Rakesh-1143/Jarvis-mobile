package com.growthos.jarvis;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Saves KALKI reminders/routines on the phone and schedules them with Android's
 * built-in AlarmManager (free, no extra library, works while the phone sleeps).
 * Only shows a notification: it never opens or controls other apps by itself.
 */
final class AutomationStore {
    static final String ACTION_FIRE = "com.growthos.jarvis.automation.FIRE";
    private static final String PREFS = "kalki_automation", KEY = "routines";
    private static final long DAY = 24L * 60 * 60 * 1000;
    private AutomationStore() {}

    static synchronized JSONArray all(Context c) {
        try { return new JSONArray(prefs(c).getString(KEY, "[]")); } catch (Exception e) { return new JSONArray(); }
    }
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    private static synchronized void save(Context c, JSONArray a) { prefs(c).edit().putString(KEY, a.toString()).apply(); }

    static synchronized JSONObject find(Context c, String id) {
        JSONArray a = all(c);
        for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (o != null && id.equals(o.optString("id"))) return o; }
        return null;
    }

    /** Adds or replaces a routine, then schedules it. Returns true if the alarm is exact. */
    static synchronized boolean put(Context c, JSONObject r) {
        JSONArray a = all(c), out = new JSONArray();
        String id = r.optString("id");
        for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (o != null && !id.equals(o.optString("id"))) out.put(o); }
        out.put(r); save(c, out);
        return schedule(c, r);
    }

    static synchronized boolean remove(Context c, String id) {
        JSONArray a = all(c), out = new JSONArray(); boolean found = false;
        for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (o == null) continue; if (id.equals(o.optString("id"))) found = true; else out.put(o); }
        save(c, out); alarms(c).cancel(pending(c, id)); return found;
    }

    /**
     * Removes every reminder the owner set. Scheduled WhatsApp messages, quiet time's end, automations and the
     * daily briefing share this list but are not reminders: they stay.
     */
    static synchronized int removeAll(Context c) {
        JSONArray a = all(c), keep = new JSONArray();
        int removed = 0;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            if (!isReminder(o)) { keep.put(o); continue; }
            alarms(c).cancel(pending(c, o.optString("id")));
            removed++;
        }
        save(c, keep); return removed;
    }

    /** A reminder the owner set (not a scheduled message, quiet time, an automation or the briefing). */
    static boolean isReminder(JSONObject o) { return o != null && o.optString("kind", "").isEmpty(); }

    /** The owner's reminders (and the daily briefing, which reads as one). */
    static JSONArray reminders(Context c) {
        JSONArray a = all(c), out = new JSONArray();
        for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (isReminder(o) || o != null && DailyBriefing.KIND.equals(o.optString("kind"))) out.put(o); }
        return out;
    }

    /** Called after a reminder fires: repeat ones move to their next time, one-time ones are deleted. */
    static synchronized void afterFire(Context c, String id) {
        JSONObject r = find(c, id); if (r == null) return;
        long step = stepFor(r.optString("repeat", "none"));
        if (step <= 0) { remove(c, id); return; }
        long at = r.optLong("at"), now = System.currentTimeMillis();
        while (at <= now) at += step;
        try { r.put("at", at); } catch (Exception ex) { ErrorLog.ignored("AutomationStore.afterFire", ex); }
        put(c, r);
    }

    /** After a reboot or app update Android forgets alarms, so set them again. */
    static synchronized void rescheduleAll(Context c) {
        JSONArray a = all(c), keep = new JSONArray(); long now = System.currentTimeMillis();
        for (int i = 0; i < a.length(); i++) {
            JSONObject r = a.optJSONObject(i); if (r == null) continue;
            long step = stepFor(r.optString("repeat", "none")), at = r.optLong("at");
            // Quiet time that ended while the phone was off: turn the sound back on now, never leave it silent.
            if (at <= now && step <= 0 && Quiet.KIND.equals(r.optString("kind"))) { try { r.put("at", now + 5000); } catch (Exception ex) { ErrorLog.ignored("AutomationStore.rescheduleAll", ex); } keep.put(r); continue; }
            // A WhatsApp message due while the phone was off: send it if it is only a little late, else say it wasn't sent
            // (a repeating one then waits for its next time, so there's never a burst of late sends).
            if (at <= now && ScheduledMessages.KIND.equals(r.optString("kind"))) {
                if (ScheduledMessages.stillSend(at, now)) { try { r.put("at", now + 5000); } catch (Exception ex) { ErrorLog.ignored("AutomationStore.rescheduleAll", ex); } keep.put(r); }
                else {
                    ScheduledSender.missed(c, r); // once, as "tap to send", even if several days were missed
                    JSONObject next = RepeatingMessages.following(r, now); // a repeating one goes on from its next time
                    if (next != null) keep.put(next);
                }
                continue;
            }
            // A one-time reminder that came due while the phone was off: show it now, marked late, instead of losing it.
            if (deliverLate(r, now)) { try { if (!r.has("dueAt")) r.put("dueAt", at); r.put("at", now + 5000 + 1000L * keep.length()); } catch (Exception ex) { ErrorLog.ignored("AutomationStore.rescheduleAll", ex); } keep.put(r); continue; }
            if (at <= now && step <= 0) continue; // Missed long ago (or not a plain reminder): drop it.
            while (at <= now) at += step;
            try { r.put("at", at); } catch (Exception ex) { ErrorLog.ignored("AutomationStore.rescheduleAll", ex); }
            keep.put(r);
        }
        save(c, keep);
        for (int i = 0; i < keep.length(); i++) schedule(c, keep.optJSONObject(i));
    }

    /**
     * After the phone's time zone changes (travel): each repeating WhatsApp message keeps its clock time in the new zone
     * ("every day at 9" is 9 AM where the phone is now). Its id stays, so the new alarm replaces the old one. Returns how
     * many moved. Plain reminders keep their time: they save no clock time to work it out again.
     */
    static synchronized int retimeRepeats(Context c) {
        JSONArray a = all(c); long now = System.currentTimeMillis();
        java.util.List<JSONObject> moved = new java.util.ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject r = a.optJSONObject(i); long at = RepeatingMessages.retimed(r, now);
            if (at <= 0) continue;
            try { r.put("at", at); moved.add(r); } catch (Exception ex) { ErrorLog.ignored("AutomationStore.retimeRepeats", ex); }
        }
        if (moved.isEmpty()) return 0;
        save(c, a);
        for (JSONObject r : moved) schedule(c, r);
        return moved.size();
    }

    /** How late a missed one-time reminder may still be shown after the phone comes back on. */
    static final long LATE_LIMIT_MS = DAY;

    /**
     * True for a plain one-time reminder ("remind me tomorrow at 9 to call Ravi") that came due while the phone was off
     * or restarting, at most a day ago. Automations, quiet time, briefings and WhatsApp messages have their own rules.
     */
    static boolean deliverLate(JSONObject r, long now) {
        if (r == null || !r.optString("kind", "").isEmpty() || stepFor(r.optString("repeat", "none")) > 0) return false;
        long at = r.optLong("at", 0), due = r.optLong("dueAt", at); // restarted again before it showed: still the first due time
        return at > 0 && at <= now && due > 0 && now - due <= LATE_LIMIT_MS;
    }

    static boolean canExact(Context c) { return Build.VERSION.SDK_INT < 31 || alarms(c).canScheduleExactAlarms(); }

    private static long stepFor(String repeat) {
        if ("daily".equals(repeat)) return DAY;
        if ("weekly".equals(repeat)) return 7 * DAY;
        return 0;
    }
    private static AlarmManager alarms(Context c) { return (AlarmManager) c.getSystemService(Context.ALARM_SERVICE); }
    private static PendingIntent pending(Context c, String id) {
        Intent i = new Intent(c, ReminderReceiver.class).setAction(ACTION_FIRE).setData(Uri.parse("kalki-reminder://" + Uri.encode(id))).putExtra("id", id);
        return PendingIntent.getBroadcast(c, id.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    private static boolean schedule(Context c, JSONObject r) {
        long at = r.optLong("at"); PendingIntent p = pending(c, r.optString("id"));
        try {
            if (canExact(c)) { alarms(c).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p); return true; }
        } catch (SecurityException ex) { ErrorLog.ignored("AutomationStore.schedule", ex); /* Exact alarms were turned off by the user. */ }
        alarms(c).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p); // May be a few minutes late.
        return false;
    }
}
