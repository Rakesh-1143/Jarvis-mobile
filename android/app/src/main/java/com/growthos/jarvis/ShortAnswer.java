package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Ending the listen early after Jarvis's own yes/no question ("Send it, Boss?"): once a clear, short yes or no
 * ("yes", "haan", "bhej do", "vaddu") has been heard and nothing new has been heard for a short pause, the answer is
 * complete; there is no need to wait the normal end-of-command silence. Anything longer, unclear, or that sounds like
 * more is coming ("no wait", "wait", "ruko", "no call Ravi") keeps the normal wait, so corrections are not cut off.
 * Plain Java, unit-tested.
 */
final class ShortAnswer {
    private ShortAnswer() { }

    /** Fast listening: 80 ms chunks with no new words after a clear yes before the answer counts as complete (0.48 s). */
    static final int YES_STABLE_CHUNKS = 6;
    /** After a clear no a little longer (0.64 s): "no ... call Ravi instead" should still be heard whole. */
    static final int NO_STABLE_CHUNKS = 8;
    /** Phone recognizer: unchanged partial words for this long after a clear yes/no end the listen. */
    static final long PARTIAL_STABLE_MS = 600;
    /** Most words an answer that may end early has ("yes send it", "haan bhej do"). */
    static final int MAX_WORDS = 3;

    /** Words that mean the owner is about to say more: never end on them. */
    private static final Pattern MORE_COMING = Pattern.compile(
            "\\b(?:wait|hold|ruko|ruk|ruko zara|aagu|aagandi|apu|apandi|but|lekin|par|instead|actually|change|call|message|to)\\b");

    /** True when the heard words are a complete short yes or no that may end the listen after a short pause. */
    static boolean complete(String heard) {
        if (heard == null) return false;
        String t = clean(heard);
        if (t.isEmpty() || t.split(" ").length > MAX_WORDS || MORE_COMING.matcher(t).find()) return false;
        return AnswerYesNo.read(t) != AnswerYesNo.Answer.UNCLEAR;
    }

    /** Chunks of unchanged words needed before ending early on these words, or -1 when they must not end early. */
    static int stableChunksNeeded(String heard) {
        if (!complete(heard)) return -1;
        return AnswerYesNo.read(clean(heard)) == AnswerYesNo.Answer.NO ? NO_STABLE_CHUNKS : YES_STABLE_CHUNKS;
    }

    /** Lower case, punctuation (the Hindi full stop too) turned to spaces: the same words for both checks. */
    static String clean(String heard) {
        return heard == null ? "" : heard.toLowerCase(Locale.ROOT).replaceAll("[.!?,\u0964]+", " ").replaceAll("\\s+", " ").trim();
    }

    /**
     * Fast listening's decision: shortExpected = Jarvis just asked a yes/no question; stableChunks = 80 ms chunks in
     * which the words have not changed.
     */
    static boolean endEarly(boolean shortExpected, String heard, int stableChunks) {
        if (!shortExpected) return false;
        int need = stableChunksNeeded(heard);
        return need > 0 && stableChunks >= need;
    }
}
