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
    static boolean negative(String t) { return NOT_DONE.matcher(t).matches() || t.matches("(?:cancel|cancel cancel) (?:chey|cheyyi|karo|kar do)|[a-z0-9 ]+ (?:chey|cheyyi|cheyi|pettu|pampu|veyyi|karo|kar do|bhejo) (?:vaddu|oddu|nahi rehne do|rehne do)") || NEGATIVE.matcher(t).matches() && !TELLS.matcher(t).matches(); }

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

    /** "ravi ki ratri 10 ki call cheyyi" and "padi gantalaku ravi ki call cheyyi" rang Ravi at once: the call is for then. */
    private static String thenNotNow(String t) {
        t = t.replaceFirst("\\b(?:abhi|ippudu)\\s+(?:nahi|nahin|kaadu|kadu|vaddu|oddu)\\s+(?=(?:" + A_DAY_WORD + "|" + PARTS + "|\\d))", ""); // "ravi ko abhi nahi raat ko call karna"
        String n = numbers(t);
        String s = n == null ? t : n;
        Matcher m;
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

    private static final String A_THING = "(?:youtube|spotify|whatsapp|instagram|facebook|chrome|maps|telegram|volume|sound|brightness|call|phone|message|msg|sms|alarm|timer|reminder|wi ?fi|bluetooth|torch|light|repu|kal|ellundi|parso|ivala|aaj|ippudu|abhi|udayam|subah|sayantram|shaam|ratri|raat|\\d{1,2}(?::\\d{2})?)";
    /** "youtube kaadu spotify teruvu", "6 kaadu 7 ki alarm pettu": the second one is meant. Things and times only: "nenu kaadu ...", "main nahi aaunga" are words. */
    private static final Pattern INSTEAD = Pattern.compile("^" + A_THING + "(?:\\s?(?:ki|ku|baje|ko|lo|pe))?\\s+(?:kaadu|kadu|nahi|nahin|vaddu|oddu)\\s+(" + A_THING + "\\b.*\\s.*)$");

    private static String instead(String t) {
        Matcher m = INSTEAD.matcher(t);
        if (!m.matches()) return null;
        String job = m.group(1), turned = job.replaceFirst("^(.+?)\\s+([a-z]+)\\s?(ki|ku|ko)$", "$2 $3 $1"), later = thenNotNow(turned);
        if (later != null) return later;
        for (String s : new String[]{job, turned, verbFirst(job), said(job), first(job, SURE, SURE_P)}) if (s != null && VoiceCommand.parse(s).type != VoiceCommand.Type.UNKNOWN) return s;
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

    private static final String[] HOURS = {"ek|okati|one", "do|rendu|two", "teen|moodu|mudu|three", "chaa?r|naa?lugu|four", "paa?nch|aidu|five", "che|chhe|chah|aaru|six", "saat|edu|yedu|seven", "aath|enimidi|eight", "nau|tommidi|thommidi|nine",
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
        return s.replaceAll("\\b(?:va(?:chh?|cc?h)e vaa?ram|agle hafte|agle week|next week)\\s+(?=" + LaterDay.WEEK_WORDS + ")", "next ").replaceAll("\\b(?:ratri|raatri|rathri|raathri)\\s+(?:12|pannendu)(?:[: ]00)?\\s+(?:ki|ku|gantalaku|gantalaki)\\b", "raat 12 baje").replaceAll("^(?:bas|bos)\\s+(?=(?:ki|ko|ku|ka)\\b)", "boss ").replaceAll("\\bnelakharuki\\b", "nela akhariki").replaceAll("\\bpodduna\\b", "poddunna").replaceAll("\\bekkadundi\\b", "ekkada undi");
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
            {"^volume\\s+th?agg?inchi\\s+(.+)$", "volume down and $1"},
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
        String verb = m.group(3), end = m.group(4), said = end.equals("nani") ? verb + "nu" : end.equals("ledani") ? verb + "ledu" : end.equals("adani") ? verb + "adu" : end.matches("[ui]ndani") ? verb + end.substring(0, 2) + "di" : !m.group(4).equals("mani") ? verb + "vaddu" : verb.matches("ram|ra") ? "raa" : verb.endsWith("yya") ? verb.substring(0, verb.length() - 1) + "i" : verb.endsWith("a") ? verb.substring(0, verb.length() - 1) + "u" : null;
        return said == null ? null : "message " + m.group(1) + " saying " + (m.group(2) == null ? "" : m.group(2) + " ") + said;
    }

    private static final String PART_TIME = "((?:(?:udayam|subah|poddunn[ae]|madhyahnam|dopahar|sayantram|shaam|ratri|raat)\\s+(?:ko\\s+)?)?\\d{1,2}(?:[: ]\\d{2})?)\\s+(?:ki|ku|baje|gantalaku)";
    private static final String EACH_DAY = "(?:prathi roju|prati roju|roju|roz|har roz|daily)", GURTHU = "(?:gurth?u\\s*(?:chey|cheyyi|cheyi)|yaad\\s+(?:dilana|dila do|dilao|dila dena))";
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
            {"^(open|play|search|close)\\s+" + DO + "\\s+(.+?)$", "$1 $2"},
            {"^navigate\\s+" + DO + "\\s+(?:ghar|intiki|illu)$", "navigate to home"},
            {"^(?:call|phone)\\s+(?:vachinda|vachindi|aaya|aaya kya|aaya tha|aaya tha kya)\\s+([a-z]+)\\s+(?:nunchi|se|ka|di)$", "any missed call from $1"},
            {"^(?:message|msg)\\s+(?:vachinda|vachindi|aaya|aaya kya)\\s+([a-z]+)\\s+(?:nunchi|se|ka|di)$", "did $1 message"},
            {"^(?:message|msg)s?\\s+(?:chaduvu|padho|chupinchu|dikhao)\\s+([a-z]+)\\s+(?:di|vi|nunchi|ka|ke|se)$", "read $1's messages"},
            {"^(?:call|phone)\\s+[a-z]+\\s+(?:kaadu|kadu|vaddu|oddu|nahi|nahin)\\s+([a-z]+)\\s?(?:ki|ku|ko)\\s+(?:" + DO + "|lagao|kottu)$", "call $1"},
            {"^(?:message|msg)\\s+[a-z]+\\s+(?:kaadu|kadu|vaddu|oddu|nahi|nahin)\\s+([a-z]+)\\s?(?:ki|ku|ko)\\s+(?:" + DO + "|" + SEND + ")$", "send a message to $1"},
            {"^send\\s+(.+?)\\s+to\\s+[a-z]+\\s+no\\s+(?:wait\\s+|sorry\\s+)?(?:to\\s+)?([a-z]+)$", "send $1 to $2"},
            {"^open\\s+[a-z]+\\s+no\\s+(?:wait\\s+|sorry\\s+)?(?:open\\s+)?([a-z]+)$", "open $1"},
            {"^play\\s+(?:the\\s+)?(?:songs?|music)\\s+no\\s+(?:wait\\s+)?stop$", "stop the music"},
            {"^youtube\\s+(?:lo|mein|me|pe|par)\\s+(.+\\s(?:videos?|songs?|movies?|trailers?|shorts?|live))$", "search $1 on youtube"},
            {"^google\\s+" + DO + "\\s+(.+)$", "search $1 on google"},
            {"^" + TO + "(?:naa|mera|my)\\s+(?:phone\\s+)?number\\s+" + SEND + "$", "send my number to $1"},
            {"^" + TO + "(?:silent ga|hindi lo|telugu lo|english lo|hindi mein|english mein|telugu mein|tondaraga|jaldi|oka|ek|inko|inkoka)\\s+(?:message|msg)\\s+(?:" + SEND + "|" + DO + ")$", "send a message to $1"},
            {"^(?:oka|ek|one)\\s+note\\s+(?:rayi|raayi|rasuko|raasuko|likho|likh lo|chesuko|pettu)\\s+(.+)$", "note $1"},
            {"^notes?\\s+(?:padho|padh ke sunao|chaduvu|sunao)$", "read my notes"},
            {"^(?:ring|ringtone|ringer)\\s+(?:volume|sound)\\s+(?:full|motham)(?:\\s+(?:" + DO + "|pettu))?$", "ring volume 100"},
            {"^wi ?fi\\s+connect\\s+" + DO + "$", "connect to wifi"},
            {"^bluetooth\\s+(?:lo|se|ki|ko)\\s+([a-z]+)\\s+connect\\s+" + DO + "$", "connect to $1"},
            {"^battery\\s+(?:bachao|bachana|save|saving)\\s+(?:mode\\s+)?(?:on\\s+)?" + DO + "$", "turn on battery saver"},
            {"^(?:send|put|drop|write)\\s+(?:one|a|an)\\s+(?:message|msg)\\s+to\\s+([a-z]+)$", "send a message to $1"},
            {"^play\\s+one\\s+(?!(?:good|nice|best|random|more|another|new|other)\\b)(.+?)\\s+song$", "play $1 songs"},
            {"^((?:call|phone|message|msg)\\s+(?:nahi|nahin|raledu|ledu|cut|busy)\\b.*?)\\s+(?:ani\\s+)?([a-z]+)\\s?(?:ki|ku|ko)\\s+" + SAY + "$", "send $1 to $2"},
            {"^([a-z]+(?:\\s[a-z]+)?)\\s+(?:dhundo|vethuku|vetuku)\\s+(?:paas mein|daggaralo|daggarlo)$", "find $1 near me"},
            {"^" + TO + "(?!idi|adi|nenu|main|yeh|woh)([a-z]+)\\s+(?:kaadu|kadu|nahi|nahin)\\s+(?!ani\\b)([a-z]+)\\s+(?:ani\\s+)?" + SEND + "$", "send $3 to $1"},
            {"^(?:nearest|daggaralo unna|najdeeki|daggari)\\s+(.+?)\\s+(?:ki|ku|ko)\\s+(?:teesukellu|teesuku vellu|le chalo|vellali|jaana hai)$", "directions to the nearest $1"},
            {"^" + TO + "(?:vanda|sau|veyyi|hazaa?r|(?:" + String.join("|", HOURS) + ")\\s+(?:vandalu|sau|velu|hazaa?r))\\s+" + SEND + "$", "send money to $1"},
            {"^(?:naa|mera)\\s+phone\\s?(?:ki|ko)\\s+ring\\s+(?:ivvu|" + DO + ")$", "find my phone"},
            {"^(?:naa|mere)\\s+(?:daggara|dagara|paas)\\s+(?:entha|enta|kitna|kitne)\\s+(?:dabbu|dabbulu|paisa|paise)\\s+(?:undi|unnayi|hai|hain)$", "bank balance"},
            {"^whatsapp\\s+(?:lo|mein|me|pe|par)\\s+" + TO + "(?!(?:photo|video|location|voice|audio|call|message|msg|status|file|contact|document|sticker)\\b)(.+?)\\s+(?:ani\\s+)?(?:" + SEND + "|likh do|likho|likh dena|rayi)$", "send $2 to $1"},
            {"^" + TO + "(?:likho|likh do|likh dena)\\s+(.+)$", "send $2 to $1"},
            {"^" + TO + "(?!\\d)(.+?)\\s+(?:likh do|likho|likh dena)$", "send $2 to $1"},
            {"^([a-z]+)\\s+list\\s+(?:lo|mein|me)\\s+(?:rayi|raayi|likho|likh do|pettu|add " + DO + "|daalo|dalo|daal do|dal do)$", "add $1 to my shopping list"},
            {"^nenu\\s+" + TO + "(\\d+)\\s+(?:rupayalu\\s+)?(?:ichanu|icha|ichesanu|ichesa)$", "i spent $2 on $1"},
            {"^(?:aa|ee|yeh|ye|is|us)\\s+app\\s?(?:ni|ko)?\\s+(?:close|band)\\s+" + DO + "$", "close this app"},
            {"^not?e?\\s+(?:rasuko|raasuko|rayi|raayi|chesuko|likho|likh lo)\\s+(.+)$", "note $1"},
            {"^([a-z]+)\\s+(?:ayipoyayi|ayipoyindi|aipoyindi|aipoyayi|khata?m ho (?:gaya|gayi|gaye)|khata?m)\\s+(?:shopping\\s+)?list\\s+(?:lo|mein|me)\\s+(?:pettu|add " + DO + "|daalo|dalo|daal do|dal do|raayi|likho)$", "add $1 to my shopping list"},
            {"^" + TO + "(?:call|phone)\\s+chesi\\s+(.+?)\\s+(?:ani\\s+)?adugu$", "message $1 saying $2"},
            {"^(?:prathi|prati)\\s+nela\\s+(\\d{1,2})\\s*(?:va|th)?\\s*(?:ki|ku)\\s+(?!.*\\d)(.+?)\\s+(?:ani\\s+)?gurth?u\\s*(?:chey|cheyyi|cheyi)$", "remind me every month on the $1th to $2"},
            {"^remind me\\s+(tomorrow|today|tonight)\\s+(\\d{1,2}(?::\\d{2})?)\\s+to\\s+(.+)$", "remind me $1 at $2 to $3"},
            {"^(?:blutooth|bluetuth|blututh|bluethooth|blootooth)\\s+(?:band " + KARO + "|off " + DO + "|aapu|teesey)$", "turn off bluetooth"},
            {"^(?:vifi|wify|waifai|vaifai)\\s+(?:band " + KARO + "|off " + DO + "|aapu|teesey)$", "turn off wifi"},
            {"^(?:battery\\s+(?:full|100(?:\\s+percent)?)|(?:charging|charge)(?:\\s+full)?)\\s+(?:ayyaka|ayithe|aithe|ayyinappudu|hone par|hone pe|ho jaye to|hote hi)\\s+(?:cheppu|batana|bata dena|batao|bata do)$", "tell me when the battery is full"},
            {"^battery\\s+(\\d{1,3})\\s+(?:percent\\s+)?(?:kante|kanna|se)\\s+(?:takkuva|thakkuva|kam)\\s+(?:ayyaka|ayithe|aithe|ayyinappudu|hone par|hone pe|ho jaye to|hote hi|ho to)\\s+(?:cheppu|batana|bata dena|batao|bata do)$", "tell me when battery is below $1"},
            {"^(?:naa\\s+|na\\s+|mera\\s+|ee\\s+|ye\\s+)?phone\\s+(?:ka\\s+)?(?:model|name|company)\\s+(?:enti|emiti|cheppu|kya hai|batao|kaunsa hai)$|^(?:idi\\s+)?(?:e|ee|ye|yeh)\\s+phone\\s+(?:kaunsa hai|enti)$", "what is my phone model"},
            {"^(telegram|instagram|insta|signal|messenger|facebook|snapchat)\\s+(?:lo|pe|par|mein|me)\\s+([a-z]+)\\s?(?:ki|ko|ku)\\s+(?:message|msg)\\s+(?:" + SEND + "|" + DO + ")$", "message $2 on $1"},
            {"^(telegram|instagram|insta|signal|messenger|facebook|snapchat)\\s+(?:lo|pe|par|mein|me)\\s+([a-z]+)\\s?(?:ki|ko|ku)\\s+(?:message|msg)\\s+(?:" + SEND + "|" + DO + ")\\s+(?:ki\\s+)?(.+?)(?:\\s+ani)?$", "message $2 on $1 saying $3"},
            {"^" + TO + "(\\d{1,2}(?::\\d{2})?)\\s+(?:ki|ku|gantalaku|gantalaki)\\s+(?:call|phone)\\s+" + DO + "$", "remind me at $2 to call $1"},
            {"^([a-z]+)\\s+(?:and\\s+|aur\\s+|mariyu\\s+)?([a-z]+)\\s+(?:iddariki|iddariku|idhariki|dono ko|donon ko)\\s+(?:message|msg)\\s+(?:" + SEND + "|" + DO + ")\\s+(?:ki\\s+)?(.+?)(?:\\s+ani)?$", "send $3 to $1 and $2"},
            {"^([a-z]+)\\s+(?:and\\s+|aur\\s+|mariyu\\s+)?([a-z]+)\\s+(?:iddariki|iddariku|idhariki|dono ko|donon ko)\\s+(.+?)\\s+(?:ani\\s+)?" + SEND + "$", "send $3 to $1 and $2"},
            {"^([a-z]+)\\s+whatsapp\\s+chat\\s+(?:open " + DO + "|kholo|khol do|teruvu)$", "open whatsapp chat with $1"},
            {"^(?:google pay|g ?pay|phone ?pe|paytm)\\s+(?:se|lo|tho|to|pe|nunchi)\\s+([a-z]+)\\s?(?:ko|ki|ku)\\s+(\\d+)\\s+(?:rupees\\s+|rupaye\\s+)?(?:" + SEND + "|pay " + DO + "|bhejna)$", "$1 ki $2 pampu"},
            {"^spelling\\s+of\\s+([a-z]+)\\s+(?:cheppu|batao|enti|kya hai)$|^([a-z]+)\\s+(?:ka|ki|di)?\\s*spelling\\s+(?:cheppu|batao|enti|kya hai)$", "spell $1$2"},
            {"^missed calls?\\s+(?:lo|mein|me)\\s+(?:first|last|modati|chivari|pehla|pehle)\\s*(?:number|wala|di|dani)?\\s*(?:ki|ko|ku)\\s+(?:call|phone)\\s+" + DO + "$", "call the last missed call"},
            {"^(?:repu|kal)\\s+(.+?)\\s+(\\d{1,2}(?::\\d{2})?)\\s+(?:ki|ku|baje|gantalaku)\\s+(?:undi|vundi|hai|untundi)\\s+(?:ani\\s+)?(?:gurth?u\\s*(?:chey|cheyyi|cheyi|cheyyandi)|yaad\\s+(?:dilana|dila do|dilao|dila dena|dila))$", "remind me tomorrow at $2 to $1"},
            {"^nearest\\s+([a-z ]+?)\\s+(?:chupinchu|choopinchu|dikhao|batao|cheppu)$", "nearest $1"},
            {"^(?!yahan|yaha|idhar|ikkada|ikkadi|here)([a-z]{3,})\\s+(?:to|nunchi|nundi|se)\\s+([a-z]{3,})\\s?(?:ki|ku|ka|tak)?\\s+(?:entha dooram|entha duram|enta dooram|kitna door hai|kitni door hai|kitna dur hai|kitni dur hai|kitne km|enni km|enni kilometerlu|distance)(?:\\s+(?:hai|undi|entha|kitna hai))?$", "how far is $2 from $1"},
            {"^(?:likh lo|note kar lo|likh ke rakho)\\s+(.+)$", "note that $1"},
            {"^bluetooth\\s+(?:ki|ku|ko|se)\\s+(.+?)\\s+connect\\s+" + DO + "$", "connect to $1"},
            {"^whatsapp\\s+((?:my\\s+)?[a-z]+)\\s+(video|voice|audio) call$", "whatsapp $2 call $1"},
            {"^tell (?:me )?(?:the )?time(?: now)?$", "what time is it"},
            {"^" + TO + "(?:call|phone|message|msg)\\s+(?:chesi|karke|kar ke|petti)\\s+(?!speaker)(.+?)\\s+(?:ani\\s+)?" + SAY + "$", "message $1 saying $2"},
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
            {"^((?!.*\\s(?:ko|ki|ku)\\s).+?)\\s+(?:musey|museyi|museyyi|museseyi|moosey|mooseyi|mooseseyi|muyyi|mooyi)$", "close $1"},
            {"^(?:prathi\\s+|prati\\s+)?(\\d{1,2})\\s+(gantala|gantalu|nimishala|nimishalu)\\s?(?:ki|ku)\\s+(?:okasari|oksari|oka sari)\\s+(.+?)\\s+gurth?u\\s*" + CHEY + "$|^(?:prathi|prati)\\s+(\\d{1,2})\\s+(gantala|gantalu|nimishala|nimishalu)\\s?(?:ki|ku)\\s+(.+?)\\s+gurth?u\\s*" + CHEY + "$", "remind me every $1$4 $2$5 to $3$6"},
            {"^(?!(?:ikk?ad[ai]|yahan?|yaha|idhar)\\s)([a-z ]+?)\\s+(?:nundi|nunchi|se)\\s+([a-z ]+?)\\s+(?:ki\\s+|tak\\s+)?(?:entha\\s+dooram|kitni\\s+door(?:\\s+hai)?|kitna\\s+door(?:\\s+hai)?|dooram\\s+entha)$", "how far is $2 from $1"},
            {"^(?:mandula|mandhula|medical)\\s+(?:shop|shapu|store)\\s+(?:ekkada|ekkada undi|kahan hai|chupinchu)$", "nearest medical shop"},
            {"^(?:daggarlo\\s+)?(petrol bunk|petrol pump|hospital|atm|bus stop|pharmacy|police station|supermarket|railway station|metro station|bus stand)\\s+(?:ekkada|ekkada undi|kahan hai|kidhar hai)$", "nearest $1"},
            {"^(?:oka\\s+|edaina\\s+|edo oka\\s+|koi\\s+|ek\\s+)?(?:manchi|mast|acch?a|accha sa|badhiya)\\s+(?:paata|pata|song|gaana)\\s+(?:pettu|pettandi|veyyi|vey|play " + DO + "|lagao|bajao|chalao|sunao)$", "play music"},
    };
    private static final String[][] SAID = {
            {"^" + TO + "(?:call|phone)\\s+" + DO + "\\s+(?:ippude|ippudu|abhi|urgent|urgent ga|jaldi|tondaraga|fast)$", "call $1"},
            {"^(?:pampu|bhejo|pettu)\\s+(.+?)\\s+([a-z]+)\\s?(?:ki|ku|ko)$", "send $1 to $2"},
            {"^" + GURTHU + "\\s+(.+?(?:ali|hai|na))\\s+(\\d{1,2}(?:[: ]\\d{2})?)\\s+(?:ki|ku|baje|gantalaku)$|^remind me\\s+(\\d{1,2}(?:[: ]\\d{2})?)\\s+(?:ki|ku|baje|gantalaku)\\s+(.+)$", "remind me at $2$3 to $1$4"},
            {"^(?:" + GURTHU + "|remind me)\\s+(?:repu|kal)\\s+(?:(?:udayam|subah)\\s+)?(.+)$", "remind me tomorrow to $1"},
            {"^alarm\\s+set\\s+" + DO + "\\s+(?:for|at)\\s+(.+)$", "set an alarm for $1"},
            {"^(increase|decrease)\\s+" + DO + "\\s+(volume|brightness|sound)$|^(volume|brightness|sound)\\s+(increase|decrease)\\s+" + DO + "$", "$1$4 the $2$3"},
            {"^(lock|restart)\\s+" + DO + "\\s+phone$", "$1 the phone"},
            {"^(?:ee\\s+)?nela\\s+(?:kharchu|karchu)\\s+(?:entha|enta)$", "how much did i spend this month"},
            {"^stop\\s+(?:the\\s+)?alarm(?:\\s+ra)?$", "stop the alarm"},
            {"^(?:vodhu|vodu|vaddule|aapu ra|bas karo ab|bas kar|chalu inka|chaalu inka)$", "never mind"},
            {"^(happy (?:birthday|new year)|good (?:morning|night))\\s+(?:cheppu\\s+|pampu\\s+|bolo\\s+)?" + TO.replace("\\s+", "\\s*") + "(?:pampu|cheppu|bolo|bhejo)?$", "send $1 to $2"},
            {"^reminder\\s+(?:set\\s+" + DO + "\\s+)?(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm))\\s+(.+)$", "remind me at $1 to $2"},
            {"^selfie\\s+(?:teesko|tisko|theesko|khicho|kheecho)$", "take a selfie"}, {"^photo\\s+(?:kheecho|khicho|teesko|tisko)$", "take a photo"},
            {"^" + TO + "(.+?)\\s+(?:cheppesey|cheppeseyi|cheppesai|bol|bol de|bata de)$", "send $2 to $1"},
            {"^([a-z]+)\\s+(?:kosam|ke liye)\\s+(?:oka\\s+|ek\\s+)?(?:message|msg)\\s+(?:" + SEND + "|chhod do|chod do)\\s+(?:ki\\s+)?(.+)$", "send $2 to $1"},
            {"^([a-z]+)\\s+(?:se|ko)\\s+(?:pooch|poocho|puch|puchna|poochna)\\s+(.+)$", "send $2 to $1"},
            {"^ask\\s+([a-z]+)\\s+whether\\s+(.+)$", "ask $1 if $2"},
            {"^" + TO + "(.+?)\\s+ani\\s+(?:pettu|pettandi|pettey)$", "send $2 to $1"},
            {"^" + TO + "location\\s+(?:pettu|pampu|bhejo|share " + DO + ")$", "send my location to $1"},
            {"^([a-z]+)\\s+(?:ko|ki|ku)\\s+(?:contact|number)\\s+(?:bhejo|pampu)\\s+([a-z]+)\\s+(?:ka|di)$", "send $2's number to $1"},
            {"^(?:reminder|remind)\\s+(?:" + DO + "\\s+|pettu\\s+|set " + DO + "\\s+)?(\\d{1,2}(?:[: ]\\d{2})?)\\s+(?:ki|ku|baje)\\s+(.+?)(?:\\s+(?:ka|ki|ke liye|kosam))?$", "remind me at $1 to $2"},
            {"^(?:reminder|remind)\\s+(?:" + DO + "\\s+|pettu\\s+|set " + DO + "\\s+)?(?:repu|kal)\\s+(\\d{1,2}(?:[: ]\\d{2})?)\\s+(?:ki|ku|baje)\\s+(.+?)(?:\\s+(?:ka|ki|ke liye|kosam))?$", "remind me tomorrow at $1 to $2"},
            {"^torch\\s+(?:jala|jalana|on)$", "turn on the torch"},
            {"^(?:konchem\\s+|thoda\\s+)?(?:sound|volume|awaaz)\\s+(?:taggichu|taginchu|tagichu|thaggichu|thaginchu)$", "volume down"},
            {"^(\\d+)\\s+(?:lo|mein|ka)\\s+(\\d+)\\s+(?:percent|shatam|pratishat)\\s+(?:entha|enta|kitna)(?:\\s+(?:avutundi|undi|hota hai|hai))?$", "$2 percent of $1"},
            {"^(?:calculator\\s+(?:lo|mein)\\s+)?(\\d+)\\s+(?:into|intu|in to|guna)\\s+(\\d+)(?:\\s+(?:entha|enta|kitna|kitna hai))?$", "$1 times $2"},
            {"^maps?\\s+(?:lo|mein|pe)\\s+(.+?)\\s+(?:chupinchu|dikhao|vethuku|dhundo)$", "show $1 on the map"},
            {"^(netflix|hotstar|prime video|spotify|youtube|jiocinema|zee5|aha)\\s+(?:pettu|lagao|chalao)$", "open $1"},
            {"^" + TO + "(?:malli malli|malli|oka ?sari|okasari|ek baar)\\s+(?:call|phone)\\s+" + DO + "$", "call $1"},
            {"^" + TO + "(?:english|telugu|hindi)\\s+(?:lo|mein)\\s+(good (?:morning|night|evening)|hi|hello)\\s+(?:cheppu|bolo|pampu|bhejo)$", "send $2 to $1"},
            {"^(?:unread|chadavani)\\s+(?:messages|msgs)\\s+(?:chupinchu|dikhao|chaduvu|padho)$", "show unread messages"},
            {"^(?:saari|sab|anni|motham)\\s+notifications?\\s+(?:hata do|hatao|teesey|teeseyyi|clear " + DO + "|delete " + DO + ")$", "clear all notifications"},
            {"^(?:prathi roju|prati roju|roju|roz|har roz|daily)\\s+(?:udayam\\s+|subah\\s+)?(\\d{1,2}(?:[: ]\\d{2})?)\\s+(?:ki|ku|baje|gantalaku)\\s+(?:ka\\s+)?alarm$", "set an alarm for $1 am every day"},
            {"^(?:naku\\s+|mujhe\\s+)?(\\d{1,2})\\s+(?:gantala|ghante)\\s+(?:nidra kavali|nidra|ki neend chahiye)\\s+(?:alarm\\s+(?:pettu|lagao|laga do))?$", "wake me up in $1 hours"},
            {"^(?:lechanu|lechesanu|lechipoyanu|uth gaya|uth gayi|jaag gaya)\\s+alarm\\s+(?:aapu|aapey|band " + KARO + "|off " + DO + ")$", "stop the alarm"},
            {"^timer\\s+(\\d{1,3})\\s+(?:nimishalu|minutes?|minute)\\s+(?:for\\s+)?[a-z]+(?:\\s+(?:kosam|ke liye|ki))?$", "timer $1 minutes"},
            {"^half\\s+(?:an\\s+)?hour\\s+timer$", "timer for 30 minutes"},
            {"^([a-z]+)\\s+(?:ki|ku|pe|par)\\s+(?:entha|enta|kitna)\\s+(?:kharchu|kharcha|kharch)\\s+(?:ayyindi|ayindi|chesanu|hua|kiya)\\s+(?:ee nela|is maheene|is mahine)$", "how much did i spend on $1 this month"},
            {"^(?:kharchu|kharcha|kharche|expenses?)\\s+(?:list\\s+)?(?:chupinchu|dikhao|cheppu|batao)$", "show my expenses"},
            {"^last\\s+(?:kharchu|kharcha|expense)\\s+(?:teesey|teeseyyi|hata do|hatao|(?:delete|cancel)\\s+" + DO + ")$", "delete my last expense"},
            {"^([a-z]+)\\s+(\\d+)\\s+(?:ki\\s+|ka\\s+|ke\\s+|ko\\s+)?(?:kharidi|kharida|konnanu|konna|kattanu|katta|kharide)$", "i spent $2 on $1"},
            {"^([a-z]+)\\s+(?:naa daggara\\s+)?(\\d+)\\s+(?:appu|udhaar)\\s+(?:teesukunnadu|teesukundi|teesukunnaru|liya|liye)$", "$1 borrowed $2 from me"},
            {"^([a-z]+)\\s+(?:ko|ki|ku)\\s+(\\d+)\\s+(?:wapas|vapas|tirigi)\\s+(?:kiya|kiye|diya|diye|ichanu|ichesanu)$", "i returned $2 to $1"},
            {"^(?:kis kis|kisi|kiska|kis)\\s+(?:ka\\s+)?udhaar\\s+baki\\s+hai$", "who owes me"},
            {"^(?:phone\\s+)?(?:vibrate|silent)\\s+(?:lo undi|mode)\\s+(?:theesi\\s+|teesi\\s+)?ring\\s+(?:lo\\s+)?pettu$", "phone normal mode"},
            {"^storage\\s+(?:full\\s+)?(?:ayyindi\\s+|ho gaya\\s+)?(?:clean|clear)\\s+" + DO + "$", "free up storage"},
            {"^screen\\s+(?:lock\\s+)?time\\s+(?:penchu|badhao|badha do)$", "increase screen timeout"},
            {"^screen\\s+on\\s+(?:lo\\s+)?(?:undani|unchu|rakho|rehne do)$", "keep the screen on"},
            {"^location\\s+share\\s+" + DO + "\\s+([a-z]+)\\s+(?:ki|ku|ko)(?:\\s.*)?$", "share my location with $1"},
            {"^downloads?\\s+(?:chupinchu|dikhao|teruvu|kholo)$", "open downloads"},
            {"^voice\\s+(?:recorder|recording)\\s+(?:on|start)\\s+" + DO + "$|^(?:awaaz|voice)\\s+record\\s+" + DO + "$", "start voice recording"},
            {"^alarm\\s+(?:sound|tone)\\s+(?:marchu|badlo|change " + DO + ")$", "change alarm sound"},
            {"^(?:put|drop|send)\\s+(?:a\\s+|one\\s+)?(?:message|msg)\\s+to\\s+([a-z]+)\\s+(.+)$|^revert\\s+to\\s+([a-z]+)\\s+(?:saying|that|with)\\s+(.+)$", "send $2$4 to $1$3"},
            {"^get\\s+me\\s+([a-z]+)\\s+on\\s+(?:the\\s+)?(?:phone|call|line)$", "call $1"},
            {"^wake\\s+me(?:\\s+up)?\\s+by\\s+(.+)$", "wake me up at $1"},
            {"^wake\\s+me(?:\\s+up)?\\s+(?:in the\\s+)?(?:early\\s+)?morning\\s+(?:at\\s+)?(\\d{1,2}(?:[: ]\\d{2})?)$", "wake me up at $1 am"},
            {"^on\\s+(?:the\\s+)?lights?$", "turn on the torch"},
            {"^make\\s+(?:the\\s+)?(?:volume|sound)\\s+(?:more|high|higher|big|loud)$", "volume up"},
            {"^put\\s+(?:some|any)\\s+(?:music|songs?)$", "play music"},
            {"^(?:today|todays|today's)\\s+(?:what|which)\\s+(?:date|day)(?:\\s+is it)?$", "what is the date today"},
            {"^any\\s+(?:missed\\s+)?calls?\\s+(?:came|come|there)$", "any missed calls"},
            {"^([a-z]+(?:\\s[a-z]+)?)\\s+(?:daggarlo|daggaralo|daggara lo|paas mein|near by|nearby)(?:\\s+(?:chupinchu|dikhao))?$|^([a-z]+(?:\\s[a-z]+)?)\\s+(?:dhundo|vethuku|vetuku)\\s+(?:paas mein|daggaralo|daggarlo)$|^([a-z]+)\\s+(?:ekkada\\s+(?:dorukutundi|dorukuthundi|dorukuthadi)|kahan\\s+(?:milega|milegi|milta hai))$", "find $1$2$3 near me"},
            {"^(?!intiki|ghar)([a-z]+(?:\\s[a-z]+)?)\\s+(?:le chalo|le chaliye)$|^([a-z]+(?:\\s[a-z]+)?)\\s?(?:ki|ku)\\s+(?:ela vellali|ela vellaali|teesukellu|teesuku vellu)$", "directions to $1$2"},
            {"^(?:naa|mera|meri)\\s+location\\s+(?:enti|ekkada|cheppu|kya hai|batao)$", "where am i"},
            {"^(?:paata|paatalu|gaana|gaane|songs?)\\s+(?:pettu|lagao|bajao)\\s+(telugu|hindi|english|tamil)(?:\\s+(?:lo|mein))?$", "play $1 songs"},
            {"^(.+?)\\s+(?:pettu|lagao|bajao|play " + DO + ")\\s+youtube\\s+(?:lo|pe|par|mein)$", "play $1 on youtube"},
            {"^" + TO + "whatsapp\\s+call(?:\\s+" + DO + ")?$", "whatsapp call $1"},
            {"^(?:naa|mera)\\s+phone\\s?(?:ki|ko)?\\s+ring\\s+(?:ivvu|" + DO + ")$", "find my phone"},
            {"^(?:cancel\\s+" + DO + "\\s+anni|sab\\s+cancel\\s+" + DO + "|vaddu le|vaddule|parledu vaddu)$", "never mind"},
            {"^reminders?\\s+(?:motham|anni|saare|sab)\\s+(?:delete|cancel|clear)\\s+" + DO + "$", "delete all my reminders"},
            {"^alarms?\\s+(?:motham|anni|saare|sab)\\s+(?:teesey|teeseyyi|hata do|(?:delete|cancel|off)\\s+" + DO + ")$", "cancel all my alarms"},
            {"^(\\d+)\\s+(?:rupees|rupayalu|rupaye)\\s+" + TO + SEND + "$", "send $1 rupees to $2"},
            {"^" + TO + "(?:call|phone)\\s+" + DO + "\\s+yaad\\s+(?:dilana|dila do|dilao|dila dena)\\s+(?:shaam|sham)(?:\\s+ko)?$", "remind me at 6 pm to call $1"},
            {"^" + TO + "(?:repu|kal)\\s+(?:call|phone)\\s+(?:cheyyalani|cheyyali|cheyali|karna hai|karna)\\s+(?:ani\\s+)?" + GURTHU + "$", "remind me tomorrow to call $1"},
            {"^" + TO + "(?:repu|kal)\\s+(?:udayam|subah)\\s+(?:message|msg)\\s+" + SEND + "$", "send a message to $1 tomorrow at 8 am"},
            {"^(?:phone|mobile)\\s+(?:full\\s+)?charge\\s+(?:ho jaye|ho jaaye|ayyaka|aithe|ayithe)\\s+(?:to\\s+|toh\\s+)?(?:batana|bata dena|cheppu)$", "tell me when the phone is fully charged"},
            {"^(?:ee|aa|yeh|ye)\\s+(?:song|paata|pata|gaana)\\s+(?:evaridi|enti|peru enti|kiska hai)$|^(?:song|paata|pata)\\s+(?:peru|name)\\s+(?:enti|emiti|kya hai)$", "which song is this"},
            {"^(?:idi|ee paata|ee song)\\s+(?:malli|inkosari)\\s+(?:pettu|play " + DO + ")$", "play this again"},
            {"^(?:sound|volume|awaaz)\\s+(?:asalu\\s+)?(?:vaddu|oddu|nahi chahiye)$", "mute the volume"},
            {"^(?:awaaz|sound)\\s+(?:nahi|nahin)\\s+(?:aa rahi|aa raha|sunai de rahi)(?:\\s+hai)?$", "volume up"},
            {"^screen\\s+(?:meeda|pe|par)\\s+(?:em|emi|kya)\\s+(?:undi|hai|likha hai)(?:\\s+(?:chaduvu|cheppu|padho|batao))?$", "what's on the screen"},
            {"^(?:yeh|ye|idi|isko|ise)\\s+([a-z]+)\\s+(?:ko|ki|ku)\\s+forward\\s+" + DO + "$", "forward this to $1"},
            {"^(?:(?:naa|mera|my)\\s+)?(?:bank\\s+)?balance\\s+(?:kitna hai|entha undi|entha|chupinchu|cheppu|dikhao|check " + DO + ")$", "bank balance"},
            {"^(?:nedu|ee roju|ivala|aaj)\\s+(?:nenu\\s+)?(?:entha|enta|kitna)\\s+(?:nadicha|nadichanu|chala|chala main)$", "how many steps today"},
            {"^(?:ee roju\\s+|ivala\\s+|aaj\\s+)?(?:phone\\s+entha\\s+(?:sepu|time)\\s+(?:vaadanu|vaadaanu|chusanu)|screen time\\s+(?:kitna hua|kitna hai|entha|entha undi))$", "screen time today"},
            {"^" + TO + "(\\d+)\\s+(?:phonepe|gpay|google pay|paytm|upi)\\s+" + DO + "$", "send $2 to $1 on phonepe"},
            {"^(?:paytm|phonepe|gpay)\\s+(?:se|lo|tho)\\s+bill\\s+(?:bharo|kattu|pay " + DO + ")$|^(?:electricity|current|bijli|water|gas|phone)\\s+bill\\s+(?:kattu|bharo|bhar do|pay " + DO + ")$", "pay the bill"},
            {"^" + TO + "(?:pettina|pampina|pampalsina|pettalsina)\\s+(?:message|msg)\\s+cancel\\s+" + DO + "$|^" + TO + "jo\\s+(?:message|msg)\\s+(?:bhejna tha|bhejna hai|likha tha)\\s+(?:woh\\s+|wo\\s+)?(?:cancel|delete)\\s+" + DO + "$", "cancel the message to $1$2"},
            {"^(?:sound|volume|awaaz|awaz)\\s+(?:baga|chala|bahut|full|motham|poora)\\s+(?:penchu|penchandi|badhao|badha do|pettu|" + DO + ")$", "volume max"},
            {"^silent\\s+(?:mode\\s+)?(?:nunchi\\s+)?(?:teesey|teeseyyi|teeseyi|hatao|hata do|vaddu|se hatao)$", "phone normal mode"},
            {"^([a-z]+)\\s?(?:ki|ku|ka|di)\\s+(?:miss|missed)\\s+call\\s+(?:ichh?a|ichh?indi|ichh?ada|ichh?inda|undi|unda|vachh?inda|vachh?indi|aaya|aaya kya|aayi kya|hai|hai kya|tha|tha kya)$", "any missed call from $1"},
            {"^(?:malli|phir se|phir)\\s+(?:call|phone)\\s+" + DO + "\\s+([a-z]+)\\s?(?:ki|ku|ko)$", "call $1 again"},
            {"^(?:vaddu\\s+)?(?:call|phone)\\s+(?:ettaku|ethaku|etthaku|lift cheyyaku|mat uthao)$", "don't answer"},
            {"^(\\d+)\\s+(?:rupayalu|rupees|rupaye)?\\s*([a-z]+)\\s+(?:ki|ku|ko|pe|ke liye)\\s+(?:kharchu|kharcha|kharch)\\s+(?:ayyindi|ayindi|chesanu|hua|kiya|kiye|ho gaya)$", "i spent $1 on $2"},
            {"^([a-z]+)\\s+(?:naaku|naku)\\s+(?:entha|enta)\\s+(?:ivvali|baki|appu)$|^([a-z]+)\\s+se\\s+(?:mujhe\\s+)?kitna\\s+(?:lena|milna)\\s+hai$", "how much does $1$2 owe me"},
            {"^(?:nenu\\s+)?([a-z]+)\\s?(?:ki|ku)\\s+(?:entha|enta)\\s+(?:ivvali|baki)$|^(?:mujhe\\s+)?([a-z]+)\\s+ko\\s+kitna\\s+dena\\s+hai$", "how much do i owe $1$2"},
            {"^([a-z]+)\\s?(?:ni|ko)?\\s+(?:shopping\\s+)?list\\s+(?:nunchi|nundi|lonchi|lo nunchi|se|mein se)\\s+(?:teesey|teeseyyi|teeseyi|hata do|hatao|nikaal do|nikal do|remove " + DO + "|delete " + DO + ")$", "remove $1 from my shopping list"},
            {"^(.+?)\\s+(?:ka|ki)?\\s*(?:har ghante|har ghanta|prathi ganta(?:\\s?ki)?|prati ganta(?:\\s?ki)?)\\s+" + GURTHU + "$|^(?:har ghante|prathi ganta(?:\\s?ki)?|prati ganta(?:\\s?ki)?)\\s+(.+?)\\s+(?:" + GURTHU + "|cheppu)$", "remind me every hour to $1$2"},
            {"^(?:gurtu|gurthu)\\s+(?:chesina|pettina)\\s*(?:vatini|vaatini|vati|anni|vi)?\\s+(?:chupinchu|cheppu|chaduvu)$", "show my reminders"},
            {"^(?:aa|ee|woh|wo|yeh|ye)\\s+reminder\\s?(?:ni|ko)?\\s+(?:teesey|teeseyyi|teeseyi|teesesey|vaddu|oddu|hata do|hatao|band " + KARO + "|cancel " + DO + "|delete " + DO + "|off " + DO + ")$", "cancel that reminder"},
            {"^([a-z]+)(?:\\s+(?:ka|di))?\\s+number\\s+save\\s+" + DO + "\\s+(\\+?[\\d ]{10,14})$", "save $1's number $2"},
            {"^(ok|okay|sare|haan|avunu|yes|no|nahi|vaddu)\\s+(?:ani\\s+)?reply\\s+(?:ivvu|chey|cheyyi|pettu|karo|kar do|de do)$", "reply $1"},
            {"^(ok|okay|sare|haan|avunu|yes|no|nahi|vaddu|vastunna)\\s+(?:ani\\s+)?cheppu\\s+([a-z]+)\\s?(?:ki|ku|ko)$", "send $1 to $2"},
            {"^usko\\s+(.+?)\\s+(?:bol do|bolo|bata do)$|^(?:vaadiki|vadiki|aameki|ameki|athaniki)\\s+(.+?)\\s+(?:ani\\s+)?cheppu$", "reply $1$2"},
            {"^(?:nannu\\s+|mujhe\\s+)?(\\d{1,3})\\s+(?:nimishalaku|nimishalalo|nimishala tarvata|minute baad|minutes baad|minute mein)\\s+(?:okasari\\s+)?(?:lepu|utha do|utha dena|jaga dena|jaga do)$", "wake me up in $1 minutes"},
            {"^(?:camera|kemera)\\s+(?:teyyi|teeyi|teruvu|veyyi)$", "open camera"},
            {"^((?:(?:udayam|subah|sayantram|shaam|ratri|raat)\\s+)?\\d{1,2}(?:[: ]\\d{2})?)\\s+(?:ki|ku|baje|gantalaku)\\s+(?:ka\\s+)?alarm$", "$1 ki alarm pettu"},
            {"^(\\d{1,2})\\s+gantala\\s+(\\d{2})\\s+(?:nimishalaku|nimishalaki|nimishala ki)\\s+(?:ki\\s+)?alarm(?:\\s+(?:pettu|pettandi))?$", "set an alarm for $1:$2"},
            {"^(?:ellundi|yellundi|parso)\\s+(.+?)\\s+" + GURTHU.replace("chey|", "pettu|chey|") + "$", "remind me in 2 days to $1"},
            {"^([a-z]+)\\s?(?:ki|ku)?\\s+(?:message|msg)\\s+(?:chesada|chesinda|chesara|pettada|pettinda|pampada|pampinda)$", "did $1 message"},
            {"^(\\d+)\\s+(dollars?|pounds?|euros?|dirhams?)\\s+(?:rupees|rupayalu|rupaye)\\s+(?:lo|mein)\\s+(?:entha|enta|kitna|kitne)(?:\\s+(?:hai|hain|hota hai|hote hain))?$", "how much is $1 $2 in rupees"},
            {"^(gold|silver|petrol|diesel|bangaram)\\s+(?:rate|price|dhara)\\s+(?:entha|enta|kitna hai|kya hai)(?:\\s+(?:ivala|ee roju|aaj|today))?$", "$1 rate today"},
            {"^(?:nannu|mujhe)\\s+(?:navvinchu|navvinchandi|hasao|hasa do)$", "tell me a joke"},
            {"^(?:nenu\\s+|maine\\s+)?(?:(?:bike|car|gaadi|gadi|bandi)\\s+)?(?:ekkada|kahan|kaha)\\s+(?:park|pettanu|petta)(?:\\s+(?:chesanu|chesa|kiya|ki|kari))?(?:\\s+(?:tha|thi|hai))?$", "where did i park"},
            {"^([a-z]+)\\s?(?:ki|ku)\\s+(?:daari|dari|dhaari|route)(?:\\s+(?:cheppu|chupinchu|pettu))?$", "directions to $1"},
            {"^(?:chrome|browser)\\s+(?:lo|mein)\\s+youtube\\s+(?:open\\s+" + DO + "|kholo|teruvu)$", "open youtube"},
            {"^repu\\s+(?:naku\\s+)?(?:em|emi|enti|yem)\\s+(?:undi|unnayi|plan|program)$|^kal\\s+(?:mera\\s+|mere\\s+)?(?:kya\\s+)?(?:plan|program|schedule|meetings?)\\s*(?:kya\\s+)?(?:hai|hain)$", "what's on my calendar tomorrow"},
            {"^(petrol|diesel)\\s+(?:kottinchanu|kottincha|posincha|dal[wv]aya|bharwaya|dalwa liya)\\s+(\\d+)(?:\\s+(?:ka|ki|rupees|rupayalu|rupaye))?$", "i spent $2 on $1"},
            {"^(?:is|iss)\\s+mah(?:i|ee)ne\\s+(?:mein\\s+)?kitna\\s+(?:kharcha|kharch)\\s+(?:hua|kiya|ho gaya)(?:\\s+hai)?$", "how much did i spend this month"},
            {"^" + TO + "(?:call|phone)\\s+(?:chesi|karke|kar ke)\\s+(?:speaker|speekar)\\s+(?:lo|pe|par|on)\\s+(?:pettu|dalo|daalo|daal do|karo|" + CHEY + ")$", "call $1 on speaker"},
            {"^(?:off|close)\\s+(?:the\\s+)?lights?$", "turn off the torch"},
            {"^(?:increase|raise)\\s+(?:the\\s+)?(?:sound|volume)\\s+(?:a\\s+)?(?:little|bit|little bit)$", "volume up"},
            {"^(?:decrease|reduce|lower)\\s+(?:the\\s+)?(?:sound|volume)\\s+(?:a\\s+)?(?:little|bit|little bit)$", "volume down"},
            {"^next\\s+(?:song|track)\\s+(?:put|play)$", "next song"},
            {"^wake\\s+me(?:\\s+up)?\\s+at\\s+(.+?)\\s+only$", "wake me up at $1"},
            {"^" + TO + "(?:call|phone)\\s+(?:karna|karo|chey|cheyyi)\\s+(?:i mean|matlab|ante|sorry|no no|no)\\s+([a-z]+)$", "call $2"},
            {"^(?:naku\\s+|naaku\\s+)?(?:oka\\s+)?alarm\\s+(?:kavali|pettali)\\s+(.+?)\\s+(?:ki|ku)$", "$1 ki alarm pettu"},
            {"^(\\d{1,3})\\s+min(?:ute)?s?\\s+(?:lo|baad|ke baad|mein|me|tarvata|taruvata)\\s+(.+?)\\s+(cheyyali|cheyali|karni hai|karna hai|aapali|teeyali|vellali|jaana hai)$", "remind me in $1 minutes to $2 $3"},
            {"^" + TO + "(?:call|phone)\\s+" + DO + "\\s+speaker\\s+(?:lo|pe|par)(?:\\s+(?:pettu|karo|daalo))?$", "call $1 on speaker"},
            {"^(?:oka\\s+)?(?:ganta|gantalo|ganta lo)\\s+(?:tarvata\\s+|taruvata\\s+)?gurth?u\\s*(?:chey|cheyyi)$|^(?:ek\\s+)?ghante\\s+(?:baad|ke baad|mein)\\s+yaad\\s+(?:dilana|dila dena|dilao)$", "remind me in 1 hour"},
            {"^(?:next week\\s+)?(?:next\\s+)?((?:mon|tues|wednes|thurs|fri|satur|sun)day)\\s+remind me to\\s+(.+)$", "remind me next $1 to $2"},
            {"^(?:at\\s+)?midnight\\s+(send|message|wish)\\s+(.+)$", "$1 $2 at midnight"},
            {"^alarm\\s+(\\d{1,2}(?:[: ]\\d{2})?)\\s+(?:ki|ku|baje|ka)\\s+(?:kaadu|kadu|nahi|nahin)\\s+(\\d{1,2}(?:[: ]\\d{2})?)\\s+(?:ki|ku|baje|ka)\\s+(?:pettu|lagao|laga do|set " + DO + "|" + KARO + ")$", "alarm $2 ki pettu"},
            {"^timer\\s+\\d{1,3}(?:\\s+minutes?)?\\s+(?:kaadu|kadu|nahi|nahin|not)\\s+(\\d{1,3})\\s+minutes?(?:\\s+(?:pettu|lagao|laga do|set " + DO + "))?$", "timer $1 minutes"},
            {"^(?:light|flash ?light|flash)\\s+(?:aapu|aapey|aapeyi|arpu|aarpey|teesey)$", "turn off the torch"},
            {"^([a-z]+)\\s+number\\s+(?:ki\\s+|ko\\s+)?dial\\s+" + DO + "$", "call $1"},
            {"^(.+?)\\s+(?:ki\\s+)?(?:vellinappudu|vellaka|cherinappudu|cheraka|cheragane)\\s+(.+)$", "when i reach $1 $2"},
            {"^(ghar|office|college|school|gym)\\s+(?:pahunchte hi|pahunchne par|pahunch kar|jaate hi|aate hi)\\s+(.+)$", "when i reach $1 $2"},
            {"^(?:prathi roju|roju|roz|har roz|daily)\\s+(?:(?:udayam|subah)\\s+)(\\d{1,2}(?::\\d{2})?)\\s+(?:ki|ku|baje|gantalaku)\\s+(.+)$", "every day at $1 am $2"},
            {"^(?:prathi roju|roju|roz|har roz|daily)\\s+(?:(?:ratri|raat|raat ko|sayantram|shaam)\\s+)(\\d{1,2}(?::\\d{2})?)\\s+(?:ki|ku|baje|gantalaku)\\s+(.+)$", "every day at $1 pm $2"},
            {"^har\\s+(\\d{1,2})\\s+(ghante|minute)\\s+(?:mein|me|baad)?\\s*yaad\\s+(?:dilana|dilao|dila do)\\s+(.+?)(?:\\s+hai)?$", "har $1 $2 mein $3 yaad dilana"},
            {"^(?:monday to friday|mon to fri|somvar se shukravar|weekdays?)\\s+(\\d{1,2})[: ](\\d{2})\\s+(?:ki\\s+|baje\\s+|ka\\s+)?alarm(?:\\s+(?:pettu|pettandi|lagao|laga do|set " + DO + "))?$", "set an alarm for $1:$2 every weekday"},
            {"^(?:monday to friday|mon to fri|somvar se shukravar|weekdays?)\\s+(\\d{1,2})\\s+(?:ki\\s+|baje\\s+|ka\\s+)?alarm(?:\\s+(?:pettu|pettandi|lagao|laga do|set " + DO + "))?$", "set an alarm for $1 am every weekday"},
            {"^alarm\\s+snooze\\s+" + DO + "\\s+(\\d{1,2})\\s+minutes?$|^snooze\\s+(?:alarm\\s+)?(\\d{1,2})\\s+minutes?$", "snooze the alarm for $1$2 minutes"},
            {"^bas\\s+(\\d{1,2})\\s+minutes?\\s+aur$", "snooze the alarm for $1 minutes"},
            {"^([a-z]+)\\s+alarm\\s+(\\d{1,2})[: ](\\d{2})\\s+(?:ki|ku|baje)(?:\\s+(?:pettu|pettandi|lagao|laga do|set " + DO + "))?$|^[a-z]+\\s+(?:ke liye|kosam)\\s+(\\d{1,2})[: ](\\d{2})\\s+(?:ka|ki|baje|baje ka)\\s+alarm(?:\\s+(?:pettu|pettandi|lagao|laga do|set " + DO + "))?$", "set an alarm for $2$4:$3$5"},
            {"^(?:do|2|rendu)\\s+(?:ghante|gantala|gantalu|hours)\\s+(?:baad|ke baad|tarvata|taruvata)\\s+(?:uthana|utha dena|jagana|jaga dena|lepu)$", "wake me up in 2 hours"},
            {"^(\\d{1,2})\\s+minutes?\\s+(\\d{1,2})\\s+seconds?\\s+(?:ka\\s+|ki\\s+)?timer(?:\\s+(?:pettu|pettandi|lagao|laga do|set " + DO + "))?$", "set a timer for $1 minutes $2 seconds"},
            {"^countdown\\s+(\\d{1,2})\\s+(?:nunchi|nundi|se)$", "count down from $1"},
            {"^full\\s+volume\\s+(?:lo\\s+|pe\\s+)?(?:(?:pettu|pettandi|lagao|laga do|set " + DO + ")|karo|kar do|chey)$|^volume\\s+full\\s+(?:lo\\s+)?pettu$", "max volume"},
            {"^(?:brightness\\s+auto|auto\\s+brightness)\\s+(?:(?:on\\s+)?" + DO + "|lo pettu|chalu " + KARO + ")$", "auto brightness on"},
            {"^(?:brightness\\s+auto|auto\\s+brightness)\\s+(?:off\\s+" + DO + "|band " + KARO + "|teesey|hatao)$", "turn off auto brightness"},
            {"^(?:eye comfort|night light|blue light)(?:\\s+(?:mode|filter))?\\s+(?:lagao|laga do|on " + DO + "|pettu|chalu " + KARO + ")$", "turn on eye comfort"},
            {"^(jio [a-z]+|airtel [a-z]+|[a-z]+ wifi)\\s+(?:ki|ku|se|ko)\\s+connect\\s+" + DO + "$", "connect to wifi $1"},
            {"^(?:cast\\s+" + DO + "\\s+tv\\s*(?:ki|ku|pe)|screen\\s+tv\\s+(?:pe|par|lo|ki)\\s+(?:dikhao|chupinchu|pettu|cast " + DO + "))$", "cast my screen"},
            {"^screen ?shot\\s+(?:teey|teeyi|tiyyi|teeyyi|teesko|theey|khicho|kheecho)$", "take a screenshot"},
            {"^screen\\s+record(?:ing)?\\s+(?:aapu|aapey|aapeyi|rok do|roko|band " + KARO + "|stop " + DO + ")$", "stop screen recording"},
            {"^(?:anni\\s+|sab\\s+|naa\\s+)?apps?\\s+update\\s+" + DO + "$", "update my apps"},
            {"^([a-z]+)\\s+(?:app\\s+)?(?:install|download)\\s+" + DO + "$", "install $1"},
            {"^" + TO + "(?:birthday|bday)\\s+wish(?:es)?\\s+(?:" + DO + "|cheppu|bolo)$", "send happy birthday to $1"},
            {"^" + TO + "(?:message|msg)\\s+schedule\\s+" + DO + "\\s+(?:repu|kal)\\s+(\\d{1,2}(?::\\d{2})?)\\s+(?:ki|ku|baje|gantalaku)\\s+(.+)$", "repu $2 ki $1 ki $3 pampu"},
            {"^(?:sms|text|normal message|normal msg)\\s+(?:" + SEND + "|" + DO + ")\\s+" + TO + "(.+?)(?:\\s+ani)?$", "sms $1 saying $2"},
            {"^(?:mail|email)\\s+(?:" + SEND + "|" + DO + ")\\s+" + TO + "(.+?)(?:\\s+ani)?$", "email $1 saying $2"},
            {"^" + TO + "(?:normal|direct|simple|sadharana)\\s+(?:call|phone)\\s+" + DO + "$", "call $1"},
            {"^" + TO + "sim\\s?(1|2)\\s+(?:nundi|nunchi|se|lo)\\s+(?:call|phone)\\s+" + DO + "$", "call $1 from sim $2"},
            {"^" + TO + "(?:okka|oka|ek)\\s+(?:ring|call|missed call)\\s+(?:ivvu|do|de do)$", "call $1"},
            {"^(telegram|instagram|insta|signal|messenger|facebook|snapchat)\\s+(?:lo|pe|par|mein|me)\\s+([a-z]+)\\s?(?:ki|ko|ku)\\s+(.+?)\\s+(?:ani\\s+)?" + SEND + "$", "message $2 on $1 saying $3"},
            {"^(?:oka\\s+|ek\\s+)?coin\\s+(?:eyyi|veyyi|vey|toss|flip|toss " + DO + "|flip " + DO + "|uchhalo|egareyyi)$", "flip a coin"},
            {"^(?:oka\\s+|ek\\s+)?dice\\s+(?:roll\\s+" + DO + "|veyyi|vey|eyyi|phenko|pheko)$", "roll a dice"},
            {"^(ola|uber|rapido)\\s+(?:lo|mein|pe|se)\\s+(?:cab|auto|bike|taxi)\\s+book\\s+" + DO + "\\s+([a-z ]+?)\\s*(?:ki|ku|ke liye|tak|kosam)$", "book $1 to $2"},
            {"^(hotels?|restaurants?|atm|hospital|petrol bunk|petrol pump|medical shop)\\s+(?:daggara lo|daggarlo|dagarlo|paas mein|nazdeek)\\s+(?:chupinchu|cheppu|dikhao|batao|unda|hai kya)$", "nearest $1"},
            {"^([a-z]+)\\s+(?:ka|ki)\\s+(?:matlab|meaning|arth)(?:\\s+(?:kya hai|batao|kya hota hai))?$|^([a-z]+)\\s+(?:ante|ante enti|ante emiti|ardham enti|meaning enti|meaning cheppu)$", "meaning of $1$2"},
            {"^(?:emergency(?:\\s+(?:call|number|ki))?(?:\\s+(?:call|phone))?(?:\\s+" + DO + ")?|sos|kaapadandi|kapadandi|nannu kaapadandi|bachao|mujhe bachao|(?:help me\\s+)?i(?: am|'m) in danger|nenu danger lo unnanu?|main (?:khatre|danger) (?:mein|me) hoon)$", "call emergency"},
            {"^selfie\\s+(?:teey|teeyi|tiyyi|teeyyi|teesko|lo|le lo|khicho|kheecho|khincho)(?:\\s+(?:ek|okati))?$", "take a selfie"},
            {"^camera\\s+(?:open\\s+" + DO + "|kholo|teruvu|khol ke|open karke|open chesi)\\s+(?:oka\\s+|ek\\s+)?(?:photo|pic)\\s+(?:teey|teeyi|tiyyi|teeyyi|lo|le lo|khicho|kheecho|khincho)$", "take a photo"},
            {"^scroll\\s+(up|down)\\s+" + DO + "$", "scroll $1"},
            {"^back\\s+(?:velli|vellu|vellandi|jao|jaao|po|ki vellu|" + KARO + ")$", "go back"},
            {"^(\\d+)\\s+(?:ka|ki|lo|mein)\\s+(?:aadha|adha|sagam|half)(?:\\s+(?:entha|kitna|kitna hota hai))?$|^half of (\\d+)$", "$1$2 divided by 2"},
            {"^new year\\s+(?:mein|me|ki|ko|ke liye)?\\s*(?:kitne din|enni rojulu|enni days)\\s*(?:baaki|baki|undi|unnayi)?\\s*(?:hai|hain|undi)?$", "days until new year"},
            {"^" + TO + "(?:call|phone)\\s+(?:karna hai|karni hai|karna hoga|cheyyali|cheyali|kottali)$", "call $1"},
            {"^(?:contact|number)\\s+save\\s+" + DO + "\\s+([a-z ]+?)\\s+([\\d ]{6,})$", "save contact $1 $2"},
            {"^(?:gaane|gaana|paata|paatala|songs?|music)\\s+(?:ki|ka|di)?\\s*(?:awaaz|sound|volume)\\s+(?:badhao|badha do|penchu|pencheyi)$", "volume up"},
            {"^(?:gaane|gaana|paata|paatala|songs?|music)\\s+(?:ki|ka|di)?\\s*(?:awaaz|sound|volume)\\s+(?:ghatao|kam " + KARO + "|th?aggin+?chu)$", "volume down"},
            {"^(?:havai|hawai)\\s+jaha[jz]\\s+mode\\s+(?:lagao|laga do|on " + DO + "|chalu " + KARO + ")$", "turn on airplane mode"},
            {"^(?:naa\\s+|na\\s+)?phone\\s+(?:lo\\s+)?(?:charging|charge|battery)\\s+(?:entha|kitna|kitni)\\s+(?:undi|hai)$", "battery"},
            {"^(?:ee roju|ivala|aaj)\\s+(?:entha|enta)\\s+kharchu\\s+(?:cheshanu|chesaanu|pettanu)$", "how much did i spend today"},
            {"^timer\\s+(\\d{1,3})\\s+(minutes?|minat|nimishalu|nimishala|seconds?|hours?|gantalu|gantala|ghante)(?:\\s+(?:ki|ku|ka|ke liye))?\\s+(?:pettu|pettandi|lagao|laga do|laga dena|set " + DO + "|start " + DO + "|chalu " + KARO + "|on " + DO + ")$", "timer $1 $2"},
            {"^(\\d{1,3})\\s+(minutes?|minat|nimishalu|nimishala|seconds?|hours?|gantalu|gantala|ghante)\\s+(?:ka\\s+|ki\\s+)?timer\\s+(?:pettu|pettandi|lagao|laga do|laga dena|set " + DO + "|start " + DO + "|chalu " + KARO + "|on " + DO + ")\\s+(.+?)\\s+(?:ke liye|kosam|ki|ku)$", "set a $1 $2 timer for $3"},
            {"^(.+?)\\s+(?:kosam|ke liye)\\s+(\\d{1,3})\\s+(minutes?|minat|nimishalu|nimishala|seconds?|hours?|gantalu|gantala|ghante)\\s+(?:ka\\s+|ki\\s+)?timer(?:\\s+(?:pettu|pettandi|lagao|laga do|laga dena|set " + DO + "|start " + DO + "|chalu " + KARO + "|on " + DO + "))?$", "set a $2 $3 timer for $1"},
            {"^sleep\\s+timer\\s+(\\d{1,3})\\s+(?:minutes?|minat|nimishalu)\\s+(?:pettu|pettandi|lagao|laga do|laga dena|set " + DO + "|start " + DO + "|chalu " + KARO + "|on " + DO + ")$", "sleep timer $1 minutes"},
            {"^(?:song|songs|music|paata|paatalu|gaana|gaane)\\s+(\\d{1,3})\\s+(?:minutes?|minat|nimishalu|nimishala)\\s+(?:tarvata|taruvata|ke baad|baad|lo|mein|me)\\s+(?:aapu|aapey|aapeyi|band " + KARO + "|off " + DO + ")$", "stop the music in $1 minutes"},
            {"^(.+?)\\s+(\\d{1,3})\\s+(?:minutes?|minat|nimishalu|nimishala)\\s+(?:tarvata|taruvata|ke baad|baad)\\s+(.+?)\\s+(?:ani\\s+)?(?:gurth?u\\s*(?:chey|cheyyi|cheyi|cheyyandi)|yaad\\s+(?:dilana|dila do|dilao|dila dena|dila))$", "remind me in $2 minutes to $1 $3"},
            {"^(.+?)(?<!\\s(?:ki|ko|ku))\\s+(?:repu|kal)\\s+(?:gurth?u\\s*(?:chey|cheyyi|cheyi|cheyyandi)|yaad\\s+(?:dilana|dila do|dilao|dila dena|dila))$", "remind me tomorrow to $1"},
            {"^(.+?)\\s+(\\d{1,2})\\s+(?:lopu|lopala|tak)\\s+(.+?)\\s+(?:gurth?u\\s*(?:chey|cheyyi|cheyi|cheyyandi)|yaad\\s+(?:dilana|dila do|dilao|dila dena|dila))$", "remind me on the $2th to $1 $3"},
            {"^(?:gurth?u\\s*(?:cheyyodd?h?u|cheyyaku|cheyaku|cheyyakandi)|yaad mat (?:dilana|dilao|karao))(?:\\s+(?:inka|ab|ippudu))?$", "stop reminding me"},
            {"^(?:nearest|closest)\\s+([a-z ]+?)\\s+(?:chupinchu|choopinchu|dikhao|batao|cheppu|ekkada undi|kahan hai)$|^sabse\\s+(?:paas|nazdeek|najdeek)\\s+(?:ka|ki|wala)\\s+([a-z ]+?)(?:\\s+(?:dikhao|batao|kahan hai))?$", "nearest $1$2"},
            {"^([a-z]+)\\s+(?:velle|velli|vellataniki|jaane ka|jane ka)\\s+(?:road|daari|dari|route|rasta|raasta)(?:\\s+(?:chupinchu|choopinchu|dikhao|batao|cheppu))?$", "directions to $1"},
            {"^(?:nannu\\s+)?(?:intiki|inti ki)\\s+(?:tisukellu|teesukellu|tisukelli|teesukelli|velladam ela)$", "navigate home"},
            {"^(auto|cab|taxi)\\s+book\\s+" + DO + "\\s+([a-z ]+?)\\s*(?:ki|ku|ke liye|tak|jaane ke liye|kosam)$", "book a $1 to $2"},
            {"^(rapido|ola|uber)\\s+(?:bike|auto|cab)\\s+book\\s+" + DO + "\\s+([a-z ]+?)\\s*(?:ki|ku|ke liye|tak|jaane ke liye|kosam)$", "book $1 to $2"},
            {"^([a-z]+)\\s?(?:ki|ko|ku)?\\s+call back\\s+" + DO + "$", "call $1 back"},
            {"^(?:ippude|ippudu|just)\\s+(?:call|phone)\\s+chesindi\\s+(?:evaru|evvaru)$|^(?:ippude|ippudu)\\s+(?:evaru|evvaru)\\s+(?:call|phone)\\s+(?:chesaru|chesindi|chesadu)$", "who called me last"},
            {"^(?:abhi|ippude|last)\\s+(?:jisne\\s+)?(?:call|phone)\\s+(?:kiya|chesina|chesinavadiki|chesina vaadiki)\\s*(?:usko|usse|valla ki|vallaki|vaadiki)?\\s+(?:call|phone)\\s+" + DO + "$", "call the last caller"},
            {"^phir se\\s+(?:call|phone)\\s+" + DO + "\\s+([a-z]+)\\s+(?:ko|ki|ku)$", "call $1"},
            {"^([a-z]+)\\s+(?:phone|call)\\s+(?:nahi|nahin)\\s+utha\\s+(?:raha|rahi)\\s+(?:hai\\s+)?(?:message|msg)\\s+(?:kar do|karo|bhejo|bhej do)$", "send a message to $1"},
            {"^([a-z]+)\\s+(?:emannadu|emandi|em annadu|em andi|emannaru|em cheppadu|em cheppindi|emi cheppadu)$", "read messages from $1"},
            {"^whatsapp\\s+(?:lo|mein|pe)\\s+(?:emaina\\s+|emanna\\s+|koi\\s+|kotha\\s+|naye\\s+)?(?:messages?|msgs?)\\s+(?:vachaya|vachayi|vachinda|vachindaa|aaya|aaye|aaya hai|aaye hain|unnaya)(?:\\s+kya)?$", "read my whatsapp messages"},
            {"^netflix\\s+(?:lo|pe|par|mein)\\s+(.+?)\\s+(?:pettu|play " + DO + "|lagao|laga do|chalao|veyyi|chala do)$", "play $1 on netflix"},
            {"^(?:repu|kal)\\s+(?:emanna\\s+|emaina\\s+|koi\\s+)?meetings?\\s+(?:unnaya|unnayi|unda|undi|hai|hain|hai kya|kitne baje hai|ennintiki)(?:\\s+kya)?$", "what meetings do i have tomorrow"},
            {"^(?:ee roju|aaj|ivala)\\s+(?:emanna\\s+|emaina\\s+|koi\\s+)?meetings?\\s+(?:unnaya|unnayi|unda|undi|hai|hain|hai kya|kitne baje hai|ennintiki)(?:\\s+kya)?$", "what meetings do i have today"},
            {"^meetings?\\s+(?:ennintiki|enniti\\s?ki|eppudu|kab hai|kitne baje hai|kitne baje)$", "what meetings do i have today"},
            {"^meeting\\s+(?:add|set|schedule)\\s+" + DO + "\\s+(?:repu|kal)\\s+(\\d{1,2}(?::\\d{2})?)\\s*(?:ki|ku|baje|gantalaku)$|^(?:repu|kal)\\s+(\\d{1,2}(?::\\d{2})?)\\s+(?:ki|ku|baje|gantalaku)\\s+(?:ki\\s+|ka\\s+)?meeting\\s+(?:(?:add|set|schedule)\\s+" + DO + "|daal do|dalo|daalo|rakho|pettu|laga do)(?:\\s+(?:calendar)\\s*(?:mein|me|lo|pe)?)?$", "add a meeting tomorrow at $1$2"},
            {"^(?:naa\\s+|na\\s+)?(?:anni\\s+)?reminders?\\s+(?:anni\\s+)?(?:chupinchu|choopinchu|cheppu|chaduvu|enti|dikhao|batao|sunao)$", "list my reminders"},
            {"^sound\\s+(?:ekkuva|ekkuvaga)\\s+(?:ga\\s+)?undi$|^(?:awaaz|sound|volume)\\s+(?:zyada|jyada|bahut|bahut zyada)\\s+hai$", "volume down"},
            {"^speaker\\s+(?:on\\s+" + DO + "|chalu\\s+" + KARO + "|lo pettu|pe daalo|pe karo)(?:\\s+call\\s+(?:lo|mein|me))?$", "turn on speaker"},
            {"^" + TO + "(\\d+)\\s+(?:rupees\\s+|rupaye\\s+)?(?:diya|diye|die|de diya|de diye|ichesanu|ichanu|ichchanu)$", "i spent $2 on $1"},
            {"^(?:is|iss)\\s+(?:mahine|month)\\s+(?:ka|mein|me)\\s+(?:kharcha|kharch|expense|expenses)(?:\\s+(?:batao|dikhao|kitna hai|kitna hua))?$", "how much did i spend this month"},
            {"^(?:subah|udayam|poddunn[ae])\\s+(.+?)\\s+(?:ka|ki|ku)\\s+alarm$", "set an alarm for $1 am"},
            {"^(\\d{1,3})\\s+(?:minutes?|minat|nimishalu|nimishala)\\s+(?:ke baad|baad|tarvata|taruvata|lo|mein|me)\\s+(?:mujhe\\s+|nannu\\s+)?(?:jaga(?:na| dena| do)?|utha(?:na| dena| do)?|lepu|lepandi)$", "wake me up in $1 minutes"},
            {"^(?:naa|na|mera|mere|next|repu|kal|repati|agla)\\s+alarms?\\s+(?:enti|emiti|ennintiki|enniti\\s?ki|eppudu|kya hai|kab hai|kitne baje(?: hai| ka hai)?)$|^(?:kal\\s+|subah\\s+|kal subah\\s+)?kitne baje ka alarm(?: laga)?(?: hai)?$", "next alarm"},
            {"^(?:dnd|do not disturb)\\s+(?:on\\s+)?(?:" + DO + "\\s+)?(?:for\\s+)?(\\d{1,2})\\s+(hours?|minutes?|ghante|gantalu|gantala|nimishalu)(?:\\s+(?:ke liye|paatu|patu|varaku|tak))?(?:\\s+(?:on\\s+)?" + DO + ")?$", "turn on do not disturb for $1 $2"},
            {"^brightness\\s+(?:konchem\\s+|thoda\\s+)?(?:th?aggin+?chu|kam " + KARO + ")(?:\\s+(?:konchem|thoda))?$", "decrease brightness"},
            {"^brightness\\s+(?:konchem\\s+|thoda\\s+)?(?:penchu|badhao)(?:\\s+(?:konchem|thoda))?$", "increase brightness"},
            {"^(?:flight|airplane|aeroplane)\\s+mode\\s+(?:lo|mein|me|pe|par)\\s+(?:pettu|pettandi|daalo|daal do|dalo|" + KARO + ")$", "turn on airplane mode"},
            {"^(?:flight|airplane|aeroplane)\\s+mode\\s+(?:se|nunchi|nundi)\\s+(?:nikalo|bahar lao|hatao|teesey|theesey)$|^(?:flight|airplane|aeroplane)\\s+mode\\s+(?:hatao|hata do|teesey|theesey|teeseyi)$", "turn off airplane mode"},
            {"^phone\\s+(?:lo\\s+|mein\\s+)?(?:entha|kitna|kitni)\\s+(?:charge|charging|battery)\\s+(?:undi|hai|bacha hai|bachi hai|migilindi)$", "battery"},
            {"^(?:ee roju|ivala|aaj)\\s+(?:entha|enni steps|kitna|kitne steps)\\s+(?:nadichanu|nadicha|chala|chali|chala hoon)$", "how many steps today"},
            {"^(?:naa\\s+|na\\s+|mera\\s+)?phone\\s+(?:slow ga undi|slow ayyindi|slow aipoyindi|slow hai|slow ho gaya|slow chal raha hai|hang avutundi|hang ho raha hai)$", "my phone is slow"},
            {"^(?:phone\\s+)?(?:storage|memory)\\s+(?:full\\s+)?(?:ayyindi|aipoyindi|ayipoyindi|full hai|ho gaya|ho gayi|full ho gaya|full ho gayi|khatam)$", "free up storage"},
            {"^(?:recent|last|latest|kottha|nayi)\\s+(?:photo|pic|picture)s?\\s+(?:chupinchu|choopinchu|dikhao|dikha do|chudali)$", "show my last photo"},
            {"^([a-z]+)\\s+lo\\s+(?:ivala\\s+|ee roju\\s+|repu\\s+)?(?:varsham|vaana|vana)\\s+(?:padthunda|padutunda|paduthunda|vastunda|vasthunda)$|^([a-z]+)\\s+(?:mein|me)\\s+(?:aaj\\s+|kal\\s+)?baarish\\s+(?:hogi|ho rahi hai|hai)(?:\\s+kya)?$", "will it rain in $1$2 today"},
            {"^(?:umbrella|godugu|godugu)\\s+(?:teesukellala|tisukellala|teeskellala|kavala|avasarama)$|^(?:aaj\\s+)?(?:chata|chhata|chaata|umbrella)\\s+(?:le jaun|le jau|leke jaun|lena padega|chahiye)(?:\\s+kya)?$", "do i need an umbrella"},
            {"^(petrol|diesel|gas|recharge|auto|cab|bus|medicines?|mandulu|bhojanam|tiffin|chai|tea|coffee|lunch|dinner|sabzi|kuragayalu|kirana)\\s+(?:ki|ku|ka|pe|par|mein|me)?\\s*(\\d+)\\s*(?:rupees|rs|rupaye|rupayalu)?(?:\\s+(?:ayyindi|ayyayi|aindi|ichanu|kharchu|diya|diye|lage|laga|gaya|ka dala|ka dalwaya|ka bharwaya))?$", "i spent $2 on $1"},
            {"^([a-z]+)\\s+(?:ne\\s+)?(\\d+)\\s+(?:rupees\\s+)?(?:wapas|vapas|return|tirigi|thirigi|malli)\\s+(?:kar diya|kar diye|kiya|kiye|de diya|de diye|diya|diye|ichadu|ichindi|ichesadu|ichesindi|chesadu|chesindi)$", "$1 paid me back $2"},
            {"^list\\s+(?:lo|mein|me)\\s+(?:emundi|em undi|emunnayi|em unnayi|kya hai|kya kya hai|kya likha hai)$", "read my shopping list"},
            {"^([a-z]+)\\s+(?:konnanu|konesanu|kharid liya|le liya|kharid li)$", "remove $1 from my shopping list"},
            {"^(car|bike|gaadi|gadi|bandi|scooter|scooty|flat|room|house|locker|account|aadhaar|pan)\\s+(?:ka\\s+|ki\\s+)?number\\s+(?:enti|emiti|cheppu|kya hai|kya tha|batao)$", "what is my $1 number"},
            {"^(?:naa|na|mera|meri|mere)\\s+([a-z]+)\\s+(.+?\\s(?:lo|meeda|daggara|kinda|venaka|pakkana|mein|me|pe|par|ke paas|ke neeche|ke peeche|ke upar))\\s+(?:unnayi|undi|pettanu|rakha hai|rakhi hai|rakhe hain|hai|hain)$", "remember that my $1 is $2"},
            {"^(keys?|chabi|chaabi|purse|wallet|charger|specs|glasses|passport|remote|taalam|talam)\\s+(?:kahan|kaha|ekkada)\\s+(?:rakhi|rakha|rakhe|pettanu|petta)(?:\\s+(?:maine|hai|hain|nenu|thi|tha))?$", "where are my $1"},
            {"^(\\d+)\\s+(?:ni|ko)\\s+(\\d+)\\s+(?:tho|to|thoti|se)\\s+(?:bhagiste|bhagisthe|bhaag do|divide karo|divide cheste|divide chesthe)(?:\\s+(?:entha|kitna))?$", "$1 divided by $2"},
            {"^(\\d+)\\s+(?:ni|ko)\\s+(\\d+)\\s+(?:tho|to|thoti|se)\\s+(?:gunisthe|guniste|guna karo|multiply karo|multiply cheste|multiply chesthe)(?:\\s+(?:entha|kitna))?$", "$1 times $2"},
            {"^(?:today|today's|aaj ka|ee roju|ivala)\\s+(gold|silver|petrol|diesel|dollar)\\s+(?:rate|price)(?:\\s+(?:enti|entha|kya hai|kitna hai))?$|^(gold|silver)\\s+(?:rate|price)\\s+(?:enti|entha|kya hai|kitna hai|cheppu|batao)$", "$1$2 rate today"},
            {"^train\\s+(?:status|running status)\\s+(?:chudu|cheppu|dekho|batao|check " + DO + ")$", "train running status"},
            {"^pnr\\s+(?:status\\s+)?(?:chudu|dekho|batao|cheppu|check " + DO + ")$", "check pnr status"},
            {"^(?:what is\\s+)?(?:the\\s+)?distance\\s+(?:from\\s+|between\\s+)([a-z]+)\\s+(?:to|and)\\s+([a-z]+)$", "how far is $2 from $1"},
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
            {"^((?:(?:subah|savere|udayam|poddunn[ae]|shaam|sham|saayantram|sayantram|raat|raatri|ratri)\\s+(?:ko\\s+)?)\\d{1,2}(?:[: ]\\d{2})?\\s+(?:gantalaku|gantalaki|ki|ku|baje))\\s+(?:torch|light)\\s+(?:(veyyi|on " + DO + "|jalao|jala do|jala dena)|(?:aapu|aapeyyi|aapey|off " + DO + "|band " + DO + "|bujhao|bujha dena))$", "@torch"},
            {"^((?:(?:subah|savere|udayam|poddunn[ae]|shaam|sham|saayantram|sayantram|raat|raatri|ratri)\\s+(?:ko\\s+)?)\\d{1,2}(?:[: ]\\d{2})?\\s+(?:gantalaku|gantalaki|ki|ku|baje))\\s+(?:paata|pata|paatalu|music|songs?|gaana|gaane)\\s+(?:(pettu|veyyi|play " + DO + "|bajao|baja dena|chalao|chala dena)|(?:aapu|aapeyyi|aapey|stop " + DO + "|band " + DO + "|rok do|rok dena))$", "@music"},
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
        return s != null ? s : first(t, SURE, SURE_P);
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
        return s != null ? s : first(t, SAID, SAID_P);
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
