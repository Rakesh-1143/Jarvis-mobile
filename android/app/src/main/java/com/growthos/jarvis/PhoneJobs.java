package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Words for the phone jobs that were still missing: ordinary SMS texts, saving a contact, and recording a video.
 * Plain Java (unit-tested). parse() returns {type, target, message} like {@link Everyday#parse}, or null.
 *
 *  "send an sms to Ravi saying I'm late"      → SMS     [Ravi]  [I'm late]
 *  "text Amma on sms that I reached"          → SMS     [Amma]  [I reached]
 *  "save 98480 12345 as Kiran plumber"        → CONTACT_ADD [Kiran plumber] [9848012345]
 *  "record a video" / "record a selfie video" → VIDEO   [back] / [selfie];  "stop recording the video" → VIDEO [stop]
 */
final class PhoneJobs {
    private PhoneJobs() { }

    private static final String SAYING = "(?:\\s+(?:saying|that says|that|telling (?:him|her|them))\\s+(.+))?";
    private static final String BY_SMS = "(?:on|by|via|through|in|as an?|as)\\s+(?:sms|text message|messages|the messages app|normal message|sim)";
    private static final Pattern[] SMS = {
            Pattern.compile("^(?:send|write)\\s+(?:an?\\s+)?(?:sms|text message|normal message|sim message|sms message)\\s+to\\s+(.+?)" + SAYING + "$"),
            Pattern.compile("^sms\\s+(?:to\\s+)?(.+?)" + SAYING + "$"),
            Pattern.compile("^(?:send|text|message|tell)\\s+(.+?)\\s+(?:saying|that says|that)\\s+(.+?)\\s+" + BY_SMS + "$"),
            Pattern.compile("^(?:send|text|message|tell)\\s+(.+?)\\s+" + BY_SMS + SAYING + "$"),
    };

    private static final String NUMBER = "(\\+?\\d[\\d\\s-]{6,}\\d)";
    private static final Pattern[] CONTACT = {
            Pattern.compile("^(?:save|add|store)\\s+" + NUMBER + "\\s+as\\s+(?:a\\s+)?(?:new\\s+)?(?:contact\\s+)?(?:named\\s+|called\\s+)?(.+)$"),
            Pattern.compile("^(?:save|add|create|make)\\s+(?:a\\s+)?(?:new\\s+)?contact\\s+(?:for\\s+|named\\s+|called\\s+)?(.+?)\\s+(?:with\\s+)?(?:(?:the\\s+)?(?:number|phone|mobile)\\s+)?(?:is\\s+)?" + NUMBER + "$"),
            Pattern.compile("^(?:save|add|store)\\s+(.+?)(?:'s|s)?\\s+(?:number|phone number|mobile number)\\s+(?:as\\s+|is\\s+)?" + NUMBER + "$"),
            Pattern.compile("^(?:save|add)\\s+(.+?)\\s+to\\s+(?:my\\s+)?contacts$"),
            Pattern.compile("^(?:save|add|create)\\s+(?:a\\s+)?(?:new\\s+)?contact(?:\\s+(?:for|named|called)\\s+(.+))?$"),
    };

    private static final Pattern VIDEO = Pattern.compile("^(?:record|take|shoot|capture|make|start recording|start)\\s+(?:a\\s+|my\\s+)?(?:new\\s+)?(selfie\\s+|front\\s+)?(?:video|vid|video recording)(?:\\s+of\\s+(me|myself))?$"
            + "|^open\\s+(?:the\\s+)?video\\s+(?:camera|mode|recorder)$");
    private static final Pattern VIDEO_STOP = Pattern.compile("^(?:stop|end|finish)\\s+(?:the\\s+)?(?:video recording|recording the video|recording video|recording|filming)$");
    private static final Pattern PERSON = Pattern.compile("^(?:my\\s+|the\\s+)?(.+?)(?:\\s+(?:now|please))?$");

    static String[] parse(String t) {
        for (Pattern p : SMS) {
            Matcher m = p.matcher(t);
            if (m.matches()) {
                String who = person(m.group(1));
                if (who.isEmpty() || who.split(" ").length > 4) continue;
                return new String[]{"SMS", who, m.group(2) == null ? "" : m.group(2).trim()};
            }
        }
        for (int i = 0; i < CONTACT.length; i++) {
            Matcher m = CONTACT[i].matcher(t);
            if (!m.matches()) continue;
            String name, number;
            if (i == 0) { number = m.group(1); name = m.group(2); }
            else if (i == 1 || i == 2) { name = m.group(1); number = m.group(2); }
            else { name = m.group(1) == null ? "" : m.group(1); number = ""; }
            name = person(name);
            if (name.matches("(?:this|that|the)(?:\\s+(?:number|contact|one))?")) return null; // "save this number": the one on screen
            return new String[]{"CONTACT_ADD", name, digits(number)};
        }
        Matcher m = VIDEO.matcher(t);
        if (m.matches()) return new String[]{"VIDEO", m.group(1) != null || m.group(2) != null ? "selfie" : "back", ""};
        if (VIDEO_STOP.matcher(t).matches()) return new String[]{"VIDEO", "stop", ""};
        return null;
    }

    static String person(String raw) {
        if (raw == null) return "";
        Matcher m = PERSON.matcher(raw.trim());
        return m.matches() ? m.group(1).trim() : raw.trim();
    }

    /** "+91 98480-12345" → "+919848012345". */
    static String digits(String number) {
        return number == null ? "" : number.replaceAll("[^+\\d]", "");
    }

    /** A spoken phone number rather than a name ("98480 12345", "+91 9848012345"). */
    static boolean isNumber(String who) {
        return who != null && who.matches("\\+?\\d[\\d\\s-]{4,}\\d");
    }

    /** The first letter in capitals: "i'm late" → "I'm late". */
    static String sentence(String text) {
        if (text == null || text.isEmpty()) return "";
        return text.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + text.substring(1);
    }
}
