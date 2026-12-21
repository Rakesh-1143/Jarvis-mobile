package com.growthos.jarvis;

import java.util.EnumSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fifth look at a sentence, for fuller Hindi and Hinglish found with {@code VoiceAccuracy6ProbeTest}:
 * <ul>
 * <li>An object marked with "ko" before the verb: "wifi ko band kar do", "phone ko lock karo".</li>
 * <li>A word that only adds feeling at the end: "papa ko phone karo abhi", "awaaz badha do thodi", "kal subah 6 baje
 * uthana mujhe", "alarm 6 baje ka laga do kal ke liye".</li>
 * <li>Screen, notification and call questions said in Hindi: "screen pe kya likha hai padho", "ye kya likha hai padh ke
 * batao", "mera notification padho", "missed call kiska tha".</li>
 * <li>Songs and scrolling said other ways: "gaana agla lagao", "ye gaana skip karo", "thoda neeche scroll karo",
 * "neeche ki taraf scroll karo", "home screen pe le chalo", "awaaz puri kar do", "batti jala do".</li>
 * <li>"my" said in Hindi before a person: "mere papa ko call karo" calls Papa.</li>
 * </ul>
 * Only sentences nothing understood are reworded (or a call or message to "mere papa"), so nothing that already worked
 * changes. Calls and messages stay calls and messages, so they still ask first, and a message's words are never touched.
 * Pure Java.
 */
final class Reword5 {
    private Reword5() { }

    /** Set while a reworded sentence is read, so a rewording is never reworded again. */
    private static final ThreadLocal<Boolean> BUSY = ThreadLocal.withInitial(() -> false);

    private static final String DO = "(?:karo|kar\\s+do|kardo|kar\\s+dena|kar\\s+dijiye|do|de\\s+do|dena)";
    private static final String TELL = "(?:padho|padh\\s+do|padh\\s+ke\\s+(?:sunao|batao|bolo)|sunao|suna\\s+do|batao|bata\\s+do|bolo|dikhao)";

    private static final String[][] RULES = {
            // "wifi ko band kar do", "phone ko lock karo": the "ko" adds nothing
            {"^(wifi|wi\\s+fi|bluetooth|phone|mobile|torch|flashlight|data|mobile\\s+data|internet|hotspot|volume|awaaz|brightness|screen|gaana|gana|music|alarm|timer)\\s+ko\\s+(.+)$", "$1 $2"},
            // the screen, said in Hindi
            {"^(?:(?:ye|yeh|is)\\s+)?(?:screen|page)\\s+(?:pe|par|mein|me)\\s+(?:kya|jo)\\s+(?:likha|likha\\s+hua|dikh\\s+raha|aa\\s+raha)?\\s*(?:hai|he)?\\s*(?:(?:wo|vo|use|usko)\\s+)?" + TELL + "$"
                    + "|^(?:ye|yeh|is)\\s+(?:screen\\s+(?:pe|par)\\s+)?kya\\s+likha\\s+(?:hai|he)\\s*(?:(?:wo|vo)\\s+)?" + TELL + "$", "read the screen"},
            // "mera notification padho", "naye message padho", "saare notifications sunao"
            {"^(?:mera|mere|meri|naye|naya|nayi|new|saare|sare|sab|sabhi|aaye\\s+hue)\\s+(?:notifications?|notification|messages?|msg|msgs)\\s+" + TELL + "$", "read my notifications"},
            // "missed call kiska tha", "missed call kis ka aaya"
            {"^(?:missed|miss)\\s+calls?\\s+(?:kiska|kis\\s+ka|kiski|kiske|kis\\s+ke)\\s+(?:tha|thi|the|hai|aaya|aya|aaye)(?:\\s+tha)?$", "who called me"},
            // songs
            {"^(?:gaana|gana|song)\\s+(?:agla|next)\\s+(?:lagao|laga\\s+do|chalao|chala\\s+do|bajao|karo)$", "next song"},
            {"^(?:ye|yeh|is)\\s+(?:gaane|gaana|gane|gana|song)\\s+(?:ko\\s+)?(?:skip|change|badlo|badal\\s+do|hatao)(?:\\s+" + DO + ")?$", "next song"},
            // scrolling and the home screen
            {"^(?:thoda|thodi|zara|aur|thoda\\s+aur)?\\s*(?:neeche|niche|nichay|neechay)\\s+(?:ki\\s+(?:taraf|or)\\s+)?(?:scroll|swipe)\\s+" + DO + "$", "scroll down"},
            {"^(?:thoda|thodi|zara|aur|thoda\\s+aur)?\\s*(?:upar|uppar|oopar)\\s+(?:ki\\s+(?:taraf|or)\\s+)?(?:scroll|swipe)\\s+" + DO + "$", "scroll up"},
            {"^home(?:\\s+screen)?\\s+(?:pe|par)\\s+(?:le\\s+chalo|le\\s+jao|chalo|le\\s+chal)$", "go to home screen"},
            // volume and the torch
            {"^(?:awaaz|aawaz|awaj|awaz|volume|sound)\\s+(?:puri|poori|pura|poora|full)\\s+" + DO + "$", "volume full kar do"},
            {"^(?:batti|light)\\s+(jala|jalao|jala\\s+do|jala\\s+dena|on\\s+karo|on\\s+kar\\s+do)$", "torch $1"},
            {"^(?:batti|light)\\s+(bujha|bujhao|bujha\\s+do|band\\s+karo|band\\s+kar\\s+do|off\\s+karo|off\\s+kar\\s+do)$", "torch $1"},
            // "kya aaj baarish hogi": the question word first
            {"^kya\\s+(.+?\\s+(?:baarish|barish|barsaat)\\s+(?:hogi|hoga|hone\\s+wali\\s+hai))$", "$1 kya"},
    };
    private static final Pattern[] RULES_P = new Pattern[RULES.length];
    static {
        for (int i = 0; i < RULES.length; i++) RULES_P[i] = Pattern.compile(RULES[i][0]);
    }

    /** Words at the end that only add feeling ("abhi", "jaldi", "thodi", "mujhe", "kal ke liye"). */
    private static final Pattern EMPTY_END = Pattern.compile("^(.+?)\\s+(?:abhi|jaldi|jaldi\\s+se|thoda|thodi|zara|mujhe|please|plz|na|yaar|bhai|kal\\s+ke\\s+liye|aaj\\s+ke\\s+liye)$");
    /** "mere papa", "meri didi", "apne bhaiya": "my" in Hindi before the person. */
    private static final Pattern MY = Pattern.compile("^(?:mere|meri|mera|apne|apni|apna)\\s+(?=\\S)");
    private static final Set<VoiceCommand.Type> TO_SOMEONE = EnumSet.of(VoiceCommand.Type.CALL, VoiceCommand.Type.WHATSAPP_CALL, VoiceCommand.Type.SEND_MESSAGE);
    /** Endings never cut: a message's words and anything after "ki" stay the owner's. */
    private static final Set<VoiceCommand.Type> KEEP_END = EnumSet.of(VoiceCommand.Type.SEND_MESSAGE, VoiceCommand.Type.SEND_LATER, VoiceCommand.Type.REPLY,
            VoiceCommand.Type.SMS, VoiceCommand.Type.NOTE, VoiceCommand.Type.REMINDER, VoiceCommand.Type.REMINDER_PLAN, VoiceCommand.Type.SEARCH);

    /** What {@link VoiceCommand#parse} made of {@code text} ({@code c}), made better when a Hindi wording above was read wrongly. */
    static VoiceCommand fix(String text, VoiceCommand c) {
        if (c == null || text == null || BUSY.get()) return c;
        if (TO_SOMEONE.contains(c.type)) return person(c);
        if (c.type != VoiceCommand.Type.UNKNOWN) return c;
        String t = VoicePatterns.stripRepeated(VoicePatterns.WAKE_START.matcher(HeardCleanup.tidy(text)).replaceFirst(""), VoiceCommand.POLITE_START);
        if (t.isEmpty()) return c;
        BUSY.set(true);
        try {
            String r = rule(t);
            VoiceCommand v = known(r);
            if (v != null) return person(v);
            Matcher e = EMPTY_END.matcher(t);
            if (e.matches()) {
                String shorter = e.group(1);
                v = known(shorter);
                if (v == null) v = known(rule(shorter));
                // "mere papa ko phone karo abhi": the shorter sentence was read while BUSY, so "mere" is taken off here
                if (v != null && !KEEP_END.contains(v.type) && v.type != VoiceCommand.Type.OPEN_APP) return person(v);
            }
            return c;
        } finally {
            BUSY.set(false);
        }
    }

    /** A call or message to "mere papa" goes to "papa"; anything else as it is. */
    private static VoiceCommand person(VoiceCommand c) {
        if (!TO_SOMEONE.contains(c.type)) return c;
        Matcher my = MY.matcher(c.target.trim());
        if (my.find() && !c.target.trim().contains(" ko ")) return withTarget(c, c.target.trim().substring(my.end()));
        return c;
    }

    private static VoiceCommand withTarget(VoiceCommand c, String target) {
        VoiceCommand v = new VoiceCommand(c.type, target, c.message);
        v.when = c.when;
        v.loose = c.loose;
        v.askBrain = c.askBrain;
        return v;
    }

    /** A wording known to be read wrongly, said in words the parser reads right, or null. */
    static String rule(String t) {
        if (t == null || t.isEmpty()) return null;
        for (int i = 0; i < RULES_P.length; i++) {
            Matcher m = RULES_P[i].matcher(t);
            if (m.matches()) {
                String out = VoicePatterns.oneSpace(m.replaceFirst(RULES[i][1])).trim();
                return out.equals(t) ? null : out;
            }
        }
        return null;
    }

    /** The command for these words, or null when none. */
    private static VoiceCommand known(String w) {
        if (w == null || w.isEmpty()) return null;
        VoiceCommand v = VoiceCommand.parse(w);
        return v.type == VoiceCommand.Type.UNKNOWN ? null : v;
    }
}
