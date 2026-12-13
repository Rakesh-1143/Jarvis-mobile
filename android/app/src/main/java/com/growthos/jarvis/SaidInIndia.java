package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hindi reminders said in the order people really speak them: "yaad dilana kal 10 baje meeting hai",
 * "mujhe 5 baje yaad dilana doodh lana hai". {@link Hinglish} reads them when the task comes before "yaad dilana"
 * ("kal 10 baje meeting ki yaad dilana"), so the words are put in that order and handed to it. Plain Java (unit-tested).
 */
final class SaidInIndia {
    private SaidInIndia() { }

    private static final String REMIND = "(?:yaad dilana|yaad dila dena|yaad dilao|yaad dila do|yaad karana|yaad karwana|yaad kara dena)";
    private static final Pattern HAS_REMIND = Pattern.compile("\\b" + REMIND + "\\b");
    /** Cancelling, refusing or asking about a reminder ("5 baje wala yaad dilana band karo", "… mat"): never a new one. */
    private static final Pattern NOT_NEW = Pattern.compile("\\b(?:band|cancel|hatao|hata do|delete|mat|nahi|nahin|rehne do|bola|boli|kaha|kya|wala|wali|wale|kab|off|stop)\\b");
    /** One clock time with its day and part of day: "kal subah 6 baje", "5 baje shaam", "aaj 9:30 pm". */
    private static final Pattern TIME = Pattern.compile("\\b(?:(?:kal|aaj|parso)\\s+)?(?:(?:subah|savere|shaam|sham|raat|dopahar)\\s+(?:ko\\s+|ke\\s+)?)?"
            + "\\d{1,2}(?:[:.]\\d{2})?\\s*(?:baje|bajey|am|pm)(?:\\s+(?:subah|savere|shaam|sham|raat|dopahar)(?:\\s+(?:ko|ke))?)?\\b");

    /** The reminder in an order {@link Hinglish} reads, already in English ("remind me tomorrow at 10 to meeting"), or the sentence unchanged. */
    static String reminder(String t) {
        if (t == null || !HAS_REMIND.matcher(t).find() || NOT_NEW.matcher(t).find()) return t;
        Matcher m = TIME.matcher(t);
        if (!m.find()) return t;
        String time = m.group().trim();
        if (m.find()) return t; // two times: leave it to the brain
        String rest = (t.substring(0, t.indexOf(time)) + " " + t.substring(t.indexOf(time) + time.length()))
                .replaceAll("\\b" + REMIND + "\\b", " ")
                .replaceAll("\\b(?:mujhe|muje)\\b", " ").replaceAll("\\s+", " ").trim()
                .replaceFirst("^(?:ki|ke|ka|ko)\\s+", "")
                .replaceFirst("\\s+(?:hai|he|h|hain)$", "")
                .replaceFirst("\\s+(?:ki|ke|ka)$", "").trim();
        if (rest.isEmpty() || rest.split(" ").length > 8) return t;
        String en = Hinglish.english(time + " " + rest + " ki yaad dilana");
        return en.startsWith("remind me ") ? en : t;
    }
}
