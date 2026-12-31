package com.growthos.jarvis;

/** {@link java.util.regex.Matcher} for {@link Pattern}: the pattern engine is only asked when the text can match at all. */
final class Matcher {
    private final Pattern pattern;
    private CharSequence text;
    private boolean never;
    private java.util.regex.Matcher real;

    Matcher(Pattern pattern, CharSequence text) {
        this.pattern = pattern;
        this.text = text;
        never = !pattern.possible(text);
    }

    private java.util.regex.Matcher real() {
        if (real == null) real = pattern.real().matcher(text);
        return real;
    }

    boolean matches() { return !never && real().matches(); }
    boolean find() { return !never && real().find(); }
    boolean find(int from) { return !never && real().find(from); }
    boolean lookingAt() { return !never && real().lookingAt(); }

    String replaceAll(String by) { return never || pattern.leaves(text, by) ? text.toString() : real().replaceAll(by); }
    String replaceFirst(String by) { return never ? text.toString() : real().replaceFirst(by); }
    static String quoteReplacement(String text) { return java.util.regex.Matcher.quoteReplacement(text); }

    // After a match, as in java.util.regex; without one these throw IllegalStateException, as there.
    String group() { return real().group(); }
    String group(int n) { return real().group(n); }
    String group(String name) { return real().group(name); }
    int groupCount() { return real().groupCount(); }
    int start() { return real().start(); }
    int start(int n) { return real().start(n); }
    int end() { return real().end(); }
    int end(int n) { return real().end(n); }

    Matcher appendReplacement(StringBuffer to, String by) { real().appendReplacement(to, by); return this; }
    StringBuffer appendTail(StringBuffer to) { return never ? to.append(text) : real().appendTail(to); }

    Matcher reset() { if (real != null) real.reset(); return this; }
    Matcher reset(CharSequence next) {
        text = next;
        never = !pattern.possible(next);
        real = null;
        return this;
    }
    Matcher region(int from, int to) { real().region(from, to); return this; }
    Matcher useTransparentBounds(boolean on) { real().useTransparentBounds(on); return this; }
}
