package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Reminders for another day or on repeat: "remind me tomorrow at 9 to call Ravi", "remind me to take medicine
 * every day at 8 am", "remind me on Friday at 5 pm to pay rent", "remind me on 25 December to wish Amma".
 * They are saved as KALKI routines in {@link AutomationStore}, so they survive restarts and show a notification.
 * Reminders for later today ("remind me at 5 pm to call mom", "in 10 minutes", "tonight") are saved there too
 * (see {@link #today} and {@link #todayAt}), so "what are my reminders" and the web page see them.
 *
 * The "when" is kept as a small spec string: "tomorrow 09:00", "in:3 09:00" (in 3 days), "dow:5 17:00" (5 = Friday),
 * "daily 08:00", "weekly:1 10:00" (Mondays), "date:12-25 09:00", and {@link MonthlyReminder}'s "monthly:5 09:00" and "yearly:03-12 09:00". Plain Java, unit-tested.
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
    private static final Pattern ON_DAY = Pattern.compile("\\b(?:on\\s+)?(?:(?:the\\s+)?(?:this|next|coming)\\s+)?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b(?:\\s+(morning|evening|night|afternoon))?");
    private static final Pattern DATE_DM = Pattern.compile("\\b(?:on\\s+)?(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th)?\\s+(?:of\\s+)?" + MONTH + "\\b");
    private static final Pattern DATE_MD = Pattern.compile("\\b(?:on\\s+)?" + MONTH + "\\s+(\\d{1,2})(?:st|nd|rd|th)?\\b");
    private static final Pattern TIME = Pattern.compile("\\b(?:at|by|around)\\s+(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm|a m|p m|in the morning|in the evening|at night|o'? ?clock)?\\b|\\b(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm|a m|p m)\\b");

    /** "submit the form until friday", "by 5 january": that day, and none of these words in the task. */
    private static final Pattern BY_DAY = Pattern.compile("\\b(?:by|until|till)\\s+(?=(?:on\\s+|the\\s+|this\\s+|next\\s+)?(?:tomorrow\\b|tmrw\\b|" + DAY + "\\b|\\d{1,2}(?:st|nd|rd|th)?\\s+(?:of\\s+)?" + MONTH + "\\b|" + MONTH + "\\s+\\d))");
    /** Nobody wakes up at 6 in the evening: "at 6 to wake up" is in the morning. */
    static final Pattern WAKES = Pattern.compile("\\b(?:wake up|get up|wake)\\b");

    /** The message of a reminder said with a time but no task ("remind me at 5 pm"). */
    static final String NO_TASK = "reminder";

    private static final Pattern DATE_TH = Pattern.compile("\\bon\\s+the\\s+(\\d{1,2})(?:st|nd|rd|th)\\b");

    /** {spec, task} for a dated or repeating reminder, or null when it isn't one (today and "in 10 minutes": see {@link #today}). */
    static String[] parse(String t) {
        String[] r = parseWhen(t, false);
        return r == null ? null : new String[]{r[0], r[1]};
    }
    /**
     * {spec, task, bare} like {@link #parse}; with {@code allowEmpty} the task may be "" (a calendar event's title is optional).
     * bare is "1" when an hour was said without AM/PM or a part of the day ("tomorrow at 3"), else "". A bare hour of
     * 1 to 7 is already moved to the afternoon ("tomorrow at 3" is 15:00).
     */
    static String[] parseWhen(String t, boolean allowEmpty) {
        if (t == null || !t.startsWith("remind me")) return null;
        // Times said as words ("at nine", "half past six") become digits first.
        String rest = " " + Spoken.numbers(t.substring("remind me".length()).trim()) + " ";
        rest = BY_DAY.matcher(rest).replaceFirst("");
        String when = null, part = null;
        int dayTh = 0; // "on the 11th": the month is picked once the time is known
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
        else if ((m = DATE_TH.matcher(rest)).find()) { dayTh = Integer.parseInt(m.group(1)); if (dayTh < 1 || dayTh > 31) return null; when = "date:"; rest = cut(rest, m); }
        else if ((m = ON_DAY.matcher(rest)).find()) { when = "dow:" + (index(DAYS, m.group(1)) + 1); part = m.group(2); rest = cut(rest, m); }
        if (when == null) return null;
        int h = 9, mi = 0; // a day without a time: 9 in the morning
        boolean timed = false, bare = false;
        if ((m = TIME.matcher(rest)).find()) {
            String hh = m.group(1) != null ? m.group(1) : m.group(4), mm = m.group(1) != null ? m.group(2) : m.group(5), ap = m.group(1) != null ? m.group(3) : m.group(6);
            h = Integer.parseInt(hh); mi = mm == null ? 0 : Integer.parseInt(mm);
            if (h == 12 && (Midnight.night(part) || Midnight.night(ap))) ap = "am"; // "every night at 12" was noon
            if (ap == null && part != null) ap = part.equals("morning") ? "am" : "pm";
            bare = ap == null || ap.startsWith("o");
            if (ap != null && (ap.startsWith("p") || ap.contains("evening") || ap.contains("night"))) { if (h < 12) h += 12; }
            else if (ap != null && (ap.startsWith("a") || ap.contains("morning")) && h == 12) h = 0;
            // "tomorrow at 5", "on Friday at 3": an hour of 1 to 7 without AM/PM is in the afternoon, as for calendar events.
            if (bare && h >= 1 && h <= 7 && !(h >= 4 && WAKES.matcher(rest).find())) h += 12;
            if (h > 23 || mi > 59) return null;
            timed = true;
            rest = cut(rest, m);
        } else if (part != null) {
            h = part.equals("morning") ? 8 : part.equals("afternoon") ? 14 : part.equals("evening") ? 18 : 21;
        }
        String task = Pattern.replaceFirst(rest.trim(), "^and\\s+", "", "^(?:to|about|that|i (?:have|need) to|i should)\\s+", "", "\\s+(?:please|boss)$", "").trim();
        task = Pattern.replaceFirst(task, "^(?:to|about)\\s+", "").trim();
        if (Pattern.matches("(?:to|about|at|that)", task)) task = ""; // "remind me tomorrow at 5 to": a dangling word is no task
        // "remind me tomorrow at 9 am" with no task: a plain "reminder" at that time (never the day words as the task).
        if (task.isEmpty() && !allowEmpty) { if (!timed) return null; task = NO_TASK; }
        if (!timed && when.equals("tomorrow") && part == null) { h = 9; mi = 0; }
        if (timed && h == 0 && mi == 0 && (dayTh > 0 || when.startsWith("d"))) { String d = Midnight.start(when, dayTh, java.time.LocalDate.now()); if (!d.equals(when)) { when = d; dayTh = 0; } } // "on 31 december at midnight" is New Year
        if (dayTh > 0) { String d = dayOfMonth(dayTh, h, mi, System.currentTimeMillis()); if (d == null) return null; when = "date:" + d; }
        return new String[]{when + String.format(Locale.ROOT, " %02d:%02d", h, mi), task, bare ? "1" : ""};
    }

    /** "12-15" for "on the 15th": this month when the day is still ahead (or today), else next month; null for a day no month has. */
    static String dayOfMonth(int day, long now) { return dayOfMonth(day, -1, 0, now); }

    /**
     * Like {@link #dayOfMonth(int, long)}, but "on the 11th at 9" said on the 11th after 9 is next month's 11th (not next
     * year's). A month without that day ("the 31st" in a 30-day month, "the 29th" in a short February) is skipped.
     * h &lt; 0: no time, so today still counts.
     */
    static String dayOfMonth(int day, int h, int mi, long now) {
        if (day < 1 || day > 31) return null;
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(now);
        boolean todayPassed = day == c.get(Calendar.DAY_OF_MONTH) && h >= 0 && c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE) >= h * 60 + mi;
        if (day < c.get(Calendar.DAY_OF_MONTH) || todayPassed) c.add(Calendar.MONTH, 1);
        for (int i = 0; i < 12; i++, c.add(Calendar.MONTH, 1)) {
            c.set(Calendar.DAY_OF_MONTH, 1);
            if (day <= c.getActualMaximum(Calendar.DAY_OF_MONTH)) return String.format(Locale.ROOT, "%02d-%02d", c.get(Calendar.MONTH) + 1, day);
        }
        return null;
    }

    // ---------- later today: "remind me at 5 pm to call mom", "in 10 minutes", "after an hour", "tonight at 9", "tonight" ----------
    private static final Pattern IN_TIME = Pattern.compile("\\b(?:in|after)\\s+(?:about\\s+)?(\\d{1,4}|a|an|one)\\s*(minutes?|mins?|hours?|hrs?|seconds?|secs?)(?:\\s+from\\s+now)?\\b");
    private static final Pattern HALF_TIME = Pattern.compile("\\b(in|after)\\s+(?:about\\s+)?((?:an|one|1) hour and a half|(?:\\d{1,3}|one|two|three|four|five|six|seven|eight|nine|ten) and a half (?:hours?|hrs?|minutes?|mins?)|\\d{1,3}\\.5 (?:hours?|hrs?|minutes?|mins?)|half (?:an|a) hour)\\b");
    private static final Pattern PART_TODAY = Pattern.compile("\\b(?:tonight|tonite|to night|this evening|this afternoon|this morning|in the evening|in the afternoon|in the morning|at night|in the night)\\b");

    /**
     * {target, task, flag} for a reminder later today, or null. target is "HH:MM" or "+seconds" (from now). flag is
     * "12h" when the hour had no AM/PM ("at 3": {@link #todayAt} picks whichever of 3 AM / 3 PM comes next),
     * "default" when only a part of the day was said ("tonight": 8 PM), else "". "Tonight", "this evening" and "at night"
     * make the hour PM and leave the task ("call ravi tonight at 9" is 21:00, "call ravi").
     */
    static String[] today(String t) {
        if (t == null || !t.startsWith("remind me")) return null;
        String rest = " " + t.substring("remind me".length()).trim() + " ";
        String target = null, flag = "";
        Matcher m = HALF_TIME.matcher(rest);
        // "in an hour and a half" is 90 minutes, never "in an hour" with the task "a half"; with no task it is a plain "reminder".
        boolean half = m.find();
        // "in 2.5 hours" is "2 and a half hours" (150 minutes).
        if (half) rest = rest.substring(0, m.start()) + m.group(1) + " " + Spoken.numbers(m.group(2).replaceFirst("^(\\d{1,3})\\.5 ", "$1 and a half ")) + rest.substring(m.end());
        // "remind me at 5 and 30": 5:30, never a reminder called "30".
        else rest = Pattern.replaceFirst(rest, "\\bat (\\d{1,2}) and ([0-5]\\d)(?=\\s+(?:am|pm|a\\.m\\.|p\\.m\\.|to|about|that)\\b|\\s*$)", "at $1:$2");
        m = IN_TIME.matcher(rest);
        if (m.find()) {
            int n = Pattern.matches("\\d+", m.group(1)) ? Integer.parseInt(m.group(1)) : 1;
            if (n < 1) return null;
            target = "+" + VoiceCommand.seconds(String.valueOf(n), m.group(2));
            rest = cut(rest, m);
        }
        String ap = null;
        int h = -1, mi = 0;
        boolean clock = false;
        if (target == null && (m = TIME.matcher(rest)).find()) {
            clock = true;
            boolean first = m.group(1) != null;
            h = Integer.parseInt(first ? m.group(1) : m.group(4));
            String mm = first ? m.group(2) : m.group(5);
            mi = mm == null ? 0 : Integer.parseInt(mm);
            ap = first ? m.group(3) : m.group(6);
            if (ap != null && ap.startsWith("o")) ap = null; // "at 7 o'clock"
            rest = cut(rest, m);
        }
        String part = null;
        if (target == null && (m = PART_TODAY.matcher(rest)).find()) { part = m.group(); rest = cut(rest, m); }
        if (target == null) {
            if (h < 0 && part == null) return null;
            if (h < 0) { // a part of the day without a time
                h = part.contains("morning") ? 9 : part.contains("afternoon") ? 14 : part.contains("evening") ? 18 : 20;
                flag = "default";
            } else {
                if (h == 12 && (Midnight.night(part) || Midnight.night(ap))) ap = "am"; // "tonight at 12" was noon
                if (ap == null && part != null) ap = part.contains("morning") ? "am" : "pm";
                if (ap != null && (ap.startsWith("p") || ap.contains("evening") || ap.contains("night"))) { if (h < 12) h += 12; }
                else if (ap != null && (ap.startsWith("a") || ap.contains("morning"))) { if (h == 12) h = 0; }
                else if (h >= 1 && h <= 12) flag = "12h";
            }
            if (h > 23 || mi > 59) return null;
            target = String.format(Locale.ROOT, "%02d:%02d", h, mi);
        }
        String task = Pattern.replaceFirst(rest.trim(), "^and\\s+", "", "^(?:to|about|that|i (?:have|need) to|i should)\\s+", "",
                "(?:\\s+(?:please|boss|today))+$", "", "^today\\s+", "").trim();
        task = Pattern.replaceFirst(task, "^(?:to|about)\\s+", "").trim();
        // "remind me at 5 to" / "at 5 pm about": a dangling word after a clock time is no task (a plain "reminder"), never one called "to".
        if (clock && Pattern.matches("(?:to|about|that)", task)) task = "";
        if (Pattern.matches("(?:to|about|at|in|after)", task)) return null;
        if (task.equals("today")) task = ""; // "remind me at 5 pm today": "today" is the when, never the task
        // "remind me at 5 pm" with no task: a plain "reminder" at 17:00 (not a 5 AM one called "pm"). Only for a clock time.
        if (task.isEmpty()) { if (!clock && !half) return null; task = NO_TASK; }
        return new String[]{target, task, flag};
    }

    /**
     * When a reminder for later today goes off: "+600" is now + 10 minutes; "17:00" is today at 5 PM, or tomorrow when that
     * has passed; with flag "12h" the next of the two ("at 3" said at 10 AM is 3 PM, said at 4 PM is 3 AM); with flag
     * "default" an afternoon or evening that has already begun becomes the next full hour ("in the morning" said at
     * 10 AM is tomorrow at 9). Bare hours take "the next one" rather than leaning PM, so "at 6" at 11 PM is 6 AM. -1 when the target is not a time.
     */
    static long todayAt(String target, String flag, long now) {
        if (target == null) return -1;
        if (target.startsWith("+")) { int secs = VoiceCommand.number(target.substring(1)); return secs < 1 ? -1 : now + secs * 1000L; }
        String hm = VoiceCommand.hhmm(target);
        if (hm == null) return -1;
        int h = Integer.parseInt(hm.substring(0, 2)), mi = Integer.parseInt(hm.substring(3));
        long best = clockAt(now, h, mi, 0);
        if ("12h".equals(flag)) {
            long other = clockAt(now, (h + 12) % 24, mi, 0);
            if (best <= now) best = clockAt(now, h, mi, 1);
            if (other <= now) other = clockAt(now, (h + 12) % 24, mi, 1);
            // "12 30 ki lunch" said at 12:40: noon tomorrow, not half past midnight. Only in the evening does a bare 12 mean midnight.
            Calendar c = Calendar.getInstance(); c.setTimeInMillis(now);
            if (h % 12 == 0 && c.get(Calendar.HOUR_OF_DAY) < 18) { long noon = clockAt(now, 12, mi, 0); return noon > now ? noon : clockAt(now, 12, mi, 1); }
            return Math.min(best, other);
        }
        if (best > now) return best;
        if ("default".equals(flag) && h >= 12) { Calendar c = Calendar.getInstance(); c.setTimeInMillis(now); return clockAt(now, c.get(Calendar.HOUR_OF_DAY), 0, 0) + 3_600_000L; }
        return clockAt(now, h, mi, 1);
    }

    private static long clockAt(long now, int h, int mi, int addDays) {
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, h); c.set(Calendar.MINUTE, mi); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        c.add(Calendar.DAY_OF_YEAR, addDays);
        return c.getTimeInMillis();
    }

    /** "in 10 minutes", "at 5 PM", "at 5:30 PM", "tomorrow at 9 AM", "tonight at 8 PM" (flag "default"), for the reply. */
    static String sayToday(String target, String flag, long at, long now) {
        if (target.startsWith("+")) return "in " + length(VoiceCommand.number(target.substring(1)));
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(at);
        int h = c.get(Calendar.HOUR_OF_DAY), mi = c.get(Calendar.MINUTE);
        String time = (h % 12 == 0 ? 12 : h % 12) + (mi == 0 ? "" : String.format(Locale.ROOT, ":%02d", mi)) + (h < 12 ? " AM" : " PM");
        Calendar n = Calendar.getInstance(); n.setTimeInMillis(now);
        boolean sameDay = startOfDay(c) == startOfDay(n);
        if ("default".equals(flag) && sameDay && h >= 17) return "tonight at " + time;
        return (sameDay ? "" : "tomorrow ") + "at " + time;
    }

    /** "10 minutes", "1 hour", "90 seconds". */
    static String length(int secs) {
        return secs % 3600 == 0 ? secs / 3600 + " hour" + (secs == 3600 ? "" : "s") : secs % 60 == 0 ? secs / 60 + " minute" + (secs == 60 ? "" : "s") : secs + " seconds";
    }

    // ---------- deleting: "delete all reminders", "cancel the reminder at 5 pm" ----------
    // No "stop": "stop the reminders" may mean a ringing one, so it never deletes them all (and "delete all" asks first).
    private static final Pattern DELETE_ALL = Pattern.compile("^(?:delete|cancel|remove|clear|erase)\\s+(?:all\\s+(?:of\\s+)?|every\\s+)?(?:my\\s+|the\\s+)?reminders$"
            + "|^(?:delete|cancel|remove|clear|erase)\\s+(?:all|every)\\s+(?:my\\s+|the\\s+)?(?:reminder|reminders)$");
    private static final Pattern DELETE_AT = Pattern.compile("^(?:delete|cancel|remove|stop|turn off|clear)\\s+(?:the\\s+|my\\s+)?reminders?\\s+(?:that(?:'s| is)\\s+)?(?:set\\s+)?(?:at|for)\\s+(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm|a m|p m|in the morning|in the evening|at night|tonight|o'?clock)?(?:\\s+(?:today|tonight))?$");

    /** The time said first: "delete my 6 pm reminder", "subah 8 baje wala reminder hatao". */
    private static final Pattern DELETE_THE = Pattern.compile("^(?:delete|cancel|remove|stop|turn off|clear)\\s+(?:the\\s+|my\\s+)?(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm|a m|p m|o'?clock)?\\s+reminders?$"),
            DELETE_IN = Pattern.compile("^(?:mera |meri |naa |na )?(?:(subah|savere|udayam|poddunna|dopahar|madhyahnam|shaam|sham|saa?yantram|raat|raa?tri) )?(\\d{1,2})(?:[: ](\\d{2}))? ?(am|pm)? ?(?:baje |gantalaku |gantala |ki )?(?:ka |ki |wala |wali )?reminder (?:ko |ni )?(?:hatao|hata do|hata dena|(?:delete|cancel|remove|band|off) (?:karo|kar do|kar dena|chey|cheyi|cheyyi)|teesey|teeseyi|teeseyyi|teesesey)$");

    /**
     * {target, message, flag} for REMINDER_DELETE that is not about words: message "all" for every reminder, or "at:HH:MM"
     * for the one at that time (flag "12h" when the hour had no AM/PM). Null for anything else.
     */
    static String[] deleteWhich(String t) {
        if (t == null) return null;
        if (DELETE_ALL.matcher(t).matches()) return new String[]{"", "all", ""};
        Matcher m = DELETE_AT.matcher(t);
        if (!m.matches() && !(m = DELETE_THE.matcher(t)).matches()) { // "6 baje wala reminder hatao"
            if (!(m = DELETE_IN.matcher(t)).matches()) return null;
            String at = Reword12.when((m.group(1) == null ? "" : m.group(1) + " ") + m.group(2) + (m.group(3) == null ? "" : ":" + m.group(3)));
            return at == null ? null : deleteWhich("delete the reminder " + at + (m.group(4) == null ? "" : " " + m.group(4)));
        }
        String ap = m.group(3) == null || m.group(3).startsWith("o") ? null : m.group(3);
        String c = VoiceCommand.clock(m.group(1), m.group(2), ap);
        if (c == null) return null;
        int h = Integer.parseInt(m.group(1));
        return new String[]{"", "at:" + c, ap == null && h >= 1 && h <= 12 ? "12h" : ""};
    }

    /**
     * The reminder with these words that is to be deleted, or null. which: "newest" for the one set last ("make it 10" after
     * the third "take tablets"), "told:tomorrow at 9:00 AM" for the one read out with that time, else the first that fits.
     */
    static JSONObject toDelete(JSONArray all, String words, String which, long now) {
        JSONObject hit = null;
        String told = which != null && which.startsWith("told:") ? which.substring(5) : null;
        for (int i = 0; all != null && i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o == null || !AutomationStore.isReminder(o) || !matches(o.optString("text"), words)) continue;
            if (told != null && told.equals(when(o.optLong(ClockTimes.INSTEAD, o.optLong("at")), o.optString("repeat"), now))) return o;
            if (hit == null || ThenThat.NEWEST.equals(which) && o.optLong("createdAt") >= hit.optLong("createdAt")) hit = o;
        }
        return hit;
    }

    // ---------- "stop the reminder", "dismiss the reminder", "snooze the reminder": the one that just rang ----------
    private static final Pattern THIS_ONE = Pattern.compile("^(stop|dismiss|silence|mute|turn off|switch off|close|delete|cancel|remove|snooze)"
            + "\\s+(?:the\\s+|my\\s+|this\\s+|that\\s+)?(reminders?)(?:\\s+(?:for\\s+)?(\\d{1,3})\\s*(?:minutes?|mins?))?$");

    /**
     * {target, message, flag} for REMINDER_DELETE about no reminder in particular: message "rang:dismiss" (stop, dismiss),
     * "rang:quiet" ("stop reminders": only the one ringing, nothing is deleted),
     * "rang:delete" (delete, cancel, remove) or "rang:snooze:MINUTES" (the notification's Snooze button length,
     * unless said). Null for anything else. "Delete my reminders" (all of them) is {@link #deleteWhich}'s.
     */
    static String[] thisOne(String t) {
        Matcher m = t == null ? null : THIS_ONE.matcher(t);
        if (m == null || !m.matches()) return null;
        String verb = m.group(1);
        if (verb.equals("snooze")) {
            int mins = m.group(3) == null ? (int) (ReminderReceiver.SNOOZE_MS / 60_000L) : Integer.parseInt(m.group(3));
            return mins >= 1 && mins <= 120 ? new String[]{"", "rang:snooze:" + mins, ""} : null;
        }
        if (m.group(3) != null) return null;
        boolean delete = verb.matches("delete|cancel|remove"), many = m.group(2).equals("reminders");
        if (delete && many) return null; // all of them: deleteWhich asks first
        // "stop reminders": silence the one ringing, never a delete (with none ringing, all are kept).
        return new String[]{"", delete ? "rang:delete" : many ? "rang:quiet" : "rang:dismiss", ""};
    }

    /** A REMINDER_DELETE target that names no reminder: "the", "my", "this", "that", "it", "this one", nothing. */
    static boolean vague(String target) {
        return target == null || target.trim().replaceFirst("\\s*reminders?$", "").matches("(?:the|my|this|that|it|the one|this one|that one)?");
    }

    /** How long after it rang a reminder is still "the reminder" for stop, dismiss and snooze. */
    static final long RANG_MS = 15 * 60_000L;

    /** Index of the newest of these shown reminder notifications if it was posted in the last 15 minutes, else -1. */
    static int justRang(long[] postedAt, long now) {
        int best = -1;
        for (int i = 0; postedAt != null && i < postedAt.length; i++)
            if (postedAt[i] <= now && now - postedAt[i] <= RANG_MS && (best < 0 || postedAt[i] > postedAt[best])) best = i;
        return best;
    }

    /** The reminder's words as its notification shows them, without the " (This was due ...)" late note or " (you're at the shop)". */
    static String shownText(CharSequence shown) {
        return shown == null ? "" : shown.toString().replaceFirst("\\s*\\((?:This was due|you're at|you've left) .*\\)\\s*$", "").trim();
    }

    /**
     * The reminder a vague "delete the reminder" most likely means when none just rang: the one due nearest to now within
     * 15 minutes, else the only one. Null when it isn't clear (the caller asks which). Always asked about by name.
     */
    static JSONObject guess(List<JSONObject> reminders, long now) {
        JSONObject best = null;
        long bestGap = Long.MAX_VALUE;
        for (JSONObject o : reminders) {
            long gap = o == null ? Long.MAX_VALUE : Math.abs(o.optLong("at") - now);
            if (gap <= RANG_MS && gap < bestGap) { best = o; bestGap = gap; }
        }
        return best != null ? best : reminders.size() == 1 ? reminders.get(0) : null;
    }

    /** "Boss, you have 3 reminders: call Ravi, today at 5:00 PM, … Which one should I delete?" (soonest first, up to 5). */
    static String askWhich(List<JSONObject> reminders, long now) {
        List<JSONObject> rs = new ArrayList<>(reminders);
        rs.sort((x, y) -> Long.compare(x.optLong("at"), y.optLong("at")));
        StringBuilder b = new StringBuilder("Boss, you have ").append(rs.size()).append(" reminders: ");
        int n = Math.min(5, rs.size());
        for (int i = 0; i < n; i++)
            b.append(i == 0 ? "" : i == n - 1 && rs.size() <= 5 ? " and " : "; ").append(rs.get(i).optString("text")).append(", ")
                    .append(when(rs.get(i).optLong("at"), rs.get(i).optString("repeat"), now));
        if (rs.size() > 5) b.append("; and ").append(rs.size() - 5).append(" more");
        return b.append(". Which one should I delete?").toString();
    }

    /** True when a reminder that goes off at {@code at} is the one "at:HH:MM" names (either half of the day with flag "12h"). */
    static boolean atTime(long at, String which, String flag) {
        String hm = which == null || !which.startsWith("at:") ? null : VoiceCommand.hhmm(which.substring(3));
        if (hm == null) return false;
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(at);
        int h = Integer.parseInt(hm.substring(0, 2)), mi = Integer.parseInt(hm.substring(3));
        if (c.get(Calendar.MINUTE) != mi) return false;
        return "12h".equals(flag) ? c.get(Calendar.HOUR_OF_DAY) % 12 == h % 12 : c.get(Calendar.HOUR_OF_DAY) == h;
    }

    static final long DAY_MS = 86_400_000L;

    /**
     * The reminders "delete the reminder at 5 pm" means: those due in the next 24 hours at that time. For a bare hour
     * ("at 5") the next 5 o'clock (AM or PM, as {@link #todayAt} picks it) wins; the other half of the day counts only
     * when nothing is due at the next one. More than one hit means the caller asks which.
     */
    static List<JSONObject> atTimeSoon(List<JSONObject> reminders, String which, String flag, long now) {
        List<JSONObject> hits = new ArrayList<>(), next = new ArrayList<>();
        String hm = which == null || !which.startsWith("at:") ? null : VoiceCommand.hhmm(which.substring(3));
        if (hm == null) return hits;
        long first = todayAt(hm, flag, now);
        Calendar f = Calendar.getInstance(); f.setTimeInMillis(first);
        for (JSONObject o : reminders) {
            long at = o == null ? 0 : o.optLong("at");
            if (at <= now || at > now + DAY_MS || !atTime(at, which, flag)) continue;
            hits.add(o);
            Calendar c = Calendar.getInstance(); c.setTimeInMillis(at);
            if (c.get(Calendar.HOUR_OF_DAY) == f.get(Calendar.HOUR_OF_DAY)) next.add(o);
        }
        return next.isEmpty() ? hits : next;
    }

    /** As {@link #atTimeSoon}, or when none rings within a day at that time, those that ring then on a later day ("my 5 pm reminder" is on Saturday). */
    static List<JSONObject> atTimeAnyDay(List<JSONObject> reminders, String which, String flag, long now) {
        List<JSONObject> hits = atTimeSoon(reminders, which, flag, now);
        if (hits.isEmpty() && which != null && which.startsWith("at:")) for (JSONObject o : reminders) if (o != null && o.optLong("at") > now && atTime(o.optLong("at"), which, flag)) hits.add(o);
        return hits;
    }

    /** True for a reminder that comes back (daily or weekly): deleting it by its time alone needs a yes. */
    static boolean repeating(JSONObject o) { return o != null && !"none".equals(o.optString("repeat", "none")); }

    /** The reminder whose words were said ("call ravi") among {@code hits}, or null when none or several fit, or the answer was "cancel". */
    static JSONObject pick(List<JSONObject> hits, List<String> said) {
        String g = pickedBy(hits, said);
        if (g == null) return null;
        for (JSONObject o : hits) if (matches(o.optString("text"), g)) return o;
        return null;
    }

    // An answer to "which one should I delete?" that deletes nothing, even when a reminder has the word ("stop by the shop").
    private static final Pattern KEEP = Pattern.compile("^(?:no|nope|none|nothing|cancel|cancel it|keep|keep (?:it|them|all|them all|both)|stop|never ?mind|forget it|leave it|leave them|none of them|neither)$");

    /** True when any heard version of the answer is "cancel", "keep them", "none", "no", "never mind", "stop". */
    static boolean keepAnswer(List<String> said) {
        if (said != null) for (String g : said) if (g != null && KEEP.matcher(g.toLowerCase(Locale.ROOT).replaceAll("[^a-z ]", " ").trim().replaceAll("\\s+", " ")).matches()) return true;
        return false;
    }

    /** The heard version of the answer that names exactly one of {@code hits}, or null (none, several, or a keep answer). */
    static String pickedBy(List<JSONObject> hits, List<String> said) {
        if (said == null || keepAnswer(said)) return null;
        for (String g : said) {
            if (g == null || !hasWords(g)) continue;
            int n = 0;
            for (JSONObject o : hits) if (matches(o.optString("text"), g)) n++;
            if (n == 1) return g;
        }
        return null;
    }

    /** True when the answer named the reminder by a single word ("milk"): Jarvis names it and asks before deleting. */
    static boolean oneWord(String said) {
        int n = 0;
        if (said != null) for (String w : said.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").trim().split("\\s+"))
            if (w.length() >= 3 && !w.matches("(?:the|my|about|for|reminder|reminders|one|that|this)")) n++;
        return n <= 1;
    }

    /** Minutes under which a reminder rings as a Clock timer when exact alarms are not allowed (a KALKI alarm may come late). */
    static final long CLOCK_TIMER_MS = 30 * 60_000L;

    /** True when a reminder for {@code at} should be a Clock timer: soon, and Android may delay an inexact KALKI alarm. */
    static boolean useClockTimer(long at, long now, boolean exactAllowed) { return !exactAllowed && at > now && at - now < CLOCK_TIMER_MS; }

    private static String cut(String s, Matcher m) { return Pattern.replaceAll(s.substring(0, m.start()) + " " + s.substring(m.end()), "\\s+", " "); }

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
        if (MoreRepeats.is(p[0])) return new long[]{MoreRepeats.next(p[0], p[1], now, java.util.TimeZone.getDefault()), 3};
        if (MonthlyReminder.is(p[0])) return new long[]{MonthlyReminder.next(p[0], p[1], now, java.util.TimeZone.getDefault()), 3};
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

    /** Words for the same thing in English, Hindi and Telugu: "dawai wala reminder hatao" finds "take medicine". */
    private static final String[] SAME = {"medicine|medicines|tablet|tablets|pill|pills|dawai|dawaai|davai|dawa|dawaiyan|mandulu|mandu|mandhulu|mandula|goli|goliyan", "water|paani|pani|neellu|nillu|neelu|neella", "milk|doodh|dudh|paalu|palu|paala", "rent|kiraya|kiraaya|adde|addhe|addhi",
            "electricity|current|bijli|karentu", "gym|workout|exercise|kasrat|vyayamam", "walk|walking|nadaka", "vegetables|sabzi|sabji|kooragayalu|kooralu", "birthday|janamdin|puttinaroju|puttina", "sleep|sona|nidra|padukovali", "study|padhai|padhna|chaduvu|chaduvukovali", "wash|dhona|kadagali", "pay|bharna|kattali", "call|phone", "exam|exams|test|pariksha|pareeksha"};

    private static String latin(String s) { return (TeluguScript.has(s) ? TeluguScript.latin(s) : HindiScript.latin(s)).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " "); }

    /** True when every word of the request (3+ letters) is in the reminder text: "medicine" finds "take medicine", and "dawai lena". */
    static boolean matches(String text, String request) {
        String t = " " + latin(text) + " ";
        boolean any = false;
        for (String w : latin(request).trim().split("\\s+")) {
            if (w.length() < 3 || w.matches("(?:the|my|about|for|reminder|reminders)")) continue;
            any = true;
            if (!t.contains(" " + w) && !other(t, w)) return false;
        }
        return any;
    }

    private static boolean other(String t, String w) {
        for (String group : SAME) if (Pattern.of(group).matcher(w).matches()) for (String x : group.split("\\|")) if (t.contains(" " + x + " ")) return true;
        return false;
    }

    /** What a reminder with this spec is saved with as "repeat": "none", "daily", "weekly", "monthly:5", "yearly:03-12". */
    static String repeatOf(String spec) {
        String w = spec.substring(0, spec.indexOf(' '));
        return MonthlyReminder.is(w) || MoreRepeats.is(w) || w.equals("daily") ? w : w.startsWith("weekly:") ? "weekly" : "none";
    }

    static String repeatName(long r) { return r == 1 ? "daily" : r == 2 ? "weekly" : "none"; }

    /** "tomorrow at 9:00 AM", "every day at 8:00 AM", "every Monday at 10:00 AM", "on Friday at 5:00 PM", "on 25 December at 9:00 AM". */
    static String describe(String spec) { return describe(spec, System.currentTimeMillis()); }

    static String describe(String spec, long now) {
        String[] p = spec.split(" ");
        String[] hm = p[1].split(":");
        String at = "at " + DailyBriefing.spokenTime(Integer.parseInt(hm[0]), Integer.parseInt(hm[1]));
        String w = p[0];
        if (MoreRepeats.is(w)) return MoreRepeats.name(w) + " " + at + (MoreRepeats.counted(w) ? ", first " + when(next(spec, now)[0], "none", now).replaceFirst(" at .*", "") : "");
        if (MonthlyReminder.is(w)) return MonthlyReminder.name(w) + " " + at;
        if (w.equals("tomorrow")) return "tomorrow " + at;
        if (w.startsWith("in:")) { int n = Integer.parseInt(w.substring(3)); return (n % 7 == 0 ? "in " + n / 7 + (n == 7 ? " week " : " weeks ") : "in " + n + " days ") + at; }
        if (w.equals("daily")) return "every day " + at;
        if (w.startsWith("weekly:")) return "every " + cap(DAYS[Integer.parseInt(w.substring(7)) - 1]) + " " + at;
        if (w.startsWith("dow:")) return "on " + cap(DAYS[Integer.parseInt(w.substring(4)) - 1]) + " " + at;
        String[] md = w.substring(5).split("-");
        return "on " + Integer.parseInt(md[1]) + " " + cap(MONTHS[Integer.parseInt(md[0]) - 1]) + year(next(spec, now)[0], now) + " " + at;
    }

    /** " 2027" for a time that is not close, or "": "on 28 December" said on the 30th is in a year. */
    private static String year(long at, long now) {
        if (at - now < 300 * DAY_MS) return "";
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(at);
        return " " + c.get(Calendar.YEAR);
    }

    /** When a saved reminder fires next, for reading reminders out: "today at 8:00 AM", "Friday at 5:00 PM". */
    static String when(long at, String repeat, long now) {
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(at);
        Calendar n = Calendar.getInstance(); n.setTimeInMillis(now);
        String time = "at " + DailyBriefing.spokenTime(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
        if (Intervals.minutes(repeat) > 0) return Intervals.name(Intervals.minutes(repeat)) + ", next " + when(at, "none", now);
        if (MoreRepeats.is(repeat)) return MoreRepeats.name(repeat) + " " + time + (MoreRepeats.counted(repeat) ? ", next " + when(at, "none", now).replaceFirst(" at .*", "") : "");
        if (MonthlyReminder.is(repeat)) return MonthlyReminder.name(repeat) + " " + time;
        if ("daily".equals(repeat)) return "every day " + time;
        String day = DAYS[(c.get(Calendar.DAY_OF_WEEK) + 5) % 7];
        if ("weekly".equals(repeat)) return "every " + cap(day) + " " + time;
        long days = (startOfDay(c) - startOfDay(n)) / 86_400_000L;
        if (days == 0) return "today " + time;
        if (days == 1) return "tomorrow " + time;
        if (days < 7) return cap(day) + " " + time;
        return "on " + c.get(Calendar.DAY_OF_MONTH) + " " + cap(MONTHS[c.get(Calendar.MONTH)]) + year(at, now) + " " + time;
    }

    private static long startOfDay(Calendar x) {
        Calendar c = (Calendar) x.clone();
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static String cap(String w) { return Character.toUpperCase(w.charAt(0)) + w.substring(1); }

    private static final Pattern DOING = Pattern.compile("(?:not )?(?:call|ring|phone|message|text|email|mail|whatsapp|pay|go|buy|take|drink|eat|send|book|check|submit|renew|meet|sleep|water|wash|clean|charge|recharge|do|get|pick|drop|return|give|ask|tell|visit|attend|study|read|write|finish|complete|"
            + "start|stop|turn|switch|bring|collect|order|cook|make|leave|wake|exercise|walk|run|pray|feed|update|post|transfer|cancel|apply|sign|fill|file|join|prepare|practi[cs]e|remove|put|keep|move|change|fix|repair|wish|congratulate|thank|remind|watch|listen|play|learn|work|pack|print|download|upload|"
            + "install|reply|respond|follow|schedule|plan|register|vote|invest|withdraw|deposit|lock|unlock|open|close|iron|shave|bathe|brush|stretch|meditate|rest|breathe|be|have|say|talk|speak|discuss|look|see|find|search|select|choose|confirm|verify|review|test|try|use|wear|carry|hold|hand|heat|boil|wait|set|add|"
            + "come|catch|drive|ride|travel|reach|stay|sit|stand|stretch|lie|save|share|show|refill|replace|empty|throw|lend|borrow|claim|book|reserve|clear|shop|cut|trim|vacuum|sweep|mop|dust|fold|dry|hang|measure|weigh|note|record|log|track|count|sell|hire|teach|help|serve|soak|grind|knead|marinate|bake|fry)\\b.*");
    private static final Pattern VERB_THE = Pattern.compile("[a-z]+ (?:the|my|a|an|some|up|out|off|it|them|him|her) .+|[a-z]+ (?:up|out|off|it)");

    private static final Pattern NOUN = Pattern.compile("(?:water|phone|test|work|exercise|run|walk|play|plan|file|post|order|watch|review|record|note|book|call|email|mail|message|text) (?:bill|club|fair|results?|report|meeting|class|session|exam|recharge|day|party|shift|training|date|time|review|with .+|from .+|delivery|service)");
    /** "to pay rent", but "about the meeting", "about dentist", "about loan emi kattali": how a reminder is named in a sentence. */
    static String about(String text) {
        String t = text.trim().toLowerCase(java.util.Locale.ROOT);
        boolean noun = t.matches("(?:the|my|a|an|our|your|his|her) .*") || NOUN.matcher(t).matches();
        return (!noun && (DOING.matcher(t).matches() && !t.matches(".*\\b(?:kattali|cheyyali|cheyali|vellali|konali|undi|hai|karna|karni|jana|jaana|dena|deni|lena|leni)$") || VERB_THE.matcher(t).matches() && !t.matches("[a-z]+ali .*")) ? "to " : "about ") + text;
    }
}
