package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Fixes for how speech engines commonly mishear command words, and for knowing when a sentence is not finished yet.
 *
 * {@link #fix} is only tried when the sentence as heard was not understood, so a sentence that already worked never
 * changes meaning. The fixes come from what the on-phone engine and Google write for Indian English: "massage Ravi",
 * "remain me to", "turn on the touch", "why fi", "blue tooth", "col Ravi".
 * Plain Java, unit-tested. (Waiting at a pause after "call" now lives in ListenRecovery on main.)
 */
final class Heard {
    private Heard() { }

    /** {mishearing, fix}. Word boundaries are added around each one. */
    private static final String[][] FIXES = {
            // messaging
            {"massage|massages|messeage|mesage|messege", "message"},
            {"what'?s up|whats up|what sup|what's sap|wats app|watts app|what's ap", "whatsapp"},
            {"remain me|remained me|remand me|re mind me|remind may", "remind me"},
            {"sent a message|sand a message", "send a message"},
            // device words
            {"tourch|torch light|tork", "torch"},
            {"why fi|wi fi|wai fai|why-fi", "wifi"},
            {"blue tooth|blue tuth|bluetoot", "bluetooth"},
            {"hot spot", "hotspot"},
            {"flash light", "flashlight"},
            {"do not disturbed|do not distrub|d n d", "do not disturb"},
            // apps
            {"you tube|u tube|youtube's", "youtube"},
            {"insta gram|instagaram", "instagram"},
            {"g mail|gee mail|jimail|g-mail", "gmail"},
            {"face book", "facebook"},
            {"spotty fy|spot ify", "spotify"},
            // timers and alarms
            {"set a time for|set the time for|set timer of|set a timer of", "set a timer for"},
            {"a lamb|alarum|allarm|alaram|alaarm|aalarm|allaram", "alarm"},
            {"(?:remainder|remainders|reminer|remindar)(?!\\s+(?:of|when|after|is|left|in\\s+division))", "reminder"}, // "the remainder of 10 by 3" stays maths
            {"minits|minuts|mints", "minutes"},
            // the Telugu and Hindi word for a message, where one is sent or read
            {"sandesh(?:am|amu)?(?=\\s+(?:bhej\\w*|pampu|pampandi|pampinchu|likh\\w*|pettu|pettandi|chey|cheyyi|karo|kar\\s+do|padho|chaduvu|cheppu))", "message"},
            {"(?:sandeshalu|sandeshaalu)", "messages"},
    };
    private static final Pattern[] PATTERNS = new Pattern[FIXES.length];
    static {
        for (int i = 0; i < FIXES.length; i++) PATTERNS[i] = Pattern.compile("(?<![\\p{L}'])(?:" + FIXES[i][0] + ")(?![\\p{L}])");
    }

    /** "col ravi", "kaul amma", "cal mom": "call" misheard, only as the first word with a name after it. */
    private static final Pattern CALL_START = Pattern.compile("^(?:col|cole|kol|kaul|caul|cal|coal|kall)\\s+(?=\\S)");
    /** "touch" means the torch only right after on or off: "turn on the touch", "touch off". */
    private static final Pattern TOUCH = Pattern.compile("\\b(on|off)\\s+(?:the\\s+)?touch\\b|\\btouch\\s+(on|off)\\b");

    /** The sentence with common mishearings fixed (lower case), or the same text (lower case) when nothing applies. */
    static String fix(String heard) {
        if (heard == null) return "";
        String t = heard.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        for (int i = 0; i < PATTERNS.length; i++) t = PATTERNS[i].matcher(t).replaceAll(FIXES[i][1]);
        t = CALL_START.matcher(t).replaceFirst("call ");
        java.util.regex.Matcher m = TOUCH.matcher(t);
        StringBuffer b = new StringBuffer();
        while (m.find()) m.appendReplacement(b, m.group(1) != null ? m.group(1) + " the torch" : "torch " + m.group(2));
        m.appendTail(b);
        return b.toString();
    }
}
