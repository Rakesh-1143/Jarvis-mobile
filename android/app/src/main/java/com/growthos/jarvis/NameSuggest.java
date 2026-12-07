package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Call Ravee" with no Ravee in the contacts: the contacts spelled or sounding most like it ("Ravi Kumar, Ravindra or
 * Raveena?"), and which one the user picked from those ("the second one", "Ravindra"). Plain Java, unit-tested.
 */
final class NameSuggest {
    private NameSuggest() { }

    private static final double MIN = 0.6;

    /** Up to max contact names that look or sound like what was heard, best first. */
    static List<String> similar(String heard, List<String> names, int max) {
        String q = sound(AppMatcher.norm(heard).replaceFirst("^(?:the|my|to)\\s+", "").replaceFirst("\\s+(?:garu|gaaru|ji|sir)$", ""));
        List<String> out = new ArrayList<>();
        if (q.length() < 2 || names == null) return out;
        Map<String, Double> best = new LinkedHashMap<>();
        for (String name : names) {
            if (name == null || name.trim().isEmpty()) continue;
            String full = AppMatcher.norm(name);
            double score = score(q, sound(full));
            for (String w : full.split(" ")) if (w.length() >= 2) score = Math.max(score, score(q, sound(w)) - 0.02); // a first name alone, just below the full name
            if (score >= MIN && (!best.containsKey(name) || best.get(name) < score)) best.put(name, score);
        }
        List<Map.Entry<String, Double>> sorted = new ArrayList<>(best.entrySet());
        sorted.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        for (Map.Entry<String, Double> e : sorted) { if (out.size() >= max) break; out.add(e.getKey()); }
        return out;
    }

    private static double score(String a, String b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        if (a.equals(b)) return 1;
        int shorter = Math.min(a.length(), b.length());
        if (shorter >= 3 && (a.startsWith(b) || b.startsWith(a))) return 0.85;
        double s = 1.0 - (double) distance(a, b) / Math.max(a.length(), b.length());
        if (a.charAt(0) == b.charAt(0)) s += 0.08;
        return Math.min(s, 0.99);
    }

    /** Spelling folded to how it sounds in Indian English: "Ravee" = "Ravi", "Shreya" = "Sreya", "Thanuj" = "Tanuj". */
    static String sound(String s) {
        String t = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z ]", "");
        t = t.replace("ee", "i").replace("oo", "u").replace("aa", "a").replace("ii", "i").replace("uu", "u")
                .replace("th", "t").replace("dh", "d").replace("bh", "b").replace("ph", "f").replace("sh", "s").replace("kh", "k")
                .replace("gh", "g").replace("ch", "c").replace("ck", "k").replace("q", "k").replace("w", "v").replace("z", "j");
        t = t.replaceAll("y\\b", "i").replaceAll("(.)\\1+", "$1").replaceAll("\\s+", " ").trim();
        return t;
    }

    private static int distance(String a, String b) {
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++)
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            int[] x = prev; prev = cur; cur = x;
        }
        return prev[b.length()];
    }

    /** The question: "Boss, I couldn't find Ravee. Did you mean Ravi Kumar, Ravindra or Raveena? Say the name, or first, second or third." */
    static String ask(String heard, List<String> options) {
        StringBuilder b = new StringBuilder("Boss, I couldn't find ").append(heard).append(" in your contacts. ");
        if (options.size() == 1) return b.append("Did you mean ").append(options.get(0)).append("?").toString();
        b.append("Did you mean ");
        for (int i = 0; i < options.size(); i++) b.append(i == 0 ? "" : i == options.size() - 1 ? " or " : ", ").append(options.get(i));
        return b.append("? Say the name, or say ").append(options.size() == 2 ? "first or second." : "first, second or third.").toString();
    }

    private static final Pattern ORDINAL = Pattern.compile("\\b(first|1st|one|1|okati|modati|second|2nd|two|2|rendu|rendo|third|3rd|three|3|moodu|mudo)\\b");

    /**
     * Which option the answer picks: "yes" (when there is one), "the second one", "Ravindra". -1 = none (no, cancel,
     * something else).
     */
    static int pick(String answer, List<String> options) {
        if (answer == null || options == null || options.isEmpty()) return -1;
        String a = AppMatcher.norm(answer);
        if (VoiceCommand.isNo(a)) return -1;
        if (options.size() == 1 && (VoiceCommand.isYes(a) || a.matches("(?:yes\\s+)?call(?:\\s+(?:him|her|them))?"))) return 0;
        for (int i = 0; i < options.size(); i++) if (a.contains(AppMatcher.norm(options.get(i)))) return i;
        Matcher m = ORDINAL.matcher(a);
        if (m.find()) {
            String w = m.group(1);
            int i = w.matches("first|1st|one|1|okati|modati") ? 0 : w.matches("second|2nd|two|2|rendu|rendo") ? 1 : 2;
            return i < options.size() ? i : -1;
        }
        List<String> again = similar(a.replaceFirst("^(?:call|yes)\\s+", ""), options, 1);
        return again.isEmpty() ? -1 : options.indexOf(again.get(0));
    }
}
