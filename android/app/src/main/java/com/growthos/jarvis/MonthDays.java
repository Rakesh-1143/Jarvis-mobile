package com.growthos.jarvis;

import java.time.Month;
import java.time.Year;
import java.time.YearMonth;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** "how many days in february", "how many days does february 2028 have": the count, worked out on the phone. */
final class MonthDays {
    private MonthDays() { }

    private static final String MONTHS = "january|february|march|april|may|june|july|august|september|october|november|december"
            + "|jan|feb|mar|apr|jun|jul|aug|sep|sept|oct|nov|dec";
    private static final Pattern ASK = Pattern.compile("^how many days (?:are )?(?:in|does) (?:the month of )?(" + MONTHS + ")(?: (\\d{4}))?(?: have)?$"
            + "|^(?:" + "february|feb" + ") mein kitne din(?: hote)? hain$");

    /** {"INFO", "moto14:monthdays", "MONTH|YEAR"} (YEAR may be empty), or null. */
    static String[] parse(String t) {
        if (t == null || !t.contains("days") && !t.contains("din")) return null;
        Matcher m = ASK.matcher(t);
        if (!m.matches()) return null;
        String mon = m.group(1) == null ? "february" : m.group(1);
        return new String[]{"INFO", "moto14:monthdays", month(mon).name() + "|" + (m.group(2) == null ? "" : m.group(2))};
    }

    static Month month(String w) {
        for (Month mo : Month.values()) if (mo.name().toLowerCase(Locale.ROOT).startsWith(w.substring(0, 3))) return mo;
        return Month.FEBRUARY;
    }

    /** The spoken answer; thisYear is used when no year was said. */
    static String words(String payload, int thisYear) {
        String[] p = payload.split("\\|", -1);
        Month mo = Month.valueOf(p[0]);
        String name = mo.name().charAt(0) + mo.name().substring(1).toLowerCase(Locale.ROOT);
        if (!p[1].isEmpty()) {
            int y = Integer.parseInt(p[1]);
            return name + " " + y + " has " + YearMonth.of(y, mo).lengthOfMonth() + " days, Boss.";
        }
        if (mo == Month.FEBRUARY) {
            int days = YearMonth.of(thisYear, mo).lengthOfMonth();
            return Year.isLeap(thisYear) ? "February has 29 days this year, Boss, because it's a leap year."
                    : "February has " + days + " days this year, Boss. It has 29 in a leap year, and the next one is " + nextLeap(thisYear) + ".";
        }
        return name + " has " + mo.maxLength() + " days, Boss.";
    }

    static int nextLeap(int y) {
        int n = y + 1;
        while (!Year.isLeap(n)) n++;
        return n;
    }
}
