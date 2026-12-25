package com.growthos.jarvis;

import java.util.regex.Pattern;

/**
 * Ending the listen early after a clear, closed command: "turn on the torch", "go home", "next song", "lock the phone".
 * These never take more words, so once they have been heard and nothing new has come for a short pause, waiting the
 * full end-of-command silence (1.5 s on the phone's recognizer, 0.8 s with fast listening) only makes Jarvis slower.
 *
 * Only whole sentences from a closed list end early; anything that can go on ("volume up to 50", "play music by
 * Arijit", "what time is it in London", "call ...") keeps the normal wait, and any new word cancels the early end.
 * Plain Java, unit-tested.
 */
final class ClearCommand {
    private ClearCommand() { }

    /**
     * Phone recognizer: unchanged partial words for this long after a clear command end the listen (less than 1.5 s).
     * Partial words lag the voice by a few hundred ms, so 0.9 s leaves room for a short breath before "... and wifi" or
     * "... for 5 minutes" (0.7 s cut such sentences off).
     */
    static final long PARTIAL_STABLE_MS = 900;
    /**
     * Fast listening: 80 ms chunks with no new words after a clear command (0.72 s instead of 0.8 s of silence). Not
     * shorter: "turn on the torch ... and wifi", "lock the phone ... in 10 minutes" often have a short pause in them.
     */
    static final int STABLE_CHUNKS = 9;
    /** Most words a clear command has. */
    static final int MAX_WORDS = 5;

    private static final String SWITCH = "(?:wi-?fi|bluetooth|mobile\\s+data|hotspot|(?:airplane|aeroplane|flight)\\s+mode|location|gps|dark\\s+mode|battery\\s+saver)";
    private static final String DO = "(?:karo|kardo|kar\\s+do|kar\\s+dijiye|cheyyi|cheyi|chey|cheyyandi|cheyandi)";
    /** "Hey Jarvis" said in the same breath, before the command. */
    private static final Pattern NAME_FIRST = Pattern.compile("^(?:(?:hey|hi|ok|okay)\\s+)?jarvis\\s+");

    private static final Pattern CLOSED = Pattern.compile("^(?:"
            + "(?:please\\s+)?(?:turn|switch)\\s+(?:on|off)\\s+(?:the\\s+)?(?:torch|flashlight|flash light)"
            + "|(?:torch|flashlight)\\s+(?:on|off)"
            + "|(?:please\\s+)?go\\s+(?:to\\s+)?home"
            + "|(?:play\\s+)?(?:the\\s+)?(?:next|previous)\\s+(?:song|track)(?:\\s+please)?"
            + "|(?:pause|stop|resume)\\s+(?:the\\s+)?(?:music|song)"
            + "|lock\\s+(?:the\\s+|my\\s+)?(?:phone|screen)"
            + "|take\\s+a\\s+screenshot"
            // A switch and its state. Not "do not disturb", which often gets a length ("... for an hour").
            + "|(?:please\\s+)?(?:turn|switch)\\s+(?:on|off)\\s+(?:the\\s+|my\\s+)?" + SWITCH
            + "|" + SWITCH + "\\s+(?:on|off)"
            // Hindi and Telugu put the doing word last, so after it the sentence is over: "wifi band karo", "torch on cheyyi".
            + "|(?:" + SWITCH + "|torch|flashlight|light)\\s+(?:on|off|band|bandh|chalu|chaalu)\\s+" + DO
            + "|(?:volume|awaaz|awaz|sound)\\s+(?:full|max|kam|zyada|thoda\\s+kam|thoda\\s+zyada)\\s+" + DO
            + "|(?:volume|awaaz|awaz|sound)\\s+(?:badhao|badha\\s+do|ghatao|ghata\\s+do|penchu|penchandi|tagginchu|tagginchandi)"
            + "|(?:gaana|gana|music|song)\\s+(?:band|pause|stop)\\s+" + DO
            + "|(?:phone|screen)\\s+lock\\s+" + DO
            + "|call\\s+(?:cut|end)\\s+" + DO
            + "|(?:cut|end|hang\\s+up|disconnect)\\s+(?:the\\s+|this\\s+)?call|hang\\s+up"
            + "|battery\\s+(?:kitna|kitni|entha|enta)\\s+(?:hai|undi|bachi\\s+hai)"
            + "|time\\s+(?:kya|kitna)\\s+(?:hua|ho\\s+gaya|hua\\s+hai)|time\\s+(?:entha|enta)(?:\\s+(?:ayindi|aindi))?"
            + ")$");

    /** True when the heard words are a whole closed command that may end the listen after a short pause. */
    static boolean complete(String heard) {
        if (heard == null) return false;
        String t = NAME_FIRST.matcher(ShortAnswer.clean(heard)).replaceFirst("");
        if (t.isEmpty() || t.split(" ").length > MAX_WORDS) return false;
        return CLOSED.matcher(t).matches();
    }

    /** Fast listening's decision: stableChunks = 80 ms chunks in which the words have not changed. */
    static boolean endEarly(String heard, int stableChunks) {
        return stableChunks >= STABLE_CHUNKS && complete(heard);
    }
}
