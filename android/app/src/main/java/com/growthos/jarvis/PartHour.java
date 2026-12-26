package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Tomorrow morning 5", "today evening at 6", "morning 5 30", "every morning 6": how a time is said in India, the part of
 * the day first and often without "at". The part of the day was read alone (8 am, 6 pm) and the hour was lost in the words:
 * "call ravi tomorrow morning 9" became "9 to call ravi" at 8:00, and "remind me to call ravi today evening at 6" was set
 * for 6 in the morning. Here it becomes "tomorrow at 9 am" before the sentence is read ({@link HeardCleanup#tidy}).
 *
 * Only for a job with a time (alarm, reminder, calendar, call); of a message only what comes before "saying" is read, so
 * its own words stay as said. A count ("morning 5 minutes", "night 2 tablets") is never a time. Pure Java.
 */
final class PartHour {
    private PartHour() { }

    private static final String DAY = "(today|tomorrow|(?:the\\s+)?day after tomorrow|(?:on\\s+|this\\s+|coming\\s+)?(?:mon|tues|wednes|thurs|fri|satur|sun)day)";
    private static final String AFTER = "(?=$|\\s+(?:to|that|alarm|please|sharp|and|for|about|reminder|remind|wake|set|put|keep|call|with|daily|every|saying)\\b)";
    /** 1: at, for, every ...; 2: the day; 3: the part of the day; 4 and 5: hour and minutes. */
    private static final Pattern SAID = Pattern.compile("\\b(?:(at|for|by|every|each|this|in the|in)\\s+)?(?:" + DAY + "\\s+)?(?:in\\s+the\\s+|at\\s+)?(?:early\\s+)?(morning|afternoon|evening|night)\\s+"
            + "(?:at\\s+|by\\s+|around\\s+)?(\\d{1,2})(?:[:. ]([0-5]\\d))?(?:\\s*o'?\\s?clock)?" + AFTER);
    /** "at 5 30 tomorrow morning": the engine often writes the minutes apart. */
    private static final Pattern APART = Pattern.compile("\\b(at|for|by)\\s+(\\d{1,2}) ([0-5]\\d)(?=\\s+(?:(?:today|tomorrow|this|in the)\\s+)?(?:morning|afternoon|evening|night)\\b)");
    /** "tonight 11 30", "one and half hour", "2 hours later". */
    private static final Pattern TONIGHT_APART = Pattern.compile("\\btonight\\s+(?:at\\s+)?(\\d{1,2}) ([0-5]\\d)" + AFTER);
    private static final Pattern AND_HALF = Pattern.compile("\\b(one|two|three|four|five|[1-9]) and half (hours?|minutes?)\\b");
    private static final Pattern LATER = Pattern.compile("\\bremind me ((?:half an|an|one|two|three|\\d{1,3}) (?:minutes?|mins?|hours?)) later\\b");
    private static final Pattern ALARM = Pattern.compile("\\b(?:alarm|wake me|wake up|get me up)\\b");
    private static final Pattern JOB = Pattern.compile("\\b(?:alarm|timer|wake me|wake up|get me up|remind me|reminder|schedule|meeting|appointment|event|calendar|call|ring|phone|dial)\\b");
    private static final Pattern MESSAGE = Pattern.compile("\\b(?:message|msg|text|whatsapp|tell|email|mail|sms|saying)\\b");
    /** "tomorrow at 5 am alarm": the job said last. */
    private static final Pattern ALARM_LAST = Pattern.compile("^((?:(?:hey|ok|okay|please|jarvis|kalki)\\s+)*)(?:(today|tomorrow|on [a-z]+day)\\s+)?(?:at\\s+|for\\s+)?(\\d{1,2}(?::\\d{2})?\\s?(?:am|pm))\\s+(?:(?:an?|ka|ki)\\s+)?alarm(?:\\s+(?:please|set|on))?$");

    /** The sentence (lowercase, tidied) with its time said the usual way; unchanged when there is none. */
    static String fix(String t) {
        if (t == null || t.isEmpty()) return t;
        int words = t.indexOf(" saying ");
        String head = words < 0 ? t : t.substring(0, words), rest = words < 0 ? "" : t.substring(words);
        boolean message = MESSAGE.matcher(head).find();
        if (message ? rest.isEmpty() : !JOB.matcher(head).find()) return t;
        head = TONIGHT_APART.matcher(APART.matcher(head).replaceAll("$1 $2:$3")).replaceAll("tonight at $1:$2");
        head = LATER.matcher(AND_HALF.matcher(head).replaceAll("$1 and a half $2")).replaceAll("remind me after $1");
        Matcher m = SAID.matcher(head);
        if (m.find()) {
            String time = clock(m.group(3), Integer.parseInt(m.group(4)), m.group(5), m.group(2) != null);
            String said = time == null ? null : head.substring(0, m.start()) + when(m.group(1), m.group(2), time) + head.substring(m.end());
            if (said == null || m.find()) return t; // "morning 8 and night 9": two times, for the online AI
            head = said;
        }
        if (ALARM.matcher(head).find()) head = head.replaceFirst("\\bfor today at (?=\\d)", "for ").replaceFirst("\\btoday at (?=\\d)", "at "); // an alarm is for the next such hour
        Matcher last = ALARM_LAST.matcher(head);
        if (last.matches()) head = last.group(1) + "set an alarm for " + (last.group(2) == null ? "" : last.group(2) + " at ") + last.group(3);
        return head + rest;
    }

    private static String when(String before, String day, String time) {
        if (before != null && before.matches("every|each")) return "every " + (day == null ? "day" : day.replaceFirst("^(?:on|this|coming)\\s+", "")) + " at " + time;
        if (day == null) return "this".equals(before) ? "today at " + time : ("for".equals(before) ? "for " : "at ") + time;
        boolean weekday = !day.matches("today|tomorrow|.*day after tomorrow");
        return (weekday ? "on " : "for".equals(before) ? "for " : "") + day.replaceFirst("^(?:on|this|coming)\\s+", "") + " at " + time;
    }

    /** "evening", 6, "30" as "6:30 pm"; null when the two don't go together ("morning 12", "evening 1"). */
    private static String clock(String part, int hour, String minutes, boolean day) {
        String half;
        switch (part) {
            case "morning": half = hour >= 1 && hour <= 11 ? "am" : null; break;
            case "afternoon": half = hour == 12 || hour >= 1 && hour <= 5 ? "pm" : null; break;
            case "evening": half = hour >= 3 && hour <= 11 ? "pm" : null; break;
            default: half = hour >= 6 && hour <= 11 ? "pm" : hour >= 1 && hour <= 4 && !day ? "am" : null; // "tomorrow night 1" is the day after
        }
        return half == null ? null : hour + (minutes == null ? "" : ":" + minutes) + " " + half;
    }
}
