package com.growthos.jarvis;

import java.util.Locale;

/**
 * The words for the live translator ({@link Interpreter}): "translate live between Telugu and Hindi", "be my interpreter",
 * "help me talk to him in Tamil", "translator chalu karo", "stop translating"; and the languages it knows. A sentence to
 * translate once ("translate good morning to Hindi") is not for it. Plain Java, unit-tested.
 */
final class InterpretWords {
    private InterpretWords() { }

    /** {Google's code, name, how its speakers write it, other ways to say it...}. https://aistudio.google.com/docs/live-api/live-translate.md */
    static final String[][] LANGUAGES = {
            {"en", "English", "English", "angrezi", "inglish", "englis"},
            {"hi", "Hindi", "हिन्दी", "hindhi"},
            {"te", "Telugu", "తెలుగు", "telegu", "thelugu", "telgu"},
            {"ta", "Tamil", "தமிழ்", "thamil", "tamizh"},
            {"kn", "Kannada", "ಕನ್ನಡ", "kanada", "kannad"},
            {"ml", "Malayalam", "മലയാളം", "malyalam"},
            {"mr", "Marathi", "मराठी", "marati"},
            {"bn", "Bengali", "বাংলা", "bangla", "bengoli"},
            {"gu", "Gujarati", "ગુજરાતી", "gujrati"},
            {"pa", "Punjabi", "ਪੰਜਾਬੀ", "panjabi"},
            {"ur", "Urdu", "اردو"},
            {"ne", "Nepali", "नेपाली"},
            {"si", "Sinhala", "සිංහල", "sinhalese"},
            {"ar", "Arabic", "العربية", "arabi"},
            {"fa", "Persian", "فارسی", "farsi"},
            {"fr", "French", "Français"},
            {"de", "German", "Deutsch"},
            {"es", "Spanish", "Español"},
            {"it", "Italian", "Italiano"},
            {"pt-BR", "Portuguese", "Português"},
            {"nl", "Dutch", "Nederlands"},
            {"ru", "Russian", "Русский"},
            {"tr", "Turkish", "Türkçe"},
            {"ja", "Japanese", "日本語"},
            {"ko", "Korean", "한국어"},
            {"zh-Hans", "Chinese", "中文", "mandarin"},
            {"th", "Thai", "ไทย"},
            {"vi", "Vietnamese", "Tiếng Việt"},
            {"id", "Indonesian", "Indonesia"},
            {"ms", "Malay", "Melayu"},
            {"sw", "Swahili", "Kiswahili"},
    };

    private static final String LANG;
    static {
        StringBuilder b = new StringBuilder("(");
        for (String[] l : LANGUAGES) for (int i = 1; i < l.length; i++) if (i != 2) b.append(b.length() > 1 ? "|" : "").append(l[i].toLowerCase(Locale.ROOT));
        LANG = b.append(")").toString();
    }

    private static final String TOOL = "(?:translator|translation|translating|translate|interpreter|interpreting|interpretation|anuvad(?:am)?)(?: mode)?";
    private static final String GO = "(?:start|begin|turn on|switch on|open|enable|launch|use|be|become|act as|act like)";
    /** "between Telugu and Hindi", "from Hindi to Telugu", "in Tamil", "Hindi Telugu", or nothing. */
    private static final String PAIR = "(?:(?: (?:in|into|to|for|from|between|with|of))? " + LANG + "(?: language)?(?:(?: (?:and|to|into|aur|mariyu|se|nundi|with|or)(?: to)?)? " + LANG + ")?(?: (?:mein|me|main|lo|loki|ki))?)?";
    private static final String NOW = "(?:for me|now|on|start|(?:start )?(?:karo|kar do|kardo|cheyyi|chey|cheyi|cheyandi))";
    /** "Telugu and Hindi", "Telugu Hindi": nothing is said about who speaks which. */
    private static final Pattern BOTH = Pattern.compile(LANG + " (?:language )?(?:(?:and|aur|mariyu|with|or) )?" + LANG);
    private static final String PERSON = "(?:him|her|them|this (?:person|man|woman|guy|lady|driver|shopkeeper|doctor|uncle|aunty)|the (?:driver|shopkeeper|doctor|person|man|woman)|these people|someone|somebody|people|my (?:driver|neighbou?r|friend|boss|teacher))";
    private static final Pattern[] START = {
            Pattern.compile("^" + GO + " (?:the |a |an |my |our )?(?:live |real time )?" + TOOL + PAIR + "(?: (?:for me|now|live))?$"),
            Pattern.compile("^(?:live|real time) " + TOOL + PAIR + "(?: (?:on|start|now))?$"),
            Pattern.compile("^(?:live )?(?:translator|interpreter|translation|anuvad(?:am)?)(?: mode)?" + PAIR + " (?:on|start|chalu|chaalu|shuru|modalu|aan|kholo|khol|open|teruvu)(?: (?:karo|kar do|kardo|karna|do|cheyyi|chey|cheyi|pettu))?$"),
            Pattern.compile("^(?:translator|interpreter|(?:translator|interpreter|translation) mode)" + PAIR + "$"),
            Pattern.compile("^(?:keep |start )?(?:translate|translated|translates|translating|translator|translation|interpret|interpreting|interpreter) (?:live|in real time|continuously|everything|all the time|non stop|nonstop)" + PAIR + "(?: " + NOW + ")?$"),
            Pattern.compile("^(?:translate|interpret)(?: (?:this|that|it|me|us|everything|what (?:i|we) say))?" + PAIR + " (?:live|in real time|continuously|non stop|nonstop)(?: " + NOW + ")?$"),
            Pattern.compile("^(?:keep )?(?:translate|translating|interpret|interpreting) (?:everything |all )?(?:what(?:ever)? )?(?:(?:he|she|they|we|people|" + PERSON + ") (?:says?|speaks?|is saying|are saying|is speaking|are speaking|talks?|tells?(?: me)?))" + PAIR + "(?: (?:for me|now|live))?$"),
            Pattern.compile("^(?:translate|interpret) (?:this|our|the|my|a) (?:conversation|talk|discussion|meeting|speech|lecture)(?: with " + PERSON + ")?" + PAIR + "(?: (?:for me|now|live))?$"),
            Pattern.compile("^(?:please )?(?:translate|interpret|be (?:the|a|an|my|our) (?:translator|interpreter)) between " + LANG + " (?:and|or|to) " + LANG + "$"),
            Pattern.compile("^(?:translate|interpret) for (?:me|us)" + PAIR + "$"),
            Pattern.compile("^(?:please )?(?:help me|i want to|i need to|let me|i have to)(?: to)? (?:talk|speak|chat)(?: (?:to|with) " + PERSON + ")? in " + LANG + "$"),
            Pattern.compile("^(?:" + LANG + " (?:mein|me|main|lo|loki|ki) )?live (?:translate|translation|anuvad) (?:karo|kar do|kardo|karte raho|karte rehna|cheyyi|chey|cheyi|cheyandi|chesthu undu|chestu undu)$"),
            Pattern.compile("^(?:" + LANG + " (?:mein|me|main|lo|loki|ki) )?(?:translate|anuvad) (?:karte raho|karte rehna|karte jao|chesthu undu|chestu undu|chesthune undu|chestune undu)$"),
    };
    private static final Pattern STOP = Pattern.compile("(?:^|.* )(?:(?:stop|end|close|exit|quit|turn off|switch off|finish|no more|disable) (?:the |this |live |my )*(?:translator|translation|translating|translate|interpreter|interpreting|interpretation)(?: mode)?(?: now| please| jarvis)?"
            + "|(?:translator|translation|translate|interpreter|anuvad(?:am)?)(?: mode)?(?: karna| karnaa| cheyadam| cheyyadam)? (?:off|stop|band|bandh|aapu|apu|aapandi|aapeyi|apeyi|vaddu)(?: (?:karo|kar do|kardo|karna|cheyyi|chey|cheyi|now|please|jarvis))?)$");

    private static String plain(String heard) {
        return heard == null ? "" : Pattern.replaceAll(Pattern.replaceAll(heard.toLowerCase(Locale.ROOT), "[.!?,।]+", " ").replace("real-time", "real time"), "\\s+", " ",
                "^ ?(?:(?:please|jarvis|okay|ok|now) )*(?:(?:can|could|will|would) you )?(?:please )?", "", " (?:please|jarvis|boss|yaar|na)$", "",
                // heard in Hindi or Telugu letters: "transletar band karo", "stop transleting"
                "\\btransl[ae]t[aeo]r\\b", "translator", "\\btransl[ae]ting\\b", "translating", "\\btransl[ae]s(?:h[aeo]|sh[aeo]|a|o)n\\b", "translation", "\\btranslet\\b", "translate").trim();
    }

    /** "Live" is often heard as "life" or "leave". Only "translate life to Hindi" asks for that word. */
    private static String live(String t) {
        return Pattern.matches("(?:translate|interpret) (?:life|lives|leave|lie|alive) (?:to|in|into) .*", t) ? t : Pattern.replaceAll(t, "\\b(?:life|lives|alive)\\b", "live", "^translate (?:leave|lie)\\b", "translate live");
    }

    /**
     * {the owner's language, the other person's} when these words start the live translator, else null. mine and theirs =
     * the ones used last, for what isn't said.
     */
    static String[] start(String heard, String mine, String theirs) {
        String t = live(plain(heard));
        if (t.length() > 90) return null;
        for (Pattern p : START) {
            Matcher m = p.matcher(t);
            if (!m.matches()) continue;
            String a = null, b = null;
            for (int i = 1; i <= m.groupCount(); i++) if (m.group(i) != null) { if (a == null) a = code(m.group(i)); else b = code(m.group(i)); }
            return pair(a, b, mine, theirs, t.contains("between ") || BOTH.matcher(t).find());
        }
        return null;
    }

    /**
     * One language said: it is the other person's, or the owner's own. Two: "Hindi to Telugu" is spoken in Hindi and wanted
     * in Telugu, unless Hindi is the owner's own; "between" says nothing about who speaks which.
     */
    private static String[] pair(String a, String b, String mine, String theirs, boolean between) {
        if (a == null || a.equals(b)) return new String[]{mine, theirs};
        if (b == null) return a.equals(mine) ? new String[]{mine, theirs} : new String[]{mine, a};
        return a.equals(mine) || between && !b.equals(mine) ? new String[]{a, b} : new String[]{b, a};
    }

    /** "Stop translating", also at the end of a longer sentence. */
    static boolean stop(String heard) { return STOP.matcher(plain(heard)).matches(); }

    /** The code of a language said by name, or null. */
    static String code(String name) {
        String n = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        for (String[] l : LANGUAGES) for (int i = 1; i < l.length; i++) if (l[i].toLowerCase(Locale.ROOT).equals(n)) return l[0];
        return null;
    }

    private static String[] of(String code) {
        for (String[] l : LANGUAGES) if (l[0].equals(code)) return l;
        return LANGUAGES[0];
    }

    static boolean knows(String code) { return of(code)[0].equals(code); }

    /** "Telugu". */
    static String name(String code) { return of(code)[1]; }

    /** As its speakers write it: "తెలుగు". */
    static String ownName(String code) { return of(code)[2]; }

    /** What the service should expect to hear: both languages, and English words in them ("meeting", "stop translating"). */
    static java.util.List<String> expected(String a, String b) {
        java.util.List<String> all = new java.util.ArrayList<>();
        for (String l : new String[]{a, b, "en"}) { String c = "en hi te ta kn ml mr bn gu pa".contains(l) ? l + "-IN" : l; if (!all.contains(c)) all.add(c); }
        return all;
    }

    /**
     * Which of two languages words are in: true for a, false for b, null when nobody can tell. Letters that only one of
     * them has are the surest sign. Without them it is what the service heard (its code, such as "hi-IN", or ""): "aap
     * kaise hain" is no English, and English and French look the same.
     */
    static Boolean spokenIn(String text, String code, String a, String b) {
        Boolean written = writtenIn(text, a, b);
        if (written != null && script(ownName(written ? a : b)) != Character.UnicodeScript.LATIN) return written;
        String heard = base(code);
        return heard.equals(base(a)) ? (Boolean) true : heard.equals(base(b)) ? (Boolean) false : written;
    }

    /** "pt" of "pt-BR". */
    private static String base(String code) { return code.toLowerCase(Locale.ROOT).replaceAll("[-_].*", ""); }

    /**
     * Which of two languages a text is written in, told by its letters: true for a, false for b, null when the letters fit
     * both or neither (English and French).
     */
    static Boolean writtenIn(String text, String a, String b) {
        Character.UnicodeScript sa = script(ownName(a)), sb = script(ownName(b));
        if (sa == sb) return null;
        int na = 0, nb = 0;
        for (int i = 0; i < text.length(); i += Character.charCount(text.codePointAt(i))) {
            Character.UnicodeScript s = script(new String(Character.toChars(text.codePointAt(i))));
            if (s == sa) na++;
            if (s == sb) nb++;
        }
        // Indian and other languages are full of English words; English has no words in their letters.
        if (sa == Character.UnicodeScript.LATIN && nb > 0) na = 0;
        if (sb == Character.UnicodeScript.LATIN && na > 0) nb = 0;
        return na == nb ? null : (Boolean) (na > nb);
    }

    /** The letters a text is written in; Japanese and Korean words may hold Chinese ones. */
    private static Character.UnicodeScript script(String text) {
        for (int i = 0; i < text.length(); i += Character.charCount(text.codePointAt(i))) {
            Character.UnicodeScript s = Character.UnicodeScript.of(text.codePointAt(i));
            if (s != Character.UnicodeScript.COMMON && s != Character.UnicodeScript.INHERITED) return s;
        }
        return Character.UnicodeScript.COMMON;
    }
}
