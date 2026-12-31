package com.growthos.jarvis;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;
import java.util.TimeZone;
import java.util.TreeSet;

/**
 * Repeats other than every day, week, month or year. The repeat is saved as:
 * <ul>
 * <li>"on:12345": on these weekdays, 1 = Monday ("every weekday", "on weekends", "every Monday and Thursday");</li>
 * <li>"each3m:2026-12-24": every 3 months (d days, w weeks, m months) counted from that first day ("every 3 months",
 * "every other day", "every alternate Monday", "har 15 din");</li>
 * <li>"nth:2:6": the second Saturday of every month (5 = the last one), "nth:24:6" the second and fourth.</li>
 * </ul>
 * With a clock time after it, it is a {@link Reminders} spec. A month without the first day's date uses its last day.
 * Plain Java (unit-tested).
 */
final class MoreRepeats {
    private MoreRepeats() { }

    private static final Pattern REPEAT = Pattern.compile("on:[1-7]{2,6}|each[1-9]\\d{0,2}[dwm]:\\d{4}-\\d{2}-\\d{2}|nth:[1-5]{1,4}:[1-7]");

    /** Weekday names in English, Hindi and Telugu, Monday first. */
    private static final String[] DAY = {"mondays?|som(?:vaa?r|waa?r)|somavaa?ram", "tuesdays?|mangal(?:vaa?r|waa?r)|mangalavaa?ram", "wednesdays?|budh(?:vaa?r|waa?r)|budhavaa?ram", "thursdays?|guru(?:vaa?r|waa?r)|guruvaa?ram",
            "fridays?|s?h?ukra(?:vaa?r|waa?r)|s?h?ukravaa?ram", "saturdays?|shani(?:vaa?r|waa?r)|s?h?anivaa?ram", "sundays?|ravi(?:vaa?r|waa?r)|itvaa?r|itwaa?r|aa?dh?ivaa?ram"};
    static final String ANY_DAY = "(?:" + String.join("|", DAY) + ")";
    private static final String KO = "(?: (?:ko|ki|ku|na|nadu|mein|me|lo|pe)\\b)?";
    private static final String NUM = "(\\d{1,3}|do|teen|chaar|char|paanch|panch|chhe|cheh|rendu|moodu|mudu|nalugu|aidu|aaru|other|alternate|second|2nd)";
    private static final String UNIT = "(days?|weeks?|months?|din|dino|dinon|hafte|hafton|mahine|mahino|mahinon|maheene|rojulaki|rojulaku|rojulu|vaaraalaki|vaaralaki|varalaki|varalaku|nelalaki|nelalaku|nelalu)";
    private static final Pattern MAYBE = Pattern.compile("every|each|week|alternat|fortnight|quarter|half|month|except|\\broz|tappa|\\bhar\\b|prati|chhod|vidichi|vadili|days\\b| and | aur | mariyu |" + "(?:monday|somvaa?r|somavaa?ram) (?:to|through|till|se|nunchi|nundi) |" + ANY_DAY + ",? " + ANY_DAY);

    private static final Pattern WEEKDAYS = Pattern.compile("\\b(?:(?:on |every |each |har |prati )weekdays?|weekdays|weekday(?= (?:at|to|about|\\d)\\b| ?$)|(?:on |every |each )(?:working|week) days?|(?:(?:every ?day|daily|roz|roju) )?(?:from |every )?(?:monday|somvaa?r|somavaa?ram) (?:to|through|till|se|nunchi|nundi) (?:friday|shukravaa?r|s?h?ukravaa?ram)(?: (?:tak|varaku))?)\\b" + KO);
    private static final Pattern WEEKENDS = Pattern.compile("\\b(?:on |every |each |har |prati )(?:the )?weekends?\\b" + KO);
    private static final String DAYS_LIST = ANY_DAY + "(?:(?:,? (?:and|aur|mariyu) |, ?| )" + ANY_DAY + ")*";
    /** "every day except Sunday", "Sunday chhod ke roz". */
    private static final Pattern BUT = Pattern.compile("\\b(?:except|but not|other than|apart from)(?: on| for)? (" + DAYS_LIST + ")\\b|\\b(" + DAYS_LIST + ")(?: ko| ki)? (?:chhod ?(?:ke|kar)|tappa)\\b");
    private static final Pattern MOST_DAYS = Pattern.compile("\\b(?:(every ?day|daily|each day|roz|rozana|har din|har roz|prati roju|roju)|(?:on )?(?:every |each )?(?:weekdays?|working days?))\\b");
    private static final Pattern SIX_DAYS = Pattern.compile("\\b(?:(?:every ?day|daily|roz|roju) )?(?:from |every )?(?:monday|somvaa?r|somavaa?ram) (?:to|through|till|se|nunchi|nundi) (?:saturday|shanivaa?r|s?h?anivaa?ram)(?: (?:tak|varaku))?\\b");
    private static final Pattern DAY_LIST = Pattern.compile("\\b(?:on (?=every |each ))?(?:(every|each|har|prati|on) )?(" + ANY_DAY + "(?:(?:,? (?:and|aur|mariyu|&) |, ?| )(?:(?:on|every|har|prati) )?" + ANY_DAY + ")+)\\b" + KO);
    private static final String NTH = "(?:1st|first|2nd|second|3rd|third|4th|fourth|last)";
    private static final Pattern NTH_DAY = Pattern.compile("\\b(?:on |every |each |har )?(?:the )?(" + NTH + "(?:(?:,? and |, ?| )(?:the )?" + NTH + ")*) (" + ANY_DAY + ")(?: (?:of|in) (?:every|each|the) month| every month)?\\b");
    private static final Pattern EVERY = Pattern.compile("\\b(?:every|each|har|prati|once in|once every) (?:the )?" + NUM + "(?:st|nd|rd|th)? " + UNIT + "\\b(?: (?:mein|me|main|ko|baad|once|okasari)\\b)*");
    private static final Pattern ALTERNATE_DAY = Pattern.compile("\\b(?:on )?alternate days?\\b|\\bek din chhod ?(?:ke|kar)(?: ek din)?\\b|\\bhar (?:doosre|dusre) din\\b|\\broju (?:vidichi|marchi|vadili) roju\\b");
    private static final Pattern NAMED = Pattern.compile("\\b(?:every (fortnight|quarter|half year)|(fortnightly|quarterly|half ?yearly)(?= (?:at|to|about|on|in|from|starting|\\d)\\b| ?$))\\b");
    /** "every other Monday", "every alternate Saturday". */
    private static final Pattern OTHER_DAY = Pattern.compile("\\bevery (?:other|alternate) (" + ANY_DAY + ")\\b");
    private static final Pattern START = Pattern.compile("\\b(?:(?:starting|beginning|start) (?:from |on )?|from )(today|tomorrow|(?:next |this )?" + ANY_DAY + "|(?:the )?(\\d{1,2})(?:st|nd|rd|th))\\b");
    private static final Pattern ON_THE = Pattern.compile("\\bon the (\\d{1,2})(?:st|nd|rd|th)?\\b");

    private static final Pattern ON_DAY = Pattern.compile("\\bon (" + ANY_DAY + ")\\b");
    /** Part of the "when" that this doesn't read ("except Friday", "from 5 January", "on the 1st and"): better asked than put into the task. */
    private static final Pattern LEFT_OVER = Pattern.compile("\\bexcept\\b|^(?:on|from|starting|and|until|till|for \\d+ (?:days|weeks|months)) ");

    /** {"REMINDER_PLAN", "on:14 18:00", "go to the gym"} for a reminder on one of these repeats, else null. */
    static String[] parse(String t) { return parse(t, LocalDateTime.now()); }

    static String[] parse(String t, LocalDateTime now) {
        t = t == null ? null : Pattern.replaceAll(t, "\\b(?:prathi|prathee|pratee)\\b", "prati"); // one spelling for all the rules below
        if (t == null || t.length() > 140 || !MAYBE.matcher(t).find()) return null;
        String s = MonthlyReminder.asked(t);
        if (s == null) return null;
        Matcher m;
        String repeat = null;
        int n = 0;
        char unit = 0;
        LocalDate first = null;
        if ((m = BUT.matcher(s)).find()) {
            String not = m.group(1) != null ? m.group(1) : m.group(2);
            s = MonthlyReminder.cut(s, m);
            if (!(m = MOST_DAYS.matcher(s)).find() || (repeat = without(m.group(1) != null ? "1234567" : "12345", not)) == null) return null;
        } else if ((m = OTHER_DAY.matcher(s)).find()) { n = 2; unit = 'w'; first = now.toLocalDate().with(TemporalAdjusters.nextOrSame(day(m.group(1)))); }
        else if ((m = ALTERNATE_DAY.matcher(s)).find()) { n = 2; unit = 'd'; }
        else if ((m = EVERY.matcher(s)).find()) { n = number(m.group(1)); unit = unit(m.group(2)); }
        else if ((m = NAMED.matcher(s)).find()) {
            String w = m.group(1) != null ? m.group(1) : m.group(2);
            n = w.startsWith("f") ? 2 : w.startsWith("q") ? 3 : 6;
            unit = w.startsWith("f") ? 'w' : 'm';
        } else if ((m = NTH_DAY.matcher(s)).find() && monthly(m.group())) repeat = "nth:" + nths(m.group(1)) + ":" + day(m.group(2)).getValue();
        else if ((m = SIX_DAYS.matcher(s)).find()) repeat = "on:123456";
        else if ((m = WEEKDAYS.matcher(s)).find()) repeat = "on:12345";
        else if ((m = WEEKENDS.matcher(s)).find()) repeat = "on:67";
        else if ((m = DAY_LIST.matcher(s)).find() && (again(m) || m.start() <= 1 || "on".equals(m.group(1)) && named(m.group(2)).size() > 2)) repeat = days(m.group(2));
        else return null;
        if (repeat == null && (n < 1 || n > 366)) return null;
        s = MonthlyReminder.cut(s, m);
        if (repeat == null && (m = START.matcher(s)).find()) { first = start(m.group(1), m.group(2), now.toLocalDate()); if (first == null) return null; s = MonthlyReminder.cut(s, m); }
        else if (unit == 'm' && (m = ON_THE.matcher(s)).find()) { first = start("", m.group(1), now.toLocalDate()); if (first == null) return null; s = MonthlyReminder.cut(s, m); }
        else if (unit == 'w' && first == null && (m = ON_DAY.matcher(s)).find()) { first = now.toLocalDate().with(TemporalAdjusters.nextOrSame(day(m.group(1)))); s = MonthlyReminder.cut(s, m); }
        String[] rest = MonthlyReminder.clockAndTask(s);
        if (rest == null || LEFT_OVER.matcher(rest[1]).find()) return null;
        if (repeat != null) return new String[]{"REMINDER_PLAN", repeat + " " + rest[0], rest[1]};
        if (first == null) {
            // Days start with the next time the clock comes round; weeks and months one whole step from today.
            LocalDate today = now.toLocalDate();
            first = unit == 'd' ? (now.toLocalTime().isBefore(LocalTime.parse(rest[0])) ? today : today.plusDays(1)) : unit == 'w' ? today.plusWeeks(n) : today.plusMonths(n);
        }
        return new String[]{"REMINDER_PLAN", "each" + n + unit + ":" + first + " " + rest[0], rest[1]};
    }

    private static final Pattern RANGE = Pattern.compile("\\b(?:from |every )?(" + ANY_DAY + ") (?:to|through|till|se|nunchi|nundi) (" + ANY_DAY + ")(?: (?:tak|varaku))?\\b" + KO);
    /** Where "monday to friday" stands in a sentence ({start, end}), or null. */
    static int[] range(String t) { Matcher m = RANGE.matcher(t); return m.find() ? new int[]{m.start(), m.end()} : null; }

    private static final Pattern ONE_DAY = Pattern.compile("\\b(?:(?:on )?(?:every|each|har|prati) (" + ANY_DAY + ")|on ((?:mon|tues|wednes|thurs|fri|satur|sun)days))\\b" + KO);

    /** {"13", what is left} for the days of the week a sentence names for {@link AlarmDays}: "every monday and wednesday", "tuesday to saturday", "every day except sunday"; 1 = Monday. Null when it names none. */
    static String[] weekDays(String s) {
        Matcher m;
        String on;
        if ((m = BUT.matcher(s)).find()) {
            String not = m.group(1) != null ? m.group(1) : m.group(2);
            s = MonthlyReminder.cut(s, m);
            if (!(m = MOST_DAYS.matcher(s)).find()) return (on = without("1234567", not)) == null ? null : new String[]{on.substring(3), s.trim()}; // "at 6 except on sunday"
            on = without(m.group(1) != null ? "1234567" : "12345", not);
        } else if ((m = RANGE.matcher(s)).find()) {
            StringBuilder b = new StringBuilder("on:");
            for (int d = day(m.group(1)).getValue(), last = day(m.group(2)).getValue(); ; d = d % 7 + 1) { b.append(d); if (d == last || b.length() > 9) break; }
            on = b.toString();
        } else if ((m = WEEKDAYS.matcher(s)).find()) on = "on:12345";
        else if ((m = WEEKENDS.matcher(s)).find()) on = "on:67";
        else if ((m = DAY_LIST.matcher(s)).find()) on = days(m.group(2));
        else if ((m = ONE_DAY.matcher(s)).find()) on = "on:" + day(m.group(1) != null ? m.group(1) : m.group(2)).getValue();
        else on = (m = MOST_DAYS.matcher(s)).find() ? "on:1234567" : null;
        return on == null ? null : new String[]{on.substring(3), MonthlyReminder.cut(s, m).trim()};
    }

    /** "the 2nd Saturday of every month", "every second Saturday"; "on the first Monday" alone is one day. */
    private static boolean monthly(String said) { return said.contains("month") || said.startsWith("every") || said.startsWith("each") || said.startsWith("har"); }

    /** "24" for "2nd and 4th", "5" for "last". */
    private static String nths(String said) {
        StringBuilder b = new StringBuilder();
        String[][] words = {{"1st", "first"}, {"2nd", "second"}, {"3rd", "third"}, {"4th", "fourth"}, {"last", "last"}};
        for (int i = 0; i < words.length; i++) if (said.contains(words[i][0]) || said.contains(words[i][1])) b.append(i + 1);
        return b.toString();
    }

    /** "every Monday and Thursday", "on Mondays and Thursdays", "on Monday and Thursday" (the answer says every week). Not "the Monday Thursday meeting". */
    private static boolean again(Matcher m) {
        String how = m.group(1), list = m.group(2);
        return how != null && (!how.equals("on") || list.matches(".*(?:,| and | aur | mariyu |&).*")) || list.matches(".*days.*") || list.matches(".*\\b(?:every|har|prati)\\b.*");
    }

    /** "on:14" for "monday and thursday"; one day said twice is null. */
    private static String days(String list) { return on(named(list)); }

    /** "on:123456" for every day without "sunday", or null when fewer than two days are left. */
    private static String without(String days, String list) {
        TreeSet<Integer> left = new TreeSet<>();
        for (char c : days.toCharArray()) left.add(c - '0');
        left.removeAll(named(list));
        return on(left);
    }

    private static TreeSet<Integer> named(String list) {
        TreeSet<Integer> days = new TreeSet<>();
        Matcher m = Pattern.compile("\\b" + ANY_DAY + "\\b").matcher(list);
        while (m.find()) days.add(day(m.group()).getValue());
        return days;
    }

    private static String on(TreeSet<Integer> days) {
        if (days.size() < 2 || days.size() > 6) return null;
        StringBuilder b = new StringBuilder("on:");
        for (int d : days) b.append(d);
        return b.toString();
    }

    /** The weekday a name stands for in English, Hindi or Telugu; null for any other word. */
    static DayOfWeek day(String word) {
        for (int i = 0; i < DAY.length; i++) if (word.matches(DAY[i])) return DayOfWeek.of(i + 1);
        return null;
    }

    private static int number(String w) {
        if (w.matches("\\d+")) return Integer.parseInt(w);
        if (w.matches("teen|moodu|mudu")) return 3;
        if (w.matches("chaa?r|nalugu")) return 4;
        if (w.matches("paa?nch|aidu")) return 5;
        return w.matches("chhe|cheh|aaru") ? 6 : 2;
    }

    private static char unit(String w) { return w.startsWith("d") || w.startsWith("r") ? 'd' : w.startsWith("w") || w.startsWith("h") || w.startsWith("v") ? 'w' : 'm'; }

    private static LocalDate start(String word, String date, LocalDate today) {
        if (date != null) return onThe(Integer.parseInt(date), today);
        if (word.equals("today")) return today;
        if (word.equals("tomorrow")) return today.plusDays(1);
        return today.with(TemporalAdjusters.next(day(word.replaceFirst("^(?:next|this) ", ""))));
    }

    /** The next day with this number, today included; null when no month has it. */
    static LocalDate onThe(int d, LocalDate today) {
        if (d < 1 || d > 31) return null;
        for (LocalDate m = today.withDayOfMonth(1); ; m = m.plusMonths(1))
            if (d <= m.lengthOfMonth() && !m.withDayOfMonth(d).isBefore(today)) return m.withDayOfMonth(d);
    }

    // ---------- the repeat ----------

    static boolean is(String repeat) { return repeat != null && REPEAT.matcher(repeat).matches(); }

    /** The first time after {@code after} that the repeat comes round at this clock time. */
    static long next(String repeat, String clock, long after, TimeZone tz) {
        ZoneId zone = tz.toZoneId();
        LocalTime time = LocalTime.parse(clock);
        LocalDate from = Instant.ofEpochMilli(after).atZone(zone).toLocalDate();
        for (LocalDate d = onOrAfter(repeat, from); ; d = onOrAfter(repeat, d.plusDays(1))) {
            long at = d.atTime(time).atZone(zone).toInstant().toEpochMilli();
            if (at > after) return at;
        }
    }

    private static LocalDate onOrAfter(String repeat, LocalDate from) {
        String[] p = repeat.split(":");
        if (p[0].equals("on")) {
            LocalDate d = from;
            while (p[1].indexOf('0' + d.getDayOfWeek().getValue()) < 0) d = d.plusDays(1);
            return d;
        }
        if (p[0].equals("nth")) {
            DayOfWeek day = DayOfWeek.of(Integer.parseInt(p[2]));
            for (LocalDate m = from.withDayOfMonth(1); ; m = m.plusMonths(1))
                for (int i = 0; i < p[1].length(); i++) { // in the order of the month
                    int n = p[1].charAt(i) - '0';
                    LocalDate d = m.with(n == 5 ? TemporalAdjusters.lastInMonth(day) : TemporalAdjusters.dayOfWeekInMonth(n, day));
                    if (!d.isBefore(from)) return d;
                }
        }
        LocalDate first = LocalDate.parse(p[1]);
        if (!first.isBefore(from)) return first;
        int n = Integer.parseInt(p[0].substring(4, p[0].length() - 1));
        ChronoUnit unit = p[0].endsWith("d") ? ChronoUnit.DAYS : p[0].endsWith("w") ? ChronoUnit.WEEKS : ChronoUnit.MONTHS;
        long k = unit.between(first, from) / n; // each step is counted from the first day, so the 31st comes back after a short month
        while (first.plus(k * n, unit).isBefore(from)) k++;
        return first.plus(k * n, unit);
    }

    /** "every weekday", "every Monday and Thursday", "every 3 months", "on the second Saturday of every month". */
    static String name(String repeat) {
        String[] p = repeat.split(":");
        if (p[0].equals("nth")) return "on the " + listed(p[1], new String[]{"first", "second", "third", "fourth", "last"}) + " " + cap(Reminders.DAYS[Integer.parseInt(p[2]) - 1]) + " of every month";
        if (p[0].equals("on")) {
            if (p[1].length() == 6) return "every day except " + cap(Reminders.DAYS["1234567".replaceAll("[" + p[1] + "]", "").charAt(0) - '1']);
            return p[1].equals("12345") ? "every weekday" : "every " + listed(p[1], Reminders.DAYS);
        }
        String n = p[0].substring(4, p[0].length() - 1), unit = p[0].endsWith("d") ? "day" : p[0].endsWith("w") ? "week" : "month";
        return n.equals("1") ? "every " + unit : "every " + n + " " + unit + "s";
    }

    /** "Monday, Wednesday and Friday" for "135"; "second and fourth" stays in small letters. */
    private static String listed(String digits, String[] names) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            String w = names[digits.charAt(i) - '1'];
            b.append(i == 0 ? "" : i == digits.length() - 1 ? " and " : ", ").append(names == Reminders.DAYS ? cap(w) : w);
        }
        return b.toString();
    }

    /** True for the ones counted from a first day, whose next day is not clear from the name. */
    static boolean counted(String repeat) { return is(repeat) && repeat.startsWith("each"); }

    private static String cap(String w) { return w.substring(0, 1).toUpperCase(Locale.ROOT) + w.substring(1); }
}
