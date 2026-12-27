package com.growthos.jarvis;

import java.util.regex.Pattern;

/**
 * Puts a live transcript together. The service sends a guess for the part being said, again and again, each one whole
 * (so it replaces the one before), and the finished words of that part once there is a pause. One command can have
 * several parts ("call ... amma"). The words come out the way the phone's own recognizer writes them (no full stops or
 * commas), because every rule in Jarvis was made for that; only what is typed as it is said keeps them. Plain Java,
 * unit-tested.
 */
final class LiveWords {
    private final boolean asWritten;
    private String done = "", now = "";
    private int finals;

    LiveWords() { this(false); }

    /** asWritten = with full stops, commas and "um", as the service writes them. */
    LiveWords(boolean asWritten) { this.asWritten = asWritten; }

    private String words(String text) { return !asWritten ? clean(text) : text == null ? "" : SOUNDS.matcher(text.replace('\u2019', '\'').replace('\u00a0', ' ')).replaceAll(" ").replaceAll("\\s+", " ").trim(); }

    /** The guess for the part being said now. */
    void guess(String text) { now = words(text); }

    /** A part is finished: these words are final. */
    void finished(String text) {
        done = join(done, words(text));
        now = "";
        finals++;
    }

    /** How many parts were finished (also empty ones). */
    int finals() { return finals; }

    /** True while the last words are only a guess. */
    boolean guessing() { return !now.isEmpty(); }

    /** Everything heard so far. */
    String text() { return join(done, withoutRepeat(done, now)); }

    private static String join(String a, String b) { return a.isEmpty() ? b : b.isEmpty() ? a : a + " " + b; }

    /** The first guess after a finished part sometimes starts with that part's last words again ("... youtube" + "youtube and"). */
    static String withoutRepeat(String done, String now) {
        if (done.isEmpty() || now.isEmpty()) return now;
        String[] d = done.split(" "), n = now.split(" ");
        for (int k = Math.min(4, Math.min(d.length, n.length)); k > 0; k--) {
            boolean same = true;
            for (int i = 0; i < k && same; i++) same = bare(d[d.length - k + i]).equalsIgnoreCase(bare(n[i]));
            if (same) return String.join(" ", java.util.Arrays.copyOfRange(n, k, n.length));
        }
        return now;
    }

    private static String bare(String word) { return word.replaceAll("[.,!?;:\u0964]+$", ""); }

    /** Notes about sounds, "[music]" or "<noise>". */
    private static final Pattern SOUNDS = Pattern.compile("\\[[^\\]]*\\]|<[^>]*>");
    /** "6 a.m." is written "6 am", as the parser and most people write it. */
    private static final Pattern AM_PM = Pattern.compile("(?<![\\p{L}])([ap])\\.\\s?m(?:\\.|(?![\\p{L}]))", Pattern.CASE_INSENSITIVE);
    /** A comma inside a number ("1,00,000") goes; other marks go at the start or end of a word, never inside ("6:30", "3.5", "amazon.in"). */
    private static final Pattern IN_NUMBER = Pattern.compile("(?<=\\d),(?=\\d)");
    private static final Pattern MARKS = Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}])[.,!?;:\"\u2026\u201c\u201d\u0964\u0965\u00bf\u00a1\u2013\u2014]+|[.,!?;:\"\u2026\u201c\u201d\u0964\u0965\u2013\u2014]+(?![\\p{L}\\p{M}\\p{N}])");
    /** Sounds people make while thinking, written out word for word by the service. "ha" and "aa" are not here: they mean yes. */
    private static final Pattern THINKING = Pattern.compile("(?<![\\p{L}\\p{M}'-])(?:u+h+m*|u+m+|e+r+m+|h+m+)(?![\\p{L}\\p{M}'-])", Pattern.CASE_INSENSITIVE);
    /** Said twice while starting ("open open youtube", "the the torch"). Not "next next" or "scroll scroll", which can be meant. */
    private static final Pattern STUTTER = Pattern.compile("(?<![\\p{L}\\p{M}'])(the|a|an|to|my|i|is|in|on|for|and|of|it|me|please|open|set|turn|call|send|message|search|start|what|can|you)(?:\\s+\\1)+(?![\\p{L}\\p{M}'])", Pattern.CASE_INSENSITIVE);

    static String clean(String text) {
        if (text == null) return "";
        String t = text.replace('\u2019', '\'').replace('\u2018', '\'').replace('\u00a0', ' ');
        t = SOUNDS.matcher(t).replaceAll(" ");
        t = IN_NUMBER.matcher(AM_PM.matcher(t).replaceAll("$1m")).replaceAll("");
        t = MARKS.matcher(t).replaceAll(" ").replaceAll("\\s+", " ").trim();
        String plain = THINKING.matcher(t).replaceAll(" ").replaceAll("\\s+", " ").trim();
        if (!plain.isEmpty()) t = plain; // "hmm, um" alone stays: Jarvis asks again after it
        return STUTTER.matcher(t).replaceAll("$1");
    }
}
