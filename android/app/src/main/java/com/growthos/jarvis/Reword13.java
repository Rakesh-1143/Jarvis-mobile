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

    static final String CHEY = "(?:chey|cheyi|cheyyi|cheyyandi|cheyandi|chesey|cheseyi|cheyyava|cheyava|cheyyu)";
    static final String KARO = "(?:karo|kar do|kardo|kar de|kar dena|karna|kijiye|kar)";
    static final String DO = "(?:" + KARO + "|" + CHEY + ")";
    static final String SEND = "(?:pampu|pampinchu|pampandi|pampey|pampava|pettu|pettandi|bhejo|bhej do|bhej de|bhej dena|bhejna|send " + DO + ")";
    static final String TO = "([a-z]{2,}?(?:\\s(?!ko\\b|ki\\b|ku\\b|gariki\\b)[a-z]{2,}?)?)(?:\\s?gari)?(?:\\s?(?:ki|ku)|\\s(?:ko|ni|nu))\\s+";
    static final String SAY = "(?:cheppu|cheppandi|cheppava|bolo|bol do|bol dena|bolna|batao|bata do|bata dena)";

    // ---------- "don't" ----------

    private static final String MAT = "(?:mat\\s+(?:karo|karna|kar|kijiye|bhejo|bhejna|lagao|lagana|bajao|badlo|kholo|hatao|jalao|uthao|uthana|chalao|bujhao|badhao|ghatao|dilana|batao)|na\\s+(?:karo|karna|bhejna))";
    static final String KU = "(?:(?:chey+|pett|pamp|pampinch|pench|tag+inch|teruv|teray|moos|ves|vey+|aap|aarp|teey|tees|march|petta|pampa|cheya)(?:aku|akandi|aaku|oddu|odhu|ku|kandi)|" + "(?:cheyadam|pampadam|pettadam|cheyyadam)\\s+(?:vaddu|oddu))";
    private static final String DONT = "(?:don't|dont|do not|never|please don't)\\s+(?:call|phone|ring|dial|send|message|text|open|close|play|stop|pause|set|start|turn|switch|put|make|mute|lock|take|delete|cancel|increase|decrease|change|remind|book|order|do)\\b";
    private static final Pattern NEGATIVE = Pattern.compile("^(?:" + DONT + ".*|(?:[a-z\\d]+\\s+){1,7}(?:" + MAT + "|" + KU + "))$");
    /** Telling somebody not to: "ravi ko bolo call mat karna", "message ravi don't come". */
    private static final Pattern TELLS = Pattern.compile(".*\\b(?:cheppu|cheppandi|bolo|bol do|bol dena|batao|bata do|saying|that|ani|ki\\s+mat|tell|yaad|gurth?u|if|because|why|kyu|kyun|enduku)\\b.*");
    private static final Pattern NOT_SENT = Pattern.compile("^" + TO + "(?:(?:message|msg|whatsapp|sms|reply)\\s+)?(?:" + MAT + "|" + KU + ")$");

    /** Only the "don't", or a call that is not to be answered; "ravi ko kuch mat bhejo" was sent as "kuch mat". */
    private static final Pattern NOT_DONE = Pattern.compile("^(?:(?:reply|javabu|jawab) (?:" + MAT + "|" + KU + ")|mat (?:bhejo|bhejna|karo|karna)|pampaku|pampakandi|cheyyaku|vaddu pampaku|" + TO + "(?:kuch bhi|kuch|kuchh|emi|yemi|em) (?:" + MAT + "|" + KU + ")"
            + "|(?:call|phone) (?:uthana mat|mat uthana|mat uthao|uthao mat|ethaku|ettaku|lift cheyyaku|teeyaku)|(?:don't|dont|do not) (?:answer|pick(?: up)?|lift|attend|take)(?: (?:it|the call|the phone|this call|call|phone))?)$");

    /** "wifi band mat karo", "amma ki call cheyyaku", "don't open youtube": nothing is to be done. */
    static boolean negative(String t) { return NOT_DONE.matcher(t).matches() || t.matches("(?:cancel|cancel cancel) (?:chey|cheyyi|karo|kar do)|[a-z0-9 ]+ (?:chey|cheyyi|cheyi|pettu|pampu|veyyi|karo|kar do|bhejo) (?:vaddu|oddu|nahi rehne do|rehne do)") || NEGATIVE.matcher(t).matches() && !TELLS.matcher(t).matches(); }

    // ---------- heard a little wrong ----------

    /** Only when the sentence was not understood, and only used when it is understood afterwards. */
    private static final String[][] HEARD = {
            {"\\b(?:chai|che|chei|chay|chy|cheey|chesey|chesthava|chestava|chesthavaa|chestaava|chesi pettu|cheyyagalava|cheyagalava|cheyyi ra|chey ra|(?:chey|cheyi|cheyyi)(?:\\s+ra)?\\s+(?:babu|bava|bro|macha|mama|anna))$", "chey"},
            {"\\b(?:cal|kaal|col|kol|kall|coll)\\b(?=\\s+(?:chey|cheyi|cheyyi|karo|kar do|karna|lagao|kottu|pettu))", "call"},
            {"\\b(?:fone|phon|pone)\\b", "phone"},
            {"\\bem(undi|unnayi|unnaayi|unnadi|annadu|annaadu|annaru|annaaru|andi|anindi|cheppadu|cheppindi|chepparu|chesadu|chesindi|ayyindi|ayindi|aindi|kavali)\\b", "em $1"},
            {"\\b(message|photo|video|app|call|note|reminder|song|alarm|contact|notification|file|email|mail)s?\\s+(?:lu|lanu|la)\\b", "$1s"},
            {"\\b(?:watsap|watsup|whatsup|vatsap|whatsap|vaatsap)\\b", "whatsapp"},
            {"\\b(?:massage|mesage|messege|massege|messej|mesej)\\b", "message"},
            {"\\b(?:theesey|theeseyi|theseyi|teeseyi|tiseyi|tisey|teeseyandi|theseyandi|teeyi|teeyyi|teeseyyi|theeseyyi|teeseyyandi|theeyi|tiyyi|thiyyi)$", "teesey"},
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
            {"\\b(?:veyyara|veyra)\\b", "veyyi"}, {"\\b(?:pettara|pettraa?)\\b", "pettu"}, {"\\bkottara\\b", "kottu"}, {"\\bcheyyara\\b", "chey"}, {"\\baapara\\b", "aapu"}, {"\\bpampara\\b", "pampu"}, {"\\bcheppara\\b", "cheppu"}, {"\\blepara\\b", "lepu"},
            {"\\s+(?:ra|raa|re|abba|yaar|bhai|na yaar)$", ""},
            {"\\b(?:vifi|bye ?fye|bye ?fi|vaifai|vai fai)\\b", "wifi"},
            {"\\b(?:tarch|tartch|torj|taarch)\\b", "torch"},
            {"\\b(?:elarm|ilarm|allaram|alarum)\\b", "alarm"},
            {"\\b(?:timmer|teemer|taimer|tymer)\\b", "timer"},
            {"\\b(?:valume|walyum|bolume|valyum|vollume|wolume|voloom)\\b", "volume"},
            {"\\bbright ness\\b", "brightness"},
            {"\\b(?:yutub|yutube|utub|u tub|yutyub)\\b", "youtube"},
            {"\\b(?:masage|masej|messge|mesaage)\\b", "message"},
            {"^(?:rimind|remaind|remined|rimaind)\\b", "remind"},
            {"\\byad\\s+(?=dila)", "yaad "}, {"\\byaad dila na\\b", "yaad dilana"},
            {"\\b(?:torchi|tourch|torach)\\b", "torch"}, {"\\b(?:volyum|volum|vallum|volyoom)\\b", "volume"}, {"^wife\\s+(?=(?:on|off|aan|aaf|band|connect)\\b)", "wifi "},
            {"(?<=\\b(?:wifi|bluetooth|torch|light|location|hotspot|data|mode|gps)\\s)aan\\b", "on"}, {"(?<=\\b(?:wifi|bluetooth|torch|light|location|hotspot|data|mode|gps)\\s)(?:aaf|aff|of)\\b", "off"},
            {"\\b(?:batri|battry|batery|byatari|betri)\\b", "battery"}, {"\\b(?:vedio|vidio|veediyo|vidiyo)\\b", "video"}, {"\\b(?:phota|foto|photu|poto)\\b", "photo"}, {"\\b(?:selfi|selphi)\\b", "selfie"},
            {"^nxt\\b", "next"}, {"\\b(?:remainder|remaindar|rimaindar|rimainder|remindar)\\b", "reminder"}, {"(?<=\\b(?:flight|aeroplane|dark|silent)\\s)mod\\b", "mode"}, {"\\b(?:distub|distarb|distrub)\\b", "disturb"},
            {"\\bbirth day\\b", "birthday"}, {"\\b(?:hapi|hapy|happi)\\b", "happy"}, {"\\bgud\\b", "good"}, {"\\b(?:marning|mornin)\\b", "morning"},
            {"(?<=\\b(?:ko|ki|ku)\\s)(?:coal|kal|kaul)\\s+(?=(?:karo|kar do|chey|cheyyi)$)", "call "},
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
        return m.matches() && message(m.group(1)) && message(m.group(2)) ? java.util.Arrays.asList(m.group(1), m.group(2)) : ChangedMind.both(t);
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

    private static final String A_DAY_WORD = "(repu|kal|ellundi|yellundi|parso)", ITS_CLOCK = "(\\d{1,2})(?:[: ](\\d{2}))?\\s+(?:ki|ku|baje|gantalaku)";
    private static final String SOME_TIME = "(?:" + A_DAY_WORD + "(?:\\s+(?:ko|na))?\\s+)?(?:" + PARTS + "(?:\\s+ko)?\\s+)?(?:" + ITS_CLOCK + "\\s+)?";
    private static final String CALLS = "(?:call|phone)\\s+(?:" + DO + "|lagana|lagao|laga do|kottu|milao|milana)";
    private static final Pattern CALL_THEN = Pattern.compile("^" + TO + SOME_TIME + CALLS + "$"), THEN_CALL = Pattern.compile("^" + SOME_TIME + TO + CALLS + "$"),
            CALL_LAST = Pattern.compile("^" + TO + CALLS + "\\s+" + SOME_TIME.replace("gantalaku)\\s+)?", "gantalaku))?") + "$");
    /** A greeting for that hour, not "ratri vastha", which is what to tell them. */
    private static final Pattern GREETS_THEN = Pattern.compile("^" + TO + SOME_TIME + "((?:hi|hello|hey|good (?:morning|night|evening|afternoon)|happy [a-z ]+?|shub[a-z]+ [a-z]+))\\s+(?:ani\\s+)?(?:(?:message|msg)\\s+)?" + SEND + "$");
    /** "ravi ki ratri message chey vastunna ani", "ravi ko shaam ko bol dena ki main aaunga". */
    private static final Pattern TELL_THEN = Pattern.compile("^" + TO + SOME_TIME + "(?:(?:message|msg)\\s+(?:" + SEND + "|" + DO + ")|" + SAY + ")\\s+(?:ki\\s+)?(?!(?:" + SAY + "|" + SEND + ")$)(.+?)(?:\\s+ani)?$");
    private static final Pattern SEND_THEN = Pattern.compile("^(?:send|text|message)\\s+(.+?)\\s+to\\s+((?:my\\s+)?[a-z]+)\\s+(tonight|this (?:morning|afternoon|evening))$");

    /** "sunday amma ki call chey", "ravi ko somvar ko call karna": that day, not now. */
    private static final Pattern DAY_CALL = Pattern.compile("^([a-z]+)\\s+(?:ko\\s+|naadu\\s+|roju\\s+)?" + TO + CALLS + "$"), CALL_DAY = Pattern.compile("^" + TO + "([a-z]+)\\s+(?:ko\\s+|naadu\\s+|roju\\s+)?" + CALLS + "(?:\\s+hai)?$"),
            MEAL_CALL = Pattern.compile("^(lunch|dinner|tiffin|breakfast|nashta|bhojanam)\\s+(?:tarvata|taruvata|ayyaka|ke baad)\\s+" + TO + CALLS + "$");

    /** "ravi ki ratri 10 ki call cheyyi" and "padi gantalaku ravi ki call cheyyi" rang Ravi at once: the call is for then. */
    private static String thenNotNow(String t) {
        t = t.replaceFirst("\\b(?:abhi|ippudu)\\s+(?:nahi|nahin|kaadu|kadu|vaddu|oddu)\\s+(?=(?:" + A_DAY_WORD + "|" + PARTS + "|\\d))", ""); // "ravi ko abhi nahi raat ko call karna"
        String n = numbers(t);
        String s = n == null ? t : n;
        Matcher m;
        for (Pattern p : new Pattern[]{DAY_CALL, CALL_DAY}) {
            if (!(m = p.matcher(s)).matches()) continue;
            java.time.DayOfWeek day = AskUnclear.day(m.group(p == DAY_CALL ? 1 : 2));
            String who = m.group(p == DAY_CALL ? 2 : 1);
            if (day != null && !Reword12.nobody(who)) return "remind me on " + day.name().toLowerCase(Locale.ROOT) + " to call " + who;
        }
        if ((m = MEAL_CALL.matcher(s)).matches() && !Reword12.nobody(m.group(2))) return "remind me to call " + m.group(2) + " after " + (m.group(1).matches("lunch|bhojanam") ? "lunch" : m.group(1).equals("dinner") ? "dinner" : "breakfast");
        for (Pattern p : new Pattern[]{THEN_CALL, CALL_THEN, CALL_LAST}) {
            if (!(m = p.matcher(s)).matches()) continue;
            String then = then(m, p == THEN_CALL ? 1 : 2), who = m.group(p == THEN_CALL ? 5 : 1);
            if (then != null && !Reword12.nobody(who) && !who.matches("(?:" + A_DAY_WORD + "|" + PARTS + ")\\b.*")) return "remind me " + then + " to call " + who;
        }
        if ((m = TELL_THEN.matcher(s)).matches()) {
            String then = then(m, 2);
            return then == null || Reword12.nobody(m.group(1)) || m.group(1).matches("(?:" + A_DAY_WORD + "|" + PARTS + ")\\b.*") ? null : "schedule a message to " + m.group(1) + " " + then + " saying " + m.group(6);
        }
        if ((m = GREETS_THEN.matcher(s)).matches()) {
            String then = then(m, 2);
            return then == null || Reword12.nobody(m.group(1)) || m.group(1).matches("(?:" + A_DAY_WORD + "|" + PARTS + ")\\b.*") ? null : "schedule a message to " + m.group(1) + " " + then + " saying " + m.group(6);
        }
        if ((m = SEND_THEN.matcher(s)).matches()) {
            String when = m.group(3);
            String at2 = when.endsWith("morning") ? "at 8 am" : when.endsWith("noon") ? "at 2 pm" : when.endsWith("evening") ? "at 6 pm" : "at 9 pm";
            return "schedule a message to " + m.group(2) + " " + at2 + " saying " + m.group(1);
        }
        return null;
    }

    /** "repu", "ratri", "10": "tomorrow at 10 pm"; null when no time was said. */
    private static String then(Matcher m, int g) {
        String day = m.group(g), part = m.group(g + 1), hour = m.group(g + 2);
        if (day == null && part == null && hour == null) return null;
        String at = hour != null ? Reword12.when((part == null ? "" : part + " ") + hour + (m.group(g + 3) == null ? "" : ":" + m.group(g + 3))) : part != null ? hourOf(part) : "";
        if (at == null) return null;
        return ((day == null ? "" : day.matches("repu|kal") ? "tomorrow " : "in 2 days ") + at).trim();
    }

    /** "sayantram ravi ki hi pampu" was sent at once: it is for this evening. */
    private static String partOfDay(String t) {
        String then = thenNotNow(t);
        if (then != null) return then;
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

    private static final Pattern NOT_HIM = Pattern.compile("^(?:no\\s+|kaadu\\s+|nahi\\s+)?(?:not\\s+[a-z]+|[a-z]+(?:\\s?(?:ki|ku|ko))?\\s+(?:kaadu|kadu|vaddu|nahi|nahin|kakunda|cheppakunda|chepakunda|ko chhodkar|bataye bina|batae bina)|(?:don't|dont|do not)\\s+(?:call|phone|message|text)\\s+[a-z]+)\\s+((?:call|phone|message|text)\\s+[a-z]+.*|[a-z]+\\s?(?:ki|ku|ko)\\s+.+)$");

    private static final String A_THING = "(?:youtube|spotify|whatsapp|instagram|facebook|chrome|maps|telegram|volume|sound|brightness|call|phone|message|msg|sms|alarm|timer|reminder|wi ?fi|bluetooth|torch|light|repu|kal|ellundi|parso|ivala|aaj|ippudu|abhi|udayam|subah|sayantram|shaam|ratri|raat|\\d{1,2}(?:[: ]\\d{2})?)";
    /** "youtube kaadu spotify teruvu", "6 kaadu 7 ki alarm pettu": the second one is meant. Things and times only: "nenu kaadu ...", "main nahi aaunga" are words. */
    private static final Pattern INSTEAD = Pattern.compile("^" + A_THING + "(?:\\s?(?:ki|ku|baje|ko|lo|pe))?\\s+(?:kaadu|kadu|nahi|nahin|vaddu|oddu)\\s+(" + A_THING + "\\b.*\\s.*)$");

    private static String instead(String t) {
        Matcher m = INSTEAD.matcher(t);
        if (!m.matches()) return null;
        String job = m.group(1), turned = job.replaceFirst("^(.+?)\\s+([a-z]+)\\s?(ki|ku|ko)$", "$2 $3 $1"), later = thenNotNow(turned);
        if (later != null) return later;
        for (String s : new String[]{job, turned, verbFirst(job), said(job), first(job, Words13.SURE, SURE_P)}) if (s != null && VoiceCommand.parse(s).type != VoiceCommand.Type.UNKNOWN) return s;
        return null;
    }

    // ---------- groceries said in a row ----------

    private static final java.util.Set<String> FOOD = new java.util.HashSet<>(java.util.Arrays.asList(("paalu doodh milk guddlu gudlu ande anda eggs egg bread perugu dahi curd biyyam chawal rice atta maida uppu namak salt sugar chini cheeni panchadara chakkera tea chai coffee butter ghee neyyi oil noone nune tel paneer cheese biscuits "
            + "chips sabbu sabun soap shampoo toothpaste tomato tomatoes tamatar tamata ullipayalu ullipayi onions onion pyaz pyaaz aloo potato potatoes bangaladumpa carrot beans mirchi mirapakayalu garlic lehsun vellulli ginger adrak allam bananas banana kela aratipallu apple apples pappu dal daal besan rava sooji kothimeera dhaniya karivepaku lemon nimbu nimmakaya fish chicken mutton water juice maggi").split(" ")));
    private static final Pattern LIST = Pattern.compile("^(?:my\\s+|naa\\s+|meri\\s+)?(shopping|grocery)\\s+list\\s+(?:lo|mein|me)\\s+((?:[a-z]+\\s+){2,8})(?:add\\s+" + DO + "|" + DO + "|daalo|dalo|daal do|dal do|pettu|likho|rayi)$|^add\\s+((?:[a-z]+\\s+){2,8})to\\s+(?:my\\s+|the\\s+)?(shopping|grocery)\\s+list$");

    /** "shopping list lo paalu guddlu bread add chey": three things, so that taking off one keeps the others. */
    private static String groceries(String t) {
        Matcher m = LIST.matcher(t.replaceFirst("^((?:[a-z]+\\s+){2,8})list\\s+(lo|mein|me)\\s+(?:rayi|raayi|likho|likh do|pettu|" + DO + "|add " + DO + "|daalo|dalo|daal do|dal do)$", "add $1to my shopping list"));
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

    static final String[] HOURS = {"ek|okati|one", "do|rendu|two", "teen|moodu|mudu|three", "chaa?r|naa?lugu|four", "paa?nch|aidu|five", "che|chhe|chah|aaru|six", "saat|edu|yedu|seven", "aath|enimidi|eight", "nau|tommidi|thommidi|nine",
            "das|padi|ten", "gyaa?rah|padakondu|eleven", "baa?rah|pannendu|twelve"};
    private static final String HOUR = "(\\d{1,2}|" + String.join("|", HOURS) + ")";
    private static final Pattern HINDI_PART = Pattern.compile("\\b(saa?dh?e|saa?rhe|sawa|savaa?|paune|pone)\\s+" + HOUR + "\\s+(?=baje|(?:ka|ke|ki|ko)\\s+(?:alarm|utha|jaga|lepu))");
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
    private static final Pattern NOT_A_NAME = Pattern.compile("^(?:.+\\s)?" + A_TIME + "\\s+(?:.+\\s)?\\d.*$|^hold\\b.*|^missed calls?\\b.*|^.+\\s(?:ki|ko|ku)\\s+(?:.+\\s)?\\d.*$|^.*(?:ki|ku)\\s+\\d+ (?:am|pm)$");

    private static final String DONE_OR_NOT = "(?:chesa|chesava|chesanu|chesadu|chesindi|chesaru|chesesa|chesesanu|chestha|chestava|chesukunnava|kiya|kiya kya|kar diya|kiya tha|ayyinda|ayyindi|ayindi|ayipoyindi|aipoyindi|avvatledu|avatledu|kaavatledu|avutundi|aagipoyindi|"
            + "ho gaya|ho gaya kya|ho gayi|ho raha hai|nahi ho raha|nahi ho raha hai|nahin ho raha|hua|hua kya|nahi hua|nahi hota|ledu|didn't work|not working|isn't working|is not working|failed)";
    /** "phone gir gaya" (it fell) called "gir gaya", "open ho gaya" opened "ho gaya": something said about it, not a name. */
    private static final Pattern SAID_OF_CALL = Pattern.compile("^(?:phone|call|message|msg)\\s+(?:(?:.*\\s)?(?:" + DONE_OR_NOT + "|undi|unda|hai|hain|tha|thi|raha|rahi|rahe|gaya|gayi|gaye|padindi|poyindi|vachindi|vachinda|vachayi|vasthundi|vastundi|ravatledu|raavatledu|padatledu|konali|kavali|chahiye|cheyyali|marchali|toota|pagilindi|"
            + "pagilipoyindi|kharab|enti|emiti|ekkada|kahan|kya|eppudu|kab|entha|kitna|aaya|aayi|paatadi|paathadi|baagaledu|bagaledu|baagundi|hoon|unna|unnanu|matladatunna|matladutunna|chadavaledu|evaru|evaridi|kisne|evadu|fell down|fell|dropped|disconnected|ended|broke|is .+|was .+)|(?:record|recording|waiting|forwarding|hold|barring)\\b.*)$");
    private static final Pattern SAID_OF_JOB = Pattern.compile("^(?:open|close|play|search|start|stop|note|weather|launch|send)\\s+(?:" + DONE_OR_NOT + "|baagundi|baagaledu|accha hai|kharab hai)$");

    private static final Pattern A_DAY = Pattern.compile("(?:january|february|march|april|may|june|july|august|september|october|november|december)\\s+\\d{1,2}|new year|christmas|diwali|sankranti|ugadi|holi|eid|ramzan|dasara|dussehra");

    /** The sentence tells what happened to a call or an app; nothing is asked for. */
    /** "call ayyinda ravi ki", "phone chesada ravi": asked about a call, and it rang Ravi. */
    private static final Pattern ASKED_FIRST = Pattern.compile("^(?:call|phone|message|msg)\\s+(?:ayyinda|ayindi|ayyindi|vellinda|vellindi|chesada|chesadu|chesinda|chesindi|chesara|chesaru|chesava|chesav|kiya|kiya kya|gaya|gaya kya|laga kya|pampesava|pampinchava|pettava|cheyyala|cheyyana)\\s+[a-z]+(?:\\s?(?:ki|ku|ko|ka|di|ne))?$");

    static boolean onlyTold(String t, VoiceCommand c) {
        if ((c.type == VoiceCommand.Type.CALL || c.type == VoiceCommand.Type.SEND_MESSAGE) && ASKED_FIRST.matcher(t).matches()) return true;
        if (c.type == VoiceCommand.Type.SEND_MESSAGE && t.matches(".*\\s(?:message|msg)\\s+\\S+\\s+ani\\s+[a-z]+\\s+(?:cheppindi|cheppadu|cheppinadu|chepparu|annadu|anindi)")) return true; // "ravi ki message pettu ani priya cheppindi": her words
        if (c.type == VoiceCommand.Type.SEND_MESSAGE && t.matches("(?:message|msg)\\s+(?:gaya|pahuncha|chala gaya|vellinda|vellindi|cherinda|bheja)\\b.*")) return true; // "message gaya kya ravi ko" sent "ko"
        if ((c.type == VoiceCommand.Type.SEND_MESSAGE || c.type == VoiceCommand.Type.CALL) && t.matches("(?:tell|inform|alert) me (?:when|if|once) .*")) return true; // sent "messages" to Ravi
        switch (c.type) {
            case CALL: case SEND_MESSAGE: return c.target != null && A_DAY.matcher(c.target).matches() || (c.message == null || c.message.isEmpty() || c.type == VoiceCommand.Type.CALL) && SAID_OF_CALL.matcher(t).matches();
            case OPEN_APP: case CLOSE_APP: case SEARCH: case NOTE: case WEATHER: return SAID_OF_JOB.matcher(t).matches();
            default: return false;
        }
    }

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
    private static final Pattern NOT_NAME_KI = Pattern.compile("(?:[a-z]*u)?nnara|dh?aggari|gantala|nimishala|int|repati|ivalti|eppati|ippati|roju|nel|vaaraani|sari|poddunna|madhyahnani|ratri|dani|deeni|andari|evari|vallan?|sayantrani|udayani|cal");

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
        s = joinedHours(s);
        String[][] tens = {{"pandrah|padihenu", "15"}, {"bees|iravai", "20"}, {"pachees|pachis", "25"}, {"tees|muppai", "30"}, {"chaa?lis|nalabhai", "40"}, {"pai?ntaa?lis", "45"}};
        for (String[] ten : tens) s = s.replaceAll("\\b(?:" + ten[0] + ")\\s+(?=(?:minutes?|nimishaa?lu|nimishaa?la|seconds?)\\b)", ten[1] + " "); // "bees minute baad"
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

    private static final String[] STEMS = {"okati?", "rend", "mood|mud", "naa?lug", "aid", "aar", "y?ed", "enimid", "th?ommid", "pad", "padakond", "pannend"};
    /** "aarintiki", "tommidiki", "yeduki": "6 ki", "9 ki", "7 ki". "aidondalu": "500". */
    private static final Pattern STEM_KI = Pattern.compile("\\b((?!ediki)(?:" + String.join("|", STEMS) + "))(i?ntiki|i?ntiku|iki|uki|ondalu|ondala)\\b");

    /** The sentence with "tommidintiki" as "9 ki" and "aidondalu" as "500", or as it is. */
    static String joinedHours(String s) {
        for (Matcher at = STEM_KI.matcher(s); at.find(); at = STEM_KI.matcher(s)) s = s.substring(0, at.start()) + stem(at.group(1)) + (at.group(2).startsWith("ond") ? "00" : " ki") + s.substring(at.end());
        return s.replaceAll("\\b(1[0-2]|[1-9]) ([0-5]\\d)(?=\\s+(?:ki|ku|baje|gantalaku|gantalaki)\\b)", "$1:$2").replaceAll("\\b(?:tellavarujh?amuna|tellavarujh?amu|bhor mein|bhor)\\s+(?=\\d)", "udayam ").replaceAll("\\b(?:ardha ratri|ardharatri|aadhi raat(?: ko)?)\\s+12\\s+(?:ki|ku|baje|gantalaku)\\b", "raat 12 baje").replaceAll("\\bganta\\s?nn?ara\\b", "90 nimishala").replaceAll("\\b(aaru|aidu|edu|yedu|enimidi|tommidi|padi|naalugu|moodu|rendu|padakondu) nn?ara (?=ki\\b|ku\\b)", "$1 30 ").replaceAll("^(?:oka|ek)\\s+(?=(?:\\d{1,3}|rendu|moodu|naalugu|aidu|padi|do|teen|chaar|paanch|das|bees)\\s+(?:minute|minat|nimish|gantal|ghant|hours))", "").replaceAll("\\b(?:va(?:chh?|cc?h)e vaa?ram|agle hafte|agle week|next week)\\s+(?=" + LaterDay.WEEK_WORDS + ")", "next ").replaceAll("\\b(?:ratri|raatri|rathri|raathri)\\s+(?:12|pannendu)(?:[: ]00)?\\s+(?:ki|ku|gantalaku|gantalaki)\\b", "raat 12 baje").replaceAll("^(?:bas|bos)\\s+(?=(?:ki|ko|ku|ka)\\b)", "boss ").replaceAll("\\bnelakharuki\\b", "nela akhariki").replaceAll("\\bpodduna\\b", "poddunna").replaceAll("\\bekkadundi\\b", "ekkada undi");
    }

    private static final Pattern SPOKEN_TO = Pattern.compile("^(?:anna|annayya|akka|mama|macha|maccha|machi|babu|bava|tammudu|thammudu|guru|dost|sir|bro|bhai|bhaiya|yaar|arey|are|orey|oye)\\s+(?!(?:ki|ko|ku|ka|ke|se|ne|tho|to|ni|nu|aur|mariyu|call|phone|message|msg|whatsapp|text|number|good|happy|hi|hello|sorry|thanks|thank|shubh)\\b)(.+)$");

    /** "anna torch veyyi", said to Jarvis: "torch veyyi", or null. */
    static String spokenTo(String t) {
        Matcher m = SPOKEN_TO.matcher(t);
        return m.matches() ? m.group(1) : null;
    }

    private static int stem(String w) {
        for (int i = 0; i < STEMS.length; i++) if (w.matches(STEMS[i])) return i + 1;
        return 0;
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
        Matcher r = EVERY_REMIND.matcher(t), week = EVERY_WEEK.matcher(t);
        java.time.DayOfWeek on = week.matches() ? AskUnclear.day(week.group(1)) : null;
        if (on != null) week = EVERY_WEEK.matcher(t.replaceFirst("^(\\S+\\s+\\S+)\\s+(?!\\d)(?!(?:ko|roju|naadu)\\s)(?!(?:subah|savere|udayam|poddunn[ae]|dopahar|madhyahnam|shaam|sham|saayantram|sayantram|raat|raatri|ratri)\\s)(.+?)\\s+((?:(?:subah|savere|udayam|poddunn[ae]|dopahar|madhyahnam|shaam|sham|saayantram|sayantram|raat|raatri|ratri)\\s+(?:ko\\s+)?)?\\d{1,2}(?:[: ]\\d{2})?\\s+(?:ki|ku|baje|gantalaku|gantalaki))\\s+(.+)$", "$1 $3 $2 $4")); // "... ravi ki 5 ki call cheyali"
        if (on != null && week.matches() && (r = EVERY_REMIND.matcher("roz " + week.group(2))).matches()) { // "prathi somavaram 8 ki gym gurthu chey" was once, tonight
            String n = numbers(r.group(1)), at = Reword12.when(n == null ? r.group(1) : n);
            if (at != null && at.matches("at \\d{1,2}(?::\\d{2})?")) { int h = Integer.parseInt(at.substring(3).split(":")[0]); at += h >= 8 && h <= 11 ? " am" : " pm"; }
            return at == null ? null : "remind me every " + on.name().toLowerCase(Locale.ROOT) + " " + at.replaceFirst("^tomorrow ", "") + " to " + r.group(2);
        }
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
            {"^volume\\s+th?agg?inchi\\s+(.+)$", "volume down and $1"},
            {"^alarm\\s+(?:off " + DO + "|vaddu|oddu|teesey|cancel " + DO + ")\\s+(?:repu|repati|kal|repati di|kal ka|kal wala)$", "delete alarm"},
            {"^(?:prepone|postpone)\\s+(?:my\\s+|the\\s+)?(\\d{1,2}(?:[: ]\\d{2})?(?:\\s+[ap]m)?)(?:\\s+o ?clock)?\\s+alarm\\s+to\\s+(\\d{1,2}(?:[: ]\\d{2})?(?:\\s+[ap]m)?)(?:\\s+o ?clock)?$", "move my $1 alarm to $2"},
            {"^(?!.*\\b\\d{1,2}(?:[: ]\\d{2})?\\s?(?:ki|ku|baje|gantala[a-z]*|am|pm|minutes?|nimishala[a-z]*)\\b)(?!(?:.*\\b)?(?:repu|kal|ellundi|parso|udayam|sayantram|saayantram|ratri|subah|shaam|raat|poddunna|prathi|roju|roz|har|tarvata|baad)\\b)(?:(?:aaj|ivala|naku|naaku)\\s+)?(.+?\\s(?:ivvali|undi))\\s+gurth?u\\s*" + CHEY + "$", "remind me to $1"},
            {"^(?:konchem\\s+sepu\\s+(?:tarvata|taruvata|aagi|ayyaka)|konchem\\s+sepatlo|kaasepu\\s+(?:tarvata|aagi)|thodi\\s+der\\s+(?:baad|mein|me)|baad\\s+mein|later)\\s+" + TO + "(?:call|phone)\\s+(?:" + DO + "|lagana|lagao)$", "remind me to call $1"},
            {"^(?:(?:" + LaterDay.WEEK_WORDS + "|kal|repu)\\s+)?(?:chutti\\s+hai\\s+|selavu\\s+)?alarm\\s+(?:vaddu|oddu|mat\\s+(?:bajana|bajao|lagana))$", "delete alarm"},
            {"^(?:office|meeting|class|work|pani|kaam|school|college|movie|cinema)\\s+(?:ayyaka|ayipoyaka|tarvata|taruvata|ke baad|khatam hone ke baad)\\s+" + TO + "(?:call|phone)\\s+(?:" + DO + "|lagana|lagao)$", "remind me to call $1"},
            {"^(?:next week|vache vaaram|agle hafte)\\s+" + TO + "(?:message|msg)\\s+(?:" + SEND + "|" + DO + ")$", "remind me to message $1"},
            {"^" + TO + "(\\d{1,2}\\s+(?:january|february|march|april|may|june|july|august|september|october|november|december))\\s+(?:na|naadu|ko|ki|ku)\\s+(happy\\s+[a-z ]+?)\\s+(?:ani\\s+)?" + SEND + "$", "send $3 to $1 on $2"},
            {"^(?:naa\\s+|na\\s+|mera\\s+|mere\\s+)?(\\d{1,2}(?:[: ]\\d{2})?)\\s+(?:(?:ki|ku|baje|baje ka|baje wala|gantala)\\s+)?alarm\\s?(?:ni|ko)?\\s+(?:teesesi\\s+|hata ke\\s+|cancel chesi\\s+)?(\\d{1,2}(?:[: ]\\d{2})?)\\s+(?:ki|ku|baje|gantalaku)\\s+(?:marchu|pettu|" + DO + "|lagao|laga do)$", "move my $1 alarm to $2"},
            {"^reminder\\s+(\\d{1,2}(?:[: ]\\d{2})?)\\s+(?:ki|ku|baje)\\s+(?:undi|hai|unnadi)\\s+(\\d{1,2}(?:[: ]\\d{2})?)\\s+(?:ki|ku|baje)\\s+(?:marchu|pettu|" + KARO + ")$", "move my $1 reminder to $2"},
            {"^(wi ?fi|mobile data|data|bluetooth|hotspot|torch)\\s+(on|off)\\s+" + DO + "\\s+((?:(?:ratri|raatri|raat|udayam|subah|sayantram|saayantram|shaam)\\s+(?:ko\\s+)?\\d{1,2}(?:[: ]\\d{2})?\\s+(?:ki|ku|baje|gantalaku))|\\d{1,3}\\s+(?:nimishala|nimishalu|minutes?|minat)\\s+(?:tarvata|taruvata|baad|ke baad))$", "$3 $1 $2 chey"},
            {"^phone\\s+((?:ratri|raatri|raat|udayam|subah|sayantram|saayantram|shaam)\\s+(?:ko\\s+)?\\d{1,2}(?:[: ]\\d{2})?\\s+(?:ki|ku|baje|gantalaku))\\s+silent\\s+(?:lo\\s+pettu|" + DO + ")$", "$1 silent lo pettu"},
            {"^volume\\s+penchi\\s+(.+)$", "volume up and $1"},
            {"^(?:oka\\s+)?alarm\\s+(?:pettu|pettandi)\\s+(?:repu\\s+)?udayam(?:\\s?(?:ki|ku))?$|^(?:kal\\s+)?subah\\s+(?:ke liye|ka)\\s+(?:ek\\s+)?alarm\\s+(?:laga do|lagao|lagana)$", "set an alarm"},
            {"^(?:(?:aaj|kal|repu|repati|ivala|ee roju|today|tomorrow|subah|udayam|aa|ee|woh|wo)\\s+)?(?:(?:ka|ki|wala|holiday|selavu|chutti hai)\\s+)?alarm\\s?(?:ni|ko)?\\s+(?:teesey|teeseyyi|teeseyi|teesesey|vaddu|oddu|hata do|hatao|band " + KARO + "|cancel " + DO + "|delete " + DO + "|off " + DO + ")$|^(?:cancel|delete|remove)\\s+(?:the\\s+)?(?:tomorrow|today|morning)(?:'?s)?\\s+alarm$", "delete alarm"},
            {"^wish\\s+((?:my\\s+)?[a-z]+)\\s+(?!.*\\bat\\b)(.+?)\\s+((?:on\\s+.+|tomorrow))$", "send $2 to $1 $3"},
            {"^(?:abhi nahi|abhi nahin|abhi mat|ippudu kaadu|ippudu vaddu)\\s+(?:baad mein|baad me|thodi der baad|taruvata|tarvata|konchem sepu ayyaka)\\s+" + TO + "(?:call|phone)\\s+(?:" + DO + "|lagana|lagao)$|^" + TO + "(?:abhi nahi|abhi nahin|abhi mat|ippudu kaadu|ippudu vaddu)\\s+(?:baad mein|baad me|thodi der baad|taruvata|tarvata)\\s+(?:call|phone)\\s+(?:" + DO + "|lagana|lagao)$", "remind me to call $1$2"},
            {"^(?:aaj|kal|repu|ivala|ee roju)\\s+(?:ka\\s+)?alarm\\s+(?:mat " + "(?:bajao|bajana|karo)" + "|vaddu|oddu|nahi chahiye|nahin chahiye|band " + KARO + "|off " + DO + "|teesey|hata do|hatao|cancel " + DO + ")$", "delete the alarm"},
            {"^(?:mujhe\\s+|naku\\s+|nenu\\s+)?(?:kal|repu)\\s+(?:subah\\s+|udayam\\s+|poddunn[ae]\\s+)?(?:jaldi\\s+|tondaraga\\s+|thondaraga\\s+)?(?:uthna hai|uthana|utha dena|levali|lepu|lepandi)$", "set an alarm"},
            {"^" + TO + "(?:malli\\s+|phir se\\s+|phir\\s+)?(?:adhe|ade|adey|same|wahi|vahi)\\s+(?:message|msg)\\s+(?:" + SEND + "|" + DO + ")$", "send the same to $1"},
            {"^((?:january|february|march|april|may|june|july|august|september|october|november|december)\\s+\\d{1,2}|new year|christmas)\\s*(?:ki|ku|ko|na|roju)\\s+(\\d{1,2}(?:[: ]\\d{2})?\\s+(?:ki|ku|baje|gantalaku))\\s+(.+?)\\s+(?!andari|sab)([a-z]+)\\s?(?:ki|ku|ko)\\s+" + SEND + "$", "$1 ki $2 $4 ki $3 pampu"},
            {"^((?:january|february|march|april|may|june|july|august|september|october|november|december)\\s+\\d{1,2}|new year|christmas)\\s*(?:ki|ku|ko|na|roju)\\s+(?!andari|sab)([a-z]+)\\s?(?:ki|ku|ko)\\s+(?!\\d)(.+?)\\s+(?:ani\\s+)?" + SEND + "$", "send $3 to $2 on $1"},
            {"^((?:january|february|march|april|may|june|july|august|september|october|november|december)\\s+\\d{1,2}|new year|christmas)\\s*(?:ki|ku|ko|na|roju)\\s+(.+?)\\s+(?!andari|sab)([a-z]+)\\s?(?:ki|ku|ko)\\s+" + SEND + "$", "send $2 to $3 on $1"},
            // "ravi ya priya ko call karo" must not pick one of them: "who should I call?"
            {"^(?:call|phone|ring)\\s+[a-z]+\\s+or\\s+[a-z]+$|^[a-z]+\\s?(?:ko|ki|ku)?\\s+(?:ya|yaa|leda|lekapothe|or)\\s+[a-z]+\\s?(?:ko|ki|ku)\\s+(?:call|phone)\\s+(?:" + DO + "|lagao|kottu)$", "call"},
            {"^alarm\\s?(?:ni|ko)?\\s+(\\d{1,2}(?::\\d{2})?)\\s+(?:nunchi|nundi|baje se|se)\\s+(\\d{1,2}(?::\\d{2})?)\\s+(?:ki|ku|baje|pe)?\\s*(?:marchu|maarchu|change " + DO + "|" + KARO + ")$", "move my $1 alarm to $2"},
            {"^alarm\\s+(\\d{1,2}(?::\\d{2})?)\\s+(?:ki|ku|baje)\\s+(?:pettu|lagao|laga do)\\s+(?:inka|aur|mariyu)\\s+(\\d{1,2}(?::\\d{2})?)\\s*(?:ki|ku|baje)?(?:\\s+(?:kuda|kooda|bhi|ka bhi))?$", "$1 aur $2 baje ka alarm laga do"},
    };
    private static final Pattern[] ASKS_P = compile(ASKS);

    /** "ravi ki call cheyyamani cheppu", "ravi ni 5 ki rammani cheppu", "ravi ki repu raavaddani cheppu": told as if said to them. */
    private static final Pattern TELL_TO = Pattern.compile("^([a-z]{2,}?)\\s?(?:ki|ku|ni|nu)\\s+(?:(.+?)\\s+)?([a-z]*?)(mani|vaddani|oddani|nani|undani|ledani|indani|adani)\\s+(?:cheppu|cheppandi|cheppava|message (?:pettu|pampu|chey))$");

    static String tellTo(String t) {
        Matcher m = TELL_TO.matcher(t);
        if (!m.matches() || Reword12.nobody(m.group(1)) || m.group(3).isEmpty() && m.group(4).matches("mani|nani|adani")) return null;
        String verb = m.group(3), end = m.group(4), said = end.equals("nani") ? verb + "nu" : end.equals("ledani") ? verb + "ledu" : end.equals("adani") ? verb + "adu" : end.matches("[ui]ndani") ? verb + end.substring(0, 2) + "di" : !m.group(4).equals("mani") ? verb + "vaddu" : verb.matches("ram|ra") ? "raa" : verb.endsWith("yya") ? verb.substring(0, verb.length() - 1) + "i" : verb.matches("che+ya") ? "cheyi" : verb.endsWith("a") ? verb.substring(0, verb.length() - 1) + "u" : null;
        return said == null ? null : "message " + m.group(1) + " saying " + (m.group(2) == null ? "" : m.group(2) + " ") + said;
    }

    private static final String PART_TIME = "((?:(?:udayam|subah|poddunn[ae]|madhyahnam|dopahar|sayantram|shaam|ratri|raat)\\s+(?:ko\\s+)?)?\\d{1,2}(?:[: ]\\d{2})?)\\s+(?:ki|ku|baje|gantalaku)";
    static final String EACH_DAY = "(?:prathi roju|prati roju|roju|roz|har roz|daily)", GURTHU = "(?:gurth?u\\s*(?:chey|cheyyi|cheyi)|yaad\\s+(?:dilana|dila do|dilao|dila dena))";
    private static final Pattern[] DAILY_REMIND = {Pattern.compile("^" + PART_TIME + "\\s+(.+?)\\s+" + GURTHU + "\\s+" + EACH_DAY + "$"), Pattern.compile("^" + EACH_DAY + "\\s+(.+?)\\s+" + GURTHU + "\\s+" + PART_TIME + "$"),
            Pattern.compile("^(.+?)\\s+" + GURTHU + "\\s+" + EACH_DAY + "\\s+" + PART_TIME + "$"),
            Pattern.compile("^(.+?(?:ali|hai|na))\\s+" + EACH_DAY + "\\s+" + PART_TIME + "(?:\\s+" + GURTHU + ")?$")};
    private static final Pattern DAILY_SEND = Pattern.compile("^([a-z]+)\\s?(?:ki|ku|ko)\\s+" + EACH_DAY + "\\s+" + PART_TIME + "\\s+(.+?)\\s+(?:ani\\s+)?" + SEND + "$|^" + EACH_DAY + "\\s+" + PART_TIME + "\\s+([a-z]+)\\s?(?:ki|ku|ko)\\s+(.+?)\\s+(?:ani\\s+)?" + SEND + "$");

    /** "udayam 6 ki walking gurthu chey roju", "amma ki roju ratri 9 ki good night pampu": every day, not once or now. Or null. */
    static String daily(String t) {
        String n = numbers(t), every = everyDay(t);
        return every != null || n == null ? every : everyDay(n); // "roju ratri tommidi gantalaku"
    }

    private static String everyDay(String t) {
        for (int i = 0; i < DAILY_REMIND.length; i++) {
            Matcher m = DAILY_REMIND[i].matcher(t);
            if (!m.matches()) continue;
            String at = Reword12.when(m.group(i == 0 ? 1 : 2));
            return at == null ? null : "remind me every day " + at + " to " + m.group(i == 0 ? 2 : 1);
        }
        Matcher m = DAILY_SEND.matcher(t);
        if (!m.matches()) return null;
        boolean nameFirst = m.group(1) != null;
        String who = m.group(nameFirst ? 1 : 5), at = Reword12.when(m.group(nameFirst ? 2 : 4));
        return at == null || Reword12.nobody(who) ? null : "every day " + at + " send " + m.group(nameFirst ? 3 : 6) + " to " + who;
    }

    private static final Pattern BEFORE_EN = Pattern.compile("^remind me\\s+(\\d{1,3})\\s+minutes?\\s+before\\s+(?:my\\s+|the\\s+)?(tomorrow(?:'s)?\\s+)?(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?\\s+(?:o'?clock\\s+)?(.+)$");
    private static final Pattern BEFORE = Pattern.compile("^(?:naku\\s+|naaku\\s+|mujhe\\s+)?(repu\\s+|kal\\s+)?(?:(udayam|subah)\\s+|(sayantram|shaam|ratri|raat)\\s+)?(\\d{1,2})(?:[: ](\\d{2}))?\\s+(?:ki|ku|baje|gantalaku)\\s+(.+?)\\s+(?:undi|vundi|hai)\\s+(\\d{1,3})\\s+(?:minutes?|minat|nimishalu|nimishala)\\s+(?:mundu|munde|pehle|pahle)\\s+(?:ga\\s+)?(?:gurth?u\\s*(?:chey|cheyyi|cheyi|cheyyandi)|yaad\\s+(?:dilana|dila do|dilao|dila dena|dila)|cheppu|batana)$");

    /** "5 ki meeting undi 10 minutes mundu gurthu chey": "remind me at 4:50 pm to meeting" (it was set for 5), or null. */
    static String before(String t) {
        String n = numbers(t), early = early(t);
        return early != null || n == null ? early : early(n); // "paanch baje meeting hai das minute pehle ..."
    }

    private static final Pattern STATE = Pattern.compile("(?!(?:.*\\b)?(?:jab|agar|if|when|ayithe|aithe|unte|appudu|appudalla|to)\\b)[a-z0-9 :]+?\\s(?:undi|vundi|unna|unnanu|unnam|hai|hain|hoon|hu|avutundi|avuthundi|ayyindi|ayipoyindi|aipoyindi|kodutundi|kodthundi|vasthundi|vastundi|vinapadatledu|vinipinchatledu|kanipinchatledu|padatledu|raha|rahi|ho gaya|ho gayi|nidrapotunna|padukuntunna|vellali)|nenu (?:nidrapotunna|padukuntunna)|vinapadatledu|vinipinchatledu|kanipinchatledu");
    private static final java.util.Set<VoiceCommand.Type> PLAIN_JOBS = java.util.EnumSet.of(VoiceCommand.Type.ALARM, VoiceCommand.Type.TIMER, VoiceCommand.Type.VOLUME, VoiceCommand.Type.VOLUME_SET, VoiceCommand.Type.TORCH, VoiceCommand.Type.RINGER,
            VoiceCommand.Type.TOGGLE, VoiceCommand.Type.BRIGHTNESS, VoiceCommand.Type.MEDIA);

    /** "exam undi repu 5 ki lepu", "awaaz badhao sunai nahi de raha": the job without the reason around it, or null. */
    static VoiceCommand withoutReason(String t, java.util.function.Function<String, VoiceCommand> read) {
        String[] w = t.split(" ");
        if (w.length > 12) return null; // a story, and slow to try at every word
        for (int i = 2; i < w.length; i++) { // the reason first
            String why = String.join(" ", java.util.Arrays.copyOfRange(w, 0, i)), job = String.join(" ", java.util.Arrays.copyOfRange(w, i, w.length));
            VoiceCommand v = STATE.matcher(why).matches() ? read.apply(job) : null;
            if (v != null && PLAIN_JOBS.contains(v.type)) return v;
        }
        for (int i = w.length - 1; i >= 2; i--) { // or after it
            String why = String.join(" ", java.util.Arrays.copyOfRange(w, i, w.length)), job = String.join(" ", java.util.Arrays.copyOfRange(w, 0, i));
            VoiceCommand v = STATE.matcher(why).matches() || why.matches("(?:sunai|sunayi) nahi.*") ? read.apply(job) : null;
            if (v != null && PLAIN_JOBS.contains(v.type)) return v;
        }
        return null;
    }

    private static String early(String t) {
        Matcher m = BEFORE_EN.matcher(t);
        boolean en = m.matches();
        if (!en && !(m = BEFORE.matcher(t)).matches()) return null;
        int early = Integer.parseInt(m.group(en ? 1 : 7)), h = Integer.parseInt(m.group(en ? 3 : 4));
        String min = m.group(en ? 4 : 5), what = m.group(6);
        if (h < 1 || h > 23) return null;
        boolean day = m.group(en ? 2 : 1) != null, am = en ? "am".equals(m.group(5)) : m.group(2) != null, pm = en ? "pm".equals(m.group(5)) : m.group(3) != null;
        if (h < 12 && (pm || !am && h < 8)) h += 12; // a meeting at 5 is in the afternoon
        else if (h == 12 && am) h = 0;
        int at = h * 60 + (min == null ? 0 : Integer.parseInt(min)) - early;
        if (at < 0) return null;
        return "remind me " + (day ? "tomorrow " : "") + "at " + (at / 60 % 12 == 0 ? 12 : at / 60 % 12) + String.format(java.util.Locale.ROOT, ":%02d", at % 60) + (at >= 720 ? " pm" : " am") + " to " + what;
    }

    private static final Pattern MONTH_END = Pattern.compile("(?:at\\s+|by\\s+|on\\s+)?(?:the\\s+)?(?:end of (?:the|this) month|last day of (?:the|this) month|month end)(?:\\s?(?:ki|ku|ko|lo|mein|me|pe))?\\b|\\b(?:ee\\s+|is\\s+)?(?:mah(?:i|ee)ne\\s+ke\\s+(?:end|aakhri|akhri|aakhir|akhir)(?:\\s+din)?(?:\\s+(?:mein|me|ko))?|nela\\s+(?:akhariki|aakhariki|akhariku|chivariki|chivarilo|chivarna))");

    /** "month end ki rent gurthu chey": "on the 31st rent gurthu chey", or null when it names no month end or every one. */
    static String monthEnd(String t, java.time.LocalDate today) {
        Matcher m = MONTH_END.matcher(t);
        if (!m.find() || t.matches(".*\\b(?:every|each|har|prathi|prati)\\b.*")) return null;
        int last = today.lengthOfMonth();
        String day = last == 31 ? "31st" : last + "th";
        String rest = (t.substring(0, m.start()) + t.substring(m.end())).replaceAll("\\s+", " ").trim();
        Matcher what = MONTH_REMIND.matcher(rest);
        return !what.matches() ? null : "remind me on the " + day + " to " + (what.group(1) != null ? what.group(1) : what.group(2));
    }

    private static final Pattern MONTH_REMIND = Pattern.compile("^remind me\\s+(?:to\\s+)?(.+)$|^(?:naku\\s+|naaku\\s+|mujhe\\s+)?(.+?)\\s+(?:gurth?u\\s+(?:chey|cheyyi|cheyi|cheyandi)|yaad\\s+(?:dilana|dila do|dilao|dila dena|dila)|ani\\s+gurth?u\\s+chey)$");

    /** "abhi nahi baad mein ravi ko call karna": "remind me to call ravi". Any other sentence as it is. */
    static String asks(String text) {
        String plain = Reword12.plain(text == null ? "" : text), t = plain.replaceAll("\\bbirthday wishes(?=\\s+(?:ani\\s+)?" + SEND + "$)", "happy birthday").replaceAll("\\b(sankranti|ugadi|diwali|dasara|holi|christmas|new year|eid|onam|pongal) wishes(?=\\s+(?:ani\\s+)?" + SEND + "$)", "happy $1"); // "repu birthday wishes pampu"
        for (int i = 0; i < ASKS.length; i++) {
            Matcher m = ASKS_P[i].matcher(t);
            if (m.matches()) {
                String said = ASKS[i][1];
                for (int g = m.groupCount(); g >= 1; g--) said = said.replace("$" + g, m.group(g) == null ? "" : m.group(g));
                return said;
            }
        }
        return t.equals(plain) ? text : t;
    }

    private static final Pattern[] SURE_P = compile(Words13.SURE), SAID_P = compile(Words13.SAID);

    private static Pattern[] compile(String[][] rules) {
        Pattern[] p = new Pattern[rules.length];
        for (int i = 0; i < rules.length; i++) p[i] = Pattern.compile(rules[i][0]);
        return p;
    }

    /** "prathi somavaram 8 ki gym gurthu chey": every Monday, read before the day is lost; else null. */
    static String weekly(String t, VoiceCommand c) {
        Matcher day = EVERY_WEEK.matcher(t);
        return day.matches() && AskUnclear.day(day.group(1)) != null && (c.type == VoiceCommand.Type.UNKNOWN || c.type == VoiceCommand.Type.REMINDER || c.type == VoiceCommand.Type.REMINDER_PLAN) && !c.target.startsWith("weekly:") ? every(t) : null;
    }

    /** What to read instead even when the sentence was understood, or null. */
    static String sure(String t, VoiceCommand c) {
        if (c.type == VoiceCommand.Type.CALL || c.type == VoiceCommand.Type.UNKNOWN) { String told = tellTo(t); if (told != null) return told; }
        if (t.matches("^(?:call|phone|message|msg)\\s+(?:" + KU + "|" + MAT + "|vaddu|oddu)\\s+[a-z]+\\s?(?:ki|ku|ko)$")) return "cancel"; // "call cheyyaku ravi ki" rang Ravi
        String every = daily(t);
        if (every != null) return every;
        // "ravi ko message mat bhejo" typed "message mat" to Ravi; a waiting message to Ravi is what it can mean.
        if ((c.type == VoiceCommand.Type.SEND_MESSAGE || c.type == VoiceCommand.Type.CALL || c.type == VoiceCommand.Type.REPLY) && NOT_DONE.matcher(t).matches()) return "cancel";
        if ((c.type == VoiceCommand.Type.REMINDER || c.type == VoiceCommand.Type.UNKNOWN) && EVERY_REMIND.matcher(t).matches()) return every(t);
        if (c.type == VoiceCommand.Type.SEND_MESSAGE && !TELLS.matcher(t).matches()) { Matcher m = NOT_SENT.matcher(t); if (m.matches() && !Reword12.nobody(m.group(1))) return "don't send the message to " + m.group(1); }
        Matcher not = NOT_HIM.matcher(t);
        if (not.matches() && (c.type == VoiceCommand.Type.UNKNOWN || c.type == VoiceCommand.Type.CALL || c.type == VoiceCommand.Type.SEND_MESSAGE) && !(c.type == VoiceCommand.Type.SEND_MESSAGE && t.matches("(?:message|text|send|tell)\\b.*"))) {
            VoiceCommand v = VoiceCommand.parse(not.group(1));
            if (v.type == VoiceCommand.Type.CALL || v.type == VoiceCommand.Type.SEND_MESSAGE) return not.group(1);
        }
        String instead = instead(t);
        if (instead != null) return instead;
        String list = groceries(t);
        if (list != null) return list;
        if (c.type == VoiceCommand.Type.SEND_MESSAGE || c.type == VoiceCommand.Type.CALL || c.type == VoiceCommand.Type.UNKNOWN) { String p = partOfDay(t); if (p != null) return p; }
        String s = c.type == VoiceCommand.Type.REMINDER || c.type == VoiceCommand.Type.REMINDER_PLAN || c.type == VoiceCommand.Type.SEND_LATER ? null : after(t);
        return s != null ? s : first(t, Words13.SURE, SURE_P);
    }

    /** What to read instead of a sentence nothing understood, or null. */
    static String said(String t) {
        String s = every(t);
        Matcher m = s == null && numbers(t) == null ? PART_REMIND.matcher(t) : null; // "sayantram aaru gantalaku …" has its hour
        Matcher last = Pattern.compile("^(.+?(?:ali|hai|na))\\s+" + PARTS + "(?:\\s+ko)?\\s+" + GURTHU + "$").matcher(t); // "gas book cheyyali sayantram gurtu cheyyi"
        if (s == null && last.matches()) return "remind me " + hourOf(last.group(2)) + " to " + last.group(1);
        if (m != null && m.matches() && !m.group(2).matches("\\d.*")) s = "remind me " + hourOf(m.group(1)) + " to " + m.group(2);
        if (s == null) s = wake(t);
        if (s == null && (m = WEEKLY.matcher(t)).matches() && AskUnclear.day(m.group(1)) != null) s = "remind me every " + AskUnclear.day(m.group(1)).name().toLowerCase(Locale.ROOT) + " to " + m.group(2);
        return s != null ? s : first(t, Words13.SAID, SAID_P);
    }

    private static String first(String t, String[][] rules, Pattern[] patterns) {
        for (int i = 0; i < rules.length; i++) {
            Matcher m = patterns[i].matcher(t);
            if (!m.matches() || rules[i][0].contains(TO) && m.group(1) != null && Reword12.nobody(m.group(1))) continue;
            String said = rules[i][1];
            if (said.length() > 1 && said.startsWith("@")) { // "sayantram 5 ki torch veyyi"
                String at = Reword12.when(m.group(1));
                if (at == null) continue;
                said = at + (said.equals("@torch") ? m.group(2) != null ? " turn on the torch" : " turn off the torch" : m.group(2) != null ? " play music" : " stop the music");
            }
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
