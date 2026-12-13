package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Patterns {@link VoiceCommand} used to build with String.replaceAll/replaceFirst on every spoken sentence
 * (each call compiled the regex again). Compiled once here; results are exactly the same. Plain Java (unit-tested).
 */
final class VoicePatterns {
    private VoicePatterns() { }

    static final Pattern PUNCT = Pattern.compile("[.!?,]+");
    static final Pattern PUNCT_KEEP_COMMAS = Pattern.compile("[.!?]+");
    static final Pattern SPACES = Pattern.compile("\\s+");
    /** "hey jarvis ", "kalki " at the start. */
    static final Pattern WAKE_START = Pattern.compile("^(?:hey\\s+)?(?:jarvis|kalki)\\s+");
    /** The same, allowing a comma: "jarvis, turn on the torch". */
    static final Pattern WAKE_START_COMMA = Pattern.compile("^(?:hey\\s+)?(?:jarvis|kalki)\\s*,?\\s+");
    /** Endings that add nothing: "louder please", "call nanna for me". "call me boss (please)" keeps its "boss" (the name asked for). */
    static final Pattern EMPTY_ENDING = Pattern.compile("(?!(?<=^call me) boss\\b)(?:\\s+(?:please|pls|plz|boss|jarvis|kalki|right now|now|for me|thanks|thank you))+$");

    /** Lower case, . ! ? and commas become spaces, runs of spaces become one, trimmed (same as the old replaceAll chain). */
    static String plain(String s) {
        return SPACES.matcher(PUNCT.matcher(s.toLowerCase(Locale.ROOT)).replaceAll(" ")).replaceAll(" ").trim();
    }

    /** Like {@link #plain} but commas stay ("lights out, torch off" routines). */
    static String plainWithCommas(String s) {
        return SPACES.matcher(PUNCT_KEEP_COMMAS.matcher(s.toLowerCase(Locale.ROOT)).replaceAll(" ")).replaceAll(" ").trim();
    }

    /** Runs of white space become one space (same as replaceAll("\\s+", " ")). */
    static String oneSpace(String s) {
        return SPACES.matcher(s).replaceAll(" ");
    }

    /** Takes {@code start} off the front again and again until it no longer matches (the polite-start loop). */
    static String stripRepeated(String t, Pattern start) {
        String before;
        do { before = t; t = start.matcher(t).replaceFirst(""); } while (!t.equals(before));
        return t;
    }
}
