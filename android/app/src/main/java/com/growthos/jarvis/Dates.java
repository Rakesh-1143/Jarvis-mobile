package com.growthos.jarvis;

import java.util.Calendar;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Date maths on the phone: "how many days until Christmas", "days left for 15 August", "what day is
 * 26 January". Holidays with a fixed date only (festivals that move each year go to Gemini).
 * Plain Java, unit-tested.
 */
final class Dates {
    private Dates() { }

    static final String[] MONTHS = {"january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december"};
    private static final String MONTH = "(january|february|march|april|may|june|july|august|september|october|november|december|jan|feb|mar|apr|jun|jul|aug|sep|sept|oct|nov|dec)";
    private static final Pattern DM = Pattern.compile("^(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th)?\\s+(?:of\\s+)?" + MONTH + "(?:\\s+(\\d{4}))?$");
    private static final Pattern MD = Pattern.compile("^" + MONTH + "\\s+(\\d{1,2})(?:st|nd|rd|th)?(?:\\s+(\\d{4}))?$");
    private static final String[][] HOLIDAYS = {
            {"christmas|christmas day|xmas", "12-25", "Christmas"}, {"new year|new year's day|new years day|new years", "01-01", "New Year's Day"},
            {"new year's eve|new years eve", "12-31", "New Year's Eve"}, {"independence day|august 15", "08-15", "Independence Day"},
            {"republic day", "01-26", "Republic Day"}, {"gandhi jayanti", "10-02", "Gandhi Jayanti"}, {"valentine's day|valentines day|valentine day", "02-14", "Valentine's Day"},
            {"children's day|childrens day", "11-14", "Children's Day"}, {"teachers day|teacher's day|teachers' day", "09-05", "Teachers' Day"},
            {"women's day|womens day", "03-08", "Women's Day"}, {"telangana formation day|telangana day", "06-02", "Telangana Formation Day"},
            {"christmas eve|christmas eve day", "12-24", "Christmas Eve"}, {"halloween", "10-31", "Halloween"},
            {"world environment day|environment day", "06-05", "World Environment Day"}, {"yoga day|international yoga day", "06-21", "International Yoga Day"}};

    private static final String[] ORDINALS = {"first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth",
            "eleventh", "twelfth", "thirteenth", "fourteenth", "fifteenth", "sixteenth", "seventeenth", "eighteenth", "nineteenth", "twentieth"};

    /** Day numbers said as words, as the recognizer often writes them: "twenty fifth" → "25", "fifteenth" → "15", "thirty first" → "31". */
    static String dayWords(String t) {
        String s = t;
        for (int i = ORDINALS.length - 1; i >= 0; i--) {
            if (i < 9) {
                s = s.replaceAll("\\btwenty[ -]" + ORDINALS[i] + "\\b", String.valueOf(21 + i));
                if (i == 0) s = s.replaceAll("\\bthirty[ -]first\\b", "31");
            }
        }
        s = s.replaceAll("\\bthirtieth\\b", "30");
        for (int i = ORDINALS.length - 1; i >= 0; i--) s = s.replaceAll("\\b" + ORDINALS[i] + "\\b", String.valueOf(i + 1));
        return s;
    }

    /** {"MM-DD", spoken name} for a holiday or a date like "25 december" or "twenty fifth of december", or null. */
    static String[] parse(String what) {
        String w = what == null ? "" : what.toLowerCase(Locale.ROOT).replaceAll("[?.!]", "").replaceFirst("^(?:the\\s+|next\\s+|this\\s+)", "").trim();
        if (w.matches(".*\\b(?:first|second|third|\\w+th|twentieth|thirtieth)\\b.*") && w.matches(".*\\b" + MONTH + "\\b.*")) w = dayWords(w).replaceFirst("^the\\s+", "");
        for (String[] h : HOLIDAYS) if (w.matches("(?:" + h[0] + ")")) return new String[]{h[1], h[2]};
        Matcher m = DM.matcher(w);
        String mo = null, d = null;
        if (m.matches()) { d = m.group(1); mo = m.group(2); }
        else if ((m = MD.matcher(w)).matches()) { mo = m.group(1); d = m.group(2); }
        if (mo == null) return null;
        int month = monthIndex(mo) + 1, day = Integer.parseInt(d);
        if (month <= 0 || day < 1 || day > daysIn(month)) return null;
        return new String[]{String.format(Locale.ROOT, "%02d-%02d", month, day), day + " " + cap(MONTHS[month - 1])};
    }

    private static final String ORD = "(?:(?:twenty[ -])?(?:first|second|third|fourth|fifth|sixth|seventh|eighth|ninth)|thirty[ -]first|thirtieth|twentieth"
            + "|tenth|eleventh|twelfth|thirteenth|fourteenth|fifteenth|sixteenth|seventeenth|eighteenth|nineteenth)";
    /** "may" is a month only when no sentence goes on after it ("the first may i come" is not 1 May). */
    private static final String MONTH_NEAR = MONTH.replace("|may|", "|may(?!\\s+(?:i|we|you|he|she|they|it|be|have|not|also|come|go|see|need|get|take|want|well)\\b)|");
    /** Not a day: "march second week", "march first half". */
    private static final String NOT_DAY = "(?!\\s+(?:week|weeks|weekend|half|quarter|time|round|day|days|month|year)\\b)";
    private static final Pattern ORD_BEFORE = Pattern.compile("\\b(" + ORD + ")(?=\\s+(?:of\\s+)?" + MONTH_NEAR + "\\b)");
    private static final Pattern ORD_AFTER = Pattern.compile("(?<!\\b(?:i|we|you|he|she|they|it|who|that|this)\\s)\\b" + MONTH_NEAR + "(\\s+(?:the\\s+)?)(" + ORD + ")\\b" + NOT_DAY);

    /** Day words only right next to a month ("twenty fifth december", "march the second"), never elsewhere in a sentence. */
    private static String dayWordsNearMonth(String t) {
        Matcher m = ORD_BEFORE.matcher(t);
        StringBuffer b = new StringBuffer();
        while (m.find()) m.appendReplacement(b, dayWords(m.group(1)));
        m.appendTail(b);
        m = ORD_AFTER.matcher(b.toString());
        StringBuffer c = new StringBuffer();
        while (m.find()) m.appendReplacement(c, m.group(1) + " " + dayWords(m.group(3)));
        m.appendTail(c);
        return c.toString();
    }

    /** A date somewhere inside a sentence ("Amma's birthday is on 12 March"), as "MM-DD", or null. */
    static String find(String text) {
        if (text == null) return null;
        text = dayWordsNearMonth(text.toLowerCase(Locale.ROOT));
        Matcher m = Pattern.compile("\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+(?:of\\s+)?" + MONTH + "\\b|\\b" + MONTH + "\\s+(\\d{1,2})(?:st|nd|rd|th)?\\b").matcher(text.toLowerCase(Locale.ROOT));
        if (!m.find()) return null;
        String[] p = m.group(1) != null ? parse(m.group(1) + " " + m.group(2)) : parse(m.group(3) + " " + m.group(4));
        return p == null ? null : p[0];
    }

    private static int monthIndex(String mo) {
        String m = mo.equals("sept") ? "sep" : mo;
        for (int i = 0; i < MONTHS.length; i++) if (MONTHS[i].startsWith(m)) return i;
        return -1;
    }

    private static int daysIn(int month) { return month == 2 ? 29 : (month == 4 || month == 6 || month == 9 || month == 11) ? 30 : 31; }

    /** Midnight of the next time this "MM-DD" comes (today counts). 29 February waits for a leap year. */
    static long next(String mmdd, long now) {
        String[] p = mmdd.split("-");
        int month = Integer.parseInt(p[0]) - 1, day = Integer.parseInt(p[1]);
        Calendar today = midnight(now);
        Calendar c = (Calendar) today.clone();
        for (int y = 0; y < 8; y++) {
            c.clear();
            c.setLenient(false);
            try {
                c.set(today.get(Calendar.YEAR) + y, month, day, 0, 0, 0);
                if (c.getTimeInMillis() >= today.getTimeInMillis()) return c.getTimeInMillis();
            } catch (Exception ex) { ErrorLog.ignored("Dates.next", ex); /* no 29 February this year */ }
        }
        return today.getTimeInMillis();
    }

    static long daysUntil(String mmdd, long now) {
        Calendar a = midnight(now), b = Calendar.getInstance();
        b.setTimeInMillis(next(mmdd, now));
        long days = 0;
        while (a.before(b)) { a.add(Calendar.DAY_OF_YEAR, 1); days++; } // counts calendar days, safe across clock changes
        return days;
    }

    /** "Boss, Christmas is in 24 days, on Friday, 25 December." */
    static String untilSentence(String mmdd, String name, long now) {
        long days = daysUntil(mmdd, now);
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(next(mmdd, now));
        String on = cap(Reminders.DAYS[(c.get(Calendar.DAY_OF_WEEK) + 5) % 7]) + ", " + c.get(Calendar.DAY_OF_MONTH) + " " + cap(MONTHS[c.get(Calendar.MONTH)]);
        if (days == 0) return "Boss, " + name + " is today!";
        if (days == 1) return "Boss, " + name + " is tomorrow, " + on + ".";
        return "Boss, " + name + " is in " + days + " days, on " + on + ".";
    }

    /** "15 August 2027 is a Sunday." (this year's date, or next year's if it has passed) */
    static String dayOf(String mmdd, String name, long now) {
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(next(mmdd, now));
        return name + " " + c.get(Calendar.YEAR) + " is a " + cap(Reminders.DAYS[(c.get(Calendar.DAY_OF_WEEK) + 5) % 7]) + ".";
    }

    private static Calendar midnight(long t) {
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(t);
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        return c;
    }

    private static String cap(String w) { return Character.toUpperCase(w.charAt(0)) + w.substring(1); }
}
