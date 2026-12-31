package com.growthos.jarvis;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Telugu written in Telugu script ("అమ్మ కి కాల్ చెయ్యి", "వైఫై ఆన్ చెయ్యి", or mixed: "wifi ఆన్ చెయ్యి") turned into
 * the Latin Telugu the parser already reads ("amma ki call cheyyi", "wifi on cheyyi"). The phone's recognizer set to
 * Telugu writes in Telugu script, so commands said that way must work like the same words in Latin letters.
 * <p>
 * English words written in Telugu script ("కాల్", "వాల్యూమ్") come from a word list, since they can't be spelled back
 * by rule; other words are spelled letter by letter the usual Latin way ("చెయ్యి" is "cheyyi", "పంపు" is "pampu",
 * "తగ్గించు" is "tagginchu"). Each word becomes one Latin word, so a message's own words go back in the script they
 * were said in ({@link #original}), as {@link HindiScript} does for Devanagari. Plain Java (unit-tested).
 */
final class TeluguScript {
    private TeluguScript() { }

    private static final Map<String, String> WORDS = new HashMap<>();
    private static void w(String latin, String... tel) { for (String t : tel) WORDS.put(clean(t), latin); }
    static {
        w("loud", "లౌడ్"); w("kotha", "కొత్త"); w("reminders", "రిమైండర్లు", "రిమైండర్స్", "రిమైండర్‌లు"); w("nee", "నీ"); w("hindi", "హిందీ"); w("telugu", "తెలుగు"); w("english", "ఇంగ్లీష్", "ఇంగ్లిష్", "ఆంగ్లం"); w("chesanu", "చేశాను", "చేశా"); w("chesara", "చేశారా"); w("chesaru", "చేశారు"); w("chesadu", "చేశాడు"); w("chesava", "చేశావా"); w("chesindi", "చేసింది");
        w("weekend", "వీకెండ్", "వీకెండు"); w("january", "జనవరి"); w("february", "ఫిబ్రవరి"); w("march", "మార్చి", "మార్చ్"); w("april", "ఏప్రిల్", "ఎప్రిల్"); w("may", "మే"); w("june", "జూన్"); w("july", "జూలై", "జులై"); w("august", "ఆగస్టు", "ఆగష్టు", "ఆగస్ట్"); w("september", "సెప్టెంబర్", "సెప్టెంబరు");
        w("october", "అక్టోబర్", "అక్టోబరు"); w("november", "నవంబర్", "నవంబరు"); w("december", "డిసెంబర్", "డిసెంబరు"); w("rate", "రేట్", "రేటు");
        w("bunk", "బంక్", "బంకు"); w("shot", "షాట్");
        // English words written in Telugu script
        w("call", "కాల్", "కాల్ల్", "కోల్"); w("calls", "కాల్స్"); w("phone", "ఫోన్", "ఫోను"); w("message", "సందేశం", "సందేశము", "సందేశాన్ని", "మెసేజ్", "మెస్సేజ్", "మెసేజి", "మెసెజ్");
        w("messages", "సందేశాలు", "మెసేజ్లు", "మెసేజెస్"); w("whatsapp", "వాట్సాప్", "వాట్సప్", "వాట్సాప్ప్", "వాట్స్ యాప్"); w("video", "వీడియో", "విడియో");
        w("alarm", "అలారం", "అలారమ్", "అలారాం", "అలార్మ్"); w("timer", "టైమర్"); w("timeout", "టైమౌట్", "టైమ్‌అవుట్", "టైమవుట్"); w("out", "అవుట్", "ఔట్"); w("reminder", "రిమైండర్"); w("wifi", "వైఫై", "వై-ఫై", "వైఫ్", "వైపై");
        w("bluetooth", "బ్లూటూత్", "బ్లూటూతు", "బ్లూటుత్"); w("torch", "టార్చ్", "టార్చి", "టార్చ్లైట్"); w("flashlight", "ఫ్లాష్లైట్"); w("flash", "ఫ్లాష్");
        w("light", "లైట్"); w("on", "ఆన్"); w("off", "ఆఫ్"); w("mobile", "మొబైల్"); w("data", "డేటా", "డాటా"); w("hotspot", "హాట్స్పాట్");
        w("volume", "వాల్యూమ్", "వాల్యూం", "వాల్యుమ్", "వాల్యూమ్ని"); w("sound", "సౌండ్", "సౌండు"); w("brightness", "బ్రైట్నెస్");
        w("youtube", "యూట్యూబ్", "యుట్యూబ్", "యూట్యుబ్"); w("open", "ఓపెన్", "ఓపన్"); w("camera", "కెమెరా", "కెమేరా", "కామెరా");
        w("instagram", "ఇన్స్టాగ్రామ్", "ఇన్స్టాగ్రాం"); w("insta", "ఇన్స్టా"); w("scroll", "స్క్రోల్"); w("home", "హోమ్", "హోం");
        w("settings", "సెట్టింగ్స్", "సెట్టింగ్", "సెట్టింగులు"); w("click", "క్లిక్"); w("screenshot", "స్క్రీన్షాట్"); w("screen", "స్క్రీన్");
        w("photo", "ఫోటో", "ఫొటో"); w("selfie", "సెల్ఫీ"); w("lock", "లాక్"); w("time", "టైం", "టైమ్"); w("battery", "బ్యాటరీ", "బ్యాటరి");
        w("charging", "చార్జింగ్", "ఛార్జింగ్"); w("good", "గుడ్"); w("morning", "మార్నింగ్"); w("night", "నైట్"); w("office", "ఆఫీస్", "ఆఫీసు");
        w("search", "సెర్చ్"); w("google", "గూగుల్"); w("tap", "ట్యాప్", "టాప్"); w("next", "నెక్స్ట్"); w("back", "బ్యాక్");
        w("location", "లొకేషన్", "లోకేషన్"); w("silent", "సైలెంట్"); w("vibrate", "వైబ్రేట్"); w("mute", "మ్యూట్"); w("full", "ఫుల్");
        w("set", "సెట్"); w("play", "ప్లే"); w("pause", "పాజ్"); w("stop", "స్టాప్"); w("song", "సాంగ్"); w("songs", "సాంగ్స్");
        w("music", "మ్యూజిక్"); w("spotify", "స్పాటిఫై"); w("chrome", "క్రోమ్"); w("gmail", "జీమెయిల్"); w("gallery", "గ్యాలరీ");
        w("text", "టెక్స్ట్"); w("sms", "ఎస్ఎంఎస్"); w("ok", "ఓకే", "ఓకె"); w("please", "ప్లీజ్"); w("jarvis", "జార్విస్"); w("number", "నంబర్", "నెంబర్");
        w("hi", "హాయ్"); w("hello", "హలో"); w("bye", "బై"); w("minutes", "మినిట్స్"); w("seconds", "సెకండ్స్", "సెకన్లు"); w("date", "డేట్");
        w("weather", "వెదర్"); w("reply", "రిప్లై"); w("send", "సెండ్"); w("type", "టైప్"); w("mode", "మోడ్"); w("flight", "ఫ్లైట్");
        w("notifications", "నోటిఫికేషన్స్", "నోటిఫికేషన్లు"); w("late", "లేట్"); w("meeting", "మీటింగ్"); w("cancel", "క్యాన్సిల్", "కాన్సిల్");
        w("rupees", "రూపీస్"); w("dark", "డార్క్"); w("maps", "మ్యాప్స్"); w("map", "మ్యాప్"); w("telugu", "తెలుగు"); w("recipe", "రెసిపీ");
        w("delete", "డిలీట్"); w("share", "షేర్"); w("copy", "కాపీ"); w("paste", "పేస్ట్"); w("list", "లిస్ట్"); w("note", "నోట్");
        // Telugu words whose usual Latin spelling the letters don't give
        w("eeroju", "ఈరోజు", "ఈ రోజు"); w("ivala", "ఇవాళ", "ఇవ్వాళ"); w("enti", "ఏంటి", "ఎంటి"); w("entha", "ఎంత");
    }

    private static boolean tel(int cp) { return cp >= 0x0C00 && cp <= 0x0C7F; }

    /** True when the words hold any Telugu letter. */
    static boolean has(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) if (tel(s.charAt(i))) return true;
        return false;
    }

    /** The words in Latin letters (the same words when there is no Telugu script). */
    static String latin(String s) {
        return has(s) ? String.join(" ", words(s, spans(s))) : s;
    }

    /** Each word of a sentence in Latin letters. */
    private static String[] words(String s, List<int[]> at) {
        String[] own = new String[at.size()], latin = new String[own.length];
        for (int i = 0; i < own.length; i++) {
            own[i] = s.substring(at.get(i)[0], at.get(i)[1]);
            latin[i] = word(own[i]);
        }
        return NativeEnglish.inOrder(own, latin);
    }

    /**
     * {@link #latin} with the commas kept after their words ("వైఫై ఆన్ చెయ్యి, బ్లూటూత్ ఆఫ్ చెయ్యి" is
     * "wifi on cheyyi, bluetooth off cheyyi"), for splitting a sentence into steps the way the Latin words split.
     */
    static String latinSteps(String s) {
        if (!has(s) || s.indexOf(',') < 0) return latin(s);
        StringBuilder b = new StringBuilder();
        List<int[]> sp = spans(s);
        String[] latin = words(s, sp);
        for (int i = 0; i < sp.size(); i++) {
            int[] w = sp.get(i);
            b.append(b.length() == 0 ? "" : " ").append(latin[i]);
            int next = i + 1 < sp.size() ? sp.get(i + 1)[0] : s.length();
            if (s.substring(w[1], next).indexOf(',') >= 0 && i + 1 < sp.size()) b.append(',');
        }
        return b.toString();
    }

    private static boolean telDigit(char ch) { return ch >= '\u0C66' && ch <= '\u0C6F'; }
    private static boolean telLetter(char ch) { return tel(ch) && !telDigit(ch); }
    private static boolean plain(char ch) { return telDigit(ch) || !tel(ch) && Character.isLetterOrDigit(ch); }
    private static boolean invisible(char ch) { return ch == '\u200B' || ch == '\u200C' || ch == '\u200D' || ch == '\u2060' || ch == '\uFEFF' || ch == '\u00AD'; }

    /** The word without zero-width joiners ("హాట్‌స్పాట్" and "హాట్స్పాట్" are one word), in one Unicode form. */
    private static String clean(String w) {
        StringBuilder c = new StringBuilder();
        for (int i = 0; i < w.length(); i++) if (!invisible(w.charAt(i))) c.append(w.charAt(i));
        return Normalizer.normalize(c, Normalizer.Form.NFC);
    }

    /** Where each word starts and ends: at spaces, the danda and , ! ?, and where a Telugu letter meets a digit or a Latin letter. */
    private static List<int[]> spans(String s) {
        List<int[]> out = new ArrayList<>();
        int start = -1;
        char prev = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (Character.isWhitespace(ch) || Character.isSpaceChar(ch) || ch == '\u0964' || ch == '\u0965' || ch == ',' || ch == '!' || ch == '?') {
                if (start >= 0) out.add(new int[]{start, i});
                start = -1;
                continue;
            }
            if (invisible(ch)) continue;
            if (start < 0) start = i;
            else if (telLetter(prev) && plain(ch) || plain(prev) && telLetter(ch)) { out.add(new int[]{start, i}); start = i; }
            prev = ch;
        }
        if (start >= 0) out.add(new int[]{start, s.length()});
        for (int i = out.size() - 1; i >= 0; i--) {
            int[] w = out.get(i);
            int cut = ending(s, w[0], w[1]);
            if (cut > 0) { out.set(i, new int[]{w[0], cut}); out.add(i + 1, new int[]{cut, w[1]}); }
        }
        return out;
    }

    /** What Telugu writes onto a borrowed word: "టార్చ్ని ఆన్ చెయ్యి", "వాట్సాప్లో", "మీటింగ్కి". The longest first. */
    private static final String[] ENDINGS = {"లోంచి", "నుంచి", "నుండి", "లోకి", "లోని", "కోసం", "ని", "ను", "కి", "కు", "లో", "తో"};

    /** Where the ending of a known word starts, or 0. A name or a Telugu word keeps its ending: the rules know "raviki" and "intiki". */
    private static int ending(String s, int from, int to) {
        String w = clean(s.substring(from, to));
        if (w.length() < 4 || !has(w) || known(w) != null) return 0;
        for (String e : ENDINGS) {
            if (!w.endsWith(e) || known(w.substring(0, w.length() - e.length())) == null) continue;
            int cut = to;
            for (int left = e.length(); left > 0 && cut > from; ) if (!invisible(s.charAt(--cut))) left--;
            return clean(s.substring(cut, to)).equals(e) ? cut : 0;
        }
        return 0;
    }

    /** {@code latinWords}, a part of {@link #latin}(said), in the words the owner said them; the Latin words when not found word for word. */
    static String original(String said, String latinWords) {
        if (!has(said) || latinWords == null || latinWords.trim().isEmpty()) return latinWords;
        List<int[]> sp = spans(said);
        String[] lat = words(said, sp);
        for (int i = 0; i < lat.length; i++) lat[i] = lat[i].toLowerCase(Locale.ROOT);
        String[] want = Pattern.of("\\s+").split(latinWords.trim().toLowerCase(Locale.ROOT));
        for (int start = lat.length - want.length; start >= 0; start--) {
            boolean same = true;
            // A mark said with a word ("వస్తున్నా." is "vastunna.") may be dropped by the parser: compare the words alone.
            for (int k = 0; k < want.length && same; k++) same = bare(lat[start + k]).equals(bare(want[k])) || Reword13.digits(bare(lat[start + k])).equals(bare(want[k]));
            if (same) return said.substring(sp.get(start)[0], sp.get(start + want.length - 1)[1]);
        }
        return latinWords;
    }

    /** The word without the marks around it ("vastunna." is "vastunna"); a word of marks only stays as it is. */
    private static String bare(String w) {
        int a = 0, b = w.length();
        while (a < b && !Character.isLetterOrDigit(w.charAt(a))) a++;
        while (b > a && !Character.isLetterOrDigit(w.charAt(b - 1))) b--;
        return a < b ? w.substring(a, b) : w;
    }

    /** Each part of {@link #latin}(said) in the words the owner said ({@link #original}), for jobs read one by one. */
    static List<String> originals(String said, List<String> latinParts) {
        List<String> out = new ArrayList<>();
        for (String p : latinParts) out.add(original(said, p));
        return out;
    }

    /** Commands whose words are the owner's own: sent to someone, or read back to them later (and searches, below). */
    private static final Set<VoiceCommand.Type> OWN_WORDS = EnumSet.of(VoiceCommand.Type.SEND_MESSAGE, VoiceCommand.Type.SEND_LATER,
            VoiceCommand.Type.REPLY, VoiceCommand.Type.SMS, VoiceCommand.Type.REMINDER, VoiceCommand.Type.REMINDER_PLAN, VoiceCommand.Type.NOTE);

    /** {@code c}, read from {@link #latin}(said), with a message's or a search's words, or a place, back in the script the owner said them in. */
    static VoiceCommand ownWords(String said, VoiceCommand c) {
        if (c != null && c.type == VoiceCommand.Type.NAVIGATE && !c.target.isEmpty()) {
            // A place keeps its own spelling ("హైదరాబాద్"): the map reads Telugu script better than a guessed Latin one.
            // A known word ("ఆఫీస్" is "office", "ఇంటికి" is "home") stays as the parser read it.
            String place = original(said, c.target);
            for (String w : place.split("\\s+")) if (known(clean(w)) != null) return c;
            return place.equals(c.target) ? c : copy(c, place, c.message);
        }
        if (c != null && c.type == VoiceCommand.Type.MAP_SEARCH && c.target.startsWith("dir:")) { String to = original(said, c.target.substring(4)); return to.equals(c.target.substring(4)) || known(clean(to)) != null ? c : copy(c, "dir:" + to, c.message); }
        if (c == null || !OWN_WORDS.contains(c.type) && c.type != VoiceCommand.Type.SEARCH && !Comments.POST.equals(c.target) || c.message.isEmpty()) return c;
        String back = original(said, c.message);
        // A repeat or an "um" inside the message was already taken out of c: find its words in the tidied sentence.
        if (back.equals(c.message)) back = original(MessageTidy.clean(said), c.message);
        return back.equals(c.message) ? c : copy(c, c.target, back);
    }

    private static VoiceCommand copy(VoiceCommand c, String target, String message) {
        VoiceCommand v = new VoiceCommand(c.type, target, message);
        v.when = c.when;
        v.loose = c.loose;
        v.askBrain = c.askBrain;
        return v;
    }

    private static String known(String w) {
        String own = WORDS.get(w);
        return own != null ? own : NativeEnglish.word(w);
    }

    /** One word: from the lists, else letter by letter; a Latin word or a number stays as it is. */
    static String word(String w) {
        if (!has(w)) return w;
        String n = clean(w);
        String known = known(n);
        if (known != null) return known;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n.length(); ) {
            int j = i;
            boolean letters = telLetter(n.charAt(i));
            while (j < n.length() && telLetter(n.charAt(j)) == letters) j++;
            String part = n.substring(i, j);
            if (letters) { String k = known(part); b.append(k != null ? k : spell(part)); } // "కాల్." is "call."
            else for (int k = 0; k < part.length(); k++) { char ch = part.charAt(k); b.append(telDigit(ch) ? (char) ('0' + (ch - '\u0C66')) : ch); }
            i = j;
        }
        return b.toString();
    }

    private static final String[] CONS = new String[0x80];
    private static final String[] SIGN = new String[0x80];
    private static final String[] VOWEL = new String[0x80];
    static {
        String[] c = {"k", "kh", "g", "gh", "n", "ch", "chh", "j", "jh", "n", "t", "th", "d", "dh", "n", "t", "th", "d", "dh", "n", "n",
                "p", "ph", "b", "bh", "m", "y", "r", "r", "l", "l", "l", "v", "sh", "sh", "s", "h"};
        for (int i = 0; i < c.length; i++) CONS[0x15 + i] = c[i];
        String[][] m = {{"ా", "a"}, {"ి", "i"}, {"ీ", "ee"}, {"ు", "u"}, {"ూ", "u"}, {"ృ", "ru"}, {"ె", "e"}, {"ే", "e"}, {"ై", "ai"},
                {"ొ", "o"}, {"ో", "o"}, {"ౌ", "au"}};
        for (String[] x : m) SIGN[x[0].charAt(0) - 0x0C00] = x[1];
        String[][] v = {{"అ", "a"}, {"ఆ", "aa"}, {"ఇ", "i"}, {"ఈ", "ee"}, {"ఉ", "u"}, {"ఊ", "oo"}, {"ఋ", "ru"}, {"ఎ", "e"}, {"ఏ", "e"},
                {"ఐ", "ai"}, {"ఒ", "o"}, {"ఓ", "o"}, {"ఔ", "au"}};
        for (String[] x : v) VOWEL[x[0].charAt(0) - 0x0C00] = x[1];
    }

    /**
     * A word spelled letter by letter the usual Latin way: every consonant keeps its "a" unless a vowel sign or the virama
     * follows ("రవి" ravi, "చెయ్యి" cheyyi); the "ం" is "m" before p, b, m or at the end ("పంపు" pampu, "ఉదయం" udayam),
     * else "n" ("పెంచు" penchu); a long "ee" at the end is written short ("తేదీ" tedi).
     */
    static String spell(String w) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < w.length(); i++) {
            char ch = w.charAt(i);
            if (!tel(ch)) { b.append(ch); continue; }
            int k = ch - 0x0C00;
            char next = i + 1 < w.length() ? w.charAt(i + 1) : 0;
            if (CONS[k] != null) {
                b.append(CONS[k]);
                if (next == '\u0C4D') i++; // virama: no vowel
                else if (next != 0 && tel(next) && SIGN[next - 0x0C00] != null) {
                    String sign = SIGN[next - 0x0C00];
                    i++;
                    if (next == '\u0C40' && i + 1 == w.length()) sign = "i";
                    b.append(sign);
                } else b.append('a');
            } else if (VOWEL[k] != null) {
                b.append(VOWEL[k]);
            } else if (ch == '\u0C02' || ch == '\u0C01') {
                String after = next != 0 && tel(next) ? CONS[next - 0x0C00] : null;
                b.append(after == null || after.startsWith("p") || after.startsWith("b") || after.startsWith("m") ? "m" : "n");
            } else if (ch == '\u0C03') {
                b.append('h');
            }
        }
        return b.toString();
    }
}
