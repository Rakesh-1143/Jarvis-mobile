package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * "Chup", "chup karo", "khamosh", "matladaku", "bas bas": the owner wants Jarvis quiet now. Jarvis stops at once
 * without answering (not even "Okay Boss"), instead of sending the word to the AI. Plain Java, so it is unit-tested.
 */
final class ReplyHush {
    private ReplyHush() { }

    private static final Pattern HUSH = Pattern.compile("^(?:(?:please|plz|arre|arey|abe|ok|okay|bas)\\s+)?(?:"
            + "chu+p+(?:\\s+(?:karo|kar|kar do|kar ja|kar jao|ho|ho ja|ho jao|raho|reh|rah|baith|baitho|bas))?"
            + "|khamosh|khamoshi|shh+|sh+|hush"
            + "|bas\\s+bas(?:\\s+bas)?|bas\\s+(?:kar|karo|kar do|ho gaya|hogaya|chup)"
            + "|matladaku|matladakandi|matladoddu|matladakunda undu|nissabdham|nishabdham|gamming undu|gammuna undu"
            + ")(?:\\s+(?:jarvis|kalki|boss|yaar|please|na|ra|andi))*$");

    /** True when the words only ask Jarvis to be quiet. */
    static boolean isHush(String heard) {
        if (heard == null) return false;
        String t = heard.toLowerCase(Locale.ROOT).replaceAll("[^a-z' ]", " ").replaceAll("\\s+", " ").trim();
        return !t.isEmpty() && HUSH.matcher(t).matches();
    }
}
