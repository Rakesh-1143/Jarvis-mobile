package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Thirteenth look at a sentence, from a fresh set of everyday Telugu, Hinglish and Indian English commands said to the
 * whole app:
 * <ul>
 * <li>Wrong things done: "ravi ko message mat bhejo" typed "message mat" to Ravi, "10 minute baad ravi ko call karna"
 * offered to call at once, "youtube musey" (close it) opened YouTube Music.</li>
 * <li>Said no to: "wifi band mat karo", "amma ki call cheyyaku". Jarvis says okay and does nothing.</li>
 * <li>Heard a little wrong: "ravi ki call che", "ravi ko kaal karo", "alarm theesey".</li>
 * <li>Common wordings not understood yet.</li>
 * </ul>
 * {@link Reword12} calls this and reads what comes back; the same questions are asked before a call or a message.
 * Pure Java.
 */
final class Reword13 {
    private Reword13() { }

    private static final String CHEY = "(?:chey|cheyi|cheyyi|cheyyandi|cheyandi|chesey|cheseyi|cheyyava|cheyava|cheyyu)";
    private static final String KARO = "(?:karo|kar do|kardo|kar de|kar dena|karna|kijiye|kar)";
    private static final String DO = "(?:" + KARO + "|" + CHEY + ")";
    private static final String SEND = "(?:pampu|pampinchu|pampandi|pampey|pampava|pettu|pettandi|bhejo|bhej do|bhej de|bhej dena|bhejna|send " + DO + ")";
    private static final String TO = "([a-z]{2,}?(?:\\s(?!ko\\b|ki\\b|ku\\b|gariki\\b)[a-z]{2,}?)?)(?:\\s?gari)?(?:\\s?(?:ki|ku)|\\s(?:ko|ni|nu))\\s+";
    private static final String SAY = "(?:cheppu|cheppandi|cheppava|bolo|bol do|bol dena|bolna|batao|bata do|bata dena)";

    // ---------- "don't" ----------

    private static final String MAT = "(?:mat\\s+(?:karo|karna|kar|kijiye|bhejo|bhejna|lagao|lagana|bajao|badlo|kholo|hatao|jalao|uthao|uthana|chalao|bujhao|badhao|ghatao|dilana|batao)|na\\s+(?:karo|karna|bhejna))";
    private static final String KU = "(?:(?:chey+|pett|pamp|pampinch|pench|tag+inch|teruv|teray|moos|ves|vey+|aap|aarp|teey|tees|march|petta|pampa|cheya)(?:aku|akandi|aaku|oddu|odhu|ku|kandi)|" + "(?:cheyadam|pampadam|pettadam|cheyyadam)\\s+(?:vaddu|oddu))";
    private static final String DONT = "(?:don't|dont|do not|never|please don't)\\s+(?:call|phone|ring|dial|send|message|text|open|close|play|stop|pause|set|start|turn|switch|put|make|mute|lock|take|delete|cancel|increase|decrease|change|remind|book|order|do)\\b";
    private static final Pattern NEGATIVE = Pattern.compile("^(?:" + DONT + ".*|(?:[a-z\\d]+\\s+){1,7}(?:" + MAT + "|" + KU + "))$");
    /** Telling somebody not to: "ravi ko bolo call mat karna", "message ravi don't come". */
    private static final Pattern TELLS = Pattern.compile(".*\\b(?:cheppu|cheppandi|bolo|bol do|bol dena|batao|bata do|saying|that|ani|ki\\s+mat|tell|yaad|gurth?u|if|because|why|kyu|kyun|enduku)\\b.*");
    private static final Pattern NOT_SENT = Pattern.compile("^" + TO + "(?:(?:message|msg|whatsapp|sms|reply)\\s+)?(?:" + MAT + "|" + KU + ")$");

    /** Only the "don't", or a call that is not to be answered; "ravi ko kuch mat bhejo" was sent as "kuch mat". */
    private static final Pattern NOT_DONE = Pattern.compile("^(?:(?:reply|javabu|jawab) (?:" + MAT + "|" + KU + ")|mat (?:bhejo|bhejna|karo|karna)|pampaku|pampakandi|cheyyaku|vaddu pampaku|" + TO + "(?:kuch bhi|kuch|kuchh|emi|yemi|em) (?:" + MAT + "|" + KU + ")"
            + "|(?:call|phone) (?:uthana mat|mat uthana|mat uthao|uthao mat|ethaku|ettaku|lift cheyyaku|teeyaku)|(?:don't|dont|do not) (?:answer|pick up|lift|attend)(?: (?:it|the call|the phone|this call|call|phone))?)$");

    /** "wifi band mat karo", "amma ki call cheyyaku", "don't open youtube": nothing is to be done. */
    static boolean negative(String t) { return NOT_DONE.matcher(t).matches() || NEGATIVE.matcher(t).matches() && !TELLS.matcher(t).matches(); }

    // ---------- heard a little wrong ----------

    /** Only when the sentence was not understood, and only used when it is understood afterwards. */
    private static final String[][] HEARD = {
            {"\\b(?:chai|che|chei|chay|chy|cheey|chesey|chesthava|chestava|chesthavaa|chestaava|chesi pettu|cheyyagalava|cheyagalava|cheyyi ra|chey ra)$", "chey"},
            {"\\b(?:cal|kaal|col|kol|kall|coll)\\b(?=\\s+(?:chey|cheyi|cheyyi|karo|kar do|karna|lagao|kottu|pettu))", "call"},
            {"\\b(?:fone|phon|pone)\\b", "phone"},
            {"\\b(?:massage|mesage|messege|massege|messej|mesej)\\b", "message"},
            {"\\b(?:theesey|theeseyi|theseyi|teeseyi|tiseyi|tisey|teeseyandi|theseyandi|teeyi|teeyyi|theeyi|tiyyi|thiyyi)$", "teesey"},
            {"\\b(?:choopinchu|choopinchandi|chupinchandi|chupinchava|choopinchava|chupinchey|choopinchey|chupincheyi)$", "chupinchu"},
            {"\\b(?:aarpey|aarpeyi|aarpeseyi|aarpandi|arpu|arpey|arpeyi)$", "aarpu"},
            {"\\b(?:velugu|veluturu|veluthuru|roshni)\\s+(?=penchu|taggichu|tagginchu|pencheyi|taggincheyi|konchem|koncham)", "brightness "},
            {"\\b(?:alaram|alarom|alaarm|alram)\\b", "alarm"},
            {"\\b(?:nimsalu|nimusalu|nimishaalu|nimishalaku|nimusham)\\b", "nimishalu"},
            {"^(?:naaku|naku|nannu|mujhe|muje)\\s+(?!call|phone|message)", ""},
            {"^(?:repati|repu)\\s+(?=alarm\\s)", ""},
            {"\\b(?:puttinaroju|puttina roju|janamdin|janmdin)\\b", "birthday"},
            {"\\b(?:gurtu|gurutu|guruthu)\\b", "gurthu"},
            {"\\b(?:pampandi ra|pampuu|pampuu|pamppu)$", "pampu"},
    };
    private static final Pattern[] HEARD_P = new Pattern[HEARD.length];
    static { for (int i = 0; i < HEARD.length; i++) HEARD_P[i] = Pattern.compile(HEARD[i][0]); }

    /** The sentence with common speech slips put right, or null when there are none. */
    static String heard(String t) {
        String s = t;
        for (int i = 0; i < HEARD.length; i++) s = HEARD_P[i].matcher(s).replaceAll(HEARD[i][1]);
        s = s.replaceAll("\\s+", " ").trim();
        return s.equals(t) ? null : s;
    }

    private static final Pattern CALL_AND_TELL = Pattern.compile("^(?:call|phone|ring)\\s+((?:my\\s+)?[a-z]+(?:\\s[a-z]+)?)\\s+and\\s+(?:tell|say to|inform)\\s+(?:him|her|them)\\s+(?:that\\s+)?(.+)$");

    /**
     * "call amma and tell her i am late": the call, then the words to Amma as a message (Jarvis can't talk on a call).
     * When the call was refused, "her" was whoever was messaged before. Any other sentence as it is.
     */
    static String callAndTell(String text) {
        Matcher m = CALL_AND_TELL.matcher(Reword12.plain(text == null ? "" : text));
        return m.matches() ? "call " + m.group(1) + " and message " + m.group(1) + " saying " + m.group(2) : text;
    }

    private static final String TELL = "(?:cheppu|cheppandi|bolo|bol do|bol dena|bhejo|bhej do|pampu|pampinchu)";
    private static final Pattern TWO_PEOPLE = Pattern.compile("^([a-z]+(?:\\s[a-z]+)?\\s?(?:ko|ki|ku)\\s+.+?\\s+" + TELL + ")\\s+(?:aur|mariyu|and|inka|phir|tarvata)\\s+([a-z]+(?:\\s[a-z]+)?\\s?(?:ko|ki|ku)\\s+.+?\\s+" + TELL + ")$");
    private static final Pattern JOINED = Pattern.compile("^(.+?)\\s+(chesi|vesi|petti|aapi|teesi|karke|kar ke)\\s+(.+)$");
    private static final String[][] JOINERS = {{"chesi", "chey"}, {"vesi", "veyyi"}, {"petti", "pettu"}, {"aapi", "aapu"}, {"teesi", "teesey"}, {"karke", "karo"}, {"kar ke", "karo"}};

    /** Two jobs said as one sentence without a plain "and" between them, or null. */
    static java.util.List<String> jobs(String text) {
        String t = Reword12.plain(text);
        Matcher m = TWO_PEOPLE.matcher(t);
        return m.matches() && message(m.group(1)) && message(m.group(2)) ? java.util.Arrays.asList(m.group(1), m.group(2)) : null;
    }

    /** "wifi off chesi bluetooth on chey", when the other rules found one job only; null when it is one. */
    static java.util.List<String> joined(String text) {
        Matcher m;
        String t = Reword12.plain(text);
        if (!(m = JOINED.matcher(t)).matches()) return null;
        String first = m.group(1);
        for (String[] j : JOINERS) if (j[0].equals(m.group(2))) first += " " + j[1];
        VoiceCommand a = VoiceCommand.parse(first), b = VoiceCommand.parse(m.group(3));
        // "ravi ki phone chesi cheppu …" is one message, and words of a message or a reminder stay whole.
        if (a.type == VoiceCommand.Type.UNKNOWN || b.type == VoiceCommand.Type.UNKNOWN || OWN_WORDS.contains(a.type) || a.type == VoiceCommand.Type.CALL || b.type == VoiceCommand.Type.REMINDER || b.type == VoiceCommand.Type.REMINDER_PLAN || b.type == VoiceCommand.Type.NOTE) return null;
        return java.util.Arrays.asList(first, m.group(3));
    }

    private static final java.util.Set<VoiceCommand.Type> OWN_WORDS = java.util.EnumSet.of(VoiceCommand.Type.SEND_MESSAGE, VoiceCommand.Type.SEND_LATER, VoiceCommand.Type.SMS, VoiceCommand.Type.EMAIL, VoiceCommand.Type.REPLY,
            VoiceCommand.Type.REMINDER, VoiceCommand.Type.REMINDER_PLAN, VoiceCommand.Type.NOTE, VoiceCommand.Type.REMEMBER, VoiceCommand.Type.CANCEL);

    private static boolean message(String t) {
        VoiceCommand v = VoiceCommand.parse(t);
        return v.type == VoiceCommand.Type.SEND_MESSAGE && !v.message.isEmpty() && !Reword12.nobody(v.target);
    }

    private static final Pattern NAME_CALL = Pattern.compile("^([a-z]+(?:\\s[a-z]+)?)\\s+(?:call|phone)$");
    private static final Pattern REPLY_TO = Pattern.compile("^reply\\s+([a-z]+)\\s+(?!is\\b|was\\b|will\\b|has\\b|ne\\b|ki\\b|ko\\b|ku\\b|and\\b|aur\\b|said\\b|ka\\b)(.+)$");

    /** "reply ravi ok" with a contact Ravi: "ok" to Ravi, not "ravi ok" to whoever wrote last. Any other command as it is. */
    static VoiceCommand replyTo(String text, VoiceCommand c, java.util.function.Predicate<String> contact) {
        if (c.type == VoiceCommand.Type.UNKNOWN) { // "ravi call"
            Matcher n = NAME_CALL.matcher(Reword12.plain(text));
            return n.matches() && contact.test(n.group(1)) ? new VoiceCommand(VoiceCommand.Type.CALL, n.group(1)) : c;
        }
        if (c.type != VoiceCommand.Type.REPLY) return c;
        Matcher m = REPLY_TO.matcher(Reword12.plain(text));
        return m.matches() && contact.test(m.group(1)) ? VoiceCommand.message(m.group(1), m.group(2)) : c;
    }

    // ---------- a part of the day without the hour ----------

    private static final String PARTS = "(subah|savere|udayam|poddunna|poddunne|dopahar|madhyahnam|madhyanam|shaam|sham|saayantram|sayantram|sayankalam|raat|raatri|ratri)";
    private static final Pattern PART_SEND = Pattern.compile("^(?:(?:ee roju|aaj|ivala|today)\\s+)?" + PARTS + "\\s+(?:ko\\s+)?" + TO + "(?:(?:message|msg|whatsapp)\\s+" + SEND + "\\s+(?:ki\\s+)?(.+?)(?:\\s+ani)?|(.+?)\\s+(?:ani\\s+)?(?:(?:message|msg)\\s+)?" + SEND + ")$");
    private static final Pattern PART_CALL = Pattern.compile("^(?:(?:ee roju|aaj|ivala)\\s+)?" + PARTS + "\\s+(?:ko\\s+)?" + TO + "(?:call|phone)\\s+(?:" + DO + "|lagana|lagao)$");
    private static final Pattern PART_REMIND = Pattern.compile("^(?:(?:ee roju|aaj)\\s+)?" + PARTS + "\\s+(?:ko\\s+)?(.+?)\\s+(?:gurth?u\\s*" + CHEY + "|yaad\\s+(?:dilana|dila dena|dila do|dilao))$");

    /** The hours Jarvis uses for a part of the day alone, as for "tomorrow morning"; they are read back. */
    private static String hourOf(String part) {
        return part.matches("subah|savere|udayam|poddunn[ae]") ? "at 8 am" : part.matches("dopahar|madhy.*") ? "at 2 pm" : part.matches("r.*") ? "at 9 pm" : "at 6 pm";
    }

    /** "sayantram ravi ki hi pampu" was sent at once: it is for this evening. */
    private static String partOfDay(String t) {
        if (t.matches(".*(?:nnara\\s?(?:ki|ku)|\\b(?:alarm|timer))\\b.*")) return null;
        Matcher m = PART_SEND.matcher(t);
        if (m.matches()) {
            String words = m.group(3) != null ? m.group(3) : m.group(4);
            return words.matches("\\d.*") || Reword12.nobody(m.group(2)) || NOT_WORDS.matcher(words).matches() ? null : "schedule a message to " + m.group(2) + " " + hourOf(m.group(1)) + " saying " + words;
        }
        if ((m = PART_CALL.matcher(t)).matches()) return Reword12.nobody(m.group(2)) ? null : "remind me " + hourOf(m.group(1)) + " to call " + m.group(2);
        return null;
    }

    // ---------- "not him, her" ----------

    private static final Pattern NOT_HIM = Pattern.compile("^(?:no\\s+|kaadu\\s+|nahi\\s+)?(?:not\\s+[a-z]+|[a-z]+(?:\\s?(?:ki|ku|ko))?\\s+(?:kaadu|kadu|vaddu|nahi|nahin))\\s+((?:call|phone|message|text)\\s+[a-z]+.*|[a-z]+\\s?(?:ki|ku|ko)\\s+.+)$");

    // ---------- groceries said in a row ----------

    private static final java.util.Set<String> FOOD = new java.util.HashSet<>(java.util.Arrays.asList(("paalu doodh milk guddlu gudlu ande anda eggs egg bread perugu dahi curd biyyam chawal rice atta maida uppu namak salt sugar chini cheeni panchadara chakkera tea chai coffee butter ghee neyyi oil noone nune tel paneer cheese biscuits "
            + "chips sabbu sabun soap shampoo toothpaste tomato tomatoes tamatar tamata ullipayalu ullipayi onions onion pyaz pyaaz aloo potato potatoes bangaladumpa carrot beans mirchi mirapakayalu garlic lehsun vellulli ginger adrak allam bananas banana kela aratipallu apple apples pappu dal daal besan rava sooji kothimeera dhaniya karivepaku lemon nimbu nimmakaya fish chicken mutton water juice maggi").split(" ")));
    private static final Pattern LIST = Pattern.compile("^(?:my\\s+|naa\\s+|meri\\s+)?(shopping|grocery)\\s+list\\s+(?:lo|mein|me)\\s+((?:[a-z]+\\s+){2,8})(?:add\\s+" + DO + "|" + DO + "|daalo|dalo|daal do|dal do|pettu|likho|rayi)$|^add\\s+((?:[a-z]+\\s+){2,8})to\\s+(?:my\\s+|the\\s+)?(shopping|grocery)\\s+list$");

    /** "shopping list lo paalu guddlu bread add chey": three things, so that taking off one keeps the others. */
    private static String groceries(String t) {
        Matcher m = LIST.matcher(t);
        if (!m.matches()) return null;
        String[] words = (m.group(2) != null ? m.group(2) : m.group(3)).trim().split("\\s+");
        StringBuilder b = new StringBuilder();
        int n = 0;
        for (String w : words) {
            if (w.matches("aur|mariyu|and|add")) continue;
            if (!FOOD.contains(w)) return null;
            b.append(n++ == 0 ? "" : ", ").append(w);
        }
        return n < 2 ? null : "add " + b + " to my " + (m.group(1) != null ? m.group(1) : m.group(4)) + " list";
    }

    // ---------- the verb first ----------

    private static final Pattern VERB_FIRST = Pattern.compile("^(pampu|pampinchu|bhejo|bhej do|cheppu|bolo|bol do|pettu|lagao|laga do|penchu|tag+in?chu|badhao|kam karo|teruvu|kholo|khol do|aapu|aapey|band karo|band kar do|bandh karo|chupinchu|dikhao|chalao|bajao|jalao|bujhao|on chey|off chey|on karo|off karo|open chey|open karo|close chey|close karo|hatao|teesey)\\s+(.+)$");
    private static final Pattern NAME_LAST = Pattern.compile("^(.+?)\\s+(pampu|pampinchu|bhejo|bhej do|cheppu|bolo|bol do)\\s+([a-z]{3,}(?:\\s[a-z]{3,})?)\\s+(ki|ku|ko)$");

    /** "kholo whatsapp", "cheppu ravi ki nenu vastunna ani", "hi pampu ravi ki": the same with the verb last; else null. */
    static String verbFirst(String t) {
        Matcher m = VERB_FIRST.matcher(t);
        if (m.matches()) return m.group(2) + " " + m.group(1);
        return (m = NAME_LAST.matcher(t)).matches() && !Reword12.nobody(m.group(3)) ? m.group(3) + " " + m.group(4) + " " + m.group(1) + " " + m.group(2) : null;
    }

    // ---------- half and quarter hours ----------

    private static final String[] HOURS = {"ek|okati|one", "do|rendu|two", "teen|moodu|mudu|three", "chaa?r|naa?lugu|four", "paa?nch|aidu|five", "che|chhe|chah|aaru|six", "saat|edu|yedu|seven", "aath|enimidi|eight", "nau|tommidi|thommidi|nine",
            "das|padi|ten", "gyaa?rah|padakondu|eleven", "baa?rah|pannendu|twelve"};
    private static final String HOUR = "(\\d{1,2}|" + String.join("|", HOURS) + ")";
    private static final Pattern HINDI_PART = Pattern.compile("\\b(saa?dh?e|saa?rhe|sawa|savaa?|paune|pone)\\s+" + HOUR + "\\s+(?=baje)");
    private static final Pattern TELUGU_PART = Pattern.compile("\\b" + HOUR + "(?:\\s+(?:gantala|ganta))?\\s+(mupp?aa?vu|paa?vu|mupa?ppaavu)(?=\\s+(?:ki|ku|gantalaku|gantalaki))|\\b" + HOUR + "\\s?(?:mup+aa?vu)(?=\\s?(?:ki|ku)\\b)");

    /** "sade paanch baje" → "5 30 baje", "sawa saat baje" → "7 15 baje", "yedu mupavu ki" → "7 45 ki"; else null. */
    static String quarters(String t) {
        Matcher m = HINDI_PART.matcher(t);
        if (m.find()) {
            int h = hour(m.group(2));
            String w = m.group(1);
            if (h < 1 || h > 12) return null;
            String at = w.matches("saa?dh?e|saa?rhe") ? h + " 30" : w.matches("sawa|savaa?") ? h + " 15" : (h == 1 ? 12 : h - 1) + " 45";
            return t.substring(0, m.start()) + at + " " + t.substring(m.end());
        }
        if (!(m = TELUGU_PART.matcher(t)).find()) return null;
        int h = hour(m.group(1) != null ? m.group(1) : m.group(3));
        return h < 1 || h > 12 ? null : t.substring(0, m.start()) + h + (m.group(2) != null && m.group(2).startsWith("p") ? " 15" : " 45") + t.substring(m.end());
    }

    private static final String A_TIME = "(?:repu|repati|kal|parso|ellundi|yellundi|aaj|ivala|udayam|poddunna|subah|shaam|sham|sayantram|saayantram|ratri|raatri|raat|madhyahnam|dopahar)";
    private static final Pattern NOT_A_NAME = Pattern.compile("^(?:.+\\s)?" + A_TIME + "\\s+(?:.+\\s)?\\d.*$|^.+\\s(?:ki|ko|ku)\\s+(?:.+\\s)?\\d.*$|^.*(?:ki|ku)\\s+\\d+ (?:am|pm)$");

    /** Read as somebody called "ravi ko ellundi 9": the day and the time are not part of the name. */
    static boolean wrongName(VoiceCommand c) {
        return (c.type == VoiceCommand.Type.SEND_MESSAGE || c.type == VoiceCommand.Type.CALL) && c.target != null && NOT_A_NAME.matcher(c.target).matches();
    }

    /** The number a word stands for ("aidu" is "5"), else the word: the parser reads "ఐదు" as "5". */
    static String digits(String w) {
        int h = hour(w);
        return h > 0 && !w.matches("\\d+") ? "" + h : w.equals("padihenu") ? "15" : w.equals("iravai") ? "20" : w.equals("muppai") ? "30" : w.matches("gantala(?:ku|ki)") ? "ki" : w;
    }

    private static final Pattern NAME_KI = Pattern.compile("(?<=^|\\s)([a-z]{2,}[a-z])(ki|ku)(?=\\s)");
    private static final Pattern NOT_NAME_KI = Pattern.compile("(?:[a-z]*u)?nnara|gantala|nimishala|int|repati|ivalti|eppati|ippati|roju|nel|vaaraani|sari|poddunna|madhyahnani|ratri|dani|deeni|andari|evari|vallan?|sayantrani|udayani|cal");

    /** "raviki vastanu ani message pettu", as Telugu is written: "ravi ki vastanu …"; null when there is none. */
    static String nameKi(String t) {
        Matcher m = NAME_KI.matcher(t);
        while (m.find()) if (m.group(1).endsWith("nnara") || !Reword12.nobody(m.group(1)) && !NOT_NAME_KI.matcher(m.group(1)).matches()) return t.substring(0, m.start()) + m.group(1) + " " + m.group(2) + t.substring(m.end());
        return null;
    }

    private static final Pattern HOUR_SAID = Pattern.compile("\\b(" + String.join("|", HOURS) + ")\\s+(?=(?:gantala|baje\\b|nimishal|nimisham|minute|(?:thirty|muppai|tees)\\s+(?:ki|baje)))|(?<=\\b(?:udayam|poddunna|poddunne|sayantram|saayantram|ratri|raatri|madhyahnam|repu|ellundi) )(" + String.join("|", HOURS) + ")\\s+(?=(?:ki|ku)\\b)");

    /** "aidu vandalu", "paanch sau": the amount said alone ("500", not "550"). */
    private static final Pattern HUNDREDS = Pattern.compile("\\b(" + String.join("|", HOURS) + ")\\s+(vandalu|vandala|vanda|sau|hazaa?r|velu|veyyi)\\b(?!\\s+(?:\\d|" + String.join("|", HOURS) + "|pachaa?s|yaa?bhai|iravai|bees)\\b)");

    /** "aaru gantalaku", "nau baje": the hour as a number, and "gantannara" (an hour and a half) as minutes; else null. */
    static String numbers(String t) {
        String s = t.replaceAll("\\b(?:gantannara|ganta nnara|ganta ara|oka gantannara|dedh gh?ant[ae])\\b", "90 minutes").replaceAll("\\b(?:rendunnara gantalu?|rendunnara gantala|dhaa?i gh?ant[ae])\\b", "150 minutes")
                .replaceAll("\\b(?:araganta|ara ganta|aadh[ae] gh?ant[ae])\\b", "30 minutes").replaceAll("\\b(?:paa?vu ganta|paav gh?ant[ae])\\b", "15 minutes").replaceAll("\\b(?:mupp?aa?vu ganta|paun[ae] gh?ant[ae])\\b", "45 minutes");
        Matcher half = Pattern.compile("\\b(" + String.join("|", HOURS) + ")nnara\\s?(?=(?:ki|ku|gantalaku)\\b)").matcher(s); // "aidunnaraki"
        if (half.find()) s = s.substring(0, half.start()) + hour(half.group(1)) + " 30 " + s.substring(half.end());
        Matcher much = HUNDREDS.matcher(s);
        if (much.find()) s = s.substring(0, much.start()) + hour(much.group(1)) + (much.group(2).matches("h.*|velu|veyyi") ? "000" : "00") + s.substring(much.end());
        Matcher m = HOUR_SAID.matcher(s);
        StringBuffer b = new StringBuffer();
        while (m.find()) m.appendReplacement(b, hour(m.group(1) != null ? m.group(1) : m.group(2)) + " ");
        s = m.appendTail(b).toString();
        return s.equals(t) ? null : s;
    }

    private static int hour(String w) {
        if (w.matches("\\d+")) return Integer.parseInt(w);
        for (int i = 0; i < HOURS.length; i++) if (w.matches(HOURS[i])) return i + 1;
        return 0;
    }

    // ---------- "10 minute baad" ----------

    private static final String N = "(\\d{1,3}|half|aadhe|aadha|ara|ek|oka|do|rendu|teen|moodu|chaa?r|naa?lugu|paa?nch|aidu|das|padi|pandrah|padihenu|bees|iravai|tees|muppai)";
    private static final String UNIT = "(minutes?|mins?|minat|ghante|ghanta|ghanton|hours?|nimishala|nimishalu|nimishal|nimisham|gantala|gantalu|gantal|ganta)";
    private static final String REL = "(?:" + N + "\\s+)?" + UNIT + "\\s*(?:ke\\s+baad|baad|mein|me|tarvata|taruvata|tarvatha|taruvatha|tharvatha|taravata|ayyaka|lo)";
    private static final Pattern CALL_REL = Pattern.compile("^" + REL + "\\s+" + TO + "(?:call|phone)\\s+(?:" + DO + "|lagana|lagao|laga dena)$|^" + TO + REL + "\\s+(?:call|phone)\\s+(?:" + DO + "|lagana|lagao|laga dena)$");
    private static final Pattern CALL_AT = Pattern.compile("^((?:(?:kal|repu|aaj|ee roju)\\s+)?(?:(?:subah|savere|udayam|poddunna|dopahar|madhyahnam|shaam|sham|saayantram|sayantram|raat|raatri|ratri)\\s+)?(?:ko\\s+)?\\d{1,2}(?:[: ]\\d{2})?\\s+(?:gantalaku|gantalaki|ki|ku|baje))\\s+" + TO + "(?:call|phone)\\s+(?:" + DO + "|lagana|lagao|laga dena)$");
    private static final Pattern SEND_REL = Pattern.compile("^" + REL + "\\s+" + TO + "(?:(?:message|msg|whatsapp)\\s+" + SEND + "\\s+(?:ki\\s+)?(.+?)(?:\\s+ani)?|(.+?)\\s+(?:ani\\s+)?(?:(?:message|msg)\\s+)?" + SEND + ")$");
    private static final Pattern SEND_REL2 = Pattern.compile("^" + TO + REL + "\\s+(?:(?:message|msg|whatsapp)\\s+" + SEND + "\\s+(?:ki\\s+)?(.+?)(?:\\s+ani)?|(.+?)\\s+(?:message\\s+)?" + SEND + ")$");
    private static final Pattern REMIND_REL = Pattern.compile("^(?:naku\\s+|naaku\\s+|mujhe\\s+)?" + REL + "\\s+(?:gurth?u\\s*" + CHEY + "|yaad\\s+(?:dilana|dila dena|dila do|dilao))\\s+(?:ki\\s+)?(.+)$");

    /** "10 nimishallo gas off cheyyamani gurthu chey", "gas band karna yaad dila 10 minute me". */
    private static final Pattern REMIND_REL2 = Pattern.compile("^(?:naku\\s+|naaku\\s+|mujhe\\s+)?" + REL + "\\s+(?!" + SAY + ")(.+?)\\s+(?:ani\\s+|ki\\s+)?(?:gurth?u\\s*" + CHEY + "|yaad\\s+(?:dila|dilana|dila dena|dila do|dilao)|(?<=karna hai |cheyyali |karna )(?:bata dena|batana|cheppu))$");
    private static final Pattern REMIND_REL3 = Pattern.compile("^(.+?)\\s+(?:gurth?u\\s*" + CHEY + "|yaad\\s+(?:dila|dilana|dila dena|dila do|dilao))\\s+" + REL + "$");

    /** "in 30 minutes" for a number and a unit said in Hindi or Telugu, or null. */
    private static String in(String n, String unit) {
        boolean hours = unit.startsWith("h") || unit.startsWith("g");
        if (n == null) return hours ? "in 1 hour" : null;
        if (n.matches("half|aadhe|aadha|ara")) return hours ? "in 30 minutes" : null;
        String[][] words = {{"ek", "1"}, {"oka", "1"}, {"do", "2"}, {"rendu", "2"}, {"teen", "3"}, {"moodu", "3"}, {"chaa?r|naa?lugu", "4"}, {"paa?nch|aidu", "5"}, {"das|padi", "10"}, {"pandrah|padihenu", "15"}, {"bees|iravai", "20"}, {"tees|muppai", "30"}};
        for (String[] w : words) if (n.matches(w[0])) n = w[1];
        return "in " + n + (hours ? n.equals("1") ? " hour" : " hours" : " minutes");
    }

    /** A call, message or reminder after a while: a call becomes a reminder to call, as "call ravi after 10 minutes" does. */
    static String after(String t) {
        Matcher m = CALL_REL.matcher(t);
        if (m.matches()) {
            boolean first = m.group(3) != null;
            String who = first ? m.group(3) : m.group(4), in = first ? in(m.group(1), m.group(2)) : in(m.group(5), m.group(6));
            return in == null || Reword12.nobody(who) ? null : "remind me " + in + " to call " + who;
        }
        if ((m = CALL_AT.matcher(t)).matches()) {
            String at = Reword12.when(m.group(1));
            return at == null || Reword12.nobody(m.group(2)) ? null : "remind me " + at + " to call " + m.group(2);
        }
        if ((m = SEND_REL.matcher(t)).matches()) {
            String in = in(m.group(1), m.group(2)), words = m.group(4) != null ? m.group(4) : m.group(5);
            return in == null || Reword12.nobody(m.group(3)) || NOT_WORDS.matcher(words).matches() ? null : "schedule a message to " + m.group(3) + " " + in + " saying " + words;
        }
        if ((m = SEND_REL2.matcher(t)).matches()) {
            // "ravi ki 10 nimishallo vastunna ani pampu": the time belongs to the words, unless they are a greeting.
            String in = in(m.group(2), m.group(3)), words = m.group(4) != null ? m.group(4) : m.group(5);
            boolean said = m.group(4) != null || EndsInTime.wish(words);
            return in == null || !said || Reword12.nobody(m.group(1)) || NOT_WORDS.matcher(words).matches() ? null : "schedule a message to " + m.group(1) + " " + in + " saying " + words;
        }
        if ((m = REMIND_REL2.matcher(t)).matches()) { String in = in(m.group(1), m.group(2)); return in == null ? null : "remind me " + in + " to " + m.group(3); }
        if ((m = REMIND_REL3.matcher(t)).matches()) { String in = in(m.group(2), m.group(3)); return in == null ? null : "remind me " + in + " to " + m.group(1); }
        if ((m = REMIND_REL.matcher(t)).matches()) { String in = in(m.group(1), m.group(2)); return in == null ? null : "remind me " + in + " to " + m.group(3); }
        return null;
    }

    private static final Pattern NOT_WORDS = Pattern.compile("(?:(?:oka |ek )?(?:message|msg|whatsapp|sms|photo|video|location)|(?:(?:na|naa|meri|my|apni) )?location|\\d+(?: (?:rupees|rs|rupaye|rupayalu))?)");

    // ---------- every day ----------

    private static final String DAILY = "(?:roz|rozana|rojoo|roju|rojuu|prathi roju|prati roju|har roz|har din|har)";
    private static final Pattern EVERY = Pattern.compile("^" + DAILY + "\\s+((?:(?:subah|savere|udayam|poddunna|shaam|sham|saayantram|sayantram|raat|raatri|ratri)\\s+)?(?:ko\\s+)?\\d{1,2}(?:[: ]\\d{2})?\\s+(?:gantalaku|gantalaki|ki|ku|baje))\\s+" + TO
            + "(?:(?:message|msg|whatsapp)\\s+" + SEND + "\\s+(?:ki\\s+)?(.+?)(?:\\s+ani)?|(.+?)\\s+(?:ani\\s+)?(?:(?:message|msg)\\s+)?" + SEND + ")$");
    /** "roju ratri 9 ki mandulu gurthu chey" was one reminder, tonight. */
    private static final Pattern EVERY_REMIND = Pattern.compile("^" + DAILY + "\\s+((?:(?:subah|savere|udayam|poddunn[ae]|dopahar|madhyahnam|shaam|sham|saayantram|sayantram|raat|raatri|ratri)\\s+)?(?:ko\\s+)?(?:\\d{1,2}(?:[: ]\\d{2})?|" + String.join("|", HOURS) + ")\\s+(?:gantalaku|gantalaki|ki|ku|baje))\\s+(.+?)\\s+(?:ani\\s+)?(?:gurth?u\\s*" + CHEY + "|yaad\\s+(?:dilana|dila dena|dila do|dilao))$");
    private static final Pattern EVERY_WEEK = Pattern.compile("^(?:har|prathi|prati|every)\\s+([a-z]+)\\s+(?:ko\\s+|roju\\s+)?(.+)$");

    /** "roz 9 baje ravi ko good morning bhejo", "har somvar 10 baje …": the repeating message, or null. */
    static String every(String t) {
        Matcher r = EVERY_REMIND.matcher(t);
        if (r.matches()) { String n = numbers(r.group(1)), at = Reword12.when(n == null ? r.group(1) : n); return at == null || at.startsWith("tomorrow") ? null : "remind me every day " + at + " to " + r.group(2); }
        String day = "day", s = t;
        Matcher w = EVERY_WEEK.matcher(t);
        java.time.DayOfWeek d = w.matches() ? AskUnclear.day(w.group(1)) : null;
        if (d != null) { day = d.name().toLowerCase(Locale.ROOT); s = "roz " + w.group(2); }
        Matcher m = EVERY.matcher(s);
        if (!m.matches()) return null;
        String at = Reword12.when(m.group(1)), words = m.group(3) != null ? m.group(3) : m.group(4);
        if (at == null || Reword12.nobody(m.group(2)) || NOT_WORDS.matcher(words).matches()) return null;
        return "every " + day + " " + at + " send " + words + " to " + m.group(2);
    }

    private static final Pattern WEEKLY = Pattern.compile("^(?:prathi|prati|every|har)\\s+([a-z]+)\\s+(?:ko\\s+|naadu\\s+|roju\\s+)?(?!\\d)(.+?)\\s+(?:gurth?u\\s*" + CHEY + "|yaad\\s+(?:dilana|dila dena|dila do|dilao))$");
    private static final Pattern MUST_WAKE = Pattern.compile("^((?:(?:kal|repu)\\s+)?(?:" + "(?:subah|savere|udayam|poddunna|poddunne)\\s+)?(?:ko\\s+)?\\d{1,2}(?:[: ]\\d{2})?\\s+(?:gantalaku|gantalaki|ki|ku|baje))\\s+(?:levali|nidra levali|uthna hai|uthana hai|uthna)(?:\\s+(?:alarm\\s+)?(?:pettu|laga do|lagao|set " + DO + "))?$"
            + "|^((?:kal\\s+)?(?:subah\\s+)?)(?:jaldi\\s+)?(?:uthna|uthana)\\s+hai\\s+(\\d{1,2}(?:[: ]\\d{2})?\\s+baje)$");

    /** "repu 5 ki levali", "kal 5 baje uthna hai": an alarm, in the morning. */
    private static String wake(String t) {
        Matcher m = MUST_WAKE.matcher(t);
        if (!m.matches()) return null;
        String at = Reword12.when(m.group(1) != null ? m.group(1) : m.group(2) + m.group(3));
        return at == null ? null : "set an alarm for " + at.replaceFirst("^(tomorrow )?at ", "");
    }

    // ---------- whole sentences ----------

    /** Commands with a part missing: Jarvis then asks for it ("When should I remind you?", "Which alarm?"). "Not now, call later" was called at once. */
    private static final String[][] ASKS = {
            {"^wish\\s+((?:my\\s+)?[a-z]+)\\s+(?!.*\\bat\\b)(.+?)\\s+((?:on\\s+.+|tomorrow))$", "send $2 to $1 $3"},
            {"^(?:abhi nahi|abhi nahin|abhi mat|ippudu kaadu|ippudu vaddu)\\s+(?:baad mein|baad me|thodi der baad|taruvata|tarvata|konchem sepu ayyaka)\\s+" + TO + "(?:call|phone)\\s+(?:" + DO + "|lagana|lagao)$|^" + TO + "(?:abhi nahi|abhi nahin|abhi mat|ippudu kaadu|ippudu vaddu)\\s+(?:baad mein|baad me|thodi der baad|taruvata|tarvata)\\s+(?:call|phone)\\s+(?:" + DO + "|lagana|lagao)$", "remind me to call $1$2"},
            {"^(?:aaj|kal|repu|ivala|ee roju)\\s+(?:ka\\s+)?alarm\\s+(?:mat " + "(?:bajao|bajana|karo)" + "|vaddu|oddu|nahi chahiye|nahin chahiye|band " + KARO + "|off " + DO + "|teesey|hata do|hatao|cancel " + DO + ")$", "delete the alarm"},
            {"^(?:mujhe\\s+|naku\\s+|nenu\\s+)?(?:kal|repu)\\s+(?:subah\\s+|udayam\\s+|poddunn[ae]\\s+)?(?:jaldi\\s+|tondaraga\\s+|thondaraga\\s+)?(?:uthna hai|uthana|utha dena|levali|lepu|lepandi)$", "set an alarm"},
    };
    private static final Pattern[] ASKS_P = compile(ASKS);

    /** "abhi nahi baad mein ravi ko call karna": "remind me to call ravi". Any other sentence as it is. */
    static String asks(String text) {
        String t = Reword12.plain(text == null ? "" : text);
        for (int i = 0; i < ASKS.length; i++) {
            Matcher m = ASKS_P[i].matcher(t);
            if (m.matches()) {
                String said = ASKS[i][1];
                for (int g = m.groupCount(); g >= 1; g--) said = said.replace("$" + g, m.group(g) == null ? "" : m.group(g));
                return said;
            }
        }
        return text;
    }

    /** Read as something else before. */
    private static final String[][] SURE = {
            {"^whatsapp\\s+((?:my\\s+)?[a-z]+)\\s+(video|voice|audio) call$", "whatsapp $2 call $1"},
            {"^tell (?:me )?(?:the )?time(?: now)?$", "what time is it"},
            {"^" + TO + "(?:call|phone)\\s+(?:chesi|karke|kar ke)\\s+(?!speaker)(.+?)\\s+(?:ani\\s+)?" + SAY + "$", "message $1 saying $2"},
            {"^(ring|ringer|ringtone|call|alarm|notification|media)\\s+(?:volume|sound|awaaz)\\s*(?:ni\\s+)?(?:penchu|pencheyi|badhao|badha do|zyada " + KARO + ")$", "increase $1 volume"},
            {"^(ring|ringer|ringtone|call|alarm|notification|media)\\s+(?:volume|sound|awaaz)\\s*(?:ni\\s+)?(?:tag+in?chu|kam " + KARO + "|ghatao)$", "decrease $1 volume"},
            // The time was left out, or read as part of the words.
            {"^(?:message|msg|text|whatsapp|tell|inform)\\s+((?:my\\s+)?[a-z]+)\\s+(on\\s+(?:" + LaterDay.WEEK_WORDS + "))\\s+(?:(morning)|(afternoon)|(evening)|(night))\\s+that\\s+(.+)$", "%"},
            {"^remind me\\s+(.*\\b)(morning|afternoon|evening|night)\\s+(\\d{1,2}(?::\\d{2})?)\\s+(to|about|that)\\s+(.+)$", "%"},
            {"^play\\s+(?:me\\s+)?(?:(?:one|a|some|any)\\s+)?(?:good|nice|random|super|mass)\\s+songs?$|^put\\s+(?:some|a|one|any)\\s+songs?$", "play music"},
            {"^close\\s+(?:the\\s+)?(wi ?fi|bluetooth|torch|flashlight|hotspot|mobile data|data)$", "turn off $1"},
            {"^open\\s+the\\s+(wi ?fi|bluetooth|torch|flashlight|hotspot|mobile data)$", "turn on $1"},
            // Not that one: these were done the wrong way.
            {"^(?:reply|javabu|jawab)\\s+" + DO + "\\s+(.+?)\\s+ani$", "reply $1"},
            {"^(?:naa|na|meri|mera|mere|my)\\s+((?:bike|car|gaadi|gadi|bandi|scooter|vehicle|aadhaa?r|pan|passport|account|gate|locker|room|flat|house|seat|pnr|policy|consumer)(?:\\s+card)?)\\s+(?:ka\\s+|ki\\s+)?(number|code)\\s+(?:enti|emiti|cheppu|kya hai|kya tha|batao)$", "what is my $1 $2"},
            {"^(?:whatsapp\\s+)?video call\\s+(?:kaadu|vaddu|nahi|nahin|mat " + KARO + ")\\s+(?:normal |voice |phone |audio )?call\\s+" + TO + DO + "?$", "call $1"},
            {"^(?:whatsapp\\s+)?video call\\s+(?:kaadu|vaddu|nahi|nahin|mat " + KARO + ")\\s+(?:normal |voice |phone |audio )?call\\s+([a-z]+)\\s?(?:ki|ko|ku)$", "call $1"},
            {"^" + TO + "video call\\s+(?:kaadu|vaddu|nahi|nahin|mat " + KARO + "|" + KU + ")\\s+(?:normal |voice |phone |audio )?call\\s+" + DO + "$", "call $1"},
            {"^" + TO + "(?:ek |oka )?(?:message|msg)\\s+(?:likho|likh do|raayi|rayi|type " + DO + ")\\s+(?:lekin|par|magar|kani|kaani)\\s+(?:bhejna mat|mat bhejna|mat bhejo|pampaku|pampakandi)$", "open chat with $1"},
            {"^battery\\s+(\\d{1,2})\\s*(?:percent\\s+)?(?:ho|ho jaye|ho jaaye|aaye|aithe|ayithe|ayyaka|ki vaste|ki vasthe)\\s+(?:to\\s+)?(?:bata dena|batana|batao|bata do|cheppu|cheppandi)$", "tell me when the battery drops to $1"},
            {"^((?!.*\\s(?:ko|ki|ku)\\s).+?)\\s+(?:musey|museyi|museseyi|moosey|mooseyi|mooseseyi|muyyi|mooyi)$", "close $1"},
            {"^(?:prathi\\s+|prati\\s+)?(\\d{1,2})\\s+(gantala|gantalu|nimishala|nimishalu)\\s?(?:ki|ku)\\s+(?:okasari|oksari|oka sari)\\s+(.+?)\\s+gurth?u\\s*" + CHEY + "$|^(?:prathi|prati)\\s+(\\d{1,2})\\s+(gantala|gantalu|nimishala|nimishalu)\\s?(?:ki|ku)\\s+(.+?)\\s+gurth?u\\s*" + CHEY + "$", "remind me every $1$4 $2$5 to $3$6"},
            {"^(?!(?:ikk?ad[ai]|yahan?|yaha|idhar)\\s)([a-z ]+?)\\s+(?:nundi|nunchi|se)\\s+([a-z ]+?)\\s+(?:ki\\s+|tak\\s+)?(?:entha\\s+dooram|kitni\\s+door(?:\\s+hai)?|kitna\\s+door(?:\\s+hai)?|dooram\\s+entha)$", "how far is $2 from $1"},
            {"^(?:mandula|mandhula|medical)\\s+(?:shop|shapu|store)\\s+(?:ekkada|ekkada undi|kahan hai|chupinchu)$", "nearest medical shop"},
            {"^(?:daggarlo\\s+)?(petrol bunk|petrol pump|hospital|atm|bus stop|pharmacy|police station|supermarket|railway station|metro station|bus stand)\\s+(?:ekkada|ekkada undi|kahan hai|kidhar hai)$", "nearest $1"},
            {"^(?:oka\\s+|edaina\\s+|edo oka\\s+|koi\\s+|ek\\s+)?(?:manchi|mast|acch?a|accha sa|badhiya)\\s+(?:paata|pata|song|gaana)\\s+(?:pettu|pettandi|veyyi|vey|play " + DO + "|lagao|bajao|chalao|sunao)$", "play music"},
    };
    private static final String[][] SAID = {
            {"^(?:inka|aur|inko)\\s+(?:5|10|paa?nch|aidu|das|padi)\\s+(?:nimishalu|nimishaalu|minute|minutes)(?:\\s+(?:padukuntanu|paduko nivvu|sone do|sone de))?$|^snooze\\s+" + DO + "$", "snooze the alarm"},
            {"^alarm\\s+(?:mogutundi|baj raha hai|moguthundi)\\s+(?:aapu|aapey|band " + KARO + ")$", "stop the alarm"},
            {"^(insta|instagram)\\s+(?:lo|pe|par|mein|me)\\s+(?:reels?|reelu)\\s+(?:chupinchu|dikhao|chalao|pettu|kholo)$", "open instagram reels"},
            {"^(?:naa|na)\\s+peru\\s+(?:enti|emiti|cheppu)$", "what is my name"},
            {"^(?:naa|na)\\s+peru\\s+([a-z]+)$|^mera\\s+naam\\s+([a-z]+)\\s+hai$|^(?:nannu|mujhe)\\s+([a-z]+)\\s+(?:ani\\s+)?(?:pilu|piluvu|bulao|bulaya karo|bolo|kaho)$", "call me $1$2$3"},
            {"^(\\d+)\\s+(?:lo|mein se|me se|se)\\s+(\\d+)\\s+(?:theesesthe|teesesthe|teesthe|thisesthe|nikalo to|ghataya to)\\s*(?:entha|kitna)?$", "$1 minus $2"},
            {"^(\\d+)\\s+seconds?\\s+(?:mundu\\s?ki|munduku|aage)(?:\\s+(?:vellu|po|jao|karo|badhao))?$", "forward $1 seconds"},
            {"^(\\d+)\\s+seconds?\\s+(?:venakki|venakku|peeche)(?:\\s+(?:vellu|po|jao|karo))?$", "rewind $1 seconds"},
            {"^(ola|uber|rapido)\\s+(?:bulao|book " + DO + "|pilu|pilavu)\\s+([a-z ]+?)\\s+(?:ke liye|ki|ku|kosam|jaane ke liye)$", "book $1 to $2"},
            {"^(ola|uber)\\s+(?:bulao|pilu|pilavu)$", "book $1"},
            {"^" + TO + "(?:mail|email)\\s+(?:" + SEND + "|" + DO + ")\\s+(?:ki\\s+)?(.+?)(?:\\s+ani)?$", "send an email to $1 saying $2"},
            {"^brightness\\s+(?:tag+iyi|tag+i?nchey+i?|dim " + DO + ")$", "decrease brightness"},
            {"^(?:awaaz|sound|volume)\\s+(?:wapas lao|wapas chalu karo|malli pettu|malli on " + DO + ")$", "unmute"},
            // wanting it
            {"^(?:kal se|repati nundi|repu nundi|aaj se)\\s+(?:roz|roju|prathi roju|har roz)\\s+(?:subah\\s+|udayam\\s+|poddunn[ae]\\s+)?(\\d{1,2}(?:[: ]\\d{2})?)\\s+(?:ki|ku|baje|gantalaku)\\s+(?:uthana|utha dena|uthna hai|lepu|levali|alarm (?:lagao|pettu))$", "set an alarm for $1 every day"},
            {"^(?:naku\\s+|naaku\\s+|mujhe\\s+)?(\\d{1,2}(?:[: ]\\d{2})?)\\s+(?:ki|ku|baje|gantalaku)\\s+(?:ka\\s+)?alarm\\s+(?:kavali|chahiye|chahie)$|^(?:naku\\s+|naaku\\s+|mujhe\\s+)?alarm\\s+(?:kavali|chahiye|chahie)\\s+(\\d{1,2}(?:[: ]\\d{2})?)\\s+(?:ki|ku|baje|gantalaku)(?:\\s+ka)?$", "set an alarm for $1$2"},
            {"^(?:naku\\s+|naaku\\s+|mujhe\\s+)?(\\d{1,3})\\s+(?:minutes?|minat|nimishalu|nimishala)\\s+(?:ka\\s+)?timer\\s+(?:kavali|chahiye|chahie)$|^(?:naku\\s+|naaku\\s+|mujhe\\s+)?timer\\s+(?:kavali|chahiye|chahie)\\s+(\\d{1,3})\\s+(?:minutes?|minat|nimishalu|nimishala)(?:\\s+ka)?$", "set a timer for $1$2 minutes"},
            {"^(?:naku\\s+|naaku\\s+|mujhe\\s+)?([a-z]+)\\s+(?:ka\\s+|phone\\s+)?number\\s+(?:kavali|chahiye|chahie)$", "what is $1's number"},
            {"^(?:naku\\s+|naaku\\s+|mujhe\\s+)?(?:music|gaana|gaane|gane|paata|paatalu|patalu|songs?)\\s+(?:kavali|chahiye|sunna hai|sunne hai|sunne hain|vinali|vinalani undi)$", "play music"},
            {"^(?:naku\\s+|naaku\\s+|mujhe\\s+)?(youtube|netflix|hotstar|instagram|prime video|whatsapp|facebook)\\s+(?:chudali|dekhna hai|chahiye|kavali)$|^(?:mujhe\\s+)?video(?:s)?\\s+dekhn[ae]\\s+hai\\s+(youtube|netflix|instagram)\\s+(?:pe|par)$", "open $1$2"},
            {"^cancel\\s+(?:the\\s+)?call$", "end the call"},
            {"^(?:kholo|khol do|teruvu|teruvandi|open " + DO + ")\\s+(?!mat\\b|na\\b)([a-z]+(?:\\s[a-z]+)?)$", "open $1"},
            {"^(?:noru\\s+muyi|noru\\s+muyyi|matladaku|aapey|aapeyi|chup raho|chup ho jao)$", "stop talking"},
            {"^(?:gattiga|zor se|jor se|tez)\\s+(?:cheppu|matladu|bolo)$", "volume up"},
            // Indian English
            {"^" + TO + "(?:ek baar|ek bar|okasari|oksari|jaldi|jaldi se)\\s+((?:call|phone)\\s+(?:" + DO + "|lagao|laga|laga do))$", "$1 ko $2"},
            {"^" + TO + "(?:(?:message|msg|whatsapp|text|sms|ping|inform)\\s+(?:daal de|daal do|dal do|dal de|daal dena|" + DO + "))\\s+(?:ki\\s+)?(.+)$", "message $1 saying $2"},
            {"^give\\s+((?:my\\s+)?[a-z]+)\\s+(?:a\\s+)?(?:missed call|ring|call|buzz)$", "call $1"},
            {"^drop\\s+((?!a\\b)(?:my\\s+)?[a-z]+)\\s+(?:a\\s+)?(?:message|msg|text)\\s+(?:saying|that)\\s+(.+)$|^put\\s+(?:a\\s+|one\\s+)?(?:message|msg)\\s+(?:to|for)\\s+((?:my\\s+)?[a-z]+)\\s+(?:saying|that)\\s+(.+)$", "message $1$3 saying $2$4"},
            {"^(?:intimate|update|notify)\\s+((?:my\\s+)?[a-z]+)\\s+(?:that|saying)\\s+(.+)$", "message $1 saying $2"},
            {"^say\\s+to\\s+((?:my\\s+)?[a-z]+)\\s+(?:that\\s+)?(.+)$", "message $1 saying $2"},
            {"^sound\\s+(?:a\\s+)?(?:little|bit)\\s+(?:less|low|down)$|^little\\s+(?:slow|low|less)\\s+sound$", "volume down"},
            {"^(?:sound\\s+)?(?:a\\s+)?little\\s+(?:more\\s+)?(?:loud|louder|high)$", "volume up"},
            {"^phone\\s+put\\s+(?:on|in)\\s+(silent|vibrate|vibration)(?:\\s+mode)?$|^put\\s+(?:it\\s+)?(?:in|on)\\s+(vibrate|vibration|silent)(?:\\s+mode)?$", "$1$2 mode"},
            {"^(?:remove|take off|cancel|stop)\\s+(?:the\\s+)?(?:silent|vibrate)(?:\\s+mode)?$", "silent mode off"},
            {"^put\\s+(?:some\\s+)?([a-z ]+?)\\s+songs?$", "play $1 songs"},
            {"^next\\s+(?:one|song please)$", "next song"},
            {"^which\\s+day\\s+(?:is\\s+)?(?:it\\s+)?today$", "what day is it"},
            {"^today(?:'s)?\\s+weather\\s+how(?:\\s+is\\s+it)?$|^will\\s+(?:the\\s+)?rain\\s+come(?:\\s+today)?$", "how is the weather today"},
            {"^take\\s+(?:one|1)\\s+(?:photo|pic|picture|snap)$", "take a photo"},
            {"^(.+?)\\s+(at\\s+\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?)\\s+remind\\s+me$", "remind me $2 to $1"},
            {"^wake\\s+me(?:\\s+up)?\\s+(?:daily|every ?day)\\s+at\\s+(.+)$", "set an alarm for $1 every day"},
            {"^set\\s+(?:an?\\s+)?alarm\\s+(?:for\\s+|at\\s+)?(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?)\\s+(?:only\\s+)?(?:on\\s+)?weekdays(?:\\s+only)?$", "set an alarm for $1 every weekday"},
            {"^(?:pick|lift|take|attend)\\s+(?:up\\s+)?(?:the\\s+)?(?:call|phone)$", "answer the call"},
            {"^add\\s+(\\d+)\\s+(?:rupees\\s+)?(?:for\\s+)?([a-z ]+?)\\s+(?:to|in)\\s+(?:my\\s+)?(?:expenses?|kharcha|spending)$", "i spent $1 on $2"},
            {"^(lunch|dinner|breakfast|petrol|diesel|auto|cab|taxi|bus|groceries|vegetables|milk|tea|coffee|medicines?|recharge)\\s+(\\d+)\\s+(?:rupees|rs|rupayalu|rupaye)$", "i spent $2 on $1"},
            {"^i\\s+(?:have|need)\\s+to\\s+(?:give|pay|return)\\s+([a-z]+)\\s+(\\d+)(?:\\s+rupees)?$", "i owe $1 $2"},
            {"^([a-z]+)\\s+(?:has|needs)\\s+to\\s+(?:give|pay|return)\\s+me\\s+(\\d+)(?:\\s+rupees)?$", "$1 owes me $2"},
            {"^how\\s+much\\s+(?!i\\b)([a-z]+)\\s+owes?\\s+me$", "how much does $1 owe me"},
            {"^how\\s+much\\s+i\\s+(?:have to give|owe|have to pay)\\s+(?:to\\s+)?([a-z]+)$", "how much do i owe $1"},
            {"^([a-z]+)\\s+(?:is|are)\\s+(?:over|finished|empty)\\s+add\\s+(?:it\\s+)?to\\s+(?:the\\s+|my\\s+)?list$", "add $1 to my list"},
            {"^what\\s+(?:did|have)\\s+i\\s+noted?(?:\\s+down)?$", "read my notes"},
            // things to remember
            {"^(?:naa|na|meri|mera|mere|my)\\s+(.+?)\\s+(?:gurth?u\\s*pettuko|gurth?unchuko|gurth?u\\s*unchuko|yaad\\s+(?:rakho|rakhna|rakh lo))\\s+(.+)$", "remember that my $1 is $2"},
            {"^(gate|locker|wifi|room|door|lock|building)\\s+(?:ka\\s+)?(code|password|number|pin)\\s+(?:enti|emiti|cheppu|kya hai|kya tha|batao)$", "what is my $1 $2"},
            // timers and money
            {"^timer\\s+(?:ruko|roko|rok do|aapeyi|aapeyyi)$", "stop the timer"},
            {"^timer\\s+(?:lo\\s+)?(?:inka\\s+)?entha\\s*(?:time\\s+)?(?:undi|migilindi|unnadi)(?:\\s+inka)?$|^timer\\s+(?:mein\\s+)?(?:kitna|kitna time)\\s+(?:bacha|baaki|baki)(?:\\s+hai)?$", "how much time is left on the timer"},
            {"^([a-z]+)\\s+(?:naaku|naku)\\s+(\\d+)\\s+(?:rupayalu\\s+)?(?:ivvali|ivaali|baaki|baki)(?:\\s+undi)?$|^([a-z]+)\\s+ne\\s+mujhe\\s+(\\d+)\\s+(?:rupaye\\s+)?(?:dene|dena)\\s+hain?$|^([a-z]+)\\s+(?:ko|se)\\s+(?:mujhe\\s+)?(\\d+)\\s+(?:rupaye\\s+)?(?:lene|lena)\\s+hain?$", "$1$3$5 owes me $2$4$6"},
            {"^([a-z]+)\\s+(?:naaku\\s+|naku\\s+)?(\\d+)\\s+(?:rupayalu\\s+)?(?:ichesadu|ichesindi|icchesadu|ichhesadu|tirigi ichadu|tirigi ichesadu|tirigi ichindi)$", "$1 paid me back $2"},
            {"^([a-z]+)\\s+(?:ki|ku)\\s+(\\d+)\\s+(?:rupayalu\\s+)?(?:ichanu|icchanu|kattanu|pettanu)$|^([a-z]+)\\s+(?:wale|wali|wala)\\s+ko\\s+(\\d+)\\s+(?:rupaye\\s+)?(?:diye|diya)$", "i spent $2$4 on $1$3"},
            {"^(?:ivala|ee roju)\\s+(?:nenu\\s+)?entha\\s+(?:kharchu|karchu)\\s+(?:chesanu|ayyindi|chesaanu|pettanu)$", "how much did i spend today"},
            {"^(?:last|aakhri|chivari|akhari)\\s+(?:kharcha|kharchu|karchu|expense)\\s+(?:delete\\s+" + DO + "|teesey|hata do|hatao)$", "delete the last expense"},
            // the calendar, places and settings
            {"^repu\\s+(?:naaku\\s+|naku\\s+)?(?:em|emi|emaina)\\s+meetings?\\s+(?:unnayi|unnaya|undi)$|^kal\\s+(?:kya kya|kya|kaun kaun si meeting|kaunsi meeting)\\s+(?:hai|hain)$", "do i have any meetings tomorrow"},
            {"^" + TO + "location\\s+(?:bhejo|bhej do|pampu)\\s+(?:meri|naa|na)$", "send my location to $1"},
            {"^(?:paas mein|paas me|aas paas|yahan paas mein|daggarlo|ikkada daggarlo)\\s+(?:koi\\s+|edaina\\s+)?([a-z]+(?:\\s[a-z]+)?)\\s+(?:hai kya|hai|unda|undaa|unnaya)$", "$1 near me"},
            {"^ghar\\s+(?:chalo|chalte hain|jaana hai|jana hai)$|^intiki\\s+(?:podam|podham|veldam|veldham)$", "navigate home"},
            {"^spotify\\s+(?:lo|pe|par|mein|me)\\s+(.+?)\\s+(?:vey|veyyi|veyandi|pettey|vesey)$", "play $1 on spotify"},
            {"^([a-z ]+?)\\s+(?:movie\\s+)?(?:ka\\s+)?(trailer|teaser)\\s+(?:chupinchu|dikhao|dikha do|pettu|veyyi|chalao|lagao)$", "play $1 $2 on youtube"},
            {"^(?:repu|kal)\\s+(?:enda|garmi|vedi|chali|thand)\\s+(?:untunda|unda|entha untundi|hogi kya|hogi|kitni hogi)$", "will it be hot tomorrow"},
            {"^(?:bayata|bahar)\\s+(?:entha|kitni|kitna)\\s+(?:vedi|enda|chali|garmi|thand)\\s*(?:ga\\s+)?(?:undi|hai)$", "what's the temperature"},
            {"^(\\d+)\\s+(dollars?|pounds?|euros?|dirhams?)\\s+(?:ante|matlab|ka matlab|yaani)?\\s*(?:entha|enni|kitne|kitna)\\s+(?:rupees|rupayalu|rupaye)(?:\\s+(?:hai|hain|avutayi))?$", "convert $1 $2 to rupees"},
            {"^phone\\s+(?:me|mein|lo)\\s+(?:jagah|space|storage)\\s+(?:kitni|kitna|entha)\\s+(?:hai|undi|bachi hai|bacha hai)$", "how much storage is left"},
            {"^(?:screen\\s+)?rotation\\s+lock\\s+" + DO + "$", "lock rotation"},
            {"^(?:font|text|letters|aksharalu|akshar|likhai)\\s+(?:size\\s+)?(?:pedda|peddaga|peddavi|bada|bade|badi|penchu)\\s*" + DO + "?$", "make the text bigger"},
            {"^wallpaper\\s+(?:badlo|badal do|marchu|maarchu|change " + DO + ")$", "change wallpaper"},
            {"^(?:em em|em|emi|emem)\\s+(?:cheyyagalavu|cheyagalavu|chesthavu|chestavu|cheyyagalaru)$", "what can you do"},
            {"^" + TO.replace("(?:ki|ku)|\\s(?:ko|ni|nu))", "(?:ki|ku|ni|nu)|\\s(?:ko|ni|nu|se))") + "(.+?)\\s+(?:ani\\s+)?(?:adugu|adugandi|puchh?o|pucho na)$", "message $1 saying $2"},
            {"^([a-z]+)\\s+se\\s+(?:pooch+o|puch+o|puch+ na|puch+na|pooch+ lo)\\s+(?:ki\\s+)?(.+)$", "message $1 saying $2"},
            {"^messages?\\s*(?:lu|lanu)?\\s+(?:chaduvu|chadivi vinipinchu|padho|padh do|sunao)$", "read my notifications"},
            {"^screen\\s+(?:shat|short|shot)\\s+(?:teesey|teey|tiyyi|teesuko|lo|le lo)$", "take a screenshot"},
            {"^time\\s+(?:kya\\s+)?(?:huaa?|hua hai|ho gaya)(?:\\s+(?:hai|kya))?$", "what time is it"},
            {"^(?:paas|pas|aas paas)\\s+(?:mein|me)\\s+([a-z]+(?:\\s[a-z]+)?)\\s+(?:kahan|kaha|kidhar)\\s+(?:hai|hain)$", "$1 near me"},
            {"^([a-z]+(?:'?s)?)\\s+birthday\\s+(.+?)\\s+(?:gurth?u\\s*pettuko|gurth?unchuko|yaad rakhna|yaad rakho)$", "remember that $1's birthday is $2"},
            // a job at a time
            {"^((?:(?:subah|savere|udayam|poddunn[ae]|shaam|sham|saayantram|sayantram|raat|raatri|ratri)\\s+(?:ko\\s+)?)\\d{1,2}(?:[: ]\\d{2})?\\s+(?:gantalaku|gantalaki|ki|ku|baje))\\s+(?:phone\\s+)?(?:(?:(dnd|do not disturb|wi ?fi|bluetooth|mobile data|data)\\s+(on|off|band)\\s+" + DO + ")|(silent)\\s+(?:lo|pe|par|mein)?\\s*(?:pettu|pettey|" + DO + "|rakhna|rakh dena))$", "@"},
            {"^(?:scheduled?\\s+)?(?:message|msg)\\s+(?:schedule\\s+)?cancel\\s+" + DO + "$|^schedule\\s+(?:kiya hua|chesina)\\s+(?:message|msg)\\s+(?:cancel\\s+" + DO + "|teesey|hatao|hata do)$", "cancel the scheduled message"},
            // said about something already done or already so
            {"^(?:kal ka |repu |aaj ka |ivala )?alarm\\s+(?:hai kya|unda|undaa|pettava|pettavaa|pettana(?: nenu)?|lagaya(?: tha)?(?: kya)?|laga hai(?: kya)?|set hai(?: kya)?|set ayyinda)$", "what alarms do i have"},
            {"^wi ?fi\\s+(?:on\\s+|off\\s+)?(?:unda|undaa|chesava|hai kya|ho gaya kya|ayyinda)$", "is wifi on"},
            {"^bluetooth\\s+(?:on\\s+|off\\s+)?(?:unda|undaa|chesava|ho gaya kya|ayyinda)$", "is bluetooth on"},
            {"^(wi ?fi|bluetooth|torch|hotspot|data)\\s+on\\s+(?:hai to|unte|hai toh)\\s+(?:band|off|bandh)\\s+" + DO + "$|^(wi ?fi|bluetooth|torch|hotspot|data)\\s+on\\s+(?:hai to|unte|hai toh)\\s+(?:aapu|aarpu|aapey)$", "turn off $1$2"},
            {"^(wi ?fi|bluetooth|torch|hotspot|data)\\s+off\\s+(?:hai to|unte|hai toh)\\s+on\\s+" + DO + "$", "turn on $1"},
            {"^(wi ?fi|bluetooth|torch|hotspot|data)\\s+on\\s+" + DO + "\\s+(?:mat band " + KARO + "|band mat " + KARO + "|off " + KU + ")$", "turn on $1"},
            {"^(wi ?fi|bluetooth|torch|hotspot|data)\\s+(?:off|band)\\s+" + DO + "\\s+(?:mat on " + KARO + "|on mat " + KARO + "|on " + KU + ")$", "turn off $1"},
            {"^volume\\s+(?:kam|ghatao)\\s*" + KARO + "?\\s+(?:thoda|thoda sa|thoda aur|thoda sa aur)$", "volume down"},
            {"^volume\\s+(?:badhao|badha do|zyada karo)\\s+(?:thoda|thoda sa|thoda aur|thoda sa aur)$", "volume up"},
            {"^(?:paata|pata|song)\\s+(?:venakki|venakku|mundu di)\\s+(?:pettu|veyyi|vey|" + CHEY + ")$|^(?:mundu|munupati)\\s+(?:paata|pata|song)\\s*(?:pettu|veyyi|vey|play chey)?$", "previous song"},
            {"^(?:same|ade|adhe|ide|wahi|yahi)\\s+(?:paata|pata|song|gaana)\\s+(?:malli|phir se|dobara)\\s+(?:pettu|veyyi|vey|chalao|bajao|lagao|play " + DO + ")$", "play it again"},
            {"^(?:pampey|pampeyi|pampeyyi|bhej de|bhej dijiye)$", "send it"},
            // to a person
            {"^" + TO + "(?:bhejo|bhej do|pampu|pampinchu)\\s+(?:ki\\s+)?(?!photo|video|location|message|it\\b|ye\\b|yeh\\b|idi\\b)([a-z]+\\s.+?)(?:\\s+ani)?$", "message $1 saying $2"},
            {"^" + TO + "([a-z]+(?:\\s[a-z]+)?)\\s+(?:bolo|bol do|cheppu)\\s+(?:aur|mariyu|inka)\\s+(?:bolo|bol do|cheppu)\\s+(?:ki\\s+)?(.+?)(?:\\s+ani)?$", "message $1 saying $2, $3"},
            {"^" + TO + "(?:yaad dila do|yaad dilao|yaad dila dena|gurth?u " + CHEY + ")\\s+(?:ki\\s+)?(.+?)(?:\\s+ani)?$", "message $1 saying $2"},
            {"^remind\\s+(?!me\\b|us\\b|myself\\b)([a-z]+)\\s+(?:about|of)\\s+(.+)$", "message $1 saying don't forget $2"},
            {"^" + TO + "(?:normal|sim|text)\\s+(?:message|msg)\\s+(?:bhejo|bhej do|pampu|" + DO + ")\\s+(.+?)(?:\\s+ani)?$", "sms $1 saying $2"},
            {"^(?:last|aakhri|akhri|chivari|previous)\\s+(?:wale|wala|number|person|vallaki|vaadiki)\\s*(?:ko|ki|ku)?\\s+(?:malli\\s+|phir se\\s+)?(?:call|phone)\\s+(?:" + DO + "|lagao)$|^redial\\s+" + DO + "$", "redial"},
            {"^(?:mic|mike|microphone)\\s+(?:mute|off)\\s+" + DO + "$", "mute the call"},
            // later
            {"^(?:naku|naaku|mujhe)\\s+(\\d{1,2}(?:[: ]\\d{2})?)\\s+(?:ki|ku|gantalaku|gantalaki|baje)\\s+" + TO + "(?:call|phone)\\s+(?:cheyyali|karna hai|cheyali)$", "remind me at $1 to call $2"},
            // calls
            {"^" + TO + "(?:oka\\s+|ek\\s+)?(?:ring|missed call|phone call)\\s+(?:ivvu|ivvandi|do|de do|dena|karo|" + CHEY + ")$", "$1 ko call karo"},
            {"^" + TO + "(?:call|phone)\\s+(?:lagao|karo|" + CHEY + ")\\s+speaker\\s+(?:pe|par|lo|mein)$|^" + TO + "speaker\\s+(?:pe|par|lo|mein)\\s+(?:call|phone)\\s+(?:lagao|karo|" + CHEY + ")$", "call $1$2 on speaker"},
            {"^" + TO + "(?:call|phone)\\s+(?:chesi|karke|kar ke)\\s+" + SAY + "\\s+(?:ki\\s+)?(.+?)(?:\\s+ani)?$", "message $1 saying $2"},
            {"^(?:last|ippudu|ippude|akhari|aakhri)\\s+(?:lo\\s+)?call\\s+chesina\\s+(?:vallaki|vaallaki|vaadiki|vaariki|number ki)\\s+(?:malli\\s+|tirigi\\s+)?(?:call|phone)\\s+" + CHEY + "$|^jisne\\s+(?:abhi\\s+|last\\s+)?(?:call|phone)\\s+kiya(?:\\s+tha)?\\s+(?:usko|use|usse)\\s+(?:wapas\\s+)?(?:call|phone)\\s+(?:back\\s+)?" + KARO + "$|^(?:tirigi|wapas)\\s+(?:call|phone)\\s+" + DO + "$", "call back"},
            {"^(?:naaku|naku|mujhe|muje)\\s+(?:evaraina|evaranna|kisi ne|kisine|kisne)\\s+(?:call|phone)\\s+(?:chesara|chesaara|chesaru|kiya|kiya kya|kiya tha|kiya tha kya)$|^(?:evaraina|kisi ne|kisine)\\s+(?:call|phone)\\s+(?:chesara|chesaara|kiya kya|kiya tha kya|kiya)$", "who called me"},
            {"^([a-z]+)\\s+(?:naaku\\s+|naku\\s+)?(?:call|phone)\\s+(?:chesada|chesadaa|chesinda|chesindaa|chesara|chesaara)$|^(?:kya\\s+)?([a-z]+)\\s+ne\\s+(?:mujhe\\s+)?(?:call|phone)\\s+kiya(?:\\s+(?:kya|tha|tha kya))?$", "did $1$2 call me"},
            {"^" + TO + "([a-z]+\\s?(?:ki|ku|ko)\\s+(?:good (?:morning|night|evening|afternoon)|happy [a-z ]+|hi|hello|thanks|thank you|sorry))\\s+" + SAY + "$", "message $1 saying $2"},
            {"^" + TO + "video\\s+call$", "video call $1"},
            // messages
            {"^" + TO + "(?:pucho|puchho|poocho|poochho|puch lo|puchna|adugu|adugandi)\\s+(?:ki\\s+)?(.+)$", "message $1 saying $2"},
            {"^" + TO + "(?:bolna|bol|batana|bata|bata do|bol dena|bata dena|cheppava|cheppandi)\\s+(?:ki\\s+)?(.+)$|^(.+?)\\s+([a-z]+)\\s+(?:ko|ki|ku)\\s+(?:bata do|bata dena|batao|batana|bol do|bol dena|bolna|bolo|cheppu|cheppandi|cheppava)$", "message $1$4 saying $2$3"},
            {"^" + TO + "(?:oka\\s+|ek\\s+)?(?:message|msg|text)\\s+(?:" + SEND + "|" + DO + ")\\s+(?:ki\\s+)?(.+?)(?:\\s+ani)?$", "message $1 saying $2"},
            {"^" + TO + "(?:oka\\s+|ek\\s+)?(?:photo|pic)\\s+(?:bhejna hai|bhejni hai|pampali|pampinchali)$", "send a photo to $1"},
            {"^" + TO + "(?:message|msg|whatsapp)\\s+(?:daalo|dalo|daal do|dal do|daal dena|chhod do|chod do|vey|veyyi)\\s+(?:ki\\s+)?(.+?)(?:\\s+ani)?$", "message $1 saying $2"},
            {"^" + TO + "(?:konni\\s+|kuch\\s+|thode\\s+)?(?:paise|paisa|paisalu|dabbulu|dabbu|money)\\s+" + SEND + "$", "send money to $1"},
            {"^(?:scheduled|pending)\\s+(?:whatsapp\\s+)?messages?\\s+(?:dikhao|dikha do|batao|sunao|padho|kya hain|kya hai|unnaya|em unnayi)$", "list my scheduled messages"},
            {"^([a-z]+)\\s+(?:(?:ka|ki|ku|ko|ni)\\s+)?(?:pampe\\s+|scheduled\\s+)?(?:message|msg)\\s+(?:cancel|delete)\\s+" + DO + "$", "cancel the message to $1"},
            // alarms and timers
            {"^(weekdays|weekends)\\s+(?:at\\s+)?(\\d{1,2}(?:[: ]\\d{2})?\\s*(?:am|pm)?)\\s+alarm$", "set an alarm for $2 on $1"},
            {"^(?:alarm|alaaram)\\s+teesey$", "cancel my alarm"},
            {"^(?:sava|sawa|savva)\\s+(?:ghante|ghanta|ghantay)\\s+(?:ka\\s+)?timer(?:\\s+(?:lagao|laga do|pettu|set " + DO + "|" + CHEY + "))?$", "set a timer for 75 minutes"},
            {"^(?:oka\\s+)?ganta\\s+(?:sepu\\s+|ki\\s+)?timer\\s+(?:pettu|pettandi|" + CHEY + ")$|^(?:ek\\s+)?ghante\\s+(?:ka\\s+)?timer\\s+(?:lagao|laga do|" + KARO + ")$", "set a timer for 1 hour"},
            {"^(?:inka\\s+|inko\\s+)?(?:\\d+|aidu|padi)\\s+(?:nimishalu|minutes?)\\s+(?:padukuntanu|padukuntaa|nidra pothanu|padukovali)$|^(?:\\d+|paanch|das)\\s+(?:minute|minat|minutes)\\s+(?:aur\\s+)?(?:sone do|sone de|so lene do)$", "snooze"},
            {"^(\\d{1,2}(?:[: ]\\d{2})?)\\s+(?:gantalaku|gantalaki|ki|ku|baje)\\s+(?:pettina|unna|wala)\\s+alarm\\s+(?:teesey|cancel " + DO + "|aapu|hatao|hata do)$", "cancel my alarm for $1"},
            {"^(?:naa\\s+)?alarms?\\s+(?:emaina\\s+)?(?:unda|undaa|unnaya|unnayaa|em unnayi)$", "do i have any alarms"},
            {"^timer\\s+(?:cancel|stop|band|off|teesey|hatao|hata do)(?:\\s+" + DO + ")?$", "cancel the timer"},
            {"^(\\d{1,3})\\s+(minutes?|mins?|hours?)\\s+([a-z]+)\\s+timer(?:\\s+(?:pettu|lagao|laga do|" + DO + "))?$", "set a $3 timer for $1 $2"},
            {"^(\\d{1,3})\\s+(?:nimishalu|nimishala|minute|minutes|minat)\\s+(?:ayyaka|ayyaaka|tarvata|taruvata|baad|ho jaye to|ho jaaye to|hone pe|hone par)\\s+(?:naku\\s+|naaku\\s+|mujhe\\s+)?(?:cheppu|cheppandi|bata dena|batana|bata do|batao|bolna|bol dena)$", "set a timer for $1 minutes"},
            // reminders
            {"^(?:prathi|prati|every|har)\\s+(?:nela|month|mahine|mahina)\\s+(\\d{1,2})\\s*(?:na|va|th|st|nd|rd|va tedi|tarikhu|tareekh)?\\s+(?:ko\\s+|ki\\s+|na\\s+)?(.+?)\\s+(?:gurth?u\\s*" + CHEY + "|yaad\\s+(?:dilana|dila dena|dila do|dilao))$", "remind me on the $1th of every month to $2"},
            {"^(.+?)\\s+gurth?u\\s*" + CHEY + "\\s+((?:repu\\s+)?(?:(?:udayam|sayantram|saayantram|ratri|raatri|madhyahnam)\\s+)?\\d{1,2}(?:[: ]\\d{2})?\\s+(?:ki|ku|gantalaki|gantalaku))$", "$2 $1 gurthu chey"},
            {"^(.+?)\\s+(?:ani\\s+)?note\\s+" + DO + "$", "note that $1"},
            {"^repu\\s+(?:naaku\\s+|naku\\s+)?(?:emaina\\s+)?meetings?\\s+(?:unnaya|unda|unnayi|unnayaa)$", "do i have any meetings tomorrow"},
            {"^(?:ee roju|ivala)\\s+(?:naaku\\s+|naku\\s+)?(?:emaina\\s+)?meetings?\\s+(?:unnaya|unda|unnayi|unnayaa)$", "do i have any meetings today"},
            {"^([a-z ]+?)\\s+(repu|kal)\\s+(\\d{1,2}(?:[: ]\\d{2})?)\\s+(?:ki|baje)\\s+(?:calendar\\s+(?:lo|mein)\\s+)?add\\s+" + DO + "$", "kal $3 baje $1 calendar mein daalo"},
            {"^gurth?u\\s*" + CHEY + "\\s+(?!repu|ellundi|\\d)(.+)$", "remind me to $1"},
            {"^kal\\s+(?:ko\\s+)?(?!subah|savere|dopahar|shaam|sham|raat|\\d)(.+?)\\s+yaad\\s+(?:dilana|dila dena|dila do|dilao)$", "remind me tomorrow to $1"},
            {"^(?:ee\\s*roju\\s+|ivala\\s+|aaj\\s+)?(?:emaina\\s+|koi\\s+|naaku\\s+|naku\\s+)*reminders?\\s+(?:unnaya|unnayaa|unnayi|em unnayi|hai kya|hain kya|hai|hain)$", "what are my reminders"},
            {"^(?!all |saare |anni )([a-z]+(?:\\s[a-z]+)?)\\s+(?:wala\\s+|ka\\s+|ki\\s+)?reminder\\s+(?:delete|cancel|remove|hata|teesey)(?:\\s+(?:" + DO + "|do))?$", "cancel my $1 reminder"},
            {"^reminder\\s+(?:cancel|delete|remove)\\s+" + DO + "$|^reminder\\s+(?:hatao|hata do|teesey)$", "cancel my reminder"},
            {"^(christmas|diwali|holi|ugadi|sankranti|dasara|dussehra|eid|new year|independence day|republic day)\\s+(?:eppudu|eppudu vastundi|enni rojullo|kab hai|kab aayega|kab aata hai)$", "how many days until $1"},
            // phone
            {"^(?:sound|volume|awaaz)\\s+(?:baaga|chala|chaala|bahut|zyada|too)\\s+(?:ekkuva(?:ga)?|zyada|loud|high|tez)(?:\\s+(?:ga\\s+)?(?:undi|hai))?$", "volume down"},
            {"^(?:sound|awaaz|volume)\\s+(?:sunai nahi|sunayi nahi|vinipinchatledu|vinapadatledu|vinabadatledu|vinipinchadam ledu|baaga takkuva|chala takkuva|baaga thakkuva)(?:\\s+(?:de rahi|de raha|deti|aa rahi|undi|ga undi))?(?:\\s+hai)?$", "volume up"},
            {"^(?:sound|volume)\\s+(?:aapu|aapey|apu|off\\s+" + DO + "|band\\s+" + KARO + ")$", "mute"},
            {"^(?:screen|display|brightness)\\s+(?:chala|chaala|baaga|bahut|zyada|too)\\s+(?:bright|ekkuva|tez)(?:\\s?ga)?(?:\\s+(?:undi|hai))?$", "brightness down"},
            {"^(?:screen|display)\\s+(?:chala|chaala|baaga)\\s+(?:dark|dull|dim)(?:\\s?ga)?(?:\\s+undi)?$", "brightness up"},
            {"^(?:screen\\s+)?brightness\\s+(\\d{1,3})\\s*(?:percent\\s+)?(?:ki|ku|pe|par)?\\s*(?:pettu|" + DO + "|rakho|taggichu|penchu)$", "brightness $1 percent"},
            {"^(?:power|battery)\\s+saving(?:\\s+mode)?\\s+(?:veyyi|vey|on\\s+" + DO + "|pettu|laga do|lagao)$", "turn on battery saver"},
            {"^(?:naa|na|mera|meri|my)\\s+(?:phone\\s+|mobile\\s+)?number\\s+(?:enti|entha|cheppu|kya hai|batao)$", "what's my number"},
            {"^(?:net|internet|data)\\s+(?:chala\\s+|baaga\\s+|bahut\\s+)?(?:slow\\s?(?:ga)?|raavatledu|ravatledu|ravadam ledu|panicheyatledu|pani cheyatledu|vasta ledu)(?:\\s+(?:undi|hai|chal raha hai))?$", "internet nahi chal raha"},
            {"^(?:paata|pata|ee paata|song|gaana)\\s+(?:repeat|loop)\\s+(?:" + DO + "|lo pettu|pettu)$", "gaana repeat pe lagao"},
            {"^(?:news|vaarthalu|varthalu)\\s+(?:pettu|cheppu|chaduvu|chalao|lagao)$", "news sunao"},
            {"^(?:match|cricket)?\\s*score\\s+(?:kya hua|kitna hua|kya hai|entha|enti|entha ayindi|batao|cheppu)$", "cricket score"},
            {"^([a-z ]+?)\\s+(?:ki\\s+vellataniki|ki\\s+velladaniki|ki|jaane mein|pahunchne mein)\\s+(?:entha\\s+(?:time|sepu)\\s+(?:padutundi|paduthundi|pattuddi)|kitna\\s+time\\s+(?:lagega|lagta hai))$", "how far is $1"},
            {"^camera\\s+on(?:\\s+" + DO + ")?$", "open camera"},
            {"^(?:play\\s*store\\s+(?:lo|mein|se)\\s+)?(?!apps\\b|phone\\b|system\\b)([a-z]+)\\s+update\\s+" + DO + "$", "update $1"},
            {"^(?:anni\\s+|saare\\s+|sab\\s+|naa\\s+)?apps\\s+update\\s+" + DO + "$", "update my apps"},
            {"^(instagram|facebook|snapchat|whatsapp|telegram|youtube|spotify|swiggy|zomato|amazon|flipkart|netflix|hotstar|ola|uber|truecaller)\\s+(?:app\\s+)?(?:uninstall\\s+" + DO + "|delete\\s+" + DO + "|hatao|hata do)$", "uninstall $1"},
            {"^(?:light|torch|lights)\\s+aarpu$", "torch off"},
            {"^silent\\s+(?:mode\\s+)?(?:teesey|hatao|hata do)$", "silent mode off"},
            {"^(?:screen\\s+)?brightness\\s+(?:full|max|poorthiga|poora)\\s+(?:" + DO + "|pettu|penchu)$", "brightness 100 percent"},
            {"^(?:screen\\s+)?brightness\\s+(?:konchem\\s+|koncham\\s+|thoda\\s+|thodi\\s+)?(?:penchu|badhao|badha do)$", "brightness up"},
            {"^(?:gallery|photos?|photolu)\\s+(?:chupinchu|teruvu|dikhao|kholo)$", "open gallery"},
            {"^([a-z]+(?:\\s[a-z]+)?)\\s+(?:terichi\\s+pettu|therichi\\s+pettu|teravandi|teruvandi|teravu|theruvu|theravu|terichi unchu|khol ke rakho)$", "open $1"},
            {"^(youtube|amazon|flipkart|swiggy|zomato|play store|maps|spotify|google|chrome|instagram|myntra|meesho)\\s+(?:lo|pe|par|mein|me)\\s+(.+?)\\s+(?:chudu|chuudu|choodu|chupinchu|vethuku|vetuku|vethuku ra|dhoondo|dhundo|dekho|search " + DO + ")$", "search $2 on $1"},
            // sums
            {"^(\\d+)\\s+(?:ni|ki|ku|ko)\\s+(\\d+)\\s+(?:tho|to|toh|se)\\s+(?:multiply|guninchu|gunaa?|guna)(?:\\s+" + DO + ")?$", "$1 times $2"},
            {"^(\\d+)\\s+(?:ni|ki|ku|ko)\\s+(\\d+)\\s+(?:tho|to|toh|se)\\s+(?:divide|bhaginchu|bhaag|bhag)(?:\\s+" + DO + ")?$", "$1 divided by $2"},
            {"^(\\d+)\\s+(?:ki|ku|mein|me)\\s+(\\d+)\\s+(?:kalupu|kalipithe entha|jodo|jod do|add " + DO + ")$", "$1 plus $2"},
            {"^(\\d+)\\s+(?:nundi|nunchi|se|mein se|lo nundi)\\s+(\\d+)\\s+(?:teesey|teesthe entha|ghatao|minus " + DO + ")$", "$1 minus $2"},
            // small talk
            {"^(?:thanks|thank you|dhanyavadalu|thank u)(?:\\s+(?:ra|bro|yaar|bhai|anna|andi|raa|mama|macha))?$", "thanks"},
            {"^(?:em\\s*i?|emi)\\s+(?:ledu|vaddu|oddu|kaadu)$|^(?:kuch|kuchh)\\s+(?:nahi|nahin|nai)$|^(?:vaddu|oddu|vadhu|rehne do|rahne do|chhodo|chodo|jaane do|vadiley|vadileyi)$", "never mind"},
    };
    private static final Pattern[] SURE_P = compile(SURE), SAID_P = compile(SAID);

    private static Pattern[] compile(String[][] rules) {
        Pattern[] p = new Pattern[rules.length];
        for (int i = 0; i < rules.length; i++) p[i] = Pattern.compile(rules[i][0]);
        return p;
    }

    /** What to read instead even when the sentence was understood, or null. */
    static String sure(String t, VoiceCommand c) {
        // "ravi ko message mat bhejo" typed "message mat" to Ravi; a waiting message to Ravi is what it can mean.
        if ((c.type == VoiceCommand.Type.SEND_MESSAGE || c.type == VoiceCommand.Type.CALL || c.type == VoiceCommand.Type.REPLY) && NOT_DONE.matcher(t).matches()) return "cancel";
        if ((c.type == VoiceCommand.Type.REMINDER || c.type == VoiceCommand.Type.UNKNOWN) && EVERY_REMIND.matcher(t).matches()) return every(t);
        if (c.type == VoiceCommand.Type.SEND_MESSAGE && !TELLS.matcher(t).matches()) { Matcher m = NOT_SENT.matcher(t); if (m.matches() && !Reword12.nobody(m.group(1))) return "don't send the message to " + m.group(1); }
        Matcher not = NOT_HIM.matcher(t);
        if (not.matches() && (c.type == VoiceCommand.Type.UNKNOWN || c.type == VoiceCommand.Type.CALL || c.type == VoiceCommand.Type.SEND_MESSAGE) && !(c.type == VoiceCommand.Type.SEND_MESSAGE && t.matches("(?:message|text|send|tell)\\b.*"))) {
            VoiceCommand v = VoiceCommand.parse(not.group(1));
            if (v.type == VoiceCommand.Type.CALL || v.type == VoiceCommand.Type.SEND_MESSAGE) return not.group(1);
        }
        String list = groceries(t);
        if (list != null) return list;
        if (c.type == VoiceCommand.Type.SEND_MESSAGE || c.type == VoiceCommand.Type.CALL || c.type == VoiceCommand.Type.UNKNOWN) { String p = partOfDay(t); if (p != null) return p; }
        String s = c.type == VoiceCommand.Type.REMINDER || c.type == VoiceCommand.Type.REMINDER_PLAN || c.type == VoiceCommand.Type.SEND_LATER ? null : after(t);
        return s != null ? s : first(t, SURE, SURE_P);
    }

    /** What to read instead of a sentence nothing understood, or null. */
    static String said(String t) {
        String s = every(t);
        Matcher m = s == null && numbers(t) == null ? PART_REMIND.matcher(t) : null; // "sayantram aaru gantalaku …" has its hour
        if (m != null && m.matches() && !m.group(2).matches("\\d.*")) s = "remind me " + hourOf(m.group(1)) + " to " + m.group(2);
        if (s == null) s = wake(t);
        if (s == null && (m = WEEKLY.matcher(t)).matches() && AskUnclear.day(m.group(1)) != null) s = "remind me every " + AskUnclear.day(m.group(1)).name().toLowerCase(Locale.ROOT) + " to " + m.group(2);
        return s != null ? s : first(t, SAID, SAID_P);
    }

    private static String first(String t, String[][] rules, Pattern[] patterns) {
        for (int i = 0; i < rules.length; i++) {
            Matcher m = patterns[i].matcher(t);
            if (!m.matches() || rules[i][0].contains(TO) && m.group(1) != null && Reword12.nobody(m.group(1))) continue;
            String said = rules[i][1];
            if (said.equals("@")) { // "ratri 10 ki silent lo pettu"
                String at = Reword12.when(m.group(1));
                if (at == null) continue;
                said = at + (m.group(4) != null ? " put the phone on silent" : " turn " + (m.group(3).equals("on") ? "on " : "off ") + m.group(2));
            }
            if (said.equals("%")) said = m.groupCount() == 7 ? "send a message to " + m.group(1) + " " + m.group(2) + " " + (m.group(3) != null ? "at 8 am" : m.group(4) != null ? "at 2 pm" : m.group(5) != null ? "at 6 pm" : "at 9 pm") + " saying " + m.group(7)
                    : "remind me " + m.group(1) + "at " + m.group(3) + (m.group(2).equals("morning") ? " am " : " pm ") + m.group(4) + " " + m.group(5);
            for (int g = m.groupCount(); g >= 1; g--) said = said.replace("$" + g, m.group(g) == null ? "" : m.group(g));
            if (VoiceCommand.parse(said).type != VoiceCommand.Type.UNKNOWN) return said;
        }
        return null;
    }
}
