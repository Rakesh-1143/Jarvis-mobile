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
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Double> e : scored(heard, names)) { if (out.size() >= max) break; out.add(e.getKey()); }
        return out;
    }

    /** How close one contact name is to what was heard: 1 the same, 0 not close enough to offer (below 0.6). */
    static double closeness(String heard, String name) {
        List<Map.Entry<String, Double>> s = scored(heard, java.util.Collections.singletonList(name));
        return s.isEmpty() ? 0 : s.get(0).getValue();
    }

    /** Every contact name close enough to what was heard, with how close (best first). */
    private static List<Map.Entry<String, Double>> scored(String heard, List<String> names) {
        String q = sound(AppMatcher.norm(heard).replaceFirst("^(?:the|my|to|tu|two|too)\\s+", "").replaceFirst("\\s+(?:garu|gaaru|ji|sir)$", ""));
        Map<String, Double> best = new LinkedHashMap<>();
        if (q.length() < 2 || names == null) return new ArrayList<>(best.entrySet());
        for (String name : names) {
            if (name == null || name.trim().isEmpty()) continue;
            String full = AppMatcher.norm(name);
            double score = score(q, sound(full));
            for (String w : full.split(" ")) if (w.length() >= 2) score = Math.max(score, score(q, sound(w)) - 0.02); // a first name alone, just below the full name
            if (score >= MIN && (!best.containsKey(name) || best.get(name) < score)) best.put(name, score);
        }
        List<Map.Entry<String, Double>> sorted = new ArrayList<>(best.entrySet());
        sorted.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        return sorted;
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

    /**
     * Spelling folded to how it sounds in Indian English: "Ravee" = "Ravi", "Shreya" = "Sreya", "Thanuj" = "Tanuj",
     * "Laxmi" = "Lakshmi", "Shrinivas" = "Srinivas", "Saurabh" = "Sourabh".
     */
    static String sound(String s) {
        String t = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z ]", "");
        t = t.replace("x", "ks").replace("ksh", "ks").replace("au", "o").replace("ou", "o"); // "Laxmi" = "Lakshmi", "Gaurav" = "Gorav"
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

    private static final Pattern ORDINAL = Pattern.compile("\\b(last|final|middle|first|1st|one|1|okati|modati|modatidi|pehla|pehli|pehle|pahla|pahli"
            + "|second|2nd|two|2|rendu|rendo|rendodi|doosra|dusra|doosri|dusri|doosre|dusre|third|3rd|three|3|moodu|mudo|muddodi|teesra|tisra|teesri|tisri|teesre)\\b");
    private static final Pattern NO_THEN = Pattern.compile("^(?:no|nope|nahi|nahin|kadu|kaadu|not that(?: one)?)\\s+(?:no\\s+)?(?:i\\s+(?:mean|meant|said)\\s+|it'?s\\s+|call\\s+)?(.+)$");

    /** "no not ravi kumar", "no wait ravi kumar", "ravi kumar ko mat karo": the name after "no" is the one refused. */
    private static final Pattern NEGATED = Pattern.compile("\\b(?:not|dont|don t|do not|mat|nahi|nahin|na|wait|cancel|stop|vaddu)\\b");

    /**
     * Which option the answer picks: "yes" (when there is one), "the second one", "the last one", "doosra wala",
     * "Ravindra", "no, Ravi Teja". -1 = none (no, cancel, something else), and -1 too when the answer fits two options
     * equally ("Ravi" for Ravi Kumar or Ravi Teja): calling the wrong person is worse than asking again.
     */
    static int pick(String answer, List<String> options) {
        if (answer == null || options == null || options.isEmpty()) return -1;
        String a = AppMatcher.norm(answer);
        if (VoiceCommand.isNo(a)) {
            // "no, Ravi Teja": a correction that names one of the options picks it; a plain "no" picks nothing.
            Matcher no = NO_THEN.matcher(a);
            return no.matches() && !NEGATED.matcher(no.group(1)).find() ? named(no.group(1), options) : -1;
        }
        if (options.size() == 1 && (VoiceCommand.isYes(a) || a.matches("(?:yes\\s+)?call(?:\\s+(?:him|her|them))?"))) return 0;
        int byName = named(a, options);
        if (byName >= 0) return byName;
        Matcher m = ORDINAL.matcher(a);
        if (m.find()) {
            String w = m.group(1);
            int i = w.matches("last|final") ? options.size() - 1 : w.equals("middle") ? (options.size() == 3 ? 1 : -1)
                    : w.matches("first|1st|one|1|okati|modati|modatidi|pehla|pehli|pehle|pahla|pahli") ? 0
                    : w.matches("second|2nd|two|2|rendu|rendo|rendodi|doosra|dusra|doosri|dusri|doosre|dusre") ? 1 : 2;
            return i >= 0 && i < options.size() ? i : -1;
        }
        List<Map.Entry<String, Double>> again = scored(a.replaceFirst("^(?:call|yes)\\s+", ""), options);
        if (again.isEmpty()) return -1;
        // Two options sound just as close ("ravi" for Ravi Kumar and Ravi Teja): don't guess.
        if (again.size() > 1 && again.get(0).getValue() - again.get(1).getValue() < 0.03) return -1;
        return options.indexOf(again.get(0).getKey());
    }

    /**
     * The option whose whole name is in the answer; the longest when one name holds another ("Ravi Kumar" over
     * "Ravi"). -1 when none is, or when two different names are ("not Ravi Kumar, Ravi Teja" is unclear).
     */
    private static int named(String a, List<String> options) {
        String padded = " " + a + " ";
        int found = -1;
        String foundName = "";
        for (int i = 0; i < options.size(); i++) {
            String n = AppMatcher.norm(options.get(i));
            if (n.isEmpty() || !padded.contains(" " + n + " ")) continue;
            if (found < 0 || (" " + n + " ").contains(" " + foundName + " ")) { found = i; foundName = n; }
            else if (!(" " + foundName + " ").contains(" " + n + " ")) return -1;
        }
        return found;
    }
}
