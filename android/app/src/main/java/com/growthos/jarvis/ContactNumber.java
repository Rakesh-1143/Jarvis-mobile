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
    static String answer(Context c, String name) {
        if (!Contacts.allowed(c)) return "Boss, please allow contacts in Jarvis setup so I can read numbers.";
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
