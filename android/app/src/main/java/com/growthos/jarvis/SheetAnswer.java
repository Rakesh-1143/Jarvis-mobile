package com.growthos.jarvis;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * What goes in which column, from what the owner says when Jarvis asks "What should I write?": "sales 5000 expenses 1200 notes good
 * day", "5000 in sales and 1200 in expenses", "sales paanch hazaar", "sales lo aidu velu". A wrong number in his sheet is the worst
 * that can happen, so every word has to fit: two numbers in a row, a number with words that are no unit, or a name that can be read
 * in two ways give an empty map, and Jarvis asks column by column. Plain Java (SheetAnswerTest).
 */
final class SheetAnswer {
    private SheetAnswer() { }

    /** A column of the sheet: kind is text, date, formula or check; choices is its drop-down list, empty when it has none. */
    static final class Column {
        final String name, kind;
        final List<String> choices;
        final String[] words;
        Column(String name, String kind, List<String> choices) {
            this.name = name; this.kind = kind == null ? "text" : kind; this.choices = choices == null ? Collections.emptyList() : choices;
            words = nameWords(name);
        }
        /** Notes, remarks and the like: any words are right there, numbers in them too. */
        boolean free() { for (String w : words) if (FREE.contains(w)) return true; return false; }
        /** By its name a column of amounts ("Sales"), or of names ("Customer"): with no name said, the other kind is never put there. */
        boolean amounts() { for (String w : words) if (AMOUNTS.contains(w)) return !names(); return false; }
        boolean names() { for (String w : words) if (NAMES.contains(w)) return true; return false; }
        boolean open() { return !kind.equals("date") && !kind.equals("formula"); }
    }

    private static final Set<String> FREE = new HashSet<>(Arrays.asList("note", "notes", "remark", "remarks", "comment", "comments", "description", "detail", "details", "reason", "task", "tasks", "work", "item", "items", "particulars", "purpose", "activity", "summary"));

    private static final Set<String> AMOUNTS = new HashSet<>(Arrays.asList("sale", "sales", "expense", "expenses", "amount", "price", "rate", "qty", "quantity", "total", "cost", "income", "profit", "loss", "payment", "salary", "balance", "steps", "weight", "rupees", "collection", "spent", "kharcha", "kharchu")),
            NAMES = new HashSet<>(Arrays.asList("name", "names", "person", "customer", "client", "who", "place", "city", "shop", "category", "type", "status"));

    private static Set<String> set(String words) { return new HashSet<>(Arrays.asList(words.split(" "))); }

    // ---------- numbers ----------

    private static final Set<String> MONEY = set("rs rs. rupees rupee rupaye rupay rupaya rupai rupiya rupayalu rupaylu roopayalu inr bucks ₹ /- only");
    /** Words around a number that change nothing: "it is about 5000 hai". */
    private static final Set<String> AROUND = set("it is it's its was are around about approximately approx roughly nearly exactly total totally only just hai hain he hua hui undi ayindi ayyindi ayyayi vachindi tha thi please boss jarvis ok okay um uh hmm today aaj ivvala so yes "
            + "the value number amount that that's put write add enter type say make ka ki ke ani got i did spent sold likho likhdo daalo dalo rayi raayi pettu rayandi nimpu");
    private static final Set<String> HUNDRED = set("hundred hundreds sau vandala vandalu vanda nooru nuru nuta"), THOUSAND = set("thousand thousands hazaar hazar hajar hajaar velu vela veyyi veyi k"),
            LAKH = set("lakh lakhs lac lacs laakh laksha lakshalu lakshala"), CRORE = set("crore crores karod karor koti kotlu cr");
    private static final Set<String> ZERO = set("zero shunya shoonya sunna soonya nil");
    /** What may follow a number in the sheet: "5 kg", "9 am", "20 people". */
    private static final Set<String> UNITS = set("kg kgs kilo kilos g gm gms gram grams km kms kilometers kilometres litre litres liter liters ltr ltrs ml hour hours hrs hr minute minutes mins min am pm day days week weeks month months year years piece pieces pcs box boxes packet packets pack packs bag bags "
            + "dozen dozens unit units people persons person members member students customers orders percent % feet ft inch inches meter meters metre metres tons tonnes quintal quintals bottle bottles plates glasses times baje gantalu ghante items");
    private static final Pattern DIGITS = Pattern.compile("\\d+"), GROUPED = Pattern.compile("\\d{1,3}(?:,\\d{2,3})*,\\d{3}(?:\\.\\d+)?"), DECIMAL = Pattern.compile("\\d+\\.\\d+|\\.\\d+"), SHORT = Pattern.compile("(\\d+(?:\\.\\d+)?)(k|l|cr)"),
            HAS_DIGIT = Pattern.compile("\\d"), SPLIT = Pattern.compile("\\s+"), JOINED = Pattern.compile("^(rs\\.?|₹)(?=\\d)|(?<=\\d)/-$"), HYPHEN = Pattern.compile("(?<=ty)-(?=[a-z])");

    /** The number one small word stands for (0 to 99) in English, Hindi or Telugu, or -1. */
    private static int small(String w) {
        if (w.isEmpty() || w.length() > 14 || HUNDRED.contains(w) || THOUSAND.contains(w) || LAKH.contains(w) || CRORE.contains(w)) return -1;
        if (ZERO.contains(w)) return 0;
        for (int i = 0; i < w.length(); i++) if (w.charAt(i) < 'a' || w.charAt(i) > 'z') return -1;
        String n = Spoken.numbers(w);
        if (DIGITS.matcher(n).matches()) return Integer.parseInt(n);
        n = NumberWords.digits(w + " sau"); // "pachpan sau" is 5500: so "pachpan" is 55
        return n != null && DIGITS.matcher(n).matches() && !n.equals("100") || w.equals("ek") || w.equals("okati") || w.equals("oka") ? (n == null || !DIGITS.matcher(n).matches() ? 1 : Integer.parseInt(n) / 100) : -1;
    }

    private static BigDecimal scale(String w) {
        return THOUSAND.contains(w) ? BigDecimal.valueOf(1000) : LAKH.contains(w) ? BigDecimal.valueOf(100_000) : CRORE.contains(w) ? BigDecimal.valueOf(10_000_000) : w.equals("million") ? BigDecimal.valueOf(1_000_000) : null;
    }

    private static boolean big(String w) { return HUNDRED.contains(w) || scale(w) != null; }

    /** The one number these words are, or null: for no number, for two of them ("5000 6000", "5000 200"), and for "to thousand" (two thousand, or to 1000?). */
    static BigDecimal number(List<String> words) {
        List<String> w = new ArrayList<>();
        for (String x : words) { String y = JOINED.matcher(x.toLowerCase(Locale.ROOT)).replaceAll(""); if (y.contains("-")) y = HYPHEN.matcher(y).replaceAll(" "); for (String z : y.split(" ")) if (!z.isEmpty() && !MONEY.contains(z)) w.add(z); }
        if (w.size() > 2 && w.get(w.size() - 1).equals("do") && Pattern.matches("likh|daal|dal|kar", w.get(w.size() - 2))) { w.remove(w.size() - 1); w.remove(w.size() - 1); } // "5000 likh do", but "ek sau do" is 102
        while (w.size() > 1 && AROUND.contains(w.get(0))) w.remove(0);
        while (w.size() > 1 && AROUND.contains(w.get(w.size() - 1))) w.remove(w.size() - 1);
        if (w.isEmpty() || w.size() > 12) return null;
        boolean minus = w.size() > 1 && w.get(0).equals("minus");
        if (minus) w.remove(0);
        BigDecimal total = BigDecimal.ZERO, part = null, half = null, last = null;
        boolean tens = false, hundred = false, any = false, digits = false;
        for (int i = 0; i < w.size(); i++) {
            String x = w.get(i), next = i + 1 < w.size() ? w.get(i + 1) : "";
            BigDecimal k = scale(x), v = null;
            Matcher m;
            if (HUNDRED.contains(x)) {
                if (hundred || part != null && part.compareTo(BigDecimal.valueOf(100)) >= 0) return null;
                part = part == null ? BigDecimal.valueOf(100) : part.multiply(BigDecimal.valueOf(100));
                hundred = any = true; tens = digits = false;
                continue;
            }
            if (k != null) {
                if (last != null && k.compareTo(last) >= 0 || part != null && part.signum() == 0) return null;
                if (part == null && any) return null;
                total = total.add((part == null ? BigDecimal.ONE : part).multiply(k));
                last = k; part = null; any = true; tens = hundred = digits = false;
                continue;
            }
            if (x.equals("and") || x.equals("aur") || x.equals("mariyu")) {
                if (!any || next.isEmpty() || !(hundred || part == null || next.equals("a") || next.equals("half"))) return null;
                if (next.equals("a") && i + 2 < w.size() && w.get(i + 2).equals("half")) { if (part == null) return null; part = part.add(new BigDecimal("0.5")); i += 2; }
                continue;
            }
            if ((x.equals("a") || x.equals("an") || x.equals("one")) && big(next) && part == null) { part = BigDecimal.ONE; any = true; continue; }
            if ((x.equals("half") || x.equals("aadha") || x.equals("adha")) && big(next) && part == null) { part = new BigDecimal("0.5"); any = true; continue; }
            if (x.equals("point") || x.equals("dot")) { // "5 point 5"
                StringBuilder b = new StringBuilder();
                while (i + 1 < w.size() && !big(w.get(i + 1))) { String d = w.get(++i); int n = DIGITS.matcher(d).matches() && d.length() < 7 ? -2 : small(d); if (n == -1) return null; b.append(n == -2 ? d : String.valueOf(n)); }
                if (part == null || b.length() == 0 || part.stripTrailingZeros().scale() > 0) return null;
                part = part.add(new BigDecimal("0." + b)); digits = true; tens = false;
                continue;
            }
            if (half == null && part == null && (half = quarter(x)) != null) {
                if (x.startsWith("d") || x.startsWith("adh")) { part = half; half = null; any = digits = true; } // "dedh lakh", "dhai hazaar"
                else if (big(next)) { if (!x.startsWith("sa") || x.startsWith("saa") || x.equals("sade")) return null; part = BigDecimal.ONE.add(half); half = null; any = digits = true; } // "sava lakh"
                continue;
            }
            if (DIGITS.matcher(x).matches()) { if (x.length() > 12) return null; v = new BigDecimal(x); }
            else if (GROUPED.matcher(x).matches()) v = new BigDecimal(x.replace(",", ""));
            else if (DECIMAL.matcher(x).matches()) v = new BigDecimal(x);
            else if ((m = SHORT.matcher(x)).matches()) { if (any || i > 0 || w.size() > 1) return null; total = new BigDecimal(m.group(1)).multiply(scale(m.group(2).equals("l") ? "lakh" : m.group(2))); any = true; last = BigDecimal.ONE; continue; }
            boolean typed = v != null;
            if (v == null) { int n = small(x); if (n < 0) return null; v = BigDecimal.valueOf(n); }
            if (part == null) {
                if (last != null && v.compareTo(last) >= 0 || last != null && last.equals(BigDecimal.ONE)) return null;
                part = v;
            } else if (hundred && v.compareTo(BigDecimal.valueOf(100)) < 0) { part = part.add(v); hundred = false; }
            else if (tens && !typed && v.signum() > 0 && v.compareTo(BigDecimal.TEN) < 0) part = part.add(v);
            else if (typed && digits && x.equals("000") && part.compareTo(BigDecimal.valueOf(1000)) < 0 && last == null && w.size() == 2) part = part.multiply(BigDecimal.valueOf(1000)); // "50 000"
            else return null;
            if (half != null) { part = part.add(half); half = null; typed = true; }
            tens = !typed && v.compareTo(BigDecimal.valueOf(20)) >= 0 && v.remainder(BigDecimal.TEN).signum() == 0;
            digits = typed; any = true;
        }
        if (!any || half != null) return null;
        if (part != null) total = total.add(part);
        return minus ? total.negate() : total;
    }

    /** "saade teen" is 3.5, "sava lakh" 1.25 lakh, "paune do" 1.75, "dedh" 1.5, "dhai" 2.5. */
    private static BigDecimal quarter(String w) {
        switch (w) {
            case "saade": case "sade": case "saadhe": case "sadhe": return new BigDecimal("0.5");
            case "sava": case "sawa": case "savva": return new BigDecimal("0.25");
            case "paune": return new BigDecimal("-0.25");
            case "dedh": return new BigDecimal("1.5");
            case "dhai": case "dhaai": case "adhai": return new BigDecimal("2.5");
            default: return null;
        }
    }

    private static Object plain(BigDecimal n) {
        BigDecimal x = n.stripTrailingZeros();
        return x.scale() <= 0 ? (Object) x.longValue() : (Object) x.doubleValue();
    }

    // ---------- one column ----------

    private static final Set<String> YES = set("yes yeah yep yup yess ya true done finished completed complete tick ticked check checked present right correct sure ok okay haan haa han ha ji hogaya avunu aunu avnu ayindi ayyindi ayipoyindi aipoyindi chesanu chesaanu chesesanu chesa sare");
    private static final Set<String> NO = set("no nope nah false undone untick unticked uncheck pending incomplete absent nahi nahin nai ledu kaadu kadu leedu cheyaledu cheyyaledu avvaledu avaledu");
    private static final Pattern YES_LONG = Pattern.compile("^(?:(?:yes|haan|avunu) )?(?:i did(?: it)?|i have|it is done|it's done|all done|yes done|ho gaya|ho gya|ho gayi|kar diya|kar liya|kiya|tick it|check it|put a tick|mark it|mark it done)$"),
            NO_LONG = Pattern.compile("^(?:(?:no|nahi|nahin|ledu) )?(?:not done|not yet|i did not|i didn't|didn't|did not|not today|nahi kiya|nahi hua|nahin kiya|nahin hua|inka ledu|inka avvaledu|ippudu kadu|cheyya ledu|avva ledu)$");
    private static final Pattern TEXT_START = Pattern.compile("^(?:(?:um|uh|hmm|ok|okay|boss|jarvis|please|hey|write down|write|put down|put|add|enter|type|note down|likho|rayi)(?: (?:that|as|it as|down|:))? |(?:it is|it's|its|that is|that's|the value is|the answer is|make it|it should be|it will be|set it to) )+(?=\\S)");
    private static final Pattern TEXT_END = Pattern.compile("(?: (?:please|boss|jarvis|likho|likh do|likhdo|likh dena|daalo|dalo|daal do|dal do|rayi|raayi|rayandi|raayandi|ani rayi|ani raayi|ani pettu|ani rayandi|in it|in that))+$");
    private static final Pattern MEANT = Pattern.compile("^(.+?) (?:(?:oh|no|sorry|i mean|i meant|actually|nahi|nahin|kaadu|kadu|ledu|not that) )+(.+)$");

    /**
     * One column's spoken answer: Long or Double for a number, Boolean for a tick box, the words of the list for a drop-down, else the
     * text with a capital first letter. Null when it can't be told: nothing said, neither yes nor no for a tick box, or several numbers
     * that may be one ("5000 200").
     */
    static Object value(String said, Column c) {
        if (said == null) return null;
        String own = clean(said), t = latin(own).toLowerCase(Locale.ROOT);
        if (t.isEmpty()) return null;
        String[] w = SPLIT.split(t), o = SPLIT.split(own);
        // "sales 5000" said again when Jarvis asked for sales
        int n = c == null ? 0 : nameAt(w, 0, c, false);
        if (n > 0 && n < w.length) {
            int from = n;
            while (from < w.length - 1 && LINK.contains(w[from]) && !unsureTo(w, from)) from++;
            boolean exact = true;
            for (int i = 0; i < n; i++) exact &= w[i].equals(c.words.length > i ? c.words[i] : "");
            if (exact || number(Arrays.asList(w).subList(from, w.length)) != null) {
                w = Arrays.copyOfRange(w, from, w.length);
                if (o.length == w.length + from) o = Arrays.copyOfRange(o, from, o.length);
                t = String.join(" ", w);
                own = o.length == w.length ? String.join(" ", o) : t;
            }
        }
        String kind = c == null ? "text" : c.kind;
        if (kind.equals("check")) return yesNo(t);
        if (c != null && !c.choices.isEmpty()) { String pick = choice(t, c.choices); if (pick != null) return pick; }
        List<String> words = Arrays.asList(w);
        if (phone(words)) return String.join("", words);
        BigDecimal number = number(words);
        Matcher m = MEANT.matcher(t);
        if (number == null && m.matches() && number(Arrays.asList(SPLIT.split(m.group(1)))) != null) number = number(Arrays.asList(SPLIT.split(m.group(2)))); // "5000 no 6000"
        if (number != null) return plain(number);
        if (w.length == 2 && (w[1].equals("percent") || w[1].equals("%")) && number(words.subList(0, 1)) != null) return plain(number(words.subList(0, 1))) + "%";
        if (manyNumbers(words) || unsureTo(w, 0) || c != null && c.amounts() && Pattern.matches("to|too|for|tu|won|ate|tree|free", t)) return null; // "two", "four"
        if (numeric(w[0]) && (c == null || !c.free())) for (String x : w) if (big(x)) return null; // "5 and some thousand": a number not understood
        String text = TEXT_END.matcher(own.toLowerCase(Locale.ROOT)).replaceFirst("");
        text = own.length() >= text.length() ? own.substring(0, text.length()) : text;
        m = TEXT_START.matcher(text.toLowerCase(Locale.ROOT));
        if (m.find() && m.end() < text.length()) text = text.substring(m.end());
        text = text.trim();
        return text.isEmpty() ? null : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    /** "98480 12345" or "040 23456789": ten digits or more, or a zero in front. */
    private static boolean phone(List<String> words) {
        StringBuilder b = new StringBuilder();
        for (String w : words) { String d = w.startsWith("+") ? w.substring(1) : w; if (!DIGITS.matcher(d).matches()) return false; b.append(d); }
        return b.length() >= 10 || b.length() > 1 && b.charAt(0) == '0';
    }

    /** Only numbers, but not one number, and no clock time ("9 30"). */
    private static boolean manyNumbers(List<String> words) {
        if (words.size() < 2) return false;
        for (String w : words) if (!numeric(w) && !big(w) && !MONEY.contains(w)) return false;
        return !(words.size() == 2 && Pattern.matches("\\d{1,2}", words.get(0)) && Pattern.matches("[0-5]\\d", words.get(1)) && Integer.parseInt(words.get(0)) < 24);
    }

    /** "to thousand" may be "two thousand". */
    private static boolean unsureTo(String[] w, int i) { return i + 1 < w.length && (w[i].equals("to") || w[i].equals("too") || w[i].equals("for")) && big(w[i + 1]); }

    private static boolean numeric(String w) { return Character.isDigit(w.charAt(0)) && HAS_DIGIT.matcher(w).find() || small(w) >= 0 && !LINK.contains(w); }

    private static Boolean yesNo(String t) {
        String s = Pattern.replaceAll(t, "(?: (?:boss|jarvis|please|today|sir))+$", "");
        if (NO.contains(s) || NO_LONG.matcher(s).matches()) return false;
        if (YES.contains(s) || YES_LONG.matcher(s).matches()) return true;
        AnswerYesNo.Answer a = AnswerYesNo.read(s);
        return a == AnswerYesNo.Answer.YES ? Boolean.TRUE : a == AnswerYesNo.Answer.NO && !skip(s) && !stop(s) ? Boolean.FALSE : null;
    }

    /** The entry of a drop-down list that was said, or null when none or more than one fits. */
    static String choice(String said, List<String> choices) {
        String t = flat(said);
        for (String c : choices) if (flat(c).equals(t)) return c;
        t = flat(TEXT_START.matcher(TEXT_END.matcher(t).replaceFirst("")).replaceFirst(""));
        for (String c : choices) if (flat(c).equals(t)) return c;
        BigDecimal n = number(Arrays.asList(t.split(" ")));
        if (n != null) { for (String c : choices) { BigDecimal v = number(Arrays.asList(flat(c).split(" "))); if (v != null && v.compareTo(n) == 0) return c; } return null; }
        String one = null;
        int fits = 0;
        for (String c : choices) { // "presents", "absence"
            String[] a = t.split(" "), b = flat(c).split(" ");
            boolean all = a.length == b.length;
            for (int i = 0; all && i < a.length; i++) all = alike(a[i], b[i]);
            if (all) { one = c; fits++; }
        }
        if (fits == 1) return one;
        if (fits == 0 && t.length() > 2) for (String c : choices) if (Arrays.asList(flat(c).split(" ")).containsAll(Arrays.asList(t.split(" ")))) { one = c; fits++; } // "half" for "Half day"
        if (fits == 1) return one;
        if (fits > 1) return null;
        boolean letters = true; // "P" and "A" for present and absent
        for (String c : choices) { letters &= flat(c).length() == 1; if (!t.isEmpty() && !t.contains(" ") && t.length() > 2 && flat(c).length() == 1 && flat(c).charAt(0) == t.charAt(0)) { one = c; fits++; } }
        if (letters && fits == 1) return one;
        Boolean yes = yesNo(t);
        if (yes != null) for (String c : choices) if (yes ? Pattern.matches("yes|y|true|done|present|p|ok", flat(c)) : Pattern.matches("no|n|false|not done|absent|a|pending", flat(c))) return c;
        return null;
    }

    private static String flat(String s) { return Pattern.replaceAll(latin(s).toLowerCase(Locale.ROOT), "[^\\p{L}\\p{N}]+", " ").trim(); }

    private static String latin(String s) { return TeluguScript.has(s) ? TeluguScript.latin(s) : HindiScript.has(s) ? HindiScript.latin(s) : s; }

    /** Without the marks a recognizer puts at the end, commas apart from those inside a number as words of their own. */
    private static String clean(String s) { return Pattern.replaceAll(s.replace('\u2019', '\''), "[.?!]+(?= |$)", "", "\\s*,(?!\\d)", " , ", "\\s+", " ", "^(?: ?, ?)+|(?: ?, ?)+$", "").trim(); }

    // ---------- names of columns ----------

    /** Between a name and its value: "sales is 5000", "sales lo 5000", "sales ko 6000". */
    private static final Set<String> LINK = set("is are was were = : - to as of equals equal lo mein me main mai ko ku ki ka ke ni nu hai for , today aaj ivvala column should be will value ante");
    /** Before a name whose value came first: "5000 in sales". */
    private static final Set<String> BEFORE_NAME = set("in into for to under as on of inside the my");
    private static final Set<String> SEPARATOR = set("and , then aur mariyu next plus also tarvata phir inka");
    /** Around everything: "write sales 5000", "… column mein likho". */
    private static final Set<String> EMPTY = set("write put add enter type fill note set make change update correct the my in on for today today's todays its it's it is please boss jarvis ok okay so and , then also yes aaj ka ki ke ko naa na mera meri ivvala ee roju sheet down column columns lo mein me "
            + "likho likh do likhdo daalo dalo rayi raayi rayandi raayandi pettu nimpu bharo karo kar cheyyi cheyi that i hmm um uh are as value values");
    private static final Set<String> SMALL = set("in to on for of is and no the a an me do so by as at i it");

    /** "Amount (Rs)" is "amount". */
    private static String[] nameWords(String name) {
        String s = Pattern.replaceAll(latin(name == null ? "" : name).toLowerCase(Locale.ROOT), "\\([^)]*\\)|\\[[^\\]]*\\]", " ", "'s\\b", "s", "[^\\p{L}\\p{N}]+", " ").trim();
        if (s.isEmpty()) s = flat(name == null ? "" : name);
        return s.isEmpty() ? new String[0] : s.split(" ");
    }

    private static String single(String w) { return w.length() > 4 && w.endsWith("ies") ? w.substring(0, w.length() - 3) + "y" : w.length() > 3 && w.endsWith("s") && !w.endsWith("ss") ? w.substring(0, w.length() - 1) : w; }

    private static boolean same(String a, String b) {
        if (a.equals(b) || single(a).equals(single(b))) return true;
        return !b.isEmpty() && Character.isDigit(b.charAt(0)) && small(a) >= 0 && String.valueOf(small(a)).equals(b);
    }

    /** The same word heard a little wrong: "sails" or "sells" for "sales", "expances" for "expenses". */
    private static boolean alike(String a, String b) {
        if (same(a, b)) return true;
        if (a.length() < 4 || b.length() < 4 || Character.isDigit(a.charAt(0)) || Character.isDigit(b.charAt(0))) return false;
        int apart = SoundsLike.lev(a, b);
        String x = SoundsLike.key(a), y = SoundsLike.key(b);
        return x.length() > 1 && x.equals(y) && apart <= 3 && Math.abs(a.length() - b.length()) <= 2 || apart == 1 && Math.min(a.length(), b.length()) >= 6 || apart == 2 && Math.min(a.length(), b.length()) >= 9;
    }

    /** How many words at i are the name of this column; 0 for none. near: also when heard a little wrong. */
    private static int nameAt(String[] w, int i, Column c, boolean near) {
        int n = c.words.length;
        if (n == 0) return 0;
        boolean all = i + n <= w.length;
        for (int k = 0; all && k < n; k++) all = near ? alike(w[i + k], c.words[k]) : same(w[i + k], c.words[k]);
        if (all) return n;
        String whole = String.join("", c.words); // "petrol pump" and "petrolpump", "good will" and "goodwill"
        if (n > 1 && w[i].length() > 4 && w[i].equals(whole)) return 1;
        return n == 1 && i + 1 < w.length && whole.length() > 5 && (w[i] + w[i + 1]).equals(whole) ? 2 : 0;
    }

    /** A column's name found in the words. */
    private static final class Spot {
        final int from, to; final Column column;
        Spot(int from, int to, Column column) { this.from = from; this.to = to; this.column = column; }
    }

    /** The names in the words, in order; null when one can be read in two ways. */
    private static List<Spot> names(String[] w, List<Column> columns) {
        List<Spot> found = new ArrayList<>();
        Set<Column> used = new HashSet<>();
        int i = 0;
        while (i < w.length) {
            boolean edge = i == 0 || !found.isEmpty() && found.get(found.size() - 1).to == i || SEPARATOR.contains(w[i - 1]) || numeric(w[i - 1]) || big(w[i - 1]) || MONEY.contains(w[i - 1]) || BEFORE_NAME.contains(w[i - 1]) && number(w, i - 2) || Pattern.matches("in|into|under", w[i - 1]) || onlyEmpty(w, i) || closed(w, found, i);
            Spot spot = spot(w, i, columns, edge);
            if (spot == TWO) return null;
            if (spot != null && !used.contains(spot.column)) {
                boolean value = valueNext(w, spot.to, spot.column);
                int from = found.isEmpty() ? 0 : found.get(found.size() - 1).to;
                edge |= answers(strip(w, from, i), spot.column) || worded(w, found, i); // "present status"; "ravi present priya absent"
                // In the middle of other words ("notes good sales today") it is only a name when a number follows; then it is unclear, and he is asked.
                if (edge || value) { used.add(spot.column); found.add(spot); i = spot.to; continue; }
                if (spot.column.open()) return null;
            }
            i++;
        }
        return found;
    }

    private static final Spot TWO = new Spot(0, 0, null);

    private static boolean number(String[] w, int i) { return i >= 0 && (numeric(w[i]) || big(w[i]) || MONEY.contains(w[i])); }

    private static boolean onlyEmpty(String[] w, int to) { for (int i = 0; i < to; i++) if (!EMPTY.contains(w[i])) return false; return true; }

    /** The column before already has a whole answer: a choice from its list, or yes or no for a tick box. */
    private static boolean closed(String[] w, List<Spot> found, int i) {
        if (found.isEmpty()) return false;
        Spot s = found.get(found.size() - 1);
        if (s.to >= i) return false;
        return answers(strip(w, s.to, i), s.column);
    }

    /** "Ravi present Priya absent", "customer ramesh village kothapet": he goes from name to name, and the one before has its few words. Not inside notes, which may name anything. */
    private static boolean worded(String[] w, List<Spot> found, int i) {
        if (found.isEmpty() || !onlyEmpty(w, found.get(0).from)) return false;
        Spot s = found.get(found.size() - 1);
        List<String> v = strip(w, s.to, i);
        return !v.isEmpty() && v.size() <= 3 && !s.column.free() && !s.column.amounts() && s.column.open() && !HAS_DIGIT.matcher(String.join(" ", v)).find();
    }

    /** A whole choice from the column's list, or yes or no for a tick box. */
    private static boolean answers(List<String> words, Column c) {
        String v = String.join(" ", words);
        return !v.isEmpty() && (c.kind.equals("check") ? yesNo(v) != null : !c.choices.isEmpty() && choice(v, c.choices) != null);
    }

    private static boolean valueNext(String[] w, int i, Column c) {
        while (i < w.length && LINK.contains(w[i])) i++;
        if (c.kind.equals("check") || !c.choices.isEmpty()) for (int k = i + 1; k <= w.length && k <= i + 3; k++) if (answers(Arrays.asList(w).subList(i, k), c)) return true;
        return i < w.length && (numeric(w[i]) || big(w[i]) || MONEY.contains(w[i]) || w[i].startsWith("₹") || w[i].startsWith("rs."));
    }

    private static Spot spot(String[] w, int i, List<Column> columns, boolean edge) {
        for (int pass = 0; pass < (edge ? 3 : 1); pass++) {
            Spot best = null;
            int as = 0;
            for (Column c : columns) {
                int n = pass < 2 ? nameAt(w, i, c, pass == 1) : part(w[i], c, columns);
                if (n == 0) continue;
                if (n == 1 && SMALL.contains(w[i]) && !(i + 1 < w.length && number(w, i + 1) && (i == 0 || number(w, i - 1) || UNITS.contains(w[i - 1])))) continue; // a column called "In" or "To"
                if ((!c.open() || pass > 0) && !(edge && valueNext(w, i + n, c))) continue; // a name heard a little wrong needs a number behind it: "cells phone" is no sales
                // "sales 2 lakh" with a column "Sales 2": the 2 belongs to the lakh. "sales 2" alone is the value 2.
                if (n > 1 && Character.isDigit(c.words[c.words.length - 1].charAt(0)) && (i + n >= w.length || big(w[i + n]) || SEPARATOR.contains(w[i + n]))) continue;
                if (best == null || n > best.to - i) { best = new Spot(i, i + n, c); as = 1; }
                else if (n == best.to - i && c != best.column) as++;
            }
            if (best != null) {
                if (pass == 0 && as > 1) for (Column c : columns) if (c.words.length == best.to - i && Arrays.equals(c.words, Arrays.copyOfRange(w, i, best.to))) return new Spot(i, best.to, c); // "sale" and "sales" are both there: the very word
                return as == 1 ? best : TWO;
            }
        }
        return null;
    }

    /** "expenses 1200" for "Shop expenses", when no other column has that word. */
    private static int part(String w, Column c, List<Column> columns) {
        if (w.length() < 4 || c.words.length < 2 || !c.open() || EMPTY.contains(w) || numeric(w)) return 0;
        boolean has = false;
        for (String x : c.words) has |= same(w, x);
        if (!has) return 0;
        for (Column o : columns) if (o != c) for (String x : o.words) if (same(w, x)) return 0;
        return 1;
    }

    // ---------- everything in one sentence ----------

    private static final class Read { final LinkedHashMap<String, Object> values; final boolean named; Read(LinkedHashMap<String, Object> values, boolean named) { this.values = values; this.named = named; } }

    /**
     * Column name to value, from the recognizer's guesses (best first), or empty when it isn't certain. Date and formula columns are
     * never filled. With no name said: the one open column takes everything, and several take exactly as many clear parts in order.
     */
    static LinkedHashMap<String, Object> match(List<String> guesses, List<Column> columns) {
        LinkedHashMap<String, Object> none = new LinkedHashMap<>();
        if (guesses == null || columns == null) return none;
        Read unsure = null;
        String heard = null, first = null;
        for (String g : guesses) {
            if (g == null || g.trim().isEmpty()) continue;
            if (first == null) first = g;
            Read r = named(g, columns);
            if (!r.named) continue;
            if (!r.values.isEmpty() && (unsure == null || numbers(g).equals(numbers(heard)))) {
                // A lower guess may hear one more name ("sales 5000 expenses 1200" below "sales 5000 experience 1200"): only with the same numbers.
                return r.values;
            }
            if (unsure == null) { unsure = r; heard = g; }
        }
        if (unsure != null || first == null) return none;
        return unnamed(first, columns);
    }

    /** All the numbers of a guess, to see that two guesses say the same ones. */
    private static String numbers(String g) {
        StringBuilder b = new StringBuilder();
        for (String w : SPLIT.split(latin(clean(g)).toLowerCase(Locale.ROOT))) { int n = small(w); if (HAS_DIGIT.matcher(w).find()) b.append(w.replace(",", "")).append(' '); else if (big(w)) b.append(w.charAt(0)).append(' '); else if (n >= 0) b.append(n).append(' '); }
        return b.toString();
    }

    private static Read named(String said, List<Column> columns) {
        LinkedHashMap<String, Object> out = new LinkedHashMap<>();
        String own = clean(said), t = latin(own);
        String[] w = SPLIT.split(t.toLowerCase(Locale.ROOT)), o = SPLIT.split(t);
        if (own.isEmpty()) return new Read(out, false);
        List<Spot> at = names(w, columns);
        if (at == null) return new Read(out, true);
        if (at.isEmpty()) return new Read(out, false);
        String[] v = values(w, o, at);
        if (v == null) return new Read(out, true);
        for (int i = 0; i < v.length; i++) {
            Column c = at.get(i).column;
            if (!c.open() || skip(v[i]) && choice(v[i], c.choices) == null) continue; // "expenses nothing" stays empty
            Object x = sure(v[i], c, columns);
            if (x == null) return new Read(new LinkedHashMap<>(), true); // one unclear value makes the cut between the others doubtful too
            out.put(c.name, x);
        }
        return new Read(out, true);
    }

    /** The words that belong to each name, all before or after it; null when they don't add up in exactly one way. */
    private static String[] values(String[] w, String[] o, List<Spot> at) {
        int n = at.size();
        if (n > 20) return null;
        // right[i]: the value of name i stands after it. Worked out from left to right, both ways.
        String[] best = null;
        for (int start = 0; start < 2; start++) {
            String[] v = new String[n];
            boolean ok = true, right = start == 0;
            List<String> head = strip(o, 0, at.get(0).from);
            if (right) { if (!onlyEmpty(w, at.get(0).from)) continue; }
            else { if (!fits(head, w, at, 0)) continue; v[0] = String.join(" ", head); }
            for (int i = 0; ok && i < n; i++) {
                int from = at.get(i).to, to = i + 1 < n ? at.get(i + 1).from : w.length;
                List<String> mid = strip(o, from, to);
                if (i + 1 == n) {
                    if (right) { if (mid.isEmpty()) ok = false; else v[i] = String.join(" ", mid); }
                    else for (int k = from; k < to; k++) ok &= EMPTY.contains(w[k]);
                } else if (right) {
                    int cut = mid.isEmpty() ? -1 : cut(w, from, to, at, i + 1); // "sales 5000 and 1200 in expenses"
                    if (mid.isEmpty()) ok = false;
                    else if (cut < 0) v[i] = String.join(" ", mid);
                    else { v[i] = String.join(" ", strip(o, from, cut)); v[i + 1] = String.join(" ", strip(o, cut + 1, to)); right = false; ok = !v[i].isEmpty(); }
                } else if (mid.isEmpty()) right = true; // "5000 in sales, expenses 1200"
                else if (fits(mid, w, at, i + 1)) v[i + 1] = String.join(" ", mid);
                else ok = false;
            }
            if (!ok) continue;
            for (String x : v) if (x == null || x.isEmpty()) ok = false;
            if (!ok) continue;
            if (best != null && !Arrays.equals(best, v)) return null;
            best = v;
        }
        return best;
    }

    /** May these words, said before the name, be its value: a number, a choice, yes or no, or any words with "in" before the name? */
    private static boolean fits(List<String> v, String[] w, List<Spot> at, int i) {
        if (v.isEmpty()) return false;
        Column c = at.get(i).column;
        String s = String.join(" ", v).toLowerCase(Locale.ROOT);
        if (number(Arrays.asList(s.split(" "))) != null || phone(Arrays.asList(s.split(" ")))) return true;
        if (c.kind.equals("check")) return yesNo(s) != null;
        if (!c.choices.isEmpty() && choice(s, c.choices) != null) return true;
        int b = at.get(i).from - 1;
        while (b > 0 && (w[b].equals("the") || w[b].equals("my"))) b--;
        return b > 0 && (w[b].equals("in") || w[b].equals("into") || w[b].equals("under")) && !HAS_DIGIT.matcher(s).find();
    }

    /** Where "5000 and 1200 in" parts into the value of the name before and the one after: at its last "and", with "in" or "for" before the next name. -1: nowhere. */
    private static int cut(String[] w, int from, int to, List<Spot> at, int next) {
        int b = to - 1;
        while (b > from && (w[b].equals("the") || w[b].equals("my"))) b--;
        if (b <= from || !BEFORE_NAME.contains(w[b])) return -1;
        for (int k = b - 1; k > from; k--) if (SEPARATOR.contains(w[k])) { String s = String.join(" ", strip(w, k + 1, to)); return !s.isEmpty() && fits(Arrays.asList(s.split(" ")), w, at, next) ? k : -1; }
        return -1;
    }

    /** The words from..to without the small ones at both ends. */
    private static List<String> strip(String[] w, int from, int to) {
        while (from < to && (LINK.contains(low(w[from])) || SEPARATOR.contains(low(w[from]))) && !unsureTo(w, from)) from++;
        while (to > from && (SEPARATOR.contains(low(w[to - 1])) || BEFORE_NAME.contains(low(w[to - 1])) || to - 1 > from && Pattern.matches("lo|mein|ko|ki|ku|ka|ke|ni|likho|rayi|raayi|daalo|pettu|hai|undi", low(w[to - 1])))) to--;
        return new ArrayList<>(Arrays.asList(w).subList(from, Math.max(from, to)));
    }

    private static String low(String w) { return w.toLowerCase(Locale.ROOT); }

    /** The value, or null when a number in it may be wrong: "5000 1200", "5000 lunch", "5000 lunch 200". */
    private static Object sure(String v, Column c, List<Column> columns) {
        if (v.isEmpty()) return null;
        Object x = value(v, c);
        if (x == null) return null;
        boolean picked = !c.choices.isEmpty() && c.choices.contains(x);
        if (!c.choices.isEmpty() && !picked) return null;
        if (!(x instanceof String) || picked) return x;
        if (c.amounts() && !HAS_DIGIT.matcher((String) x).find()) return null; // "sales good" was something else
        String[] w = SPLIT.split(v.toLowerCase(Locale.ROOT));
        if (phone(Arrays.asList(w)) || c.free()) return x;
        int numbers = 0, run = 0;
        for (int i = 0; i < w.length; i++) { boolean is = numeric(w[i]) || big(w[i]) || "point".equals(w[i]); if (is && run == 0) numbers++; run = is ? run + 1 : 0; }
        if (!(numeric(w[0]) || big(w[0]) || MONEY.contains(w[0]) || w[0].startsWith("₹"))) return numbers > 0 && run == w.length ? null : Pattern.matches("were|was|are", w[0]) ? null : numbers == 1 && run > 0 && w.length == run + 1 ? null : x; // "sales profit 300"
        if (Pattern.matches("\\d{1,2}(?:[:.]\\d{2})?(?: ?(?:am|pm))? (?:to|-|se|nunchi) \\d{1,2}(?:[:.]\\d{2})?(?: ?(?:am|pm))?|\\d{1,2}[: ][0-5]\\d(?: ?(?:am|pm))?|\\d{1,2}:\\d{2}|\\d{1,2}[/-]\\d{1,2}(?:[/-]\\d{2,4})?", String.join(" ", w))) return x;
        return numbers == 1 && w.length <= 4 && (UNITS.contains(w[w.length - 1]) || x.toString().endsWith("%")) || w.length == 1 ? x : null;
    }

    // ---------- no name said ----------

    private static final Pattern PARTS = Pattern.compile(" (?:,|and then|and|then|aur|mariyu|next|comma|phir|tarvata)(?= )");

    private static LinkedHashMap<String, Object> unnamed(String said, List<Column> columns) {
        LinkedHashMap<String, Object> out = new LinkedHashMap<>();
        List<Column> open = new ArrayList<>();
        for (Column c : columns) if (c.open()) open.add(c);
        if (open.isEmpty() || skip(said) || stop(said)) return out;
        if (open.size() == 1) {
            Object x = value(said, open.get(0));
            if (x != null) out.put(open.get(0).name, x);
            return out;
        }
        String t = latin(clean(said));
        List<String> parts = new ArrayList<>();
        List<String> words = Arrays.asList(SPLIT.split(t.toLowerCase(Locale.ROOT)));
        if (number(words) != null) return out; // "five hundred and fifty" is one number
        for (String p : PARTS.split(t)) if (!p.trim().isEmpty()) parts.add(p.trim());
        if (parts.size() == 1) { // "5000 1200 300"
            parts.clear();
            for (String w : words) { if (!HAS_DIGIT.matcher(w).find() || number(Collections.singletonList(w)) == null) return out; parts.add(w); }
            for (int i = 1; i < parts.size(); i++) if (number(Collections.singletonList(parts.get(i))).compareTo(tail(number(Collections.singletonList(parts.get(i - 1))))) < 0) return out; // "5000 200" may be 5200
        }
        if (parts.size() != open.size()) return out;
        boolean clear = false;
        for (int i = 0; i < parts.size(); i++) {
            Column c = open.get(i);
            Object x = sure(parts.get(i), c, columns);
            if (x == null || x instanceof Number && c.names()) return new LinkedHashMap<>();
            clear |= !(x instanceof String) || !c.choices.isEmpty();
            out.put(c.name, x);
        }
        return clear ? out : new LinkedHashMap<>(); // "milk and bread" may be one answer
    }

    /** 1000 for 5000, 100 for 500: a smaller number after it may belong to it. */
    private static BigDecimal tail(BigDecimal n) {
        BigDecimal t = BigDecimal.ONE;
        if (n.signum() == 0) return BigDecimal.ZERO;
        while (n.remainder(t.multiply(BigDecimal.TEN)).signum() == 0) t = t.multiply(BigDecimal.TEN);
        return t.equals(BigDecimal.ONE) ? BigDecimal.ZERO : t;
    }

    // ---------- "change sales to 6000" ----------

    private static final Pattern CHANGE = Pattern.compile("^(?:please |jarvis |boss |ok |no |can you )*(?:change|correct|make|set|edit|modify|replace|fix|alter|update|put) "),
            FROM_TO = Pattern.compile("\\bfrom .+? to (?=\\S)|(?<=\\S )(?:with|into|by) (?=(?:rs |₹)?\\S+$)"), NOT_OLD = Pattern.compile(" (?:not|instead of|in place of) [^ ]+$|^(.+) (?:ki|ga|ku|ko) $"),
            CHANGE_END = Pattern.compile("(?: (?:ki|ku|ga|ko))?(?: (?:marchu|maarchu|marchandi|maarchandi|badlo|badal do|change karo|change kar do|change cheyyi|change cheyi|kar do|kardo|karo|cheyyi|cheyi))$|(?<=\\d) (?:ki|ku|ga|ko)$");

    /** "change sales to 6000", "make sales 6000 not 5000", "sales ko 6000 karo": only columns that were named, and empty when it isn't certain. */
    static LinkedHashMap<String, Object> fixed(String said, List<Column> columns) {
        if (said == null || columns == null) return new LinkedHashMap<>();
        String t = CHANGE.matcher(clean(said).replaceFirst("^[A-Z]", said.trim().isEmpty() ? "" : String.valueOf(Character.toLowerCase(said.trim().charAt(0))))).replaceFirst("");
        t = NOT_OLD.matcher(FROM_TO.matcher(CHANGE_END.matcher(t).replaceFirst("")).replaceFirst("to ")).replaceFirst("");
        return named(t, columns).values;
    }

    // ---------- skip, stop, and saying it ----------

    private static final String TAIL = "(?: (?:please|boss|jarvis|for now|now|this|it|this one|that|that one|today|ra|andi|yaar))*$";
    private static final Pattern SKIP = Pattern.compile("^(?:ok |okay |no |just |boss )?(?:skip|nothing|leave it blank|leave it empty|leave it as it is|leave it|leave|blank|empty|keep it blank|keep it empty|keep blank|next|next one|next column|go next|go to the next one|pass|none|not now|no value|i don't know|don't know|dont know|no idea|later"
            + "|kuchh? nahi|kuchh? nahin|kuchh? nai|kuchh? bhi nahi|chh?od do|chh?odo|chhoro|chhor do|rehne do|rahne do|khaa?li|khaa?li rakho|khaa?li chh?od do|agla|aage|pata nahi|baad mein|vaddu|vadhu|oddu|vaddule|emi? ledu|yemi ledu|vadiley|vadileyi|vadileseyi|vadilesey|vadileyyi|khaali|taruvata|tarvata|taruvatha|teliyadu|teledu)" + TAIL);
    private static final Pattern STOP = Pattern.compile("^(?:ok |okay |no |boss )?(?:stop|stop it|cancel|cancel it|that's all|thats all|that is all|that's it|thats it|enough|no more|nothing else|nothing more|i'm done|im done|i am done|never mind|nevermind|forget it|exit|quit|close|finish|leave the rest|skip the rest|skip all|skip everything"
            + "|bas|bass|bas karo|bas itna hi|itna hi|bas ho gaya|ruko|ruk jao|band karo|rehne do sab|khatam|aur nahi|aur kuchh? nahi|chalu|chaa?lu|inka chaa?lu|inka vaddu|inka emi ledu|aapu|apu|aapey|aapeyi|aapeseyi|aapandi|anthe|ante|anthey|ayipoyindi inka)" + TAIL);

    private static String plainAnswer(String said) { return said == null ? "" : latin(clean(said)).toLowerCase(Locale.ROOT).replace(" ,", "").trim(); }

    /** "skip", "leave it", "kuch nahi", "vaddu": this column stays empty. */
    static boolean skip(String said) { return SKIP.matcher(plainAnswer(said)).matches(); }

    /** "stop", "that's all", "bas", "chalu": no more questions. */
    static boolean stop(String said) { return STOP.matcher(plainAnswer(said)).matches(); }

    /** "sales 5,000, expenses 1,200 and notes good day". */
    static String words(Map<String, ?> values) {
        StringBuilder b = new StringBuilder();
        int i = 0;
        for (Map.Entry<String, ?> e : values.entrySet()) {
            b.append(i == 0 ? "" : i == values.size() - 1 ? " and " : ", ").append(small1(e.getKey())).append(' ').append(said(e.getKey(), e.getValue()));
            i++;
        }
        return b.toString();
    }

    /** Jarvis made the first letter of a text a capital; inside his sentence it is small again, but not in a name. */
    private static String said(String column, Object v) {
        String s = shown(v);
        boolean small = v instanceof String && s.length() > 1 && Character.isLowerCase(s.charAt(1)) && s.substring(1).equals(s.substring(1).toLowerCase(Locale.ROOT)) && !new Column(column, "text", null).names();
        return small ? Character.toLowerCase(s.charAt(0)) + s.substring(1) : s;
    }

    /** One value as Jarvis says it: 5,000, yes, or the text. */
    static String shown(Object v) {
        if (v instanceof Boolean) return (Boolean) v ? "yes" : "no";
        if (!(v instanceof Number)) return String.valueOf(v);
        double d = ((Number) v).doubleValue();
        return d < 0 ? "minus " + Expenses.money(-d) : Expenses.money(d);
    }

    /** "Sales" is "sales"; "GST" stays. */
    private static String small1(String name) { return name.length() > 1 && Character.isUpperCase(name.charAt(1)) ? name : name.toLowerCase(Locale.ROOT); }
}
