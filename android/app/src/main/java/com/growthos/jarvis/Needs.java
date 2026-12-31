package com.growthos.jarvis;

import java.util.Arrays;

/**
 * The words a pattern can't match without: "^(?:turn|switch) on (.+)$" needs "turn on " or "switch on ". It reads the regex
 * once and only claims what is certain; for anything it doesn't know (other flags, unusual signs) it claims nothing, and
 * {@link Pattern} then always asks the engine. NeedsTest holds every pattern of the app against real sentences.
 * It runs for thousands of patterns while Jarvis gets ready, so plain letters are taken in one go and lists are arrays.
 */
final class Needs {
    /** The most texts one piece may stand for before they are kept as a need of their own; the most words of one need; the most letters of a class. */
    private static final int TEXTS = 40, WORDS = 400, SIGNS = 20;
    private static final String[][] NONE = {};
    private static final String[] EMPTY = {""};
    /** Stands for any digit, also those of other scripts (Android's engine takes them for \\d). */
    static final String DIGIT = "\0";
    private static final String[] A_DIGIT = {DIGIT};

    /** A piece of the pattern: every text it can be (null: too many to list), and needs: the text must have one word of each. */
    private static final class Piece {
        String[] texts;
        String[][] needs = NONE;
        int count;
        boolean ahead; // looks ahead or behind: takes no room itself

        void need(String[] words) {
            if (count == needs.length) needs = Arrays.copyOf(needs, count + 4);
            needs[count++] = words;
        }

        void needsOf(Piece q) { for (int k = 0; k < q.count; k++) need(q.needs[k]); }

        /** Its texts become a need, when they say something: not when it can be empty. */
        void keep(String[] words) {
            String[] w = useful(words);
            if (w != null) need(w);
        }

        /** The need that rules out most, or null. */
        String[] best() {
            if (texts != null) return useful(texts);
            String[] best = null;
            for (int k = 0; k < count; k++) if (best == null || worth(needs[k]) > worth(best)) best = needs[k];
            return best;
        }
    }

    private static final class Unknown extends RuntimeException {
        Unknown() { super("not a pattern to look into", null, false, false); }
    }

    private final String r;
    private final int end;
    private int i;

    private Needs(String regex) { r = regex; end = regex.length(); }

    /** The needs of this pattern, the strongest first; empty when nothing is certain. Each is a list of words of which a matching text has at least one. */
    static String[][] of(String regex, int flags) {
        if (flags != 0) return NONE;
        Piece all;
        try {
            Needs n = new Needs(regex);
            all = n.either();
            if (n.i != regex.length()) return NONE;
        } catch (Unknown | StringIndexOutOfBoundsException | NumberFormatException | StackOverflowError e) { return NONE; }
        if (all.texts != null) all.keep(all.texts);
        String[][] out = new String[Math.min(3, all.count)][];
        for (int k = 0; k < out.length; k++) {
            int best = -1;
            for (int j = 0; j < all.count; j++) if (all.needs[j] != null && (best < 0 || worth(all.needs[j]) > worth(all.needs[best]))) best = j;
            out[k] = all.needs[best];
            all.needs[best] = null;
        }
        return out;
    }

    private static int worth(String[] words) {
        int least = 6;
        for (String w : words) least = Math.min(least, w.length());
        return least * 100 - words.length;
    }

    /** Without the words that hold another one ("please send" when "send" is there too); null: says nothing. */
    private static String[] useful(String[] words) {
        for (String w : words) if (w.isEmpty()) return null;
        if (words.length < 2 || words.length > 12) return words;
        String[] out = new String[words.length];
        int n = 0;
        for (int a = 0; a < words.length; a++) {
            boolean spare = false;
            for (int b = 0; b < words.length && !spare; b++) spare = a != b && words[a].contains(words[b]) && (b < a || words[b].length() < words[a].length());
            if (!spare) out[n++] = words[a];
        }
        return n == words.length ? words : Arrays.copyOf(out, n);
    }

    private static final boolean[] SIGN = new boolean[128];
    static { for (char c : "\\^$.|?*+()[]{}".toCharArray()) SIGN[c] = true; }

    /** Where the plain letters from here on end. */
    private int plain(int from) {
        int k = from;
        while (k < end) {
            char c = r.charAt(k);
            if (c < 128 ? SIGN[c] : Character.isSurrogate(c)) break;
            k++;
        }
        return k;
    }

    private static boolean times(char c) { return c == '?' || c == '*' || c == '+' || c == '{'; }

    /** "a|b|c" up to its closing bracket or the end. */
    private Piece either() {
        Piece way = row();
        if (i >= end || r.charAt(i) != '|') return way;
        String[] words = new String[16];
        int n = 0;
        boolean exact = true, says = true;
        while (true) {
            String[] w = null;
            if (way != null && (w = way.texts) == null) { exact = false; w = way.best(); }
            if (w == null) says = false;
            else for (String t : w) {
                if (t.isEmpty()) says = false;
                if (n > WORDS) continue;
                if (n == words.length) words = Arrays.copyOf(words, 2 * n);
                words[n++] = t;
            }
            if (i >= end || r.charAt(i) != '|') break;
            i++;
            int to = plain(i);
            if (to > i && (to == end || r.charAt(to) == '|' || r.charAt(to) == ')')) { // a plain word, as most are
                way = new Piece();
                way.texts = new String[]{r.substring(i, to)};
                i = to;
            } else way = row();
        }
        Piece p = new Piece();
        words = Arrays.copyOf(words, n);
        if (exact && n <= TEXTS) p.texts = words; else if (says && n <= WORDS) p.need(words);
        return p;
    }

    /** One piece after the other: "send (?:a )?message to". */
    private Piece row() {
        Piece p = new Piece();
        String[] run = EMPTY;
        boolean exact = true;
        while (i < end) {
            int to = plain(i);
            if (to > i && to < end && times(r.charAt(to))) to--; // what follows is about the last letter alone
            if (to > i) {
                String t = r.substring(i, to);
                i = to;
                if (run == EMPTY) run = new String[]{t};
                else {
                    String[] longer = new String[run.length];
                    for (int k = 0; k < longer.length; k++) longer[k] = run[k].concat(t);
                    run = longer;
                }
                continue;
            }
            char c = r.charAt(i);
            if (c == '|' || c == ')') break;
            Piece q = item();
            if (q == null) continue;
            if (q.ahead) { exact = false; if (q.texts != null) p.keep(q.texts); else p.needsOf(q); continue; }
            if (q.texts != null && run.length * q.texts.length <= TEXTS) {
                if (run == EMPTY) { run = q.texts; continue; }
                String[] longer = new String[run.length * q.texts.length];
                int n = 0;
                for (String a : run) for (String b : q.texts) longer[n++] = a.concat(b);
                run = longer;
                continue;
            }
            exact = false;
            p.keep(run);
            p.needsOf(q);
            run = q.texts != null ? q.texts : EMPTY;
        }
        if (exact) p.texts = run; else p.keep(run);
        return p;
    }

    /** One sign, group or class with what follows it (?, *, +, {2,3}). Null: it takes no room and says nothing. */
    private Piece item() {
        char c = r.charAt(i);
        Piece a;
        if (c == '(') a = group();
        else if (c == '[') a = letters();
        else if (c == '\\') a = escaped();
        else if (c == '^' || c == '$') { i++; a = null; }
        else if (c == '.') { i++; a = new Piece(); }
        else if (c < 128 && SIGN[c] || Character.isSurrogate(c)) throw new Unknown();
        else { i++; a = text(String.valueOf(c)); }
        if (i >= end) return a;
        char q = r.charAt(i);
        if (!times(q)) return a;
        i++;
        boolean none = q == '?' || q == '*', many = q != '?';
        if (q == '{') {
            int close = r.indexOf('}', i);
            none = Integer.parseInt(r.substring(i, close).split(",", 2)[0].trim()) == 0;
            i = close + 1;
        }
        if (i < end && (r.charAt(i) == '?' || r.charAt(i) == '+')) i++; // as few, or as many as there are
        if (a == null) return null;
        Piece p = new Piece();
        if (none) {
            if (!many && !a.ahead && a.texts != null && a.texts.length < TEXTS) {
                p.texts = Arrays.copyOf(a.texts, a.texts.length + 1);
                p.texts[a.texts.length] = "";
            }
            return p;
        }
        if (a.texts != null) p.keep(a.texts); else p.needsOf(a);
        return p;
    }

    private static Piece text(String... texts) {
        Piece p = new Piece();
        p.texts = texts;
        return p;
    }

    private Piece group() {
        i++;
        boolean ahead = false, not = false;
        if (i < end && r.charAt(i) == '?') {
            char k = r.charAt(i + 1);
            if (k == ':' || k == '>') i += 2;
            else if (k == '=') { i += 2; ahead = true; }
            else if (k == '!') { i += 2; not = true; }
            else if (r.startsWith("?<=", i)) { i += 3; ahead = true; }
            else if (r.startsWith("?<!", i)) { i += 3; not = true; }
            else if (k == '<') i = r.indexOf('>', i) + 1; // a name
            else if (r.startsWith("?s)", i)) { i += 3; return null; }
            else throw new Unknown(); // "(?i)" and other flags
        }
        Piece p = either();
        if (r.charAt(i) != ')') throw new Unknown();
        i++;
        if (not) return null;
        p.ahead = ahead;
        return p;
    }

    /** "[ae]": one of a few letters; any other class can be anything. */
    private Piece letters() {
        int from = ++i, n = 0;
        String[] few = new String[SIGNS];
        if (r.charAt(i) == '^') { few = null; i++; }
        if (r.charAt(i) == ']') throw new Unknown();
        for (int deep = 1; ; i++) {
            char c = r.charAt(i), to = c;
            if (c == ']' && --deep == 0) break;
            if (c == '\\') {
                c = to = r.charAt(++i);
                if (c == 'Q') throw new Unknown();
                if (Character.isLetterOrDigit(c)) few = null;
            } else if (c == '[') { deep++; few = null; }
            else if (c == '&' || Character.isSurrogate(c)) few = null;
            else if (c == '-' && i > from && r.charAt(i + 1) != ']') {
                c = (char) (r.charAt(i - 1) + 1); // a to z: a was the last one, z comes next
                to = (char) (r.charAt(i + 1) - 1);
                if (!Character.isLetterOrDigit(c) || !Character.isLetterOrDigit(r.charAt(i + 1)) || r.charAt(i - 2) == '\\') few = null;
            }
            for (; few != null && c <= to; c++) if (n == SIGNS) few = null; else few[n++] = String.valueOf(c);
        }
        i++;
        return few == null ? new Piece() : text(Arrays.copyOf(few, n));
    }

    private Piece escaped() {
        char c = r.charAt(i + 1);
        i += 2;
        if ("bBAzZG".indexOf(c) >= 0) return null;
        if (c == 'd') { Piece p = new Piece(); p.need(A_DIGIT); return p; }
        if ("DsSwWhHvVRX".indexOf(c) >= 0) return new Piece();
        if (c == 'p' || c == 'P') { i = r.charAt(i) == '{' ? r.indexOf('}', i) + 1 : i + 1; return new Piece(); }
        if (c >= '1' && c <= '9') { while (i < end && Character.isDigit(r.charAt(i))) i++; return new Piece(); } // the same as a group before
        if (c == 'n') return text("\n");
        if (c == 't') return text("\t");
        if (c == 'r') return text("\r");
        if (c == 'u') {
            char u = (char) Integer.parseInt(r.substring(i, i + 4), 16);
            i += 4;
            if (Character.isSurrogate(u)) throw new Unknown();
            return text(String.valueOf(u));
        }
        if (c == 'Q') {
            int close = r.indexOf("\\E", i);
            if (close < 0) throw new Unknown();
            String t = r.substring(i, close);
            i = close + 2;
            if (i < end && times(r.charAt(i))) throw new Unknown(); // is about the last letter only
            return text(t);
        }
        if (Character.isLetterOrDigit(c) || Character.isSurrogate(c)) throw new Unknown();
        return text(String.valueOf(c));
    }
}
