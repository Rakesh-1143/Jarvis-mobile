package com.growthos.jarvis;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.IsoFields;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * More everyday answers said out loud, offline, with no new permission (and never calling, texting or paying):
 * world time asked in Hindi/Telugu ("london mein kitne baje hain", "london lo time entha"), unit conversion in
 * Hindi/Telugu ("5 miles kitne km"), a tip ("20 percent tip on 800"), splitting a bill ("split 1500 between 4 people"),
 * age from a birth year ("how old am I if I was born in 1995"), days since a date ("how many days since 1 January")
 * and the calendar ("how many days are left in this year", "what day of the year is it", "what week number is it").
 *
 * Whole-sentence rules only, used by {@link Everyday#parse}, so no sentence that already worked changes meaning.
 * Plain Java (unit-tested in RoundTwelveMoreTest). Targets that need today's date start with "more:" and are
 * answered by {@link #answer} when run.
 */
final class MoreAnswers {
    private MoreAnswers() { }

    private static final String AMT = "(?:rs\\.?\\s*|₹\\s*|rupees\\s+|\\$\\s*)?(\\d+(?:\\.\\d+)?)(?:\\s*(?:rupees|rupaye|rupay|rs|bucks|dollars|inr))?";
    private static final String PCT = "(\\d+(?:\\.\\d+)?)\\s*(?:%|percent|per cent|pratishat)";

    // World time in Hindi and Telugu.
    private static final Pattern HI_TIME = Pattern.compile("^(?:abhi\\s+)?([a-z][a-z ]{1,25}?)\\s+(?:mein|me|main|ka|ki|mai)\\s+(?:abhi\\s+|is waqt\\s+|ab\\s+)?(?:kitne|kitna)\\s+(?:baje|baj)\\s+(?:hain|hai|he|rahe hain|rahe hai|gaye|gaye hain)(?:\\s+abhi)?$"
            + "|^(?:abhi\\s+)?([a-z][a-z ]{1,25}?)\\s+(?:mein|me|main|ka|ki|mai)\\s+(?:abhi\\s+|is waqt\\s+|ab\\s+)?(?:kya\\s+)?(?:time|samay|waqt)\\s+(?:kya\\s+)?(?:hai|hua hai|hua|ho raha hai|hua he|he)(?:\\s+abhi)?$"
            + "|^(?:abhi\\s+)?([a-z][a-z ]{1,25}?)\\s+(?:mein|me|main|ka|ki|mai)\\s+(?:abhi\\s+)?(?:kya|kitna)\\s+(?:time|samay|waqt)\\s+(?:hai|hua hai|hua|ho raha hai)(?:\\s+abhi)?$"
            + "|^(?:time|samay)\\s+in\\s+([a-z][a-z ]{1,25}?)\\s+(?:kya hai|kya|batao|bata do|entha|enta|cheppu)$");
    private static final Pattern TE_TIME = Pattern.compile("^([a-z][a-z ]{1,25}?)\\s+(?:lo|loni)\\s+(?:ippudu\\s+|ipudu\\s+)?(?:time|taim|samayam)\\s+(?:entha|enta|enti|emiti|entha ayyindi|enta ayyindi|ayyindi|cheppu)(?:\\s+(?:ippudu|ipudu))?$"
            + "|^([a-z][a-z ]{1,25}?)\\s+(?:lo|loni)\\s+(?:ippudu\\s+|ipudu\\s+)?(?:enni|entha)\\s+(?:ganta(?:lu|la)?|gantalu)(?:\\s+(?:ayyindi|ayyayi|ayyindhi))?$");

    // Conversion in Hindi and Telugu: "5 miles kitne km (hote hain)", "5 miles ante enni km", "5 kg mein kitne pound".
    private static final Pattern HI_CONV = Pattern.compile("^(\\d+(?:\\.\\d+)?)\\s*([a-z /]+?)\\s+(?:mein|me|main|ko|=)?\\s*(?:kitne|kitna|kitni)\\s+([a-z /]+?)(?:\\s+(?:hote hain|hota hai|hoti hai|hai|hain|honge|hoga|banenge|banta hai|bante hain))?$"
            + "|^(\\d+(?:\\.\\d+)?)\\s*([a-z /]+?)\\s+(?:ante|ki|ku|lo)\\s+(?:enni|entha|enta)\\s+([a-z /]+?)(?:\\s+(?:avutayi|avutundi|vastayi|vastundi))?$"
            + "|^(\\d+(?:\\.\\d+)?)\\s*([a-z /]+?)\\s+ko\\s+([a-z /]+?)\\s+(?:mein|me|main)\\s+(?:badlo|badal do|badal ke batao|convert karo|convert kar do)$"
            + "|^(\\d+(?:\\.\\d+)?)\\s*([a-z /]+?)\\s+(?:ni|nu)\\s+([a-z /]+?)\\s+(?:lo|loki|lo ki)\\s+(?:marchu|maarchu|convert cheyyi|convert chey)$");

    // Tip: "20% tip on 800", "what's a 15 percent tip for 1200", "tip on 800 at 15 percent", "how much should I tip on 800".
    private static final Pattern TIP = Pattern.compile("^(?:what(?:'s|s| is| would be)\\s+|calculate\\s+|work out\\s+|how much is\\s+|tell me\\s+)?(?:an?\\s+|the\\s+)?" + PCT + "\\s+tip\\s+(?:on|for|of)\\s+(?:a\\s+|the\\s+|my\\s+)?(?:bill\\s+(?:of\\s+)?)?" + AMT + "(?:\\s+bill)?$"
            + "|^(?:what(?:'s|s| is)\\s+|calculate\\s+|how much is\\s+)?(?:the\\s+|a\\s+)?tip\\s+(?:on|for)\\s+(?:a\\s+|the\\s+|my\\s+)?(?:bill\\s+(?:of\\s+)?)?" + AMT + "(?:\\s+bill)?\\s+(?:at|with|of)\\s+" + PCT + "$"
            + "|^how much (?:should i|do i|to|can i|would i) tip (?:on|for) (?:a |the |my )?(?:bill (?:of )?)?" + AMT + "(?: bill)?()$"
            + "|^" + AMT + "\\s+(?:pe|par|ka|ke|ki|ku|meeda|pai)\\s+" + PCT + "\\s+tip\\s+(?:kitna|kitni|kitne|entha|enta)(?:\\s+(?:hoga|hogi|hai|banega|banta hai|avutundi|vastundi))?$");

    // Splitting a bill: "split 1500 between 4 people", "divide the bill of 1500 among 4", "1500 split 4 ways".
    private static final String PEOPLE = "(?:people|persons|person|friends|of us|guys|members)";
    private static final Pattern SPLIT = Pattern.compile("^(?:split|divide|share)\\s+(?:the\\s+|a\\s+|my\\s+)?(?:bill\\s+(?:of\\s+)?|amount\\s+(?:of\\s+)?|total\\s+(?:of\\s+)?)?" + AMT + "\\s+(?:between|among|amongst)\\s+(?:the\\s+)?(\\d{1,4})(?:\\s+" + PEOPLE + ")?$"
            + "|^(?:split|divide|share)\\s+(?:the\\s+|a\\s+|my\\s+)?(?:bill\\s+(?:of\\s+)?|amount\\s+(?:of\\s+)?|total\\s+(?:of\\s+)?)?" + AMT + "\\s+(?:by|for|into|with)\\s+(\\d{1,4})\\s+(?:" + PEOPLE + "|ways|parts|equal parts)$"
            + "|^(?:split|divide)\\s+" + AMT + "\\s+(\\d{1,4})\\s+ways$|^" + AMT + "\\s+(?:split|divided|shared)\\s+(?:between|among|amongst|by)\\s+(\\d{1,4})\\s+" + PEOPLE + "$|^" + AMT + "\\s+split\\s+(\\d{1,4})\\s+ways$"
            + "|^" + AMT + "\\s+(?:ko\\s+)?(\\d{1,4})\\s+(?:logon|logo|log|logon|dosto|doston|hisso|hisson)\\s+(?:mein|me|main)\\s+(?:baanto|banto|baant do|bant do|baat do|baanț do|divide karo|split karo|baraabar baanto|barabar baanto)$"
            + "|^" + AMT + "\\s+(?:ko\\s+)?(\\d{1,4})\\s+(?:logon|logo|log)\\s+(?:mein|me|main)\\s+(?:ek ko\\s+|har ek ko\\s+|sabko\\s+)?(?:kitna|kitne)\\s+(?:aayega|ayega|aaega|banega|hoga|aata hai)$"
            + "|^" + AMT + "\\s+(?:ni\\s+|nu\\s+)?(\\d{1,4})\\s+(?:mandiki|mandi ki|mandhiki|mandhi ki)\\s+(?:panchu|panchandi|split cheyyi|divide cheyyi|samananga panchu)$"
            + "|^" + AMT + "\\s+(?:ni\\s+|nu\\s+)?(\\d{1,4})\\s+(?:mandiki|mandi ki|mandhiki)\\s+(?:okkokkariki\\s+)?(?:entha|enta)(?:\\s+(?:vastundi|avutundi|padutundi))?$");

    // Age from when someone was born.
    private static final Pattern AGE = Pattern.compile("^how old (?:am i|would i be|will i be|am i now|am i today|is (?:someone|a person|somebody|a child|a kid|my \\w+)|would (?:someone|a person) be)\\s+(?:if (?:i was|i were|i am|i'm|they were|he was|she was) |who (?:was|is) )?born (?:in|on) (.+)$"
            + "|^(?:if )?i was born (?:in|on) (.+?) how old (?:am i|would i be|will i be)(?: now| today| this year)?$"
            + "|^(?:what(?:'s|s| is) )?(?:my )?age if (?:i was |i am |i'm )?born (?:in|on) (.+)$|^(?:age|the age) of (?:someone|a person|somebody) born (?:in|on) (.+)$"
            + "|^(?:main |mai |mein |me )?(.+?)\\s+(?:mein|me|main|ko)\\s+(?:paida|janam|janm|born)\\b.*\\b(?:umar|umr|umra|age|kitne saal|kitne sal|kitni saal)\\b.*$"
            + "|^(?:nenu |naa )?(.+?)\\s+(?:lo|na)\\s+(?:puttanu|puttindi|puttadu|puttina|putti|janminchanu|born)\\b.*\\b(?:vayasu|vayassu|age|enni sanvatsaralu|enni samvatsaralu|enni years|enni yellu)\\b.*$"
            + "|^(?:naa |na )?(?:vayasu|vayassu|age)\\s+(?:entha|enta)\\s+(?:avutundi\\s+)?(?:nenu\\s+)?(.+?)\\s+(?:lo|na)\\s+(?:puttanu|puttindi|putti|janminchanu|puttanu ante)$"
            + "|^(?:meri )?(?:umar|umr|umra|age)\\s+(?:kitni|kya)\\s+(?:hai|hogi|hui)\\s+(?:agar\\s+)?(?:main\\s+|mai\\s+)?(.+?)\\s+(?:mein|me|ko)\\s+(?:paida|janma|janmi)(?:\\s+(?:hua|hui))?(?:\\s+(?:tha|thi|hoon|hu|hun))?$");

    // Days since a date.
    private static final Pattern SINCE = Pattern.compile("^how many days (?:has it been |have passed |have gone by |have gone |went by |is it |it has been |it's been )?since (.+?)(?: till today| to today| until today| till now| until now| today)?$"
            + "|^(?:how many )?days since (.+)$|^how many days ago was (.+)$|^how long (?:has it been |is it |ago was it |it has been |it's been )?since (.+)$"
            + "|^(.+?)\\s+(?:se|say)\\s+(?:ab tak\\s+|aaj tak\\s+)?(?:kitne|kitna)\\s+(?:din|dino)\\s+(?:hue|ho gaye|ho gye|hogaye|hua|beet gaye|guzre|ho gaye hain|hue hain|hue hai)$"
            + "|^(.+?)\\s+(?:nundi|nunchi|nunchi ippati varaku|nundi ippati varaku)\\s+(?:enni|entha)\\s+(?:rojulu|days)(?:\\s+(?:ayyindi|ayyayi|ayyai|gadichayi|gadichindi|ayyindhi))?$");

    /** "what date is 30 days after 5 march", "10 days from today", "2 weeks before 15 august": date arithmetic, not "days since". */
    private static final Pattern PLUS = Pattern.compile("^(?:what(?:'s|s| is| will be| was)?\\s+(?:the\\s+)?(?:date\\s+|day\\s+)?(?:is\\s+|will it be\\s+|was it\\s+|will be\\s+|was\\s+)?)?"
            + "(\\d{1,4})\\s+(days?|weeks?)\\s+(after|from|before)(?:\\s+(.+?))?$");

    private static final Pattern YEAR_LEFT = Pattern.compile("^how many days (?:are |is )?(?:left|remaining|remain|to go) (?:in|of|for|till the end of|until the end of|to the end of) (?:this|the) year$"
            + "|^(?:how many )?days (?:left|remaining) (?:in|of) (?:this|the) year$|^how many days (?:are )?(?:left|remaining|to go) (?:till|until|for|to) (?:the )?(?:end of (?:the |this )?year|year end|new year)$"
            + "|^(?:is saal|iss saal|saal)\\s+(?:khatam hone mein|mein|me|ke)\\s+(?:aur\\s+)?(?:kitne|kitna)\\s+din\\s+(?:bache|baki|baaki|reh gaye|rehte)(?:\\s+(?:hain|hai))?$"
            + "|^(?:ee|ee samvatsaram|ee sanvatsaram|ee year)\\s*(?:lo\\s+)?(?:inka\\s+)?(?:enni)\\s+rojulu\\s+(?:unnayi|migilayi|migilunnayi|undi)$");
    private static final Pattern MONTH_LEFT = Pattern.compile("^how many days (?:are |is )?(?:left|remaining|to go) (?:in|of|till the end of|until the end of) (?:this|the) month$|^(?:how many )?days (?:left|remaining) (?:in|of) (?:this|the) month$"
            + "|^(?:is mahine|iss mahine|mahine)\\s+(?:khatam hone mein|mein|me|ke)\\s+(?:aur\\s+)?(?:kitne|kitna)\\s+din\\s+(?:bache|baki|baaki|reh gaye)(?:\\s+(?:hain|hai))?$"
            + "|^ee nela\\s*(?:lo\\s+)?(?:inka\\s+)?enni\\s+rojulu\\s+(?:unnayi|migilayi|undi)$");
    private static final Pattern DAY_OF_YEAR = Pattern.compile("^(?:what|which) day of the year is (?:it|today|this)(?: today)?$|^(?:what(?:'s| is) )?today(?:'s)? day (?:number )?of the year$|^day of the year$");
    private static final Pattern WEEK = Pattern.compile("^(?:what|which) week (?:number )?(?:of the year )?is (?:it|this|today)(?: today| now)?$|^(?:what(?:'s| is) )?(?:the |this |today's )?week number(?: today| now| of the year)?$|^(?:what|which) week of the year is (?:it|this|today)$");

    /** {type, target, message} for {@link Everyday#parse}, or null. */
    static String[] parse(String t) {
        if (t == null) return null;
        Matcher m;
        if ((m = HI_TIME.matcher(t)).matches() || (m = TE_TIME.matcher(t)).matches()) {
            String place = first(m).replaceFirst("^the\\s+", "").trim();
            return WorldClock.zone(place) == null ? null : new String[]{"WORLD_TIME", place, ""};
        }
        if ((m = HI_CONV.matcher(t)).matches()) {
            int g = 1;
            while (m.group(g) == null) g += 3;
            String v = m.group(g), a = m.group(g + 1), b = m.group(g + 2);
            String[] c = Convert.parse(v + " " + a.trim() + " in " + b.trim());
            if (c != null) return new String[]{"CONVERT", String.join("|", c), ""};
        }
        if ((m = TIP.matcher(t)).matches()) {
            String pct, amt;
            if (m.group(1) != null) { pct = m.group(1); amt = m.group(2); }
            else if (m.group(3) != null) { amt = m.group(3); pct = m.group(4); }
            else if (m.group(5) != null) { amt = m.group(5); pct = ""; }
            else { amt = m.group(7); pct = m.group(8); }
            return info("more:tip:" + pct + ":" + amt);
        }
        if ((m = SPLIT.matcher(t)).matches()) {
            String amt = null, n = null;
            for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null && !m.group(g).isEmpty()) { if (amt == null) amt = m.group(g); else if (n == null) n = m.group(g); }
            if (amt != null && n != null) { int k = Integer.parseInt(n); if (k >= 2 && k <= 1000) return info("more:split:" + amt + ":" + k); }
            return null;
        }
        if ((m = AGE.matcher(t)).matches()) {
            String d = born(first(m));
            return d == null ? null : info("more:age:" + d);
        }
        if ((m = PLUS.matcher(t)).matches()) {
            String w = m.group(4) == null ? (m.group(3).equals("from") ? "today" : "") : m.group(4).trim(); // "10 days from now" ("now" trimmed)
            String d = w.matches("(?:today|now|right now)") ? "today" : w.isEmpty() ? null : sinceDate(w);
            long n = Long.parseLong(m.group(1)) * (m.group(2).startsWith("week") ? 7 : 1);
            return d == null ? null : info("more:plus:" + (m.group(3).equals("before") ? -n : n) + ":" + d);
        }
        if ((m = SINCE.matcher(t)).matches()) {
            String d = sinceDate(first(m));
            return d == null ? null : info("more:since:" + d);
        }
        if (YEAR_LEFT.matcher(t).matches()) return info("more:yearleft");
        if (MONTH_LEFT.matcher(t).matches()) return info("more:monthleft");
        if (DAY_OF_YEAR.matcher(t).matches()) return info("more:dayofyear");
        if (WEEK.matcher(t).matches()) return info("more:week");
        return null;
    }

    private static String[] info(String target) { return new String[]{"INFO", target, ""}; }

    private static String first(Matcher m) {
        for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) return m.group(g);
        return "";
    }

    /** "how old is my son born in 2015": someone else's age, so the answer doesn't say "you". */
    static boolean aboutSomeoneElse(String heard) {
        return heard != null && OTHER.matcher(heard.toLowerCase(Locale.ROOT)).find();
    }

    private static final Pattern OTHER = Pattern.compile("\\b(?:is|would)\\s+(?:someone|somebody|a person|a child|a kid|my\\s+\\w+)\\b|^(?:age|the age) of\\b|\\b(?:they were|he was|she was)\\b");
    private static final Pattern YEAR = Pattern.compile("\\b((?:19|20)\\d\\d)\\b");

    /** "1995" or "1995-08-15" for "1995", "15 august 1995", "august 15 1995"; null when it is not a birth date. */
    static String born(String s) {
        String w = s.trim().replaceFirst("^the\\s+", "").replaceFirst("^year\\s+", "");
        Matcher y = YEAR.matcher(w);
        if (!y.find()) return null;
        String year = y.group(1);
        String rest = (w.substring(0, y.start()) + w.substring(y.end())).replaceAll("\\s+", " ").trim();
        if (rest.isEmpty()) return year;
        String[] d = Dates.parse(rest);
        return d == null ? null : year + "-" + d[0];
    }

    /** "MM-DD" (holiday or date without a year) or "YYYY-MM-DD", or null. */
    static String sinceDate(String s) {
        String w = s.trim();
        Matcher y = YEAR.matcher(w);
        String year = null;
        if (y.find()) { year = y.group(1); w = (w.substring(0, y.start()) + w.substring(y.end())).replaceAll("\\s+", " ").trim(); }
        String[] d = Dates.parse(w);
        if (d == null) return null;
        return year == null ? d[0] : year + "-" + d[0];
    }

    /** The spoken answer for a "more:" target, worked out for {@code today}. */
    static String answer(String target, LocalDate today) { return answer(target, "", today); }

    /** As {@link #answer(String, LocalDate)}, with the words heard, so an age asked about someone else isn't said as "you". */
    static String answer(String target, String heard, LocalDate today) {
        String w = target.startsWith("more:") ? target.substring(5) : target;
        String[] p = w.split(":");
        try {
            switch (p[0]) {
                case "tip": return tip(p[1], p[2]);
                case "split": return split(p[1], Integer.parseInt(p[2]));
                case "age": return age(p[1], today, aboutSomeoneElse(heard));
                case "since": return since(p[1], today);
                case "plus": return plus(Long.parseLong(p[1]), p[2], today);
                case "yearleft": {
                    long left = ChronoUnit.DAYS.between(today, LocalDate.of(today.getYear(), 12, 31));
                    return left == 0 ? "Today is the last day of " + today.getYear() + ", Boss." : left + (left == 1 ? " day is" : " days are") + " left in " + today.getYear() + " after today, Boss.";
                }
                case "monthleft": {
                    long left = today.lengthOfMonth() - today.getDayOfMonth();
                    String mon = Dates.MONTHS[today.getMonthValue() - 1];
                    mon = Character.toUpperCase(mon.charAt(0)) + mon.substring(1);
                    return left == 0 ? "Today is the last day of " + mon + ", Boss." : left + (left == 1 ? " day is" : " days are") + " left in " + mon + " after today, Boss.";
                }
                case "dayofyear": return "Today is day " + today.getDayOfYear() + " of " + today.getYear() + ", Boss. " + (today.lengthOfYear() - today.getDayOfYear()) + " to go.";
                case "week": return "It's week " + today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) + " of the year, Boss.";
                default: return "Sorry Boss, I didn't get that.";
            }
        } catch (RuntimeException ex) {
            ErrorLog.ignored("MoreAnswers.answer", ex);
            return "Sorry Boss, I couldn't work that out.";
        }
    }

    /** 1380, 333.33, 1,500.5: rounded to paise/cents. */
    static String money(BigDecimal v) {
        BigDecimal r = v.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros();
        String s = r.toPlainString();
        String[] parts = s.split("\\.");
        String whole = String.format(Locale.ROOT, "%,d", new java.math.BigInteger(parts[0])); // no overflow on huge amounts
        return whole + (parts.length > 1 ? "." + parts[1] : "");
    }

    static String tip(String pct, String amount) {
        BigDecimal a = new BigDecimal(amount);
        if (pct.isEmpty()) {
            return "On " + money(a) + ", a 10 percent tip is " + money(pct(a, "10")) + ", 15 percent is " + money(pct(a, "15")) + " and 20 percent is " + money(pct(a, "20")) + ", Boss.";
        }
        BigDecimal tip = pct(a, pct);
        return "A " + new BigDecimal(pct).stripTrailingZeros().toPlainString() + " percent tip on " + money(a) + " is " + money(tip) + ", Boss. That makes " + money(a.add(tip)) + " in all.";
    }

    private static BigDecimal pct(BigDecimal a, String p) { return a.multiply(new BigDecimal(p)).divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP); }

    static String split(String amount, int n) {
        BigDecimal a = new BigDecimal(amount);
        BigDecimal each = a.divide(BigDecimal.valueOf(n), 4, RoundingMode.HALF_UP);
        return money(a) + " split " + n + " ways is " + money(each) + " each, Boss.";
    }

    static String age(String d, LocalDate today) { return age(d, today, false); }

    /** {@code other}: asked about someone else ("how old is my son born in 2015"), so the answer doesn't say "you". */
    static String age(String d, LocalDate today, boolean other) {
        if (d.length() == 4) {
            int y = Integer.parseInt(d), years = today.getYear() - y;
            if (years < 0) return "Boss, " + y + " hasn't come yet.";
            if (years == 0) return "Born this year, Boss, so less than a year old.";
            if (other) return "Someone born in " + y + " turns " + years + " this year, Boss. So " + years + " if the birthday has passed, " + (years - 1) + " if not.";
            return "Born in " + y + ", you turn " + years + " this year, Boss. So " + years + " if your birthday has passed, " + (years - 1) + " if not.";
        }
        LocalDate b = LocalDate.parse(d);
        if (b.isAfter(today)) return "Boss, that date hasn't come yet.";
        long years = ChronoUnit.YEARS.between(b, today);
        LocalDate next = b.plusYears(years + 1);
        long until = ChronoUnit.DAYS.between(today, next);
        String bday = b.getDayOfMonth() + " " + cap(Dates.MONTHS[b.getMonthValue() - 1]) + " " + b.getYear();
        if (other) return "Born on " + bday + ", that's " + years + (years == 1 ? " year" : " years") + " old, Boss. The next birthday is in " + until + (until == 1 ? " day." : " days.");
        if (b.getMonthValue() == today.getMonthValue() && b.getDayOfMonth() == today.getDayOfMonth()) return "Born on " + bday + ", you're " + years + " today. Happy birthday, Boss!";
        return "Born on " + bday + ", you're " + years + " years old, Boss. Your next birthday is in " + until + (until == 1 ? " day." : " days.");
    }

    static String since(String d, LocalDate today) {
        LocalDate when;
        if (d.length() == 5) {
            int mon = Integer.parseInt(d.substring(0, 2)), day = Integer.parseInt(d.substring(3)), y = today.getYear();
            // The last time that date came: "29 february" in a year without one is the last leap day, not an error.
            while (y > today.getYear() - 9 && (!java.time.YearMonth.of(y, mon).isValidDay(day) || LocalDate.of(y, mon, day).isAfter(today))) y--;
            when = LocalDate.of(y, mon, day);
        } else when = LocalDate.parse(d);
        long days = ChronoUnit.DAYS.between(when, today);
        String name = when.getDayOfMonth() + " " + cap(Dates.MONTHS[when.getMonthValue() - 1]) + (when.getYear() == today.getYear() ? "" : " " + when.getYear());
        if (days == 0) return "That's today, Boss.";
        if (days < 0) return "Boss, " + name + " is still " + (-days) + (days == -1 ? " day" : " days") + " away.";
        String out = "It's been " + days + (days == 1 ? " day" : " days") + " since " + name + ", Boss.";
        if (days >= 14) {
            long wk = days / 7, rem = days % 7;
            out += " That's " + wk + " weeks" + (rem == 0 ? "." : " and " + rem + (rem == 1 ? " day." : " days."));
        }
        return out;
    }

    /** "30 days after 5 March is Saturday, 4 April, Boss." {@code d}: "today", "MM-DD" (this year) or "YYYY-MM-DD". */
    static String plus(long days, String d, LocalDate today) {
        LocalDate base = d.equals("today") ? today
                : d.length() == 5 ? LocalDate.of(today.getYear(), Integer.parseInt(d.substring(0, 2)), Integer.parseInt(d.substring(3))) : LocalDate.parse(d);
        LocalDate to = base.plusDays(days);
        long n = Math.abs(days);
        String count = n % 7 == 0 && n >= 7 ? (n / 7) + (n == 7 ? " week" : " weeks") : n + (n == 1 ? " day" : " days");
        String from = d.equals("today") ? "today" : dayName(base, today);
        return count + (days < 0 ? " before " : " after ") + from + " is " + cap(to.getDayOfWeek().name().toLowerCase(Locale.ROOT)) + ", " + dayName(to, today) + ", Boss.";
    }

    private static String dayName(LocalDate x, LocalDate today) {
        return x.getDayOfMonth() + " " + cap(Dates.MONTHS[x.getMonthValue() - 1]) + (x.getYear() == today.getYear() ? "" : " " + x.getYear());
    }

    private static String cap(String s) { return Character.toUpperCase(s.charAt(0)) + s.substring(1); }
}
