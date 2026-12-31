package com.growthos.jarvis;

import java.util.Calendar;
import java.util.TimeZone;
import org.json.JSONObject;

/**
 * Reminders that repeat every so many minutes or hours ("remind me to drink water every hour"), saved with repeat
 * "every:60". They ring only in waking hours, 8 AM to 10 PM, so an hourly reminder never wakes anyone at night: after
 * 10 PM the next one is at 8 AM. Plain Java (unit-tested) apart from {@link #save}.
 */
final class Intervals {
    private Intervals() { }

    static final int FROM_HOUR = 8, TO_HOUR = 22, MIN_MINUTES = 15, MAX_MINUTES = 12 * 60;

    /** 60 for "every:60"; 0 for "none", "daily", "weekly" or anything else. */
    static int minutes(String repeat) {
        if (repeat == null || !repeat.startsWith("every:")) return 0;
        try { int m = Integer.parseInt(repeat.substring(6)); return m >= MIN_MINUTES && m <= MAX_MINUTES ? m : 0; }
        catch (NumberFormatException e) { return 0; }
    }

    /** 60 for "1 hour", 90 for "90 minutes", 30 for "30 minutes"; 0 when it isn't an interval Jarvis repeats. */
    static int fromWords(String every) {
        if (every == null) return 0;
        String[] p = every.trim().split("\\s+");
        if (p.length != 2) return 0;
        int n;
        try { n = Integer.parseInt(p[0]); } catch (NumberFormatException e) { return 0; }
        int m = p[1].startsWith("hour") ? n * 60 : p[1].startsWith("minute") ? n : 0;
        return m >= MIN_MINUTES && m <= MAX_MINUTES ? m : 0;
    }

    /** "every hour", "every 2 hours", "every 30 minutes", "every 90 minutes". */
    static String name(int minutes) {
        if (minutes % 60 == 0) return minutes == 60 ? "every hour" : "every " + minutes / 60 + " hours";
        return "every " + minutes + " minutes";
    }

    /** The first time after {@code after}, the interval on, inside waking hours (8 AM to 10 PM) in the zone. */
    static long next(long after, int minutes, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(after + minutes * 60_000L);
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        int mins = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        if (mins < FROM_HOUR * 60) { c.set(Calendar.HOUR_OF_DAY, FROM_HOUR); c.set(Calendar.MINUTE, 0); }
        else if (mins > TO_HOUR * 60) { c.add(Calendar.DAY_OF_YEAR, 1); c.set(Calendar.HOUR_OF_DAY, FROM_HOUR); c.set(Calendar.MINUTE, 0); }
        return c.getTimeInMillis();
    }

    /** "Okay Boss, I'll remind you to drink water every hour, from 8 AM to 10 PM. The first one is at 3:00 PM. To end it, …" */
    static String words(String task, int minutes, long first, TimeZone tz) { return words(task, minutes, first, tz, ""); }

    /** until: " until Friday, 8 January" for one that ends, or "". */
    static String words(String task, int minutes, long first, TimeZone tz, String until) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(first);
        String at = DailyBriefing.spokenTime(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
        Calendar today = Calendar.getInstance(tz);
        boolean tomorrow = c.get(Calendar.DAY_OF_YEAR) != today.get(Calendar.DAY_OF_YEAR);
        return "Okay Boss, I'll remind you " + Reminders.about(task) + " " + name(minutes) + (until.contains(":") ? until : ", from 8 AM to 10 PM" + (until.isEmpty() ? "" : "," + until)) + ". The first one is "
                + (tomorrow ? "tomorrow " : "") + "at " + at + ". To end it, say: stop reminding me to " + task + ".";
    }

    /** Saves the repeating reminder and says so. False when the interval isn't one Jarvis repeats (the caller explains). */
    static boolean save(WakeWordService s, String heard, String spec, String task, Runnable done) {
        java.time.LocalDate last = RepeatSpan.days(spec)[1]; // "every 2 hours until friday", "… until 8 pm"
        int cut = spec.indexOf(" end:");
        long end = cut < 0 ? 0 : Long.parseLong(spec.substring(cut + 5).trim());
        String every = spec.replaceFirst(" (?:last|end):.*$", "");
        int m = fromWords(every);
        if (m == 0 || task == null || task.trim().isEmpty()) return false;
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();
        long first = next(now, m, tz);
        try {
            JSONObject r = new JSONObject().put("id", "voice-" + now).put("text", task.trim()).put("at", first)
                    .put("repeat", "every:" + m).put("createdAt", now);
            if (last != null) r.put(RepeatSpan.LAST, last.toString());
            if (end > 0) r.put(RepeatSpan.END, end);
            if (RepeatSpan.over(r, first, tz)) { s.remember(heard, "reminder " + name(m) + ": over before the first ring"); s.say("Boss, that is over before the first one would ring, so I set nothing. Say a later end.", done); return true; }
            String said = SaveReminder.save(s, r, words(task.trim(), m, first, tz, RepeatSpan.note(r, now, tz)).replaceFirst("^Okay Boss, ", ""));
            s.remember(heard, "reminder " + name(m) + ": " + task);
            s.say(said, done);
        } catch (Exception e) {
            s.remember(heard, "reminder not saved: " + e);
            s.say("Boss, I couldn't set that reminder.", done);
        }
        return true;
    }
}
