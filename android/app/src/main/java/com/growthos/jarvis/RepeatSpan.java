package com.growthos.jarvis;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.TimeZone;
import java.util.function.Function;
import org.json.JSONObject;

/**
 * The first and the last day of a repeating reminder: "remind me every day for 5 days to take antibiotics", "every Monday
 * until March", "every day from tomorrow at 9", "kal se roz 8 baje", "5 rojula varaku roju". Those words went into the
 * reminder's own words, so it started at once and never ended. The days are kept in the command's "when" ("from:2027-01-01
 * last:2027-01-05"), and the last one in the saved reminder ({@link #LAST}), which {@link ClockTimes#nextFor} never goes past.
 * Plain Java (unit-tested).
 */
final class RepeatSpan {
    private RepeatSpan() { }

    /** The last day a saved reminder rings, like "2027-03-01". */
    static final String LAST = "last";

    private static final Pattern ASKED = Pattern.compile("\\b(?:remind|reminder|yaad|gurth?u)\\b");
    private static final Pattern HINT = Pattern.compile("\\b(?:until|till|til|upto|up to|for|from|between|start|starting|begin|beginning|tak|varaku|varuku|daaka|daka|paatu|patu|nunchi|nundi|se|din|days|rojulu|rojula|liye)\\b|\\b(?:every ?day|daily) tomorrow\\b|\\b(?:this|the whole|is|iss|ee) (?:week|month|year|hafte|mahine|vaa?ram|nela)\\b");

    private static final String MONTH = "(" + LaterDay.MONTH_WORDS + ")";
    private static final Pattern TODAY = Pattern.compile("^(?:today|tonight|aaj|ivala|ivvala|ee ?roju)\\b(?!')"), TOMORROW = Pattern.compile("^(?:tomorrow|tmrw|kal|repu|repati)\\b(?!')"),
            PERIOD_END = Pattern.compile("^(?:the )?(?:end of|last day of) (?:the |this )?(week|month|year)\\b|^(?:is |ee |the |this )?(week|month|year|hafte|mahine|saal|vaaram|nela|samvatsaram) (?:ke )?(?:end|ends|aakhri?|akhri?|aakhir|akhir|chivari|aakhari|akhari)\\b"),
            NEXT = Pattern.compile("^(?:the )?(?:next|coming|agle|agla|agli|vac+h+e) (week|month|year|hafte|hafta|mahine|mahina|saal|vaa?ram|nela|samvatsaram)\\b"),
            MONTH_END = Pattern.compile("^(?:the )?end of " + MONTH + "\\b|^" + MONTH + " (?:ke )?(?:end|aakhri?|aakhir|akhir|chivari|chivara)\\b"), MONTH_ONLY = Pattern.compile("^" + MONTH + "\\b(?! \\d)(?: month)?"),
            WEEKEND = Pattern.compile("^(?:the |this )?weekend\\b"), NEW_YEAR = Pattern.compile("^(?:the )?new year\\b");

    private static final Pattern UNTIL = Pattern.compile("\\b(?:until|till|til|upto|up to)\\s+"), FROM = Pattern.compile("\\b(?:(?:starting|beginning|start|begin|effective)\\s+(?:from\\s+|on\\s+)?|from\\s+)"), TO = Pattern.compile("^\\s+(?:to|through|and|until|till|upto)\\s+"),
            BETWEEN = Pattern.compile("\\bbetween\\s+"), DAILY_FROM = Pattern.compile("\\b(?:every ?day|daily)\\s+(tomorrow)\\b");
    private static final Pattern FOR = Pattern.compile("\\bfor\\s+(?:the\\s+)?(?:next\\s+|coming\\s+|whole\\s+|entire\\s+)?" + LaterDay.COUNT + "\\s+(days?|weeks?|months?|years?)\\b|\\bfor\\s+(?:the\\s+)?(?:next|coming)\\s+(week|month|year)\\b");
    private static final Pattern EACH_DAY = Pattern.compile("\\b(?:next|coming)\\b"), TAKEN = Pattern.compile("\\b(?:to|about) (?:(?:take|have|do|drink|use|apply|go for|go to) (?:my |the |a |an |some )?)?(?:medicines?|tablets?|pills?|syrup|antibiotics?|vitamins?|drops|capsules?|injections?|exercises?|workout|gym|walk|walking|run|running|yoga|study|practice|practise|meditate|meditation|water|insulin|steam)\\s*$");
    /** "every day this week", "is hafte roz", "ee nela antha roju". */
    private static final Pattern PERIOD = Pattern.compile("\\b(?:for\\s+|during\\s+)?(?:the\\s+rest\\s+of\\s+)?(?:this|the\\s+whole)\\s+(week|month|year)\\b|\\b(?:is|iss|ee)\\s+(hafte|mahine|vaa?ram|nela)(?:\\s+(?:antha|bhar|lo|mein|me))?\\b");
    /** "5 din tak", "agle 5 din", "5 rojula paatu"; "5 rojulu" alone counts only next to "roju" or "every day". */
    private static final Pattern COUNTED = Pattern.compile("(?<![a-z\\d])(agle\\s+|agla\\s+|next\\s+|vac+h+e\\s+)?" + LaterDay.COUNT + "\\s+(din|dino|dinon|hafta|hafte|hafton|mahina|mahine|mahino|mahinon|roju|rojulu|rojula|vaa?ram|vaa?raalu|vaa?raala|nela|nelalu|nelala|days|weeks|months)(\\s+(?:tak|ke\\s+liye|varaku|varuku|paatu|patu|daaka|daka))?(?![a-z\\d])"
            + "(?!\\s+(?:baad|ke\\s+baad|tarvata|taruvata|mein|me|lo|mundu|pehle|pahle|ki|ku|ko|okasari|ayyaka|aagi|chhod|chhodke|vidichi|marchi|vadili|before|after|later)\\b)");
    private static final Pattern HOW_OFTEN = Pattern.compile("(?:every|each|har|prati|prathi|once in|after|in|for)\\s+(?:the\\s+)?$");
    private static final Pattern TILL_IN = Pattern.compile("^\\s+(?:tak|varaku|varuku|daaka|daka)\\b"), SINCE_IN = Pattern.compile("^\\s+(?:se|nunchi|nundi|nunchee)\\b");
    private static final Pattern TILL_ANY = Pattern.compile("\\s(?:tak|varaku|varuku|daaka|daka)\\b"), SINCE_ANY = Pattern.compile("\\s(?:se|nunchi|nundi|nunchee)\\b");
    private static final Pattern IN_TASK = Pattern.compile("^(?:please )?remind me\\b.*?\\b(?:to|about|that)\\s+\\S.*\\s$");

    /** "every 2 hours": these can end at a time of the day, or after some hours. */
    private static final Pattern HOURLY = Pattern.compile("\\b(?:every|each|har|prati|prathi|prathee)\\s+(?:[a-z0-9]+\\s+){0,2}(?:hours?|hrs?|minutes?|mins?|minat|ghante?|ghanta|ganta(?:ku|laku|laki|la)?|nimish[a-z]*)\\b|\\bhourly\\b");
    private static final Pattern UNTIL_CLOCK = Pattern.compile("\\b(?:until|till|til|upto|up\\s+to)\\s+(\\d{1,2}(?:[:. ]\\d{2})?)\\s*(am|pm|o'?clock)?(?![a-z\\d])(?:\\s+(?:in\\s+the\\s+(morning|afternoon|evening)|at\\s+(night)))?|(?<![a-z\\d])(?:(subah|udayam|shaam|sham|sayantram|saayantram|raat|ratri|raatri)\\s+)?(\\d{1,2}(?:[: ]\\d{2})?)\\s+(?:(?:baje|gantala|gantalu)\\s+)?(?:tak|varaku|varuku)\\b");
    private static final Pattern FOR_HOURS = Pattern.compile("\\bfor\\s+(?:the\\s+)?(?:next\\s+)?" + LaterDay.COUNT + "\\s+(hours?|hrs?|minutes?|mins?)\\b|(?<![a-z\\d])" + LaterDay.COUNT + "\\s+(ghante?|ghanta|gantalu|gantala|minat|nimishalu|nimishala)\\s+(?:tak|ke\\s+liye|varaku|paatu|patu)\\b");

    /** Where a day said in the sentence ends, and the day: as the first day of something, and as the last. */
    private static final class At {
        final int end;
        final LocalDate first, last;
        At(int end, LocalDate first, LocalDate last) { this.end = end; this.first = first; this.last = last; }
    }

    /** The day said right here ("tomorrow", "5 january", "march", "the end of the month", "somvar"), or null. */
    private static At at(String t, int pos, LocalDate today) {
        String s = t.substring(pos);
        Matcher m;
        if ((m = TODAY.matcher(s)).find()) return one(pos + m.end(), today);
        if ((m = TOMORROW.matcher(s)).find()) return one(pos + m.end(), today.plusDays(1));
        if ((m = PERIOD_END.matcher(s)).find()) return one(pos + m.end(), end(m.group(1) != null ? m.group(1) : m.group(2), today));
        if ((m = NEXT.matcher(s)).find()) {
            char u = unit(m.group(1));
            LocalDate next = u == 'w' ? today.with(TemporalAdjusters.next(java.time.DayOfWeek.MONDAY)) : u == 'm' ? today.withDayOfMonth(1).plusMonths(1) : today.withDayOfYear(1).plusYears(1);
            return new At(pos + m.end(), next, u == 'w' ? today.plusWeeks(1) : next);
        }
        if ((m = MONTH_END.matcher(s)).find()) { YearMonth month = month(m.group(1) != null ? m.group(1) : m.group(2), today); return one(pos + m.end(), month.atEndOfMonth()); }
        if ((m = WEEKEND.matcher(s)).find()) return new At(pos + m.end(), today.with(TemporalAdjusters.nextOrSame(java.time.DayOfWeek.SATURDAY)), today.with(TemporalAdjusters.nextOrSame(java.time.DayOfWeek.SUNDAY)));
        if ((m = NEW_YEAR.matcher(s)).find()) return one(pos + m.end(), today.withDayOfYear(1).plusYears(1));
        LaterDay.Day d = LaterDay.find(t, today, pos);
        if (d != null && d.start == pos && d.date != null) return new At(d.end, d.date, d.weekday && d.date.equals(today) ? d.date.plusDays(7) : d.date);
        if ((m = MONTH_ONLY.matcher(s)).find()) {
            YearMonth month = month(m.group(1), today);
            return new At(pos + m.end(), month.equals(YearMonth.from(today)) ? today : month.atDay(1), month.equals(YearMonth.from(today)) ? month.atEndOfMonth() : month.atDay(1)); // "until march": the 1st, which is said back
        }
        return null;
    }

    private static At one(int end, LocalDate d) { return new At(end, d, d); }

    private static LocalDate end(String period, LocalDate today) {
        char u = unit(period);
        return u == 'w' ? today.with(TemporalAdjusters.nextOrSame(java.time.DayOfWeek.SUNDAY)) : u == 'm' ? today.withDayOfMonth(today.lengthOfMonth()) : today.withDayOfYear(today.lengthOfYear());
    }

    private static YearMonth month(String word, LocalDate today) {
        String[] months = LaterDay.MONTHS;
        for (int i = 0; i < 12; i++) if (word.matches(months[i])) { YearMonth m = YearMonth.of(today.getYear(), i + 1); return m.isBefore(YearMonth.from(today)) ? m.plusYears(1) : m; }
        return YearMonth.from(today);
    }

    private static char unit(String w) {
        return w.matches("(?:week|hafte|hafta|hafton|vaa?r).*") ? 'w' : w.matches("(?:month|mah|nela).*") ? 'm' : w.matches("(?:year|saal|samv).*") ? 'y' : 'd';
    }

    static LocalDate plus(LocalDate d, int n, char unit) { return unit == 'd' ? d.plusDays(n) : unit == 'w' ? d.plusWeeks(n) : unit == 'm' ? d.plusMonths(n) : d.plusYears(n); }

    /** A sentence with its first and last day taken out. n and unit: "for 5 days", counted from the first ring. */
    private static final class Cut {
        String rest;
        LocalDate from, last;
        int n;
        char unit;
        /** For one every few minutes or hours: when it ends, in milliseconds. */
        long end;
        /** Every day is meant though it wasn't said ("remind me for 5 days to ..."); the last day stands inside the task, so it may belong to it. */
        boolean daily, inTask;

        void out(int start, int end) { inTask |= IN_TASK.matcher(rest.substring(0, start)).matches(); rest = VoicePatterns.oneSpace(rest.substring(0, start) + " " + rest.substring(end)).replace(" , ", " ").trim(); }
    }

    private static Cut cut(String t, LocalDate today, long now) {
        Cut c = new Cut();
        c.rest = t;
        boolean english = t.contains("remind me");
        int[] week = MoreRepeats.range(t); // "from monday to friday": days of the week
        Matcher m;
        At a = null;
        int start = -1;
        if ((m = DAILY_FROM.matcher(c.rest)).find()) { start = m.start(1); a = at(c.rest, start, today); }
        for (m = FROM.matcher(c.rest); a == null && m.find(); ) if (week == null || m.end() < week[0] || m.start() >= week[1]) { a = at(c.rest, m.end(), today); start = m.start(); }
        if (a == null && (m = BETWEEN.matcher(c.rest)).find()) { a = at(c.rest, m.end(), today); start = m.start(); if (a != null && !TO.matcher(c.rest.substring(a.end)).find()) a = null; }
        for (int i = SINCE_ANY.matcher(c.rest).find() ? 0 : -1; a == null && i >= 0 && i < c.rest.length(); i = next(c.rest, i)) {
            At x = week != null && i >= week[0] && i < week[1] ? null : at(c.rest, i, today);
            if (x == null || !(m = SINCE_IN.matcher(c.rest.substring(x.end))).find()) continue;
            a = new At(x.end + m.end(), x.first, x.last);
            start = i;
        }
        if (a != null) {
            c.from = a.first;
            int end = a.end;
            At to = (m = TO.matcher(c.rest.substring(a.end))).find() ? at(c.rest, a.end + m.end(), c.from) : null; // "from 5 january to 10 january"
            if (to != null && to.last.isAfter(c.from)) { c.last = to.last; end = to.end; }
            c.daily = !english || !IN_TASK.matcher(c.rest.substring(0, start)).matches();
            c.out(start, end);
            week = MoreRepeats.range(c.rest);
        }
        LocalDate base = c.from == null ? today : c.from;
        if (c.last == null && HOURLY.matcher(c.rest).find()) {
            if ((m = FOR_HOURS.matcher(c.rest)).find()) {
                boolean en = m.group(1) != null;
                c.end = now + LaterDay.count(m.group(en ? 1 : 3)) * (m.group(en ? 2 : 4).matches("h.*|g.*") ? 3_600_000L : 60_000L);
                c.out(m.start(), m.end());
            } else if ((m = UNTIL_CLOCK.matcher(c.rest)).find()) {
                boolean en = m.group(1) != null;
                String half = m.group(2) == null || m.group(2).startsWith("o") ? "" : " " + m.group(2), part = en ? m.group(3) != null ? m.group(3) : m.group(4) : m.group(5);
                String at = AskUnclear.clock((en ? m.group(1) : m.group(6)) + half, part);
                String[] soon = at == null ? null : Reminders.today("remind me at " + at + " to stop");
                c.end = soon == null ? 0 : Reminders.todayAt(soon[0], soon[2], now);
                if (c.end > now) c.out(m.start(), m.end()); else c.end = 0;
            }
            if (c.end > 0) return c;
        }
        for (m = FOR.matcher(c.rest); c.last == null && c.n == 0 && m.find(); ) {
            int n = m.group(1) == null ? 1 : LaterDay.count(m.group(1));
            char u = unit(m.group(1) == null ? m.group(3) : m.group(2));
            if (n < 1 || n == 1 && u == 'd') continue;
            boolean each = EACH_DAY.matcher(m.group()).find() || u == 'd' && TAKEN.matcher(c.rest.substring(0, m.start())).find(); // "to take tablets for (the next) 5 days": every day, not a hall booked for 3 days
            c.n = n; c.unit = u; c.daily |= each || !IN_TASK.matcher(c.rest.substring(0, m.start())).matches();
            c.out(m.start(), m.end());
            c.inTask &= !each;
            break;
        }
        if (c.last == null && c.n == 0 && (m = PERIOD.matcher(c.rest)).find() && !IN_TASK.matcher(c.rest.substring(0, m.start())).matches() && OFTEN.matcher(c.rest).find()) { c.last = end(m.group(1) != null ? m.group(1) : m.group(2), base); c.out(m.start(), m.end()); }
        for (m = COUNTED.matcher(c.rest); c.last == null && c.n == 0 && m.find(); ) {
            if (HOW_OFTEN.matcher(c.rest.substring(0, m.start())).find()) continue; // "har 5 din"
            int n = LaterDay.count(m.group(2));
            boolean said = m.group(1) != null || m.group(4) != null;
            if (n < 2 && unit(m.group(3)) == 'd' || !said && (english || !OFTEN.matcher(c.rest).find())) continue;
            c.n = n; c.unit = unit(m.group(3)); c.daily |= said && (!english || !IN_TASK.matcher(c.rest.substring(0, m.start())).matches());
            c.out(m.start(), m.end());
            break;
        }
        for (m = UNTIL.matcher(c.rest); c.last == null && c.n == 0 && m.find(); ) {
            if (week != null && m.start() >= week[0] && m.start() < week[1]) continue;
            At x = at(c.rest, m.end(), base);
            if (x == null) continue;
            c.last = x.last; c.daily |= !IN_TASK.matcher(c.rest.substring(0, m.start())).matches();
            c.out(m.start(), x.end);
            break;
        }
        for (int i = TILL_ANY.matcher(c.rest).find() ? 0 : -1; c.last == null && c.n == 0 && i >= 0 && i < c.rest.length(); i = next(c.rest, i)) {
            At x = week != null && i >= week[0] && i < week[1] ? null : at(c.rest, i, base);
            if (x == null || !(m = TILL_IN.matcher(c.rest.substring(x.end))).find()) continue;
            c.last = x.last;
            c.out(i, x.end + m.end());
            break;
        }
        return c.from == null && c.last == null && c.n == 0 ? null : c;
    }

    /** Said to come back: with it "5 rojulu" is how long, not a part of the task. */
    private static final Pattern OFTEN = Pattern.compile("\\b(?:every|each|daily|har|roz|rozana|roju|prati|prathi)\\b");

    /** The start of the next word, or -1. */
    private static int next(String t, int i) { int s = t.indexOf(' ', i); return s < 0 ? -1 : s + 1; }

    /**
     * The repeating reminder with its first and last day, or null when the sentence has none (or the days belong to what to
     * do: "remind me every month to book the hall for 3 days"). reader: reads the sentence without those words.
     */
    static VoiceCommand read(String t, LocalDate today, Function<String, VoiceCommand> reader) {
        if (t.length() > 170 || !ASKED.matcher(t).find() || !HINT.matcher(t).find()) return null;
        TimeZone tz = TimeZone.getDefault();
        long now = today.equals(LocalDate.now()) ? System.currentTimeMillis() : today.atStartOfDay(tz.toZoneId()).toInstant().toEpochMilli();
        Cut c = cut(t, today, now);
        if (c == null) return null;
        boolean english = c.rest.contains("remind me");
        if (c.from != null) c.rest = onItsDay(c.rest, c.from, english);
        VoiceCommand v = reader.apply(c.rest);
        if (v != null && v.type == VoiceCommand.Type.INFO && v.target.startsWith("handy:every:")) { // "every 2 hours until 8 pm"
            LocalDate last = c.n > 0 ? plus(c.from == null ? today : c.from, c.n, c.unit).minusDays(1) : c.last;
            return c.end == 0 && last == null ? null : new VoiceCommand(v.type, v.target + (c.end > 0 ? " end:" + c.end : " last:" + last), v.message);
        }
        if (c.end > 0) return null;
        if (!repeats(v)) {
            if (!c.daily) return null;
            String every = english ? Pattern.replaceFirst(c.rest, "\\bremind me\\b", "remind me every day") : c.rest.contains("reminder") ? Pattern.replaceFirst(c.rest, "\\breminder\\b", "reminder every day") : (c.rest.contains("gurt") ? "roju " : "roz ") + c.rest;
            if (!repeats(v = reader.apply(every))) return null;
        }
        String spec = v.target;
        if (c.from != null && spec.startsWith("each")) spec = spec.replaceFirst(":\\S+", ":" + c.from);
        LocalDate first = ReminderSkip.date(first(spec, c.from, now, tz), tz), last = c.n > 0 ? plus(first, c.n, c.unit).minusDays(1) : c.last;
        if (last != null) {
            if (last.isBefore(first)) return null;
            LocalDate second = ReminderSkip.date(first(spec, first.plusDays(1), 0, tz), tz);
            if (c.inTask && second.isAfter(last)) return null; // it would ring only once: "to book the hall for 3 days"
        }
        VoiceCommand r = new VoiceCommand(v.type, spec, v.message);
        boolean later = c.from != null && c.from.isAfter(today);
        r.when = (later ? "from:" + c.from : "") + (last == null ? "" : (later ? " " : "") + "last:" + last);
        return r;
    }

    private static final Pattern WEEKLY = Pattern.compile("\\b(?:(every|each) week|(weekly)|(har|prati|prathi) (?:hafte|hafta|vaa?ram))\\b"), MONTHLY = Pattern.compile("\\b(?:(every|each) month|(monthly)|(har) (?:mahine|mahina)|(prati|prathi) nela)\\b(?! (?:on|\\d))"), YEARLY = Pattern.compile("\\b(?:every|each) year\\b(?! on)");
    private static final Pattern A_DAY = Pattern.compile("\\b(?:" + MoreRepeats.ANY_DAY + "|\\d{1,2}(?:st|nd|rd|th)|\\d{1,2} " + LaterDay.DATE_WORD + "|last day)\\b");

    /** "every week starting next monday" is every Monday, "every month from 5 january" the 5th of every month. */
    private static String onItsDay(String t, LocalDate from, boolean english) {
        if (A_DAY.matcher(t).find()) return t;
        String day = from.getDayOfWeek().name().toLowerCase(java.util.Locale.ROOT);
        int d = from.getDayOfMonth();
        t = WEEKLY.matcher(t).replaceFirst(english ? "every " + day : "$3 " + day + " ko");
        t = YEARLY.matcher(t).replaceFirst("every year on " + d + " " + from.getMonth().name().toLowerCase(java.util.Locale.ROOT));
        return MONTHLY.matcher(t).replaceFirst(english ? "every month on the " + ReminderDates.nth(d) : "har mahine " + d + " tarikh ko");
    }

    private static boolean repeats(VoiceCommand v) { return v != null && v.type == VoiceCommand.Type.REMINDER_PLAN && !Reminders.repeatOf(v.target).equals("none"); }

    private static final Pattern SENDS = Pattern.compile("^(?:please )?(?:send|schedule|message|msg|text|whatsapp|wish|every|daily)\\b|\\b(?:bhejo|bhejna|bhej do|bhej dena|pampu|pampandi|pampinchu)$"), SAYING = Pattern.compile("\\s(?:saying|that|ani|ki) "), EACH_DAY_FIRST = Pattern.compile("^(?:har roz|har din|rozana|roz|(?:prathi |prati )?roju|daily|every ?day) (.+)$");

    /** "send good morning to amma every day at 7 am for 5 days", "priya ko 5 din tak roz good morning bhejo": the repeating message with its first and last day in its time ("daily 07:00 last:2027-01-04"), or null. */
    static VoiceCommand message(String t, LocalDate today, Function<String, VoiceCommand> reader) {
        if (t.length() > 170 || ASKED.matcher(t).find() || !SENDS.matcher(t).find() || !HINT.matcher(t).find()) return null;
        TimeZone tz = TimeZone.getDefault();
        long now = today.equals(LocalDate.now()) ? System.currentTimeMillis() : today.atStartOfDay(tz.toZoneId()).toInstant().toEpochMilli();
        Cut c = cut(t, today, now);
        if (c == null || c.end > 0 || !OFTEN.matcher(c.rest).find() && c.n == 0 && c.last == null) return null;
        Matcher words = SAYING.matcher(t), rest = SAYING.matcher(c.rest);
        if (words.find() && (!rest.find() || !t.substring(words.end()).equals(c.rest.substring(rest.end())))) return null; // the days are in what is said
        VoiceCommand v = reader.apply(c.rest);
        if (v == null || !(v.type == VoiceCommand.Type.SEND_LATER && RepeatingMessages.isRepeat(v.when))) {
            Matcher m = v != null && v.type == VoiceCommand.Type.SEND_MESSAGE ? EACH_DAY_FIRST.matcher(Reword12.plain(v.message)) : null;
            if (m != null && m.matches() && EndsInTime.wish(m.group(1))) { VoiceCommand each = new VoiceCommand(VoiceCommand.Type.SEND_LATER, v.target, m.group(1)); each.when = RepeatingMessages.spec("every day at " + SendWhen.usual(m.group(1))); v = each; }
            else if (!OFTEN.matcher(c.rest).find() && v != null && (v.type == VoiceCommand.Type.SEND_MESSAGE || v.type == VoiceCommand.Type.SEND_LATER) && EndsInTime.wish(Reword12.plain(v.message))) v = reader.apply("every day " + c.rest);
            else return null;
        }
        if (v == null || v.type != VoiceCommand.Type.SEND_LATER || !RepeatingMessages.isRepeat(v.when) || !EndsInTime.wish(Reword12.plain(v.message)) && !words.reset().find()) return null;
        LocalDate first = ReminderSkip.date(RepeatingMessages.first(v.when, c.from == null ? now : Math.max(now, c.from.atStartOfDay(tz.toZoneId()).toInstant().toEpochMilli() - 1)), tz), last = c.n > 0 ? plus(first, c.n, c.unit).minusDays(1) : c.last;
        if (last != null && last.isBefore(first)) return null;
        VoiceCommand r = new VoiceCommand(v.type, v.target, v.message);
        r.when = v.when + (c.from != null && c.from.isAfter(today) ? " from:" + c.from : "") + (last == null ? "" : " last:" + last);
        return r;
    }

    // ---------- what the command and the saved reminder carry ----------

    private static final Pattern KEPT = Pattern.compile("(from|last):(\\d{4}-\\d{2}-\\d{2})");

    /** {the first day, the last day} kept in a command's "when"; null for one that isn't there. */
    static LocalDate[] days(String when) {
        LocalDate[] d = new LocalDate[2];
        for (Matcher m = KEPT.matcher(when == null ? "" : when); m.find(); ) d[m.group(1).equals("from") ? 0 : 1] = LocalDate.parse(m.group(2));
        return d;
    }

    /** The first ring of this repeat after now, on or after its first day. */
    static long first(String spec, LocalDate from, long now, TimeZone tz) {
        return Reminders.next(spec, from == null ? now : Math.max(now, from.atStartOfDay(tz.toZoneId()).toInstant().toEpochMilli() - 1))[0];
    }

    /** " from tomorrow until Friday, 8 January", or "" for a command without such days. */
    static String words(VoiceCommand c, LocalDate today) {
        LocalDate[] d = days(c.when);
        String repeat = Reminders.repeatOf(c.target);
        return (d[0] == null || MoreRepeats.counted(repeat) || MonthlyReminder.is(repeat) && ReminderSkip.date(Reminders.next(c.target, System.currentTimeMillis())[0], TimeZone.getDefault()).equals(d[0]) ? "" : " from " + say(d[0], today)) + (d[1] == null ? "" : " until " + say(d[1], today));
    }

    /** For the list: " until Friday, 8 January", and ", from Monday, 4 January" while it has not begun. */
    static String note(JSONObject r, long now, TimeZone tz) {
        LocalDate today = ReminderSkip.date(now, tz), last = last(r);
        String repeat = r.optString("repeat");
        boolean later = !r.has(ClockTimes.INSTEAD) && !r.has(ReminderSkip.SKIP) && !MoreRepeats.counted(repeat) && ClockTimes.repeats(r) && Intervals.minutes(repeat) == 0;
        long next = later ? ClockTimes.nextFor(r, now, tz) : 0;
        LocalDate at = ReminderSkip.date(r.optLong("at"), tz);
        return (next > 0 && ReminderSkip.date(next, tz).isBefore(at) ? " from " + say(at, today) : "") + (last != null ? " until " + say(last, today) : r.optLong(END) > 0 ? " until " + Reminders.when(r.optLong(END), "none", now).replaceFirst("^today at ", "") : "");
    }

    /** When one every few hours ends, in milliseconds (0: it goes on, or ends with a day). */
    static final String END = "end";

    /** The last day it rings, or null when it goes on. */
    static LocalDate last(JSONObject r) {
        String d = r.optString(LAST, "");
        return Pattern.matches("\\d{4}-\\d{2}-\\d{2}", d) ? LocalDate.parse(d) : null;
    }

    /** True when a ring at this time is past its last day. */
    static boolean over(JSONObject r, long at, TimeZone tz) {
        LocalDate last = last(r);
        return last != null && ReminderSkip.date(at, tz).isAfter(last) || r.optLong(END) > 0 && at > r.optLong(END);
    }

    private static String say(LocalDate d, LocalDate today) { return d.equals(today) ? "today" : d.equals(today.plusDays(1)) ? "tomorrow" : LaterDay.name(d, today); }

    // ---------- "until my exam": which day is that? ----------

    private static final Pattern OPEN_END = Pattern.compile("^(?:until|till) (.+?) (?:to|about) .+$");

    /** "remind me every day until my exam to study": "Until which day, Boss?", or null. t = the sentence in small Latin letters. */
    static AskUnclear.Ask ask(String t, VoiceCommand c) {
        Matcher m = repeats(c) ? OPEN_END.matcher(c.message) : null;
        if (m == null || !m.matches() || !t.contains(m.group(1))) return null;
        final String event = m.group(1);
        return new AskUnclear.Ask("Until which day, Boss?") {
            @Override String complete(String answer) {
                String a = Reword12.plain(answer == null ? "" : answer).replaceFirst("^(?:until|till) ", "").replaceFirst("\\s+(?:tak|varaku)$", "");
                if (NO_END.matcher(a).matches()) return VoicePatterns.oneSpace(t.replaceFirst("(?:until|till) " + Pattern.quote(event), " ")).trim();
                At x = at(a, 0, LocalDate.now());
                if (x == null) return null;
                String[] month = LaterDay.name(x.last, LocalDate.now()).split("[, ]+");
                return t.replaceFirst("(?:until|till) " + Pattern.quote(event), "until " + x.last.getDayOfMonth() + " " + month[2].toLowerCase(java.util.Locale.ROOT) + " " + x.last.getYear());
            }
        };
    }

    private static final Pattern NO_END = Pattern.compile("(?:always|forever|no end|never|i don'?t know|don'?t know|not sure|pata nahi|teliyadu|hamesha|eppudu|every day|as long as i say)");

}
