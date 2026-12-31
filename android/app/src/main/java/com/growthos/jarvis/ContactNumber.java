package com.growthos.jarvis;

import android.content.Context;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "What's Ravi's number", "ravi ka number batao", "ravi number cheppu": reads the saved number out of the phone's
 * own contacts and says it digit by digit. Nothing leaves the phone and the number is not kept in Jarvis's notes.
 */
final class ContactNumber {
    private ContactNumber() { }

    private static final String NAME = "([a-z][a-z ]{0,25}?)";
    private static final String KIND = "(?:phone\\s+|mobile\\s+|contact\\s+|cell\\s+)?";
    private static final Pattern EN = Pattern.compile("^(?:what(?:'s| is)|tell me|read(?: out)?|say|show(?: me)?|give me|find)\\s+(?:the\\s+)?"
            + "(?:" + KIND + "number\\s+(?:of|for)\\s+" + NAME + "|" + NAME + "'s\\s+" + KIND + "number)$");
    private static final Pattern HI = Pattern.compile("^" + NAME + "\\s+(?:ka|ki|ke)\\s+" + KIND + "(?:number|no)\\s+"
            + "(?:batao|bata do|bolo|bol do|kya hai|dikhao|sunao)$");
    private static final Pattern TE = Pattern.compile("^" + NAME + "\\s+" + KIND + "(?:number|nembar)\\s+(?:cheppu|chepu|enti|entha|chupinchu|ivvu)$");
    /** Words that are not a person: "what's my number", "ye number batao", "the emergency number". */
    private static final Pattern NOT_A_NAME = Pattern.compile("^(?:my|your|our|this|that|the|which|what|his|her|their|ye|yeh|is|us|mera|meri|apna|tumhara|"
            + "naa|na|nee|mee|ee|aa|emergency|helpline|police|ambulance|customer care|jarvis|phone|mobile|wifi|car|model|serial|imei|order|account|pin|flight|train|service cent(?:er|re)|hospital|bank|toll free|restaurant|hotel)$");

    private static final String WHO = "([a-z][a-z ]{0,25}?)";
    private static final Pattern EN_SEND = Pattern.compile("^(?:send|share|forward|whatsapp)\\s+(?:the\\s+)?(?:" + KIND + "(?:number|contact)\\s+(?:of|for)\\s+" + NAME
            + "|" + NAME + "'s\\s+" + KIND + "(?:number|contact))\\s+(?:to|with)\\s+" + WHO + "(?:\\s+on whatsapp)?$");
    private static final Pattern HI_SEND = Pattern.compile("^" + NAME + "\\s+(?:ka|ki|ke)\\s+" + KIND + "(?:number|contact)\\s+" + WHO
            + "\\s+ko\\s+(?:bhejo|bhej do|send karo|send kar do|share karo|forward karo)$");
    private static final Pattern TE_SEND = Pattern.compile("^" + NAME + "\\s+" + KIND + "(?:number|nembar|contact)\\s+" + WHO
            + "\\s+(?:ki|ku|ke)\\s+(?:pampu|pampinchu|send cheyi|share cheyi)$");
    private static final Pattern ME = Pattern.compile("^(?:me|mujhe|mujhko|mere ko|naaku|naku|nenu)$");

    /** {"INFO", "moto14:numsend", "name|to"} for "send ravi's number to amma", or null. */
    static String[] parseSend(String t) {
        if (t.length() > 70 || !(t.contains("number") || t.contains("nembar") || t.contains("contact"))) return null;
        for (Pattern p : new Pattern[]{EN_SEND, HI_SEND, TE_SEND}) {
            Matcher m = p.matcher(t);
            if (!m.matches()) continue;
            String name = "", to = m.group(m.groupCount()).trim();
            for (int g = 1; g < m.groupCount(); g++) if (m.group(g) != null) { name = m.group(g).trim(); break; }
            if (name.isEmpty() || to.isEmpty() || NOT_A_NAME.matcher(name).matches() || NOT_A_NAME.matcher(to).matches()) return null;
            if (ME.matcher(to).matches()) return new String[]{"INFO", "moto14:num", name};
            return new String[]{"INFO", "moto14:numsend", name + "|" + to};
        }
        return null;
    }

    /** The saved number to put in a message: "+91 98765 43210". */
    static String written(String raw) {
        String d = raw == null ? "" : raw.replaceAll("[^0-9]", "");
        if (d.length() == 12 && d.startsWith("91")) return "+91 " + d.substring(2, 7) + " " + d.substring(7);
        if (d.length() == 10) return d.substring(0, 5) + " " + d.substring(5);
        return raw == null ? "" : raw.trim();
    }

    /** "send ravi's number to amma": looks Ravi up, then sends "Ravi: +91 98765 43210" to Amma the usual way. */
    static void send(WakeWordService s, String heard, String payload, Runnable done) {
        int bar = payload.indexOf('|');
        String name = payload.substring(0, bar), to = payload.substring(bar + 1);
        if (!Contacts.allowed(s)) { s.say("Boss, please allow contacts under Basics to get started in Jarvis setup so I can read numbers.", done); return; }
        AppMatcher.App p = AppMatcher.matchName(name, Contacts.withNumbers(s));
        if (p == null) { s.remember(heard, "contact number not found"); s.say("Boss, I couldn't find " + name + " in your contacts.", done); return; }
        String who = p.label == null || p.label.trim().isEmpty() ? name : p.label.trim();
        s.commands.execute(heard, VoiceCommand.message(to, who + ": " + written(p.packageName)), java.util.Collections.singletonList(heard), null, true);
    }

    /** {"INFO", "moto14:num", name}, or null. */
    static String[] parse(String t) {
        if (t.length() > 60 || !(t.contains("number") || t.contains("nembar") || t.endsWith(" no batao"))) return null;
        for (Pattern p : new Pattern[]{EN, HI, TE}) {
            Matcher m = p.matcher(t);
            if (!m.matches()) continue;
            String name = m.group(1) != null ? m.group(1) : m.groupCount() > 1 && m.group(2) != null ? m.group(2) : "";
            name = name.trim();
            if (name.isEmpty() || NOT_A_NAME.matcher(name).matches()) return null;
            return new String[]{"INFO", "moto14:num", name};
        }
        return null;
    }

    /** The spoken answer, read from the phone's contacts. */
    /** The contact whose number was read out, so "call him" and "message her" right after mean them; null when nobody was found. */
    static String person(Context c, String name) {
        AppMatcher.App p = Contacts.allowed(c) ? AppMatcher.matchName(name, Contacts.withNumbers(c)) : null;
        return p == null || p.label == null || p.label.trim().isEmpty() ? null : p.label.trim();
    }

    static String answer(Context c, String name) {
        if (!Contacts.allowed(c)) return "Boss, please allow contacts under Basics to get started in Jarvis setup so I can read numbers.";
        AppMatcher.App p = AppMatcher.matchName(name, Contacts.withNumbers(c));
        if (p == null) return "Boss, I couldn't find " + name + " in your contacts.";
        String who = p.label == null || p.label.trim().isEmpty() ? name : p.label.trim();
        return "Boss, " + who + "'s number is " + digits(p.packageName) + ".";
    }

    /** "+91 98765 43210" → "9 8 7 6 5, 4 3 2 1 0", so it is read digit by digit and not as one big number. */
    static String digits(String raw) {
        String d = raw == null ? "" : raw.replaceAll("[^0-9]", "");
        if (d.length() == 12 && d.startsWith("91")) d = d.substring(2);
        if (d.isEmpty()) return "not saved";
        StringBuilder b = new StringBuilder();
        int half = d.length() == 10 ? 5 : -1;
        for (int i = 0; i < d.length(); i++) {
            if (i > 0) b.append(i == half ? ", " : " ");
            b.append(d.charAt(i));
        }
        return b.toString();
    }
}
