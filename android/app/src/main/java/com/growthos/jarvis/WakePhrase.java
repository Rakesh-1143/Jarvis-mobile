package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds "Hey Jarvis" anywhere in what the speech engine heard and removes it, so the wake phrase can be said
 * inside a sentence: "open YouTube hey Jarvis", "hey Jarvis open YouTube", "can you, Jarvis, set a timer".
 *
 * The on-phone speech engine often writes the name a little differently ("jervis", "jarvas"), so a few close
 * spellings count too. Pure Java, so it is covered by unit tests.
 */
final class WakePhrase {
    private WakePhrase() { }

    /** The name as the speech engines write it. */
    private static final String NAME = "(?:jarvis|jarviss|jarvas|jervis|jarves|jarvi|javis|jarvish|kalki)";
    /** Optional greeting before the name. */
    private static final String GREETING = "(?:(?:hey|hi|hay|hai|he|ok|okay|a|hello|yo)\\s+)?";
    private static final Pattern WAKE = Pattern.compile("(?<![\\p{L}])" + GREETING + NAME + "(?![\\p{L}])");
    /**
     * Looser match used only to confirm a soft wake-model score (the model has already heard something like
     * "Jarvis"): also the mishearings that would be too risky to strip from a real command.
     */
    private static final Pattern SOUNDS_LIKE = Pattern.compile("(?<![\\p{L}])(?:" + NAME.substring(3, NAME.length() - 1) + "|travis|charvis|garvis|jar vis|jarvis's)(?![\\p{L}])");
    /** Words before the wake phrase are only kept up to this many (older words were likely meant for someone else). */
    static final int MAX_WORDS_BEFORE = 8;

    /** True when the text contains the wake phrase. */
    static boolean contains(String heard) {
        return heard != null && WAKE.matcher(norm(heard)).find();
    }

    /** True when the text has something that sounds like the name (to confirm a soft wake score). */
    static boolean soundsLike(String heard) {
        if (heard == null) return false;
        String t = norm(heard);
        return WAKE.matcher(t).find() || SOUNDS_LIKE.matcher(t).find();
    }

    /**
     * The command in a sentence that contains the wake phrase, or null when there is no wake phrase.
     * Words after the (last) wake phrase win; when nothing follows it, the words just before it are used.
     * Returns "" when only the wake phrase was said.
     */
    static String command(String heard) {
        if (heard == null) return null;
        String t = norm(heard);
        Matcher m = WAKE.matcher(t);
        int start = -1, end = -1;
        while (m.find()) { start = m.start(); end = m.end(); }
        if (start < 0) return null;
        String after = tidy(t.substring(end));
        if (!after.isEmpty()) return after;
        // Text before the wake phrase may hold an earlier wake phrase too: drop everything up to it.
        String before = t.substring(0, start);
        Matcher again = WAKE.matcher(before);
        int cut = 0;
        while (again.find()) cut = again.end();
        before = tidy(before.substring(cut));
        if (before.isEmpty()) return "";
        String[] words = before.split(" ");
        if (words.length <= MAX_WORDS_BEFORE) return before;
        return String.join(" ", java.util.Arrays.copyOfRange(words, words.length - MAX_WORDS_BEFORE, words.length));
    }

    /** Lower case, punctuation as spaces (keeps apostrophes and dots inside numbers), single spaces. */
    private static String norm(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("(?<!\\d)\\.|\\.(?!\\d)", " ").replaceAll("[,!?;:\"]+", " ").replaceAll("\\s+", " ").trim();
    }

    /** Trims spaces and filler left around the removed wake phrase ("please", "and", "so"). */
    private static String tidy(String s) {
        String t = s.replaceAll("\\s+", " ").trim();
        t = t.replaceFirst("^(?:and|so|um|uh|then)\\s+", "");
        t = t.replaceFirst("\\s+(?:and|so|um|uh)$", "");
        return t.matches("(?:and|so|um|uh|then|please)") ? "" : t;
    }
}
