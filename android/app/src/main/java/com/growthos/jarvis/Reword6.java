package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sixth look at a sentence, for wordings found with {@code VoiceAccuracy7ProbeTest}:
 * <ul>
 * <li>Messages and notifications asked about: "did I get any messages", "has anyone messaged me", "kisne message kiya",
 * "kiska message aaya", "what's new on my phone", "what did the last notification say", "has rahul replied".</li>
 * <li>Songs: "go back a song", "last song", "replay that song", "start the song again", "gaana dobara chalao",
 * "bit softer", "hold the music".</li>
 * <li>Questions about the phone: "am I on mobile data", "which wifi am I on", "network kaisa hai", "did I set an alarm",
 * "koi alarm laga hai kya", "kal ka alarm kitne baje hai".</li>
 * <li>Settings said other ways: "switch to dark mode", "switch to light mode", "rotation lock karo", "mobile hotspot",
 * "share my internet", "put the phone in airplane mode", "turn on airplane", a bare "airplane mode" (its settings page
 * opens; nothing is flipped unseen), "dnd 1 ghante ke liye", "put it on vibrate", "sound on karo".</li>
 * </ul>
 * Only sentences nothing understood are reworded (or a song read as an app to open, or "messages from anyone"), so
 * nothing that already worked changes. Calls and messages are never made here. Pure Java.
 */
final class Reword6 {
    private Reword6() { }

    /** Set while a reworded sentence is read, so a rewording is never reworded again. */
    private static final ThreadLocal<Boolean> BUSY = ThreadLocal.withInitial(() -> false);

    private static final String DO = "(?:karo|kar\\s+do|kardo|kar\\s+dena|kar\\s+dijiye)";
    private static final String MSG = "(?:messages?|texts?|msgs?|sms|whatsapps?)";
    private static final String NOBODY = "(?:i|you|we|anyone|anybody|someone|somebody|everyone|everybody|it|that|this)";

    private static final String[][] RULES = {
            // messages and notifications, nobody named
            {"^(?:did|have|has)\\s+(?:i\\s+(?:got|get|gotten|received)|anyone|anybody|someone|somebody)\\s+(?:any\\s+)?(?:new\\s+)?(?:" + MSG
                    + "|messaged(?:\\s+me)?|texted(?:\\s+me)?|message\\s+me|text\\s+me|sent\\s+me\\s+(?:a\\s+|any\\s+)?" + MSG + ")$", "read my notifications"},
            {"^what\\s+(?:messages|texts|notifications)\\s+(?:did\\s+i\\s+(?:get|receive)|have\\s+i\\s+(?:got|received)|came(?:\\s+in)?)$", "read my notifications"},
            {"^(?:(?:what'?s|what\\s+is)|anything)\\s+new\\s+on\\s+(?:my|the|this)\\s+phone$", "read my notifications"},
            {"^(?:kisne|kis\\s+ne)\\s+(?:message|msg|text|sms|whatsapp)\\s+(?:kiya|bheja)(?:\\s+(?:hai|tha))?$"
                    + "|^(?:kiska|kis\\s+ka|kiske|kis\\s+ke)\\s+(?:message|msg|messages|msgs)\\s+(?:aaya|aya|aaye|aye)(?:\\s+(?:hai|hain|tha))?$", "read my notifications"},
            {"^what\\s+(?:did|does)\\s+(?:the\\s+|my\\s+)?(?:last|latest|new)\\s+notification\\s+say$", "read my latest notification"},
            // "has rahul replied", "has priya messaged": that person's messages
            {"^(?:has|did)\\s+(?!" + NOBODY + "\\s)(\\S+(?:\\s+\\S+)?)\\s+(?:replied|reply|messaged|texted|written\\s+back|wrote\\s+back|write\\s+back)(?:\\s+(?:me|to\\s+me|yet|back))?$", "messages from $1"},
            // songs
            {"^(?:go\\s+back|back)\\s+(?:a|one)\\s+(?:song|track)$|^last\\s+(?:song|track)$", "previous song"},
            {"^(?:replay|re\\s+play)(?:\\s+(?:this|that|the))?(?:\\s+(?:song|track))?$"
                    + "|^(?:gaana|gana|song)\\s+(?:dobara|dubara|phir\\s+se|fir\\s+se|firse)\\s+(?:chalao|chala\\s+do|lagao|laga\\s+do|bajao|baja\\s+do|sunao)$", "repeat this song"},
            {"^(?:start|play)\\s+(?:the|this|that)\\s+(?:song|track|video)\\s+(?:again|from\\s+the\\s+(?:start|beginning))$", "restart the song"},
            {"^(?:a\\s+)?(?:bit|little|little\\s+bit)\\s+(softer|quieter|louder)$", "$1"},
            {"^(?:hold|halt|freeze)\\s+(?:the\\s+)?(?:music|song|video|track)$", "pause the music"},
            // questions about the phone
            {"^am\\s+i\\s+on\\s+(?:mobile\\s+data|cellular(?:\\s+data)?|wifi\\s+or\\s+(?:mobile\\s+)?data|(?:mobile\\s+)?data\\s+or\\s+wifi)$"
                    + "|^(?:which|what)\\s+(?:wifi|wi\\s+fi)(?:\\s+network)?\\s+am\\s+i\\s+(?:on|connected\\s+to)$"
                    + "|^(?:network|net|internet|connection)\\s+(?:kaisa|kaise|kaisi)\\s+(?:hai|chal\\s+raha\\s+hai)$", "am i online"},
            {"^(?:did\\s+i\\s+set|have\\s+i\\s+set|is\\s+there|are\\s+there)\\s+(?:an?\\s+|any\\s+)?alarms?(?:\\s+set)?(?:\\s+for\\s+(?:tomorrow|today|the\\s+morning))?$"
                    + "|^(?:kya\\s+)?koi\\s+alarm\\s+(?:laga|lagaya|set)(?:\\s+(?:hua|kiya))?\\s+(?:hai|he)(?:\\s+kya)?$"
                    + "|^(?:kal|aaj|subah)\\s+(?:ka|wala|vala)\\s+alarm\\s+(?:kitne\\s+baje|kab)\\s+(?:ka\\s+)?(?:hai|he|bajega)$", "when is my next alarm"},
            // dark and light mode
            {"^(?:switch|change|go|turn)\\s+(?:it\\s+|the\\s+phone\\s+)?(?:to|into)\\s+(?:dark|night)\\s+(?:mode|theme)$|^make\\s+it\\s+dark(?:\\s+(?:mode|theme))?$"
                    + "|^dark\\s+(?:mode|theme)\\s+(?:kar\\s+do|laga\\s+do|lagao)$", "turn on dark mode"},
            {"^(?:switch|change|go|turn)\\s+(?:it\\s+|the\\s+phone\\s+)?(?:to|into)\\s+(?:light|day)\\s+(?:mode|theme)$|^make\\s+it\\s+light(?:\\s+(?:mode|theme))?$"
                    + "|^light\\s+(?:mode|theme)\\s+(?:kar\\s+do|laga\\s+do|lagao)$", "turn off dark mode"},
            // rotation lock on = auto rotate off
            {"^(?:rotation|screen\\s+rotation|auto\\s+rotate)\\s+lock\\s+(?:on|karo|kar\\s+do|on\\s+karo|laga\\s+do|lagao)$|^screen\\s+rotate\\s+(?:mat|na)\\s+(?:karo|hone\\s+do)$", "turn off auto rotate"},
            {"^(?:rotation|screen\\s+rotation)\\s+lock\\s+(?:off|hatao|hata\\s+do|band\\s+karo|band\\s+kar\\s+do|off\\s+karo)$|^unlock\\s+(?:the\\s+)?(?:screen\\s+)?rotation$", "turn on auto rotate"},
            // hotspot and airplane mode
            {"^(.*\\s)?(?:mobile|personal|portable)\\s+hotspot(\\s.*)?$", "$1hotspot$2"},
            {"^(?:share|start\\s+sharing)\\s+(?:my\\s+|the\\s+)?(?:internet|mobile\\s+data|data|net)(?:\\s+connection)?$|^(?:net|internet|data)\\s+share\\s+" + DO + "$", "turn on hotspot"},
            {"^(?:put|switch|set|turn)\\s+(?:the\\s+|my\\s+)?(?:phone|mobile)\\s+(?:in|into|on|to)\\s+(?:airplane|aeroplane|flight)\\s+mode$|^(?:go|get)\\s+(?:in|into|on|to)\\s+(?:airplane|aeroplane|flight)\\s+mode$"
                    + "|^(?:switch|change)\\s+to\\s+(?:airplane|aeroplane|flight)\\s+mode$|^(?:phone|mobile)\\s+(?:ko\\s+)?(?:flight|airplane|aeroplane)\\s+mode\\s+(?:pe|par|mein|me)\\s+(?:daalo|daal\\s+do|dalo|karo|kar\\s+do)$", "turn on airplane mode"},
            {"^(turn|switch)\\s+(on|off)\\s+(?:the\\s+)?(?:airplane|aeroplane|flight)$", "turn $2 airplane mode"},
            {"^(?:airplane|aeroplane|flight)\\s+mode$", "open airplane mode settings"},
            // ringer
            {"^put\\s+it\\s+on\\s+(vibrate|silent)(?:\\s+mode)?$", "put my phone on $1"},
            {"^(?:vibrate|vibration)\\s+(?:on|mode\\s+on|on\\s+karo|chalu\\s+karo)$", "vibrate mode"},
            {"^(?:sound|ringer|ring)\\s+(?:on\\s+karo|on\\s+kar\\s+do|chalu\\s+karo|chalu\\s+kar\\s+do|wapas\\s+on\\s+karo)$", "ringer on"},
    };
    private static final Pattern[] RULES_P = new Pattern[RULES.length];
    static {
        for (int i = 0; i < RULES.length; i++) RULES_P[i] = Pattern.compile(RULES[i][0]);
    }

    /** "dnd 1 ghante ke liye", "aadhe ghante ke liye dnd on karo": DND for that long, said in Hindi. */
    private static final String N = "(\\d{1,3}|ek|do|teen|char|chaar|paanch|panch|das|pandrah|bees|tees|aadhe|aadha|adhe|dedh|dhai|dhaai)";
    private static final String UNIT = "(ghante|ghanta|ghanton|minute|minat|mint|min|minutes)";
    private static final String DND = "(?:dnd|do\\s+not\\s+disturb)";
    private static final String ON = "(?:\\s+(?:laga\\s+do|lagao|on\\s+karo|on\\s+kar\\s+do|chalu\\s+karo|chalu\\s+kar\\s+do|kar\\s+do|karo|on))?";
    private static final Pattern DND_FOR = Pattern.compile("^" + DND + "\\s+" + N + "\\s+" + UNIT + "\\s+ke\\s+liye" + ON + "$|^" + N + "\\s+" + UNIT + "\\s+ke\\s+liye\\s+" + DND + ON + "$");

    private static final Pattern BARE_SWITCH = Pattern.compile("^(?:the\\s+)?(?:airplane|aeroplane|flight)\\s+mode$");

    /**
     * A switch named with nothing to do to it ("airplane mode"): alone it opens its settings page, but in a list
     * ("turn on wifi, bluetooth and airplane mode") it borrows the verb said before it ({@link MultiTask}).
     */
    static boolean bareSwitch(String part) {
        return part != null && BARE_SWITCH.matcher(part.toLowerCase(java.util.Locale.ROOT).replaceAll("[.,!?]", " ").replaceAll("\\s+", " ").trim()).matches();
    }

    /** A "messages from …" that names no person ("anyone", "last notification"). */
    private static final Pattern NOT_A_PERSON = Pattern.compile("^(?:anyone|anybody|someone|somebody|everyone|everybody|(?:the\\s+)?(?:last|latest|new)\\s+notifications?)$");

    /** What {@link VoiceCommand#parse} made of {@code text} ({@code c}), made better when a wording above was read wrongly. */
    static VoiceCommand fix(String text, VoiceCommand c) {
        if (c == null || text == null || BUSY.get()) return c;
        boolean songAsApp = c.type == VoiceCommand.Type.OPEN_APP, nobody = c.type == VoiceCommand.Type.MESSAGES_FROM && NOT_A_PERSON.matcher(c.target.trim()).matches();
        if (c.type != VoiceCommand.Type.UNKNOWN && !songAsApp && !nobody) return c;
        String t = VoicePatterns.stripRepeated(VoicePatterns.WAKE_START.matcher(HeardCleanup.tidy(text)).replaceFirst(""), VoiceCommand.POLITE_START);
        if (t.isEmpty()) return c;
        BUSY.set(true);
        try {
            VoiceCommand v = known(rule(t));
            if (v != null && (!songAsApp || v.type != VoiceCommand.Type.OPEN_APP)) return v;
            return c;
        } finally {
            BUSY.set(false);
        }
    }

    /** A wording known to be read wrongly, said in words the parser reads right, or null. */
    static String rule(String t) {
        if (t == null || t.isEmpty()) return null;
        Matcher d = DND_FOR.matcher(t);
        if (d.matches()) return dndFor(d.group(1) != null ? d.group(1) : d.group(3), d.group(1) != null ? d.group(2) : d.group(4));
        for (int i = 0; i < RULES_P.length; i++) {
            Matcher m = RULES_P[i].matcher(t);
            if (m.matches()) {
                String out = VoicePatterns.oneSpace(m.replaceFirst(RULES[i][1])).trim();
                return out.equals(t) ? null : out;
            }
        }
        return null;
    }

    /** "1", "ghante" → "do not disturb for 1 hours"; "aadhe ghante" → 30 minutes; "dedh ghante" → 90 minutes. */
    private static String dndFor(String n, String unit) {
        boolean hours = unit.startsWith("ghant");
        int minutes;
        switch (n) {
            case "aadhe": case "aadha": case "adhe": minutes = hours ? 30 : -1; break;
            case "dedh": minutes = hours ? 90 : -1; break;
            case "dhai": case "dhaai": minutes = hours ? 150 : -1; break;
            default:
                int k = number(n);
                minutes = hours ? k * 60 : k;
        }
        return minutes <= 0 ? null : "do not disturb for " + minutes + " minutes";
    }

    private static int number(String n) {
        switch (n) {
            case "ek": return 1;
            case "do": return 2;
            case "teen": return 3;
            case "char": case "chaar": return 4;
            case "paanch": case "panch": return 5;
            case "das": return 10;
            case "pandrah": return 15;
            case "bees": return 20;
            case "tees": return 30;
            default: return Integer.parseInt(n);
        }
    }

    /** The command for these words, or null when none. */
    private static VoiceCommand known(String w) {
        if (w == null || w.isEmpty()) return null;
        VoiceCommand v = VoiceCommand.parse(w);
        return v.type == VoiceCommand.Type.UNKNOWN ? null : v;
    }
}
