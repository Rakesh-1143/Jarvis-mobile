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
    /** Sentences whose last words are a message's own: "… saying i'm coming now", "reply to ravi saying thanks", "tell ravi thank you". */
    private static final Pattern KEEP_ENDING = Pattern.compile("\\bsaying\\s+\\S|^(?:send|tell|text|message|whatsapp|reply|sms)\\b.*\\b(?:thanks|thank you)$"
            + "|^(?:tell|text|whatsapp|message|sms|send(?:\\s+an?)?(?:\\s+(?:message|text|whatsapp))?(?:\\s+to)?)\\s+[a-z]+(?:\\s+[a-z]+)?\\s+(?:i|i'm|im|i'll|ill|i am|i will|we|we're|we'll|call me|reached|on my way|coming|running)\\s+\\S");
    private static final Pattern WAKE_ENDING = Pattern.compile("(?:\\s+(?:jarvis|kalki))+$");

    /** "louder please" → "louder", unless the ending is a message's own words (then only a trailing "jarvis" goes). */
    static String withoutEmptyEnding(String t, Pattern thanks) {
        String trimmed = EMPTY_ENDING.matcher(t).replaceFirst("");
        if (trimmed.isEmpty() || trimmed.equals(t) || thanks.matcher(t).matches()) return t;
        if (!KEEP_ENDING.matcher(t).find()) return trimmed;
        String light = WAKE_ENDING.matcher(t).replaceFirst("");
        return light.isEmpty() ? t : light;
    }

    /**
     * Just before a "boss" that is the person meant, not a word to Jarvis: "call boss", "call my boss", "message the boss",
     * "call me boss". Used as a look-behind, so "call papa boss" still drops its "boss".
     */
    static final String BOSS_NAMED = "(?:(?<=^call me)|(?<=\\b(?:call|ring|dial|phone|message|msg|text|tell|whatsapp|sms|email|mail|ping|to|my|the|our)))";
    static final Pattern EMPTY_ENDING = Pattern.compile("(?!" + BOSS_NAMED + " boss\\b)(?:\\s+(?:please|pls|plz|boss|jarvis|kalki|right now|now|for me|thanks|thank you))+$");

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
