package com.growthos.jarvis;

import java.util.Locale;

/**
 * Freedive's "don't guess between equals": when two buttons fit the spoken words equally well, Jarvis asks which one
 * (first or second, top or bottom) instead of tapping either.
 */
final class TwoMatches {
    private TwoMatches() { }

    /** The question for two equally good matches, first being higher on screen. */
    static String question(String label) {
        return "Boss, I see two " + (label == null || label.isEmpty() ? "matches" : "\"" + label + "\"") + ". The first one or the second one?";
    }

    /** 0 for the first (upper) one, 1 for the second (lower), -1 when the answer picks neither. */
    static int choice(String answer) {
        String a = answer == null ? "" : answer.toLowerCase(Locale.ROOT).trim();
        if (a.matches(".*\\b(first|1st|one|top|upper|above|pehla|pehle wala|upar wala)\\b.*") && !a.matches(".*\\bsecond\\b.*")) return 0;
        if (a.matches(".*\\b(second|2nd|two|bottom|lower|below|dusra|doosra|niche wala|neeche wala)\\b.*")) return 1;
        return -1;
    }
}
