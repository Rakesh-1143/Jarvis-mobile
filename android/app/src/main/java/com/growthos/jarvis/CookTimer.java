package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Set a timer for pasta", "maggi timer", "timer for boiled eggs": a kitchen timer with the usual cooking time, so you
 * don't have to know it. The time is said back when the timer starts, and "set a timer for 12 minutes" still wins.
 */
final class CookTimer {
    private CookTimer() { }

    /** Food words and their minutes. Longer names first so "soft boiled egg" isn't read as "egg". */
    private static final String[][] FOODS = {
            {"soft boiled eggs?|half boiled eggs?|runny eggs?", "6"}, {"hard boiled eggs?|boiled eggs?|eggs?|anda|ande", "10"},
            {"maggi|instant noodles|ramen", "2"}, {"noodles", "4"}, {"pasta|spaghetti|macaroni", "10"},
            {"rice|chawal", "18"}, {"pressure cooker|cooker|dal|daal", "12"}, {"tea|chai|green tea", "5"}, {"coffee", "4"},
            {"popcorn", "3"}, {"pizza", "12"}, {"cake", "30"}, {"cookies|biscuits", "12"}, {"oats|porridge", "5"},
            {"poha", "6"}, {"upma", "10"}, {"potatoes|potato|aloo", "20"}, {"milk|doodh", "5"}, {"garlic bread", "10"},
            {"face mask|face pack", "15"}, {"hair oil|mehendi|mehndi|henna", "60"}, {"nap|power nap", "20"}, {"plank", "1"}};
    private static final String FOOD;
    static {
        StringBuilder b = new StringBuilder();
        for (String[] f : FOODS) b.append(b.length() == 0 ? "" : "|").append(f[0]);
        FOOD = "(" + b + ")";
    }
    private static final Pattern ASK = Pattern.compile("^(?:please\\s+)?(?:set|start|put|keep|make)?\\s*(?:a\\s+|the\\s+|my\\s+)?(?:kitchen\\s+|cooking\\s+)?timer\\s+(?:for|on)\\s+(?:the\\s+|my\\s+|some\\s+)?" + FOOD + "$"
            + "|^(?:please\\s+)?(?:set|start|put|keep)?\\s*(?:a\\s+|the\\s+|my\\s+)?" + FOOD + "\\s+timer$"
            + "|^" + FOOD + "\\s+(?:(?:ubalne|ubaalne|banane|pakane|udakabettadaniki)\\s+)?(?:ka|ke liye|kosam|ki)\\s+timer(?:\\s+(?:lagao|laga do|set karo|pettu))?$");

    /** {"TIMER", seconds, ""} for a food timer, or null. Plain Java (unit-tested). */
    static String[] parse(String t) {
        if (t == null || t.length() > 50 || !t.contains("timer")) return null;
        Matcher m = ASK.matcher(t);
        if (!m.matches()) return null;
        String food = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
        for (String[] f : FOODS) if (food.matches(f[0])) return new String[]{"TIMER", String.valueOf(Integer.parseInt(f[1]) * 60), ""};
        return null;
    }
}
