package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "send ravi a heart emoji", "ravi ko thumbs up emoji bhejo", "ravi ki heart emoji pampu": the emoji itself goes in the
 * WhatsApp message, never the word "emoji". An emoji with no name ("send ravi an emoji") is not guessed: it stays a
 * question for the AI. Pure Java, a small fixed table.
 */
final class EmojiSend {
    private EmojiSend() { }

    private static final String WHO = "([a-z]+(?:\\s+[a-z]+)?)";
    private static final Pattern TO = Pattern.compile("^(?:send|share|text|whatsapp)\\s+(?:a|an|the|one|ek)?\\s*((?:[a-z]+\\s+){0,2}?)emojis?\\s+to\\s+" + WHO + "(?:\\s+on\\s+whatsapp)?$");
    private static final Pattern WHO_FIRST = Pattern.compile("^(?:send|share|text|whatsapp)\\s+" + WHO + "\\s+(?:a|an|the|one)\\s+((?:[a-z]+\\s+){0,2}?)emojis?$");

    private static final String[][] NAMES = {
            {"heart|red heart|dil|love heart", "❤️"}, {"thumbs up|thumb|like|thumbs", "👍"},
            {"smile|smiley|smiling|happy|haste hue|hasta hua", "😊"}, {"laugh|laughing|lol|haha|crying laughing|hasi", "😂"},
            {"kiss|kissing", "😘"}, {"namaste|namaskar|folded hands|pray|praying|thank you|thanks|dhanyavad", "🙏"},
            {"ok|okay|ok hand", "👌"}, {"fire", "🔥"}, {"party|celebration|party popper", "🎉"},
            {"sad|crying|rona", "😢"}, {"angry|gussa|kopam", "😠"}, {"clap|clapping|claps|taali", "👏"},
            {"rose|flower|phool|puvvu", "🌹"}, {"cake|birthday|birthday cake", "🎂"}, {"love|heart eyes", "😍"},
            {"wink|winking", "😉"}, {"cool|sunglasses", "😎"}, {"sorry|sorry face", "😔"},
    };

    /** The emoji for a spoken name ("heart", "thumbs up"), or null. */
    static String emoji(String name) {
        String n = name == null ? "" : name.trim().replaceFirst("\\s+(?:wala|vala|wali)$", "");
        for (String[] e : NAMES) if (n.matches("(?:" + e[0] + ")")) return e[1];
        return null;
    }

    /** {"SEND_MESSAGE", person, emoji}, {"UNKNOWN", said, ""} for an emoji with no name, or null when not such a sentence. */
    static String[] parse(String t) {
        if (t == null || !t.contains("emoji")) return null;
        Matcher m = TO.matcher(t);
        String name, who;
        if (m.matches()) { name = m.group(1); who = m.group(2); }
        else if ((m = WHO_FIRST.matcher(t)).matches()) { name = m.group(2); who = m.group(1); }
        else return null;
        String e = emoji(name);
        return e == null ? new String[]{"UNKNOWN", t, ""} : new String[]{"SEND_MESSAGE", who.trim(), e};
    }
}
