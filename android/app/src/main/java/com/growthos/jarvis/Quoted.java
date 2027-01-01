package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;

/**
 * Words of somebody else inside what Jarvis says (a message he reads out), so that they can be heard in another voice. They
 * stand between two marks that nobody sees and no voice reads, with the name of who wrote them. Plain Java (VoicesTest).
 */
final class Quoted {
    private Quoted() { }

    /** Unicode's own marks around a piece of text from elsewhere, and one between the name and the words. */
    private static final char OPEN = '\u2068', CLOSE = '\u2069', NAME = '\u2063';

    /** who = the one whose words these are; null = Jarvis's own. */
    static final class Part {
        final String words, who;
        Part(String words, String who) { this.words = words; this.who = who; }
    }

    /** As who: the owner's own words (in a chat that is read out). */
    static final String OWNER = "";

    /** Somebody's words, marked as theirs. */
    static String by(String who, String words) { return words == null || words.isEmpty() ? "" : OPEN + plain(who == null ? "" : who) + NAME + plain(words) + CLOSE; }

    /** The text without the marks, for everything but the voices: the phone's own voice, captions, notes. */
    static String plain(String t) {
        if (t == null || t.indexOf(OPEN) < 0 && t.indexOf(CLOSE) < 0) return t;
        StringBuilder b = new StringBuilder();
        for (Part p : parts(t)) b.append(p.words);
        return b.toString();
    }

    static List<Part> parts(String t) {
        List<Part> out = new ArrayList<>();
        int at = 0;
        for (int open; (open = t.indexOf(OPEN, at)) >= 0; ) {
            int name = t.indexOf(NAME, open), close = t.indexOf(CLOSE, open);
            if (close < 0) close = t.length();
            if (open > at) out.add(new Part(t.substring(at, open), null));
            boolean named = name >= 0 && name < close;
            String words = t.substring(named ? name + 1 : open + 1, close);
            if (!words.isEmpty()) out.add(new Part(words, named ? t.substring(open + 1, name) : ""));
            at = Math.min(t.length(), close + 1);
        }
        if (at < t.length()) out.add(new Part(t.substring(at).replace(String.valueOf(CLOSE), ""), null));
        return out;
    }

    /** Who wrote it, from a notification's title: "Family: Ravi" and "Ravi (2 messages)" are both Ravi. */
    static String name(String title) {
        String t = Pattern.replaceAll(title, "\\s*\\(\\d+[^)]*\\)", "").trim();
        int group = t.lastIndexOf(": ");
        return group < 0 ? t : t.substring(group + 2).trim();
    }

    private static final Pattern WOMAN = Pattern.compile("\\b(?:amma|ammamma|nanamma|mom|mum|mummy|mother|maa|akka|chelli|didi|sister|sis|wife|aunty|auntie|pinni|attha|atthamma|vadina|bhabhi|dadi|nani|madam|mrs|miss)\\b"),
            MAN = Pattern.compile("\\b(?:nanna|dad|daddy|papa|father|anna|annayya|tammudu|bhai|bhaiya|brother|bro|husband|uncle|mama|mamayya|babai|tatayya|thatha|bava|sir|mr)\\b");

    /** The voice for somebody's words: always the same one for the same name, never Jarvis's own; for "Amma" a woman's, for "Nanna" a man's. */
    static String voice(String who, String jarvis) {
        String name = who.trim().toLowerCase(java.util.Locale.ROOT);
        boolean woman = WOMAN.matcher(name).find(), man = !woman && MAN.matcher(name).find();
        List<VoiceList.Voice> fit = new ArrayList<>();
        for (VoiceList.Voice v : VoiceList.ALL) if (!woman && !man || v.woman == woman) fit.add(v);
        int i = Math.floorMod(name.hashCode() * 31, fit.size());
        String id = fit.get(i).id;
        return id.equals(jarvis) ? fit.get((i + 1) % fit.size()).id : id;
    }
}
