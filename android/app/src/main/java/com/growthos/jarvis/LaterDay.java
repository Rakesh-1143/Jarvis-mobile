package com.growthos.jarvis;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;

/**
 * A day further away than tomorrow, in English, Hindi and Telugu: "on 28 december", "january 1 ki", "28th", "parso",
 * "ellundi", "3 din baad", "sunday ko", "agle somvar". Before, "send happy birthday to ravi on 28 december at 9 am" was
 * scheduled for tomorrow and "january 5 ki rent kattali gurthu cheyyi" was set for this evening.
 * <p>
 * Every rule for "tomorrow" is used as it is: the day is read as "tomorrow", and the real date is put in afterwards. A day
 * inside the words ("tell ravi the wedding is on 28 december") stays there. Pure Java (unit-tested).
 */
final class LaterDay {
    private LaterDay() { }

    static final String[] MONTHS = {"january|jan|janvari|janavari|janwari", "february|feb|farvari|pharvari|phibravari|februvari", "march|mar|maarch|marchi", "april|apr|aprail|aprel", "may|mai",
            "june|jun|joon", "july|jul|julai|joolai", "august|aug|agast|agastu|agasth", "september|sept|sep|sita[mn]bar|septembar", "october|oct|aktubar|aktoobar|oktobar", "november|nov|nava[mn]bar|nave[mn]bar", "december|dec|disa[mn]bar|dise[mn]bar|dicember|dishambar"};
    static final String MONTH_WORDS = String.join("|", MONTHS);
    private static final String MONTH = "(" + MONTH_WORDS + ")";
    private static final String NTH = "(\\d{1,2})(?:\\s?(?:st|nd|rd|th))?";
    private static final String YEAR = "(?:\\s+(20\\d{2}))?";
    /** No short forms: "sun" is "listen" in Hindi. */
    private static final String[] WEEK = {"monday|somvaa?r|somwaa?r|somavaa?ram", "tuesday|mangalvaa?r|mangalwaa?r|mangalavaa?ram", "wednesday|budhvaa?r|budhwaa?r|budhavaa?ram",
            "thursday|guruvaa?r|guruwaa?r|guruvaa?ram", "friday|shukravaa?r|shukrawaa?r|s(?:h)?ukravaa?ram", "saturday|shanivaa?r|shaniwaa?r|s(?:h)?anivaa?ram", "sunday|ravivaa?r|raviwaa?r|itvaa?r|itwaa?r|aa?divaa?ram"};
    static final String WEEK_WORDS = String.join("|", WEEK);
    private static final String WEEKDAY = "(" + WEEK_WORDS + ")";
    static final String COUNT = "(\\d{1,3}|an?|one|ek|okka|oka|two|do|rendu|three|teen|moodu|mudu|four|chaa?r|naa?lugu|five|paa?nch|aidu|six|che|aaru|seven|saat|edu|yedu|eight|aath|enimidi|nine|nau|tommidi|ten|das|padi)";
    private static final String AFTER = "(?:ke\\s+)?baad|tarvata|taruvata|tarvatha|taruvatha|tharvatha|taravata|later|from now|lo";
    private static final String KO = "(?:\\s+(?:ko|ki|ku|na|naadu|nadu|roju|ke din))?";

    /** "5 tarikh ko", "5 tareekhu", "5 tareekhuna", "5 thedi": without them "5 tareekhu loan emi kattali" rang at 5 in the morning. */
    static final String DATE_WORD = "(?:th?aa?r(?:ee|i)kh?u?(?:na|ki|ku|n)?|th?edh?(?:ee|i)(?:na|ki)?|date)";
    /** Named groups: which of the wordings it is. The words around the day ("on", "ko") go with it. */
    private static final Pattern DAY = Pattern.compile("(?<![a-z\\d])(?:"
            + "(?<nm>(?:on\\s+)?(?:next month|agle mahine|agle mahine ki|va(?:c+h+)+e nela)\\s+(?:on\\s+)?(?:the\\s+)?" + NTH + "(?:\\s+" + DATE_WORD + ")?" + KO + "|(?:on\\s+)?(?:the\\s+)?" + NTH + "\\s+(?:of\\s+)?next month)"
            + "|(?<dm>(?:on\\s+)?(?:the\\s+)?" + NTH + "\\s+(?:of\\s+)?" + MONTH + YEAR + KO + ")"
            + "|(?<md>(?:on\\s+)?" + MONTH + "\\s+(?:the\\s+)?" + NTH + "(?!\\s*(?::|am\\b|pm\\b|baje\\b))" + YEAR + KO + ")"
            + "|(?<first>(?:on\\s+)?" + MONTH + "\\s+(?:first|okati)" + KO + ")"
            + "|(?<nth>(?:on\\s+)?(?:the\\s+)?(?:(\\d{1,2})\\s?(?:st|nd|rd|th)|(\\d{1,2})(?=\\s+(?:(?:ko|ki)\\s+|(?<=(?:1[3-9]|2\\d|3[01])\\s))(?:subah|shaam|raat|dopahar|udayam|ratri|sayantram)\\s+(?:ko\\s+)?\\d{1,2}(?::\\d{2})?\\s+(?:baje|ki|gantalaku))|(\\d{1,2})\\s+" + DATE_WORD + ")" + KO + ")"
            + "|(?<two>(?:on\\s+)?(?:the\\s+)?day after tomorrow|(?:parso|parson|parsoo)(?:\\s+ko)?|y?ell?u+ndi(?:\\s+ki)?)"
            + "|(?<rel>(?:after|in)\\s+" + COUNT + "\\s+(days?|weeks?)(?:\\s+time)?|" + COUNT + "\\s+(din|dino|dinon|days?|hafte|hafton|weeks?|rojula|rojulu|rojul|vaaraala|vaarala|vaaram)\\s*(?:" + AFTER + "))"
            + "|(?<yesterday>yesterday|ninna)"
            + "|(?<eve>on\\s+(christmas|new\\s+year'?s?)\\s+eve)"
            + "|(?<xmas>on\\s+christmas(?:\\s+day)?|(?<!merry |happy )christmas\\s+(?:ko|ki|ku|roju|ke din))"
            + "|(?<ny>on\\s+new\\s+year'?s?(?:\\s+day)?|(?<!happy )new\\s+year\\s+(?:ko|ki|ku|roju|ke din))"
            + "|(?<fest>on\\s+" + Festivals.DAYS + "|(?<!happy )" + Festivals.DAYS + "\\s+(?:ko|roju|naadu|nadu|ke din))"
            + "|(?<wd>(?:on\\s+|(?:next|this|coming|agle|agla|is|va(?:c+h+)+e|ee)\\s+)*" + WEEKDAY + "(?:\\s+(?:ko|roju|naadu|nadu|ke din))?)"
            + ")(?![a-z\\d])");
    private static final Pattern EVERY = Pattern.compile(".*(?:^|\\s)(?:every|each|har|roz|roju|prathi|prati|prathee|daily|weekly|monthly|yearly)\\s*$");

    /** A day named in a sentence, and where. date is null when it can't be used; problem then says why. */
    static final class Day {
        final int start, end;
        final LocalDate date;
        final String problem;
        final boolean weekday;
        /** "the 31st", without its month. */
        boolean nth;
        Day(int start, int end, LocalDate date, String problem, boolean weekday) { this.start = start; this.end = end; this.date = date; this.problem = problem; this.weekday = weekday; }
    }

    /** The first such day at or after {@code from}, or null. t is lower-case Latin. */
    static Day find(String t, LocalDate today, int from) {
        Matcher m = DAY.matcher(t);
        while (m.find(from)) {
            from = Math.max(m.end(), from + 1);
            if (EVERY.matcher(t.substring(0, m.start())).matches()) { if (from >= t.length()) return null; continue; }
            Day d = read(m, today);
            if (d != null) return d;
            if (from >= t.length()) return null;
        }
        return null;
    }

    private static Day read(Matcher m, LocalDate today) {
        int s = m.start(), e = m.end();
        String w = m.group();
        LocalDate date = null;
        if (m.group("wd") != null) {
            for (int i = 0; i < WEEK.length; i++) if (w.matches("(?:.*\\s)?(?:" + WEEK[i] + ")(?:\\s.*)?")) date = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(i + 1)));
            // "next friday" said on a Thursday is not tomorrow; the date is read back.
            if (date != null && Pattern.matches("(?:on )?(?:next|agle|agla) .*", w) && !date.isAfter(today.plusDays(1))) date = date.plusDays(7);
            return new Day(s, e, date, null, true);
        }
        if (m.group("yesterday") != null) return new Day(s, e, null, "That day has passed, Boss. Which day should it be?", false);
        if (m.group("two") != null) return new Day(s, e, today.plusDays(2), null, false);
        if (m.group("eve") != null) return new Day(s, e, next(w.contains("christmas") ? 24 : 31, 12, 0, today), null, false);
        if (m.group("xmas") != null) return new Day(s, e, next(25, 12, 0, today), null, false);
        if (m.group("ny") != null) return new Day(s, e, next(1, 1, 0, today), null, false);
        if (m.group("fest") != null) { date = Festivals.on(w, today); return date == null ? null : new Day(s, e, date, null, false); }
        if (m.group("rel") != null) {
            Matcher n = Pattern.compile("(?:^|\\s)" + COUNT + "\\s+([a-z]+)").matcher(w);
            if (!n.find()) return null;
            int days = count(n.group(1)) * (n.group(2).matches("w.*|h.*|v.*") ? 7 : 1);
            return days < 1 ? null : new Day(s, e, today.plusDays(days), null, false);
        }
        if (m.group("nm") != null) {
            Matcher n = Pattern.compile("\\d{1,2}").matcher(w);
            LocalDate next = today.withDayOfMonth(1).plusMonths(1);
            int d = n.find() ? Integer.parseInt(n.group()) : 0;
            return d < 1 ? null : d > next.lengthOfMonth() ? new Day(s, e, null, "Next month has no day " + d + ", Boss. Which day should it be?", false) : new Day(s, e, next.withDayOfMonth(d), null, false);
        }
        Matcher num = Pattern.compile("(?<!\\d)(\\d{1,2})(?!\\d)").matcher(w);
        int day = num.find() ? Integer.parseInt(num.group(1)) : 1, month = 0, year = 0;
        if (m.group("nth") == null) for (String word : Pattern.of("[^a-z]+").split(w)) for (int i = 0; month == 0 && i < MONTHS.length; i++) if (word.matches(MONTHS[i])) month = i + 1;
        Matcher y = Pattern.compile("\\b(20\\d{2})\\b").matcher(w);
        if (y.find()) year = Integer.parseInt(y.group(1));
        if (day < 1 || day > 31) return null;
        if (month == 0) {
            for (LocalDate f = today.withDayOfMonth(1); date == null; f = f.plusMonths(1)) if (day <= f.lengthOfMonth() && !f.withDayOfMonth(day).isBefore(today)) date = f.withDayOfMonth(day);
            Day nth = new Day(s, e, date, null, false);
            nth.nth = true;
            return nth;
        }
        date = next(day, month, year, today);
        String name = day + " " + java.time.Month.of(month).getDisplayName(TextStyle.FULL, Locale.ENGLISH);
        if (date == null) return new Day(s, e, null, "There's no " + name + (year == 0 ? "" : " in " + year) + ", Boss. Which day should it be?", false);
        if (date.isBefore(today)) return new Day(s, e, null, "That day has passed, Boss. Which day should it be?", false);
        return new Day(s, e, date, null, false);
    }

    /** The next such date, today included (29 February: the next leap year); in that year when one was said. Null when there is none. */
    private static LocalDate next(int day, int month, int year, LocalDate today) {
        for (int y = year == 0 ? today.getYear() : year, last = year == 0 ? y + 8 : year; y <= last; y++) {
            try {
                LocalDate d = LocalDate.of(y, month, day);
                if (year != 0 || !d.isBefore(today)) return d;
            } catch (DateTimeException e) { if (day != 29 || month != 2) return null; }
        }
        return null;
    }

    static int count(String w) {
        if (w.matches("\\d+")) return Integer.parseInt(w);
        String[] names = {"an?|one|ek|okka|oka", "two|do|rendu", "three|teen|moodu|mudu", "four|chaa?r|naa?lugu", "five|paa?nch|aidu", "six|che|aaru", "seven|saat|edu|yedu", "eight|aath|enimidi", "nine|nau|tommidi", "ten|das|padi"};
        for (int i = 0; i < names.length; i++) if (w.matches(names[i])) return i + 1;
        return 0;
    }

    // ---------- the time on that day ----------

    /** True for a time on one date, made here: "date:2026-12-28 09:00". */
    static boolean isDated(String spec) { return spec != null && spec.matches("date:\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}"); }

    /**
     * "tomorrow 09:00" on this day instead. A weekday that is today, with its time gone, is next week's, and "the 31st" next month's. Midnight at the
     * end of 31 December is New Year, and today's has passed: tonight's ({@link Midnight#start}).
     */
    static String on(Day d, String tomorrow, LocalDateTime now) {
        if (d == null || d.date == null || tomorrow == null || !tomorrow.startsWith("tomorrow")) return null;
        String[] p = tomorrow.split(" ");
        LocalTime at = LocalTime.parse(p[1]);
        if (p[0].endsWith("~") && at.getHour() <= 6) at = at.plusHours(12); // "at 5" is 5 PM, "at 9" is 9 AM, as for tomorrow
        LocalDate date = at.equals(LocalTime.MIDNIGHT) ? Midnight.start(d.date, now.toLocalDate()) : d.date;
        if (!date.atTime(at).isAfter(now) && d.weekday) date = date.plusDays(7);
        if (!date.atTime(at).isAfter(now) && d.nth) date = MoreRepeats.onThe(date.getDayOfMonth(), date.plusDays(1)); // "the 31st at 9" said on the 31st at 10: next month's
        return "date:" + date + String.format(Locale.ROOT, " %02d:%02d", at.getHour(), at.getMinute());
    }

    /** The same for a time read as tomorrow's, "tomorrow night at 12" too: "friday ko raat 12 baje" is the night after Friday. Null for any other time. */
    private static String then(Day d, String spec, LocalDateTime now) {
        String at = Midnight.asTomorrow(spec, now.toLocalDate());
        return on(d.weekday && d.date != null && at != null && !at.equals(spec) ? new Day(d.start, d.end, d.date.plusDays(1), null, true) : d, at, now);
    }

    /** "Monday, 28 December", with the year when it is not close. */
    static String name(LocalDate d, LocalDate today) {
        return d.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + ", " + d.getDayOfMonth() + " " + d.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH)
                + (d.isAfter(today.plusDays(300)) ? " " + d.getYear() : "");
    }

    /** The date in words every rule here reads back: "on 28 december 2026". */
    private static String words(LocalDate d) { return "on " + d.getDayOfMonth() + " " + d.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH).toLowerCase(Locale.ROOT) + " " + d.getYear(); }

    private static final String[] TOMORROW = {"tomorrow", "kal", "repu"};

    /** The sentence with "tomorrow" in place of the day. */
    private static String as(String t, Day d, String word) { return Pattern.replaceAll(t.substring(0, d.start) + word + t.substring(d.end), "\\s+", " ").trim(); }

    /** False when the "tomorrow" put in ended up in the words or the name: the day belongs to them, not to the sending. */
    private static boolean outside(VoiceCommand v, String t, String word) {
        for (String w : new String[]{v.message, v.target}) if (w != null && w.matches("(?i)(?:.*\\s)?" + word + "(?:\\s.*)?") && !t.contains(w.toLowerCase(Locale.ROOT))) return false;
        return true;
    }

    /** What may stand before the day of a reminder ("remind me at 9 on christmas to ..."), and the day right at its time ("... on new year's eve at 9 pm"). */
    private static final Pattern WHEN_FIRST = Pattern.compile("(?:please\\s+)?remind me\\s+(?:at\\s+\\d{1,2}(?:[:. ]\\d{2})?\\s*(?:am|pm)?\\s+)?"), AT_LAST = Pattern.compile(".*\\|\\s+at\\s+\\d{1,2}(?:[:. ]\\d{2})?\\s*(?:am|pm)?|.*\\sat\\s+\\d{1,2}(?:[:. ]\\d{2})?\\s*(?:am|pm)?\\s+\\|");
    /** Words a reminder's day was cut out of: "friday ko raat 9 baje yaad dilana gate lock karna hai" was about "ko gate lock karna", "good friday" about "on good". */
    private static final Pattern CUT = Pattern.compile("(?:ko|roju|naadu|nadu|on good)\\s.*|.*\\son good");
    private static final Pattern REMIND = Pattern.compile("\\b(?:yaad\\s+(?:dila|dilana|dilao)|gurth?u|remind me|reminder)\\b");

    /** The message or reminder for that day, or null when the sentence names none (or the day is part of the words). */
    static VoiceCommand read(String t, VoiceCommand c, LocalDateTime now) {
        boolean unknown = c.type == VoiceCommand.Type.UNKNOWN, message = c.type == VoiceCommand.Type.SEND_MESSAGE || c.type == VoiceCommand.Type.SEND_LATER && !RepeatingMessages.isRepeat(c.when);
        boolean cut = c.type == VoiceCommand.Type.REMINDER_PLAN && c.message != null && CUT.matcher(c.message).matches();
        boolean reminder = REMIND.matcher(t).find() && (unknown || cut || c.type == VoiceCommand.Type.REMINDER || c.type == VoiceCommand.Type.REMINDER_PLAN && c.target.startsWith("tomorrow"));
        if (!unknown && !message && !reminder) return null;
        for (Day d = find(t, now.toLocalDate(), 0); d != null; d = d.end >= t.length() ? null : find(t, now.toLocalDate(), d.end)) {
            if (d.date == null) continue;
            for (String word : TOMORROW) {
                String said = as(t, d, word), later = reminder ? null : Reword12.sendLater(said);
                VoiceCommand v = VoiceCommand.parse(later == null ? said : later);
                if (v.type == VoiceCommand.Type.SEND_LATER && (unknown || message) && outside(v, t, word)) {
                    String when = then(d, v.when, now);
                    if (when != null) { v.when = when; return v; }
                }
                // "remind me at 5 about the meeting on friday" keeps its day in the words, so only a day said first (or right at its time) is taken from a reminder that was understood.
                String before = t.substring(0, d.start);
                boolean left = c.type == VoiceCommand.Type.REMINDER && (WHEN_FIRST.matcher(before).matches() || AT_LAST.matcher(before + "|" + t.substring(d.end)).matches());
                if (!reminder || !unknown && !cut && !left && !before.matches("(?:(?:mujhe|naku|naaku)\\s+)?")) continue;
                if (v.type == VoiceCommand.Type.UNKNOWN) { String r = Reword12.reminder(said); if (r == null) r = Reword13.said(said); if (r != null) v = VoiceCommand.parse(r); }
                String when = v.type == VoiceCommand.Type.REMINDER_PLAN && outside(v, t, word) ? then(d, v.target, now) : null;
                if (when != null) {
                    String[] at = when.split(" ");
                    // Reminders keep a date without its year: only the next one.
                    if (LocalDate.parse(at[0].substring(5)).isAfter(now.toLocalDate().plusDays(364))) continue;
                    VoiceCommand r = new VoiceCommand(v.type, "date:" + at[0].substring(10) + " " + at[1], v.message);
                    r.when = v.when;
                    return r;
                }
            }
        }
        return null;
    }

    // ---------- questions ----------

    /** "send happy birthday to ravi on saturday": what time? "… on 31 february": which day? Null when nothing is missing. */
    static AskUnclear.Ask ask(String heard, String t, VoiceCommand c, LocalDateTime now) {
        if (c.type != VoiceCommand.Type.UNKNOWN && c.type != VoiceCommand.Type.SEND_MESSAGE && c.type != VoiceCommand.Type.SEND_LATER) return null;
        if (c.type == VoiceCommand.Type.SEND_LATER && (isDated(c.when) || RepeatingMessages.isRepeat(c.when))) return null;
        for (Day d = find(t, now.toLocalDate(), 0); d != null; d = d.end >= t.length() ? null : find(t, now.toLocalDate(), d.end)) {
            for (String word : TOMORROW) {
                String said = as(t, d, word);
                if (d.date == null) {
                    AskUnclear.Ask a = pickDay(t, d, word, said, heard);
                    if (a != null) return a;
                    continue;
                }
                if (c.type == VoiceCommand.Type.SEND_LATER) break;
                final AskUnclear.Ask a = AskUnclear.messageTime(heard, said, VoiceCommand.parse(said));
                VoiceCommand probe = a == null ? null : VoiceCommand.parse(String.valueOf(a.complete("9 am")));
                if (probe == null || probe.type != VoiceCommand.Type.SEND_LATER || !outside(probe, t, word)) continue;
                final LocalDate date = d.date;
                return new AskUnclear.Ask("What time on " + name(date, now.toLocalDate()) + ", Boss?") {
                    @Override String complete(String answer) {
                        String whole = a.complete(answer);
                        return whole == null ? null : whole.replaceFirst(" tomorrow at ", " " + words(date) + " at ");
                    }
                };
            }
        }
        return null;
    }

    private static AskUnclear.Ask pickDay(String t, Day d, String word, String said, String heard) {
        String later = Reword12.sendLater(said);
        VoiceCommand v = VoiceCommand.parse(later == null ? said : later);
        AskUnclear.Ask time = v.type == VoiceCommand.Type.SEND_LATER ? null : AskUnclear.messageTime(heard, said, VoiceCommand.parse(said));
        if (time != null) v = VoiceCommand.parse(String.valueOf(time.complete("9 am")));
        if (v.type != VoiceCommand.Type.SEND_LATER || !outside(v, t, word)) return null;
        return new AskUnclear.Ask(d.problem) {
            @Override String complete(String answer) {
                String a = Reword12.plain(answer == null ? "" : answer);
                if (a.matches("(?:tomorrow|kal|repu)(?:\\s+ko|\\s+ki)?")) return said;
                Day n = find(a, LocalDate.now(), 0);
                return n == null || n.date == null ? null : as(t, d, words(n.date));
            }
        };
    }

    private static final Pattern ALARM = Pattern.compile("^(?:set\\s+)?(?:an?\\s+)?alarm\\s+(?:for\\s+|at\\s+|on\\s+)?|^wake me(?: up)?\\s+|\\s+(?:ka\\s+)?alarm\\s+(?:lagao|laga do|pettu|set karo|set chey|set cheyyi)$|\\s+(?:nannu\\s+)?lepu$");

    /** "set an alarm for 28 december at 7 am": Android's clock takes no alarm for a later date, so a reminder is offered. */
    static AskUnclear.Ask alarm(String t, LocalDateTime now) {
        if (!ALARM.matcher(t).find()) return null;
        Day d = find(t, now.toLocalDate(), 0);
        if (d == null || d.date == null || d.weekday || !d.date.isAfter(now.toLocalDate())) return null;
        String rest = ALARM.matcher(as(t, d, " ")).replaceAll(" ").replaceAll("\\s+", " ").trim().replaceFirst("^(?:at|for|on)\\s+", "").replaceFirst("\\s+(?:at|for|on)$", "");
        final String at = AskUnclear.clock(rest, null);
        if (at == null) return null;
        VoiceCommand once = VoiceCommand.parse("set an alarm for " + at);
        if (once.type != VoiceCommand.Type.ALARM || !once.target.matches("\\d{2}:\\d{2}")) return null;
        LocalTime clock = LocalTime.parse(once.target);
        final String exact = (clock.getHour() + 11) % 12 + 1 + String.format(Locale.ROOT, ":%02d", clock.getMinute()) + (clock.getHour() < 12 ? " am" : " pm");
        final LocalDate date = d.date;
        if (date.equals(now.toLocalDate().plusDays(1)) && !clock.isAfter(now.toLocalTime())) return null;
        return new AskUnclear.Ask("The clock can't take an alarm for " + name(date, now.toLocalDate()) + ", Boss. Shall I remind you then, at " + exact + "?") {
            @Override String complete(String answer) {
                return VoiceCommand.isYes(answer) ? "remind me " + words(date).replaceFirst(" \\d{4}$", "") + " at " + exact + (clock.getHour() < 11 ? " to wake up" : " about my alarm") : null;
            }
        };
    }
}
