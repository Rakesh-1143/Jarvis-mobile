package com.growthos.jarvis;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * "Move my 5 PM reminder to 6", "change my reminder about the gas bill to 7 pm", "push my call ravi reminder to tomorrow
 * at 9", "gym wala reminder 7 baje kar do": a one-time reminder gets a new time. One that repeats is changed for every
 * time only after Jarvis asked, so a daily habit never moves by accident; "just this once" and "tomorrow" move one ring
 * only. "Move my gym reminder to Tuesday" and "change my rent reminder to the 10th" change the day of a weekly or
 * monthly one. The parsing and the new time are plain Java (unit-tested).
 */
final class ReminderMove {
    private ReminderMove() { }

    private static final String VERB = "^(?:move|change|shift|push|reschedule|postpone|update)\\s+(?:my\\s+|the\\s+)";
    private static final String TO = "\\s+to\\s+(tomorrow\\s+(?:at\\s+)?)?(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm|a m|p m)?(\\s+tomorrow)?$";
    private static final Pattern AT = Pattern.compile(VERB + "(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm|a m|p m)?\\s+reminder" + TO);
    private static final Pattern ABOUT = Pattern.compile(VERB + "reminder\\s+(?:to|about|for)\\s+(.{2,40}?)" + TO);
    private static final Pattern BARE = Pattern.compile(VERB + "reminder()" + TO);
    private static final Pattern NAMED = Pattern.compile(VERB + "(?!reminder\\b)(.{2,40}?)\\s+reminder" + TO);

    private static final Pattern ONCE = Pattern.compile(" (?:just |only )?(?:this time|this once|once|for today|today)(?: only)?$|^(?:sirf |bas )?aaj (?:ke liye )?(?:sirf )?");
    private static final Pattern ALWAYS = Pattern.compile(" (?:every time|every day|everyday|from now on|always|permanently)$");
    /** "to Tuesday", "to every Tuesday at 7 pm", "to the 10th". */
    private static final Pattern TO_DAY = Pattern.compile(VERB + "(?:reminder (?:to|about|for) (.{2,40}?)|(?!reminder\\b)(.{2,40}?) reminder) to (?:every |next |on )?(?:(monday|tuesday|wednesday|thursday|friday|saturday|sunday)s?|(?:the )?(\\d{1,2})(?:st|nd|rd|th)(?: of every month)?)(?: (?:at )?(\\d{1,2})(?:[:. ](\\d{2}))? ?(am|pm)?)?$");
    private static final Pattern HI_TE = Pattern.compile("^(?:mera |meri |mere |naa |na |my )?(?:(kal|repu) (?:ka |ki |ke )?)?(.{2,40}?) (?:wala |wali |ka |ki |ke liye )?reminder (?:ko |ni |nu )?(?:(kal|repu) )?(?:(subah|savere|dopahar|shaam|sham|raat|udayam|poddunna|madhyahnam|sayantram|saayantram|ratri|raatri) )?(\\d{1,2})(?:[:. ](\\d{2}))? ?(am|pm)? ?(?:baje|gantalaku|gantalaki|ki|ku)(?: ko| pe| par)? (?:kar do|kardo|karo|kar dena|rakho|rakh do|set karo|shift karo|badal do|marchu|marchandi|marchey|pettu|pettandi|cheyi|cheyyi)$");

    /**
     * {INFO, moto14:remmove, "which|HH:MM|ap|day"}: which is "at:HH:MM" (with ";12h" when no AM/PM) or the words, and day
     * is "1" for tomorrow, "0" when none was said, "wd:2" (Tuesday), "dom:10", "on:2026-12-28", or "by:60" and "by:-30" (minutes later and
     * earlier). The time is "" when only a day was said.
     * "|once" or "|always" follows when that was said. Null when not one.
     */
    static String[] parse(String t) {
        if (t == null || !t.contains("reminder") || t.length() > 120) return null;
        Matcher how = ONCE.matcher(t);
        String only = how.find() ? "|once" : (how = ALWAYS.matcher(t)).find() ? "|always" : "";
        String[] r = read(only.isEmpty() ? t : (t.substring(0, how.start()) + t.substring(how.end())).trim());
        if (r != null) r[2] += only;
        return r;
    }

    /** "to tomorrow", "to 28 december", "to the day after tomorrow at 5 pm", "rent reminder 28 december ko kar do". */
    private static final Pattern TO_DATE = Pattern.compile(VERB + "(?:reminder (?:to|about|for) (.{2,40}?)|(?!reminder\\b)(.{2,40}?) reminder|reminder) to (.{3,45})$"),
            HI_DATE = Pattern.compile("^(?:mera |meri |mere |naa |na |my )?(.{2,40}?)() (?:wala |wali |ka |ki |ke liye )?reminder (?:ko |ni |nu )?(.{3,45}?) (?:kar do|karo|kar dena|shift karo|shift kar do|move karo|move kar do|change karo|ma?a?rchu|marchandi|shift che[yi]+|move che[yi]+|change che[yi]+)$"),
            AT_HOUR = Pattern.compile("^(?:at |by )?(\\d{1,2})(?:[:. ](\\d{2}))? ?(am|pm|a m|p m)?(?: (?:baje|ki|ku|gantalaku))?$");

    private static String[] toDate(String t, LocalDate today) {
        Matcher m = TO_DATE.matcher(t);
        if (!m.matches() && !(m = HI_DATE.matcher(t)).matches()) return null;
        String when = m.group(3), day, rest;
        LaterDay.Day d = LaterDay.find(when, today, 0);
        Matcher near = Pattern.compile("\\b(?:tomorrow|kal|repu)(?: (?:ko|ki|ku))?\\b").matcher(when);
        if (d != null && d.date != null && !d.weekday) { // "5 tarikh ko" alone: the day of a monthly one changes for good, as for "to the 5th"
            day = when.matches(".*\\b\\d{1,2} ?(?:st|nd|rd|th|" + LaterDay.DATE_WORD + ")\\b.*") && !when.matches(".*\\b(?:" + LaterDay.MONTH_WORDS + ")\\b.*") ? "dom:" + d.date.getDayOfMonth() : "on:" + d.date;
            rest = when.substring(0, d.start) + when.substring(d.end); }
        else if (d == null && near.find()) { day = "1"; rest = when.substring(0, near.start()) + when.substring(near.end()); }
        else return null;
        rest = VoicePatterns.oneSpace(rest).trim();
        String words = m.group(1) != null && !m.group(1).isEmpty() ? m.group(1) : m.group(2) != null && !m.group(2).isEmpty() ? m.group(2) : "*";
        if (rest.isEmpty()) return new String[]{"INFO", "moto14:remmove", words + "|||" + day};
        Matcher at = AT_HOUR.matcher(rest);
        return at.matches() ? made(words, Integer.parseInt(at.group(1)), at.group(2) == null ? 0 : Integer.parseInt(at.group(2)), at.group(3) == null ? "" : at.group(3).replace(" ", ""), day) : null;
    }

    private static final String LENGTH = "(" + LaterDay.COUNT.substring(1, LaterDay.COUNT.length() - 1) + "|half\\s+an?|aadha|aadhe|ara)\\s+(minutes?|mins?|minat|nimishalu|nimishala|hours?|hrs?|ghanta|ghante|ganta|gantalu|gantala|days?|din|rojulu|rojula)";
    /** "postpone my call priya reminder by 1 hour", "bring my gym reminder forward by 30 minutes", "gym reminder 1 ghanta aage karo". */
    private static final Pattern BY = Pattern.compile("^(move|change|shift|push|reschedule|postpone|update|delay|prepone|advance|bring)\\s+(?:my\\s+|the\\s+)?(?:reminder\\s+(?:to|about|for)\\s+(.{2,40}?)|(?!reminder\\b)(.{2,40}?)\\s+reminder|reminder)(?:\\s+(back|forward|ahead|earlier|later|up))?(?:\\s+(?:by|for))?\\s+" + LENGTH + "(?:\\s+(earlier|later|before|after|ahead|back|forward))?$"),
            BY_IN = Pattern.compile("^(?:mera |meri |mere |naa |na |my )?(.{2,40}?)\\s+(?:wala\\s+|wali\\s+|ka\\s+|ki\\s+)?reminder\\s+(?:ko\\s+|ni\\s+)?" + LENGTH + "\\s+(aage|peeche|piche|pehle|baad|late|early|venakki|mundu|munduku|tarvata|taruvata)(?:\\s+(?:ki|ku))?\\s+(?:karo|kar\\s*do|kar\\s*dena|badhao|badha\\s*do|jarupu|jarapu|marchu|pettu|chey|cheyyi)$");

    private static String[] by(String t) {
        Matcher m = BY.matcher(t);
        boolean en = m.matches();
        if (!en && !(m = BY_IN.matcher(t)).matches()) return null;
        String n = m.group(en ? 5 : 2), unit = m.group(en ? 6 : 3), words = en ? m.group(2) != null ? m.group(2) : m.group(3) != null ? m.group(3) : "*" : m.group(1);
        int per = unit.matches("m.*|n.*") ? 1 : unit.matches("d.*|r.*") ? 1440 : 60;
        int minutes = n.matches("half.*|aadh.*|ara") ? per / 2 : LaterDay.count(n) * per;
        if (minutes < 1) return null;
        String way = en ? m.group(1) + " " + m.group(4) + " " + m.group(7) : m.group(4);
        boolean sooner = en ? way.matches("(?:prepone|advance|bring) .*|.* (?:earlier|before|ahead).*") || way.matches(".* forward.*") && way.startsWith("bring") : way.matches("pehle|early|mundu|munduku");
        return new String[]{"INFO", "moto14:remmove", words.trim() + "|||by:" + (sooner ? -minutes : minutes)};
    }

    private static final Pattern IT = Pattern.compile("^(?:(?:no|sorry|wait|oh|actually|ok|okay|please)\\s+)*(postpone|push|delay|move|shift|extend|reschedule|prepone|advance|bring|make|set|put)\\s+(?:it|that|this|the\\s+(?:reminder|alarm|one))\\s+(.+)$"),
            IT_IN = Pattern.compile("^(?:(?:isko|ise|usko|ye|yeh|idi|adi|dinni|deenni|daanni|danni)\\s+)?(.+)$");

    /** "postpone it by 1 hour", "make it 10 minutes earlier", "1 ghanta baad kar do": how many minutes later it rings (sooner: below 0); 0 for anything else. */
    static int minutes(String t) {
        Matcher m = IT.matcher(t);
        boolean en = m.matches();
        if (en && m.group(1).matches("make|set|put") && !m.group(2).matches(".*\\s(?:later|earlier|after|before)")) return 0; // "make it 10 minutes" is a new time
        if (!en && !(m = IT_IN.matcher(t)).matches()) return 0;
        String verb = !en ? "" : m.group(1).matches("make|set|put") ? "move" : m.group(1).equals("extend") ? "postpone" : m.group(1);
        String[] by = by(en ? verb + " my reminder " + m.group(2) : "last reminder " + m.group(1));
        return by == null ? 0 : Integer.parseInt(by[2].substring(by[2].lastIndexOf(':') + 1));
    }

    private static String[] read(String t) {
        String[] by = by(t);
        if (by != null) return by;
        Matcher m = HI_TE.matcher(t);
        if (m.matches()) {
            int h = Integer.parseInt(m.group(5)), mi = m.group(6) == null ? 0 : Integer.parseInt(m.group(6));
            String part = m.group(4), ap = m.group(7) != null ? m.group(7) : part == null ? "" : part.matches("subah|savere|udayam|poddunna") || part.matches("raat|ratri|raatri") && (h < 4 || h == 12) ? "am" : "pm";
            return made(m.group(2).trim(), h, mi, ap, m.group(1) != null || m.group(3) != null ? "1" : "0");
        }
        if ((m = TO_DAY.matcher(t)).matches()) {
            String day = m.group(3) != null ? "wd:" + MoreRepeats.day(m.group(3)).getValue() : "dom:" + Integer.parseInt(m.group(4));
            String words = m.group(1) != null ? m.group(1) : m.group(2);
            if (day.startsWith("dom:") && MoreRepeats.onThe(Integer.parseInt(m.group(4)), java.time.LocalDate.now()) == null) return null;
            if (m.group(5) == null) return new String[]{"INFO", "moto14:remmove", words + "|||" + day};
            return made(words, Integer.parseInt(m.group(5)), m.group(6) == null ? 0 : Integer.parseInt(m.group(6)), m.group(7) == null ? "" : m.group(7), day);
        }
        String[] dated = toDate(t, LocalDate.now());
        if (dated != null) return dated;
        m = AT.matcher(t);
        String which;
        int g;
        if (m.matches()) {
            String c = VoiceCommand.clock(m.group(1), m.group(2), m.group(3));
            if (c == null) return null;
            which = "at:" + c + (m.group(3) == null ? ";12h" : "");
            g = 4;
        } else {
            m = ABOUT.matcher(t);
            if (!m.matches()) { m = NAMED.matcher(t); if (!m.matches() && !(m = BARE.matcher(t)).matches()) return null; }
            which = m.group(1).isEmpty() ? "*" : m.group(1).trim(); // "move my reminder to 6": the only one there is
            g = 2;
        }
        int h = Integer.parseInt(m.group(g + 1));
        int mi = m.group(g + 2) == null ? 0 : Integer.parseInt(m.group(g + 2));
        return made(which, h, mi, m.group(g + 3) == null ? "" : m.group(g + 3).replace(" ", ""), m.group(g) != null || m.group(g + 4) != null ? "1" : "0");
    }

    private static String[] made(String which, int h, int mi, String ap, String day) {
        if (h > 23 || mi > 59 || !ap.isEmpty() && (h == 0 || h > 12)) return null;
        return new String[]{"INFO", "moto14:remmove", which + "|" + String.format(java.util.Locale.ROOT, "%02d:%02d", h, mi) + "|" + ap + "|" + day};
    }

    /**
     * The new time. With AM or PM (or a 24-hour clock) that hour; without, the half of the day the reminder was already in
     * when that time is still ahead, else the next one ahead ("tomorrow at 9" is 9 AM, "tomorrow at 4" 4 PM). "Tomorrow"
     * means tomorrow; otherwise the reminder's own day,
     * or the next day when that time has passed.
     */
    static long newAt(long oldAt, String hhmm, String ap, boolean tomorrow, long now) {
        String[] p = hhmm.split(":");
        int h = Integer.parseInt(p[0]), mi = Integer.parseInt(p[1]);
        List<Integer> hours = new ArrayList<>();
        if ("pm".equals(ap)) hours.add(h % 12 + 12);
        else if ("am".equals(ap)) hours.add(h % 12);
        else if (h > 12) hours.add(h);
        else if (tomorrow) hours.add(h >= 7 && h <= 11 ? h : h % 12 + 12); // "tomorrow at 9": the morning; "tomorrow at 4": the afternoon
        else {
            Calendar o = Calendar.getInstance(); o.setTimeInMillis(oldAt);
            boolean wasPm = o.get(Calendar.HOUR_OF_DAY) >= 12;
            int am = h % 12, pm = h % 12 + 12;
            hours.add(wasPm ? pm : am); hours.add(wasPm ? am : pm);
        }
        Calendar day = Calendar.getInstance();
        day.setTimeInMillis(tomorrow ? now : Math.max(now, oldAt));
        if (tomorrow) day.add(Calendar.DAY_OF_MONTH, 1);
        for (int add = 0; add < 2; add++) {
            for (int hour : hours) {
                Calendar c = (Calendar) day.clone();
                c.add(Calendar.DAY_OF_MONTH, add);
                c.set(Calendar.HOUR_OF_DAY, hour); c.set(Calendar.MINUTE, mi); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
                if (c.getTimeInMillis() > now) return c.getTimeInMillis();
            }
            if (tomorrow) break;
        }
        return -1;
    }

    /** The one-time reminders ahead that the words or the time point to. */
    static List<JSONObject> find(List<JSONObject> reminders, String which, long now) {
        List<JSONObject> hits = new ArrayList<>();
        if (which.startsWith("at:")) {
            String[] w = which.split(";");
            for (JSONObject o : Reminders.atTimeAnyDay(reminders, w[0], w.length > 1 ? "12h" : "", now)) hits.add(o);
        } else {
            for (JSONObject o : reminders) if (o != null && o.optLong("at") > now && (which.equals("*") || Reminders.matches(o.optString("text"), which))) hits.add(o);
        }
        return hits;
    }

    /** The owner's reminders, repeating ones too. */
    static List<JSONObject> mine(android.content.Context c) {
        org.json.JSONArray a = AutomationStore.all(c);
        List<JSONObject> mine = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (AutomationStore.isReminder(o)) mine.add(o); }
        return mine;
    }

    static void run(WakeWordService s, String heard, String payload, Runnable done) {
        String[] p = payload.split("\\|", -1);
        long now = System.currentTimeMillis();
        List<JSONObject> hits = find(mine(s), p[0], now);
        if (hits.isEmpty()) { s.remember(heard, "no reminder to move"); s.say("Boss, I didn't find that reminder. Say: what are my reminders.", done); return; }
        if (hits.size() > 1) { ReminderWhich.ask(s, heard, hits, false, done, one -> move(s, heard, one.get(0), p, done)); return; }
        move(s, heard, hits.get(0), p, done);
    }

    private static void move(WakeWordService s, String heard, JSONObject one, String[] p, Runnable done) {
        long now = System.currentTimeMillis();
        String only = p.length > 4 ? p[4] : "";
        try {
            if (!Reminders.repeating(one)) { save(s, heard, "reminder moved", once(one, p, now), "It's set for ", now, done); return; }
            if (p[3].equals("1") && !only.equals("always") && today(one, now)) {
                s.remember(heard, "repeating reminder not moved: it rings today first");
                s.say("Boss, your reminder " + Reminders.about(one.optString("text")) + " still rings today, " + Reminders.when(one.optLong("at"), "none", now).replaceFirst("today ", "") + ". Ask me again after that.", done);
                return;
            }
            boolean once = only.equals("once") || p[3].startsWith("on:") || p[3].startsWith("by:") && !only.equals("always") || p[3].equals("1") && !only.equals("always");
            JSONObject moved = once ? once(one, p, now) : always(one, p, now, TimeZone.getDefault());
            if (once || moved == null) {
                save(s, heard, moved == null ? "repeating reminder not moved" : "reminder moved once", moved, "Just this once, it rings ", now, done);
                return;
            }
            String was = Reminders.when(one.optLong(ClockTimes.INSTEAD, one.optLong("at")), one.optString("repeat"), now), will = Reminders.when(moved.optLong("at"), moved.optString("repeat"), now);
            if (only.equals("always")) { save(s, heard, "repeating reminder changed", moved, "It rings ", now, done); return; }
            s.say("Boss, your reminder " + Reminders.about(one.optString("text")) + " rings " + was + ". Should it ring " + will + " from now on?", () -> s.listen(r -> {
                List<String> said = (List<String>) r;
                try {
                    if (justOnce(said)) { save(s, heard, "reminder moved once", once(one, p, now), "Just this once, it rings ", now, done); return; }
                } catch (JSONException e) { failed(s, e, done); return; }
                if (!OrganizerCommands.yes(said)) { s.remember(heard, "repeating reminder kept"); s.say("Okay Boss, I left it as it was.", done); return; }
                save(s, heard, "repeating reminder changed", moved, "It rings ", now, done);
            }));
        } catch (JSONException e) { failed(s, e, done); }
    }

    private static void failed(WakeWordService s, JSONException e, Runnable done) { ErrorLog.ignored("ReminderMove.run", e); s.say("Boss, I couldn't move it.", done); }

    private static void save(WakeWordService s, String heard, String note, JSONObject moved, String how, long now, Runnable done) {
        s.remember(heard, moved == null ? "reminder not moved" : note);
        if (moved == null) { s.say("Boss, I can't move that reminder that way. Delete it and set a new one.", done); return; }
        AutomationStore.put(s, moved);
        s.say("Moved your reminder " + Reminders.about(moved.optString("text")) + ". " + how + Reminders.when(moved.optLong("at"), how.startsWith("Just") ? "none" : moved.optString("repeat", "none"), now).replaceFirst("^on (?=\\d)", "") + ", Boss.", done); // "It's set for 10 January"
    }

    private static final Pattern JUST_ONCE = Pattern.compile("(?:no )?(?:just |only |sirf |bas )?(?:this time|this once|once|today|tomorrow|aaj|kal|ek baar|ee sari|ivala|repu)(?: only| ke liye| matrame)?");

    /** "Just this once" as the answer to "from now on?". */
    static boolean justOnce(List<String> said) {
        if (said != null) for (String w : said) if (JUST_ONCE.matcher(w.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z ]", "").trim()).matches()) return true;
        return false;
    }

    /** One ring at the new time: all of a one-time reminder, or only the next ring of a repeating one. Null when it can't be. Plain Java. */
    static JSONObject once(JSONObject one, String[] p, long now) throws JSONException {
        long old = one.optLong("at"), at;
        boolean repeats = Reminders.repeating(one);
        if (repeats && Intervals.minutes(one.optString("repeat")) > 0) return null;
        TimeZone tz = TimeZone.getDefault();
        if (p[3].startsWith("by:")) at = old + Integer.parseInt(p[3].substring(3)) * 60_000L; // "by 1 hour"
        else if (p[3].contains(":") || (repeats || p[1].isEmpty()) && p[3].equals("1")) { // another day: its own clock time there unless one was said
            LocalDate today = ReminderSkip.date(now, tz), d = p[3].equals("1") ? today.plusDays(1) : day(p[3], today);
            int[] hm = hour(ClockTimes.clockOf(one.optLong(ClockTimes.INSTEAD, old), tz), p[1], p[2]);
            at = d.atTime(hm[0], hm[1]).atZone(tz.toZoneId()).toInstant().toEpochMilli();
            if (at <= now) at = p[3].equals("1") ? at : day(p[3], today.plusDays(1)).atTime(hm[0], hm[1]).atZone(tz.toZoneId()).toInstant().toEpochMilli();
        } else at = newAt(old, p[1], p[2], p[3].equals("1"), now);
        if (at <= now) return null;
        JSONObject moved = new JSONObject(one.toString()).put("at", at);
        if (!repeats) return moved;
        return moved.put(ClockTimes.INSTEAD, one.optLong(ClockTimes.INSTEAD, old)); // the ring this one stands in for
    }

    /** It still has to ring today, so "tomorrow" can't be its next ring. */
    private static boolean today(JSONObject o, long now) { return ReminderSkip.date(o.optLong("at"), TimeZone.getDefault()).equals(ReminderSkip.date(now, TimeZone.getDefault())); }

    /** The repeating reminder with its new clock time and day from now on, or null when its repeat has no such day. Plain Java. */
    static JSONObject always(JSONObject one, String[] p, long now, TimeZone tz) throws JSONException {
        String repeat = one.optString("repeat");
        if (Intervals.minutes(repeat) > 0) return null;
        JSONObject moved = new JSONObject(one.toString());
        ClockTimes.ensure(moved, tz);
        int[] hm = hour(moved.optString(ClockTimes.CLOCK), p[1], p[2]);
        String clock = String.format(java.util.Locale.ROOT, "%02d:%02d", hm[0], hm[1]);
        moved.put(ClockTimes.CLOCK, clock);
        moved.remove(ClockTimes.INSTEAD);
        if (p[3].startsWith("by:")) {
            int at = (hm[0] * 60 + hm[1] + Integer.parseInt(p[3].substring(3)) % 1440 + 1440) % 1440;
            if (Integer.parseInt(p[3].substring(3)) % 1440 == 0) return null; // "by a day, always"
            moved.put(ClockTimes.CLOCK, String.format(java.util.Locale.ROOT, "%02d:%02d", at / 60, at % 60));
        } else if (p[3].startsWith("wd:")) {
            if (!repeat.equals("weekly")) return null;
            moved.put(ClockTimes.WEEKDAY, Integer.parseInt(p[3].substring(3)));
        } else if (p[3].startsWith("dom:")) {
            if (!repeat.startsWith("monthly:")) return null;
            moved.put("repeat", "monthly:" + p[3].substring(4));
        } else {
            // Same day as its next ring, so one that has already rung today doesn't ring again today.
            LocalDate day = ReminderSkip.date(one.optLong(ClockTimes.INSTEAD, one.optLong("at")), tz);
            long at = day.atTime(hm[0], hm[1]).atZone(tz.toZoneId()).toInstant().toEpochMilli();
            if (at > now) return moved.put("at", at);
        }
        long next = ClockTimes.nextFor(moved, now, tz);
        return next <= 0 ? null : moved.put("at", next); // null: past its last day
    }

    private static LocalDate day(String said, LocalDate from) {
        if (said.startsWith("on:")) return LocalDate.parse(said.substring(3));
        int n = Integer.parseInt(said.substring(said.indexOf(':') + 1));
        return said.startsWith("wd:") ? from.with(java.time.temporal.TemporalAdjusters.nextOrSame(java.time.DayOfWeek.of(n))) : MoreRepeats.onThe(n, from);
    }

    /** {hour, minute}: with AM or PM that hour; without, the one nearer to its clock time now (11 AM to "1" is 1 PM). No time said keeps the old one. */
    static int[] hour(String was, String hhmm, String ap) {
        int wasH = Integer.parseInt(was.substring(0, 2)), wasM = Integer.parseInt(was.substring(3));
        if (hhmm.isEmpty()) return new int[]{wasH, wasM};
        int h = Integer.parseInt(hhmm.substring(0, 2)), mi = Integer.parseInt(hhmm.substring(3)), am = h % 12, pm = am + 12;
        if (h == 0 || h > 12) return new int[]{h, mi};
        boolean later = ap.isEmpty() ? Math.abs(pm * 60 + mi - wasH * 60 - wasM) <= Math.abs(am * 60 + mi - wasH * 60 - wasM) : ap.equals("pm");
        return new int[]{later ? pm : am, mi};
    }
}
