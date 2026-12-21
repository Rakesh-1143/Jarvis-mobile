package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cuts one sentence at the words that join jobs, in English and in Hindi / Telugu as people say them:
 * "torch on aur volume full karo", "wifi on karo phir alarm 6 baje lagao", "wifi on chesi 6 ki alarm pettu".
 * Each joining word is kept, so a job that carries the user's own words ("ravi ko message karo ki main aa raha hoon
 * aur khana lao") can be put back together exactly as it was said. Plain Java, unit-tested.
 */
final class ChainSplit {
    private ChainSplit() { }

    /** The English joins of {@link VoiceCommand#STEP_SPLIT}, plus Hindi "aur / phir / uske baad" and Telugu "chesi / mariyu". */
    static final Pattern JOIN = Pattern.compile(VoiceCommand.STEP_SPLIT.pattern()
            + "|\\s+(?:aur phir|aur fir|aur uske baad|uske baad|uske bad|phir|fir|aur|chesi tarvata|chesaka|chesi|mariyu)\\s+");

    private static final Pattern FIRST = Pattern.compile("^(?:first|firstly|first of all|pehle|pahle|sabse pehle|mundu|modata|modhata)\\s*,?\\s+");

    /** "first turn on wifi then open youtube", "pehle wifi on karo phir youtube kholo": "first" only orders the steps. */
    static String dropFirst(String t) { return t == null ? "" : FIRST.matcher(t).replaceFirst(""); }

    /** The parts (index 0, 2, 4 ...) and the joining words between them (index 1, 3 ...), exactly as said. */
    static List<String> split(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        Matcher m = JOIN.matcher(text);
        int from = 0;
        while (m.find()) {
            if (m.start() == m.end()) continue;
            out.add(text.substring(from, m.start()));
            out.add(m.group());
            from = m.end();
        }
        out.add(text.substring(from));
        return out;
    }

    /** "... on karo", "... band karo", "... off chey", "... on": one on/off said once at the end for every switch named. */
    private static final Pattern TAIL = Pattern.compile("^(?:turn |switch |put )?(.+?)\\s+(on|off|band|bandh|chalu|start|stop)(?:\\s+(?:karo|kar do|kardo|kar dena|chey|cheyyi|chesey|cheyi|please))?$");
    private static final Pattern LEAD_WORDS = Pattern.compile("^(?:the|my)\\s+");

    /**
     * "wifi aur bluetooth on karo", "torch aur wifi band karo", "turn wifi and bluetooth off", "wifi mariyu bluetooth on chey":
     * "turn on wifi and turn on bluetooth". Only when every thing named is a switch (wifi, bluetooth, torch, dnd...);
     * otherwise the words come back as they were.
     */
    static String shareTail(String text) {
        if (text == null) return null;
        Matcher m = TAIL.matcher(text);
        if (!m.matches()) return text;
        String w = m.group(2);
        String state = w.equals("on") || w.equals("chalu") || w.equals("start") ? "on" : "off";
        List<String> pieces = split(m.group(1));
        if (pieces.size() < 3) return text;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < pieces.size(); i += 2) {
            String thing = LEAD_WORDS.matcher(pieces.get(i).trim()).replaceFirst("");
            if (thing.isEmpty() || thing.split(" ").length > 2) return text;
            String job = "turn " + state + " " + thing;
            VoiceCommand c = VoiceCommand.parse(job);
            boolean sw = c.type == VoiceCommand.Type.TOGGLE || c.type == VoiceCommand.Type.TORCH || c.type == VoiceCommand.Type.DND;
            if (!sw || c.loose) return text;
            if (out.length() > 0) out.append(" and ");
            out.append(job);
        }
        return out.toString();
    }

    /** "a" + " aur " + "b": the words put back together, the joining word as it was said (", " stays ", "). */
    static String join(String before, String sep, String after) {
        String s = sep == null || sep.trim().isEmpty() ? " and " : sep;
        if (!s.startsWith(",") && !s.startsWith(" ")) s = " " + s;
        if (!s.endsWith(" ")) s = s + " ";
        return before + s + after;
    }
}
