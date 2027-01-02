package com.growthos.jarvis;

import java.time.LocalDate;
import java.util.Locale;

/**
 * Twelve o'clock at night. "Tonight at 12", "at 12 tonight", "every night at 12" and "raat 12 baje wifi band karo" were noon:
 * on New Year's Eve "send happy new year to ravi tonight at 12" was to go the next afternoon. "Friday night at 12" and "kal raat
 * 12 baje" are the night after that day, so their 12 o'clock has the next date; a date ("5 january at midnight") is the start of
 * it, but at the end of 31 December it is New Year, and today's midnight has passed, so tonight's is meant.
 * <p>
 * {@link #fix} says it so that every rule reads it ("at 12 am"), in a sentence that is no message; the times of a message are read
 * by {@link ScheduledMessages}, {@link EndsInTime} and {@link SendWhen}, so what is said to someone stays as it is. Plain Java
 * (unit-tested).
 */
final class Midnight {
    private Midnight() { }

    private static final String TWELVE = "(?:12|twelve)(?:[: ]([0-5]\\d))?(?:\\s*o'?\\s?clock)?(?:\\s*(?:am|pm))?", AT = "(?:(?:at|by|around|exactly|sharp)\\s+)", END = "(?![\\d:.%]|\\s*(?:minutes?|mins?|hours?|hrs?|days?|people|persons|rupees|rs|times|or|percent)\\b)";
    private static final String TONIGHT = "(?:tonight|to night|this night|today night)", NIGHT_IN = "(?:raat|raa?tri|rathri|raathri)", TWELVE_IN = "(?:12|baarah|barah|pannendu)(?:[: ]([0-5]\\d))?\\s+(?:baje|ki|ku|gantalaku|gantalaki)";
    private static final String NAMED = "((?:(?:next|this|coming|every|each)\\s+)?)(tomorrow|" + String.join("|", Reminders.DAYS) + ")\\s+night";
    /** "tonight at 12", "for tonight 12 o'clock". */
    private static final Pattern TONIGHT_AT = Pattern.compile("(?<![a-z'])(?:(for|by|till|until)\\s+)?" + TONIGHT + "\\s+(?:" + AT + "+" + TWELVE + END + "|" + TWELVE + "(?=$|\\s+(?:to|that|about|for|and|then|sharp|please|call|turn|switch|set|remind|play|stop|open|lock)\\b))");
    /** "at 12 tonight", "12 at night". */
    private static final Pattern AT_TONIGHT = Pattern.compile("(?<![a-z'])(?:(for|by|till|until|alarm|me)\\s+|" + AT + "+|^)" + TWELVE + "\\s+(?:" + TONIGHT + "|at night|in the night|(?:at\\s+)?midnight)\\b");
    private static final Pattern AT_MIDNIGHT = Pattern.compile("(?<![a-z'])(?:" + TONIGHT + "\\s+)?(?:at|by)\\s+(?:exactly\\s+)?midnight\\b(?!\\s+(?:sun|snack|city|blue|oil|mass)\\b)(?:\\s+(?:tonight|today))?");
    /** "friday night at 12", "tomorrow night 12 o'clock"; "at 12 tomorrow night". */
    private static final Pattern NIGHT_AT = Pattern.compile("(?<![a-z'])((?:on|for)\\s+)?" + NAMED + "\\s+" + AT + "*" + TWELVE + END), AT_NIGHT = Pattern.compile("(?<![a-z'])(?:(for)\\s+|" + AT + "+)" + TWELVE + "\\s+(?:on\\s+)?" + NAMED + "\\b");
    private static final Pattern DATE_NIGHT = Pattern.compile("(?<![a-z\\d'])(\\d{1,2}(?:st|nd|rd|th)|\\d{1,2}(?:st|nd|rd|th)?\\s+(?:of\\s+)?(?:" + LaterDay.MONTH_WORDS + ")|(?:" + LaterDay.MONTH_WORDS + ")\\s+\\d{1,2}(?:st|nd|rd|th)?)\\s+night\\s+" + AT + "*" + TWELVE + END);
    private static final Pattern TODAY_IN = Pattern.compile("(?<![a-z'])(?:aaj|ivv?ala|ee\\s?roju)\\s+(?:ko\\s+|ki\\s+)?(?=" + NIGHT_IN + "\\s+(?:ko\\s+|ke\\s+)?" + TWELVE_IN + "(?![a-z]))"), TOMORROW_IN = Pattern.compile("(?<![a-z'])(kal|repu|repati)\\s+(?:ko\\s+|ki\\s+)?(?=" + NIGHT_IN + "\\s+(?:ko\\s+|ke\\s+)?" + TWELVE_IN + "(?![a-z]))");
    private static final Pattern MESSAGE = Pattern.compile("\\b(?:message|msg|text|whatsapp(?! call)|saying|says?|tell|ask|inform|reply|send|wish(?!\\s+(?:cheyy?ali|karna))|e?mail|sms|post|write|type|notes?|remember|bol[a-z]*|keh[a-z]*|cheppu|cheppandi|pamp[a-z]+|bhej[a-z]*|ani)\\b");
    private static final Pattern QUESTION = Pattern.compile("^(?:what|who|when|where|which|why|how|is|are|was|will|do|does|did|can|could|should|kya|kab|enti|eppudu)\\b"), EVENT = Pattern.compile("\\b(?:meeting|appointment|event|calendar|calender)\\b"), OTHER_JOB = Pattern.compile("\\b(?:alarm|remind|reminder|wake|call|ring|phone|dial|turn|switch)\\b");

    /** The sentence with "12 at night" as "12 am" on its day; unchanged when it is a message, a question or has none. */
    static String fix(String t) { return fix(t, LocalDate.now()); }

    static String fix(String t, LocalDate today) {
        if (t.length() > 200 || !Pattern.compile("12|twelve|midnight|baa?rah|pannendu").matcher(t).find() || QUESTION.matcher(t).find() || !t.startsWith("remind me") && MESSAGE.matcher(t).find()) return t;
        String s = NIGHT_AT.matcher(t).find() ? named(t, NIGHT_AT, 1, 2, 3, 4, today) : named(t, AT_NIGHT, 1, 3, 4, 2, today);
        s = DATE_NIGHT.matcher(s).replaceAll("$1 at 12 am");
        String day = EVENT.matcher(s).find() && !OTHER_JOB.matcher(s).find() ? "tomorrow at 12" : null; // an event is written on its date
        s = twelve(twelve(s, TONIGHT_AT, day), AT_TONIGHT, day);
        s = AT_MIDNIGHT.matcher(s).replaceAll(day == null || Pattern.compile("\\btomorrow|\\bon\\s").matcher(s).find() ? "at 12 am" : day + " am");
        s = TOMORROW_IN.matcher(TODAY_IN.matcher(s).replaceAll("")).replaceAll("parso ");
        return s;
    }

    private static String twelve(String t, Pattern p, String day) {
        Matcher m = p.matcher(t);
        if (!m.find()) return t;
        String min = null;
        for (int i = 2; i <= m.groupCount(); i++) if (m.group(i) != null) min = m.group(i);
        String before = m.group(1) == null ? "at" : m.group(1).equals("alarm") ? "alarm for" : m.group(1).equals("me") ? "me at" : m.group(1);
        return t.substring(0, m.start()) + (day != null ? day : before + " 12") + (min == null ? "" : ":" + min) + " am" + t.substring(m.end());
    }

    /**
     * "on friday night at 12": "on saturday at 12 am". Said on a Saturday that is in a week, and every rule would take the coming
     * night, so its date is said ("on 9 january at 12 am"); an alarm has no date, and the phone's clock takes the next Saturday itself.
     */
    private static String named(String t, Pattern p, int before, int which, int name, int minutes, LocalDate today) {
        Matcher m = p.matcher(t);
        if (!m.find()) return t;
        String next = after(m.group(name)), w = m.group(which), b = m.group(before);
        boolean every = w.matches("(?:every|each)\\s+"), on = !next.contains(" ") && b == null && !every;
        boolean begun = next.equals(Reminders.DAYS[today.getDayOfWeek().getValue() - 1]) && (m.group(minutes) == null || m.group(minutes).equals("00"));
        String day = begun && !every && !t.contains("alarm") ? ThenThat.date(today.plusDays(7)) : (b == null ? on ? "on " : "" : b.trim() + " ") + w + next;
        return t.substring(0, m.start()) + day + " at 12" + (m.group(minutes) == null ? "" : ":" + m.group(minutes)) + " am" + t.substring(m.end());
    }

    /** The day after a day said by name: "friday" is "saturday", "tomorrow" (kal, repu) "day after tomorrow"; null for anything else. */
    static String after(String day) {
        if (day == null) return null;
        if (day.matches("tomorrow|kal|repu|repati")) return "day after tomorrow";
        java.time.DayOfWeek d = MoreRepeats.day(day);
        return d == null ? null : Reminders.DAYS[d.getValue() % 7];
    }

    /** True for words that mean the night ("night", "tonight", "raat", "at night"). */
    static boolean night(String part) { return part != null && Pattern.matches("(?:.*\\s)?(?:(?:to)?night|" + NIGHT_IN + ")", part); }

    /** When a message goes at 12 at night: tonight's, or of the night after tomorrow ("tomorrow night at 12"). */
    static String spec(boolean tomorrow, int minutes) { return (tomorrow ? "date:" + LocalDate.now().plusDays(2) : "today") + String.format(Locale.ROOT, " 00:%02d", minutes); }

    /**
     * {@link LaterDay} reads "31 ko raat 12 baje" as "kal raat 12 baje", which is the night after tomorrow: "tomorrow 00:00" again
     * for its rules, anything else as it is. "date:2027-01-02 00:00" and a reminder's "in:2 00:00".
     */
    static String asTomorrow(String spec, LocalDate today) {
        return spec == null || !spec.matches("(?:in:2|date:(?:" + today.plusDays(2) + "|" + LocalDate.now().plusDays(2) + ")) 00:\\d\\d") ? spec : "tomorrow " + spec.substring(spec.length() - 5);
    }

    /** The date whose first minute "at midnight" on this one means: the next for 31 December (New Year) and for today. */
    static LocalDate start(LocalDate date, LocalDate today) { return date.equals(today) || date.getMonthValue() == 12 && date.getDayOfMonth() == 31 ? date.plusDays(1) : date; }

    /** The same for a reminder's "date:12-31", "dow:4" at 00:00; other days as they are. */
    static String start(String when, int dayOfMonth, LocalDate today) {
        if (dayOfMonth == today.getDayOfMonth()) return mmdd(today.plusDays(1));
        if (when.equals("date:12-31")) return "date:01-01";
        return when.equals(mmdd(today)) ? mmdd(today.plusDays(1)) : when.equals("dow:" + today.getDayOfWeek().getValue()) ? "tomorrow" : when;
    }

    private static String mmdd(LocalDate d) { return String.format(Locale.ROOT, "date:%02d-%02d", d.getMonthValue(), d.getDayOfMonth()); }
}
