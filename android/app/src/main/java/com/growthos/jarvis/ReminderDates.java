package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;

/**
 * A reminder on several dates: "remind me on 5th and 20th to pay the bill", "to call amma on 5 january and 10 january",
 * "every month on the 1st and 15th", "today and tomorrow at 9", "5 aur 20 tarikh ko". The second date went into the
 * reminder's words, or nothing was set. Now it is one reminder for each date. Plain Java (unit-tested).
 */
final class ReminderDates {
    private ReminderDates() { }

    private static final String MONTH = "(?:" + LaterDay.MONTH_WORDS + ")", NUM = "\\d{1,2}(?:\\s?(?:st|nd|rd|th))?", NEAR = "(?:today|tomorrow|(?:the\\s+)?day\\s+after\\s+tomorrow|aaj|kal|parson?|repu|y?ell?u+ndi)";
    private static final String TARIKH = "(?:\\s+" + LaterDay.DATE_WORD + ")?";
    private static final String DATE = "(?:" + MONTH + "\\s+(?:the\\s+)?" + NUM + "(?!\\s*" + MONTH + "\\b)|" + NUM + TARIKH + "(?:\\s+(?:of\\s+)?" + MONTH + ")?|" + NEAR + "|" + MoreRepeats.ANY_DAY + ")(?:\\s+(?:ko|ki|ku|na))?";
    private static final String JOIN = "(?:\\s*,\\s*(?:(?:and|aur|mariyu|inka)\\s+)?|\\s+(?:and|aur|mariyu|inka|&)\\s+(?:also\\s+)?)(?:on\\s+)?(?:the\\s+)?";
    private static final Pattern DATES = Pattern.compile("(?<![a-z\\d:])(on\\s+)?(?:the\\s+)?(" + DATE + "(?:" + JOIN + DATE + ")+)(?![a-z\\d:])");
    private static final Pattern ONE = Pattern.compile("(?:(" + MONTH + ")\\s+(?:the\\s+)?(\\d{1,2})(?:\\s?(?:st|nd|rd|th))?|(\\d{1,2})(\\s?(?:st|nd|rd|th))?(" + TARIKH + ")(?:\\s+(?:of\\s+)?(" + MONTH + "))?|(" + NEAR + "|" + MoreRepeats.ANY_DAY + "))(?:\\s+(?:ko|ki|ku|na))?");
    private static final Pattern SPLIT = Pattern.compile(JOIN), ASKED = Pattern.compile("\\b(?:remind(?:er)?|yaad|gurth?u)\\b");
    /** What stands around a time, a price or a number of things: "at 5 and 6", "5 and 10 people". */
    private static final Pattern TIME_BEFORE = Pattern.compile("(?:\\b(?:at|by|around|for|flat|room|the\\s+last|page|pages|chapter|chapters|numbers?))\\s+$"), NOT_AFTER = Pattern.compile("^\\s*(?:am|pm|baje|o'?clock|ganta[a-z]*|minutes?|hours?|days?|weeks?|months?|people|persons|rupees|rs|kg|percent|%)\\b");
    private static final Pattern NAMED_THING = Pattern.compile("^(?:\\s+[a-z']+)?\\s+(?:meetings?|class(?:es)?|teachers?|shifts?|batch(?:es)?|sessions?|exams?|tests?|papers?|group|team|menu|specials?|bookings?|tickets?|orders?|appointments?|calls?|reports?|slots?|matches|match|trains?|flights?|shows?)\\b");
    private static final Pattern OF_MONTH = Pattern.compile("^\\s*(?:of\\s+)?(?:every|each)\\s+month\\b"), EVERY_MONTH = Pattern.compile("\\b(?:(?:every|each)\\s+month|monthly|har\\s+mah(?:i|ee)n[ae]|(?:prati|prathi)\\s+nela)\\b");

    /** "remind me on 5th and 20th to pay rent": the sentence once for each date, or null when it names no second date. */
    static List<String> of(String t) {
        if (t.length() > 160 || !ASKED.matcher(t).find()) return null;
        for (Matcher m = DATES.matcher(t); m.find(); ) {
            String before = t.substring(0, m.start()), after = t.substring(m.end());
            if (TIME_BEFORE.matcher(before).find() || NOT_AFTER.matcher(after).find() || m.group(1) == null && Pattern.matches(".*\\b(?:the|my|our|his|her|their|a)\\s+$", before) && NAMED_THING.matcher(after).find()) continue;
            boolean native_ = !t.contains("remind me"), monthly = OF_MONTH.matcher(after).find() || EVERY_MONTH.matcher(t).find();
            List<String> days = days(m.group(2), monthly, native_, after);
            if (days == null) continue;
            List<String> out = new ArrayList<>();
            for (String d : days) out.add(before + d + " " + after);
            List<String> said = days.size() > MultiTask.MAX ? null : TwoJobs.sameTask(out);
            if (said != null) return said;
        }
        return null;
    }

    /** Each date in words the reminder rules read ("on 5 january", "on the 5th", "tomorrow"), or null when they are no dates. */
    private static List<String> days(String list, boolean monthly, boolean native_, String after) {
        String[] said = SPLIT.split(list);
        String[] day = new String[said.length], month = new String[said.length];
        boolean date = monthly, near = false, weekday = false, tarikh = Pattern.matches("(?s)\\s*" + LaterDay.DATE_WORD + "\\b.*", after);
        for (int i = 0; i < said.length; i++) {
            Matcher m = ONE.matcher(said[i].trim());
            if (!m.matches()) return null;
            if (m.group(7) != null) { day[i] = m.group(7); if (MoreRepeats.day(day[i]) != null) weekday = true; else near = true; continue; }
            day[i] = m.group(1) != null ? m.group(2) : m.group(3);
            month[i] = m.group(1) != null ? m.group(1) : m.group(6);
            int d = Integer.parseInt(day[i]);
            if (d < 1 || d > 31) return null;
            date |= month[i] != null || m.group(4) != null || m.group(5) != null && !m.group(5).isEmpty();
        }
        if (!date && !near && !tarikh || weekday && !near && !date) return null; // "monday and friday": every week, read elsewhere
        for (int i = said.length - 2; i >= 0; i--) if (month[i] == null && digits(day[i])) month[i] = month[i + 1]; // "5 and 10 january"
        for (int i = 1; i < said.length; i++) if (month[i] == null && digits(day[i])) month[i] = month[i - 1]; // "january 5 and 10"
        List<String> out = new ArrayList<>();
        for (int i = 0; i < said.length; i++) {
            if (!digits(day[i])) out.add(!native_ && MoreRepeats.day(day[i]) != null ? "on " + day[i] : day[i]);
            else if (month[i] != null) out.add(native_ ? day[i] + " " + month[i] + " ko" : "on " + day[i] + " " + month[i]);
            else out.add(native_ ? day[i] + (tarikh ? "" : " tarikh ko") : "on the " + nth(Integer.parseInt(day[i])));
        }
        return out;
    }

    private static boolean digits(String s) { return Character.isDigit(s.charAt(0)); }

    static String nth(int d) { return d + (d >= 11 && d <= 13 ? "th" : d % 10 == 1 ? "st" : d % 10 == 2 ? "nd" : d % 10 == 3 ? "rd" : "th"); }
}
