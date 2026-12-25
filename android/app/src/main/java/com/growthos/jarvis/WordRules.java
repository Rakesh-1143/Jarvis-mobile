package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rules that say a sentence in words the parser already reads, shared by the Reword classes. Each rule is
 * {pattern, words}: the pattern must fit the whole sentence, and $1, $2 in the words stand for its parts. The first rule
 * that fits wins. Plain Java (unit-tested).
 */
final class WordRules {
    private final String[][] rules;
    private final Pattern[] patterns;

    WordRules(String[][] rules) { this.rules = rules; patterns = compile(rules); }

    static Pattern[] compile(String[][] rules) {
        Pattern[] p = new Pattern[rules.length];
        for (int i = 0; i < rules.length; i++) p[i] = Pattern.compile(rules[i][0]);
        return p;
    }

    /** The sentence in the first fitting rule's words, or null when no rule fits or the words stay the same. */
    String say(String t) {
        if (t == null || t.isEmpty()) return null;
        for (int i = 0; i < rules.length; i++) {
            Matcher m = patterns[i].matcher(t);
            if (!m.matches()) continue;
            String out = VoicePatterns.oneSpace(m.replaceFirst(rules[i][1])).trim();
            return out.equals(t) ? null : out;
        }
        return null;
    }

    /** The command for these words, or null when there is none. */
    static VoiceCommand known(String words) {
        if (words == null || words.isEmpty()) return null;
        VoiceCommand v = VoiceCommand.parse(words);
        return v.type == VoiceCommand.Type.UNKNOWN ? null : v;
    }
}
