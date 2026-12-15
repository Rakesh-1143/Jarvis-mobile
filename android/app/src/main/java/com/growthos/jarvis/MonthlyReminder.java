package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Remind me on the 1st of every month to pay rent": Jarvis repeats reminders daily or weekly, not monthly, so it says so
 * and offers the next date, rather than setting one reminder with the words "of every month" in it.
 */
final class MonthlyReminder {
    private MonthlyReminder() { }

    private static final Pattern ASK = Pattern.compile("^remind me\\b.*\\b(?:every|each)\\s+month\\b.*$|^remind me\\b.*\\bmonthly\\b.*$|^remind me\\b.*\\bevery\\s+(\\d{1,2})(?:st|nd|rd|th)\\b.*$");
    private static final Pattern DAY = Pattern.compile("\\b(\\d{1,2})(?:st|nd|rd|th)\\b");
    private static final Pattern TASK = Pattern.compile("\\bto\\s+(.{2,40})$");

    /** {"INFO", "moto14:monthly", "day|task"}, or null. Plain Java (unit-tested). */
    static String[] parse(String t) {
        if (t == null || t.length() > 100 || !t.startsWith("remind me")) return null;
        if (!ASK.matcher(t).matches()) return null;
        Matcher d = DAY.matcher(t), k = TASK.matcher(t);
        String day = d.find() ? d.group(1) : "", task = k.find() ? k.group(1).trim() : "";
        return new String[]{"INFO", "moto14:monthly", day + "|" + task};
    }

    /** Plain Java (unit-tested). */
    static String words(String payload) {
        String[] p = payload.split("\\|", -1);
        String day = p[0].matches("[1-9]|[12][0-9]|3[01]") ? p[0] : "1", task = p.length > 1 && !p[1].isEmpty() ? p[1] : "pay the bill";
        return "Boss, I can't repeat a reminder every month yet, only every day or every week. I can set the next one: say, remind me on the "
                + day + suffix(Integer.parseInt(day)) + " to " + task + ".";
    }

    private static String suffix(int d) {
        if (d >= 11 && d <= 13) return "th";
        switch (d % 10) { case 1: return "st"; case 2: return "nd"; case 3: return "rd"; default: return "th"; }
    }
}
