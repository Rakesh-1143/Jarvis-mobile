package com.growthos.jarvis;

import java.util.function.Function;

/**
 * Writes out money, times, dates, phone numbers, codes and sums the way people in India say them: "₹1,25,000" is "one lakh
 * twenty five thousand rupees", "9876543210" is read digit by digit. The phone's own voice does this by itself; the voice
 * engine ({@link VoiceModel}) reads letters, and stumbles over long numbers and "₹". For English and Hindi sentences.
 * Plain Java (SayNumbersTest).
 */
final class SayNumbers {
    private SayNumbers() { }

    private static final String[] SMALL = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(" ");
    private static final String[] TENS = "zero ten twenty thirty forty fifty sixty seventy eighty ninety".split(" ");
    private static final String[] MONTHS = "January February March April May June July August September October November December".split(" ");
    private static final String MONTH = "(?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|June?|July?|Aug(?:ust)?|Sep(?:t(?:ember)?)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)";
    /** 12, 1,250, 1,25,000, with or without a part after the point. */
    private static final String NUMBER = "\\d+(?:,\\d{2,3})*(?:\\.\\d+)?", BIG = "(?:\\s*(lakhs?|crores?|thousand|hundred|million|billion|trillion|k|cr|L)\\b)?";

    private static final Pattern RUPEES = Pattern.compile("(?:₹|\\bRs\\.?|\\bINR)\\s*(" + NUMBER + ")" + BIG + "(?:\\s*/-)?(?:\\s*rupees\\b)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern FOREIGN = Pattern.compile("([$€£])\\s*(" + NUMBER + ")" + BIG);
    private static final Pattern DAY_FIRST = Pattern.compile("(?<![\\d/])(0?[1-9]|[12]\\d|3[01])([/.-])(0?[1-9]|1[0-2])\\2(\\d{4}|\\d{2})(?![\\d/])");
    private static final Pattern YEAR_FIRST = Pattern.compile("(?<!\\d)(\\d{4})-(0[1-9]|1[0-2])-(0[1-9]|[12]\\d|3[01])(?!\\d)");
    private static final Pattern CLOCK = Pattern.compile("(?<![\\d:])(\\d{1,2}):([0-5]\\d)(?::[0-5]\\d)?(?:\\s*([ap])\\.?\\s?m\\b\\.?)?(?![\\d:])", Pattern.CASE_INSENSITIVE);
    private static final Pattern HOUR = Pattern.compile("\\b(\\d{1,2})\\s*([ap])\\.?\\s?m\\b\\.?(?!\\w)", Pattern.CASE_INSENSITIVE);
    private static final Pattern PHONE = Pattern.compile("(?<![\\d.,])(?:\\+?91[\\s-]?)?([6-9]\\d{4})[\\s-]?(\\d{5})(?![\\d])");
    private static final Pattern CODE = Pattern.compile("(?i)\\b(otp|code|pin|pincode|password|pnr|account|ending(?: in| with)?|a/c|card|ticket|order|train|flight|bus|room|flat|number|no\\.?|id)((?:\\s+(?:is|was|no\\.?|number|code|:|-)|\\s*[:#-])*\\s*)(\\d{3,})\\b(?![.,:/]\\d)");
    private static final Pattern PERCENT = Pattern.compile("(-?)(" + NUMBER + ")\\s?%");
    private static final Pattern OUT_OF = Pattern.compile("(?<![\\d/.,])(\\d{1,3})/(\\d{1,3})(?![\\d/])");
    private static final Pattern RANGE = Pattern.compile("(?<![\\d.,:/-])(\\d{1,4})\\s?[-–]\\s?(\\d{1,4})(?![\\d.,:/-])");
    private static final Pattern DAY_MONTH = Pattern.compile("(?<![\\d.,:/])(\\d{1,2})\\s+(" + MONTH + ")\\b|\\b(" + MONTH + ")\\s+(\\d{1,2})\\b(?![.,:/%]?\\d|\\s*[ap]\\.?m\\b)");
    private static final Pattern ORDINAL = Pattern.compile("\\b(\\d{1,3})(?:st|nd|rd|th)\\b");
    private static final Pattern MATHS = Pattern.compile("(?<=\\d)\\s*([+=×÷])\\s*(?=-?\\d)|(?<=\\d)\\s+([-−])\\s+(?=\\d)");
    /** 1999 and 2027, unless something is counted; older ones after "in", "from"... */
    private static final Pattern YEAR = Pattern.compile("(?<![\\w.,:/-])((?:19|20)\\d\\d|(?<=\\b(?:in|to|from|since|until|till|by|of|year|about|around|after|before)\\s)1[1-8]\\d\\d)(?![\\w%-]|[.,:/]\\d|\\s+(?:rupees|dollars|people|metres?|meters?|steps|km|kg|runs|points|times|days|hours|minutes|seconds|messages|emails|calories|views|likes|followers)\\b)", Pattern.CASE_INSENSITIVE);
    private static final Pattern MINUS = Pattern.compile("(?<![\\w)])[-−](?=\\d)");
    private static final Pattern PLAIN = Pattern.compile("(?<![\\w.])(" + NUMBER + ")(?![\\d])(?:(\\s?)(km/h|kmph|km|kg|kgs|cm|mm|ml|mg|gb|mb|kb|tb|mbps|kwh|hrs?|mins?|secs?|sq\\.? ?ft|ft)\\b)?", Pattern.CASE_INSENSITIVE);

    /** The sentence with every number in words. */
    static String words(String t) {
        if (t == null || !Pattern.matches("[\\s\\S]*[\\d₹$€£&%@][\\s\\S]*", t)) return tidy(t == null ? "" : t);
        t = each(RUPEES, t, m -> money(m.group(1), m.group(2), "rupee", "rupees", "paisa"));
        t = each(FOREIGN, t, m -> { int k = "$€£".indexOf(m.group(1)); return money(m.group(2), m.group(3), new String[]{"dollar", "euro", "pound"}[k], new String[]{"dollars", "euros", "pounds"}[k], k == 2 ? "pence" : "cents"); });
        t = each(YEAR_FIRST, t, m -> date(m.group(3), m.group(2), m.group(1)));
        t = each(DAY_FIRST, t, m -> date(m.group(1), m.group(3), m.group(4).length() == 2 ? "20" + m.group(4) : m.group(4)));
        t = each(CLOCK, t, m -> clock(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), m.group(3), m.group()));
        t = each(HOUR, t, m -> clock(Integer.parseInt(m.group(1)), 0, m.group(2), m.group()));
        t = each(PHONE, t, m -> digits(m.group(1)) + ", " + digits(m.group(2)));
        t = each(CODE, t, m -> m.group(1) + m.group(2) + digits(m.group(3)));
        t = each(PERCENT, t, m -> (m.group(1).isEmpty() ? "" : "minus ") + number(m.group(2)) + " percent");
        t = each(OUT_OF, t, m -> { int a = Integer.parseInt(m.group(1)), b = Integer.parseInt(m.group(2)); return a == 1 && b == 2 ? "half" : words(a) + (a > 12 && b <= 10 ? " for " : a <= b && b >= 10 ? " out of " : " by ") + words(b); });
        t = each(MATHS, t, m -> { String s = m.group(1) != null ? m.group(1) : "-"; return s.equals("+") ? " plus " : s.equals("=") ? " equals " : s.equals("×") ? " times " : s.equals("÷") ? " divided by " : " minus "; });
        t = each(RANGE, t, m -> m.group(1) + " to " + m.group(2));
        t = each(DAY_MONTH, t, m -> m.group(1) != null ? ordinal(Integer.parseInt(m.group(1))) + " " + m.group(2) : m.group(3) + " " + ordinal(Integer.parseInt(m.group(4))));
        t = each(ORDINAL, t, m -> ordinal(Integer.parseInt(m.group(1))));
        t = each(YEAR, t, m -> year(Integer.parseInt(m.group(1))));
        t = MINUS.matcher(t).replaceAll("minus ");
        t = each(PLAIN, t, m -> number(m.group(1)) + (m.group(3) == null ? "" : " " + unit(m.group(3), m.group(1).equals("1"))));
        return tidy(t);
    }

    /** Signs and short forms that are read wrongly or not at all. */
    private static String tidy(String t) {
        t = Pattern.replaceAll(t, "\\s*&\\s*", " and ", "(?<=[\\w])@(?=\\w+\\.\\w)", " at ", "(?i)\\bgmail\\.com\\b", "gmail dot com", "(?i)(?<=\\w)\\.(com|in|org|net)\\b", " dot $1",
                "(?i)\\bvs\\b\\.?", "versus", "(?i)\\betc\\b\\.?", "et cetera", "(?i)\\bapprox\\b\\.?", "approximately", "(?i)\\be\\.g\\.,?", "for example,", "(?i)\\bi\\.e\\.,?", "that is,", "\\s{2,}", " ");
        return t.trim();
    }

    private static String each(Pattern p, String t, Function<Matcher, String> by) {
        Matcher m = p.matcher(t);
        if (!m.find()) return t;
        StringBuilder out = new StringBuilder();
        int at = 0;
        do { out.append(t, at, m.start()).append(by.apply(m)); at = m.end(); } while (m.find());
        return out.append(t, at, t.length()).toString();
    }

    private static String money(String n, String big, String one, String many, String small) {
        String whole = n.replace(",", "");
        if (big != null) return number(n) + " " + big(big) + " " + many;
        int dot = whole.indexOf('.');
        if (dot < 0) return number(n) + " " + (whole.equals("1") ? one : many);
        String part = (whole.substring(dot + 1) + "0").substring(0, 2);
        int p = Integer.parseInt(part);
        String first = whole.substring(0, dot);
        return number(first) + " " + (first.equals("1") ? one : many) + (p == 0 ? "" : " " + words(p) + " " + small);
    }

    private static String big(String b) {
        switch (b) { case "k": case "K": return "thousand"; case "cr": case "Cr": case "CR": return "crore"; case "L": case "l": return "lakh"; default: return b; }
    }

    private static String date(String day, String month, String year) { return ordinal(Integer.parseInt(day)) + " " + MONTHS[Integer.parseInt(month) - 1] + " " + year(Integer.parseInt(year)); }

    private static String clock(int h, int m, String half, String as) {
        if (h > 24 || half != null && (h == 0 || h > 12)) return as;
        String time = words(h) + (m == 0 ? half == null ? " o'clock" : "" : m < 10 ? " oh " + words(m) : " " + words(m));
        // "at 6 a.m." ends the sentence too.
        return half == null ? time : time + (half.equalsIgnoreCase("a") ? " AM" : " PM") + (as.endsWith(".") ? "." : "");
    }

    /** "12", "1,25,000", "3.75" in words. */
    static String number(String n) {
        n = n.replace(",", "");
        int dot = n.indexOf('.');
        String whole = dot < 0 ? n : n.substring(0, dot);
        // Ten digits and more, or a number that begins with 0: nobody says those as an amount.
        String said = whole.length() > 9 || whole.length() > 1 && whole.startsWith("0") ? digits(whole) : words(Long.parseLong(whole));
        return dot < 0 ? said : said + " point " + digits(n.substring(dot + 1));
    }

    static String digits(String d) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < d.length(); i++) {
            if (i > 0) b.append(d.length() > 5 && i % 3 == 0 && d.length() - i >= 3 ? ", " : " ");
            b.append(SMALL[d.charAt(i) - '0']);
        }
        return b.toString();
    }

    /** With lakhs and crores: 125000 is "one lakh twenty five thousand". */
    static String words(long n) {
        if (n < 20) return SMALL[(int) n];
        if (n < 100) return TENS[(int) n / 10] + (n % 10 == 0 ? "" : " " + SMALL[(int) n % 10]);
        if (n < 1000) return SMALL[(int) n / 100] + " hundred" + (n % 100 == 0 ? "" : " and " + words(n % 100));
        long[] size = {10_000_000, 100_000, 1000};
        String[] name = {"crore", "lakh", "thousand"};
        for (int i = 0; i < 3; i++) if (n >= size[i]) return words(n / size[i]) + " " + name[i] + (n % size[i] == 0 ? "" : (n % size[i] < 100 ? " and " : " ") + words(n % size[i]));
        return String.valueOf(n);
    }

    /** 2027 is "twenty twenty seven", 2005 "two thousand five", 1999 "nineteen ninety nine". */
    static String year(int y) {
        if (y >= 2000 && y < 2010 || y < 1100 || y > 2099) return words(y).replace(" and ", " ");
        int b = y % 100;
        return words(y / 100) + (b == 0 ? " hundred" : b < 10 ? " oh " + words(b) : " " + words(b));
    }

    static String ordinal(int n) {
        String w = words(n);
        int at = Math.max(w.lastIndexOf(' '), -1) + 1;
        String last = w.substring(at), th;
        switch (last) {
            case "one": th = "first"; break; case "two": th = "second"; break; case "three": th = "third"; break; case "five": th = "fifth"; break;
            case "eight": th = "eighth"; break; case "nine": th = "ninth"; break; case "twelve": th = "twelfth"; break;
            default: th = last.endsWith("y") ? last.substring(0, last.length() - 1) + "ieth" : last + "th";
        }
        return w.substring(0, at) + th;
    }

    private static String unit(String u, boolean one) {
        switch (u.toLowerCase(java.util.Locale.ROOT).replace(" ", "")) {
            case "km/h": case "kmph": return "kilometres per hour";
            case "km": return one ? "kilometre" : "kilometres";
            case "kg": case "kgs": return one ? "kilo" : "kilos";
            case "cm": return one ? "centimetre" : "centimetres";
            case "mm": return one ? "millimetre" : "millimetres";
            case "ml": return "millilitres";
            case "mg": return "milligrams";
            case "gb": return "GB"; case "mb": return "MB"; case "kb": return "KB"; case "tb": return "TB"; case "mbps": return "MB per second"; case "kwh": return "units";
            case "hr": case "hrs": return one ? "hour" : "hours";
            case "min": case "mins": return one ? "minute" : "minutes";
            case "sec": case "secs": return one ? "second" : "seconds";
            case "ft": return "feet";
            default: return "square feet";
        }
    }

    // ---- Hindi ----

    /** 0 to 99: in Hindi each has a name of its own. */
    private static final String[] HINDI = ("शून्य एक दो तीन चार पाँच छह सात आठ नौ दस ग्यारह बारह तेरह चौदह पंद्रह सोलह सत्रह अठारह उन्नीस बीस इक्कीस बाईस तेईस चौबीस पच्चीस छब्बीस सत्ताईस अट्ठाईस उनतीस "
            + "तीस इकतीस बत्तीस तैंतीस चौंतीस पैंतीस छत्तीस सैंतीस अड़तीस उनतालीस चालीस इकतालीस बयालीस तैंतालीस चौवालीस पैंतालीस छियालीस सैंतालीस अड़तालीस उनचास "
            + "पचास इक्यावन बावन तिरपन चौवन पचपन छप्पन सत्तावन अट्ठावन उनसठ साठ इकसठ बासठ तिरसठ चौंसठ पैंसठ छियासठ सड़सठ अड़सठ उनहत्तर "
            + "सत्तर इकहत्तर बहत्तर तिहत्तर चौहत्तर पचहत्तर छिहत्तर सतहत्तर अठहत्तर उनासी अस्सी इक्यासी बयासी तिरासी चौरासी पचासी छियासी सत्तासी अट्ठासी नवासी "
            + "नब्बे इक्यानवे बानवे तिरानवे चौरानवे पचानवे छियानवे सत्तानवे अट्ठानवे निन्यानवे").split(" ");
    private static final Pattern HINDI_RUPEES = Pattern.compile("(?:₹|\\bRs\\.?|रु\\.?|रू\\.?)\\s*(" + NUMBER + ")(\\s*(?:लाख|करोड़|करोड़|हज़ार|हज़ार|हजार|सौ))?(?:\\s*/-)?(?:\\s*(?:रुपये|रुपए|रुपया))?");
    private static final Pattern HINDI_CLOCK = Pattern.compile("(?<![\\d:])(\\d{1,2}):([0-5]\\d)(?![\\d:])(\\s*बजे)?");
    private static final Pattern HINDI_CODE = Pattern.compile("(?i)((?:ओटीपी|otp|कोड|code|पिन|pin|नंबर|नम्बर)\\s*(?:है|:|-)?\\s*)(\\d{3,})(?![.,]?\\d)");
    private static final Pattern HINDI_PLAIN = Pattern.compile("(?<![\\d.])" + NUMBER);

    /** A Hindi sentence with every number in words: "₹250" is "दो सौ पचास रुपये", "7:30" is "साढ़े सात". */
    static String hindi(String t) {
        StringBuilder b = new StringBuilder();
        for (char c : t.toCharArray()) b.append(Character.isDigit(c) ? Character.forDigit(Character.digit(c, 10), 10) : c);
        t = b.toString();
        if (!Pattern.matches("[\\s\\S]*[\\d&][\\s\\S]*", t)) return t;
        t = each(HINDI_RUPEES, t, m -> hindiNumber(m.group(1)) + (m.group(2) == null ? "" : " " + m.group(2).trim()) + (m.group(1).equals("1") && m.group(2) == null ? " रुपया" : " रुपये"));
        t = each(HINDI_CLOCK, t, m -> hindiClock(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), m.group(3) == null ? "" : " बजे"));
        t = each(PHONE, t, m -> hindiDigits(m.group(1)) + ", " + hindiDigits(m.group(2)));
        t = each(HINDI_CODE, t, m -> m.group(1) + hindiDigits(m.group(2)));
        t = each(PERCENT, t, m -> (m.group(1).isEmpty() ? "" : "माइनस ") + hindiNumber(m.group(2)) + " प्रतिशत");
        t = each(HINDI_PLAIN, t, m -> hindiNumber(m.group()));
        return Pattern.replaceAll(t, "\\s*&\\s*", " और ", "\\s{2,}", " ").trim();
    }

    private static String hindiClock(int h, int m, String after) {
        if (h > 24) return h + ":" + m + after;
        if (m > 0 && m < 10) return hindi(h) + " बजकर " + hindi(m) + " मिनट";
        return (m == 0 ? hindi(h) : m != 30 ? hindi(h) + " " + hindi(m) : h == 1 ? "डेढ़" : h == 2 ? "ढाई" : "साढ़े " + hindi(h)) + after;
    }

    private static String hindiNumber(String n) {
        n = n.replace(",", "");
        int dot = n.indexOf('.');
        String whole = dot < 0 ? n : n.substring(0, dot);
        String said = whole.length() > 9 || whole.length() > 1 && whole.startsWith("0") ? hindiDigits(whole) : hindi(Long.parseLong(whole));
        return dot < 0 ? said : said + " दशमलव " + hindiDigits(n.substring(dot + 1));
    }

    private static String hindiDigits(String d) {
        StringBuilder b = new StringBuilder();
        for (char c : d.toCharArray()) b.append(b.length() == 0 ? "" : " ").append(HINDI[c - '0']);
        return b.toString();
    }

    /** 125000 is "एक लाख पच्चीस हज़ार", 1947 "उन्नीस सौ सैंतालीस". */
    static String hindi(long n) {
        if (n < 100) return HINDI[(int) n];
        if (n < 1000 || n >= 1100 && n < 2000) return hindi(n / 100) + " सौ" + (n % 100 == 0 ? "" : " " + hindi(n % 100));
        long size = n >= 10_000_000 ? 10_000_000 : n >= 100_000 ? 100_000 : 1000;
        return hindi(n / size) + (size == 1000 ? " हज़ार" : size == 100_000 ? " लाख" : " करोड़") + (n % size == 0 ? "" : " " + hindi(n % size));
    }
}
