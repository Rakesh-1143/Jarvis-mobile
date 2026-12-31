package com.growthos.jarvis;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;
import java.util.function.Function;

/**
 * Reminders whose day or repeat is said in words the other rules don't know, said again in words they do:
 * <ul>
 * <li>"this weekend to clean the car" was not understood, and "on the weekend" came every Saturday and Sunday: Saturday;</li>
 * <li>"weekday mornings to walk", "sunday evenings": every weekday in the morning;</li>
 * <li>"roz dawai yaad dilana", "naku mandulu roju gurthu chey": every day, at the usual hour when none is said;</li>
 * <li>"about the monday and thursday meeting at 5": the days belong to the meeting, they are not when.</li>
 * </ul>
 * Plain Java (unit-tested).
 */
final class RemindWords {
    private RemindWords() { }

    private static final Pattern ASKED = Pattern.compile("\\b(?:remind(?:er)?|yaad|gurth?u)\\b");
    private static final String THEN = "(?=\\s+(?:to|at|about|that|in|by|morning|evening|afternoon|night|subah|shaam|udayam|sayantram)\\b|\\s*$)";
    private static final Pattern WEEKEND = Pattern.compile("\\b(?:(?:on|over|during|at|in)\\s+(?:the|this)\\s+|(?:on\\s+)?(?:this|this\\s+coming|the\\s+coming|coming)\\s+)weekend" + THEN), NEXT_WEEKEND = Pattern.compile("\\b(?:on\\s+)?(?:the\\s+)?next\\s+weekend" + THEN),
            WEEKEND_IN = Pattern.compile("(?<!har )(?<!prati )(?<!prathi )\\b(?:is\\s+|ee\\s+)?weekend\\s+(?:pe|par|ko|mein|me|lo|ki)\\b");
    private static final Pattern WEEKDAY_PART = Pattern.compile("\\b(?:on\\s+|every\\s+)?weekday\\s+(morning|evening|afternoon|night)s?\\b"), DAY_PART = Pattern.compile("\\b(?:on\\s+|every\\s+)?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\s+(morning|evening|afternoon|night)s\\b"),
            PARTS = Pattern.compile("^remind me\\s+(?:(?:in\\s+the|on)\\s+)?(morning|evening|afternoon|night)s\\b");
    private static final String OFTEN = "(?:har\\s+roz|har\\s+din|roz|rozana|daily|(?:prati\\s+|prathi\\s+)?roju)", REMIND = "(?:yaad\\s+(?:dilana|dilaana|dila\\s*dena|dila\\s*do|dilao|dila\\s*dijiye)|gurth?u\\s*(?:chey|cheyi|cheyyi|cheyyandi|cheyandi|chesthu\\s+undu|chestu\\s+undu))";
    private static final Pattern DAILY = Pattern.compile("^(?:mujhe\\s+|muje\\s+|naa?ku\\s+)?(?:(?!" + OFTEN + "\\b)(.+?)\\s+)?" + OFTEN + "(?:\\s+(?!" + REMIND + ")(.+?))?\\s+(?:ani\\s+|ki\\s+|ke\\s+liye\\s+|ka\\s+)?" + REMIND + "$");
    private static final Pattern DAILY_THEN = Pattern.compile("^(?:mujhe\\s+|muje\\s+|naa?ku\\s+)?" + OFTEN + "\\s+(?:mujhe\\s+)?" + REMIND + "\\s+(?:ki\\s+|ke\\s+)?(.+)$");
    private static final Pattern PART_FIRST = Pattern.compile("^(subah|savere|udayam|poddunna|poddunne|dopahar|madhyahnam|shaam|sham|saa?yantram|raat|raatri|ratri)\\s+(?:ko\\s+|ki\\s+)?(.+)$");
    /** A time, or a part of the day: other rules read those. */
    private static final Pattern TIMED = Pattern.compile("\\d|\\b(?:subah|savere|udayam|poddunna|poddunne|dopahar|madhyahnam|shaam|sham|saa?yantram|raat|raatri|ratri|morning|afternoon|evening|night|baje|gantalaku|gantalaki|kal|repu|aaj|se|tak|nunchi|varaku|minutes?|ghante|" + LaterDay.WEEK_WORDS + ")\\b");
    private static final String DAY = "(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday)";
    private static final Pattern THING_DAYS = Pattern.compile("\\b(?:the|my|our|his|her|their)\\s+(" + DAY + "(?:(?:\\s*,\\s*|\\s+(?:and|or)\\s+|\\s+)" + DAY + ")+)(?=\\s+(?!(?:at|to|about|by|in|and|for|every|morning|evening)\\b)[a-z])");
    /** Stands in for the days of a meeting while the rest is read; no word of any rule. */
    private static final String MARK = "qzdays";

    /** The reminder read whole, or null when nothing here applies. reader: the other rules. */
    static VoiceCommand read(String t, LocalDate today, Function<String, VoiceCommand> reader) {
        if (t.length() > 170 || !ASKED.matcher(t).find()) return null;
        String said = known(t, today), days = null;
        Matcher m = THING_DAYS.matcher(said);
        if (m.find()) { days = m.group(1); said = said.substring(0, m.start(1)) + MARK + said.substring(m.end(1)); }
        VoiceCommand v = RepeatSpan.read(said, today, x -> reader.apply(known(x, today))); // "5 din tak roz dawai yaad dilana": without the days it is "roz dawai yaad dilana"
        if (v == null && !said.equals(t)) v = reader.apply(said);
        if (v == null || v.type != VoiceCommand.Type.REMINDER && v.type != VoiceCommand.Type.REMINDER_PLAN && !(v.type == VoiceCommand.Type.INFO && v.target.startsWith("handy:every:"))) return null;
        if (days == null) return v;
        return v.message.contains(MARK) ? VoiceCommand.withMessage(v, v.message.replace(MARK, days)) : null;
    }

    /** The same sentence in words the other rules know, or as it is. */
    static String known(String t, LocalDate today) {
        boolean saturday = today.getDayOfWeek() == DayOfWeek.SATURDAY;
        String s = WEEKEND.matcher(t).replaceFirst(saturday ? "tomorrow" : "on saturday");
        s = WEEKEND_IN.matcher(s).replaceFirst(saturday ? "kal" : "saturday ko");
        Matcher m = NEXT_WEEKEND.matcher(s);
        if (m.find()) {
            LocalDate d = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).with(TemporalAdjusters.next(DayOfWeek.SATURDAY));
            s = m.replaceFirst("on " + d.getDayOfMonth() + " " + d.getMonth().name().toLowerCase(Locale.ROOT));
        }
        if ((m = WEEKDAY_PART.matcher(s)).find()) s = m.replaceFirst("every weekday " + part(m.group(1)));
        else if ((m = DAY_PART.matcher(s)).find()) s = m.replaceFirst("every " + m.group(1) + " " + part(m.group(2)));
        else if ((m = PARTS.matcher(s)).find()) s = m.replaceFirst("remind me every " + m.group(1));
        if (!s.contains("remind")) {
            String task = null;
            if ((m = DAILY.matcher(s)).matches()) task = ((m.group(1) == null ? "" : m.group(1)) + " " + (m.group(2) == null ? "" : m.group(2))).trim();
            else if ((m = DAILY_THEN.matcher(s)).matches()) task = m.group(1).trim();
            if (task != null && !task.isEmpty() && !TIMED.matcher(task).find()) s = "remind me every day to " + task;
            else if (task != null && (m = PART_FIRST.matcher(task)).matches() && !TIMED.matcher(m.group(2)).find()) s = "remind me every day " + part(ReminderWhich.english(m.group(1))) + " to " + m.group(2); // "roz subah dawai yaad dilana"
        }
        return s;
    }

    private static String part(String p) { return p.equals("night") ? "at 9 pm" : p.equals("morning") ? "at 8 am" : p.equals("afternoon") ? "at 2 pm" : "at 6 pm"; }
}
