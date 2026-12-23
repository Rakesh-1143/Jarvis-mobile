package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "I kept my passport in the top drawer" is remembered like "remember that ...", so "where is my passport" finds it
 * ({@link Memory#recall}). Hindi and Telugu too: "maine passport drawer mein rakha hai", "mera passport kahan hai",
 * "nenu passport drawer lo pettanu". Only gives REMEMBER and RECALL commands, so secrets are still refused. Plain Java.
 */
final class KeptAt {
    private KeptAt() { }

    /** Not a thing to look for later: the phone has its own finder, orders are looked up in their app. */
    private static final String NOT = "(?!(?:phone|mobile|fone|order|orders|parcel|package|delivery|money|paisa|paise|trust|alarm|timer|volume|location|train|bus|cab|flight)\\b)";
    private static final String THING = "(" + NOT + "[a-z0-9' ]{2,40}?)";
    private static final Pattern EN = Pattern.compile("^i(?: have|'ve)?(?: just)? (?:kept|put|placed|stored|hid|hidden|left) (?:my|the) " + THING + " (?:in|inside|on|on top of|under|underneath|behind|beside|next to|near|with|at)"
            + " (?:the |my |a |our )[a-z0-9' ]{2,60}$");
    /** "I left the office at the usual time", "I put the phone on the charger": not places to look in. */
    private static final Pattern NOT_PLACE = Pattern.compile(".*\\b(?:charge|charger|charging|silent|vibrate|hold|speaker|time|morning|evening|night|afternoon|moment|market|sale|bet|stocks?|bank)$|^i(?: have|'ve)?(?: just)? left (?:my|the) (?:office|house|home|job|company|meeting|party|class|college|school|group)\\b.*");
    private static final Pattern HI = Pattern.compile("^(?:maine |mene )(?:apna |apni |apne |mera |meri |mere )?" + THING + " ([a-z0-9' ]{2,40}?) (mein|me|main|par|pe|ke andar|ke neeche|ke niche|ke paas|ke upar|ke peeche) (?:rakha|rakhi|rakhe|rakh diya|rakh di|rakh diye|chhoda|choda)(?: hai| hain| he)?$");
    private static final Pattern HI_WHERE = Pattern.compile("^(?:mera|meri|mere|humara|hamara) " + THING + " (?:kahan|kaha|kidhar) (?:hai|hain|he|rakha hai|rakhi hai|rakhe hain|rakha|rakhi)$|^maine (?:apna |apni |apne )?" + THING + " (?:kahan|kaha|kidhar) (?:rakha|rakhi|rakhe|rakh diya|rakh di)(?: hai| hain| tha| thi| the)?$");
    private static final Pattern HI_PARK = Pattern.compile("^(?:maine )?(?:apni |meri )?(?:gaadi|gadi|car|bike|scooty) (?:kahan|kaha|kidhar) (?:park ki|park kiya|park kari|khadi ki|lagayi)(?: hai| thi)?$|^(?:nenu )?(?:naa )?(?:car|bike|bandi|scooty) ekkada park (?:chesanu|chesaanu|chesa)$");
    private static final Pattern TE = Pattern.compile("^(?:nenu )(?:naa |na )?" + THING + " ([a-z0-9' ]{2,40}?) (lo|loni|meeda|mida|kinda|daggara|venaka) (?:pettanu|pettaanu|petta|petanu|unchanu)$");

    /** One quick look, so other sentences skip the rules above. */
    private static final Pattern MAYBE = Pattern.compile("^i\\b.*\\b(?:kept|put|placed|stored|hid|hidden|left)\\b|\\b(?:kahan?|kidhar|rakha|rakhi|rakhe|rakh|chhoda|choda|ekkada|pettanu|pettaanu|petta|petanu|unchanu)\\b");

    static String[] parse(String t) {
        if (!MAYBE.matcher(t).find()) return null;
        if (EN.matcher(t).matches()) return NOT_PLACE.matcher(t).matches() ? null : new String[]{"REMEMBER", "", t};
        if (HI_PARK.matcher(t).matches()) return new String[]{"RECALL", "parked", ""};
        Matcher m = HI_WHERE.matcher(t);
        if (m.matches()) return new String[]{"RECALL", (m.group(1) != null ? m.group(1) : m.group(2)).trim(), ""};
        m = HI.matcher(t);
        if (m.matches()) return new String[]{"REMEMBER", "", "I kept my " + m.group(1) + " " + place(m.group(3)) + " " + m.group(2)};
        m = TE.matcher(t);
        if (m.matches()) return new String[]{"REMEMBER", "", "I kept my " + m.group(1) + " " + place(m.group(3)) + " " + m.group(2)};
        return null;
    }

    /** "mein" / "lo" → "in", "ke neeche" / "kinda" → "under". */
    private static String place(String w) {
        switch (w) {
            case "par": case "pe": case "ke upar": case "meeda": case "mida": return "on";
            case "ke neeche": case "ke niche": case "kinda": return "under";
            case "ke paas": case "daggara": return "near";
            case "ke peeche": case "venaka": return "behind";
            default: return "in";
        }
    }
}
