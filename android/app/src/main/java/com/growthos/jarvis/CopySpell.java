package com.growthos.jarvis;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;

/**
 * Writes what Jarvis says the way the copied voice ({@link CopyModel}) says it best: numbers in words, plain marks, one sentence
 * at a time, and English in the letters of an Indian language ("ఓపెన్ ద డోర్"). The voice keeps its owner's sound and accent much
 * better that way than with Latin letters. 118,000 English words, Indian names, places and apps come from a list made by
 * voice-copy/spell.py; a word that is not in it is read the way Indian words are written in Latin letters. Plain Java (CopyVoiceTest).
 */
final class CopySpell {
    /** The list: "word, tab, how it is written" in each line, in the order of the letters. It stays in the file, not in memory. */
    private final ByteBuffer list;

    CopySpell(File f) throws IOException {
        try (RandomAccessFile r = new RandomAccessFile(f, "r"); FileChannel c = r.getChannel()) { list = c.map(FileChannel.MapMode.READ_ONLY, 0, c.size()); }
    }

    CopySpell(ByteBuffer list) { this.list = list; }

    /** One piece of what Jarvis says ({@link VoiceWords#pieces}) as the voice reads it. language = "te", "hi" or "en". */
    String ready(String piece, String language) {
        String t = latin(piece);
        t = Pattern.replaceAll(t, "(?i)\\ba/c\\b", "account", "(?<=\\w)/(?=(?:month|day|year|hour|week|night|person|kg|km|litre|min|sec)\\b)", " per ",
                "(?<![A-Za-z])[Xx*]{2,}(?=\\d)", " ", "(?<=[A-Za-z])(?=\\d)|(?<=\\d)(?=(?:[GDPXx]|HP|W)\\b)", " "); // "XX1234", "G31", "5G", "1.5x"
        t = language.equals("te") ? SayTelugu.numbers(t) : language.equals("hi") ? SayNumbers.hindi(t) : SayNumbers.words(t);
        t = marks(t, language);
        boolean loud = loud(t);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < t.length(); ) {
            int from = i;
            while (i < t.length() && (letter(t.charAt(i)) || i > from && t.charAt(i) == '\'' && i + 1 < t.length() && letter(t.charAt(i + 1)))) i++;
            if (i == from) { out.append(t.charAt(i++)); continue; }
            String w = word(t.substring(from, i), loud);
            out.append(language.equals("hi") ? hindi(w) : w);
        }
        return Pattern.replaceAll(out.toString(), "(?<![\\u0c00-\\u0c7f])ద (?=[అ-ఔ])", "ది "); // "the email"
    }

    /** The most steps of 80 ms a sentence can take: a voice that lost its way is stopped there. */
    static int longest(String ready) {
        int commas = 0;
        for (int i = 0; i < ready.length(); i++) if (ready.charAt(i) == ',') commas++;
        return 40 + 5 * beats(ready) + 6 * commas;
    }

    /** About how many syllables it has: letters that are or have a vowel (Telugu, Hindi), or groups of vowels (Latin). */
    static int beats(String t) {
        int n = 1;
        boolean vowel = false;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i), then = i + 1 < t.length() ? t.charAt(i + 1) : ' ';
            if ((c >= 0x0C05 && c <= 0x0C39 || c >= 0x0905 && c <= 0x0939) && then != '\u0c4d' && then != '\u094d') n++;
            boolean v = "aeiouyAEIOUY".indexOf(c) >= 0;
            if (v && !vowel) n++;
            vowel = v;
        }
        return n;
    }

    private static boolean letter(char c) { return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z'; }

    /** "Café" is "Cafe"; the letters of Indian languages stay as they are. */
    private static String latin(String t) {
        StringBuilder b = new StringBuilder(t.length());
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c >= 0x00C0 && c <= 0x024F) b.append(Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD).charAt(0));
            else if (c != '\u200c' && c != '\u200d' && c != '\u200b' && c != '\ufeff') b.append(c);
        }
        return b.toString();
    }

    /** One sentence with only the marks the voice knows: what ends a sentence in the middle becomes a comma. */
    private static String marks(String t, String language) {
        StringBuilder b = new StringBuilder(t.length() + 8);
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i), before = i > 0 ? t.charAt(i - 1) : ' ', then = i + 1 < t.length() ? t.charAt(i + 1) : ' ';
            switch (c) {
                case '‘': case '’': case '´': case '`': b.append('\''); break;
                case '\'': if (letter(before) && letter(then)) b.append(c); break; // "don't", not a quote
                case '"': case '“': case '”': case '«': case '»': case '*': break;
                case '(': case '[': case '{': case ')': case ']': case '}': case ':': case ';': case '–': case '—': case '…': case '|': case '\n': b.append(", "); break;
                case '-': case '‑': case '−': b.append(before == ' ' || then == ' ' ? ", " : " "); break;
                case '_': case '/': case '\\': case '#': case '<': case '>': case '~': case '^': case '→': case '←': b.append(' '); break;
                case '+': b.append(language.equals("te") ? " ప్లస్ " : " plus "); break;
                case '=': b.append(language.equals("te") ? " ఈక్వల్స్ " : " equals "); break;
                case '&': b.append(" and "); break;
                case '@': b.append(" at "); break;
                case '%': b.append(" percent "); break;
                case '₹': b.append(" rupees "); break;
                case '॥': b.append('।'); break;
                case '.': case '!': case '?': case '।': b.append(c).append(then == ' ' || i + 1 == t.length() ? "" : " "); break;
                default: b.append(c);
            }
        }
        t = b.toString();
        int last = t.length();
        while (last > 0 && " ,.!?।'".indexOf(t.charAt(last - 1)) >= 0) last--;
        char end = '.';
        for (int i = last; i < t.length(); i++) if ("!?।".indexOf(t.charAt(i)) >= 0) { end = t.charAt(i); break; }
        StringBuilder out = new StringBuilder();
        boolean space = false, comma = false;
        for (int i = 0; i < last; i++) {
            char c = t.charAt(i);
            if (".!?।,".indexOf(c) >= 0) comma = out.length() > 0;
            else if (c == ' ' || c == '\t') space = out.length() > 0;
            else {
                if (comma) out.append(", "); else if (space) out.append(' ');
                comma = space = false;
                out.append(c);
            }
        }
        return out.append(end).toString();
    }

    /** All in capitals, as some banks write: then they are no short forms. */
    private static boolean loud(String t) {
        int big = 0, all = 0;
        for (String w : t.split(" ")) {
            if (w.length() < 2 || !letter(w.charAt(0))) continue;
            all++;
            if (w.equals(w.toUpperCase(Locale.ROOT))) big++;
        }
        return all > 3 && big * 3 > all * 2;
    }

    // ---- One English word ----

    private static final String[] NAMES = "ఏ బీ సీ డీ ఈ ఎఫ్ జీ హెచ్ ఐ జే కే ఎల్ ఎం ఎన్ ఓ పీ క్యూ ఆర్ ఎస్ టీ యూ వీ డబ్ల్యూ ఎక్స్ వై ज़ెడ్".split(" ");
    /** Short words that stay words in capital letters. "US" and "IT" do not: those are a country and a trade. */
    private static final Set<String> SMALL = Set.of("ok", "no", "yes", "go", "to", "on", "off", "not", "new", "you", "all", "the", "and", "sir", "is", "in", "at", "my", "me", "we", "he", "so", "do", "by", "be", "or", "of", "if", "an", "oh", "hi", "hey", "now", "any", "for", "are", "was", "has", "out", "up", "mom", "dad", "why", "how", "who", "one", "two", "ten");
    private static final String[][] ENDINGS = {{"'s", "స్"}, {"'ll", "ల్"}, {"'re", " ఆర్"}, {"'ve", "వ్"}, {"'d", "డ్"}, {"'m", "మ్"}};

    String word(String w, boolean loud) {
        String l = w.toLowerCase(Locale.ROOT), known = find(l);
        boolean capitals = w.length() > 1 && w.length() < 6 && !loud && w.equals(w.toUpperCase(Locale.ROOT)) && l.indexOf('\'') < 0;
        if (capitals && !SMALL.contains(l) && (known == null || w.length() < 4)) return letters(l);
        if (known != null) return known;
        for (String[] e : ENDINGS) {
            if (!l.endsWith(e[0])) continue;
            return word(w.substring(0, w.length() - e[0].length()), loud) + e[1];
        }
        // "PhonePe", "iPhone", "JioTV": each part by itself.
        for (int i = 1; i < w.length(); i++) if (Character.isUpperCase(w.charAt(i)) && Character.isLowerCase(w.charAt(i - 1))) return word(w.substring(0, i), loud) + " " + word(w.substring(i), loud);
        for (String many : new String[]{"es", "s"}) {
            String one = l.endsWith(many) && l.length() > many.length() + 2 ? find(l.substring(0, l.length() - many.length())) : null;
            if (one != null) return many.equals("es") && one.endsWith("్") ? one.substring(0, one.length() - 1) + "ెస్" : one + "స్";
        }
        return sounds(l);
    }

    private static String letters(String l) {
        StringBuilder b = new StringBuilder();
        for (char c : l.toCharArray()) if (c >= 'a' && c <= 'z') b.append(NAMES[c - 'a']);
        return b.toString();
    }

    /** How the list writes a word, or null. */
    String find(String word) {
        byte[] w = word.getBytes(StandardCharsets.UTF_8);
        int low = 0, high = list.limit();
        while (low < high) {
            int at = (low + high) >>> 1;
            while (at > low && list.get(at - 1) != '\n') at--; // the beginning of this line
            int k = 0;
            while (k < w.length && list.get(at + k) == w[k]) k++;
            byte there = list.get(at + k);
            if (k == w.length && there == '\t') {
                int from = at + k + 1, to = from;
                while (to < list.limit() && list.get(to) != '\n') to++;
                byte[] b = new byte[to - from];
                for (int i = 0; i < b.length; i++) b[i] = list.get(from + i);
                return new String(b, StandardCharsets.UTF_8);
            }
            if (k == w.length || there > w[k]) high = at; // the line comes after the word
            else { while (at < high && list.get(at) != '\n') at++; low = at + 1; }
        }
        return null;
    }

    private static final String[][] CONSONANTS = {{"ksh", "క్ష"}, {"chh", "ఛ"}, {"ch", "చ"}, {"sh", "ష"}, {"th", "త"}, {"dh", "ధ"}, {"bh", "భ"}, {"kh", "ఖ"}, {"gh", "ఘ"}, {"ph", "ఫ"}, {"jh", "ఝ"}, {"ck", "క"}, {"tt", "ట్ట"}, {"qu", "క్వ"}, {"x", "క్స"},
            {"b", "బ"}, {"c", "క"}, {"d", "ద"}, {"f", "ఫ"}, {"g", "గ"}, {"h", "హ"}, {"j", "జ"}, {"k", "క"}, {"l", "ల"}, {"m", "మ"}, {"n", "న"}, {"p", "ప"}, {"q", "క"}, {"r", "ర"}, {"s", "స"}, {"t", "త"}, {"v", "వ"}, {"w", "వ"}, {"y", "య"}, {"z", "ज़"}};
    /** Latin, on its own, after a consonant. "e" and "o" are long, but short before two consonants ("Venkat", "Mohan"). */
    private static final String[][] VOWELS = {{"aa", "ఆ", "ా"}, {"ee", "ఈ", "ీ"}, {"ii", "ఈ", "ీ"}, {"oo", "ఊ", "ూ"}, {"uu", "ఊ", "ూ"}, {"ai", "ఐ", "ై"}, {"au", "ఔ", "ౌ"}, {"ou", "ఔ", "ౌ"}, {"ey", "ఏ", "ే"}, {"ea", "ఈ", "ీ"},
            {"a", "అ", ""}, {"i", "ఇ", "ి"}, {"u", "ఉ", "ు"}, {"e", "ఏ", "ే"}, {"o", "ఓ", "ో"}};

    /** A word that is in no list, most often an Indian name, read as Indian words are written in Latin letters: "Venkatesh" is "వెంకతేష్". */
    static String sounds(String w) {
        if (w.length() > 3 && (w.startsWith("sri") || w.startsWith("shri"))) return "శ్రీ" + sounds(w.substring(w.indexOf('i') + 1));
        StringBuilder o = new StringBuilder();
        boolean open = false; // a consonant that waits for its vowel
        for (int i = 0; i < w.length(); ) {
            String[] v = at(VOWELS, w, i);
            if (v == null && w.charAt(i) == 'y' && open && (i + 1 == w.length() || at(VOWELS, w, i + 1) == null)) v = new String[]{"y", "ఇ", "ి"}; // "Reddy"
            if (v != null) {
                int next = i + v[0].length();
                boolean brief = (v[0].equals("e") || v[0].equals("o")) && two(w, next);
                if (open) o.setLength(o.length() - 1);
                o.append(!open ? brief ? v[0].equals("e") ? "ఎ" : "ఒ" : v[1] : brief ? v[0].equals("e") ? "ె" : "ొ" : v[2]);
                open = false;
                i = next;
                continue;
            }
            String[] c = at(CONSONANTS, w, i);
            if (c == null) { i++; continue; }
            int next = i + c[0].length();
            String l = c[1];
            char then = next < w.length() ? w.charAt(next) : ' ';
            if (c[0].equals("c") && (then == 'e' || then == 'i' || then == 'y')) l = "స";
            if (!open && o.length() > 0 && (c[0].equals("n") && "kgcjtd".indexOf(then) >= 0 || c[0].equals("m") && "pb".indexOf(then) >= 0)) { o.append("ం"); i = next; continue; }
            o.append(l).append('్');
            open = true;
            i = next;
        }
        return o.toString();
    }

    private static String[] at(String[][] table, String w, int i) { for (String[] r : table) if (w.startsWith(r[0], i)) return r; return null; }

    /** Two consonants come next: "nk", "ll"; but "sh" and "th" are one. */
    private static boolean two(String w, int i) {
        String[] c = at(CONSONANTS, w, i);
        return c != null && (c[0].equals("tt") || c[0].equals("ksh") || i + c[0].length() < w.length() && at(CONSONANTS, w, i + c[0].length()) != null);
    }

    /** Telugu letters as Hindi ones, for an English word in a Hindi sentence: "ఫోన్" is "फोन". */
    static String hindi(String telugu) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < telugu.length(); i++) {
            char c = telugu.charAt(i);
            char then = i + 1 < telugu.length() ? telugu.charAt(i + 1) : ' ', later = i + 2 < telugu.length() ? telugu.charAt(i + 2) : ' ';
            if (c == '్' && then == 'య' && later == 'ా' && i + 3 < telugu.length() && telugu.charAt(i + 3) != ' ') { b.append('ै'); i += 2; continue; } // "క్యాన్" is "कैन"
            if (c == 'అ' && telugu.startsWith("అ్యా", i)) { b.append('ऐ'); i += 3; continue; } // "అ్యాప్" is "ऐप"
            if (c == '్' && (then == ' ' || i + 1 == telugu.length())) continue; // Hindi ends a word without it
            switch (c) {
                case 'ఎ': b.append('ए'); break;
                case 'ఒ': b.append('ओ'); break;
                case 'ె': b.append('े'); break;
                case 'ొ': b.append('ो'); break;
                case 'ఛ': b.append(i > 1 && telugu.charAt(i - 2) == 'చ' ? 'छ' : 'च'); break; // "चार्ज", but "अच्छा"
                default: b.append(c >= 0x0C00 && c < 0x0C80 ? (char) (c - 0x0300) : c);
            }
        }
        return b.toString();
    }
}
