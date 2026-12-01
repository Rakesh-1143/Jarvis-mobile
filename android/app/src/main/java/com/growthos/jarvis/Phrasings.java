package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Everyday English said another way: "give Amma a call" → "call amma", "let Ravi know I reached" → a message,
 * "put some music on", "make it quieter", "what did I miss". Whole-sentence rules only; VoiceCommand uses the
 * result only when it is a command it knows. Plain Java (unit-tested).
 */
final class Phrasings {
    private Phrasings() { }

    private static final String[][] RULES = {
            {"^give\\s+(.+?)\\s+a\\s+(?:call|ring|buzz)$", "call $1"},
            {"^let\\s+(?!me\\b|us\\b)(.+?)\\s+know\\s+(?:that\\s+)?(.+)$", "send message to $1 saying $2"},
            {"^(?:go\\s+back\\s+to|play|go\\s+to)\\s+the\\s+(previous|last)\\s+(?:song|track|video)$", "previous song"},
            {"^(?:play|go\\s+to)\\s+the\\s+next\\s+track$|^next track$", "next song"},
            {"^(?:put|turn)\\s+(?:some\\s+|the\\s+)?(?:music|songs?)\\s+on$|^(?:put|turn)\\s+on\\s+(?:some\\s+|the\\s+)?(?:music|songs?)$", "play music"},
            {"^make\\s+(?:it|the\\s+(?:music|sound|volume|video|song))\\s+(?:louder|higher)$|^(?:a\\s+(?:bit|little)\\s+)?louder$", "louder"},
            {"^make\\s+(?:it|the\\s+(?:music|sound|volume|video|song))\\s+(?:quieter|softer|lower)$|^(?:a\\s+(?:bit|little)\\s+)?(?:quieter|softer)$", "quieter"},
            {"^(?:set\\s+)?(?:the\\s+)?brightness\\s+(?:to\\s+)?(max|maximum|full|highest)$", "max brightness"},
            {"^(?:set\\s+)?(?:the\\s+)?brightness\\s+(?:to\\s+)?(min|minimum|lowest)$", "min brightness"},
            {"^(?:the\\s+)?(?:torch|flashlight|flash light)(?:\\s+light)?$", "turn on the torch"},
            {"^tell me the (?:date|day)(?:\\s+today)?$|^which date is (?:it|today)$", "what's the date"},
            {"^what day is it today$|^which day is (?:it|today)$", "what day is it"},
            {"^(?:is it going to|will it|is it gonna)\\s+rain\\s+(?:tomorrow|today|later|tonight|this evening)$", "will it rain today"},
            {"^snooze (?:it|that|this)$", "snooze"},
            {"^where did i park(?:\\s+it)?$", "what did i tell you about parked"},
            {"^(?:turn|switch)\\s+off\\s+(?:the\\s+)?(?:silent|vibrate|vibration)(?:\\s+mode)?$|^(?:turn|switch)\\s+(?:the\\s+)?(?:sound|ringer)\\s+(?:back\\s+)?on$", "ringer normal"},
            {"^what did i miss$|^anything new$|^any (?:updates|news for me)$|^what's new$", "read my notifications"},
            {"^(?:take me to|go to|show me)\\s+(?:the\\s+)?settings$", "open settings"},
            {"^(?:what's|whats|what is)\\s+the\\s+time\\s+(?:in india|here)$", "what's the time"}};
    private static final Pattern[] PATTERNS = new Pattern[RULES.length];
    static { for (int i = 0; i < RULES.length; i++) PATTERNS[i] = Pattern.compile(RULES[i][0]); }

    /** The plain command for this sentence, or the sentence unchanged. */
    static String rewrite(String t) {
        for (int i = 0; i < RULES.length; i++) {
            Matcher m = PATTERNS[i].matcher(t);
            if (m.matches()) return m.replaceFirst(RULES[i][1]).trim();
        }
        return t;
    }
}
