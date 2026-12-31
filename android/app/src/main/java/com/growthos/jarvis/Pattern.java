package com.growthos.jarvis;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Speed: {@link java.util.regex.Pattern} with a shortcut, used by every rule in this package (same package, same name: a class
 * without an import of java.util.regex gets this one). A sentence is held against about 2,000 patterns, and on a phone each try
 * is a trip into Android's own pattern engine. Nearly every pattern can only match a text with certain words in it ("torch" or
 * "flash"), so {@link Needs} finds those words once, they are looked for in plain Java, and the engine is asked only when they
 * are there. A pattern is also built only when it is asked the first time: most never are, and each takes memory of its own.
 */
final class Pattern {
    static final int CASE_INSENSITIVE = java.util.regex.Pattern.CASE_INSENSITIVE, UNICODE_CASE = java.util.regex.Pattern.UNICODE_CASE,
            DOTALL = java.util.regex.Pattern.DOTALL, MULTILINE = java.util.regex.Pattern.MULTILINE;

    private final String regex;
    private final int flags;
    private volatile java.util.regex.Pattern real;
    private volatile Need[] needs;

    private Pattern(String regex, int flags) { this.regex = regex; this.flags = flags; }

    static Pattern compile(String regex) { return compile(regex, 0); }
    static Pattern compile(String regex, int flags) {
        if (regex == null) throw new NullPointerException("regex");
        return new Pattern(regex, flags);
    }
    static String quote(String text) { return java.util.regex.Pattern.quote(text); }

    private static final Map<String, Pattern> KNOWN = new ConcurrentHashMap<>();

    /** The pattern for a regex written in the middle of a rule: built once, not at every sentence as String.matches and String.replaceAll do. Only for fixed texts. */
    static Pattern of(String regex) {
        Pattern p = KNOWN.get(regex);
        if (p == null) KNOWN.put(regex, p = compile(regex));
        return p;
    }

    /** As text.matches(regex), but the pattern is kept. */
    static boolean matches(String regex, CharSequence text) { return of(regex).matcher(text).matches(); }

    /** As text.replaceAll(regex, by) for each pair in turn: replaceAll(t, "a", "b", "c", "d"). */
    static String replaceAll(String text, String... pairs) {
        for (int i = 0; i < pairs.length; i += 2) text = of(pairs[i]).matcher(text).replaceAll(pairs[i + 1]);
        return text;
    }

    /** The same with only the first one of each. */
    static String replaceFirst(String text, String... pairs) {
        for (int i = 0; i < pairs.length; i += 2) text = of(pairs[i]).matcher(text).replaceFirst(pairs[i + 1]);
        return text;
    }

    Matcher matcher(CharSequence text) { return new Matcher(this, text); }
    String pattern() { return regex; }
    int flags() { return flags; }
    String[] split(CharSequence text) { return real().split(text); }
    String[] split(CharSequence text, int limit) { return real().split(text, limit); }
    @Override public String toString() { return regex; }

    /** The engine's own pattern. */
    java.util.regex.Pattern real() {
        java.util.regex.Pattern p = real;
        if (p == null) real = p = java.util.regex.Pattern.compile(regex, flags);
        return p;
    }

    /** False: the text lacks a word this pattern can't do without, so it is nowhere in it. */
    boolean possible(CharSequence text) {
        Need[] all = needs;
        if (all == null) needs = all = Need.all(regex, flags);
        if (all.length == 0) return true;
        String t = text.toString();
        Pairs p = last;
        if (p.of != t) last = p = new Pairs(t);
        for (Need n : all) if (!n.in(p)) return false;
        return true;
    }

    /** "\\s+" by " " leaves a text with single spaces as it is: no need to ask. */
    boolean leaves(CharSequence text, String by) {
        if (!by.equals(" ") || !regex.equals("\\s+")) return false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == ' ' ? i > 0 && text.charAt(i - 1) == ' ' : c < ' ' || c > '~' && (Character.isWhitespace(c) || Character.isSpaceChar(c) || c == '\u0085')) return false;
        }
        return true;
    }

    /** The text the last pattern was held against: the next one is nearly always held against the same. */
    private static volatile Pairs last = new Pairs("");

    /** Which letters, and which two next to each other, a text has, as marks in a small table: a word whose first or last two are not marked isn't in it. */
    private static final class Pairs {
        /** After the 1,024 places for two letters: 128 for one letter, and one for any digit. */
        private static final int ONE = 1024, DIGIT = ONE + 128;
        final String of;
        private final long[] marks = new long[DIGIT / 64 + 1];

        Pairs(String text) {
            of = text;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                set(ONE + (c & 127));
                if (i > 0) set(two(text.charAt(i - 1), c));
                if (Character.isDigit(c)) set(DIGIT);
            }
        }

        private static int two(char a, char b) { return a * 37 + b & 1023; }
        private void set(int m) { marks[m >> 6] |= 1L << m; }
        boolean has(int m) { return (marks[m >> 6] >>> m & 1) != 0; }

        /** The place of the first (else the last) two letters of a word. */
        static short of(String w, boolean first) {
            int n = w.length();
            return (short) (w.equals(Needs.DIGIT) ? DIGIT : n == 1 ? ONE + (w.charAt(0) & 127) : first ? two(w.charAt(0), w.charAt(1)) : two(w.charAt(n - 2), w.charAt(n - 1)));
        }
    }

    /** Words of which a text that matches has at least one. */
    private static final class Need {
        private final String[] words;
        private final short[] first, last;

        private Need(String[] words) {
            this.words = words;
            first = new short[words.length];
            last = new short[words.length];
            for (int i = 0; i < words.length; i++) {
                first[i] = Pairs.of(words[i], true);
                last[i] = Pairs.of(words[i], false);
            }
        }

        static Need[] all(String regex, int flags) {
            String[][] words = Needs.of(regex, flags);
            Need[] all = new Need[words.length];
            for (int i = 0; i < all.length; i++) all[i] = new Need(words[i]);
            return all;
        }

        boolean in(Pairs text) {
            for (int i = 0; i < words.length; i++) if (text.has(first[i]) && text.has(last[i]) && (first[i] == Pairs.DIGIT || text.of.contains(words[i]))) return true;
            return false;
        }
    }
}
