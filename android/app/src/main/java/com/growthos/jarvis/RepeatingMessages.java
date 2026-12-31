package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.json.JSONObject;

/**
 * Repeating scheduled WhatsApp messages: "every day at 9 send good morning to Amma", "send good morning to Amma every
 * day at 9 am", "every Monday at 10 send the report reminder to Ravi", "every weekday at 8 message Ravi saying leaving
 * now", "prati roju 9 ki amma ki good morning ani message pampu". Plain Java, unit-tested; {@link ScheduledSender}
 * sends each one like a one-time message (same contact check, read-back, yes, 10-second Cancel countdown).
 *
 * The repeat is kept as a spec in the saved message's "every" field:
 *   "daily 09:00"      every day at 9 AM
 *   "weekly:1 10:00"   every Monday at 10 AM (1 = Monday … 7 = Sunday, as in {@link Reminders})
 *   "weekdays 08:00"   Monday to Friday at 8 AM
 *   "weekends 10:00"   Saturday and Sunday at 10 AM
 * with " from:2027-01-04" and " last:2027-01-08" behind it when the owner said a first or last day ({@link RepeatSpan}).
 * Each saved occurrence is one alarm. When it fires, the next occurrence is saved straight away (see {@link #following}),
 * so a send that fails, is cancelled from the countdown or is missed while the phone was off never ends the series.
 */
final class RepeatingMessages {
    private RepeatingMessages() { }

    // "every day", "daily", "every morning", "prati roju" / "every monday", "on mondays" / "every weekday", "monday to friday".
    private static final String DAILY = "(?:every\\s*day|everyday|daily|each\\s+day|prati\\s+roju|prathi\\s+roju|prathi\\s+rooju|prati\\s+rooju"
            + "|every\\s+(morning|afternoon|evening|night)|each\\s+(morning|afternoon|evening|night))";
    private static final String WDAY = "(monday|tuesday|wednesday|thursday|friday|saturday|sunday)";
    private static final String WEEKLY = "(?:(?:every|each)\\s+" + WDAY + "s?|on\\s+" + WDAY + "s)";
    private static final String WEEKDAYS = "(?:(?:every|each|on)\\s+weekdays?|weekdays|monday\\s+(?:to|through|till)\\s+friday|every\\s+working\\s+day|on\\s+working\\s+days)";
    private static final String WEEKENDS = "(?:(?:every|each|on)\\s+weekends?|weekends|every\\s+saturday\\s+and\\s+sunday)";
    private static final String EVERY = "(?:" + WEEKDAYS + "|" + WEEKENDS + "|" + DAILY + "|" + WEEKLY + ")";
    private static final String PART = "(?:\\s+(?:in\\s+the\\s+)?(morning|afternoon|evening|night))?";
    /** "at 9", "at 9:30 pm", "around 7 in the morning", Telugu "9 ki", "9 gantalaki". */
    private static final String CLOCK = "(?:(?:at|by|around)\\s+(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm|a m|p m|o'?clock|in the morning|in the afternoon|in the evening|at night)?"
            + "|(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm)?\\s*(?:gantalaki|gantalaku|gantaki|ki|ku))";
    /** The whole "when": "every day at 9", "at 9 every day", "every monday morning at 10". */
    private static final String WHEN = "(?:" + EVERY + PART + "(?:\\s+" + CLOCK + ")?|" + CLOCK + "\\s+" + EVERY + PART + ")";
    private static final Pattern LEAD = Pattern.compile("^" + WHEN + "(?=\\s)");
    private static final Pattern TRAIL = Pattern.compile("\\s" + WHEN + "$");
    private static final Pattern MIDDLE = Pattern.compile("\\s" + WHEN + "(?=\\s+(?:by\\s+)?(?:saying|telling|that)\\s)");
    private static final Pattern WHEN_P = Pattern.compile("^" + WHEN + "$");
    private static final Pattern EVERY_P = Pattern.compile("\\b" + EVERY + "\\b");
    private static final Pattern CLOCK_P = Pattern.compile("^" + CLOCK + "$");
    private static final Pattern GLUE = Pattern.compile("^(?:,|and|then|and then|please|jarvis|kalki)\\s+");
    private static final Pattern SCHEDULE = Pattern.compile("^(?:schedule|plan|set|queue)\\s+(?:a\\s+|an\\s+)?(?:daily\\s+|weekly\\s+|repeating\\s+)?(?:whatsapp\\s+|whats app\\s+)?(message|msg|text)\\b(.*)$");

    /** True for a spec made here ("daily 09:00"), false for a one-time spec ("in 600", "today 17:00"). */
    static boolean isRepeat(String spec) { return spec != null && Pattern.matches("(?:daily|weekly:[1-7]|weekdays|weekends) \\d{2}:\\d{2}(?: from:\\S+)?(?: last:\\S+)?", spec); }

    /** True when the saved message repeats. */
    static boolean repeats(JSONObject r) { return r != null && isRepeat(r.optString("every", "")); }

    /** True when the sentence says "every day", "every Monday", "daily"… anywhere (used to keep one-time parsing away). */
    static boolean mentionsRepeat(String t) { return t != null && EVERY_P.matcher(t).find(); }

    /**
     * A repeating WhatsApp message: {spec, who, words}, or null. Like one-time messages, the repeat must not be part of
     * the words: "send a message to Ravi saying I'll call you every day" is a normal message, sent now.
     */
    static String[] parse(String t) {
        if (t == null || t.isEmpty() || !mentionsRepeat(ScheduledMessages.digits(t))) return null;
        boolean explicit = false;
        Matcher sm = SCHEDULE.matcher(t);
        if (sm.matches()) { t = ("send " + sm.group(1) + " " + sm.group(2)).replaceAll("\\s+", " ").trim(); explicit = true; }
        String s = ScheduledMessages.digits(t);
        String phrase = null, rest = null;
        boolean leading = false;
        Matcher m = LEAD.matcher(s);
        if (m.find()) {
            phrase = m.group().trim(); rest = s.substring(m.end()).trim(); leading = true;
            String before;
            do { before = rest; rest = GLUE.matcher(rest).replaceFirst(""); } while (!rest.equals(before));
        } else {
            for (Pattern p : new Pattern[]{MIDDLE, TRAIL}) {
                m = p.matcher(s);
                if (!m.find()) continue;
                phrase = m.group().trim();
                rest = Pattern.replaceAll(s.substring(0, m.start()) + " " + s.substring(m.end()), "\\s+", " ").trim();
                break;
            }
        }
        if (phrase == null || rest.isEmpty()) return null;
        String spec = spec(phrase);
        // "every day send good morning to amma at 9": the time on its own at the other end.
        if (spec != null && !hasClock(phrase)) {
            Matcher tm = Pattern.compile("\\s(" + CLOCK + ")$").matcher(rest);
            if (leading && tm.find() && spec(phrase + " " + tm.group(1)) != null) {
                String cut = rest.substring(0, tm.start()).trim();
                VoiceCommand withTime = VoiceCommand.parseNow(rest);
                // Not when the time belongs to the words: "every day message ravi saying meet me at 9".
                boolean inWords = withTime.type == VoiceCommand.Type.SEND_MESSAGE && withTime.message.contains(tm.group(1));
                if (!inWords) { spec = spec(phrase + " " + tm.group(1)); rest = cut; }
            }
        }
        if (spec == null) return null;
        VoiceCommand inner = VoiceCommand.parseNow(rest);
        if (inner.type != VoiceCommand.Type.SEND_MESSAGE || inner.target.isEmpty()) return null;
        if (!leading && !explicit) {
            VoiceCommand whole = VoiceCommand.parseNow(s);
            String words = whole.type == VoiceCommand.Type.SEND_MESSAGE ? whole.message : "";
            if (!words.isEmpty() && words.contains(phrase)) return null; // the repeat is part of the words
        }
        // A time left in the name ("ravi at 10" from "every day at 9 pm send hi to ravi at 10"): not a repeat, so it's asked.
        if (Pattern.matches(".*\\b(?:every|daily|weekdays?|weekends?|\\d+\\s*(?:am|pm)|at\\s+\\d+)\\b.*", inner.target)) return null;
        return new String[]{spec, inner.target, inner.message};
    }

    private static boolean hasClock(String phrase) { return Pattern.matches(".*\\d.*", phrase); }

    /** The spec for a repeat phrase ("every day at 9" → "daily 09:00"), or null. */
    static String spec(String phrase) {
        Matcher m = WHEN_P.matcher(phrase.trim());
        if (!m.matches()) return null;
        String p = phrase.trim();
        String kind;
        Matcher w = Pattern.compile("\\b" + WEEKDAYS + "\\b").matcher(p);
        Matcher we = Pattern.compile("\\b" + WEEKENDS + "\\b").matcher(p);
        Matcher wk = Pattern.compile("\\b" + WEEKLY + "\\b").matcher(p);
        if (w.find()) kind = "weekdays";
        else if (we.find()) kind = "weekends";
        else if (wk.find()) kind = "weekly:" + (index(wk.group(1) != null ? wk.group(1) : wk.group(2)) + 1);
        else kind = "daily";
        // The day part ("every morning", "every monday evening") decides am/pm when the time doesn't.
        Matcher pm = Pattern.compile("\\b(morning|afternoon|evening|night)\\b").matcher(Pattern.replaceAll(p, "in the (morning|afternoon|evening)|at night", ""));
        String part = pm.find() ? pm.group(1) : null;
        Matcher cm = Pattern.compile(CLOCK).matcher(p);
        int h, mi = 0;
        if (cm.find()) {
            String hh = cm.group(1) != null ? cm.group(1) : cm.group(4), mm = cm.group(1) != null ? cm.group(2) : cm.group(5), ap = cm.group(1) != null ? cm.group(3) : cm.group(6);
            h = Integer.parseInt(hh); mi = mm == null ? 0 : Integer.parseInt(mm);
            if (h > 23 || mi > 59) return null;
            String a = ap == null ? "" : ap.replace(" ", "");
            if (a.isEmpty() || a.startsWith("o")) a = part == null ? "" : part.equals("morning") ? "am" : part.equals("afternoon") ? "pm" : part;
            else if (a.contains("morning")) a = "am";
            else if (a.contains("afternoon")) a = "pm";
            else if (a.contains("evening")) a = "evening";
            else if (a.contains("night")) a = "night";
            if (h > 12 || h == 0) a = "24"; // "at 17:30"
            // "every night at 12" is midnight and "every night at 1" is 1 AM; "every night at 9" is 9 PM.
            if (a.equals("night")) h = h == 12 ? 0 : h <= 5 ? h : h + 12;
            else if (a.equals("evening")) h = h == 12 ? 0 : h + 12; // "every evening at 12": midnight, not noon
            else if (a.equals("pm") && h < 12) h += 12;
            else if (a.equals("am") && h == 12) h = 0;
            else if (a.isEmpty()) h = h == 12 ? 12 : h <= 6 ? h + 12 : h; // "every day at 5" is 5 PM, "at 9" is 9 AM
        } else {
            h = part == null ? 9 : part.equals("morning") ? 8 : part.equals("afternoon") ? 14 : part.equals("evening") ? 18 : 21;
        }
        return kind + String.format(Locale.ROOT, " %02d:%02d", h, mi);
    }

    private static int index(String day) {
        for (int i = 0; i < Reminders.DAYS.length; i++) if (Reminders.DAYS[i].equals(day)) return i;
        return 0;
    }

    /** The first time after now that a spec happens, in millis. */
    static long next(String spec, long now) {
        String[] p = spec.split(" ");
        java.time.LocalDate from = RepeatSpan.days(spec)[0];
        if (from != null) now = Math.max(now, from.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() - 1);
        if (p[0].equals("daily") || p[0].startsWith("weekly:")) return Reminders.next(spec, now)[0];
        String[] hm = p[1].split(":");
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, Integer.parseInt(hm[0])); c.set(Calendar.MINUTE, Integer.parseInt(hm[1])); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        boolean weekdays = p[0].equals("weekdays");
        for (int i = 0; i < 9; i++) {
            int dow = c.get(Calendar.DAY_OF_WEEK);
            boolean weekend = dow == Calendar.SATURDAY || dow == Calendar.SUNDAY;
            if (c.getTimeInMillis() > now && weekend != weekdays) return c.getTimeInMillis();
            c.add(Calendar.DAY_OF_YEAR, 1);
        }
        return c.getTimeInMillis();
    }

    /** The first time from now that is at least a minute away (so a repeat set at 8:59:30 for 9:00 starts tomorrow). */
    static long first(String spec, long now) { return next(spec, now + ScheduledMessages.MIN_MS); }

    /** "every day at 9:00 AM", "every Monday at 10:00 AM", "every weekday at 8:00 AM", "every Saturday and Sunday at 10:00 AM". */
    static String describe(String spec) {
        String[] p = spec.split(" ");
        java.time.LocalDate last = RepeatSpan.days(spec)[1];
        String until = last == null ? "" : " until " + LaterDay.name(last, java.time.LocalDate.now());
        if (p[0].equals("daily") || p[0].startsWith("weekly:")) return Reminders.describe(spec) + until;
        String[] hm = p[1].split(":");
        String at = "at " + DailyBriefing.spokenTime(Integer.parseInt(hm[0]), Integer.parseInt(hm[1]));
        return (p[0].equals("weekdays") ? "every weekday " : "every Saturday and Sunday ") + at + until;
    }

    /**
     * The next occurrence of a repeating message that just fired (or was missed): the same person and words, a new id
     * (so its notifications don't replace this one's) and the next time after now. Null for a one-time message, and after the last day.
     */
    static JSONObject following(JSONObject r, long now) {
        if (!repeats(r)) return null;
        try {
            JSONObject n = new JSONObject(r.toString());
            for (String k : new String[]{"firedAt", "opened", "waitUnlock", "exact"}) n.remove(k);
            String series = r.optString("series", r.optString("id"));
            long at = next(r.optString("every"), Math.max(now, r.optLong("at"))); // never this same time again, even if fired a little early
            if (over(r.optString("every"), at)) return null;
            n.put("series", series).put("id", series + "-" + at).put("at", at);
            return n;
        } catch (Exception ex) {
            ErrorLog.ignored("RepeatingMessages.following", ex);
            return null;
        }
    }

    /**
     * The new time of a waiting repeating message after the phone's time zone changed: the next time its clock time
     * ("daily 09:00") comes round in the zone the phone is in now, or -1 to leave it (one-time, counting down, or unchanged).
     */
    static long retimed(JSONObject r, long now) {
        if (!repeats(r) || r.has("firedAt") || r.optLong("at") <= now) return -1;
        long at = first(r.optString("every"), now);
        return at == r.optLong("at") || over(r.optString("every"), at) ? -1 : at;
    }

    /** True when this time is past the last day the owner said. */
    private static boolean over(String spec, long at) {
        java.time.LocalDate last = RepeatSpan.days(spec)[1];
        return last != null && ReminderSkip.date(at, java.util.TimeZone.getDefault()).isAfter(last);
    }

    /** Which series a saved message belongs to (its own id for a one-time message). */
    static String series(JSONObject r) { return r.optString("series", r.optString("id")); }

    /**
     * Pending messages with each repeating series once (while one is counting down its next one is already saved),
     * keeping the order (soonest first).
     */
    static List<JSONObject> oneEach(List<JSONObject> pending) {
        List<JSONObject> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (JSONObject o : pending) if (!repeats(o) || seen.add(series(o))) out.add(o);
        return out;
    }

    /** "every day at 9:00 AM (next: tomorrow at 9:00 AM)" for a repeating one, "in 10 minutes" for a one-time one. */
    static String when(JSONObject r, long now) {
        String once = ScheduledMessages.describe(r.optLong("at"), now);
        return repeats(r) ? describe(r.optString("every")) + " (next: " + once + ")" : once;
    }
}
