package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Second round of everyday wordings (a 530-sentence sweep of Indian English mishearings, screen commands said
 * naturally, and long sentences with filler), said again in words the parser already knows. Like {@link Reword}:
 * {@link #unknown} only for sentences nothing understood, {@link #wrong} for a few read wrongly, and {@link #unfill}
 * drops the polite and filler words around a command ("can you please just quickly turn on the wifi for me").
 * Pure Java, unit-tested.
 */
final class Reword2 {
    private Reword2() { }

    private static final String NTH = "(first|second|third|fourth|fifth|1st|2nd|3rd|4th|5th)";
    private static final String ITEM = "(one|video|result|option|item|song|link|post|photo|chat|message)";

    private static final String[][] UNKNOWN = {
            // mishearings: "turn on mobile date", "air plane mode"
            {"^(.*\\b)mobile\\s+(?:date|dater|daata|deta)\\b(.*)$", "$1mobile data$2"},
            {"^(.*\\b)(?:air\\s+plane|aero\\s+plane|aeroplane|air\\s+plain)\\s+mode\\b(.*)$", "$1airplane mode$2"},
            // Hindi: "phone ko silent pe dalo", "yaad dila dena 5 minute mein", "back dabao", "home button dabao"
            {"^(?:phone|mobile)\\s+(?:ko\\s+)?(silent|vibrate|vibration)\\s+(?:pe|par|mein|me|mode\\s+pe|mode\\s+par|mode\\s+mein)\\s+(?:dalo|daal\\s+do|dal\\s+do|rakho|rakh\\s+do|kar\\s+do|karo|laga\\s+do|lagao)$", "put the phone on $1"},
            {"^yaad\\s+(?:dilao|dilana|dila\\s+do|dila\\s+dena)\\s+(\\d{1,3})\\s+(minute|minutes|min|ghante|ghanta)\\s+(?:baad|mein|me)$", "$1 $2 baad yaad dilana"},
            {"^(?:back|peeche|piche)\\s+(?:button\\s+|ka\\s+button\\s+)?(?:dabao|daba\\s+do|press\\s+karo|press\\s+kar\\s+do|nokku|nokkandi)$", "go back"},
            {"^home\\s+(?:button\\s+|ka\\s+button\\s+)?(?:dabao|daba\\s+do|press\\s+karo|press\\s+kar\\s+do|nokku|nokkandi)$", "go home"},
            // the screen: "back to top", "go to wifi", "select all and delete"
            {"^(?:back|go\\s+back|jump|go\\s+up)\\s+to\\s+(?:the\\s+)?top(?:\\s+of\\s+the\\s+(?:page|screen|list))?$|^(?:the\\s+)?top\\s+of\\s+the\\s+(?:page|screen|list)$", "scroll to the top"},
            {"^go\\s+to\\s+(?:the\\s+)?(wifi|wi-fi|bluetooth|display|sound|battery|storage|hotspot|mobile\\s+data|location|notifications|about\\s+phone)(?:\\s+(?:page|section|option))?$", "open $1 settings"},
            {"^select\\s+all\\s+(?:and|then|and\\s+then)\\s+(?:delete|clear|erase|remove)(?:\\s+(?:it|it\\s+all|everything|all|them|the\\s+text))?$", "clear the text"},
            // talk around a question: "could you tell me what time it is", "tell me what the weather is going to be today"
            {"^(?:tell\\s+me\\s+|do\\s+you\\s+know\\s+)?what\\s+time\\s+it\\s+is(?:\\s+now|\\s+right\\s+now)?$", "what time is it"},
            {"^(?:tell\\s+me\\s+)?(?:what|how)\\s+the\\s+weather\\s+(?:is|will\\s+be|is\\s+going\\s+to\\s+be|is\\s+gonna\\s+be)(?:\\s+like)?(\\s+today|\\s+tomorrow)?$", "what's the weather$1"},
            {"^make\\s+it\\s+(?:brighter|lighter)$|^make\\s+the\\s+screen\\s+lighter$", "brightness up"},
            {"^make\\s+it\\s+(?:dimmer|darker)$", "brightness down"},
            {"^play\\s+(?:something|anything)(?:\\s+(?:nice|good|relaxing|calm|soft|new))?$", "play some music"},
            {"^page\\s+(down|up)$", "scroll $1"},
            {"^(?:set\\s+)?(volume|brightness)\\s+(?:to\\s+)?(?:a\\s+|one\\s+)?hundred(?:\\s+(?:percent|%))?$", "set $1 to 100"},
            // a bare "leave it" / "chhodo" / "rehne do" / "vaddu" is "never mind", not a question for the AI
            {"^(?:leave\\s+it|chhodo|chhod\\s+do|chodo|chod\\s+do|rehne\\s+do|rahne\\s+do|jaane\\s+do|jane\\s+do|vaddu|vaddhu|vadileyi|vadilesey)(?:\\s+(?:jarvis|boss|yaar|bhai))?$", "never mind"},
            {"^(?:message|text|msg)\\s+([a-z]+(?:\\s+[a-z]+)?)\\s+on\\s+(?:whatsapp|whats\\s+app)$", "send a whatsapp message to $1"},
    };

    private static final String[][] WRONG = {
            // "open gee mail" read as mail from "gee"
            {"^(?:open|launch|start)\\s+(?:gee|g|ji|jee|g-)\\s*mail(?:\\s+app)?$", "open gmail"},
            // "send what's up message to ravi saying hi": WhatsApp misheard before "message"
            {"^send\\s+(?:a\\s+|an\\s+)?(?:what'?s\\s+up|whats\\s+up|what\\s+sup|watts\\s+app|wats\\s+app)\\s+(?:message|msg|text)\\s+(.+)$", "send a whatsapp message $1"},
            // "open the three dots menu" is the menu button, not an app ("three lines" is the hamburger menu: left to the tap code)
            {"^(?:open|tap|click|press|hit)\\s+(?:on\\s+)?(?:the\\s+)?(?:three|3|teen)\\s+(?:dots?|dot\\s+menu|dotted)(?:\\s+(?:menu|button|icon|option))?$|^(?:open|tap|click)\\s+(?:on\\s+)?(?:the\\s+)?(?:overflow|kebab|dots)\\s+menu$", "open more options"},
            // "press the first one" is the first item, not a button called "first one"
            {"^press\\s+(?:on\\s+)?(?:the\\s+)?" + NTH + "\\s+" + ITEM + "$", "tap the $1 $2"},
            // "forget it" is "never mind", not a memory called "it"
            {"^forget\\s+it(?:\\s+(?:jarvis|boss|yaar))?$", "never mind"},
            // "run it again", "try that again": the last thing again, not an app called "it again"
            {"^(?:run|try|repeat|redo)\\s+(?:it|that|this)\\s+(?:again|once\\s+more|one\\s+more\\s+time)$", "do it again"},
    };

    private static final Pattern[] UNKNOWN_P = compile(UNKNOWN), WRONG_P = compile(WRONG);

    /** "doosra wala tap karo": the Hindi ordinal said with "wala" and a verb. */
    private static final Pattern HINDI_NTH = Pattern.compile("^(pehla|pehle|pahla|pehli|doosra|dusra|doosri|dusri|doosre|teesra|tisra|teesri|chautha|chauthi)\\s+(?:wala|vala|waala|wali|vali|waali)"
            + "(?:\\s+(?:video|gaana|gana|option|result|item|link|photo))?\\s+(?:pe\\s+|par\\s+)?(?:tap|click|select|press|touch)\\s+(?:karo|kar\\s+do|kardo|kariye|cheyyi|chey)$"
            + "|^(pehla|pehle|pahla|pehli|doosra|dusra|doosri|dusri|doosre|teesra|tisra|teesri|chautha|chauthi)\\s+(?:wala|vala|waala|wali|vali|waali)\\s+(?:dabao|daba\\s+do|chalao|chala\\s+do)$");

    private static Pattern[] compile(String[][] rules) {
        Pattern[] out = new Pattern[rules.length];
        for (int i = 0; i < rules.length; i++) out[i] = Pattern.compile(rules[i][0]);
        return out;
    }

    /** The same request in words the parser knows, or null. For sentences nothing understood. */
    static String unknown(String t) {
        if (t == null || t.isEmpty()) return null;
        Matcher m = HINDI_NTH.matcher(t);
        if (m.matches()) return "tap the " + nth(m.group(1) != null ? m.group(1) : m.group(2)) + " one";
        return apply(t, UNKNOWN, UNKNOWN_P);
    }

    /** The same request in words the parser reads right, or null. For sentences it read wrongly. */
    static String wrong(String t) { return apply(t, WRONG, WRONG_P); }

    private static String nth(String w) {
        if (w.startsWith("p")) return "first";
        if (w.startsWith("d")) return "second";
        if (w.startsWith("t")) return "third";
        return "fourth";
    }

    private static String apply(String t, String[][] rules, Pattern[] ps) {
        if (t == null || t.isEmpty()) return null;
        for (int i = 0; i < ps.length; i++) {
            Matcher m = ps[i].matcher(t);
            if (m.matches()) {
                String out = VoicePatterns.oneSpace(m.replaceFirst(rules[i][1])).trim();
                return out.equals(t) ? null : out;
            }
        }
        return null;
    }

    // ---------- filler around a command ----------

    private static final Pattern LEAD = Pattern.compile("^(?:hey|hi|hello|arey|arre|are|bhai|bhaiya|yaar|yar|jarvis|kalki|ok|okay|so|um|umm|uh|hmm|well|listen|please|pls|kindly|just|quickly|quick|jaldi\\s+se|jaldi|zara|jara|ek\\s+baar"
            + "|can\\s+you|could\\s+you|would\\s+you|will\\s+you|can\\s+u|would\\s+you\\s+mind|mind|do\\s+me\\s+a\\s+(?:favour|favor)\\s+and|go\\s+ahead\\s+and|let'?s|lets"
            + "|i\\s+need\\s+you\\s+to|i\\s+want\\s+you\\s+to|i\\s+think\\s+you\\s+should|i'?d\\s+like\\s+you\\s+to|i\\s+would\\s+like\\s+you\\s+to|you\\s+should|right\\s+now"
            + "|i'?d\\s+like\\s+to\\s+know|i\\s+would\\s+like\\s+to\\s+know|i\\s+want\\s+to\\s+know|i\\s+wanna\\s+know)\\s*,?\\s+"
            + "(?!(?:ko|ku|se|ka|ki|ke|ne)\\b)"); // "bhai ko call karo": a person, not filler
    /** Not "bhai": "ravi bhai" is how people save names ("call bhai" must not become "call"). */
    private static final Pattern TAIL = Pattern.compile("\\s+(?:for\\s+me|please|pls|quickly|real\\s+quick|right\\s+now|now|na|naa|yaar|yar|thanks|thank\\s+you|fast|jaldi|asap|immediately|right\\s+away|boss)$");
    /** "would you mind turning on the torch": the -ing form after "mind". */
    private static final Pattern ING = Pattern.compile("^(turn|switch|set|open|clos|play|call|tak|lock|mut|start|stopp|read|send)ing\\s+");
    /** "a timer for like five minutes": "like" before an amount says nothing. */
    private static final Pattern LIKE = Pattern.compile("\\b(for|in|at|to)\\s+like\\s+");

    /**
     * Only the polite words before the command dropped ("hey can you message ravi saying i'm coming now"), and "-ing"
     * after "mind": the end of the sentence, where a message's words, a name or a search are, stays as said. Null when
     * nothing changed.
     */
    static String unlead(String t) {
        if (t == null || t.isEmpty()) return null;
        String s = t, before;
        do {
            before = s;
            s = LEAD.matcher(s).replaceFirst("");
        } while (!s.equals(before) && !s.isEmpty());
        s = ing(s).trim();
        return s.isEmpty() || s.equals(t) ? null : s;
    }

    /** True when {@link #unfill} drops words at the end ("now", "for me", "thanks"), which may be a message's own words. */
    static boolean cutsTail(String t) {
        if (t == null || t.isEmpty()) return false;
        String s = t, before;
        do {
            before = s;
            s = LEAD.matcher(s).replaceFirst("");
            if (TAIL.matcher(s).find()) return true;
        } while (!s.equals(before) && !s.isEmpty());
        return false;
    }

    private static String ing(String s) {
        Matcher ing = ING.matcher(s);
        if (!ing.find()) return s;
        String stem = ing.group(1);
        String verb = stem.equals("clos") || stem.equals("tak") || stem.equals("mut") ? stem + "e" : stem.equals("stopp") ? "stop" : stem;
        return verb + " " + s.substring(ing.end());
    }

    /** The sentence without the polite and filler words around the command, or null when there were none. */
    static String unfill(String t) {
        if (t == null || t.isEmpty()) return null;
        String s = t, before;
        do {
            before = s;
            s = LEAD.matcher(s).replaceFirst("");
            s = TAIL.matcher(s).replaceFirst("");
        } while (!s.equals(before) && !s.isEmpty());
        s = ing(s);
        s = LIKE.matcher(s).replaceAll("$1 ").trim();
        return s.isEmpty() || s.equals(t) ? null : s;
    }
}
