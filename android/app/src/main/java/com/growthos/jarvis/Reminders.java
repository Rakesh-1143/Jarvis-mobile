package com.growthos.jarvis;

import java.util.Calendar;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reminders for another day or on repeat: "remind me tomorrow at 9 to call Ravi", "remind me to take medicine
 * every day at 8 am", "remind me on Friday at 5 pm to pay rent", "remind me on 25 December to wish Amma".
 * They are saved as KALKI routines in {@link AutomationStore}, so they survive restarts and show a notification.
 * ("Remind me to … at 5 pm" for today, and "in 10 minutes", still use the Clock app as before.)
 *
 * The "when" is kept as a small spec string: "tomorrow 09:00", "in:3 09:00" (in 3 days), "dow:5 17:00" (5 = Friday),
 * "daily 08:00", "weekly:1 10:00" (Mondays), "date:12-25 09:00". Plain Java, unit-tested.
 */
final class Reminders {
    private Reminders() { }

    static final String[] DAYS = {"monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"};
    private static final String[] MONTHS = {"january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december"};
    private static final String DAY = "(monday|tuesday|wednesday|thursday|friday|saturday|sunday)s?";
    private static final String MONTH = "(january|february|march|april|may|june|july|august|september|october|november|december|jan|feb|mar|apr|jun|jul|aug|sep|sept|oct|nov|dec)";
    private static final Pattern DAILY = Pattern.compile("\\b(?:every ?day|daily|each day|every (morning|evening|night|afternoon))\\b");
    /** "every Monday", "each Friday", "on Mondays" repeat; "on Monday" alone is just the next Monday. */
    private static final Pattern WEEKLY = Pattern.compile("\\b(?:every|each)\\s+(monday|tuesday|wednesday|thursday|friday|saturday|sunday)s?\\b|\\bon\\s+(monday|tuesday|wednesday|thursday|friday|saturday|sunday)s\\b");
    /** "in 3 days", "in a week", "in 2 weeks", "day after tomorrow" (number words are digits by now). */
    private static final Pattern IN_DAYS = Pattern.compile("\\b(?:in|after)\\s+(\\d{1,3}|a|an|one)\\s+(days?|weeks?)(?:\\s+(?:from\\s+)?(?:now|today))?\\b|\\b(?:the\\s+)?day\\s+after\\s+(?:tomorrow|tmrw)\\b");
    private static final Pattern TOMORROW = Pattern.compile("\\b(?:tomorrow|tmrw|tommorow|repu)\\b(?:\\s+(morning|evening|night|afternoon))?");
    private static final Pattern ON_DAY = Pattern.compile("\\b(?:on\\s+|this\\s+|next\\s+|coming\\s+)?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b(?:\\s+(morning|evening|night|afternoon))?");
    private static final Pattern DATE_DM = Pattern.compile("\\b(?:on\\s+)?(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th)?\\s+(?:of\\s+)?" + MONTH + "\\b");
    private static final Pattern DATE_MD = Pattern.compile("\\b(?:on\\s+)?" + MONTH + "\\s+(\\d{1,2})(?:st|nd|rd|th)?\\b");
    private static final Pattern TIME = Pattern.compile("\\b(?:at|by|around)\\s+(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm|a m|p m|in the morning|in the evening|at night|o'?clock)?\\b|\\b(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm|a m|p m)\\b");

    /** {spec, task} for a dated or repeating reminder, or null when it isn't one (today and "in 10 minutes" stay as they are). */
    static String[] parse(String t) {
        if (t == null || !t.startsWith("remind me")) return null;
        // Times said as words ("at nine", "half past six") become digits first.
        String rest = " " + Spoken.numbers(t.substring("remind me".length()).trim()) + " ";
        String when = null, part = null;
        Matcher m;
        if ((m = DAILY.matcher(rest)).find()) { when = "daily"; part = m.group(1); rest = cut(rest, m); }
        else if ((m = WEEKLY.matcher(rest)).find()) { String d = m.group(1) != null ? m.group(1) : m.group(2); when = "weekly:" + (index(DAYS, d) + 1); rest = cut(rest, m); }
        else if ((m = IN_DAYS.matcher(rest)).find()) {
            int n = m.group(1) == null ? 2 : m.group(1).matches("\\d+") ? Integer.parseInt(m.group(1)) : 1;
            if (m.group(2) != null && m.group(2).startsWith("week")) n *= 7;
            if (n < 1 || n > 366) return null;
            when = n == 1 ? "tomorrow" : "in:" + n; rest = cut(rest, m);
        }
        else if ((m = TOMORROW.matcher(rest)).find()) { when = "tomorrow"; part = m.group(1); rest = cut(rest, m); }
        else if ((m = DATE_DM.matcher(rest)).find()) { String d = date(m.group(2), m.group(1)); if (d == null) return null; when = "date:" + d; rest = cut(rest, m); }
        else if ((m = DATE_MD.matcher(rest)).find()) { String d = date(m.group(1), m.group(2)); if (d == null) return null; when = "date:" + d; rest = cut(rest, m); }
        else if ((m = ON_DAY.matcher(rest)).find()) { when = "dow:" + (index(DAYS, m.group(1)) + 1); part = m.group(2); rest = cut(rest, m); }
        if (when == null) return null;
        int h = 9, mi = 0; // a day without a time: 9 in the morning
        boolean timed = false;
        if ((m = TIME.matcher(rest)).find()) {
            String hh = m.group(1) != null ? m.group(1) : m.group(4), mm = m.group(1) != null ? m.group(2) : m.group(5), ap = m.group(1) != null ? m.group(3) : m.group(6);
            h = Integer.parseInt(hh); mi = mm == null ? 0 : Integer.parseInt(mm);
            if (ap == null && part != null) ap = part.equals("morning") ? "am" : "pm";
            if (ap != null && (ap.startsWith("p") || ap.contains("evening") || ap.contains("night"))) { if (h < 12) h += 12; }
            else if (ap != null && (ap.startsWith("a") || ap.contains("morning")) && h == 12) h = 0;
            if (h > 23 || mi > 59) return null;
            timed = true;
            rest = cut(rest, m);
        } else if (part != null) {
            h = part.equals("morning") ? 8 : part.equals("afternoon") ? 14 : part.equals("evening") ? 18 : 21;
        }
        String task = rest.trim().replaceFirst("^(?:to|about|that|i (?:have|need) to|i should)\\s+", "").replaceFirst("\\s+(?:please|boss)$", "").trim();
        task = task.replaceFirst("^(?:to|about)\\s+", "").trim();
        if (task.isEmpty() || task.matches("(?:to|about|at)")) return null;
        if (!timed && when.equals("tomorrow") && part == null) { h = 9; mi = 0; }
        return new String[]{when + String.format(Locale.ROOT, " %02d:%02d", h, mi), task};
    }

    private static String cut(String s, Matcher m) { return (s.substring(0, m.start()) + " " + s.substring(m.end())).replaceAll("\\s+", " "); }

    private static int index(String[] words, String w) {
        for (int i = 0; i < words.length; i++) if (words[i].startsWith(w) || w.startsWith(words[i])) return i;
        return -1;
    }

    /** "12-25" from month word and day, or null. */
    private static String date(String month, String day) {
        int mo = index(MONTHS, month.equals("sept") ? "sep" : month) + 1, d = Integer.parseInt(day);
        if (mo <= 0 || d < 1 || d > daysIn(mo)) return null; // "31 April" or "30 February" is a mistake: don't guess
        return String.format(Locale.ROOT, "%02d-%02d", mo, d);
    }

    /** The most days a month can have (29 for February: a 29 February reminder waits for a leap year). */
    private static int daysIn(int month) { return month == 2 ? 29 : (month == 4 || month == 6 || month == 9 || month == 11) ? 30 : 31; }

    /** {time in millis, repeat ("none", "daily", "weekly")} for a spec, the first time after now. */
    static long[] next(String spec, long now) {
        String[] p = spec.split(" ");
        String[] hm = p[1].split(":");
        int h = Integer.parseInt(hm[0]), mi = Integer.parseInt(hm[1]);
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, h); c.set(Calendar.MINUTE, mi); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        String w = p[0];
        long repeat = 0; // 0 none, 1 daily, 2 weekly
        if (w.equals("tomorrow")) c.add(Calendar.DAY_OF_YEAR, 1);
        else if (w.startsWith("in:")) c.add(Calendar.DAY_OF_YEAR, Integer.parseInt(w.substring(3)));
        else if (w.equals("daily")) { repeat = 1; if (c.getTimeInMillis() <= now) c.add(Calendar.DAY_OF_YEAR, 1); }
        else if (w.startsWith("dow:") || w.startsWith("weekly:")) {
            int want = Integer.parseInt(w.substring(w.indexOf(':') + 1)); // 1 = Monday
            int today = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1;
            int add = (want - today + 7) % 7;
            c.add(Calendar.DAY_OF_YEAR, add);
            if (c.getTimeInMillis() <= now) c.add(Calendar.DAY_OF_YEAR, 7);
            if (w.startsWith("weekly:")) repeat = 2;
        } else if (w.startsWith("date:")) {
            String[] md = w.substring(5).split("-");
            int month = Integer.parseInt(md[0]) - 1, day = Integer.parseInt(md[1]);
            // The first year (from this one) where the date exists and is still ahead. Without this, 29 February in a
            // non-leap year silently became 1 March.
            int year = c.get(Calendar.YEAR);
            for (int y = 0; y < 8; y++) {
                c.set(Calendar.YEAR, year + y); c.set(Calendar.DAY_OF_MONTH, 1); c.set(Calendar.MONTH, month);
                if (day > c.getActualMaximum(Calendar.DAY_OF_MONTH)) continue;
                c.set(Calendar.DAY_OF_MONTH, day);
                if (c.getTimeInMillis() > now) break;
            }
        }
        return new long[]{c.getTimeInMillis(), repeat};
    }

    /** True when the request has a word {@link #matches} counts (3+ letters, not "the", "my"…). */
    static boolean hasWords(String request) {
        for (String w : request.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").trim().split("\\s+"))
            if (w.length() >= 3 && !w.matches("(?:the|my|about|for|reminder|reminders)")) return true;
        return false;
    }

    /** True when every word of the request (3+ letters) is in the reminder text: "medicine" finds "take medicine". */
    static boolean matches(String text, String request) {
        String t = " " + text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ") + " ";
        boolean any = false;
        for (String w : request.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").trim().split("\\s+")) {
            if (w.length() < 3 || w.matches("(?:the|my|about|for|reminder|reminders)")) continue;
            any = true;
            if (!t.contains(" " + w)) return false;
        }
        return any;
    }

    static String repeatName(long r) { return r == 1 ? "daily" : r == 2 ? "weekly" : "none"; }

    /** "tomorrow at 9:00 AM", "every day at 8:00 AM", "every Monday at 10:00 AM", "on Friday at 5:00 PM", "on 25 December at 9:00 AM". */
    static String describe(String spec) {
        String[] p = spec.split(" ");
        String[] hm = p[1].split(":");
        String at = "at " + DailyBriefing.spokenTime(Integer.parseInt(hm[0]), Integer.parseInt(hm[1]));
        String w = p[0];
        if (w.equals("tomorrow")) return "tomorrow " + at;
        if (w.startsWith("in:")) { int n = Integer.parseInt(w.substring(3)); return (n % 7 == 0 ? "in " + n / 7 + (n == 7 ? " week " : " weeks ") : "in " + n + " days ") + at; }
        if (w.equals("daily")) return "every day " + at;
        if (w.startsWith("weekly:")) return "every " + cap(DAYS[Integer.parseInt(w.substring(7)) - 1]) + " " + at;
        if (w.startsWith("dow:")) return "on " + cap(DAYS[Integer.parseInt(w.substring(4)) - 1]) + " " + at;
        String[] md = w.substring(5).split("-");
        return "on " + Integer.parseInt(md[1]) + " " + cap(MONTHS[Integer.parseInt(md[0]) - 1]) + " " + at;
    }

    /** When a saved reminder fires next, for reading reminders out: "today at 8:00 AM", "Friday at 5:00 PM". */
    static String when(long at, String repeat, long now) {
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(at);
        Calendar n = Calendar.getInstance(); n.setTimeInMillis(now);
        String time = "at " + DailyBriefing.spokenTime(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
        if ("daily".equals(repeat)) return "every day " + time;
        String day = DAYS[(c.get(Calendar.DAY_OF_WEEK) + 5) % 7];
        if ("weekly".equals(repeat)) return "every " + cap(day) + " " + time;
        long days = (startOfDay(c) - startOfDay(n)) / 86_400_000L;
        if (days == 0) return "today " + time;
        if (days == 1) return "tomorrow " + time;
        if (days < 7) return cap(day) + " " + time;
        return "on " + c.get(Calendar.DAY_OF_MONTH) + " " + cap(MONTHS[c.get(Calendar.MONTH)]) + " " + time;
    }

    private static long startOfDay(Calendar x) {
        Calendar c = (Calendar) x.clone();
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static String cap(String w) { return Character.toUpperCase(w.charAt(0)) + w.substring(1); }
}
