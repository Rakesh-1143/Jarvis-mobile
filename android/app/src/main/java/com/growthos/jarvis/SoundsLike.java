package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * How alike two spoken words sound, for {@link NearCommand}. Pure Java, unit-tested. A small Soundex/Metaphone-style key
 * made for Indian English: v and w sound the same, "th" and "dh" are a t or d, "sh" is an s, and d/t share one sound.
 * A short list covers words the speech engine often swaps outright ("one" for "what", "of" for "off", "touch" for "torch").
 */
final class SoundsLike {
    private SoundsLike() { }

    /** A word sounds the same (same key): close enough to count as the word meant. */
    static final double SOFT = 0.85;

    /** Words the phone's speech engine often hears instead of the word meant (heard -> meant). */
    private static final Map<String, String> SAME = new HashMap<>();
    static {
        String[][] pairs = {
            {"one", "what"}, {"wat", "what"}, {"vat", "what"}, {"wot", "what"}, {"whot", "what"}, {"vot", "what"},
            {"of", "off"}, {"aff", "off"}, {"auf", "off"}, {"own", "on"},
            {"touch", "torch"}, {"tourch", "torch"}, {"tarch", "torch"}, {"church", "torch"}, {"porch", "torch"}, {"torches", "torch"},
            {"da", "the"}, {"de", "the"}, {"di", "the"}, {"thee", "the"},
            {"school", "scroll"}, {"skrol", "scroll"}, {"scrawl", "scroll"}, {"stroll", "scroll"},
            {"dawn", "down"}, {"don", "down"}, {"town", "down"},
            {"tym", "time"}, {"taim", "time"}, {"thyme", "time"},
            {"dait", "date"}, {"dat", "date"}, {"debt", "date"},
            {"battle", "battery"}, {"batry", "battery"}, {"battry", "battery"},
            {"valume", "volume"}, {"wolume", "volume"}, {"volum", "volume"}, {"column", "volume"},
            {"bak", "back"}, {"bag", "back"}, {"hom", "home"},
            {"lok", "lock"}, {"log", "lock"},
            {"wether", "weather"}, {"whether", "weather"},
            {"nite", "night"}, {"brightnes", "brightness"}, {"britness", "brightness"},
            {"mesage", "message"}, {"massage", "message"}, {"masage", "message"}, {"cal", "call"}, {"kal", "call"}, {"col", "call"},
            {"opan", "open"}, {"oppen", "open"}, {"upon", "open"},
            {"distrub", "disturb"}, {"disturbed", "disturb"},
        };
        for (String[] p : pairs) SAME.put(p[0], p[1]);
    }

    /** Small words that change little when added, dropped or misheard. */
    private static final Set<String> FILLER = new HashSet<>(Arrays.asList("the", "a", "an", "is", "are", "my", "me", "please", "now", "to",
            "it", "this", "jarvis", "kalki", "hey", "ok", "okay", "boss", "can", "you", "could", "would", "will", "just", "i", "for", "so", "pls"));

    /** Spellings of one thing as two words or one ("wi fi", "you tube"): always written the same way before comparing. */
    private static final String[][] JOIN = {
        {"\\b(?:wi|why|wai|y) ?(?:fi|fai|phi)\\b", "wifi"}, {"\\b(?:you|u|yu) tube\\b", "youtube"}, {"\\bblue tooth\\b", "bluetooth"},
        {"\\b(?:whats|what s|what is|wats|watts) app\\b|\\bwhat sap\\b|\\bwatsapp\\b|\\bwhatsap\\b", "whatsapp"}, {"\\bflash light\\b", "flashlight"},
        {"\\bscreen shot\\b", "screenshot"}, {"\\bhot spot\\b", "hotspot"}, {"\\baero ?plane\\b|\\bair plane\\b", "airplane"},
        {"\\bd n d\\b", "dnd"}, {"\\bnotification\\b", "notifications"}, {"\\bface book\\b", "facebook"}, {"\\binsta gram\\b", "instagram"},
    };
    private static final Pattern[] JOIN_P = new Pattern[JOIN.length];
    static { for (int i = 0; i < JOIN.length; i++) JOIN_P[i] = Pattern.compile(JOIN[i][0]); }

    /** The words of a sentence, lower case, short forms opened up ("what's" -> "what is") and joined spellings made one. */
    static List<String> words(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        String t = text.toLowerCase(Locale.ROOT).replace('\u2019', '\'');
        t = t.replaceAll("\\b(what|it|that|where|who|how)'s\\b", "$1 is").replaceAll("'", "").replaceAll("[^a-z0-9 ]+", " ").replaceAll("\\s+", " ").trim();
        for (int i = 0; i < JOIN_P.length; i++) t = JOIN_P[i].matcher(t).replaceAll(JOIN[i][1]);
        for (String w : t.split(" ")) if (!w.isEmpty()) out.add(w);
        return out;
    }

    static boolean filler(String w) { return FILLER.contains(w); }

    /** The sounds of the real words, each read as the word it is often heard for ("one" sounds like "what" here). */
    static Set<String> sounds(List<String> words) {
        Set<String> out = new HashSet<>();
        for (String w : words) if (!filler(w)) out.add(key(meant(w)));
        return out;
    }

    /** Weight of a word in a sentence: small words count half. */
    static double weight(String w) { return filler(w) ? 0.5 : 1.0; }

    /** 1 = the same word; {@link #SOFT} or more = sounds the same; lower = a different word. */
    static double sim(String a, String b) {
        if (a.equals(b)) return 1;
        if (meant(a).equals(meant(b))) return 0.92;
        String ka = key(a), kb = key(b);
        if (!ka.isEmpty() && ka.equals(kb)) return SOFT;
        double ch = 1 - lev(a, b) / (double) Math.max(a.length(), b.length());
        return ch >= 0.75 && Math.min(a.length(), b.length()) >= 4 ? ch * 0.8 : ch * 0.4;
    }

    private static String meant(String w) { String m = SAME.get(w); return m == null ? w : m; }

    /** The sound of a word: consonant codes in order, a leading vowel as "A", repeats merged, a plural s dropped. */
    static String key(String word) {
        if (word == null) return "";
        synchronized (KEYS) {
            String k = KEYS.get(word);
            if (k != null) return k;
            if (KEYS.size() > 20000) KEYS.clear(); // a few thousand contacts' words fit; never grows without end
            k = soundOf(word);
            KEYS.put(word, k);
            return k;
        }
    }

    /** Keys worked out already: one near match compares thousands of word pairs. */
    private static final Map<String, String> KEYS = new HashMap<>();

    private static String soundOf(String word) {
        StringBuilder letters = new StringBuilder();
        boolean digits = false;
        for (int i = 0; i < word.length(); i++) {
            char c = Character.toLowerCase(word.charAt(i));
            if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9') { letters.append(c); digits |= c <= '9'; }
        }
        String s = letters.toString();
        if (s.isEmpty() || digits) return s; // numbers are compared as they are
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i), nx = i + 1 < s.length() ? s.charAt(i + 1) : 0;
            String code;
            switch (c) {
                case 'a': case 'e': case 'i': case 'o': case 'u': case 'y': code = out.length() == 0 ? "A" : ""; break;
                case 'h': code = ""; break;
                case 'p': if (nx == 'h') { i++; code = "F"; } else code = "P"; break;
                case 'f': code = "F"; break;
                case 'v': case 'w': code = "V"; break;
                case 't': case 'd': if (nx == 'h') i++; code = "T"; break;
                case 'c': if (nx == 'h') { i++; code = i + 1 < s.length() && (s.charAt(i + 1) == 'r' || s.charAt(i + 1) == 'l') ? "K" : "C"; } // "chrome" has a k sound
                    else if (nx == 'k') { i++; code = "K"; } else code = nx == 'e' || nx == 'i' || nx == 'y' ? "S" : "K";
                    break;
                case 'k': case 'q': code = "K"; break;
                case 'g': if (nx == 'h') i++; code = "G"; break;
                case 's': if (nx == 'h') i++; code = "S"; break;
                case 'z': code = "S"; break;
                case 'x': code = "KS"; break;
                case 'b': code = "B"; break;
                case 'j': code = "J"; break;
                case 'l': code = "L"; break;
                case 'r': code = "R"; break;
                case 'm': code = "M"; break;
                case 'n': code = "N"; break;
                default: code = "";
            }
            for (int k = 0; k < code.length(); k++) {
                char x = code.charAt(k);
                if (out.length() == 0 || out.charAt(out.length() - 1) != x) out.append(x);
            }
        }
        if (out.length() > 2 && out.charAt(out.length() - 1) == 'S') out.setLength(out.length() - 1);
        return out.toString();
    }

    /** Letters to change, add or drop to turn a into b. */
    static int lev(String a, String b) {
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[b.length()];
    }
}
