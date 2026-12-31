package com.growthos.jarvis;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deleting notes: "delete the last note", "remove the note about milk", "note 2 delete karo", "mere saare notes hata do",
 * "chivari note teesey". Only "delete my notes" worked, and "note delete cheyyi" was saved as a note.
 * {@link NoteCommands} does it, after a yes. Plain Java (NoteWordsTest).
 */
final class NoteWords {
    private NoteWords() { }

    static final String ALL = "", LAST = "last";
    private static final String DELETE = "(?:delete|remove|erase|clear|trash|discard|scrap|cancel|get rid of|throw away)", THE = "(?:(?:the|my|that|this|a|one of my|mera|meri|mere|naa|na|nee|aa|ee|woh|wo|ye|yeh)\\s+)*+", OTHER = "(?!all\\b|(?:[a-z0-9]+ )*(?:voice|sticky|audio|video)\\b)";
    private static final String WHICH = "(last|latest|newest|recent|most recent|previous|aakh?ri|aakhiri|akh?iri|pichh?l[aei]|chivari|first|top|pehl[aei]|pahl[aei]|modati|second|doosr[aei]|dusr[aei]|rendo|third|teesr[aei]|tisr[aei]|moodo|mudo|fourth|fifth|oldest|\\d{1,2}(?:st|nd|rd|th)?)";
    private static final String DO = "(?:karo|kar\\s*do|karna|kariye|kar\\s+dijiye|kijiye|ch[ei]y*[iu]?|chey+andi|ches[ei]y*[iu]?)", GONE = "(?:(?:delete|remove|clear|erase)\\s+" + DO
            + "|hata+o|hata\\s*do|mita+o|mita\\s*do|t[ei]+s[ei]y+[iu]?|t[ei]+s[ei]y+andi|t[ei]+si\\s+v[ei]y+[iu]?|cher[iu]pey+[iu]?|cheripi\\s+v[ei]y+[iu]?)", KO = "(?:\\s+(?:ko|ni|nu))?";
    private static final String MADE = "(?:\\s+(?:that\\s+)?(?:i\\s+|you\\s+)?(?:just\\s+)?(?:made|took|taken|saved|wrote|added|noted))?";

    private static final Pattern ONE = Pattern.compile("^" + DELETE + "\\s+" + THE + "(?:" + WHICH + "\\s+)?note" + MADE + "$|^" + THE + "(?:" + WHICH + "\\s+)?note" + KO + "\\s+" + GONE + "$");
    private static final Pattern NUMBER = Pattern.compile("^" + DELETE + "\\s+" + THE + "note\\s+(?:number\\s+|no\\s+)?(\\d{1,2}|one|two|three|four|five)$|^note\\s+(?:number\\s+|no\\s+)?(\\d{1,2}|one|two|three|four|five)" + KO + "\\s+" + GONE + "$");
    private static final Pattern ABOUT = Pattern.compile("^" + DELETE + "\\s+" + THE + "notes?" + MADE + "\\s+(?:about|on|for|with|of|regarding|saying|that\\s+says|which\\s+says)\\s+(.+)$"
            + "|^" + DELETE + "\\s+" + THE + OTHER + "([a-z0-9 ]{2,40})\\s+note$|^" + THE + OTHER + "(?!(?:ek|oka)\\b)([a-z0-9 ]{2,40}?)(?:\\s+(?:wala|wali|ka|ki|gurinchi|gurinchina|ke\\s+baare\\s+(?:mein|me|ka)))?\\s+note" + KO + "\\s+" + GONE + "$");
    private static final Pattern EVERY = Pattern.compile("^" + DELETE + "\\s+(?:all\\s+)?(?:of\\s+)?" + THE + "notes$|^" + THE + "(?:(?:saare|sare|sab|sabhi|anni|motham)\\s+)?notes(?:\\s+(?:anni|sab|motham))?" + KO + "\\s+" + GONE + "$");
    /** "How many notes do I have": they are counted when they are read out. */
    private static final Pattern COUNT = Pattern.compile("^how\\s+many\\s+notes\\s+(?:do\\s+i\\s+have|are\\s+there|have\\s+i\\s+(?:saved|made))$|^(?:mere\\s+(?:paas\\s+)?)?kitne\\s+notes\\s+(?:hai|hain)$|^(?:naaku|naa|na|naku)\\s+enni\\s+notes\\s+unna[iy]+$");

    /** What a request to delete notes means: "last", "2", "about:milk" or "" for all of them; null for other words. t = plain small letters. */
    static String deleting(String t) {
        if (t == null || !t.contains("note")) return null;
        if (EVERY.matcher(t).matches()) return ALL;
        Matcher m = ONE.matcher(t);
        if (m.matches()) return which(m.group(1) != null ? m.group(1) : m.group(2));
        m = NUMBER.matcher(t);
        if (m.matches()) return which(m.group(1) != null ? m.group(1) : m.group(2));
        m = ABOUT.matcher(t);
        if (!m.matches()) return null;
        for (int g = 1; g <= 3; g++) if (m.group(g) != null) return "about:" + m.group(g).trim();
        return null;
    }

    static boolean counting(String t) { return t != null && COUNT.matcher(t).matches(); }

    /** Counted as they are read out: the newest is the first one. */
    private static String which(String word) {
        if (word == null || word.matches("last|latest|newest|recent|most recent|previous|aakh?ri|aakhiri|akh?iri|pichh?l.|chivari|first|top|pehl.|pahl.|modati|one|1st|0?1")) return LAST;
        if (word.equals("oldest")) return "oldest";
        String[] n = {"second|doosr.|dusr.|rendo|two", "third|teesr.|tisr.|moodo|mudo|three", "fourth|four", "fifth|five"};
        for (int i = 0; i < n.length; i++) if (word.matches(n[i])) return String.valueOf(i + 2);
        return String.valueOf(Integer.parseInt(word.replaceAll("\\D", "")));
    }

    /** The notes that are meant. all: newest first, {when, text}. */
    static List<String[]> pick(List<String[]> all, String which) {
        if (all.isEmpty() || which.isEmpty()) return all;
        if (which.startsWith("about:")) return Quick.findNotes(all, which.substring(6));
        int i = which.equals(LAST) ? 0 : which.equals("oldest") ? all.size() - 1 : Integer.parseInt(which) - 1;
        return i < 0 || i >= all.size() ? Collections.emptyList() : Arrays.asList(new String[][]{all.get(i)});
    }
}
