package com.growthos.jarvis;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.AudioManager;
import android.provider.CallLog;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Briefing, next alarm, calendar, Do Not Disturb, ringer mode and missed calls. Public Android APIs only. */
final class Extras {
    private Extras() { }

    static boolean has(Context c, String perm) { return c.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED; }

    private static String clock(long t) { return new SimpleDateFormat("h:mm a", Locale.ENGLISH).format(new Date(t)); }

    private static String dayWord(long t) {
        Calendar now = Calendar.getInstance(), x = Calendar.getInstance();
        x.setTimeInMillis(t);
        int d = x.get(Calendar.DAY_OF_YEAR) - now.get(Calendar.DAY_OF_YEAR) + 365 * (x.get(Calendar.YEAR) - now.get(Calendar.YEAR));
        return d == 0 ? "today" : d == 1 ? "tomorrow" : "on " + new SimpleDateFormat("EEEE d MMMM", Locale.ENGLISH).format(new Date(t));
    }

    /** The next alarm's time as "6:30 am", or null when there is none. */
    static String nextAlarmClock(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        AlarmManager.AlarmClockInfo a = am == null ? null : am.getNextAlarmClock();
        return a == null ? null : clock(a.getTriggerTime()).toLowerCase(Locale.ROOT);
    }

    /** "5:30 AM tomorrow", or null when no alarm is set. */
    static String nextAlarmDay(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        AlarmManager.AlarmClockInfo a = am == null ? null : am.getNextAlarmClock();
        return a == null ? null : clock(a.getTriggerTime()) + " " + dayWord(a.getTriggerTime());
    }

    /** When the next alarm rings, to the minute, or null when none is set. */
    static java.time.LocalDateTime nextAlarmAt(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        AlarmManager.AlarmClockInfo a = am == null ? null : am.getNextAlarmClock();
        return a == null ? null : java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(a.getTriggerTime()), java.time.ZoneId.systemDefault()).truncatedTo(java.time.temporal.ChronoUnit.MINUTES);
    }

    /** Next alarm from the clock app, as Android reports it. */
    static String nextAlarm(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        AlarmManager.AlarmClockInfo a = am == null ? null : am.getNextAlarmClock();
        if (a == null) return "Boss, you have no alarms set.";
        return "Boss, your next alarm is at " + clock(a.getTriggerTime()) + " " + dayWord(a.getTriggerTime()) + ".";
    }

    /** Today's events for the summary of the day, "Standup at 10:00 AM". Null when calendar permission is missing. */
    static List<String> events(Context c) {
        if (!has(c, Manifest.permission.READ_CALENDAR)) return null;
        java.time.ZoneId zone = java.time.ZoneId.systemDefault();
        java.time.LocalDate day = java.time.LocalDate.now(zone);
        long start = day.atStartOfDay(zone).toInstant().toEpochMilli(), a = 24L * 3600 * 1000;
        List<String> out = new ArrayList<>();
        for (NextEvent.Ev e : CalendarDays.on(NextEvent.read(c, start - a, start + 2 * a), day, 1, zone)) out.add(CalendarDays.event(e, zone));
        return out;
    }

    /** Morning-style summary built on the phone; weather is added by the caller when online. */
    static String briefing(Context c, String name) {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String hello = h < 12 ? "Good morning" : h < 17 ? "Good afternoon" : "Good evening";
        StringBuilder b = new StringBuilder(hello).append(", ").append(name == null || name.isEmpty() ? "Boss" : name).append(". ");
        b.append("It's ").append(new SimpleDateFormat("h:mm a 'on' EEEE, d MMMM", Locale.ENGLISH).format(new Date())).append(". ");
        android.os.BatteryManager bm = (android.os.BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
        if (bm != null) b.append("Battery is ").append(bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)).append(" percent. ");
        b.append(Birthdays.briefing(Memory.all(c), java.time.LocalDate.now()));
        List<String> ev = events(c);
        if (ev != null) {
            if (ev.isEmpty()) b.append("No events on your calendar today. ");
            else b.append("You have ").append(ev.size()).append(ev.size() == 1 ? " event" : " events").append(" today, first ").append(ev.get(0)).append(". ");
        }
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        AlarmManager.AlarmClockInfo a = am == null ? null : am.getNextAlarmClock();
        if (a != null) b.append("Next alarm ").append(clock(a.getTriggerTime())).append(" ").append(dayWord(a.getTriggerTime())).append(". ");
        int notes = Notes.all(c).size();
        if (notes > 0) b.append("You have ").append(notes).append(notes == 1 ? " note." : " notes.");
        return b.toString().trim();
    }

    /** Do Not Disturb on (priority only) or off, through the notification listener (no extra permission). */
    static String dnd(Context c, boolean on) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && nm.isNotificationPolicyAccessGranted()) {
            nm.setInterruptionFilter(on ? NotificationManager.INTERRUPTION_FILTER_PRIORITY : NotificationManager.INTERRUPTION_FILTER_ALL);
            return on ? "Do Not Disturb is on, Boss." : "Do Not Disturb is off, Boss.";
        }
        if (JarvisNotifications.setDnd(on)) return on ? "Do Not Disturb is on, Boss." : "Do Not Disturb is off, Boss.";
        return null; // caller opens the settings page
    }

    /** silent, vibrate or normal. Returns null when Android needs Do Not Disturb access first. */
    static String ringer(Context c, String mode) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return "Boss, I can't change the ringer.";
        try {
            if ("silent".equals(mode)) {
                if (!JarvisNotifications.connected()) { am.setRingerMode(AudioManager.RINGER_MODE_SILENT); }
                else { am.setRingerMode(AudioManager.RINGER_MODE_VIBRATE); JarvisNotifications.setDnd(true); }
                return "Phone is on silent, Boss.";
            }
            if ("vibrate".equals(mode)) { am.setRingerMode(AudioManager.RINGER_MODE_VIBRATE); return "Phone is on vibrate, Boss."; }
            JarvisNotifications.setDnd(false);
            am.setRingerMode(AudioManager.RINGER_MODE_NORMAL);
            return "Ringer is back on, Boss.";
        } catch (SecurityException e) { return null; }
    }

    /** Missed calls in the last 24 hours, newest first: {name or number, number}. Null without permission. */
    static List<String[]> missedCalls(Context c) {
        return calls(c, CallLog.Calls.TYPE + "=" + CallLog.Calls.MISSED_TYPE + " AND " + CallLog.Calls.DATE + ">" + (System.currentTimeMillis() - 24L * 3600 * 1000), 10);
    }

    /** Missed calls from the last 24 hours that the phone still shows as new (not yet looked at). Null without permission. */
    static List<String[]> newMissedCalls(Context c) {
        return calls(c, CallLog.Calls.TYPE + "=" + CallLog.Calls.MISSED_TYPE + " AND " + CallLog.Calls.NEW + "=1 AND " + CallLog.Calls.DATE + ">" + (System.currentTimeMillis() - 24L * 3600 * 1000), 10);
    }

    /** The most recent incoming or missed call: {name or number, number}, or null. */
    static String[] lastCaller(Context c) {
        List<String[]> l = calls(c, CallLog.Calls.TYPE + " IN (" + CallLog.Calls.MISSED_TYPE + "," + CallLog.Calls.INCOMING_TYPE + ")", 1);
        return l == null || l.isEmpty() ? null : l.get(0);
    }

    private static List<String[]> calls(Context c, String where, int max) {
        if (!has(c, Manifest.permission.READ_CALL_LOG)) return null;
        List<String[]> out = new ArrayList<>();
        String[] cols = {CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.DATE};
        try (Cursor cur = c.getContentResolver().query(CallLog.Calls.CONTENT_URI, cols, where, null, CallLog.Calls.DATE + " DESC")) {
            while (cur != null && cur.moveToNext() && out.size() < max) {
                String name = cur.getString(0), num = cur.getString(1);
                if (num == null || num.trim().isEmpty()) continue;
                out.add(new String[]{name == null || name.trim().isEmpty() ? spaced(num) : name.trim(), num, clock(cur.getLong(2))});
            }
        } catch (Exception ex) { ErrorLog.ignored("Extras.calls", ex); }
        return out;
    }

    /** "9876543210" -> "9 8 7 6 5 4 3 2 1 0" so text-to-speech reads digits one by one. */
    static String spaced(String num) { return num.replaceAll("[^0-9+]", "").replaceAll("(.)(?=.)", "$1 "); }

    /** The one person with a name among today's missed calls ("who called me", then "message them I'll call later"), else null. */
    static String onlyMissed(Context c) {
        List<String[]> l = missedCalls(c);
        if (l == null || l.isEmpty()) return null;
        for (String[] x : l) if (!x[0].equals(l.get(0)[0])) return null;
        return l.get(0)[0].matches("[+\\d ]*") ? null : l.get(0)[0];
    }

    static String speakMissed(Context c) {
        List<String[]> l = missedCalls(c);
        if (l == null) return "Boss, please allow call history under Basics to get started in Jarvis setup first.";
        if (l.isEmpty()) return "Boss, no missed calls today.";
        StringBuilder b = new StringBuilder("Boss, ").append(l.size()).append(l.size() == 1 ? " missed call. " : " missed calls. ");
        for (int i = 0; i < Math.min(5, l.size()); i++) b.append(l.get(i)[0]).append(" at ").append(l.get(i)[2]).append(". ");
        return b.toString().trim();
    }
}
