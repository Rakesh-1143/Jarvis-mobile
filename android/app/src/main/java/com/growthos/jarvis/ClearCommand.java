package com.growthos.jarvis;

import java.util.regex.Pattern;

/**
 * Ending the listen early after a clear, closed command: "turn on the torch", "go home", "next song", "lock the phone".
 * These never take more words, so once they have been heard and nothing new has come for a short pause, waiting the
 * full end-of-command silence (1.5 s on the phone's recognizer, 0.8 s with fast listening) only makes Jarvis slower.
 *
 * Only whole sentences from a short closed list end early; anything that can go on ("volume up to 50", "play music by
 * Arijit", "what time is it in London", "call ...") keeps the normal wait, and any new word cancels the early end.
 * Plain Java, unit-tested.
 */
final class ClearCommand {
    private ClearCommand() { }

    /** Phone recognizer: unchanged partial words for this long after a clear command end the listen (less than 1.5 s). */
    static final long PARTIAL_STABLE_MS = 700;
    /** Fast listening: 80 ms chunks with no new words after a clear command (0.48 s instead of 0.8 s of silence). */
    static final int STABLE_CHUNKS = 6;
    /** Most words a clear command has. */
    static final int MAX_WORDS = 5;

    private static final Pattern CLOSED = Pattern.compile("^(?:"
            + "(?:please\\s+)?(?:turn|switch)\\s+(?:on|off)\\s+(?:the\\s+)?(?:torch|flashlight|flash light)"
            + "|(?:torch|flashlight)\\s+(?:on|off)"
            + "|(?:please\\s+)?go\\s+(?:to\\s+)?home"
            + "|(?:play\\s+)?(?:the\\s+)?(?:next|previous)\\s+(?:song|track)"
            + "|(?:pause|stop|resume)\\s+(?:the\\s+)?(?:music|song)"
            + "|lock\\s+(?:the\\s+|my\\s+)?(?:phone|screen)"
            + "|take\\s+a\\s+screenshot"
            + ")$");

    /** True when the heard words are a whole closed command that may end the listen after a short pause. */
    static boolean complete(String heard) {
        if (heard == null) return false;
        String t = ShortAnswer.clean(heard);
        if (t.isEmpty() || t.split(" ").length > MAX_WORDS) return false;
        return CLOSED.matcher(t).matches();
    }

    /** Fast listening's decision: stableChunks = 80 ms chunks in which the words have not changed. */
    static boolean endEarly(String heard, int stableChunks) {
        return stableChunks >= STABLE_CHUNKS && complete(heard);
    }
}
