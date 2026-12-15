package com.growthos.jarvis;

import java.util.Calendar;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Festivals whose date moves each year: "how many days until Diwali", "when is Holi", "diwali kab hai",
 * "sankranti ki inka enni rojulu". Dates come from India's 2027 holiday list (some states keep a day either side).
 * Moon-sighted festivals are said as "expected". Past the end of the list Jarvis says it doesn't have the date yet.
 */
final class Festivals {
    private Festivals() { }

    /** {words heard, spoken name, yyyy-mm-dd, "moon" when the date depends on the moon}. */
    private static final String[][] LIST = {
            {"sankranti|makar sankranti|sankranthi|pongal|bhogi", "Sankranti", "2027-01-15", ""},
            {"eid|eid ul fitr|eid al fitr|ramzan eid|ramadan eid|ramzan|ramadan", "Eid", "2027-03-10", "moon"},
            {"holi", "Holi", "2027-03-22", ""},
            {"ugadi|gudi padwa|yugadi", "Ugadi", "2027-04-07", ""},
            {"ram navami|rama navami|sri rama navami|sri ram navami", "Ram Navami", "2027-04-15", ""},
            {"bakrid|bakri eid|eid al adha|eid ul adha|bakra eid", "Bakrid", "2027-05-17", "moon"},
            {"raksha bandhan|rakhi|rakshabandhan", "Raksha Bandhan", "2027-08-17", ""},
            {"janmashtami|krishna janmashtami|krishnashtami|gokulashtami", "Janmashtami", "2027-08-25", ""},
            {"ganesh chaturthi|vinayaka chavithi|vinayaka chaturthi|ganesh chathurthi|ganpati", "Ganesh Chaturthi", "2027-09-04", ""},
            {"onam|thiruvonam", "Onam", "2027-09-12", ""},
            {"dussehra|dasara|dussera|vijaya dashami|vijayadashami|dashain", "Dussehra", "2027-10-09", ""},
            {"diwali|deepavali|deepawali|divali", "Diwali", "2027-10-29", ""},
            {"guru nanak jayanti|gurpurab|guru purab", "Guru Nanak Jayanti", "2027-11-14", ""}};

    private static final String NAMES;
    static {
        StringBuilder b = new StringBuilder();
        for (String[] f : LIST) b.append(b.length() == 0 ? "" : "|").append(f[0]);
        NAMES = "(" + b + ")";
    }
    private static final Pattern ASK = Pattern.compile("^(?:how many|how much)\\s+(?:more\\s+)?days\\s+(?:are\\s+)?(?:there\\s+)?(?:left\\s+)?(?:until|till|til|to|for|before|left for|left until)\\s+(?:the\\s+|this\\s+|next\\s+)?" + NAMES + "(?:\\s+festival)?$"
            + "|^(?:when(?:'s|s| is)|what date is|which date is|what day is|on which date is|when do we celebrate|when will be)\\s+(?:the\\s+|this\\s+|this year's\\s+|next\\s+)?" + NAMES + "(?:\\s+(?:festival|this year|in 2027|2027))?$"
            + "|^" + NAMES + "\\s+(?:kab|kitne din mein|kitne din baad|kitne din me|kis din|ki date kya|ki tareekh kya|eppudu|ki inka enni rojulu|ki enni rojulu)\\s*(?:hai|ho|padega|aayega|undi|unnayi)?$"
            + "|^" + NAMES + "\\s+(?:date|kab hai|ki date)$|^(?:days|how long)\\s+(?:left\\s+|is it\\s+)?(?:until|till|to|for)\\s+" + NAMES + "$");

    /** {"INFO", "moto14:fest", spoken name}, or null. Plain Java (unit-tested). */
    static String[] parse(String t) {
        if (t == null || t.length() > 70) return null;
        Matcher m = ASK.matcher(t);
        if (!m.matches()) return null;
        String heard = null;
        for (int i = 1; i <= m.groupCount() && heard == null; i++) heard = m.group(i);
        for (String[] f : LIST) if (heard.matches("(?:" + f[0] + ")")) return new String[]{"INFO", "moto14:fest", f[1]};
        return null;
    }

    /** "Boss, Diwali is in 318 days, on Friday, 29 October 2027." Plain Java (unit-tested). */
    static String words(String name, long now) {
        Calendar today = Calendar.getInstance();
        today.setTimeInMillis(now);
        String todayKey = String.format(Locale.ROOT, "%04d-%02d-%02d", today.get(Calendar.YEAR), today.get(Calendar.MONTH) + 1, today.get(Calendar.DAY_OF_MONTH));
        for (String[] f : LIST) {
            if (!f[1].equals(name) || f[2].compareTo(todayKey) < 0) continue;
            String[] p = f[2].split("-");
            Calendar c = Calendar.getInstance();
            c.clear();
            c.set(Integer.parseInt(p[0]), Integer.parseInt(p[1]) - 1, Integer.parseInt(p[2]));
            Calendar t0 = Calendar.getInstance();
            t0.clear();
            t0.set(today.get(Calendar.YEAR), today.get(Calendar.MONTH), today.get(Calendar.DAY_OF_MONTH));
            long days = Math.round((c.getTimeInMillis() - t0.getTimeInMillis()) / 86_400_000.0);
            String on = cap(Reminders.DAYS[(c.get(Calendar.DAY_OF_WEEK) + 5) % 7]) + ", " + c.get(Calendar.DAY_OF_MONTH) + " "
                    + cap(Dates.MONTHS[c.get(Calendar.MONTH)]) + " " + c.get(Calendar.YEAR);
            String moon = f[3].isEmpty() ? "" : " It depends on the moon, so it can move by a day.";
            if (days == 0) return "Boss, " + name + " is today! Happy " + name + "!" + moon;
            if (days == 1) return "Boss, " + name + " is tomorrow, " + on + "." + moon;
            return "Boss, " + name + (f[3].isEmpty() ? " is in " : " is expected in ") + days + " days, on " + on + "." + moon;
        }
        return "Boss, I don't have the date for the next " + name + " yet. Ask me with a search, like: search when is " + name + ".";
    }

    private static String cap(String w) { return Character.toUpperCase(w.charAt(0)) + w.substring(1); }
}
