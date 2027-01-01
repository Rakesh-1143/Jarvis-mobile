package com.growthos.jarvis;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Gets what Jarvis says ready for the voice engine ({@link VoiceModel}): cut into pieces that are made one after the other,
 * so that the first words are heard soon, and written with the letters and marks the engine knows. Plain Java (VoicesTest).
 */
final class VoiceWords {
    private VoiceWords() { }

    /** A piece is at most about this long: longer ones take long to make, and the engine loses its way in them. */
    static final int LONGEST = 160;
    /** The first piece is heard only once it is all made: one longer than this ends at its first comma ("Okay Boss,"). */
    private static final int FIRST = 30, LEAST = 14, OPENING = 8;

    /** A dot after one of these ends no sentence. */
    private static final Set<String> SHORT = Set.of("rs", "dr", "mr", "mrs", "ms", "st", "no", "nos", "vs", "prof", "sri", "smt", "jr", "sr", "pvt", "ltd", "co", "govt", "dept", "approx", "e.g", "i.e",
            "jan", "feb", "mar", "apr", "jun", "jul", "aug", "sep", "sept", "oct", "nov", "dec");

    /** The text in pieces, in order. Nothing is left out. */
    static List<String> pieces(String text) {
        List<String> out = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) return out;
        StringBuilder small = new StringBuilder();
        for (String s : sentences(text.trim())) {
            for (String p : cut(s, LONGEST)) {
                // "Dr. Rao", "No. 5", "Ok." alone: a few letters make no good sentence, so they go with what follows.
                if (small.length() > 0) small.append(' ');
                small.append(p);
                if (small.length() < (out.isEmpty() ? LEAST : 2 * LEAST)) continue;
                out.add(small.toString());
                small.setLength(0);
            }
        }
        if (small.length() > 0) {
            int last = out.size() - 1;
            if (last >= 0 && small.length() < LEAST && out.get(last).length() + small.length() < LONGEST) out.set(last, out.get(last) + " " + small); else out.add(small.toString());
        }
        String first = out.get(0);
        if (first.length() > FIRST) {
            int at = comma(first, OPENING, first.length() - LEAST);
            if (at > 0) { out.set(0, first.substring(0, at).trim()); out.add(1, first.substring(at).trim()); }
        }
        return out;
    }

    private static List<String> sentences(String t) {
        List<String> out = new ArrayList<>();
        int from = 0;
        for (int i = 0; i < t.length(); i++) {
            if (".!?…।".indexOf(t.charAt(i)) < 0) continue;
            int next = i + 1;
            while (next < t.length() && "\"')]”’".indexOf(t.charAt(next)) >= 0) next++;
            if (next >= t.length() || !Character.isWhitespace(t.charAt(next)) || t.charAt(i) == '.' && shortForm(t, from, i, next)) continue;
            out.add(t.substring(from, next).trim());
            from = i = next;
        }
        if (from < t.length() && !t.substring(from).trim().isEmpty()) out.add(t.substring(from).trim());
        return out;
    }

    /** "Dr.", "Rs.", the "A." of "A. R. Rahman", "4 p.m." in the middle of a sentence. */
    private static boolean shortForm(String t, int from, int dot, int next) {
        int start = dot;
        while (start > from && !Character.isWhitespace(t.charAt(start - 1))) start--;
        String w = t.substring(start, dot).toLowerCase(Locale.ROOT);
        if (w.startsWith("(")) w = w.substring(1);
        char then = t.charAt(next + 1 < t.length() ? next + 1 : next);
        return SHORT.contains(w) || w.length() == 1 && Character.isLetter(w.charAt(0)) && !w.equals("i") || (w.endsWith("a.m") || w.endsWith("p.m")) && !Character.isUpperCase(then);
    }

    /** A sentence that is too long, cut at a comma, else before "and" or "but", else between two words. */
    private static List<String> cut(String s, int max) {
        List<String> out = new ArrayList<>();
        while (s.length() > max) {
            int at = -1;
            for (int i = max; i > max / 3 && at < 0; i--) if (",;:".indexOf(s.charAt(i - 1)) >= 0 && s.charAt(i) == ' ') at = i;
            for (int i = max; i > max / 3 && at < 0; i--) if (s.charAt(i) == ' ' && (s.startsWith(" and ", i) || s.startsWith(" but ", i) || s.startsWith(" or ", i) || s.startsWith(" so ", i))) at = i;
            if (at < 0) at = s.lastIndexOf(' ', max);
            if (at <= 0) at = max;
            out.add(s.substring(0, at).trim());
            s = s.substring(at).trim();
        }
        if (!s.isEmpty()) out.add(s);
        return out;
    }

    /** Where the first comma (or colon) between the two places ends, or -1. */
    private static int comma(String s, int from, int to) {
        for (int i = from; i < to; i++) if (",;:".indexOf(s.charAt(i)) >= 0 && s.charAt(i + 1) == ' ') return i + 1;
        return -1;
    }

    /**
     * The language of one piece: an English sentence in a Hindi answer is read as English. whole = the script of the whole
     * answer ({@link SayClean#scriptLanguage}). A Telugu answer stays Telugu, so that one voice says all of it.
     */
    static String language(String piece, String whole) {
        String own = "te".equals(whole) ? whole : SayClean.scriptLanguage(piece);
        if (own != null) return own;
        return whole == null || Pattern.matches("[\\s\\S]*[a-zA-Z][\\s\\S]*", piece) ? "en" : whole;
    }

    /** A letter in a script the engine can't read (Telugu, Tamil): it would leave the word out, so the phone's own voice has to say this. */
    static boolean strange(String piece, int[] table) {
        String t = Normalizer.normalize(piece, Normalizer.Form.NFKD);
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c < 0x0590 || c >= 0x0900 && c < 0x0980 || !Character.isLetter(c)) continue;
            if (c >= 0x0980 && c < 0x0E00 || table[c] < 0) return true; // it has numbers for some Telugu letters, but never learned to read them
        }
        return false;
    }

    /** A piece as the engine wants it: plain marks, an end, and its language around it. */
    static String marked(String piece, String language) {
        String t = Normalizer.normalize(piece, Normalizer.Form.NFKD);
        StringBuilder b = new StringBuilder(t.length() + 16);
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            switch (c) {
                case '–': case '‑': case '—': case '−': b.append('-'); break;
                case '“': case '”': case '«': case '»': b.append('"'); break;
                case '‘': case '’': case '´': case '`': b.append('\''); break;
                case '_': case '[': case ']': case '|': case '/': case '#': case '\\': case '→': case '←': case '<': case '>': b.append(' '); break;
                case '@': b.append(" at "); break;
                case 'ॐ': b.append("ओम"); break;
                default: b.append(c);
            }
        }
        t = Pattern.replaceAll(b.toString(), " ([,.!?;:'])", "$1", "\\s+", " ").trim();
        if (t.isEmpty()) return "";
        if (".!?;:,'\")}…।".indexOf(t.charAt(t.length() - 1)) < 0) t += ".";
        return "<" + language + ">" + t + "</" + language + ">";
    }

    /** The engine's number for each letter (table: one for each of the 65,536 characters, -1 = unknown). Unknown ones are left out; null when no letter stays. */
    static long[] letters(String marked, int[] table) {
        long[] ids = new long[marked.length()];
        int n = 0, real = 0;
        boolean inside = false;
        for (int i = 0; i < marked.length(); i++) {
            char c = marked.charAt(i);
            if (c == '<') inside = true;
            int id = c < table.length ? table[c] : -1;
            if (id >= 0) { ids[n++] = id; if (!inside && Character.isLetterOrDigit(c)) real++; }
            if (c == '>') inside = false;
        }
        return real == 0 ? null : java.util.Arrays.copyOf(ids, n);
    }
}
