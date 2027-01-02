package com.growthos.jarvis;

import java.util.function.Function;

/**
 * Numbers in a Telugu sentence, in words: "₹250" is "రెండు వందల యాభై రూపాయలు", "7:30 PM" is "రాత్రి ఏడున్నర". For the copied voice,
 * which reads letters ({@link CopySpell}); the phone's own Telugu voice does this by itself. {@link SayNumbers} has English and
 * Hindi. Plain Java (CopyVoiceTest).
 */
final class SayTelugu {
    private SayTelugu() { }

    private static final String[] SMALL = "సున్నా ఒకటి రెండు మూడు నాలుగు ఐదు ఆరు ఏడు ఎనిమిది తొమ్మిది పది పదకొండు పన్నెండు పదమూడు పద్నాలుగు పదిహేను పదహారు పదిహేడు పద్దెనిమిది పంతొమ్మిది".split(" ");
    private static final String[] TENS = "- పది ఇరవై ముప్పై నలభై యాభై అరవై డెబ్బై ఎనభై తొంభై".split(" ");
    private static final String[] MONTHS = "జనవరి ఫిబ్రవరి మార్చి ఏప్రిల్ మే జూన్ జులై ఆగస్టు సెప్టెంబర్ అక్టోబర్ నవంబర్ డిసెంబర్".split(" ");
    private static final String NUMBER = "\\d+(?:,\\d{2,3})*(?:\\.\\d+)?";

    private static final Pattern RUPEES = Pattern.compile("(?:₹|\\bRs\\.?|రూ\\.?)\\s*(" + NUMBER + ")(\\s*(?:లక్షలు|లక్షల|లక్ష|కోట్లు|కోట్ల|కోటి|వేలు|వేల|వందలు|వందల|lakhs?|crores?))?(?:\\s*/-)?(?:\\s*(?:రూపాయలు|రూపాయల))?");
    private static final Pattern DATE = Pattern.compile("(?<![\\d/])(0?[1-9]|[12]\\d|3[01])([/.-])(0?[1-9]|1[0-2])\\2(\\d{4}|\\d{2})(?![\\d/])");
    private static final Pattern CLOCK = Pattern.compile("(?<![\\d:])(\\d{1,2}):([0-5]\\d)(?![\\d:])(?:\\s*([ap])\\.?\\s?m\\b\\.?)?(\\s*గంటల|\\s*(?:కి|కు)(?![\\u0c00-\\u0c7f]))?", Pattern.CASE_INSENSITIVE);
    private static final Pattern HOUR = Pattern.compile("(?<![\\d:.,])(\\d{1,2})\\s*([ap])\\.?\\s?m\\b\\.?(\\s*(?:కి|కు)(?![\\u0c00-\\u0c7f]))?", Pattern.CASE_INSENSITIVE);
    private static final Pattern PHONE = Pattern.compile("(?<![\\d.,])(?:\\+?91[\\s-]?)?([6-9]\\d{4})[\\s-]?(\\d{5})(?![\\d])");
    private static final Pattern CODE = Pattern.compile("(?i)((?:ఓటీపీ|otp|కోడ్|code|పిన్|pin|నంబర్|నెంబర్|number)\\s*(?:అంటే|:|-)?\\s*)(\\d{3,})(?![.,]?\\d)");
    private static final Pattern PERCENT = Pattern.compile("(-?)(" + NUMBER + ")\\s?%");
    private static final Pattern RANGE = Pattern.compile("(?<![\\d.,:/-])(\\d{1,4})\\s?[-–]\\s?(\\d{1,4})(?![\\d.,:/-])");
    private static final Pattern PLACE = Pattern.compile("(?<![\\d.,])(\\d{1,6})\\s?వ(?![\\u0c00-\\u0c7f])");
    private static final Pattern PLAIN = Pattern.compile("(-?)(?<![\\d.])(" + NUMBER + ")(?:\\s?(km/h|kmph|km|kg|kgs|cm|mm|ml|mg|gb|mb|hrs?|mins?|secs?)\\b)?(?=(\\s+[\\u0c05-\\u0c39])?)", Pattern.CASE_INSENSITIVE);

    /** The sentence with every number in words. */
    static String numbers(String t) {
        StringBuilder b = new StringBuilder();
        for (char c : t.toCharArray()) b.append(Character.isDigit(c) ? Character.forDigit(Character.digit(c, 10), 10) : c); // "౫" too
        t = b.toString();
        if (!Pattern.matches("[\\s\\S]*\\d[\\s\\S]*", t)) return t;
        t = each(RUPEES, t, m -> {
            String n = m.group(1), big = m.group(2) == null ? "" : big(m.group(2).trim(), n);
            return n.equals("1") && big.isEmpty() ? "ఒక రూపాయి" : number(n, true) + big + " రూపాయలు";
        });
        t = each(DATE, t, m -> MONTHS[Integer.parseInt(m.group(3)) - 1] + " " + number(m.group(1), false) + ", " + number(m.group(4).length() == 2 ? "20" + m.group(4) : m.group(4), false));
        t = each(CLOCK, t, m -> clock(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), m.group(3), m.group(4) == null ? "" : m.group(4).trim()));
        t = each(HOUR, t, m -> clock(Integer.parseInt(m.group(1)), 0, m.group(2), m.group(3) == null ? "" : m.group(3).trim()));
        t = each(PHONE, t, m -> digits(m.group(1)) + ", " + digits(m.group(2)));
        t = each(CODE, t, m -> m.group(1) + digits(m.group(2)));
        t = each(PERCENT, t, m -> (m.group(1).isEmpty() ? "" : "మైనస్ ") + number(m.group(2), true) + " శాతం");
        t = each(RANGE, t, m -> m.group(1) + " నుంచి " + m.group(2));
        t = each(PLACE, t, m -> place(words(Long.parseLong(m.group(1)), false)));
        return each(PLAIN, t, m -> (m.group(1).isEmpty() ? "" : "మైనస్ ") + number(m.group(2), m.group(3) != null || m.group(4) != null) + (m.group(3) == null ? "" : " " + unit(m.group(3), m.group(2).equals("1"))));
    }

    private static String each(Pattern p, String t, Function<Matcher, String> by) {
        Matcher m = p.matcher(t);
        if (!m.find()) return t;
        StringBuilder out = new StringBuilder();
        int at = 0;
        do { out.append(t, at, m.start()).append(by.apply(m)); at = m.end(); } while (m.find());
        return out.append(t, at, t.length()).toString();
    }

    /** "2 లక్షలు" before rupees is "రెండు లక్షల". */
    private static String big(String b, String n) {
        boolean one = n.equals("1");
        if (b.startsWith("లక్ష") || b.startsWith("lakh")) return one ? " లక్ష" : " లక్షల";
        if (b.startsWith("కో") || b.startsWith("crore")) return one ? " కోటి" : " కోట్ల";
        return b.startsWith("వే") ? " వేల" : " వందల";
    }

    /** then = what is joined to the time: "గంటల" (the word goes on: "గంటలకు"), "కి", or nothing. */
    private static String clock(int h, int m, String half, String then) {
        if (h > 24 || h == 0 && half != null) return h + ":" + m + " " + then;
        String day = half == null ? "" : half.equalsIgnoreCase("a") ? (h == 12 ? "రాత్రి " : "ఉదయం ") : h == 12 || h < 4 ? "మధ్యాహ్నం " : h < 7 ? "సాయంత్రం " : "రాత్రి ", w = words(h, false);
        boolean hours = then.startsWith("గ");
        if (m == 30) return day + w + "న్నర" + (hours ? " " : "") + then;
        if (m == 0) return day + (h == 1 ? "ఒంటి గంట" : w + " గంటల") + (hours ? "" : then.isEmpty() ? h == 1 ? "" : "ు" : then);
        return day + w + (m < 10 ? " గంటల " + words(m, false) + " నిమిషాల" + (hours ? "" : then.isEmpty() ? "ు" : then) : " " + words(m, false) + (hours ? " " : "") + then);
    }

    /** "రెండు" is "రెండవ", "ఇరవై" is "ఇరవయ్యవ". */
    private static String place(String w) {
        char end = w.charAt(w.length() - 1);
        return end == 'ై' ? w.substring(0, w.length() - 1) + "య్యవ" : end == 'ు' || end == 'ి' ? w.substring(0, w.length() - 1) + "వ" : w + "వ";
    }

    /** before: what is counted comes next ("రెండు వందల మంది", "ఒక గంట"). */
    private static String number(String n, boolean before) {
        n = n.replace(",", "");
        int dot = n.indexOf('.');
        String whole = dot < 0 ? n : n.substring(0, dot);
        String said = whole.length() > 9 || whole.length() > 1 && whole.startsWith("0") ? digits(whole) : words(Long.parseLong(whole), before && dot < 0);
        return dot < 0 ? said : said + " పాయింట్ " + digits(n.substring(dot + 1));
    }

    private static String digits(String d) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < d.length(); i++) b.append(i == 0 ? "" : d.length() > 5 && i % 3 == 0 && d.length() - i >= 3 ? ", " : " ").append(SMALL[d.charAt(i) - '0']);
        return b.toString();
    }

    /** 125000 is "లక్షా ఇరవై ఐదు వేలు", 1947 "పంతొమ్మిది వందల నలభై ఏడు". */
    static String words(long n, boolean before) {
        if (n == 1 && before) return "ఒక";
        if (n < 20) return SMALL[(int) n];
        if (n < 100) return TENS[(int) n / 10] + (n % 10 == 0 ? "" : " " + (n % 10 == 1 && before ? "ఒక్క" : SMALL[(int) n % 10]));
        if (n < 1000 || n >= 1100 && n < 2000) return n / 100 == 1 ? n == 100 ? "వంద" : "నూట " + words(n % 100, before) : words(n / 100, false) + rest(n % 100, " వందలు", " వందల", before);
        if (n < 100_000) return n / 1000 == 1 ? "వెయ్యి" + (n == 1000 ? "" : " " + words(n % 1000, before)) : words(n / 1000, false) + rest(n % 1000, " వేలు", " వేల", before);
        if (n < 10_000_000) return n / 100_000 == 1 ? n == 100_000 ? "లక్ష" : "లక్షా " + words(n % 100_000, before) : words(n / 100_000, false) + rest(n % 100_000, " లక్షలు", " లక్షల", before);
        return n / 10_000_000 == 1 ? n == 10_000_000 ? "కోటి" : "కోటీ " + words(n % 10_000_000, before) : words(n / 10_000_000, false) + rest(n % 10_000_000, " కోట్లు", " కోట్ల", before);
    }

    private static String rest(long n, String end, String middle, boolean before) { return n == 0 ? before ? middle : end : middle + " " + words(n, before); }

    private static String unit(String u, boolean one) {
        switch (u.toLowerCase(java.util.Locale.ROOT)) {
            case "km/h": case "kmph": return "కిలోమీటర్ల వేగం";
            case "km": return one ? "కిలోమీటరు" : "కిలోమీటర్లు";
            case "kg": case "kgs": return one ? "కిలో" : "కిలోలు";
            case "cm": return "సెంటీమీటర్లు";
            case "mm": return "మిల్లీమీటర్లు";
            case "ml": return "మిల్లీలీటర్లు";
            case "mg": return "మిల్లీగ్రాములు";
            case "gb": return "జీబీ";
            case "mb": return "ఎంబీ";
            case "hr": case "hrs": return one ? "గంట" : "గంటలు";
            case "min": case "mins": return one ? "నిమిషం" : "నిమిషాలు";
            default: return one ? "సెకను" : "సెకన్లు";
        }
    }
}
