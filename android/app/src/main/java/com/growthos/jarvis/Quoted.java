package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;

/**
 * Words of somebody else inside what Jarvis says (a message he reads out), so that they can be heard in another voice. They
 * stand between two marks that nobody sees and no voice reads, with the name of who wrote them. Plain Java (QuotedTest).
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

    /** The voice for somebody's words: always the same one for the same name, and never Jarvis's own. */
    static String voice(String who, String jarvis) {
        int n = VoiceList.ALL.size(), i = Math.floorMod(who.trim().toLowerCase(java.util.Locale.ROOT).hashCode() * 31, n);
        String id = VoiceList.ALL.get(i).id;
        return id.equals(jarvis) ? VoiceList.ALL.get((i + 1) % n).id : id;
    }
}
