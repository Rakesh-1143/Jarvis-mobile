package com.growthos.jarvis;

import java.util.regex.Pattern;

/**
 * Turns a reply into what text-to-speech should actually say: no markdown symbols, emoji, web addresses
 * or code read out letter by letter, and very long answers cut to their first sentences. Also tells which
 * script (Hindi/Devanagari, Telugu or Latin) a reply is written in, so the right voice can read it.
 * Plain Java, so it is unit-tested.
 */
final class SayClean {
    private SayClean() { }

    private static final Pattern CODE_BLOCK = Pattern.compile("```[\\s\\S]*?(?:```|$)");
    private static final Pattern LINK = Pattern.compile("!?\\[([^\\]]*)\\]\\([^)]*\\)");
    private static final Pattern URL = Pattern.compile("(?i)\\b(?:https?://|www\\.)[^\\s)\\]]+");
    private static final Pattern BULLET = Pattern.compile("(?m)^[ \\t]*(?:[-*+\u2022]|\\d{1,2}[.)])[ \\t]+");
    private static final Pattern HEADING = Pattern.compile("(?m)^[ \\t]*#{1,6}[ \\t]*");
    private static final Pattern QUOTE = Pattern.compile("(?m)^[ \\t]*>+[ \\t]?");
    private static final Pattern RULE = Pattern.compile("(?m)^[ \\t]*(?:[-*_=][ \\t]*){3,}$");
    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[.!?\u0964])\\s+");

    /** Spoken after a reply that was cut short because the full text is on a screen. */
    static final String REST_ON_SCREEN = "The rest is on screen.";
    /** Spoken after a reply that was cut short where nothing shows it. */
    static final String REST_TOO_LONG = "That's the short version.";

    /** Removes markdown, emoji, links and code so the voice reads only words. Never returns null. */
    static String clean(String text) {
        if (text == null) return "";
        String t = text.replace("\r", "");
        t = CODE_BLOCK.matcher(t).replaceAll(". I've left out the code. ");
        t = LINK.matcher(t).replaceAll("$1");
        t = URL.matcher(t).replaceAll("a link");
        t = RULE.matcher(t).replaceAll("");
        t = HEADING.matcher(t).replaceAll("");
        t = QUOTE.matcher(t).replaceAll("");
        t = BULLET.matcher(t).replaceAll("");
        // Each line of a list or table is its own sentence, so the voice pauses between them.
        StringBuilder lines = new StringBuilder();
        for (String line : t.split("\n")) {
            String l = line.replace('|', ',').replaceAll("^[\\s,]+|[\\s,]+$", "").trim();
            if (l.isEmpty() || l.matches("[,:\\-\\s]+")) continue;
            if (lines.length() > 0) {
                char last = lines.charAt(lines.length() - 1);
                if (".!?:;,\u0964".indexOf(last) < 0) lines.append('.');
                lines.append(' ');
            }
            lines.append(l);
        }
        t = lines.toString();
        t = t.replaceAll("(?<=\\d)[ \t]*\\*[ \t]*(?=\\d)", " times "); // "3 * 4 = 12" is maths, not markdown
        t = t.replace("`", "").replaceAll("\\*+|~~|(?<![\\p{L}\\p{N}])_+|_+(?![\\p{L}\\p{N}])", "").replace("#", "");
        t = noEmoji(t);
        t = t.replace("\u00b0C", " degrees").replace("\u00b0", " degrees");
        t = t.replaceAll("\\s+([.,!?;:])", "$1").replaceAll("([.!?])[.]+", "$1").replaceAll("\\s+", " ").trim();
        if (t.startsWith(".")) t = t.substring(1).trim();
        return t;
    }

    /** Drops emoji and pictographs (and the joiners/variation marks that glue them), keeping letters of every script. */
    static String noEmoji(String t) {
        StringBuilder out = new StringBuilder(t.length());
        boolean afterEmoji = false;
        for (int i = 0; i < t.length(); ) {
            int cp = t.codePointAt(i);
            i += Character.charCount(cp);
            if (isEmoji(cp)) { afterEmoji = true; if (out.length() > 0 && out.charAt(out.length() - 1) != ' ') out.append(' '); continue; }
            if (cp == 0xFE0F || cp == 0xFE0E || cp == 0x20E3 || (afterEmoji && cp == 0x200D)) continue;
            afterEmoji = false;
            out.appendCodePoint(cp);
        }
        return out.toString();
    }

    private static boolean isEmoji(int cp) {
        if (cp >= 0x1F000 && cp <= 0x1FAFF) return true;   // emoji, flags, pictographs, skin tones
        if (cp >= 0x2600 && cp <= 0x27BF) return true;     // misc symbols, dingbats (sun, check marks)
        if (cp >= 0x2B00 && cp <= 0x2BFF) return true;     // stars, arrows
        if (cp >= 0x2190 && cp <= 0x21FF) return true;     // arrows
        return cp >= 0x2300 && cp <= 0x23FF;               // clocks, hourglass, play buttons
    }

    /**
     * Cuts a long reply to its first few sentences (at most maxSentences and about maxChars), adding tail
     * when something was left out. Short replies come back unchanged.
     */
    static String shorten(String text, int maxSentences, int maxChars, String tail) {
        if (text == null) return "";
        String t = text.trim();
        if (t.length() <= maxChars) return t;
        String[] parts = SENTENCE_END.split(t);
        StringBuilder out = new StringBuilder();
        int n = 0;
        for (String p : parts) {
            if (n >= maxSentences) break;
            if (n > 0 && out.length() + 1 + p.length() > maxChars) break;
            if (out.length() > 0) out.append(' ');
            out.append(p);
            n++;
        }
        if (out.length() > maxChars) {
            // One very long sentence: cut at a word boundary.
            int cut = out.lastIndexOf(" ", maxChars);
            out.setLength(cut > maxChars / 2 ? cut : maxChars);
            String s = out.toString().replaceAll("[\\s,;:\\-]+$", "");
            out.setLength(0);
            out.append(s).append('.');
        }
        if (out.length() >= t.length()) return t;
        return tail == null || tail.isEmpty() ? out.toString() : out + " " + tail;
    }

    /** For the in-app voice: the chat shows the full answer, so speak only the first 3 sentences. */
    static String forScreenReply(String text) { return shorten(clean(text), 3, 350, REST_ON_SCREEN); }

    /** For the wake-word voice: nothing may show the answer, so only really long ones are cut. */
    static String forVoiceOnly(String text) { return shorten(clean(text), 12, 900, REST_TOO_LONG); }

    /** "hi" for Devanagari text, "te" for Telugu text, null for Latin (English, Hinglish) or no letters. */
    static String scriptLanguage(String text) {
        if (text == null) return null;
        int dev = 0, tel = 0, latin = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 0x0900 && c <= 0x097F) dev++;
            else if (c >= 0x0C00 && c <= 0x0C7F) tel++;
            else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) latin++;
        }
        // Indic letters are about one per sound; English words are longer, so weigh them alike.
        if (dev > 0 && dev >= tel && dev * 2 >= latin) return "hi";
        if (tel > 0 && tel * 2 >= latin) return "te";
        return null;
    }

    /**
     * Language tag for the voice: the text's own script wins (Hindi or Telugu letters need that voice),
     * otherwise the language the caller asked for, otherwise Indian English.
     */
    static String voiceTag(String text, String requested) {
        String script = scriptLanguage(text);
        if (script != null) return script + "-IN";
        return requested == null || requested.trim().isEmpty() ? "en-IN" : requested.trim();
    }

    /** Name of the language for a code from {@link #scriptLanguage}. */
    static String languageName(String code) { return "te".equals(code) ? "Telugu" : "hi".equals(code) ? "Hindi" : "English"; }

    /** What to say when the phone has no voice for the reply's language. */
    static String noVoiceNote(String code, boolean onScreen) {
        String name = languageName(code);
        return onScreen ? "I answered in " + name + " on screen, but this phone has no " + name + " voice installed."
                : "I have an answer in " + name + ", but this phone has no " + name + " voice. You can add one in the phone's text-to-speech settings.";
    }
}
