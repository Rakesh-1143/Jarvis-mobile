package com.growthos.jarvis;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * "Skip my gym reminder tomorrow", "don't remind me about the medicine today", "pause my gym reminder for a week",
 * "pause all my reminders until Monday", "resume my gym reminder": a repeating reminder stays quiet on those days and
 * then goes on by itself. The days are kept in its "skip" field as "2026-12-25/2026-12-31" (several with commas), which
 * {@link ClockTimes#nextFor} steps over. Plain Java (unit-tested) apart from {@link #run}.
 */
final class ReminderSkip {
    private ReminderSkip() { }

    static final String SKIP = "skip";
    private static final int MAX_DAYS = 366;

    private static final String DAY = "(?:next |this |coming )?(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday)";
    /** How long: a day, a number of days or weeks, or until a day. */
    private static final String SPAN = "(today|tonight|tomorrow|this time|next time|once|the next one|just once|this week|this month|(?:on )?" + DAY + "|(?:for )?(?:the next )?(?:\\d{1,3}|a|an|one) (?:days?|weeks?|months?)|(?:until|till) (?:tomorrow|\\d{4}-\\d{2}-\\d{2}|" + DAY + "|(?:the )?\\d{1,2}(?:st|nd|rd|th)?))";
    private static final Pattern SKIP_P = Pattern.compile("^(?:please )?(?:skip|pause|hold|mute) (.+?)(?: " + SPAN + ")?(?: please)?$");
    private static final Pattern NOT_NOW = Pattern.compile("^(?:please )?(?:don't|dont|do not|stop|no more) remind(?:ing)? me (?:to |about |for )?(.+?) " + SPAN + "$");
    private static final Pattern RESUME = Pattern.compile("^(?:please )?(?:resume|unpause|restart|continue|start) (.+?)(?: again)?$");
    private static final Pattern HI_SKIP = Pattern.compile("^(aaj|kal|ivala|ivvala|eeroju|ee roju|repu) (?:ka |ki |ke )?(.+?) (?:wala |wali |ka |ki )?reminder (?:mat (?:dena|bajana|do)|skip (?:karo|kar do|karna|cheyi|cheyyi|chey)|vaddu|nahi chahiye|rehne do)$");
    private static final Pattern HI_NOT = Pattern.compile("^(aaj|kal|ivala|ivvala|eeroju|ee roju|repu) (?:mujhe )?(.+?) (?:(?:ka |ki |ke liye )?yaad mat (?:dilana|dilao)|(?:ani )?gurth?u cheya(?:ku|kandi|vaddu))$");
    private static final Pattern REMINDER = Pattern.compile("^(?:(all)(?: of)? )?(?:my |the )?(?:(.+?) )?(reminders?)(?: (?:to|about|for) (.+))?$");
    private static final Pattern ALL = Pattern.compile("(?:my |the )?(?:repeating |other )?reminders");

    /** {"INFO", "moto14:remskip", "skip|DAYS|which"} or "on||which"; which is "*" for all of them. Null for anything else. */
    static String[] parse(String t) {
        if (t == null || t.length() > 100 || !t.contains("remind") && !t.contains("yaad") && !t.contains("gurt")) return null;
        String s = Spoken.numbers(t).trim();
        LaterDay.Day until = Pattern.matches(".* (?:until|till) .*", s) ? LaterDay.find(s, LocalDate.now(), Math.max(s.indexOf(" until "), s.indexOf(" till ")) + 6) : null; // "until 5 january"
        if (until != null && until.date != null && !until.weekday && until.date.isAfter(LocalDate.now())) s = (s.substring(0, until.start) + until.date + s.substring(until.end)).trim();
        Matcher m = HI_SKIP.matcher(s);
        if (m.matches() || (m = HI_NOT.matcher(s)).matches()) return info("skip", m.group(1).matches("kal|repu") ? "tomorrow" : "today", m.group(2));
        if ((m = NOT_NOW.matcher(s)).matches()) return info("skip", m.group(2), m.group(1).matches("anything|any reminders?") ? "*" : m.group(1));
        if ((m = SKIP_P.matcher(s)).matches()) { String w = m.group(2) == null && s.matches(".*\\b(?:mute|hold)\\b.*") ? null : which(m.group(1)); return w == null ? null : info("skip", m.group(2) != null ? m.group(2) : s.contains("skip ") && !w.equals("*") ? "this time" : "", w); }
        if ((m = RESUME.matcher(s)).matches()) { String w = which(m.group(1)); return w == null ? null : info("on", "", w); }
        return null;
    }

    private static String[] info(String how, String span, String which) { return new String[]{"INFO", "moto14:remskip", how + "|" + span + "|" + which}; }

    /** "gym" from "my gym reminder" or "the reminder about gym", "*" from "all my reminders", null when no reminder is named. */
    private static String which(String said) {
        Matcher m = REMINDER.matcher(said);
        if (!m.matches()) return null;
        String w = m.group(4) != null ? m.group(4) : m.group(2);
        if (w == null) return m.group(1) != null || ALL.matcher(said).matches() ? "*" : null;
        return w.matches("all|all my|all the") ? "*" : w;
    }

    /** The days to stay quiet, first and last; null when the length wasn't said or is too long. {@code next}: the day it rings next. */
    static LocalDate[] days(String span, LocalDate today, LocalDate next) {
        String s = span.replaceFirst("^(?:for |on )", "").replaceFirst("^the next (?!one)", "");
        if (s.isEmpty()) return null;
        if (s.matches("today|tonight")) return new LocalDate[]{today, today};
        if (s.equals("tomorrow")) return new LocalDate[]{today.plusDays(1), today.plusDays(1)};
        if (s.matches("this time|next time|once|just once|the next one")) return new LocalDate[]{next, next};
        if (s.equals("this month")) return new LocalDate[]{today, today.withDayOfMonth(today.lengthOfMonth())};
        if (s.equals("this week")) return new LocalDate[]{today, today.with(TemporalAdjusters.nextOrSame(java.time.DayOfWeek.SUNDAY))};
        LocalDate until = null;
        Matcher m = Pattern.compile("(\\d{1,3}|a|an|one) (day|week|month)s?").matcher(s);
        if (m.matches()) {
            int n = m.group(1).matches("\\d+") ? Integer.parseInt(m.group(1)) : 1;
            until = m.group(2).equals("day") ? today.plusDays(n) : m.group(2).equals("week") ? today.plusWeeks(n) : today.plusMonths(n);
        } else if (s.matches("(?:until|till) .*")) {
            String w = s.replaceFirst("^(?:until|till) (?:the )?", "");
            if (w.equals("tomorrow")) until = today.plusDays(1);
            else if (w.matches("\\d{4}-.*")) until = LocalDate.parse(w);
            else if (w.matches("\\d.*")) until = MoreRepeats.onThe(Integer.parseInt(w.replaceAll("\\D", "")), today.plusDays(1));
            else until = today.with(TemporalAdjusters.next(MoreRepeats.day(w.replaceFirst("^(?:next|this|coming) ", ""))));
        } else {
            LocalDate d = today.with(TemporalAdjusters.nextOrSame(MoreRepeats.day(s.replaceFirst("^(?:next|this|coming) ", ""))));
            return new LocalDate[]{d, d};
        }
        return until == null || !until.isAfter(today) || until.isAfter(today.plusDays(MAX_DAYS)) ? null : new LocalDate[]{today, until.minusDays(1)};
    }

    // ---------- the "skip" field ----------

    /** The last day of the quiet days this day is in, or null when it isn't in any. */
    static LocalDate quietUntil(JSONObject r, LocalDate day) {
        for (String range : r.optString(SKIP, "").split(",")) {
            String[] p = range.split("/");
            if (p.length == 2 && !day.isBefore(LocalDate.parse(p[0])) && !day.isAfter(LocalDate.parse(p[1]))) return LocalDate.parse(p[1]);
        }
        return null;
    }

    /** Adds quiet days, drops the ones that are over, and sets its next time. */
    static void add(JSONObject r, LocalDate from, LocalDate to, long now, TimeZone tz) throws JSONException {
        LocalDate today = date(now, tz);
        StringBuilder b = new StringBuilder(from + "/" + to);
        for (String range : r.optString(SKIP, "").split(",")) if (range.contains("/") && !LocalDate.parse(range.split("/")[1]).isBefore(today)) b.append(',').append(range);
        r.put(SKIP, b.toString());
        if (quietUntil(r, date(r.optLong("at"), tz)) != null) ClockTimes.place(r, ClockTimes.nextFor(r, r.optLong("at"), tz), tz);
    }

    static LocalDate date(long at, TimeZone tz) { ZoneId z = tz.toZoneId(); return Instant.ofEpochMilli(at).atZone(z).toLocalDate(); }

    /** ", paused until Friday 1 January" for one that is quiet today and still tomorrow, ", next tomorrow at 10:00 AM" for one moved just this once, or "". */
    static String note(JSONObject r, long now, TimeZone tz) {
        if (r.has(ClockTimes.INSTEAD)) return ", next " + next(r, now);
        LocalDate until = quietUntil(r, date(now, tz));
        return until == null || !until.isAfter(date(now, tz)) ? "" : ", paused until " + say(until.plusDays(1));
    }

    static String say(LocalDate d) {
        return d.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + d.getDayOfMonth() + " " + d.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
    }

    static void run(WakeWordService s, String heard, String payload, Runnable done) {
        String[] p = payload.split("\\|", 3);
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();
        boolean all = p[2].equals("*"), on = p[0].equals("on");
        List<JSONObject> hits = new ArrayList<>();
        JSONObject once = null;
        for (JSONObject o : ReminderMove.mine(s)) {
            if (!all && !Reminders.matches(o.optString("text"), p[2])) continue;
            if (Reminders.repeating(o)) hits.add(o); else if (o.optLong("at") > now) once = o;
        }
        s.remember(heard, "reminder " + (on ? "resumed" : "skip " + p[1]) + ": " + hits.size() + " found");
        if (hits.isEmpty()) {
            s.say(once != null && !all ? "Boss, your reminder " + Reminders.about(once.optString("text")) + " rings only once, " + Reminders.when(once.optLong("at"), "none", now) + ". To drop it, say: delete my reminder " + Reminders.about(once.optString("text")) + "."
                    : all ? "Boss, you have no repeating reminders." : "Boss, I didn't find a repeating reminder about " + p[2] + ". Say: what are my reminders.", done);
            return;
        }
        if (hits.size() > 1 && !all) { ReminderWhich.ask(s, heard, hits, true, done, some -> s.say(change(s, some, on, false, p[1]), done)); return; }
        s.say(change(s, hits, on, all, p[1]), done);
    }

    /** Skips or resumes them and says so. */
    static String change(WakeWordService s, List<JSONObject> hits, boolean on, boolean all, String span) {
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();
        try {
            StringBuilder b = new StringBuilder();
            if (all || hits.size() == 1) return on ? resume(s, hits, all, now, tz) : skip(s, hits, all, span, now, tz);
            for (JSONObject o : hits) { // "both"
                List<JSONObject> one = java.util.Collections.singletonList(o);
                b.append(b.length() == 0 ? "" : " ").append((on ? resume(s, one, false, now, tz) : skip(s, one, false, span, now, tz)).replaceFirst(b.length() == 0 ? "^$" : "^Okay Boss, (.)", "And $1"));
            }
            return b.toString();
        } catch (JSONException e) { ErrorLog.ignored("ReminderSkip.run", e); return "Boss, I couldn't change it."; }
    }

    private static String skip(WakeWordService s, List<JSONObject> hits, boolean all, String span, long now, TimeZone tz) throws JSONException {
        LocalDate today = date(now, tz);
        JSONObject one = hits.get(0);
        LocalDate[] d = days(span, today, date(one.optLong("at"), tz));
        if (d == null) return "Boss, for how long? Say it like: pause my " + (all ? "reminders" : "reminder " + Reminders.about(one.optString("text"))) + " for 3 days.";
        if (!all && !ringsIn(one, d, now, tz)) return "Boss, your reminder " + Reminders.about(one.optString("text")) + " doesn't ring " + (span.matches("this (?:month|week)") ? span + " any more" : d[0].equals(d[1]) ? "that day" : "in those days") + ". It rings " + next(one, now) + ".";
        boolean over = false;
        for (JSONObject o : hits) { add(o, d[0], d[1], now, tz); over = o.optLong("at") <= 0; if (over) AutomationStore.remove(s, o.optString("id")); else AutomationStore.put(s, o); }
        String when = d[0].equals(d[1]) ? d[0].equals(today) ? "today" : d[0].equals(today.plusDays(1)) ? "tomorrow" : "on " + say(d[0]) : "until " + say(d[1].plusDays(1));
        if (all) return "Okay Boss, your repeating reminders are quiet " + when + ". One-time ones still ring.";
        return "Okay Boss, I won't remind you " + Reminders.about(one.optString("text")) + " " + when + ". " + (over ? "That was its last day, so it's finished." : "It rings again " + next(one, now) + ".");
    }

    /** True when it would ring on one of these days. */
    static boolean ringsIn(JSONObject r, LocalDate[] d, long now, TimeZone tz) {
        long from = Math.max(now, d[0].atStartOfDay(tz.toZoneId()).toInstant().toEpochMilli() - 1);
        LocalDate at = date(r.optLong("at"), tz);
        if (!at.isBefore(d[0]) && !at.isAfter(d[1])) return true;
        long next = at.isBefore(d[0]) ? ClockTimes.nextFor(r, from, tz) : 0;
        return next > 0 && !date(next, tz).isAfter(d[1]);
    }

    /** No quiet days any more. A ring moved "just this once" still comes: working out the next one would drop it. */
    static void unskip(JSONObject o, long now, TimeZone tz) {
        o.remove(SKIP);
        if (!o.has(ClockTimes.INSTEAD) || o.optLong("at") <= now) ClockTimes.place(o, ClockTimes.nextFor(o, now, tz), tz);
    }

    private static String resume(WakeWordService s, List<JSONObject> hits, boolean all, long now, TimeZone tz) throws JSONException {
        int n = 0;
        for (JSONObject o : hits) if (o.has(SKIP)) {
            unskip(o, now, tz);
            if (o.optLong("at") <= 0) AutomationStore.remove(s, o.optString("id")); else AutomationStore.put(s, o); // its last day went by while it was paused
            n++;
        }
        if (all) return n == 0 ? "Boss, none of your reminders are paused." : "Okay Boss, your reminders are back on.";
        if (hits.get(0).optLong("at") <= 0) return "Boss, the last day of your reminder " + Reminders.about(hits.get(0).optString("text")) + " is over, so it's finished.";
        return (n == 0 ? "Boss, that one isn't paused. " : "Okay Boss, it's back on. ") + "Your reminder " + Reminders.about(hits.get(0).optString("text")) + " rings " + next(hits.get(0), now) + ".";
    }

    /** "tomorrow at 8:00 AM": its very next ring, without the repeat. */
    private static String next(JSONObject r, long now) { return Reminders.when(r.optLong("at"), "none", now); }
}
