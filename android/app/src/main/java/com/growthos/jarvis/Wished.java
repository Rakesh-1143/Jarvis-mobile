package com.growthos.jarvis;

import java.util.Locale;

/**
 * A wish said to Jarvis: "happy new year jarvis", "merry christmas", "naya saal mubarak". It went to the online AI, which without a
 * key only said that it didn't understand. Plain Java (WishedTest); the answer is spoken by {@link Daily12Jobs}.
 */
final class Wished {
    private Wished() { }

    private static final String[][] SAID = {
            {"happy new year(?: 20\\d\\d)?|na(?:ya|ye) saal (?:mubarak|(?:ki|ke) (?:shubh ?kaa?mna[a-z]*|badhai[a-z]*))(?: ho)?|(?:nut?h?ana|kotha) samvatsara?m? s(?:h)?ubh?a?a?kaa?n[a-z]*", "Happy New Year"},
            {"(?:merry|happy) (?:christmas|xmas)", "Merry Christmas"}, {"eid mubarak|happy eid", "Eid Mubarak"}, {"ramzan mubarak|ramadan mubarak|ramadan kareem", "Ramzan Mubarak"},
            {"happy (diwali|deepavali|holi|sankranti|makar sankranti|pongal|ugadi|onam|dasara|dussehra|vijayadashami|navratri|rakhi|raksha bandhan|independence day|republic day|ganesh chaturthi|vinayaka chavithi|janmashtami|krishnashtami|easter|baisakhi|lohri|karva chauth|women's day|friendship day)", null},
            {"(diwali|deepavali|holi|sankranti|pongal|ugadi|onam|dasara|dussehra) (?:mubarak(?: ho)?|(?:ki|ke) (?:shubh ?kaa?mna[a-z]*|badhai[a-z]*)|s(?:h)?ubh?a?a?kaa?n[a-z]*)", null}};

    /** The wish to give back ("Happy New Year"), or null when the sentence is none. */
    static String back(String t) {
        String w = Pattern.replaceFirst(Pattern.replaceFirst(t, "^(?:(?:hey|hi|hello) )?(?:jarvis )?(?:(?:(?:i |we )?wish(?:ing)? you|have) )?(?:an? )?(?:very )?", ""), "(?: (?:jarvis|boss|to you|too|dear|bro|ra|ji))+$", "");
        for (String[] f : SAID) {
            Matcher m = Pattern.compile("^(?:" + f[0] + ")$").matcher(w);
            if (!m.matches()) continue;
            if (f[1] != null) return f[1];
            StringBuilder name = new StringBuilder("Happy");
            for (String p : m.group(1).split(" ")) name.append(' ').append(p.substring(0, 1).toUpperCase(Locale.ROOT)).append(p.substring(1));
            return name.toString();
        }
        return null;
    }
}
