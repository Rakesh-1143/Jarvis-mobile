package com.growthos.jarvis;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Phone numbers said digit by digit, as the speech engine sometimes writes them in words: "call nine eight four eight
 * zero one two three four five", "double five triple nine", "plus nine one 98480 12345", "oh" for zero, and the
 * Hindi digits ("nau aath shunya ..."). The engine often mixes both in one number ("98480 one two three four five").
 * Pairs count too, as people read numbers out: "ninety eight four eight zero, twelve three four five" = 9848012345,
 * and "one hundred" = 100.
 *
 * Only a phrase made entirely of digits and digit words counts, so a name such as "Ek Nath" or a message is never
 * turned into a number. Plain Java, unit-tested.
 */
final class SpokenNumbers {
    private SpokenNumbers() { }

    private static final Map<String, String> DIGITS = new HashMap<>();
    static {
        String[][] words = {
                {"zero", "0"}, {"oh", "0"}, {"o", "0"}, {"nought", "0"}, {"shunya", "0"}, {"shoonya", "0"}, {"sunna", "0"},
                {"one", "1"}, {"won", "1"}, {"ek", "1"},
                {"two", "2"}, {"to", "2"}, {"too", "2"}, {"do", "2"},
                {"three", "3"}, {"tree", "3"}, {"teen", "3"},
                {"four", "4"}, {"for", "4"}, {"char", "4"}, {"chaar", "4"},
                {"five", "5"}, {"paanch", "5"}, {"panch", "5"},
                {"six", "6"}, {"chhe", "6"}, {"chhah", "6"}, {"che", "6"},
                {"seven", "7"}, {"saat", "7"}, {"sat", "7"},
                {"eight", "8"}, {"aath", "8"}, {"ath", "8"},
                {"nine", "9"}, {"nau", "9"}, {"no", "9"},
        };
        for (String[] w : words) DIGITS.put(w[0], w[1]);
    }

    private static final Map<String, Integer> TENS = new HashMap<>();
    private static final Map<String, String> TEENS = new HashMap<>();
    static {
        String[] tens = {"twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"};
        for (int i = 0; i < tens.length; i++) TENS.put(tens[i], i + 2);
        String[] teens = {"ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"};
        for (int i = 0; i < teens.length; i++) TEENS.put(teens[i], String.valueOf(10 + i));
    }
    private static final java.util.Set<String> UNITS = new java.util.HashSet<>(java.util.Arrays.asList(
            "one", "two", "three", "four", "five", "six", "seven", "eight", "nine"));

    /** Repeats: "double five" = 55, "triple nine" = 999. */
    private static int repeat(String w) {
        switch (w) {
            case "double": case "dubble": case "dabal": return 2;
            case "triple": case "tripple": case "tribble": return 3;
            default: return 0;
        }
    }

    /**
     * The digits of a phone number said in words or mixed with digits ("+" kept in front), or null when the phrase is
     * not only a number or has fewer than {@code min} digits.
     */
    static String phone(String said, int min) {
        if (said == null) return null;
        String t = said.toLowerCase(Locale.ROOT).replaceAll("[,.\\-()]", " ").replaceAll("\\s+", " ").trim();
        if (t.isEmpty()) return null;
        StringBuilder out = new StringBuilder();
        int times = 0;
        boolean wordUsed = false, paired = false;
        String[] w = t.split(" ");
        for (int i = 0; i < w.length; i++) {
            String x = w[i];
            if (i == 0 && (x.equals("plus") || x.equals("+"))) { out.append('+'); continue; }
            if (x.startsWith("+") && i == 0) { out.append('+'); x = x.substring(1); if (x.isEmpty()) continue; }
            int r = repeat(x);
            if (r > 0) { if (times > 0) return null; times = r; wordUsed = true; continue; }
            // Pairs, as numbers are often read out: "ninety eight four eight zero" = 98480, "twelve" = 12, "one hundred" = 100.
            if (times == 0 && TENS.containsKey(x)) {
                boolean unit = i + 1 < w.length && UNITS.contains(w[i + 1]);
                out.append(TENS.get(x)).append(unit ? DIGITS.get(w[i + 1]) : "0");
                if (unit) i++;
                wordUsed = true;
                paired = true;
                continue;
            }
            if (times == 0 && TEENS.containsKey(x)) { out.append(TEENS.get(x)); wordUsed = true; paired = true; continue; }
            if (x.equals("hundred") && i > 0 && UNITS.contains(w[i - 1]) && times == 0) { out.append("00"); wordUsed = true; continue; }
            String d = x.matches("\\d+") ? x : DIGITS.get(x);
            if (d == null) return null;
            if (!x.equals(d)) wordUsed = true;
            if (times > 0) {
                if (d.length() != 1) return null; // "double 55" is not something people say
                for (int k = 0; k < times; k++) out.append(d);
                times = 0;
            } else out.append(d);
        }
        if (times > 0) return null; // ended on "double"
        int count = out.length() - (out.length() > 0 && out.charAt(0) == '+' ? 1 : 0);
        // Short words like "to", "for", "no" alone are ordinary words: a number needs real length when words are used.
        if (count < min || wordUsed && count < 3) return null;
        // "seven eleven", "twenty four seven" are names (a shop, a contact), not short codes: pairs only in a real number.
        if (paired && count < 5) return null;
        return out.toString();
    }

    /** Digits spaced out so the phone voice reads the number back digit by digit: "+91 9 8 4 8 0 ...". */
    static String spaced(String number) {
        if (number == null) return "";
        StringBuilder b = new StringBuilder();
        for (char c : number.toCharArray()) { if (b.length() > 0 && b.charAt(b.length() - 1) != '+') b.append(' '); b.append(c); }
        return b.toString();
    }

    /** A phone number for "call ..." or "sms ...": at least 3 digits (short codes like 100, 112, 198 count). */
    static String phone(String said) { return phone(said, 3); }
}
