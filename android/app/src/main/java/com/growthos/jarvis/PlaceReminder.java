package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Remind me to call Ravi when I reach home": Jarvis doesn't use your location, so it says so plainly and offers a
 * time instead, rather than letting the AI promise something that never fires.
 */
final class PlaceReminder {
    private PlaceReminder() { }

    private static final String ARRIVE = "when\\s+(?:i\\s+)?(?:reach|get\\s+(?:to|back\\s+to|home)|arrive\\s+(?:at|in|home)|come\\s+home|leave|am\\s+(?:at|near|home)|'m\\s+(?:at|home))(?:\\s+(?:the\\s+|my\\s+)?([a-z]{2,20}(?:\\s+[a-z]{2,20})?))?";
    private static final Pattern ASK = Pattern.compile("^remind\\s+me\\s+(?:to\\s+)?(.+?)\\s+" + ARRIVE + "$|^remind\\s+me\\s+" + ARRIVE + "\\s+to\\s+(.+)$"
            + "|^(?:send\\s+(?:a\\s+)?(?:message|msg|text)\\s+to|message|text)\\s+(.+?)\\s+" + ARRIVE + "$");

    /** {"INFO", "moto14:place", task}, or null. Plain Java (unit-tested). */
    static String[] parse(String t) {
        if (t == null || t.length() > 100 || !t.contains("when")) return null;
        Matcher m = ASK.matcher(t);
        if (!m.matches()) return null;
        String task = m.group(1) != null ? m.group(1) : m.group(4) != null ? m.group(4) : "message " + m.group(5);
        return new String[]{"INFO", "moto14:place", task.trim()};
    }

    /** Plain Java (unit-tested). */
    static String words(String task) {
        return "Boss, I can't tell when you get somewhere, because I don't use your location. Say a time instead, like: remind me at 7 PM to " + task + ".";
    }
}
