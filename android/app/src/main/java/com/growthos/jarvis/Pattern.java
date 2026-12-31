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
    private volatile String[][] needs;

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
        String[][] all = needs;
        if (all == null) needs = all = Needs.of(regex, flags);
        if (all.length == 0) return true;
        String t = text.toString();
        for (String[] any : all) if (!has(t, any)) return false;
        return true;
    }

    private static boolean has(String t, String[] any) {
        for (String w : any) if (t.contains(w)) return true;
        return false;
    }
}
