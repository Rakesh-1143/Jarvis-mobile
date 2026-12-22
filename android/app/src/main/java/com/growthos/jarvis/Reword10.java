package com.growthos.jarvis;

import java.util.EnumSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tenth look at a sentence: the short commands said many times a day (found with {@code VoiceAccuracy10ProbeTest}).
 * <ul>
 * <li>No verb at the end: "torch band", "brightness kam", "wifi band", "music pause", "mummy ko call" read as the same
 * sentence with "karo" (only when that gives a phone switch, sound, media or call command).</li>
 * <li>Speech slips: "vibrate mod", "vibration pe rakho", "britness", "taim kya hai", "torch jala de".</li>
 * <li>Short Hinglish/Telugu: "ring mode on kar do", "time enta ayindi", "last caller ko call back",
 * "missed call wapas karo", "abhi kisne call kiya", "ek baar peeche", "home screen dikhao", "recents dikhao",
 * "sabse upar jao", "pichhla song lagao".</li>
 * </ul>
 * A call still asks first, as every call does. Pure Java.
 */
final class Reword10 {
    private Reword10() { }

    private static final ThreadLocal<Boolean> BUSY = ThreadLocal.withInitial(() -> false);
    private static final Pattern TAIL = Pattern.compile("\\s+(?:please|pls|na|naa|yaar|jaldi|jarvis|boss)$");

    /** Whole sentences, read as plain English commands (whatever they were read as before). */
    private static final String[][] SAID = {
            {"^ring(?:er)?\\s+mode\\s+(?:on|normal|wapas on)\\s*(?:karo|kar do|kardo)?$", "turn on ringer"},
            {"^(?:ippudu\\s+)?(?:time|taim|samayam)\\s+(?:enta|entha|yenta)(?:\\s+(?:ayindi|ayyindi|aindi))?(?:\\s+ippudu)?$", "what time is it"},
            {"^(?:last|aakhri|akhri|pichle|pichhle)\\s+(?:caller|call|number)\\s+(?:ko\\s+)?(?:call back|callback|wapas call)(?:\\s+(?:karo|kar do|kardo))?$"
                    + "|^missed call\\s+(?:ko\\s+)?(?:wapas|call back|callback|return)(?:\\s+(?:karo|kar do|kardo|call karo))?$", "call back"},
            {"^(?:abhi|aaj|just now)\\s+kisne\\s+(?:call|phone)\\s+kiya(?:\\s+tha)?$|^missed calls?\\s+(?:kiske|kis ke|kiski|kis kis ke)\\s+(?:hain|hai|thi|the|aaye)$", "who called me"},
            {"^(?:ek baar|ek bar|zara|thoda)\\s+(?:peeche|piche|wapas|back)$", "go back"},
            {"^(?:home screen|home)\\s+(?:dikhao|dikha do|kholo|pe le jao)$", "go home"},
            {"^(?:recents|recent|recent apps|recent screens)\\s+(?:dikhao|dikha do|kholo)$", "show recent apps"},
            {"^(?:thoda|thodi|zara)\\s+(?:neeche|niche)\\s+(?:jao|chalo|le jao)$", "scroll down"},
            {"^(?:thoda|thodi|zara)\\s+(?:upar|uppar|oopar)\\s+(?:jao|chalo|le jao)$", "scroll up"},
            {"^(?:sabse|bilkul)\\s+(?:upar|uppar|oopar)\\s+(?:jao|chalo|le jao|scroll karo)$", "scroll to top"},
            {"^(?:sabse|bilkul)\\s+(?:neeche|niche)\\s+(?:jao|chalo|le jao|scroll karo)$", "scroll to bottom"},
            {"^(?:pichhla|pichla|pichli|pichhli|previous)\\s+(?:song|gaana|gana|track)\\s+(?:lagao|chalao|laga do|chala do|bajao|play karo)$", "previous song"},
    };
    private static final Pattern[] SAID_P = new Pattern[SAID.length];
    static { for (int i = 0; i < SAID.length; i++) SAID_P[i] = Pattern.compile(SAID[i][0]); }

    /** Words a recogniser often gets slightly wrong in these commands, and what was said. */
    private static final String[][] SLIPS = {
            {"\\bvibrate mod\\b", "vibrate mode"}, {"^vibration pe\\b", "vibrate pe"}, {"\\b(?:britness|brightnes|brigtness|britnes)\\b", "brightness"},
            {"^taim\\b", "time"}, {"\\bjala de$", "jala do"}, {"\\bbujha de$", "bujha do"},
    };

    /** A short sentence with no verb after the switch: "torch band", "brightness kam", "mummy ko call". */
    private static final Pattern NO_VERB = Pattern.compile("^(?:\\S+\\s+){0,3}(?:band|kam|zyada|jyada|full|chalu|pause|call|on|off)$");
    private static final Set<VoiceCommand.Type> SWITCHES = EnumSet.of(VoiceCommand.Type.TORCH, VoiceCommand.Type.TOGGLE, VoiceCommand.Type.ROTATE,
            VoiceCommand.Type.BRIGHTNESS, VoiceCommand.Type.RINGER, VoiceCommand.Type.VOLUME, VoiceCommand.Type.VOLUME_SET, VoiceCommand.Type.MEDIA,
            VoiceCommand.Type.DND);

    static VoiceCommand fix(String text, VoiceCommand c) {
        if (c == null || text == null || BUSY.get()) return c;
        String t = VoicePatterns.stripRepeated(VoicePatterns.WAKE_START.matcher(HeardCleanup.tidy(text)).replaceFirst(""), VoiceCommand.POLITE_START);
        t = TAIL.matcher(t).replaceFirst("").trim();
        if (t.isEmpty()) return c;
        BUSY.set(true);
        try {
            VoiceCommand v = better(t, c);
            return v == null ? c : v;
        } finally {
            BUSY.set(false);
        }
    }

    private static VoiceCommand better(String t, VoiceCommand c) {
        for (int i = 0; i < SAID.length; i++) {
            Matcher m = SAID_P[i].matcher(t);
            if (m.matches()) return known(VoiceCommand.parse(SAID[i][1]));
        }
        if (c.type != VoiceCommand.Type.UNKNOWN) return null;
        String s = t;
        for (String[] slip : SLIPS) s = s.replaceAll(slip[0], slip[1]);
        if (!s.equals(t)) {
            VoiceCommand v = known(VoiceCommand.parse(s));
            if (v != null) return v;
        }
        if (!NO_VERB.matcher(s).matches()) return null;
        VoiceCommand v = VoiceCommand.parse(s + " karo");
        if (SWITCHES.contains(v.type) || v.type == VoiceCommand.Type.CALL && s.endsWith(" ko call")) return v;
        return null;
    }

    private static VoiceCommand known(VoiceCommand v) { return v == null || v.type == VoiceCommand.Type.UNKNOWN ? null : v; }
}
