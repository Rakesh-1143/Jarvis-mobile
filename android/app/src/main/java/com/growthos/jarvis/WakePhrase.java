package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds "Hey Jarvis" in what the speech engine heard and removes it, so the wake phrase can be said inside a
 * sentence: "open YouTube hey Jarvis", "hey Jarvis open YouTube", "can you, Jarvis, set a timer".
 *
 * A greeting plus the name ("hey Jarvis", "ok Kalki") counts anywhere. The name alone counts only where people
 * use it to address Jarvis: at the start, at the end (Jarvis only, since "play Kalki" is a film), or set off by
 * commas. So "message Ravi Jarvis is ready" and "play Kalki trailer" are left as they are.
 *
 * The rest of the sentence is returned exactly as heard (case, commas and punctuation kept), because routines are
 * split on commas and dictated messages should keep their capitals.
 *
 * The on-phone speech engine often writes the name a little differently ("jervis", "jarvas", "jarbis"), so a few close
 * spellings count too. Pure Java, so it is covered by unit tests.
 */
final class WakePhrase {
    private WakePhrase() { }

    /** The name as the speech engines write it. */
    private static final String NAME = "(jarvis|jarviss|jarvas|jervis|jarves|jarvi|javis|jarvish|jarwis|jaarvis|jarvees|jarvice|jarbis|jarviz|jarvez|jaravis|kalki)";
    /** Optional greeting before the name. */
    private static final String GREETING = "(?:(hey|hi|hay|hai|he|ok|okay|a|hello|yo)[\\s,]+)?";
    private static final Pattern WAKE = Pattern.compile("(?<![\\p{L}'])" + GREETING + NAME + "(?![\\p{L}])",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    /**
     * Looser match used only to confirm a soft wake-model score (the model has already heard something like
     * "Jarvis"): also the mishearings that would be too risky to strip from a real command.
     */
    private static final Pattern SOUNDS_LIKE = Pattern.compile("(?<![\\p{L}])(?:" + NAME.substring(1, NAME.length() - 1) + "|travis|charvis|garvis|jar vis|jarvis's)(?![\\p{L}])");
    /** Punctuation, spaces and filler words that may sit between the wake phrase and the start or end. */
    private static final Pattern EDGE_FILLER = Pattern.compile("(?:[\\s\\p{Punct}]|\\b(?:and|so|um|uh|then|please)\\b)*",
            Pattern.CASE_INSENSITIVE);
    /** Words before the wake phrase are only kept up to this many (older words were likely meant for someone else). */
    static final int MAX_WORDS_BEFORE = 8;

    /** True when the text contains the wake phrase. */
    static boolean contains(String heard) {
        return heard != null && lastWake(heard, heard.length()) != null;
    }

    /** True when the text has something that sounds like the name (to confirm a soft wake score). */
    static boolean soundsLike(String heard) {
        if (heard == null) return false;
        String t = norm(heard);
        return contains(heard) || SOUNDS_LIKE.matcher(t).find();
    }

    /**
     * The command in a sentence that contains the wake phrase, or null when there is no wake phrase.
     * Words after the (last) wake phrase win; when nothing follows it, the words just before it are used.
     * Returns "" when only the wake phrase was said.
     */
    static String command(String heard) {
        if (heard == null) return null;
        int[] wake = lastWake(heard, heard.length());
        if (wake == null) return null;
        // A message or note being dictated may itself contain the name ("send a message to mom saying hi Jarvis says
        // hi"): when the words after the first wake phrase start one, they win over any later wake phrase.
        int[] first = firstWake(heard);
        String afterFirst = tidy(heard.substring(first[1]));
        if (first[0] != wake[0] && dictatedBefore(heard, first[1], wake[0])) return afterFirst;
        String after = tidy(heard.substring(wake[1]));
        // "jarvis jarvis open camera": a repeated name right after the wake phrase is part of it.
        Matcher again = WAKE.matcher(after);
        while (again.lookingAt()) { after = tidy(after.substring(again.end())); again = WAKE.matcher(after); }
        if (!after.isEmpty()) return after;
        // Text before the wake phrase may hold an earlier wake phrase too: drop everything up to it.
        int[] earlier = lastWake(heard, wake[0]);
        String before = tidy(heard.substring(earlier == null ? 0 : earlier[1], wake[0]));
        if (before.isEmpty()) return "";
        String[] words = before.split("\\s+");
        if (words.length <= MAX_WORDS_BEFORE) return before;
        return String.join(" ", java.util.Arrays.copyOfRange(words, words.length - MAX_WORDS_BEFORE, words.length));
    }

    /**
     * A misheard name with a greeting ("hey travis") at the very start, accepted only right after a soft wake-model
     * score. Without the greeting ("Travis Scott new song") it is left alone: that is how people talk about others.
     */
    private static final Pattern LOOSE_START = Pattern.compile("^[\\s,.]*(?:hey|hi|hay|hai|ok|okay|hello|yo)[\\s,]+(?:travis|charvis|garvis|jar vis|jarvis's)(?![\\p{L}])",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /**
     * Like {@link #command}, for the first sentence after a wake that the speech engine only half-confirmed: a misheard
     * name at the start ("hey travis open camera") is removed too, so the command still runs.
     */
    static String afterSoftWake(String heard) {
        String cmd = command(heard);
        if (cmd != null || heard == null) return cmd;
        Matcher m = LOOSE_START.matcher(heard);
        return m.find() ? tidy(heard.substring(m.end())) : null;
    }

    /** A message or note command that has reached its body ("send a message to mom saying ..."). */
    private static final Pattern DICTATION = Pattern.compile(
            "(?:send|message|text|reply to|whatsapp|email|mail|take a note|note|remind me)\\b.*\\b(?:saying|that says|that|to say|:)\\s",
            Pattern.CASE_INSENSITIVE);

    /** True when the words from the first wake phrase up to a later one already start a message body ("... saying"). */
    private static boolean dictatedBefore(String heard, int from, int laterWake) {
        return DICTATION.matcher(tidy(heard.substring(from, laterWake)) + " ").lookingAt();
    }

    /** {start, end} of the last wake phrase that ends at or before limit, or null. */
    private static int[] lastWake(String s, int limit) { return findWake(s, limit, false); }

    /** {start, end} of the first wake phrase, or null. */
    private static int[] firstWake(String s) { return findWake(s, s.length(), true); }

    private static int[] findWake(String s, int limit, boolean first) {
        Matcher m = WAKE.matcher(s).region(0, limit);
        m.useTransparentBounds(true);
        int[] found = null;
        while (m.find()) {
            // "a" and "he" are only a greeting at the start ("a jarvas flip a coin", not "play a jarvis song").
            boolean weak = m.group(1) != null && m.group(1).matches("(?i)a|he");
            boolean greeted = m.group(1) != null && !weak;
            boolean atStart = onlyFiller(s.substring(0, m.start()));
            boolean atEnd = onlyFiller(s.substring(m.end()));
            boolean kalki = "kalki".equalsIgnoreCase(m.group(2));
            boolean setOff = s.substring(0, m.start()).trim().endsWith(",") && s.substring(m.end()).matches("\\s*[,.!?].*");
            if (greeted || atStart || atEnd && !kalki || setOff) {
                found = new int[]{m.start(), m.end()};
                if (first) return found;
            }
        }
        return found;
    }

    private static boolean onlyFiller(String s) {
        return EDGE_FILLER.matcher(s).matches();
    }

    /** Lower case, punctuation as spaces (keeps apostrophes and dots inside numbers), single spaces. */
    private static String norm(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("(?<!\\d)\\.|\\.(?!\\d)", " ").replaceAll("[,!?;:\"]+", " ").replaceAll("\\s+", " ").trim();
    }

    /** Trims spaces, punctuation and filler left around the removed wake phrase ("please", "and", "so"). */
    private static String tidy(String s) {
        String t = s.replaceAll("\\s+", " ").trim();
        t = t.replaceFirst("^[\\s,.;:!?-]+", "").replaceFirst("[\\s,;:-]+$", "");
        t = t.replaceFirst("(?i)^(?:and|so|um|uh|then)\\b[\\s,]*", "");
        t = t.replaceFirst("(?i)[\\s,]+(?:and|so|um|uh)$", "");
        t = t.replaceFirst("[\\s,;:-]+$", "").trim();
        return t.matches("(?i)(?:and|so|um|uh|then|please)?[.!?]*") ? "" : t;
    }
}
