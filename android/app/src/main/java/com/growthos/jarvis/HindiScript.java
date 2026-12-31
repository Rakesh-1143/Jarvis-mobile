package com.growthos.jarvis;

import java.util.HashMap;
import java.util.Map;

/**
 * Hindi written in Devanagari ("मम्मी को कॉल करो", "वाईफाई बंद करो", or mixed: "wifi बंद करो") turned into the Latin
 * Hinglish the parser already reads ("mummy ko call karo", "wifi band karo"). The phone's speech recognizer is set to
 * English (India) or Telugu; English (India) mostly writes Hindi words in Latin letters, but it can write them in
 * Devanagari, so both must work.
 * <p>
 * Common command words come from a word list (English words written in Devanagari, like "कॉल" or "वॉल्यूम", can't be
 * spelled back by rule); other words are spelled letter by letter, with the silent "a" Hindi drops ("बदलो" is "badlo",
 * "बंद" is "band"). Each word becomes one Latin word, so a message's own words can be put back in the script they were
 * said in ({@link #original}). Plain Java (unit-tested).
 */
final class HindiScript {
    private HindiScript() { }

    /** Command words the owner says, as the parser spells them. */
    private static final Map<String, String> WORDS = new HashMap<>();
    private static void w(String latin, String... deva) { for (String d : deva) WORDS.put(java.text.Normalizer.normalize(d, java.text.Normalizer.Form.NFC), latin); }
    static {
        w("naam", "नाम"); w("dhanyavad", "धन्यवाद"); w("naye", "नए", "नये"); w("naya", "नया"); w("nayi", "नई", "नयी"); w("aaye", "आए", "आये"); w("aaya", "आया"); w("aayi", "आई", "आयी"); w("khabar", "खबरें", "ख़बरें", "खबर", "ख़बर");
        w("shukravar", "शुक्रवार"); w("hafte", "हफ्ते", "हफ़्ते", "हफ्तों"); w("hafta", "हफ्ता", "हफ़्ता"); w("mahine", "महीने", "महिने"); w("mahina", "महीना", "महिना"); w("weekend", "वीकेंड", "वीकएंड"); w("january", "जनवरी"); w("february", "फरवरी", "फ़रवरी"); w("march", "मार्च"); w("april", "अप्रैल"); w("june", "जून"); w("july", "जुलाई");
        w("august", "अगस्त"); w("september", "सितंबर", "सितम्बर"); w("october", "अक्टूबर", "अक्तूबर"); w("november", "नवंबर", "नवम्बर"); w("december", "दिसंबर", "दिसम्बर");
        w("pucho", "पूछो", "पुछो"); w("hua", "हुआ"); w("paas", "पास"); w("pump", "पंप", "पम्प");
        w("21", "इक्कीस"); w("22", "बाईस", "बाइस"); w("23", "तेईस", "तेइस"); w("24", "चौबीस"); w("25", "पच्चीस"); w("26", "छब्बीस"); w("27", "सत्ताईस", "सत्ताइस"); w("28", "अट्ठाईस", "अठाईस", "अट्ठाइस"); w("29", "उनतीस"); w("31", "इकतीस", "इकत्तीस");
        // English words written in Devanagari
        w("call", "कॉल", "काल", "कोल"); w("phone", "फोन", "फ़ोन"); w("message", "संदेश", "सन्देश", "मैसेज", "मेसेज", "मेसिज"); w("msg", "एमएसजी");
        w("wifi", "वाईफाई", "वाई-फाई", "वायफाय", "वाइफाइ", "वाईफ़ाई", "वाई", "वाइफाई"); w("bluetooth", "ब्लूटूथ", "ब्लुटूथ", "ब्लूटुथ");
        w("torch", "टॉर्च", "टार्च", "टोर्च"); w("flashlight", "फ्लैशलाइट", "फ़्लैशलाइट"); w("flash", "फ्लैश"); w("light", "लाइट");
        w("alarm", "अलार्म", "अलार्म्स", "अलार्मस"); w("timer", "टाइमर"); w("timeout", "टाइमआउट", "टाइमआऊट"); w("out", "आउट"); w("reminder", "रिमाइंडर"); w("volume", "वॉल्यूम", "वोल्यूम", "वॉल्युम");
        w("brightness", "ब्राइटनेस"); w("screen", "स्क्रीन"); w("screenshot", "स्क्रीनशॉट"); w("youtube", "यूट्यूब", "यूट्युब", "युट्यूब");
        w("whatsapp", "व्हाट्सएप", "व्हाट्सऐप", "वॉट्सऐप", "वॉट्सएप", "व्हाट्सअप", "वाट्सएप", "व्हॉट्सऐप"); w("instagram", "इंस्टाग्राम"); w("insta", "इंस्टा");
        w("camera", "कैमरा"); w("settings", "सेटिंग्स", "सेटिंग"); w("gaana", "गाना"); w("gaane", "गाने"); w("music", "म्यूजिक", "म्यूज़िक");
        w("video", "वीडियो"); w("on", "ऑन", "आन"); w("off", "ऑफ", "ऑफ़"); w("mobile", "मोबाइल"); w("data", "डेटा", "डाटा");
        w("hotspot", "हॉटस्पॉट"); w("internet", "इंटरनेट"); w("location", "लोकेशन"); w("silent", "साइलेंट"); w("vibrate", "वाइब्रेट");
        w("mode", "मोड"); w("search", "सर्च"); w("google", "गूगल"); w("maps", "मैप्स"); w("map", "मैप"); w("open", "ओपन");
        w("home", "होम"); w("back", "बैक"); w("lock", "लॉक"); w("battery", "बैटरी"); w("time", "टाइम"); w("meeting", "मीटिंग");
        w("scroll", "स्क्रॉल", "स्क्रोल"); w("notification", "नोटिफिकेशन"); w("notifications", "नोटिफिकेशंस", "नोटिफिकेशन्स");
        w("late", "लेट"); w("office", "ऑफिस", "ऑफ़िस"); w("photo", "फोटो", "फ़ोटो"); w("selfie", "सेल्फी"); w("number", "नंबर");
        w("dial", "डायल"); w("record", "रिकॉर्ड"); w("full", "फुल"); w("please", "प्लीज", "प्लीज़"); w("jarvis", "जार्विस");
        w("set", "सेट"); w("airplane", "एयरप्लेन"); w("flight", "फ्लाइट"); w("dnd", "डीएनडी"); w("spotify", "स्पॉटिफाई");
        w("chrome", "क्रोम"); w("gmail", "जीमेल"); w("calculator", "कैलकुलेटर"); w("gallery", "गैलरी"); w("speaker", "स्पीकर");
        w("next", "नेक्स्ट"); w("skip", "स्किप"); w("pause", "पॉज़", "पॉज"); w("play", "प्ले"); w("stop", "स्टॉप"); w("start", "स्टार्ट");
        w("song", "सॉन्ग"); w("songs", "सॉन्ग्स"); w("doctor", "डॉक्टर"); w("bank", "बैंक"); w("missed", "मिस्ड"); w("good", "गुड");
        w("morning", "मॉर्निंग"); w("night", "नाइट"); w("happy", "हैप्पी"); w("birthday", "बर्थडे"); w("ok", "ओके"); w("lofi", "लोफी");
        w("minute", "मिनट"); w("minutes", "मिनटों"); w("second", "सेकंड"); w("seconds", "सेकंडों");
        // people and places
        w("mummy", "मम्मी", "मम्मीजी"); w("papa", "पापा"); w("bhaiya", "भैया"); w("didi", "दीदी"); w("maa", "माँ", "मां");
        w("arijit", "अरिजीत", "अरिजित"); w("delhi", "दिल्ली"); w("mumbai", "मुंबई");
        // everyday Hindi spelled the usual Latin way
        w("ko", "को"); w("pe", "पे"); w("par", "पर"); w("mein", "में"); w("se", "से"); w("ki", "की"); w("ka", "का"); w("ke", "के");
        w("aur", "और"); w("phir", "फिर"); w("main", "मैं"); w("hoon", "हूँ", "हूं"); w("hai", "है"); w("hain", "हैं"); w("ho", "हो");
        w("karo", "करो"); w("kar", "कर"); w("kardo", "करदो"); w("do", "दो"); w("dijiye", "दीजिए", "दीजिये"); w("dena", "देना"); w("de", "दे");
        w("band", "बंद", "बन्द"); w("chalu", "चालू"); w("kam", "कम"); w("zyada", "ज़्यादा", "ज्यादा"); w("tez", "तेज़", "तेज");
        w("baje", "बजे"); w("subah", "सुबह"); w("shaam", "शाम"); w("raat", "रात"); w("dopahar", "दोपहर"); w("kal", "कल"); w("aaj", "आज");
        w("parso", "परसों"); w("ghante", "घंटे"); w("ghanta", "घंटा"); w("baad", "बाद"); w("laga", "लगा"); w("lagao", "लगाओ");
        w("bolo", "बोलो"); w("bol", "बोल"); w("batao", "बताओ"); w("bata", "बता"); w("bhejo", "भेजो"); w("bhej", "भेज"); w("kaho", "कहो");
        w("yaad", "याद"); w("dilana", "दिलाना"); w("dila", "दिला"); w("padho", "पढ़ो", "पढो"); w("padh", "पढ़", "पढ"); w("likha", "लिखा");
        w("kya", "क्या"); w("peeche", "पीछे"); w("neeche", "नीचे"); w("upar", "ऊपर"); w("jao", "जाओ"); w("chalo", "चलो");
        w("samay", "समय"); w("kitne", "कितने"); w("kitni", "कितनी"); w("kitna", "कितना"); w("mausam", "मौसम"); w("kaisa", "कैसा");
        w("awaaz", "आवाज़", "आवाज"); w("jala", "जला"); w("jalao", "जलाओ"); w("bujha", "बुझा"); w("bujhao", "बुझाओ"); w("chalao", "चलाओ");
        w("chala", "चला"); w("bajao", "बजाओ"); w("baja", "बजा"); w("ghar", "घर"); w("rasta", "रास्ता"); w("dikhao", "दिखाओ"); w("dikha", "दिखा");
        w("kholo", "खोलो"); w("khol", "खोल"); w("lo", "लो"); w("le", "ले"); w("uthao", "उठाओ"); w("roko", "रोको"); w("rok", "रोक");
        w("badhao", "बढ़ाओ", "बढाओ"); w("badha", "बढ़ा", "बढा"); w("ghatao", "घटाओ"); w("thoda", "थोड़ा", "थोडा"); w("thodi", "थोड़ी", "थोडी");
        w("zara", "ज़रा", "जरा"); w("abhi", "अभी"); w("jaldi", "जल्दी"); w("agla", "अगला"); w("pichla", "पिछला"); w("wala", "वाला");
        w("na", "ना", "न"); w("ye", "ये", "यह"); w("wo", "वो", "वह"); w("mujhe", "मुझे"); w("mera", "मेरा"); w("meri", "मेरी"); w("mere", "मेरे");
        w("sunao", "सुनाओ"); w("suna", "सुना"); w("kisne", "किसने"); w("kiya", "किया"); w("tha", "था"); w("aaya", "आया"); w("nahi", "नहीं");
        w("haan", "हाँ", "हां"); w("utha", "उठा"); w("uthana", "उठाना"); w("dawai", "दवाई", "दवा"); w("doodh", "दूध"); w("lana", "लाना");
        w("jaana", "जाना"); w("aa", "आ"); w("raha", "रहा"); w("rahi", "रही"); w("gaya", "गया"); w("gayi", "गई"); w("tarikh", "तारीख"); w("din", "दिन");
        w("har", "हर"); w("roz", "रोज़", "रोज"); w("baarish", "बारिश"); w("hogi", "होगी"); w("chahiye", "चाहिए"); w("taraf", "तरफ"); w("liye", "लिए", "लिये"); w("puri", "पूरी"); w("pura", "पूरा");
        // numbers
        w("ek", "एक"); w("teen", "तीन"); w("chaar", "चार"); w("paanch", "पांच", "पाँच"); w("chhe", "छह", "छः", "छे"); w("saat", "सात");
        w("aath", "आठ"); w("nau", "नौ"); w("das", "दस"); w("gyarah", "ग्यारह"); w("barah", "बारह"); w("pandrah", "पंद्रह"); w("bees", "बीस");
        w("tees", "तीस"); w("aadha", "आधा"); w("aadhe", "आधे"); w("dedh", "डेढ़"); w("dhai", "ढाई"); w("sava", "सवा"); w("saade", "साढ़े"); w("paune", "पौने");
    }

    private static boolean deva(int cp) { return cp >= 0x0900 && cp <= 0x097F; }

    /** True when the words hold any Devanagari letter. */
    static boolean has(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) if (deva(s.charAt(i))) return true;
        return false;
    }

    /** The words in Latin letters (the same words when there is no Devanagari). */
    static String latin(String s) {
        return has(s) ? String.join(" ", words(s, spans(s))) : s;
    }

    /** Each word of a sentence in Latin letters. */
    private static String[] words(String s, java.util.List<int[]> at) {
        String[] own = new String[at.size()], latin = new String[own.length];
        for (int i = 0; i < own.length; i++) {
            own[i] = s.substring(at.get(i)[0], at.get(i)[1]);
            latin[i] = word(own[i]);
        }
        return NativeEnglish.inOrder(own, latin);
    }

    private static boolean devaDigit(char ch) { return ch >= '\u0966' && ch <= '\u096F'; }

    /** A Devanagari letter, sign or vowel mark (not a digit, not the danda). */
    private static boolean devaLetter(char ch) { return deva(ch) && !devaDigit(ch) && ch != '\u0964' && ch != '\u0965'; }

    /** A digit (either script) or a letter of another script, like the "5" in "5बजे" or the "wifi" in "wifiबंद". */
    private static boolean plain(char ch) { return devaDigit(ch) || !deva(ch) && Character.isLetterOrDigit(ch); }

    /** Characters that show nothing (zero-width joiners, soft hyphen): some keyboards put them inside Hindi words. */
    private static boolean invisible(char ch) { return ch == '\u200B' || ch == '\u200C' || ch == '\u200D' || ch == '\u2060' || ch == '\uFEFF' || ch == '\u00AD'; }

    /**
     * Where each word starts and ends: words are split at spaces, the danda and , ! ?, and where a Devanagari letter
     * meets a digit or a Latin letter ("५बजे" is "५" and "बजे", so the time stays before "baje"). Whatever lies between
     * the words of one span of a message (a comma in "1,500") is kept by {@link #original}.
     */
    private static java.util.List<int[]> spans(String s) {
        java.util.List<int[]> out = new java.util.ArrayList<>();
        int start = -1;
        char prev = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (Character.isWhitespace(ch) || Character.isSpaceChar(ch) || ch == '\u0964' || ch == '\u0965' || ch == ',' || ch == '!' || ch == '?') {
                if (start >= 0) out.add(new int[]{start, i});
                start = -1;
                continue;
            }
            if (start < 0) start = i;
            else if (devaLetter(prev) && plain(ch) || plain(prev) && devaLetter(ch)) { out.add(new int[]{start, i}); start = i; }
            prev = ch;
        }
        if (start >= 0) out.add(new int[]{start, s.length()});
        return out;
    }

    /**
     * {@code latinWords}, a part of {@link #latin}(said), in the words the owner said them: "main late hoon" from "पापा को
     * बोलो मैं लेट हूँ" is "मैं लेट हूँ", exactly as said between its first and last word ("1,500" stays "1,500"). The
     * Latin words when they can't be found word for word.
     */
    static String original(String said, String latinWords) {
        if (!has(said) || latinWords == null || latinWords.trim().isEmpty()) return latinWords;
        java.util.List<int[]> sp = spans(said);
        String[] lat = words(said, sp);
        for (int i = 0; i < lat.length; i++) lat[i] = lat[i].toLowerCase(java.util.Locale.ROOT);
        String[] want = Pattern.of("\\s+").split(latinWords.trim().toLowerCase(java.util.Locale.ROOT));
        for (int start = lat.length - want.length; start >= 0; start--) {
            boolean same = true;
            for (int k = 0; k < want.length && same; k++) same = lat[start + k].equals(want[k]);
            if (same) return said.substring(sp.get(start)[0], sp.get(start + want.length - 1)[1]);
        }
        return latinWords;
    }

    /** Each part of {@link #latin}(said) in the words the owner said ({@link #original}), for jobs read one by one. */
    static java.util.List<String> originals(String said, java.util.List<String> latinParts) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String p : latinParts) out.add(original(said, p));
        return out;
    }

    /** Commands whose words are the owner's own: sent to someone, or read back to them later. */
    private static final java.util.Set<VoiceCommand.Type> OWN_WORDS = java.util.EnumSet.of(VoiceCommand.Type.SEND_MESSAGE, VoiceCommand.Type.SEND_LATER,
            VoiceCommand.Type.REPLY, VoiceCommand.Type.SMS, VoiceCommand.Type.REMINDER, VoiceCommand.Type.REMINDER_PLAN, VoiceCommand.Type.NOTE);

    /** {@code c}, read from {@link #latin}(said), with a message's words back in the script the owner said them in. */
    static VoiceCommand ownWords(String said, VoiceCommand c) {
        if (c != null && c.type == VoiceCommand.Type.MAP_SEARCH && c.target.startsWith("dir:")) {
            String to = original(said, c.target.substring(4)); // a known word ("ऑफिस" is "office") stays as the parser read it
            return to.equals(c.target.substring(4)) || WORDS.containsKey(java.text.Normalizer.normalize(to, java.text.Normalizer.Form.NFC)) ? c : new VoiceCommand(c.type, "dir:" + to, c.message);
        }
        if (c == null || !OWN_WORDS.contains(c.type) && c.type != VoiceCommand.Type.SEARCH && !Comments.POST.equals(c.target) || c.message.isEmpty()) return c;
        String back = original(said, c.message);
        // A repeat or an "um" inside the message was already taken out of c: find its words in the tidied sentence.
        if (back.equals(c.message)) back = original(MessageTidy.clean(said), c.message);
        if (back.equals(c.message)) return c;
        VoiceCommand v = new VoiceCommand(c.type, c.target, back);
        v.when = c.when;
        v.loose = c.loose;
        v.askBrain = c.askBrain;
        return v;
    }

    /** One word: from the lists, else letter by letter; a Latin word or a number stays as it is. */
    static String word(String w) {
        if (!has(w)) return w;
        StringBuilder clean = new StringBuilder();
        for (int i = 0; i < w.length(); i++) if (!invisible(w.charAt(i))) clean.append(w.charAt(i));
        // One form for letters with a dot below ("ज़" as one character or as "ज" and a dot), as in the word list.
        String n = java.text.Normalizer.normalize(clean, java.text.Normalizer.Form.NFC);
        String known = WORDS.get(n);
        if (known == null) known = NativeEnglish.word(n);
        if (known != null) return known;
        StringBuilder d = new StringBuilder();
        for (int i = 0; i < n.length(); i++) {
            char ch = n.charAt(i);
            d.append(devaDigit(ch) ? (char) ('0' + (ch - '\u0966')) : ch);
        }
        // Letter by letter, each Devanagari part where it stands ("बाय-बाय" is "bay-bay", never "baybay-").
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < d.length(); ) {
            int j = i;
            boolean dv = deva(d.charAt(i));
            while (j < d.length() && deva(d.charAt(j)) == dv) j++;
            String part = d.substring(i, j);
            b.append(dv ? spell(part) : part);
            i = j;
        }
        return b.toString();
    }

    private static final String[] CONS = new String[0x80];
    private static final String[] MATRA = new String[0x80];
    private static final String[] VOWEL = new String[0x80];
    static {
        String[][] c = {{"क", "k"}, {"ख", "kh"}, {"ग", "g"}, {"घ", "gh"}, {"ङ", "n"}, {"च", "ch"}, {"छ", "chh"}, {"ज", "j"}, {"झ", "jh"}, {"ञ", "n"},
                {"ट", "t"}, {"ठ", "th"}, {"ड", "d"}, {"ढ", "dh"}, {"ण", "n"}, {"त", "t"}, {"थ", "th"}, {"द", "d"}, {"ध", "dh"}, {"न", "n"},
                {"प", "p"}, {"फ", "ph"}, {"ब", "b"}, {"भ", "bh"}, {"म", "m"}, {"य", "y"}, {"र", "r"}, {"ल", "l"}, {"ळ", "l"}, {"व", "v"},
                {"श", "sh"}, {"ष", "sh"}, {"स", "s"}, {"ह", "h"}};
        for (String[] x : c) CONS[x[0].charAt(0) - 0x0900] = x[1];
        // The letters with a dot below, as one character each (written as a letter and a dot, see nukta()).
        String[] dotted = {"q", "kh", "g", "z", "d", "dh", "f", "y"}; // "vijayawada", "gaadi"
        for (int i = 0; i < dotted.length; i++) CONS[0x58 + i] = dotted[i];
        String[][] m = {{"ा", "a"}, {"ि", "i"}, {"ी", "ee"}, {"ु", "u"}, {"ू", "oo"}, {"ृ", "ri"}, {"े", "e"}, {"ै", "ai"}, {"ो", "o"}, {"ौ", "au"},
                {"ॉ", "o"}, {"ॅ", "e"}, {"ॆ", "e"}, {"ॊ", "o"}};
        for (String[] x : m) MATRA[x[0].charAt(0) - 0x0900] = x[1];
        String[][] v = {{"अ", "a"}, {"आ", "aa"}, {"इ", "i"}, {"ई", "ee"}, {"उ", "u"}, {"ऊ", "oo"}, {"ऋ", "ri"}, {"ए", "e"}, {"ऐ", "ai"}, {"ओ", "o"},
                {"औ", "au"}, {"ऑ", "o"}, {"ऍ", "e"}};
        for (String[] x : v) VOWEL[x[0].charAt(0) - 0x0900] = x[1];
    }

    /** One syllable: its consonants, its vowel ("" none, null the silent-or-not "a"), and an "n" or "h" after it. */
    private static final class Syl { String cons = ""; String vowel; String after = ""; boolean consonant; }

    /** A word spelled letter by letter, the Hinglish way: no "a" at the end ("ghar"), none in "badlo" or "karna". */
    static String spell(String w) {
        java.util.List<Syl> syl = new java.util.ArrayList<>();
        StringBuilder other = new StringBuilder();
        Syl cur = null;
        for (int i = 0; i < w.length(); i++) {
            char ch = w.charAt(i);
            if (!deva(ch)) { other.append(ch); continue; }
            int k = ch - 0x0900;
            if (ch == '़') continue; // a nukta written apart: the letter before is close enough
            if (CONS[k] != null) {
                String sound = CONS[k];
                if (i + 1 < w.length() && w.charAt(i + 1) == '़') sound = nukta(ch, sound);
                if (cur != null && cur.consonant && "".equals(cur.vowel) && cur.after.isEmpty()) { cur.cons += sound; cur.vowel = null; continue; }
                cur = new Syl(); cur.cons = sound; cur.consonant = true; syl.add(cur);
            } else if (ch == '्') {
                if (cur != null && cur.consonant && cur.vowel == null) cur.vowel = "";
            } else if (MATRA[k] != null) {
                if (cur != null && cur.consonant && cur.vowel == null) cur.vowel = MATRA[k];
            } else if (VOWEL[k] != null) {
                cur = new Syl(); cur.vowel = VOWEL[k]; syl.add(cur);
            } else if (ch == 'ं' || ch == 'ँ') {
                if (cur != null) { if (cur.vowel == null) cur.vowel = "a"; cur.after = "n"; }
            } else if (ch == 'ः') {
                if (cur != null) { if (cur.vowel == null) cur.vowel = "a"; cur.after = "h"; }
            }
        }
        // The silent "a": always at the end of a word of two or more syllables, and inside "ba-d(a)-lo", "ka-r(a)-na".
        int n = syl.size();
        if (n >= 2 && syl.get(n - 1).vowel == null) syl.get(n - 1).vowel = "";
        for (int i = n - 2; i >= 1; i--) {
            Syl s = syl.get(i), next = syl.get(i + 1), prev = syl.get(i - 1);
            if (s.vowel == null && s.after.isEmpty() && (next.vowel == null || !next.vowel.isEmpty()) && (prev.vowel == null || !prev.vowel.isEmpty())) s.vowel = "";
        }
        // A long "i" at the end is written short the Hinglish way: "puri", "jaldi", "meri".
        if (n >= 2 && "ee".equals(syl.get(n - 1).vowel) && syl.get(n - 1).after.isEmpty()) syl.get(n - 1).vowel = "i";
        StringBuilder b = new StringBuilder();
        for (Syl s : syl) b.append(s.cons).append(s.vowel == null ? "a" : s.vowel).append(s.after);
        return b.append(other).toString();
    }

    private static String nukta(char ch, String sound) {
        switch (ch) {
            case 'क': return "q";
            case 'ज': return "z";
            case 'फ': return "f";
            case 'ड': return "r";
            case 'ढ': return "rh";
            default: return sound;
        }
    }
}
