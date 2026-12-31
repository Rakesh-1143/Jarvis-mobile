package com.growthos.jarvis;

import java.time.LocalTime;

/**
 * "How much time is left on the timer?" / "timer kitna bacha": the Clock app runs the timer and can't be asked, so the
 * answer comes from Jarvis's own command log, where every timer it set is written as {@code HH:mm "…" -> timer 5 minutes}.
 * The log keeps minutes only, so the answer is "about"; a timer stopped later ("-> alarm timer") is not running.
 * Pure Java (unit-tested); {@link EverydayJobs} reads the log and opens the Clock's timers when no timer is known.
 */
final class TimerLeft {
    private TimerLeft() { }

    private static final Pattern LINE = Pattern.compile("^(\\d{1,2}):(\\d{2}) \".*\" -> (.*)$");
    private static final Pattern SET = Pattern.compile("^timer (\\d+) (hours?|minutes?|seconds)$");
    /** A timer that rang more than this long ago is not "the timer" any more. */
    private static final int STALE_SECS = 30 * 60;

    /** Where the newest timer line is kept, with its date, after the 5-line log has moved on. */
    static final String KEY_KEPT = "timer_left_kept";

    /**
     * Logs a command like {@link WakeWordService#remember}, then keeps the timer line the moment a timer is SET (so "time left"
     * still knows it after the 50-line log moves on) and forgets it when the timer is stopped ("-> alarm timer").
     */
    static void remember(WakeWordService s, String heard, String result) {
        s.remember(heard, result);
        try {
            android.content.SharedPreferences p = WakeWordService.prefs(s);
            String log = p.getString(WakeWordService.KEY_COMMAND_LOG, "");
            String k = kept(java.time.LocalDate.now().toString(), log.split("\n", 2)[0], result);
            if (k == null) return;
            if (k.isEmpty()) p.edit().remove(KEY_KEPT).apply(); else p.edit().putString(KEY_KEPT, k).apply();
        } catch (Exception e) { ErrorLog.ignored("TimerLeft.remember", e); }
    }

    /** What {@link #KEY_KEPT} becomes after a command: "today|line" for a timer set, "" (forget it) for a stop, null (as is) otherwise. */
    static String kept(String today, String newestLine, String result) {
        if (result == null) return null;
        String r = result.trim();
        if (r.equals("alarm timer")) return "";
        if (!SET.matcher(r).matches() || newestLine == null) return null;
        Matcher m = LINE.matcher(newestLine.trim());
        return m.matches() && m.group(3).trim().equals(r) ? today + "|" + newestLine.trim() : null;
    }

    /** The newest log line that set a timer, or null (also null when "stop the timer" came after it). */
    static String timerLine(String log) {
        if (log == null) return null;
        for (String line : log.split("\n")) {
            Matcher m = LINE.matcher(line.trim());
            if (!m.matches()) continue;
            String result = m.group(3).trim();
            if (result.equals("alarm timer")) return null;
            if (SET.matcher(result).matches()) return line.trim();
        }
        return null;
    }

    /** {seconds into the day it was set (to the minute), its length in seconds}, newest timer first; null when none or it was stopped. */
    static int[] lastTimer(String log) {
        if (log == null) return null;
        for (String line : log.split("\n")) {
            Matcher m = LINE.matcher(line.trim());
            if (!m.matches()) continue;
            String result = m.group(3).trim();
            if (result.equals("alarm timer")) return null; // "stop the timer" came after it
            Matcher t = SET.matcher(result);
            if (!t.matches()) continue;
            int n = Integer.parseInt(t.group(1));
            int len = t.group(2).startsWith("hour") ? n * 3600 : t.group(2).startsWith("minute") ? n * 60 : n;
            return new int[]{Integer.parseInt(m.group(1)) * 3600 + Integer.parseInt(m.group(2)) * 60, len};
        }
        return null;
    }

    private static final Pattern NAMED = Pattern.compile("^(?:how (?:much(?: more)? time|long|many minutes)(?: is| are)? (?:left|remaining) (?:on|in|for)|(?:time|minutes) (?:left|remaining) (?:on|in|for)|check|show(?: me)?) (?:the |my |that )?(?!(?:the|my|that|all|me|new|last|other) )([a-z]+(?: [a-z]+)?) timer$"
            + "|^(?:the |my )?([a-z]+(?: [a-z]+)?) timer (?:status|time left|how much time(?: is)? left|(?:mein |me |ka )?kitna (?:time )?(?:bacha|baki|baaki)(?: hai)?|(?:lo |ki )?(?:inka )?entha (?:sepu|time)(?: undi)?)$");

    /** Which timer "how much time is left on the rice timer" and "rice timer kitna bacha hai" ask about; null when none is named. */
    static String named(String t) {
        Matcher m = NAMED.matcher(t);
        return !m.matches() ? null : m.group(1) != null ? m.group(1) : m.group(2);
    }

    /** The log without the timers of another name ("start a rice timer for 10 minutes"); null when no timer was set with this one. */
    static String only(String log, String name) {
        StringBuilder b = new StringBuilder();
        boolean any = false;
        for (String line : log.split("\n")) {
            Matcher m = LINE.matcher(line.trim());
            boolean set = m.matches() && SET.matcher(m.group(3).trim()).matches();
            if (set && !(" " + line.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z]+", " ")).contains(" " + name + " ")) continue;
            any |= set;
            b.append(line).append('\n');
        }
        return any ? b.toString() : null;
    }

    /** What to say, or null when no timer Jarvis set is running (then the Clock's own timers are shown). */
    static String words(String log, LocalTime now) { return words(log, now, ""); }

    /** The same for the timer of that name; for the newest one when no timer has it. */
    static String words(String log, LocalTime now, String name) {
        String named = name.isEmpty() || log == null ? null : only(log, name);
        int[] t = lastTimer(named == null ? log : named);
        if (t == null) return null;
        int elapsed = Math.floorMod(now.toSecondOfDay() - t[0], 24 * 3600); // the log has no date: a start "after" now was yesterday
        int len = t[1];
        String timer = "your " + (named == null ? length(len) : name) + " timer";
        if (elapsed >= len + 60) return elapsed - len > STALE_SECS ? null : "Boss, " + timer + " has already finished.";
        int left = len + 30 - elapsed; // it was set somewhere in that minute: the middle is the best guess
        if (left < 60 || elapsed >= len) return "Less than a minute left on " + timer + ", Boss.";
        int mins = Math.round(left / 60f);
        String amount = mins >= 60 ? hours(mins) : mins + (mins == 1 ? " minute" : " minutes");
        return "About " + amount + " left on " + timer + ", Boss.";
    }

    private static String hours(int mins) {
        int h = mins / 60, m = mins % 60;
        return h + (h == 1 ? " hour" : " hours") + (m == 0 ? "" : " " + m + (m == 1 ? " minute" : " minutes"));
    }

    /** "5 minute", "1 hour", "90 second": as said before "timer". */
    static String length(int secs) {
        if (secs % 3600 == 0) return secs / 3600 + " hour";
        if (secs % 60 == 0) return secs / 60 + " minute";
        return secs + " second";
    }
}
