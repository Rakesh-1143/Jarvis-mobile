package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Changing a reminder that repeats every so many minutes or hours ({@link Intervals}): "move my hourly water reminder to
 * every 2 hours", "change my water reminder to start at 9", "make my water reminder every 30 minutes starting at 10",
 * "paani wala reminder har 2 ghante kar do". Only the AI understood these, and {@link ReminderMove} can't move such a
 * reminder to a clock time. A start time is kept with the reminder ({@link #FROM}, minutes after midnight): every day its
 * rings begin then instead of at 8 AM, and still end at 10 PM. The parsing and the new times are plain Java (RemindMoreTest).
 */
final class RemindEvery {
    private RemindEvery() { }

    /** The INFO target; the payload is "words|minutes (0: keep)|start in minutes after midnight (-1: keep)". */
    static final String JOB = "moto14:remevery";
    /** Saved with the reminder: when its rings begin each day, in minutes after midnight. */
    static final String FROM = "from";

    private static final String VERB = "(?:move|change|shift|make|set|update|switch|put|reschedule|turn)\\s+(?:my\\s+|the\\s+)?";
    private static final String NAME = "(?:reminder\\s+(?:to|about|for)\\s+(.{2,40}?)|(?!reminder\\b)(.{2,40}?)\\s+reminder|reminder)";
    private static final String N = "(\\d{1,3}|an?|one|ek|do|teen|char|chaar|half\\s+an?|aadha|aadhe)";
    private static final String UNIT = "(hours?|hrs?|minutes?|mins?|ghante|ghanta)";
    private static final String EVERY = "(?:every\\s+(?:" + N + "\\s*)?" + UNIT + "|(hourly)|every\\s+(half\\s+(?:an\\s+)?hour))";
    private static final String START = "(?:(?:and\\s+)?(?:to\\s+)?(?:start|begin|starting|beginning)(?:\\s+(?:at|from))?|from)\\s+(\\d{1,2})(?:[: ](\\d{2}))?\\s*(am|pm)?";
    /** "change my water reminder to every 2 hours", "… to start at 9", "… to every 2 hours starting at 10". */
    private static final Pattern EN = Pattern.compile("^" + VERB + NAME + "(?:\\s+from\\s+(?:hourly|every\\s+\\S+(?:\\s+\\S+)?))?\\s+(?:to\\s+|into\\s+)?(?:(?:ring|go\\s+off|repeat|run|be)\\s+)?(?:" + EVERY + ")?(?:\\s*" + START + ")?$");
    /** "start my water reminder at 9". */
    private static final Pattern START_FIRST = Pattern.compile("^(?:start|begin)\\s+(?:my\\s+|the\\s+)?" + NAME + "\\s+(?:at|from)\\s+(\\d{1,2})(?:[: ](\\d{2}))?\\s*(am|pm)?$");
    /** "move my hourly water reminder to 9": a clock time for a reminder that is named as repeating is its start. */
    private static final Pattern TO_CLOCK = Pattern.compile("^" + VERB + "(.{0,30}?\\b(?:hourly|every\\s+(?:\\d{1,3}\\s+)?(?:hours?|minutes?))\\b.{0,30}?)\\s+reminder\\s+to\\s+(?:at\\s+)?(\\d{1,2})(?:[: ](\\d{2}))?\\s*(am|pm)?$");
    /** "paani wala reminder har 2 ghante kar do", "water reminder ko 9 baje se shuru karo". */
    private static final Pattern HI = Pattern.compile("^(?:mera\\s+|meri\\s+|mere\\s+|my\\s+)?(.{2,40}?)\\s+(?:wala\\s+|wali\\s+|ka\\s+|ki\\s+)?reminder\\s+(?:ko\\s+)?(?:har\\s+(?:" + N + "\\s*)?" + UNIT + ")?\\s*(?:(?:subah\\s+)?(\\d{1,2})\\s+baje\\s+se(?:\\s+shuru)?)?\\s*(?:kar\\s*do|karo|kar\\s*dena|set\\s+karo|set\\s+kar\\s*do)$");
    private static final Pattern REPEAT_WORDS = Pattern.compile("\\b(?:hourly|repeating|interval|every\\s+(?:\\d{1,3}\\s+|half\\s+(?:an\\s+)?)?(?:hours?|minutes?|mins?)|har\\s+ghante)\\b");

    /** {INFO, JOB, payload}, or null when the words are no change of such a reminder. */
    static String[] parse(String t) {
        if (t == null || t.indexOf("reminder") < 0 || t.length() > 120) return null;
        String[] r = read(t);
        String n = r == null ? Spoken.numbers(t) : t; // "every two hours"
        return r != null || n.equals(t) ? r : read(n);
    }

    private static String[] read(String t) {
        Matcher m = EN.matcher(t);
        if (m.matches()) {
            int every = minutes(m.group(3), m.group(4), m.group(5), m.group(6));
            int from = m.group(7) == null ? -1 : start(m.group(7), m.group(8), m.group(9), null);
            if (every < 0 || every == 0 && from < 0 || m.group(7) != null && from < 0) return null;
            return made(m.group(1) != null ? m.group(1) : m.group(2), every, from);
        }
        if ((m = START_FIRST.matcher(t)).matches()) {
            int from = start(m.group(3), m.group(4), m.group(5), null);
            return from < 0 ? null : made(m.group(1) != null ? m.group(1) : m.group(2), 0, from);
        }
        if ((m = TO_CLOCK.matcher(t)).matches()) {
            int from = start(m.group(2), m.group(3), m.group(4), null);
            return from < 0 ? null : made(m.group(1), 0, from);
        }
        if ((m = HI.matcher(t)).matches() && (m.group(3) != null || m.group(4) != null)) {
            int every = m.group(3) == null ? 0 : minutes(m.group(2), m.group(3), null, null);
            int from = m.group(4) == null ? -1 : start(m.group(4), null, null, t.contains("subah") ? "am" : null);
            if (every < 0 || m.group(4) != null && from < 0) return null;
            return made(m.group(1), every, from);
        }
        return null;
    }

    private static String[] made(String words, int every, int from) {
        String name = words == null ? "" : VoicePatterns.oneSpace(REPEAT_WORDS.matcher(words).replaceAll(" ")).trim();
        name = Pattern.replaceFirst(name, "^(?:my|the)\\s+", "").trim();
        return new String[]{"INFO", JOB, (name.isEmpty() ? "*" : name) + "|" + every + "|" + from};
    }

    /** 120 for "every 2 hours", 60 for "hourly", 30 for "every half hour"; 0 when none was said, -1 for one Jarvis doesn't repeat. */
    static int minutes(String n, String unit, String hourly, String half) {
        if (hourly != null) return 60;
        if (half != null) return 30;
        if (unit == null) return 0;
        String every = HandyVoice.every(n == null ? "" : n.replaceAll("\\s+", " "), unit);
        int m = Intervals.fromWords(every);
        return m == 0 ? -1 : m;
    }

    /** The start in minutes after midnight; a bare hour is in the morning from 5 to 11 and in the afternoon from 1 to 4. -1 when rings can't start then. */
    static int start(String h, String mm, String ap, String part) {
        int hour = Integer.parseInt(h), min = mm == null ? 0 : Integer.parseInt(mm);
        String a = ap != null ? ap : part;
        if (min > 59 || hour > 23 || a != null && (hour == 0 || hour > 12)) return -1;
        if ("pm".equals(a)) hour = hour % 12 + 12;
        else if ("am".equals(a)) hour = hour % 12;
        else if (hour >= 1 && hour <= 4) hour += 12;
        int from = hour * 60 + min;
        return from >= Intervals.TO_HOUR * 60 ? -1 : from;
    }

    /** The saved reminders that repeat every so many minutes and fit the words ("*": any). */
    static List<JSONObject> find(List<JSONObject> all, String which) {
        List<JSONObject> hits = new ArrayList<>();
        for (JSONObject o : all) if (o != null && Intervals.minutes(o.optString("repeat")) > 0 && ("*".equals(which) || Reminders.matches(o.optString("text"), which))) hits.add(o);
        return hits;
    }

    /** The reminder with its new interval or start, and its next ring; null when it doesn't repeat every so many minutes. */
    static JSONObject changed(JSONObject one, int minutes, int from, long now, TimeZone tz) throws JSONException {
        int m = minutes > 0 ? minutes : Intervals.minutes(one.optString("repeat"));
        if (m <= 0 || Intervals.minutes("every:" + m) == 0) return null;
        JSONObject r = new JSONObject(one.toString()).put("repeat", "every:" + m);
        if (from >= 0) r.put(FROM, from);
        r.remove(ClockTimes.INSTEAD);
        return r.put("at", first(r, m, now, tz));
    }

    /** The first ring from now: with a start, the next of start, start + interval, … up to 10 PM, else tomorrow at the start. */
    static long first(JSONObject r, int m, long now, TimeZone tz) {
        int from = r.optInt(FROM, -1);
        if (from < 0 || from >= Intervals.TO_HOUR * 60) return Intervals.next(now, m, tz);
        Calendar day = Calendar.getInstance(tz);
        day.setTimeInMillis(now);
        for (int add = 0; add < 2; add++) {
            for (int k = from; k <= Intervals.TO_HOUR * 60; k += m) {
                Calendar c = (Calendar) day.clone();
                c.add(Calendar.DAY_OF_YEAR, add);
                c.set(Calendar.HOUR_OF_DAY, k / 60); c.set(Calendar.MINUTE, k % 60); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
                if (c.getTimeInMillis() > now) return c.getTimeInMillis();
            }
        }
        return Intervals.next(now, m, tz);
    }

    /** The ring after {@code after} (used by {@link ClockTimes}): as {@link Intervals#next}, with the day's rings beginning at the reminder's own start. */
    static long next(JSONObject r, long after, int m, TimeZone tz) {
        int from = r == null ? -1 : r.optInt(FROM, -1);
        if (from < 0 || from >= Intervals.TO_HOUR * 60) return Intervals.next(after, m, tz);
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(after + m * 60_000L);
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        int mins = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        if (mins > Intervals.TO_HOUR * 60) c.add(Calendar.DAY_OF_YEAR, 1);
        if (mins < from || mins > Intervals.TO_HOUR * 60) { c.set(Calendar.HOUR_OF_DAY, from / 60); c.set(Calendar.MINUTE, from % 60); }
        return c.getTimeInMillis();
    }

    /** "Okay Boss, your reminder to drink water now rings every 2 hours, from 9:00 AM to 10 PM. The next one is at 11:00 AM." */
    static String words(JSONObject r, long now, TimeZone tz) {
        int m = Intervals.minutes(r.optString("repeat")), from = r.optInt(FROM, Intervals.FROM_HOUR * 60);
        Calendar at = Calendar.getInstance(tz), today = Calendar.getInstance(tz);
        at.setTimeInMillis(r.optLong("at"));
        today.setTimeInMillis(now);
        boolean tomorrow = at.get(Calendar.DAY_OF_YEAR) != today.get(Calendar.DAY_OF_YEAR);
        return "Okay Boss, your reminder " + Reminders.about(r.optString("text")) + " now rings " + Intervals.name(m) + ", from " + DailyBriefing.spokenTime(from / 60, from % 60)
                + " to 10 PM. The next one is " + (tomorrow ? "tomorrow " : "") + "at " + DailyBriefing.spokenTime(at.get(Calendar.HOUR_OF_DAY), at.get(Calendar.MINUTE)) + ".";
    }

    /** Finds the reminder (asks which when several fit), changes it and says so. Main thread. */
    static void run(WakeWordService s, String heard, String payload, Runnable done) {
        String[] p = payload == null ? new String[0] : payload.split("\\|", -1);
        if (p.length < 3) { s.say("Boss, I couldn't change that reminder.", done); return; }
        List<JSONObject> hits = find(ReminderMove.mine(s), p[0]);
        if (hits.isEmpty()) {
            s.remember(heard, "no repeating reminder to change: " + p[0]);
            s.say("Boss, I didn't find a reminder that repeats every few hours" + ("*".equals(p[0]) ? "" : " about " + p[0]) + ". Say: what are my reminders.", done);
            return;
        }
        if (hits.size() > 1) { ReminderWhich.ask(s, heard, hits, false, done, one -> change(s, heard, one.get(0), p, done)); return; }
        change(s, heard, hits.get(0), p, done);
    }

    private static void change(WakeWordService s, String heard, JSONObject one, String[] p, Runnable done) {
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();
        try {
            JSONObject moved = changed(one, Integer.parseInt(p[1]), Integer.parseInt(p[2]), now, tz);
            if (moved == null) { s.remember(heard, "interval reminder not changed"); s.say("Boss, I can't change that reminder that way.", done); return; }
            AutomationStore.put(s, moved);
            s.remember(heard, "interval reminder changed: " + moved.optString("repeat") + " from " + moved.optInt(FROM, Intervals.FROM_HOUR * 60));
            s.say(words(moved, now, tz), done);
        } catch (JSONException | RuntimeException e) {
            ErrorLog.ignored("RemindEvery.change", e);
            s.say("Boss, I couldn't change that reminder.", done);
        }
    }
}
