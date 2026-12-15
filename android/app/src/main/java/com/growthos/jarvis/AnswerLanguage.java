package com.growthos.jarvis;

import android.content.Context;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Speak in Hindi", "Telugu lo matladu", "English mein bolo": the language the AI's answers use, kept as one small
 * setting. Jarvis's own short replies stay as they are; only the AI's answers follow the choice.
 */
final class AnswerLanguage {
    private AnswerLanguage() { }

    static final String KEY = "answer_lang";

    private static final Pattern ASK = Pattern.compile("^(?:please\\s+)?(?:speak|talk|answer|reply to me|talk to me|speak to me)\\s+(?:to me\\s+)?(?:only\\s+)?in\\s+(hindi|telugu|english)(?:\\s+(?:from now on|please|now))?$"
            + "|^(?:from now on\\s+)?(?:answer|speak|talk)\\s+in\\s+(hindi|telugu|english)$|^(?:back to|switch to|change (?:the )?language to)\\s+(hindi|telugu|english)$"
            + "|^(?:mujhse\\s+|mere se\\s+)?(hindi|telugu|english|angrezi)\\s+(?:mein|me|main)\\s+(?:bolo|baat karo|jawab do|bolna|baat kiya karo)$"
            + "|^(?:naatho\\s+)?(hindi|telugu|english)\\s+lo\\s+(?:matladu|matladandi|cheppu|maatlaadu)$");

    /** {"INFO", "moto14:lang", "hi" | "te" | "en"}, or null. */
    static String[] parse(String t) {
        if (t.length() > 60 || !(t.contains("hindi") || t.contains("telugu") || t.contains("english") || t.contains("angrezi"))) return null;
        Matcher m = ASK.matcher(t);
        if (!m.matches()) return null;
        String w = null;
        for (int i = 1; i <= m.groupCount() && w == null; i++) w = m.group(i);
        return new String[]{"INFO", "moto14:lang", w.startsWith("h") ? "hi" : w.startsWith("t") ? "te" : "en"};
    }

    static String set(Context c, String code) {
        WakeWordService.prefs(c).edit().putString(KEY, code.equals("en") ? "" : code).apply();
        switch (code) {
            case "hi": return "Theek hai Boss, ab main Hindi mein jawab dunga.";
            case "te": return "Sare Boss, ippati nundi Telugu lo cheptanu.";
            default: return "Okay Boss, I'll answer in English.";
        }
    }

    /** A line for the AI's request, or "" when the user hasn't chosen a language. */
    static String note(Context c) {
        String code = WakeWordService.prefs(c).getString(KEY, "");
        return noteFor(code);
    }

    static String noteFor(String code) {
        if ("hi".equals(code)) return "The user asked you to answer in Hindi, written in Latin letters (Hinglish), whatever language they speak in.";
        if ("te".equals(code)) return "The user asked you to answer in Telugu, written in Latin letters, whatever language they speak in.";
        return "";
    }
}
