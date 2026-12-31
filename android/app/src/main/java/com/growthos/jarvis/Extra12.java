package com.growthos.jarvis;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/**
 * Round 12 calendar answers, used by {@link Everyday#parse} (answered in {@link EverydayJobs}). Offline, reads nothing:
 * <ul>
 * <li>"what's the date on sunday" / "what date is next friday" / "agle somvar ko kya date hai" / "vachhe aadivaaram date entha";</li>
 * <li>"how many hours until 6 pm" / "6 baje mein kitna time hai" / "6 ki inka entha time undi" (today, or tomorrow once passed);</li>
 * <li>"what day was 15 august 1947" / "15 august 1947 ko kaunsa din tha" (a date with its year; without a year DAY_OF answers);</li>
 * <li>"is it a leap year" / "is 2028 a leap year" / "kya 2028 leap year hai" / "when is the next leap year".</li>
 * </ul>
 * Whole-sentence rules only. Plain Java (RoundTwelveExtraTest).
 */
final class Extra12 {
    private Extra12() { }

    private static final String EN_DAY = "(monday|tuesday|wednesday|thursday|friday|saturday|sunday)";
    private static final String HI_DAY = "(somvar|somwar|somvaar|somwaar|mangalvar|mangalwar|mangalvaar|mangalwaar|budhvar|budhwar|budhvaar|budhwaar|guruvar|guruwar|guruvaar|guruwaar|brihaspativar|veervar|shukravar|shukrawar|shukravaar|shukrawaar|sukravar"
            + "|shanivar|shaniwar|shanivaar|shaniwaar|ravivar|raviwar|ravivaar|raviwaar|itvaar|itwar|itvar|itwaar|monday|tuesday|wednesday|thursday|friday|saturday|sunday)";
    private static final String TE_DAY = "(somavaram|somavaaram|mangalavaram|mangalavaaram|budhavaram|budhavaaram|guruvaram|guruvaaram|bruhaspativaram|lakshmivaram|sukravaram|sukravaaram|shukravaram|shukravaaram"
            + "|shanivaram|shanivaaram|sanivaram|sanivaaram|aadivaram|aadivaaram|adivaram|adivaaram|aadhivaaram|aadhivaram|monday|tuesday|wednesday|thursday|friday|saturday|sunday)";

    private static final Pattern EN_DATE_ON = Pattern.compile("^(?:what|which)(?:'s|s| is| will be)? (?:the )?date(?: is it| will it be| is| will be| falls| comes)?(?: on| for| of)? (?:(this|next|coming|the coming|upcoming) )?" + EN_DAY + "$"
            + "|^(?:what(?:'s|s| is) )?(?:the )?date (?:on|for|of) (?:(this|next|coming|upcoming) )?" + EN_DAY + "$"
            + "|^(?:what(?:'s|s| is) )?(?:(this|next|coming|upcoming) )?" + EN_DAY + "(?:'s|s)? date$");
    private static final Pattern HI_DATE_ON = Pattern.compile("^(?:(agle|agla|aane wale|aane vale|aanewale|next|coming|is|iss|this) )?" + HI_DAY
            + " (?:ko|ki|ke din) (?:kya|kaunsi|kaun si|konsi|kon si|kitni|kitna) (?:date|tarikh|tareekh|taarikh|tarik)(?: (?:hai|he|h|hogi|padegi|padti hai|hoga))?$"
            + "|^(?:(agle|agla|aane wale|aane vale|aanewale|next|coming|is|iss|this) )?" + HI_DAY + " (?:ko|ki) (?:date|tarikh|tareekh|taarikh) (?:kya|kaunsi|konsi) (?:hai|he|h|hogi)$");
    private static final Pattern TE_DATE_ON = Pattern.compile("^(?:(vachhe|vache|vacche|vachche|vachey|vachchey|next|coming|ee|e|ii|this) )?" + TE_DAY
            + "(?: (?:na|ki|nadu|naadu|roju))? (?:date|tedi|tedhi|thedi|thedhi|teedi) (?:entha|enta|enti|emiti|yenti|ento|entho|enni|enthi)$");

    // "what date is tomorrow", "kal kaunsa din hai", "parso kya date hai", "repu e roju", "ellundi date enti".
    private static final Pattern REL_DAY = Pattern.compile("^(?:what|which)(?:'s|s| is| will be)? (?:the )?(?:date|day)(?: of the week)?(?: is it| will it be| is| will be)? (tomorrow|the day after tomorrow|day after tomorrow)$"
            + "|^(tomorrow|the day after tomorrow|day after tomorrow)(?:'s|s) date$"
            + "|^(kal|parso|parson|parsoon) (?:ki |ka |ko )?(?:kya |kaunsa |kaun sa |konsa |kon sa |kaunsi |konsi )?(?:date|tarikh|tareekh|taarikh|din|day|vaar)(?: kya)? (?:hai|he|h|hoga|hogi|padega)(?: kya)?$"
            + "|^(repu|repo|ellundi) (?:e|ye|emi|em|enti|yemi) (?:roju|vaaram|varam|day)(?: (?:undi|avutundi))?$"
            + "|^(repu|repo|ellundi) (?:date|tedi|tedhi|thedi|thedhi|teedi) (?:entha|enta|enti|emiti|yenti|ento)$");

    private static final String CLOCK = "(\\d{1,2})(?:[:. ](\\d{2}))?"; // "5:30", "5.30", "5 30" (the dot is often gone by now)
    private static final Pattern EN_UNTIL = Pattern.compile("^(?:how many (?:hours|minutes|hours and minutes)|how long|how much(?: more)? time)(?: (?:is it|is there|are there|is left|are left|do i have|left|more|now))? (?:until|till|til|to|before) (?:it(?:'s| is) )?"
            + "(?:" + CLOCK + "(?: ?(am|pm|a m|p m|o'clock|o clock|oclock))?|(noon|midday|midnight))(?: (?:today|tonight|this evening|this morning))?$"
            + "|^(?:time|hours|minutes)(?: left)? (?:until|till|to) (?:" + CLOCK + "(?: ?(am|pm|a m|p m|o'clock|o clock|oclock))?|(noon|midday|midnight))$");
    private static final Pattern HI_UNTIL = Pattern.compile("^(?:(subah|savere|dopahar|dopehar|shaam|sham|raat|rat) )?" + CLOCK + " (?:baje|bajne|bje|bajey)(?: (?:mein|me|main|tak|hone mein|hone me|bajne mein|bajne me))?"
            + " (?:kitna|kitni|kitne) (?:time|samay|der|ghante|hours)(?: (?:hai|he|h|baki hai|baaki hai|bacha hai|bache hai|bache hain|reh gaya hai|rah gaya hai|aur hai|hain))?$");
    private static final Pattern TE_UNTIL = Pattern.compile("^(?:(udayam|podduna|poddhuna|madhyanam|madhyahnam|saayantram|sayantram|saayankalam|sayankalam|raatri|rathri|ratri) )?" + CLOCK
            + " (?:ki|gantalaku|gantala ki|gantalaki|gantaku|avvadaniki|avvadaniki|kottadaniki)(?: (?:inka|enka|enkaa|inkaa))? (?:entha|enta|yentha|enni) (?:time|sepu|sepati|samayam|gantalu)(?: (?:undi|unde|undhi|vundi))?$");

    private static final Pattern EN_DAY_OF = Pattern.compile("^(?:on )?(?:what|which) day(?: of the week)? (?:was it|is it|will it be|was|is|will be|will|did|does|falls|fell)(?: on)? (.+?) (\\d{4})(?: be| fall| fall on| come)?$");
    private static final Pattern HI_DAY_OF = Pattern.compile("^(.+?) (\\d{4}) (?:ko )?(?:kaunsa|kaun sa|konsa|kon sa|kya|kaunse|kaun) (?:din|vaar|var|day) (?:tha|thi|hai|he|h|hoga|padega|pada|padta hai)$");
    private static final Pattern TE_DAY_OF = Pattern.compile("^(.+?) (\\d{4})(?: (?:na|ki|roju|nadu|naadu))? (?:e|ye|emi|em|edi|ey|yemi|enti) (?:roju|vaaram|varam|day)(?: (?:undi|unde|ayindi|vachindi|vastundi|avutundi))?$");

    private static final String WHICH_YEAR = "(it|this|this year|current year|the current year|next year|last year|(?:the )?year (\\d{4})|\\d{4})";
    private static final Pattern EN_LEAP = Pattern.compile("^(?:is|was|will)(?: the)? " + WHICH_YEAR + "(?: be| going to be)? a leap year$|^(?:is|was|will) " + WHICH_YEAR + " leap year$");
    private static final Pattern HI_LEAP = Pattern.compile("^(?:kya )?(ye|yeh|is saal|ye saal|yeh saal|iss saal|agla saal|agle saal|pichla saal|pichle saal|\\d{4})(?: ka saal| saal)? leap year (?:hai|he|h|tha|hoga|hai kya|tha kya|hoga kya)$"
            + "|^(?:kya )?(\\d{4}) leap year (?:hai|tha|hoga)$|^leap year hai kya$");
    private static final Pattern TE_LEAP = Pattern.compile("^(ee|e|ii|ee samvatsaram|ee samvathsaram|ee year|ee edadi|\\d{4}) (?:samvatsaram |year |edadi )?leap year (?:aa|ah|na|ena|aaa|ayyindaa|avutunda)$");
    private static final Pattern NEXT_LEAP = Pattern.compile("^(?:when(?:'s|s| is)|which (?:year )?is) the next leap year$|^next leap year (?:kab hai|kab hoga|kaunsa hai|eppudu|enti|when)$|^(?:agla|agle) leap year kab (?:hai|hoga|aayega)$");

    private static final Pattern SPLIT_YEAR = Pattern.compile("\\b(1[6-9]|20) ([0-9]{2})(?=$| a | ko | leap| was| be| na| ki| e | ye | emi )");

    /** {type, target, message} for {@link Everyday#parse}, or null. */
    static String[] parse(String t) {
        if (t == null || t.isEmpty() || t.length() > 80) return null;
        if (Pattern.matches(".*\\b(?:nineteen|twenty|two thousand)\\b.*", t) && Pattern.matches(".*\\b(?:leap|day|din|roju|vaaram|varam)\\b.*", t)) t = years(t);
        // Number words already turned into digits say a year in two halves: "15 august 19 47", "is 20 28 a leap year".
        if (Pattern.matches(".*\\b(?:leap|day|din|roju|vaaram|varam)\\b.*", t)) t = SPLIT_YEAR.matcher(t).replaceAll("$1$2");
        Matcher m;
        if ((m = EN_DATE_ON.matcher(t)).matches() || (m = HI_DATE_ON.matcher(t)).matches() || (m = TE_DATE_ON.matcher(t)).matches()) {
            String when = null, day = null;
            for (int g = 1; g <= m.groupCount(); g++) {
                if (m.group(g) == null) continue;
                DayOfWeek d = weekday(m.group(g));
                if (d != null) day = d.name(); else when = m.group(g);
            }
            if (day == null) return null;
            boolean next = when != null && when.matches("next|coming|the coming|upcoming|agle|agla|aane wale|aane vale|aanewale|vachhe|vache|vacche|vachche|vachey|vachchey");
            return info("dateon", day + (next ? "|next" : "|this"));
        }
        if ((m = REL_DAY.matcher(t)).matches()) {
            for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) return info("dateon", m.group(g).matches("tomorrow|kal|repu|repo") ? "+1" : "+2");
        }
        if ((m = EN_UNTIL.matcher(t)).matches() || (m = HI_UNTIL.matcher(t)).matches() || (m = TE_UNTIL.matcher(t)).matches()) {
            String clock = clock(m);
            return clock == null ? null : info("until", clock);
        }
        if ((m = EN_DAY_OF.matcher(t)).matches() || (m = HI_DAY_OF.matcher(t)).matches() || (m = TE_DAY_OF.matcher(t)).matches()) {
            int year = Integer.parseInt(m.group(2));
            String[] d = Dates.parse(m.group(1));
            if (d == null || year < 1583 || year > 9999) return null; // Gregorian calendar years only
            return info("dayof", year + "-" + d[0]);
        }
        if (NEXT_LEAP.matcher(t).matches()) return info("leap", "next");
        if ((m = EN_LEAP.matcher(t)).matches() || (m = HI_LEAP.matcher(t)).matches() || (m = TE_LEAP.matcher(t)).matches()) {
            String y = "";
            for (int g = 1; g <= m.groupCount() && y.isEmpty(); g++) if (m.group(g) != null) y = m.group(g);
            Matcher n = Pattern.compile("(\\d{4})").matcher(y);
            if (n.find()) return info("leap", n.group(1));
            return info("leap", y.matches("next year|agla saal|agle saal") ? "+1" : y.matches("last year|pichla saal|pichle saal") ? "-1" : "0");
        }
        if (HI_LEAP.matcher(t).matches()) return info("leap", "0");
        return null;
    }

    private static final String[] UNITS = {"one", "two", "three", "four", "five", "six", "seven", "eight", "nine"};
    private static final String[] TEENS = {"ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"};
    private static final String[] TENS = {"twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"};

    /** Years said as words: "nineteen forty seven" → 1947, "twenty twenty eight" → 2028, "two thousand and four" → 2004. */
    static String years(String t) {
        Matcher m = Pattern.compile("\\b(nineteen|twenty|two thousand)(?: and)?(?: (oh|o|[a-z]+)(?: ([a-z]+))?)?(?=$| a | ko | leap| was| be| na| ki| e | ye | emi )").matcher(t);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            int lead = m.group(1).equals("nineteen") ? 1900 : 2000, rest = -1;
            String x = m.group(2), y = m.group(3);
            if (x == null) rest = m.group(1).equals("two thousand") ? 0 : -1;
            else if (x.matches("oh|o") && y != null) rest = index(UNITS, y) + 1;
            else if (index(TEENS, x) >= 0 && y == null) rest = 10 + index(TEENS, x);
            else if (index(TENS, x) >= 0) rest = 20 + 10 * index(TENS, x) + (y == null ? 0 : index(UNITS, y) + 1);
            else if (m.group(1).equals("two thousand") && index(UNITS, x) >= 0 && y == null) rest = index(UNITS, x) + 1;
            if (m.group(1).equals("two thousand") && x != null && !x.matches("oh|o") && index(UNITS, x) < 0 && rest >= 0 && rest < 10) rest = -1;
            if (rest < 0 || (y != null && index(UNITS, y) < 0 && !x.matches("oh|o"))) { m.appendReplacement(b, m.group()); continue; }
            m.appendReplacement(b, String.valueOf(lead + rest));
        }
        m.appendTail(b);
        return b.toString();
    }

    private static int index(String[] words, String w) {
        for (int i = 0; i < words.length; i++) if (words[i].equals(w)) return i;
        return -1;
    }

    private static String[] info(String what, String payload) { return new String[]{"INFO", "extra12:" + what, payload}; }

    private static DayOfWeek weekday(String w) {
        if (Pattern.matches("monday|som.*", w)) return DayOfWeek.MONDAY;
        if (Pattern.matches("tuesday|mangal.*", w)) return DayOfWeek.TUESDAY;
        if (Pattern.matches("wednesday|budh.*", w)) return DayOfWeek.WEDNESDAY;
        if (Pattern.matches("thursday|guru.*|brihaspati.*|bruhaspati.*|veervar|lakshmivaram", w)) return DayOfWeek.THURSDAY;
        if (Pattern.matches("friday|shukra.*|sukra.*", w)) return DayOfWeek.FRIDAY;
        if (w.matches("saturday|shani.*|sani.*")) return DayOfWeek.SATURDAY;
        if (w.matches("sunday|ravi.*|it[vw].*|aa?d?h?i?vaa?ram|aadhivaa?ram")) return DayOfWeek.SUNDAY;
        return null;
    }

    /** "H:MM|a", "H:MM|p" or "H:MM|" (no half of the day said) from a matched clock time, or null when it is not a time. */
    private static String clock(Matcher m) {
        String h = null, min = null, half = null, word = null;
        for (int g = 1; g <= m.groupCount(); g++) {
            String v = m.group(g);
            if (v == null) continue;
            if (v.matches("\\d{1,2}")) { if (h == null) h = v; else min = v; }
            else if (v.matches("noon|midday|midnight")) word = v;
            else half = v;
        }
        if (word != null) return word.equals("midnight") ? "0:00|a" : "12:00|p";
        if (h == null) return null;
        int hour = Integer.parseInt(h), mins = min == null ? 0 : Integer.parseInt(min);
        if (hour > 23 || mins > 59) return null;
        String ap = "";
        if (half != null) {
            if (half.matches("am|a m|subah|savere|udayam|podduna|poddhuna")) ap = "a";
            else if (half.matches("pm|p m|shaam|sham|saayantram|sayantram|saayankalam|sayankalam")) ap = "p";
            else if (half.matches("dopahar|dopehar|madhyanam|madhyahnam")) ap = hour == 12 || hour <= 6 ? "p" : "a";
            else if (half.matches("raat|rat|raatri|rathri|ratri")) ap = hour >= 6 && hour < 12 ? "p" : hour == 12 ? "a" : hour <= 4 ? "a" : "p";
        }
        if (!ap.isEmpty() && (hour == 0 || hour > 12)) ap = "";
        return hour + ":" + (mins < 10 ? "0" : "") + mins + "|" + ap;
    }

    /** The spoken answer for an {@code extra12:} target. */
    static String answer(String target, String payload, LocalDateTime now) {
        String what = target.substring(target.indexOf(':') + 1);
        switch (what) {
            case "dateon": return dateOn(payload, now.toLocalDate());
            case "until": return until(payload, now);
            case "dayof": return dayOf(payload, now.toLocalDate());
            case "leap": return leap(payload, now.getYear());
            default: return "Sorry Boss, I didn't get that.";
        }
    }

    /** "Next Friday is 18 December, Boss." */
    static String dateOn(String payload, LocalDate today) {
        if (payload.startsWith("+")) { // "Tomorrow is Tuesday, 15 December, Boss."
            LocalDate d = today.plusDays(Integer.parseInt(payload.substring(1)));
            return (payload.equals("+1") ? "Tomorrow" : "The day after tomorrow") + " is " + cap(d.getDayOfWeek().name()) + ", " + date(d, today) + ", Boss.";
        }
        String[] p = payload.split("\\|");
        DayOfWeek want = DayOfWeek.valueOf(p[0]);
        boolean next = p.length > 1 && p[1].equals("next");
        int ahead = (want.getValue() - today.getDayOfWeek().getValue() + 7) % 7;
        if (ahead == 0 && next) ahead = 7;
        LocalDate d = today.plusDays(ahead);
        String day = cap(want.name());
        if (ahead == 0) return "Today is " + day + ", " + date(d, today) + ", Boss.";
        if (ahead == 1) return day + " is tomorrow, " + date(d, today) + ", Boss.";
        return (next ? "Next " : "") + day + " is " + date(d, today) + ", Boss.";
    }

    /** "6 PM is 6 hours 45 minutes away, Boss." (tomorrow once that time has passed today). */
    static String until(String payload, LocalDateTime now) {
        String[] p = payload.split("\\|", -1);
        String[] hm = p[0].split(":");
        int h = Integer.parseInt(hm[0]), m = Integer.parseInt(hm[1]);
        String ap = p.length > 1 ? p[1] : "";
        LocalDateTime base = now.truncatedTo(ChronoUnit.MINUTES), target;
        if (ap.equals("a") || ap.equals("p")) {
            int h24 = h % 12 + (ap.equals("p") ? 12 : 0);
            target = base.toLocalDate().atTime(h24, m);
            if (target.isBefore(base)) target = target.plusDays(1);
        } else if (h > 12 || h == 0) {
            target = base.toLocalDate().atTime(h, m);
            if (target.isBefore(base)) target = target.plusDays(1);
        } else { // "6": whichever 6 o'clock comes first
            LocalDateTime a = base.toLocalDate().atTime(h % 12, m), b = a.plusHours(12);
            target = !a.isBefore(base) ? a : !b.isBefore(base) ? b : a.plusDays(1);
        }
        String name = clockName(target.getHour(), m) + (target.toLocalDate().isAfter(base.toLocalDate()) && (target.getHour() > 0 || m > 0) ? " tomorrow" : "");
        long mins = ChronoUnit.MINUTES.between(base, target);
        if (mins == 0) return "It's " + clockName(target.getHour(), m) + " right now, Boss.";
        return name + " is " + span(mins) + " away, Boss.";
    }

    /** "15 August 1947 was a Friday, Boss." */
    static String dayOf(String payload, LocalDate today) {
        String[] p = payload.split("-");
        int y = Integer.parseInt(p[0]), mo = Integer.parseInt(p[1]), d = Integer.parseInt(p[2]);
        String name = d + " " + cap(Dates.MONTHS[mo - 1]) + " " + y;
        if (mo == 2 && d == 29 && !LocalDate.of(y, 1, 1).isLeapYear()) return "There's no 29 February in " + y + ", it " + (y < today.getYear() ? "wasn't" : "isn't") + " a leap year, Boss.";
        LocalDate date = LocalDate.of(y, mo, d);
        String day = cap(date.getDayOfWeek().name());
        if (date.equals(today)) return "Today, " + name + ", is a " + day + ", Boss.";
        return name + (date.isBefore(today) ? " was a " : " will be a ") + day + ", Boss.";
    }

    /** "No, 2026 isn't a leap year, Boss. The next one is 2028." */
    static String leap(String payload, int thisYear) {
        if (payload.equals("next")) {
            int y = thisYear + 1;
            while (!LocalDate.of(y, 1, 1).isLeapYear()) y++;
            return "The next leap year is " + y + ", Boss.";
        }
        int y = payload.matches("\\d{4}") ? Integer.parseInt(payload) : thisYear + Integer.parseInt(payload);
        boolean leap = y >= 1 && LocalDate.of(y, 1, 1).isLeapYear();
        String is = y < thisYear ? (leap ? "was" : "wasn't") : y > thisYear ? (leap ? "will be" : "won't be") : (leap ? "is" : "isn't");
        if (leap) return "Yes, " + y + " " + is + " a leap year, with 29 days in February, Boss.";
        String out = "No, " + y + " " + is + " a leap year";
        if (y % 100 == 0) out += ", century years need to divide by 400";
        if (y >= thisYear) {
            int n = y + 1;
            while (!LocalDate.of(n, 1, 1).isLeapYear()) n++;
            return out + ". The next one is " + n + ", Boss.";
        }
        return out + ", Boss.";
    }

    private static String date(LocalDate d, LocalDate today) {
        return d.getDayOfMonth() + " " + cap(Dates.MONTHS[d.getMonthValue() - 1]) + (d.getYear() != today.getYear() ? " " + d.getYear() : "");
    }

    private static String clockName(int h24, int m) {
        if (h24 == 12 && m == 0) return "Noon";
        if (h24 == 0 && m == 0) return "Midnight";
        int h = h24 % 12 == 0 ? 12 : h24 % 12;
        return h + (m == 0 ? "" : ":" + (m < 10 ? "0" : "") + m) + (h24 < 12 ? " AM" : " PM");
    }

    /** "6 hours 45 minutes", "1 hour", "45 minutes". */
    static String span(long mins) {
        long h = mins / 60, m = mins % 60;
        String out = h > 0 ? h + (h == 1 ? " hour" : " hours") : "";
        if (m > 0) out += (out.isEmpty() ? "" : " ") + m + (m == 1 ? " minute" : " minutes");
        return out;
    }

    private static String cap(String w) {
        String l = w.toLowerCase(Locale.ROOT);
        return Character.toUpperCase(l.charAt(0)) + l.substring(1);
    }
}
