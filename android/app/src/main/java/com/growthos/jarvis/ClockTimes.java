package com.growthos.jarvis;

import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONObject;

/**
 * Clock times for repeating reminders, the daily briefing and time-triggered automations. Each repeating item keeps
 * its local clock time ("clock": "09:00", and "weekday": 1 = Monday … 7 = Sunday for a weekly one), and its next time
 * is worked out with a Calendar in the phone's current zone. So "every day at 9" stays at 9 across a daylight-saving
 * change and after travel to another time zone, instead of stepping a fixed 24 hours. Plain Java, unit-tested.
 * Its "zone" field says which zone its saved "at" was worked out in.
 */
final class ClockTimes {
    /** "zone": the time zone its saved time was worked out in, so travel can keep the same local day. */
    static final String CLOCK = "clock", WEEKDAY = "weekday", ZONE = "zone";
    /** The regular time that a ring moved "just this once" stands in for, so that one doesn't ring as well (see {@link ReminderMove}). */
    static final String INSTEAD = "instead";
    private ClockTimes() { }

    /** True for the repeats this handles ("daily", "weekly", "every:60" from {@link Intervals}, "monthly:5" and "yearly:03-12" from {@link MonthlyReminder}, "on:14" and others from {@link MoreRepeats}). */
    static boolean repeats(String repeat) { return "daily".equals(repeat) || "weekly".equals(repeat) || Intervals.minutes(repeat) > 0 || MonthlyReminder.is(repeat) || MoreRepeats.is(repeat); }

    static boolean repeats(JSONObject r) { return r != null && repeats(r.optString("repeat", "none")); }

    /** "09:00": the local clock time of `at` in the zone. */
    static String clockOf(long at, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(at);
        return String.format(Locale.ROOT, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    /** 1 = Monday … 7 = Sunday, as in {@link Reminders}. */
    static int weekdayOf(long at, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(at);
        return (c.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1;
    }

    /** True for "HH:mm" with a real hour and minute. */
    static boolean validClock(String clock) {
        if (clock == null || !clock.matches("\\d{2}:\\d{2}")) return false;
        return Integer.parseInt(clock.substring(0, 2)) < 24 && Integer.parseInt(clock.substring(3)) < 60;
    }

    /**
     * The first time strictly after `after` that the clock time (on the weekday, when weekday is 1-7; every day when it
     * is 0) comes round in the zone.
     */
    static long next(String clock, int weekday, long after, TimeZone tz) {
        int h = Integer.parseInt(clock.substring(0, 2)), m = Integer.parseInt(clock.substring(3));
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(after);
        c.set(Calendar.HOUR_OF_DAY, h); c.set(Calendar.MINUTE, m); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        boolean weekly = weekday >= 1 && weekday <= 7;
        if (weekly) {
            int today = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1;
            c.add(Calendar.DAY_OF_YEAR, (weekday - today + 7) % 7);
        }
        // Calendar works out each day's offset, so a daylight-saving change between now and then keeps the clock time.
        for (int i = 0; i < 400 && c.getTimeInMillis() <= after; i++) {
            c.add(Calendar.DAY_OF_YEAR, weekly ? 7 : 1);
            c.set(Calendar.HOUR_OF_DAY, h); c.set(Calendar.MINUTE, m);
        }
        return c.getTimeInMillis();
    }

    /**
     * Gives a repeating item its clock time (and weekday) from its saved time in the zone, when it has none yet: a new
     * item whose caller gave only the first time, or one saved before clock times were kept. Returns true if it added them.
     */
    static boolean ensure(JSONObject r, TimeZone tz) {
        if (!repeats(r) || Intervals.minutes(r.optString("repeat")) > 0) return false; // an interval has no clock time
        boolean weekly = "weekly".equals(r.optString("repeat"));
        int wd = r.optInt(WEEKDAY, 0);
        if (validClock(r.optString(CLOCK, null)) && (!weekly || wd >= 1 && wd <= 7)) return false;
        long at = r.optLong("at", 0);
        if (at <= 0) return false;
        try {
            if (!validClock(r.optString(CLOCK, null))) r.put(CLOCK, clockOf(at, tz));
            if (weekly && (wd < 1 || wd > 7)) r.put(WEEKDAY, weekdayOf(at, tz));
            if (!r.has(ZONE)) r.put(ZONE, tz.getID());
            return true;
        } catch (Exception ex) {
            ErrorLog.ignored("ClockTimes.ensure", ex);
            return false;
        }
    }

    /** Before saving: its clock time (when missing) and the zone its saved time was worked out in (the phone's zone now). */
    static void stamp(JSONObject r, TimeZone tz) {
        if (!repeats(r)) return;
        ensure(r, tz);
        try { r.put(ZONE, tz.getID()); } catch (Exception ex) { ErrorLog.ignored("ClockTimes.stamp", ex); }
    }

    /** The item's next time strictly after `after`, stepping over the days {@link ReminderSkip} keeps quiet; -1 when it doesn't repeat, or its last day is over ({@link RepeatSpan}). */
    static long nextFor(JSONObject r, long after, TimeZone tz) {
        long at = regular(r, Math.max(after, r.optLong(INSTEAD)), tz);
        for (java.time.LocalDate last; at > 0 && (last = ReminderSkip.quietUntil(r, ReminderSkip.date(at, tz))) != null; )
            at = regular(r, last.plusDays(1).atStartOfDay(tz.toZoneId()).toInstant().toEpochMilli() - 1, tz);
        return at > 0 && RepeatSpan.over(r, at, tz) ? -1 : at;
    }

    /** Its next time from the repeat alone; -1 when it doesn't repeat. */
    private static long regular(JSONObject r, long after, TimeZone tz) {
        if (!repeats(r)) return -1;
        int every = Intervals.minutes(r.optString("repeat"));
        if (every > 0) return RemindEvery.next(r, after, every, tz); // its own start, when it has one
        ensure(r, tz);
        String clock = r.optString(CLOCK, null);
        if (!validClock(clock)) return -1;
        if (MoreRepeats.is(r.optString("repeat"))) return MoreRepeats.next(r.optString("repeat"), clock, after, tz);
        if (MonthlyReminder.is(r.optString("repeat"))) return MonthlyReminder.next(r.optString("repeat"), clock, after, tz);
        return next(clock, "weekly".equals(r.optString("repeat")) ? r.optInt(WEEKDAY, 0) : 0, after, tz);
    }

    /**
     * After the phone's time zone changed: the new time for a waiting repeating item (its clock time where the phone is
     * now), or -1 to leave it (not repeating, already due, or unchanged). An item saved before clock times were kept is
     * left as it is: its saved time was worked out in the old zone, so a clock time read from it in the new zone would be
     * wrong (the app update's reschedule gives such items their clock time while the zone is still the old one).
     */
    static long retimed(JSONObject r, long now, TimeZone tz) {
        if (!repeats(r) || !validClock(r.optString(CLOCK, null))) return -1; // an interval has no clock time: it stays
        long old = r.optLong("at", 0);
        if (old <= now) return -1; // due or firing: it moves on when it fires
        if (r.has(INSTEAD)) return -1; // moved just this once: its clock time is not this ring's
        long at = -1;
        String was = r.optString(ZONE, "");
        // A daily item already in its run (due within a day) takes its next clock time from now here: keeping the old
        // zone's date could skip a day after flying west. Weekly ones, and one that starts later, keep their day.
        boolean running = "daily".equals(r.optString("repeat")) && old - now <= 24 * 3_600_000L;
        if (!was.isEmpty() && !running) {
            // The same local day it was due on, at its clock time here: one that starts later (next Thursday) still starts then.
            Calendar day = Calendar.getInstance(TimeZone.getTimeZone(was));
            day.setTimeInMillis(old);
            String clock = r.optString(CLOCK);
            Calendar c = Calendar.getInstance(tz);
            c.clear();
            c.set(day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH),
                    Integer.parseInt(clock.substring(0, 2)), Integer.parseInt(clock.substring(3)), 0);
            at = c.getTimeInMillis();
        }
        if (at <= now) at = nextFor(r, now, tz); // that time has already passed here: its next time
        return at <= 0 || at == old ? -1 : at;
    }

    /** Saves the item's next time, worked out in the zone. */
    static void place(JSONObject r, long at, TimeZone tz) {
        r.remove(INSTEAD);
        try { r.put("at", at); if (repeats(r)) r.put(ZONE, tz.getID()); }
        catch (Exception ex) { ErrorLog.ignored("ClockTimes.place", ex); }
    }
}
