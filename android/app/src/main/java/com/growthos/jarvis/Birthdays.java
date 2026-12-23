package com.growthos.jarvis;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Birthdays: "Ravi's birthday is on 5 March" is remembered like any fact ({@link Memory}), "whose birthday is next",
 * "any birthdays this week" and "is it anyone's birthday today" look through those facts, and the morning briefing says
 * today's and tomorrow's. No second list, no background work. Plain Java (unit-tested).
 */
final class Birthdays {
    private Birthdays() { }

    private static final String OF = "((?:my )?(?!(?:my|when|what|whose|who|remind|wish|tell|send|message|text|if|next|today|his|her|their|that|it|remember|save|note|add)\\b)[a-z][a-z.]*(?: (?!(?:when|what|remind|wish|tell|send)\\b)[a-z][a-z.]*)?)(?:'s| s)?";
    private static final Pattern SAVE = Pattern.compile("^(?:remember |save |note |add |note down )?(?:that )?" + OF + " (?:birthday|bday|birth day) (?:is on|is|comes on|falls on|on) (.+)$|^" + OF + " ka (?:birthday|janamdin|janmdin|bday) (.+?) (?:ko|ko hai|hai|ko hota hai)$"
            + "|^" + OF + " (?:puttina roju|birthday) (.+?)(?: na)?$");
    private static final Pattern NEXT = Pattern.compile("^(?:whose|who's|who has a|who has the) (?:birthday|bday) (?:is |comes |is coming )?(?:next|coming up|coming|soon|first)$|^(?:when(?:'s| is) |what(?:'s| is) )?(?:the )?next (?:birthday|bday)$"
            + "|^(?:show |tell me |list |read |any |what are |are there any )?(?:the |my |all |all the )?(?:upcoming|coming|saved) (?:birthdays|bdays)(?: soon)?$|^agla (?:birthday|janamdin) (?:kiska|kab) hai$|^(?:next|tarvata) birthday evaridi$");
    private static final Pattern SOON = Pattern.compile("^(?:whose|any|is it any(?:one|body)'s|is it some(?:one|body)'s|do i have any|are there any|any(?:one|body)'s) (?:birthdays?|bdays?)(?: is| is it| are| are there)? (today|tomorrow|this week|this month)$"
            + "|^(today|tomorrow|this week|this month)(?:'s)? birthdays?$|^(aaj|kal) (?:kiska|kiski) (?:birthday|janamdin) hai$|^(eeroju|ivala|repu) evari (?:birthday|puttina roju)$");

    static String[] parse(String t) {
        if (!t.contains("birthday") && !t.contains("bday") && !t.contains("birth day") && !t.contains("janamdin") && !t.contains("janmdin") && !t.contains("puttina")) return null;
        if (NEXT.matcher(t).matches()) return LifeLog.info("bday|next");
        Matcher m = SOON.matcher(t);
        if (m.matches()) {
            String w = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3) != null ? m.group(3) : m.group(4);
            return LifeLog.info("bday|" + (w.matches("aaj|eeroju|ivala") ? "today" : w.matches("kal|repu") ? "tomorrow" : w));
        }
        m = SAVE.matcher(t);
        if (!m.matches()) return null;
        for (int g = 1; g < m.groupCount(); g += 2) {
            if (m.group(g) == null) continue;
            String[] d = Dates.parse(m.group(g + 1)); // only a real date ("5 march"), never "is awesome"
            if (d == null || !m.group(g + 1).matches(".*\\d.*|.*(?:st|nd|rd|th)\\b.*")) return null;
            return new String[]{"REMEMBER", "", m.group(g).trim() + "'s birthday is " + m.group(g + 1).trim()};
        }
        return null;
    }

    private static final Pattern FACT = Pattern.compile("(?i)^(.{2,40}?)(?:'s|s'| s)? (?:birthday|bday) (?:is on|is|falls on|comes on|on) (.+?)[.!]?$");

    /** Name → next date, soonest first. The newest fact wins when a birthday was corrected. */
    static Map<String, LocalDate> upcoming(List<String> facts, LocalDate today) {
        Map<String, LocalDate> found = new LinkedHashMap<>();
        for (String f : facts) {
            Matcher m = FACT.matcher(f.trim());
            if (!m.matches()) continue;
            String[] d = Dates.parse(m.group(2));
            if (d != null) found.put(m.group(1).toLowerCase(Locale.ROOT), next(d[0], today));
        }
        List<Map.Entry<String, LocalDate>> order = new ArrayList<>(found.entrySet());
        order.sort(Map.Entry.comparingByValue());
        Map<String, LocalDate> out = new LinkedHashMap<>();
        for (Map.Entry<String, LocalDate> e : order) out.put(e.getKey(), e.getValue());
        return out;
    }

    /** The next "MM-DD" from today on. 29 February is kept on 28 February in other years. */
    private static LocalDate next(String monthDay, LocalDate today) {
        int month = Integer.parseInt(monthDay.substring(0, 2)), day = Integer.parseInt(monthDay.substring(3));
        LocalDate d = on(today.getYear(), month, day);
        return d.isBefore(today) ? on(today.getYear() + 1, month, day) : d;
    }

    private static LocalDate on(int year, int month, int day) { return LocalDate.of(year, month, Math.min(day, java.time.YearMonth.of(year, month).lengthOfMonth())); }

    private static String whose(String name) {
        if (name.equals("my")) return "your birthday";
        return LifeLog.name(name) + "'s birthday";
    }

    static String answer(List<String> facts, String span, LocalDate today) {
        Map<String, LocalDate> all = upcoming(facts, today);
        if (all.isEmpty()) return "Boss, I don't know any birthdays yet. Say: Ravi's birthday is on 5 March.";
        LocalDate last = span.equals("today") ? today : span.equals("tomorrow") ? today.plusDays(1) : span.equals("this week") ? today.plusDays(6)
                : span.equals("this month") ? today.withDayOfMonth(today.lengthOfMonth()) : null;
        List<String> say = new ArrayList<>();
        for (Map.Entry<String, LocalDate> e : all.entrySet()) {
            if (last != null && (e.getValue().isAfter(last) || span.equals("tomorrow") && e.getValue().equals(today))) continue;
            if (say.size() == (last == null ? 3 : 8)) break;
            say.add(whose(e.getKey()) + " is " + day(e.getValue(), today));
        }
        if (say.isEmpty()) {
            Map.Entry<String, LocalDate> first = all.entrySet().iterator().next();
            return "Boss, no birthdays " + (span.equals("this week") ? "in the next 7 days" : span) + " that I know of. The next is " + whose(first.getKey()) + ", " + day(first.getValue(), today) + ".";
        }
        return "Boss, " + String.join(". ", say).replace(". your birthday", ". Your birthday") + ".";
    }

    private static String day(LocalDate d, LocalDate today) {
        long days = ChronoUnit.DAYS.between(today, d);
        if (days == 0) return "today";
        String date = d.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH));
        return days == 1 ? "tomorrow, " + date : "in " + days + " days, on " + date;
    }

    /** For the morning briefing: "Today is Ravi's birthday. Tomorrow is Priya's birthday." or "". */
    static String briefing(List<String> facts, LocalDate today) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, LocalDate> e : upcoming(facts, today).entrySet()) {
            long days = ChronoUnit.DAYS.between(today, e.getValue());
            if (days > 1) break;
            b.append(days == 0 ? "Today is " : "Tomorrow is ").append(whose(e.getKey())).append(". ");
        }
        return b.toString();
    }
}
