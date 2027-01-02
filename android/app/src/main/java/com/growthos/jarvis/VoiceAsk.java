package com.growthos.jarvis;

import java.util.Locale;

/**
 * What the owner says about Jarvis's own voice: "change your voice", "use James", "talk in a woman's voice", "speak in my
 * voice", "copy my voice", "use a different voice every time", "which voices do you have", also in Hindi and Telugu ("awaaz badlo",
 * "nee gonthu marchu"). Whole sentences only, so "send a voice message", "voice call ravi" or "awaaz badhao" (louder) keep their meaning.
 * Plain Java (VoiceAskTest); {@link VoiceJobs} does it.
 */
final class VoiceAsk {
    private VoiceAsk() { }

    /** What to do. Else it is the id of a ready voice ({@link VoiceList}). */
    static final String NEXT = "next", NORMAL = "default", MINE = "mine", COPY = "copy", WOMAN = "woman", MAN = "man", LIST = "list", OPEN = "open", EACH = "each on", SAME = "each off";

    /** A word for a voice must be in it, else none of the patterns is tried. */
    private static final Pattern ABOUT = Pattern.compile("voice|awaaz|awaz|aawaz|aawaaz|avaz|avaaz|aavaaz|aavaaj|awaj|awaaj|aavaj|gonthu|gontu|gontuka|gonthulu|swaram|like me|like a (?:wo)?man|like a (?:girl|boy|lady|guy)");

    private static final String YOUR = "(?:(?:your|the|jarvis|jarvis's|jarvis'|its) )?(?:(?:speaking|talking|own) )?", A = "(?:(?:a|an|the|your|that|this|some) )?",
            FOREVER = "(?: (?:from now on|from now|now|again|instead|please|for me|always))*";
    private static final String KIND = "((?:my(?: own)?|female|male|(?:woman|man|girl|boy|lady|gent|guy)(?:'s|s)?|women's|womens|men's|mens|ladies|gents|feminine|masculine|different|another|other|new|next|normal|default|old|original|usual|first|phone(?:'s|s)?"
            + "|deep|deeper|low|heavy|calm|serious|soft|softer|warm|gentle|kind|sweet|cheerful|happy|bright|cute|lively|energetic|funny|clear|news ?reader(?:'s|s)?|presenter(?:'s|s)?|professional|confident|strong|young|younger|friendly|"
            + "james|sarah|sara|alex|lily|lilly|robert|emily|daniel|jessica|sam|olivia)(?:'s|s)?)";
    private static final String SPEAK = "(?:speak|talk|answer|reply|say (?:it|that|this)|read (?:it|that|this)?|respond|chat|sound)(?: to me| with me)?";

    private static final Pattern CHANGE = Pattern.compile("^(?:change|switch|try|swap|shuffle) " + YOUR + "voice" + FOREVER + "$|^next voice" + FOREVER + "$");
    private static final Pattern TO = Pattern.compile("^(?:change|switch|set|turn|make) " + YOUR + "voice (?:to|into|as|like|back to) (?:a |an |the |your )?" + KIND + "(?: (?:voice|one))?" + FOREVER + "$"
            + "|^(?:use|try|take|choose|select|pick|put on|switch to|change to|switch back to|go back to|change back to|go to|i want|i like|give me|let me hear|play) " + A + KIND + " voice" + FOREVER + "$"
            + "|^" + SPEAK + " (?:in|with|using|like) " + A + KIND + " voice" + FOREVER + "$"
            + "|^(?:use|try) " + A + "voice (?:of|called|named) " + KIND + FOREVER + "$|^" + KIND + " voice please$");
    /** "use James": a voice's name alone is enough. */
    private static final Pattern NAME = Pattern.compile("^(?:use|switch to|change to|try|be) (james|sarah|sara|alex|lily|robert|emily|daniel|jessica|sam|olivia)" + FOREVER + "$");
    private static final Pattern BACK = Pattern.compile("^(?:use )?(?:your )?(?:default|normal|old|original) voice$");
    private static final Pattern LIKE = Pattern.compile("^(?:speak|talk|sound|be|answer)(?: to me)? (?:like|as) (me|a (?:woman|girl|lady|man|boy|guy))" + FOREVER + "$|^use my (?:own )?voice" + FOREVER + "$");
    private static final Pattern LEARN = Pattern.compile("^(?:copy|clone|learn|(?:make|do|create|take) (?:a |another |a new )?(?:copy|clone) of) my (?:own )?voice(?: again| now| once more| one more time)*$");
    private static final Pattern EVERY = Pattern.compile("^(?:use|speak in|talk in|answer in|reply in|speak with|talk with|speak using) (?:a |an )?(?:different|new|another|random|changing|many|all(?: the| your)?|several|multiple) voices?(?: (?:every|each) (?:time|answer|reply|sentence|question)| for (?:every|each) (?:answer|reply|question|sentence|time)| always| all the time| while (?:talking|speaking|you talk|you speak))$"
            + "|^(?:use|speak in|talk in|answer in|speak with|talk with) (?:different|many|all(?: the| your)?|several|multiple|random) voices$"
            + "|^(?:keep changing|always change|change) " + YOUR + "voices?(?: (?:every|each) (?:time|answer|reply|question)| always| all the time| automatically| by yourself| on your own)$|^keep changing " + YOUR + "voices?$");
    private static final Pattern STAY = Pattern.compile("^(?:stop|don't keep|do not keep|dont keep) (?:changing|switching) " + YOUR + "voices?(?: (?:every|each) time| always| all the time)?$|^(?:don't|dont|do not) (?:change|switch) " + YOUR + "voice(?: (?:every|each) time| always| all the time| again)?$"
            + "|^(?:use|keep|stay with|stick with|stick to) (?:only )?(?:the same|this|one|that|a single|this one) voice(?: (?:every|each) time| always| all the time| only)?$");
    private static final Pattern WHICH = Pattern.compile("^(?:what|which|how many)(?: (?:other|all|different|kinds? of|ready|new))?(?: the)? voices?(?: (?:do|can|are|have|did) (?:you|there)(?: (?:have|got|use|do|speak|talk|make|change to))?(?: (?:in|with))?| are available| you have| can i (?:choose|use|pick)(?: from)?)?$"
            + "|^(?:list|tell me|name|say) (?:all )?(?:of )?(?:the |your )?(?:available )?voices$|^(?:what|which) voice (?:is this|are you using|do you use|is that)$");
    private static final Pattern SHOW = Pattern.compile("^(?:open|show|show me|go to|take me to) (?:me )?(?:all )?(?:the |your |jarvis |jarvis's )?(?:voices|voice list|voice settings|voices screen|voice page|voices page|voice screen|voice options)$|^(?:i want to )?(?:choose|select|pick) (?:a|your|the|jarvis's) voice$");

    // Hindi in Latin letters, as the phone hears it or HindiScript writes it.
    private static final String H = "(?:aa?w?v?aa?[zj]|voice)", H_MY = "(?:apn[iea] |apki |aapki |tumhari |tumari |teri |jarvis ki )?", H_DO = "(?:karo|kar do|kardo|kar de|karde|kar|kijiye|kar dijiye|karna)",
            H_SAY = "(?:(?:mein|me|main|mai|se) )?(?:bolo|bol|boliye|baat karo|baat kar|jawab do|bola karo|use " + H_DO + "|lagao|laga do|lagado|rakho|" + H_DO + "|badlo|badal do)";
    private static final String H_KIND = "(ladki|larki|ladkiyon|aurat|mahila|lady|female|girl|ladke|larke|ladka|larka|aadmi|admi|mard|purush|male|boy|meri|mere|normal|purani|pehle wali|pahle wali|pehli|original|asli|doosri|dusri|dusre|alag|nayi|nai|naya|agli|aur ek|bhaari|bhari|gehri|moti|pyaari|pyari|meethi|mithi|"
            + "james|sarah|sara|alex|lily|robert|emily|daniel|jessica|sam|olivia)(?: ki| wali| waali)?";
    private static final Pattern H_CHANGE = Pattern.compile("^" + H_MY + H + " (?:ko )?(?:badlo|badal do|badaldo|badal|badliye|badal dijiye|badalna|badal ke bolo|change " + H_DO + "|bdlo)$");
    private static final Pattern H_TO = Pattern.compile("^(?:" + H_MY + H_KIND + "|" + H_KIND + ") " + H + " " + H_SAY + "$|^" + H_MY + H + " " + H_KIND + " " + H_DO + "$");
    private static final Pattern H_EVERY = Pattern.compile("^(?:har baar|har bar|hamesha|har jawab (?:mein|me)|roz) (?:alag|alag alag|nayi|nai|dusri|doosri) " + H + "(?:on)? " + H_SAY + "$|^alag alag " + H + "(?:on)? " + H_SAY + "$|^(?:har baar|har bar) " + H_MY + H + " (?:badlo|badal do|badalte raho|change " + H_DO + ")$|^" + H_MY + H + " badalte raho$");
    private static final Pattern H_STAY = Pattern.compile("^" + H_MY + H + " (?:mat badlo|mat badalo|badalna band " + H_DO + "|badalna band kar|change mat karo)$|^ek hi " + H + " " + H_SAY + "$");
    private static final Pattern H_LEARN = Pattern.compile("^(?:meri|apni|mere) " + H + " (?:ko |ki |ka )?(?:ek )?(?:phir se |fir se |dobara )?(?:(?:copy|clone|nakal) (?:karo|kar do|kardo|kar lo|karlo|kar|kijiye|banao|bana do|bana lo)|seekho|seekh lo|sikho|sikh lo)$");
    private static final Pattern H_WHICH = Pattern.compile("^(?:aapke paas |tumhare paas |tere paas )?(?:kaun(?: kaun)? ?s[ie]|konsi|kaunsi|kitni) " + H + "(?:ein|en|e|on)?(?: (?:hai|hain|he))?(?: (?:tumhare|aapke|tere) paas)?(?: (?:hai|hain))?$|^(?:sab |saari |sari )?" + H + "(?:ein|en|e)? (?:dikhao|batao|sunao)$");

    // Telugu in Latin letters.
    private static final String T = "(?:gonth?u|gonth?uka|swaram|voice)", T_MY = "(?:nee |ni |nii |mee |mi |jarvis |nidhi |needi )?", T_DO = "(?:cheyyi|cheyi|chey|cheyandi|cheyyandi|cheyyu|cheyu)",
            T_SAY = "(?:matladu|maatladu|matladandi|maatlaadu|maatlaadandi|matlaadu|cheppu|pettu|pettandi|vaadu|vadu|vaadandi|use " + T_DO + "|kavali|kaavaali|marchu|maarchu)";
    private static final String T_KIND = "(ammayi|ammai|aada|adavalla|aadavalla|adavari|aadavaari|lady|female|girl|abbayi|abbai|maga|magavalla|mogavalla|magavari|male|boy|naa|na|nadi|normal|patha|paatha|paata|mundu|modati|asalu|original|vere|veroka|inko|inkoka|inkokati|maro|kotha|kottha|lothaina|"
            + "james|sarah|sara|alex|lily|robert|emily|daniel|jessica|sam|olivia)(?: yokka)?";
    private static final Pattern T_CHANGE = Pattern.compile("^" + T_MY + T + "(?: ?(?:ni|nu|nuni))? (?:marchu|maarchu|marchandi|maarchandi|marchuko|marchara|marchi|change " + T_DO + "|maruchu)$");
    private static final Pattern T_TO = Pattern.compile("^(?:" + T_MY + T_KIND + "|" + T_KIND + ") " + T + "(?: ?(?:tho|to|thoti|lo|loki|ki|ku|ni|nu))? " + T_SAY + "$|^" + T_MY + T + "(?: ?(?:ni|nu))? " + T_KIND + " " + T + "(?: ?(?:ki|ku|ga|loki))? (?:marchu|maarchu|change " + T_DO + ")$");
    private static final Pattern T_EVERY = Pattern.compile("^(?:prathi ?saari|prati ?saari|prati ?sari|prathi ?sari|eppudu|roju|okko ?sari|okko ?saari) (?:kotha|kottha|vere|veroka|okko|inko) " + T + "(?: ?(?:tho|to|lo))? " + T_SAY + "$|^(?:prathi ?saari|prati ?saari|prati ?sari|prathi ?sari) " + T_MY + T + " (?:marchu|maarchu|change " + T_DO + ")$|^(?:vere vere|rakarakala) " + T + "(?:lu|la)?(?: ?(?:tho|to|lo|latho))? " + T_SAY + "$");
    private static final Pattern T_STAY = Pattern.compile("^" + T_MY + T + "(?: ?(?:ni|nu))? (?:marchaku|maarchaku|marchavaddu|marchoddu|change cheyyaku|change cheyaku)$|^(?:oke|okate) " + T + "(?: ?(?:tho|to|lo))? " + T_SAY + "$");
    private static final Pattern T_LEARN = Pattern.compile("^(?:malli )?(?:naa|na|nadi) " + T + "(?: ?(?:ni|nu))? (?:malli )?(?:(?:copy|clone) " + T_DO + "|nerchuko|nerchukondi)$");
    private static final Pattern T_WHICH = Pattern.compile("^(?:nee daggara |ni daggara |mee daggara )?(?:enni|em|emi|ye|e|ey) (?:gonth?ulu|gonth?u|voices|voice|swaralu)(?: (?:unnayi|unnai|unnaayi|vunnayi|vunnai))?$|^(?:anni )?(?:gonth?ulu|voices) (?:chupinchu|choopinchu|cheppu)$");

    /** The command for it, or null when the sentence is about something else. */
    static VoiceCommand command(String text) {
        String what = parse(text);
        return what == null ? null : new VoiceCommand(VoiceCommand.Type.CHANGE_VOICE, what);
    }

    /** One of the words above or the id of a voice, or null. */
    static String parse(String text) {
        if (text == null || text.length() > 90) return null;
        String t = bare(text);
        Matcher n = NAME.matcher(t);
        if (n.matches()) return kind(n.group(1));
        if (!ABOUT.matcher(t).find()) return null;
        if (EVERY.matcher(t).matches() || H_EVERY.matcher(t).matches() || T_EVERY.matcher(t).matches()) return EACH;
        if (STAY.matcher(t).matches() || H_STAY.matcher(t).matches() || T_STAY.matcher(t).matches()) return SAME;
        if (CHANGE.matcher(t).matches() || H_CHANGE.matcher(t).matches() || T_CHANGE.matcher(t).matches()) return NEXT;
        if (BACK.matcher(t).matches()) return NORMAL;
        if (WHICH.matcher(t).matches() || H_WHICH.matcher(t).matches() || T_WHICH.matcher(t).matches()) return LIST;
        if (SHOW.matcher(t).matches()) return OPEN;
        if (LEARN.matcher(t).matches() || H_LEARN.matcher(t).matches() || T_LEARN.matcher(t).matches()) return COPY;
        Matcher m = LIKE.matcher(t);
        if (m.matches()) return m.group(1) == null || m.group(1).equals("me") ? MINE : kind(m.group(1).substring(2));
        for (Pattern p : new Pattern[]{TO, H_TO, T_TO}) {
            m = p.matcher(t);
            if (m.matches()) for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) return kind(m.group(g));
        }
        return null;
    }

    /** What the AI brain means with its target: one of the words above or a voice's name; "next" when it is unclear. */
    static String target(String t) {
        String w = t == null ? "" : t.trim().toLowerCase(Locale.ROOT);
        for (String s : new String[]{NEXT, NORMAL, MINE, COPY, WOMAN, MAN, LIST, OPEN, EACH, SAME}) if (w.equals(s)) return s;
        VoiceList.Voice v = VoiceList.byId(w);
        return v != null ? v.id : w.isEmpty() ? NEXT : kind(w);
    }

    /** "ravi's" stays, "please change your voice, Jarvis" becomes "change your voice". */
    private static String bare(String text) {
        String t = Pattern.replaceAll(text.toLowerCase(Locale.ROOT).replace('’', '\''), "[?!.,;:\"]+", " ", "\\s+", " ").trim();
        t = Pattern.replaceAll(t, "^(?:(?:hey|hi|ok|okay|hello|so|and|now|then|boss|jarvis|please|pls|plz|can you|could you|will you|would you|can u|i want you to|i need you to|you should|you can|just|let's|lets) )+", "",
                "(?: (?:please|pls|plz|jarvis|boss|okay|ok|for me|will you|can you|na|yaar|ji|ra|andi|garu))+$", "");
        return t.trim();
    }

    private static String kind(String said) {
        String w = Pattern.replaceAll(said, "'?s$", "").trim();
        switch (w) {
            case "my": case "my own": case "meri": case "mere": case "naa": case "na": case "nadi": case "me": return MINE;
            case "female": case "woman": case "women": case "womens": case "girl": case "lady": case "ladie": case "ladies": case "feminine": case "ladki": case "larki": case "ladkiyon": case "aurat": case "mahila":
            case "ammayi": case "ammai": case "aada": case "adavalla": case "aadavalla": case "adavari": case "aadavaari": case "sweet": case "pyaari": case "pyari": case "meethi": case "mithi": case "cute": return WOMAN;
            case "male": case "man": case "men": case "mens": case "boy": case "guy": case "gent": case "masculine": case "larke": case "larka": case "ladke": case "ladka": case "aadmi": case "admi": case "mard": case "purush":
            case "abbayi": case "abbai": case "maga": case "magavalla": case "mogavalla": case "magavari": return MAN;
            case "normal": case "default": case "old": case "original": case "usual": case "first": case "phone": case "purani": case "pehle wali": case "pahle wali": case "pehli": case "asli":
            case "patha": case "paatha": case "paata": case "mundu": case "modati": case "asalu": return NORMAL;
            case "deep": case "deeper": case "low": case "heavy": case "calm": case "seriou": case "serious": case "strong": case "bhaari": case "bhari": case "gehri": case "moti": case "lothaina": return "james";
            case "soft": case "softer": case "warm": return "daniel";
            case "gentle": case "kind": return "emily";
            case "cheerful": case "happy": case "bright": return "lily";
            case "lively": case "energetic": case "funny": return "alex";
            case "clear": case "newsreader": case "news reader": return "jessica";
            case "presenter": case "professional": return "robert";
            case "confident": return "olivia";
            case "young": case "younger": case "friendly": return "sam";
            case "sara": return "sarah";
            case "lilly": return "lily";
            case "jame": return "james";
            default: return VoiceList.byId(w) != null ? w : VoiceList.byId(w + "s") != null ? w + "s" : NEXT;
        }
    }
}
