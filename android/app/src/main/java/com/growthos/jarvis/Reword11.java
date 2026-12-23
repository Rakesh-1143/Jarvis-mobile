package com.growthos.jarvis;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Eleventh look at a sentence (found with {@code VoiceAccuracy11ProbeTest}):
 * <ul>
 * <li>Calls: "phone ettu", "call lift chey", "call reject karo", "phone pettey" act on the call instead of calling
 * someone named "ettu" or "reject karo"; "mummy se baat karao", "amma tho matladali", "talk to ravi", "call kar ravi ko"
 * call that person (every call still asks first).</li>
 * <li>Reminders with the time first: "in half an hour remind me to …", "tomorrow remind me to …", "repu 9 ki meeting
 * gurthu cheyyi", "10 minutes tarvata gurthu cheyyi neellu taagali".</li>
 * <li>Switches: "airplane mode lagao", "dnd hatao", "torch aapeyyi", "ringtone volume badhao", "volume sagam pettu".</li>
 * <li>Telugu half hours: "aidunnara ki alarm pettu" is 5:30; "saadhe 5 baje" is 5:30.</li>
 * <li>Searching, songs, places, rates and messages: "flipkart pe shoes dhundho", "hanuman chalisa lagao", "paas ka
 * hospital dikhao", "aaj sone ka bhav", "sms padho", "meri location papa ko bhej do".</li>
 * </ul>
 * Each rule reads the whole sentence. Pure Java.
 */
final class Reword11 {
    private Reword11() { }

    /** Set while a reworded sentence is read, so a rewording is never reworded again. */
    private static final ThreadLocal<Boolean> BUSY = ThreadLocal.withInitial(() -> false);
    private static final Pattern TAIL = Pattern.compile("\\s+(?:please|pls|naa|yaar|jaldi|jarvis|boss)$");

    private static final String CHEY = "(?:chey|cheyi|cheyyi|cheyyandi|cheyandi|chesey|cheseyi|cheyyu)";
    private static final String KARO = "(?:karo|kar do|kardo|kar de|kar dena|karna|kijiye|kar)";
    private static final String DO = "(?:" + KARO + "|" + CHEY + ")";
    private static final String NAME = "([a-z]+(?:\\s+[a-z]+)?)";
    private static final String SEND = "(?:bhejo|bhej do|bhej de|bhejna|send " + DO + "|share " + DO + "|pampu|pampinchu|pampandi|pampey)";
    private static final String PLAY = "(?:lagao|laga do|laga de|chalao|chala do|bajao|baja do|sunao|suna do|pettu|pettandi|play " + DO + "|vinipinchu)";
    private static final String LOOK = "(?:dhundho|dhundo|dhoondo|dhoondho|dhund do|khojo|vethuku|vetuku|vethukandi)";
    private static final String FIND = "(?:" + LOOK + "|search " + DO + ")";
    private static final String SWITCH = "(wifi|bluetooth|mobile data|hotspot|airplane mode|dnd|do not disturb|dark mode|night light|battery saver|location|nfc|auto rotate|torch|flashlight)";
    private static final String PLACE = "(bus stop|bus stand|atm|hospital|petrol bunk|petrol pump|medical shop|pharmacy|metro station|railway station|police station|restaurant|clinic|supermarket)";
    private static final String GOODS = "(gold|silver|petrol|diesel|dollar)";

    /** Whole sentences that were read as something else, so these win over the first reading. */
    private static final String[][] SURE = {
            {"^(?:phone|call)\\s+(?:ettu|ettandi|lift " + DO + "|uthao|utha lo|pick " + DO + "|receive " + DO + "|attend " + DO + ")$", "answer the call"},
            {"^(?:phone|call)\\s+(?:pettey|pettesey|petteyi|pettesei|petteseyi|rakh do|rakho)$", "hang up"},
            {"^(?:phone|call)\\s+(?:reject|decline|ignore)\\s+" + DO + "$", "reject the call"},
            {"^(?:call|phone)\\s+kar(?:o)?\\s+" + NAME + "\\s+ko$", "$1 ko call karo"},
            {"^" + SWITCH + "\\s+(?:lagao|laga do|jodo|on cheseyi|on chesey|veliginchu|veligincheyi|veligincheyyi)$", "turn on $1"},
            {"^" + SWITCH + "\\s+(?:hatao|hata do|hata de|aapeyyi|aapesey|aapeseyi|off cheseyi|off chesey)$", "turn off $1"},
            {"^google\\s+(?:lo|pe|par|mein)\\s+" + LOOK + "\\s+(.+)$|^google\\s+(?:lo|pe|par|mein)\\s+(.+)\\s+" + LOOK + "$", "search for $1$2"},
            {"^((?:.+\\s+)?(?:chalisa|bhajans?|aarti|suprabhatam|namalu|stotram|sahasranamam|mantra|keerthanalu|qawwali))\\s+" + PLAY + "$", "play $1"},
            {"^(?:daggara\\s+lo|daggarlo|daggara)\\s+(.+?)\\s+(?:ekkada|ekkada undi|ekkada unnadi|chupinchu)$", "nearest $1"},
            {"^" + PLACE + "\\s+(?:ekkada|ekkada undi|ekkada unnadi)$", "nearest $1"},
            {"^(?:kotha|new|unread)\\s+messages?\\s+(?:chaduvu|cheppu|padho|batao|sunao|dikhao)$", "who messaged me"},
            {"^(?:mere\\s+|naa\\s+|my\\s+)?sms\\s+(?:padho|padh do|chaduvu|sunao|cheppu)$", "read my sms"},
    };

    /** Whole sentences nothing understood. */
    private static final String[][] SAID = {
            {"^" + SWITCH + "\\s+(?:on|chalu)\\s+" + DO + "$", "turn on $1"},
            {"^" + SWITCH + "\\s+(?:off|band)\\s+" + DO + "$", "turn off $1"},
            {"^vibration\\s+(?:hatao|hata do|aapu|teeseyi)$", "turn off vibration"},
            {"^(ringtone|ringer|alarm|notification|media)(?:\\s+(?:volume|sound|ki awaz|ki awaaz))?\\s+(?:thoda\\s+|konchem\\s+)?(?:badhao|badha do|penchu|zyada " + KARO + ")$", "increase $1 volume"},
            {"^(ringtone|ringer|alarm|notification|media)(?:\\s+(?:volume|sound|ki awaz|ki awaaz))?\\s+(?:thoda\\s+|konchem\\s+)?(?:ghatao|ghata do|tagginchu|kam " + KARO + ")$", "decrease $1 volume"},
            {"^(volume|brightness)\\s+(?:sagam|sagam ki|aadha|aadhi|half)\\s+(?:" + DO + "|pettu)$", "set $1 to 50"},
            {"^(volume|brightness)\\s+(?:motham|mottam|poorthiga|purthiga)\\s+penchu$", "$1 full"},
            {"^(?:volume\\s+(?:motham|mottam|poorthiga|purthiga)\\s+tagginchu|(?:sound|awaaz|aawaz)\\s+band\\s+" + DO + ")$", "mute the volume"},
            {"^alarm\\s+(?:band " + DO + "|off " + DO + ")$", "alarm band karo"},
            {"^timer\\s+(?:teeseyi|teesey|off " + DO + ")$", "timer band karo"},
            // calls
            {"^" + NAME + "\\s+(?:se|say)\\s+(?:meri\\s+)?baat\\s+(?:karao|karwao|kara do|karwa do|karni hai|karna hai)$", "$1 ko call karo"},
            {"^" + NAME + "\\s+(?:tho|to|toh)\\s+(?:matladali|matladinchu|matladinchandi|maatladali|maatladinchu)$", "$1 ko call karo"},
            {"^" + NAME + "\\s+ko\\s+(?:(?:call|phone)\\s+(?:kar|kar de|laga|laga de)|(?:lagao|laga do|karo)\\s+(?:call|phone))$", "$1 ko call karo"},
            // sharing
            {"^(?:(?:apni|meri|mera|na|naa|my|current)\\s+)+location\\s+" + NAME + "\\s+(?:ko|ki|ku)\\s+" + SEND + "$", "send my location to $1"},
            {"^(?:(?:apni|meri|mera|na|naa|my|current)\\s+)+location\\s+(?:share|send)\\s+" + DO + "\\s+" + NAME + "\\s+(?:ke saath|ke sath|ko|ki|ku)$", "send my location to $1"},
            {"^(?:last|latest|aakhri|akhri)\\s+photo\\s+" + NAME + "\\s+(?:ko|ki|ku)\\s+" + SEND + "$", "send the last photo to $1"},
            // messages
            {"^(?:has\\s+|did\\s+)?(?:anyone|anybody|any one)\\s+(?:messaged?|texted?)\\s+me$|^(?:evaru|evaraina|yevaru)\\s+(?:message|messages)\\s+(?:chesaru|chesara|pettaru|pettara|pampara|pamparu)$", "who messaged me"},
            {"^" + NAME + "\\s+(?:em|emi|yem)\\s+(?:message|msg)\\s+(?:chesadu|chesindi|chesaru|pettadu|pettindi|pettaru|pampadu|pampindi)$", "did $1 message me"},
            {"^(?:mere\\s+|saare\\s+)?reminders?\\s+(?:dikhao|dikha do|batao|kya hain|kya hai|chupinchu)$", "show my reminders"},
            // searching
            {"^(youtube|flipkart|amazon|play store|spotify|meesho|myntra)\\s+(?:lo|pe|par|mein|me)\\s+(.+)\\s+" + FIND + "$", "search for $2 on $1"},
            {"^(?:paas|pass)\\s+(?:ka|ki|wala|wali|mein|me)\\s+(.+?)\\s+(?:dikhao|dikha do|batao|dhundho|dhundo|kahan hai|kaha hai)$|^(?:nazdeeki|najdiki)\\s+(.+?)(?:\\s+(?:dikhao|dikha do|batao|kahan hai))?$", "nearest $1$2"},
            {"^" + NAME + "\\s+(?:ka|ki|ke)\\s+traffic\\s+(?:kaisa hai|kitna hai|batao|dikhao)$", "how is the traffic to $1"},
            {"^traffic\\s+(?:kaisa hai|kitna hai|batao|ela undi|entha undi|enta undi)$", "what is the traffic like"},
            // rates and scores
            {"^(?:aaj\\s+(?:ka|ke|ki)?\\s*|ee roju\\s+|ivala\\s+)?" + GOODS + "\\s+(?:ka\\s+)?(?:rate|price|dhara|bhav|daam)(?:\\s+(?:enta|entha|enti|kitna|kitna hai|kya hai|batao|cheppu))?$", "$1 rate today"},
            {"^(?:aaj\\s+)?(?:sone|sona)\\s+ka\\s+(?:bhav|bhaav|rate|daam)(?:\\s+(?:kya hai|kitna hai|batao))?$", "gold rate today"},
            {"^dollar\\s+(?:kitne ka hai|kitna hai|entha|enta|entha undi)$", "dollar rate today"},
            {"^(?:(?:india|cricket|match|ipl)\\s+)*score\\s+(?:enti|entha|enta|cheppu|kya hai|kitna hai|kitna hua|batao)$", "cricket score"},
            // sums
            {"^(\\d+(?:\\.\\d+)?)\\s+dollars?\\s+(?:(?:mein\\s+|me\\s+)?kitne?\\s+(?:rupaye|rupay|rupees|rupiya)(?:\\s+(?:hote hain|hota hai|hai|hain))?|entha|enta|enni rupayalu|enni rupees)$", "convert $1 dollars to rupees"},
            {"^(\\d+(?:\\.\\d+)?)\\s+(?:mein se|me se)\\s+(\\d+(?:\\.\\d+)?)\\s+(?:ghatao|ghata do|minus karo|nikalo)$", "$1 minus $2"},
            // the day
            {"^(?:aaj\\s+(?:ka\\s+)?)?(?:mera|meri)\\s+(?:aaj\\s+ka\\s+)?schedule(?:\\s+(?:kya hai|batao|dikhao))?$", "what's on my calendar today"},
            {"^kal\\s+(?:ka\\s+)?(?:mera|meri)\\s+schedule(?:\\s+(?:kya hai|batao|dikhao))?$|^kal\\s+(?:kya kya|kya)\\s+hai\\s+calendar\\s+(?:mein|me)$", "what's on my calendar tomorrow"},
            {"^(?:aapu|aapeyyi|aapeyi|aagu|aagandi|chalu|chaalu|oddu|nakko|mat karo)$", "cancel"},
    };
    private static final Pattern[] SURE_P = compile(SURE), SAID_P = compile(SAID);

    private static Pattern[] compile(String[][] rules) {
        Pattern[] p = new Pattern[rules.length];
        for (int i = 0; i < rules.length; i++) p[i] = Pattern.compile(rules[i][0]);
        return p;
    }

    /** "talk to ravi", "connect me to priya": a call, but never to Jarvis, an AI, or something to connect to. */
    private static final Pattern TALK = Pattern.compile("^(?:(?:i\\s+)?(?:want|need|have)\\s+to\\s+)?(?:(?:talk|speak)\\s+(?:to|with)|connect\\s+me\\s+(?:to|with))\\s+" + NAME + "$");
    private static final Pattern NOT_A_PERSON = Pattern.compile("(?:^|.*\\s)(?:me|you|us|it|myself|jarvis|kalki|ai|gemini|claude|chatgpt|gpt|alexa|siri|google|assistant|someone|somebody|anyone|people|wifi|bluetooth|internet|"
            + "network|hotspot|vpn|tv|speaker|headphones?|earbuds?|laptop|pc|computer|car|printer|in|on|about|again|now|later|this|that|the|a|an|my|your)(?:\\s.*|$)");

    static VoiceCommand fix(String text, VoiceCommand c) {
        if (c == null || text == null || BUSY.get()) return c;
        String t = VoicePatterns.stripRepeated(VoicePatterns.WAKE_START.matcher(HeardCleanup.tidy(text)).replaceFirst(""), VoiceCommand.POLITE_START);
        t = TAIL.matcher(t).replaceFirst("").trim();
        if (t.isEmpty()) return c;
        BUSY.set(true);
        try {
            VoiceCommand v = better(t.replace("aeroplane mode", "airplane mode").replace("flight mode", "airplane mode").replace("power saving mode", "battery saver"), c);
            return v == null || v.type == VoiceCommand.Type.UNKNOWN ? c : v;
        } finally {
            BUSY.set(false);
        }
    }

    private static VoiceCommand better(String t, VoiceCommand c) {
        VoiceCommand v = first(t, SURE, SURE_P);
        if (v != null || c.type != VoiceCommand.Type.UNKNOWN) return v;
        String r = reminder(t);
        if (r != null && (v = known(r)) != null) return v;
        if ((v = first(t, SAID, SAID_P)) != null) return v;
        Matcher m = TALK.matcher(t);
        if (m.matches() && !NOT_A_PERSON.matcher(m.group(1)).matches()) return known("call " + m.group(1));
        m = FEET_INCHES.matcher(t);
        if (m.matches()) return known("convert " + (Integer.parseInt(m.group(1)) * 12 + Integer.parseInt(m.group(2))) + " inches to " + m.group(3));
        String half = halfHours(t);
        return half.equals(t) ? null : known(half);
    }

    private static VoiceCommand first(String t, String[][] rules, Pattern[] patterns) {
        for (int i = 0; i < rules.length; i++) {
            Matcher m = patterns[i].matcher(t);
            if (!m.matches()) continue;
            String said = rules[i][1];
            for (int g = 1; g <= m.groupCount(); g++) said = said.replace("$" + g, m.group(g) == null ? "" : m.group(g));
            VoiceCommand v = known(said);
            if (v != null) return v;
        }
        return null;
    }

    private static VoiceCommand known(String said) {
        VoiceCommand v = VoiceCommand.parse(said);
        return v.type == VoiceCommand.Type.UNKNOWN ? null : v;
    }

    private static final Pattern FEET_INCHES = Pattern.compile("^(?:convert\\s+)?(\\d{1,3})\\s*(?:feet|foot|ft)\\s+(\\d{1,2})\\s*(?:inches|inch|in)?\\s+(?:in|to|into)\\s+(cm|centimet(?:er|re)s?|met(?:er|re)s?)$");

    // ---------- half hours ----------
    private static final Map<String, String> HALVES = new LinkedHashMap<>();
    static {
        String[] words = {"okatinnara|okatunnara", "rendunnara|rendinnara", "moodunnara|mudunnara", "naalugunnara|nalugunnara", "aidunnara|ayidunnara", "aarunnara|arunnara",
                "edunnara|yedunnara", "enimidinnara|enimidunnara", "tommidinnara|tomminnara|thommidinnara", "padinnara|padunnara", "padakondunnara", "pannendunnara"};
        for (int i = 0; i < words.length; i++) for (String w : words[i].split("\\|")) HALVES.put(w, (i + 1) + ":30");
    }
    private static final Pattern SAADHE = Pattern.compile("\\bsaa?dh?e\\s+(\\d{1,2})\\b(?!:)");

    /** "aidunnara" → "5:30", "saadhe 5" → "5:30". */
    static String halfHours(String t) {
        String s = SAADHE.matcher(t).replaceAll("$1:30");
        for (Map.Entry<String, String> e : HALVES.entrySet()) s = s.replaceAll("\\b" + e.getKey() + "\\b", e.getValue());
        return s;
    }

    // ---------- reminders with the time first ----------
    private static final String LENGTH = "(?:\\d+|an?|one|two|three|four|five|ten|fifteen|twenty|thirty|half an?)\\s+(?:minutes?|mins?|hours?|hrs?)";
    private static final Pattern ENGLISH = Pattern.compile("^((?:in|after)\\s+" + LENGTH + "|(?:today|tomorrow|tonight|day after tomorrow)(?:\\s+(?:morning|afternoon|evening|night))?(?:\\s+at\\s+\\S+(?:\\s*[ap]m)?)?"
            + "|(?:at|by)\\s+\\d{1,2}(?::\\d{2})?(?:\\s*[ap]m)?(?:\\s+(?:today|tomorrow))?|(?:on|every|next)\\s+(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday|day|morning|evening|night)(?:\\s+at\\s+\\S+(?:\\s*[ap]m)?)?)"
            + "\\s+(?:please\\s+)?remind\\s+me\\s+(to|about|that)\\s+(.+)$");

    private static final String GURTHU = "(?:naaku\\s+|naku\\s+)?gurthu\\s*(?:" + CHEY + "|cheyyava|cheyava)";
    private static final String AFTER = "(?:tarvata|taruvata|tarwata|tharvatha|tarvatha)";
    private static final String TE_NUMBER = "(\\d{1,3}(?::\\d{2})?|okati|oka|rendu|moodu|mudu|naalugu|nalugu|aidu|ayidu|aaru|aru|edu|yedu|enimidi|tommidi|thommidi|padi|padakondu|pannendu)";
    private static final Pattern TE_SPAN = Pattern.compile("^(?:" + TE_NUMBER + "|(ara|aada|sagam))\\s+(nimishala|nimishalu|nimisham|minutes?|mins?|gantala|gantalu|ganta|hours?)\\s+" + AFTER + "\\b\\s*(.*)$");
    private static final Pattern TE_CLOCK = Pattern.compile("^(?:(repu|ellundi|ee roju|eeroju|ivala|ivvala)\\s*)?(?:(udayam|poddunna|poddunne|madhyahnam|madhyanam|sayantram|saayantram|sayantram|raatri|ratri)\\s*)?"
            + "(?:\\b" + TE_NUMBER + "\\s+(?:gantalaku|gantalaki|gantala ki|ki|ku)\\b\\s*)?(.*)$");
    private static final Pattern PARSO = Pattern.compile("^parso\\s+(.+?)\\s+(?:mujhe\\s+)?yaad\\s+(?:dilana|dila dena|dilao)$");

    /** The reminder said in the usual order ("remind me tomorrow at 9 am to …"), or null when this is not one. */
    static String reminder(String t) {
        Matcher m = ENGLISH.matcher(t);
        if (m.matches()) return "remind me " + m.group(1).replaceFirst("^after ", "in ") + " " + m.group(2) + " " + m.group(3);
        m = PARSO.matcher(t);
        if (m.matches()) return "remind me day after tomorrow to " + m.group(1);
        Matcher g = Pattern.compile("(?:^|\\s)" + GURTHU + "(?=\\s|$)").matcher(t);
        if (!g.find()) return null;
        // "10 minutes tarvata gurthu cheyyi neellu taagali" or "repu 9 ki meeting gurthu cheyyi": what to do is on either side.
        String said = (t.substring(0, g.start()) + " " + t.substring(g.end())).replaceAll("\\s+", " ").trim();
        said = halfHours(said);
        String when, what;
        m = TE_SPAN.matcher(said);
        if (m.matches()) {
            boolean hours = m.group(3).startsWith("ganta") || m.group(3).startsWith("hour");
            if (m.group(2) != null) { if (!hours) return null; when = "in 30 minutes"; }
            else when = "in " + number(m.group(1)) + (hours ? " hours" : " minutes");
            what = m.group(4);
        } else {
            m = TE_CLOCK.matcher(said);
            if (!m.matches() || m.group(1) == null && m.group(2) == null && m.group(3) == null) return null;
            when = clock(m.group(1), m.group(2), m.group(3));
            what = m.group(4);
        }
        what = what.replaceFirst("\\s+ani$", "").trim();
        return "remind me " + when + (what.isEmpty() ? "" : " to " + what);
    }

    private static String clock(String day, String part, String hour) {
        String d = day == null || day.startsWith("ee") || day.startsWith("iv") ? "" : day.equals("repu") ? "tomorrow " : "day after tomorrow ";
        boolean morning = part != null && (part.startsWith("u") || part.startsWith("p"));
        boolean noon = part != null && part.startsWith("m");
        if (hour == null) return part == null ? (d.isEmpty() ? "today" : d.trim()) : d + "at " + (morning ? "8 am" : noon ? "1 pm" : part.startsWith("s") ? "6 pm" : "8 pm");
        String h = number(hour);
        int n = Integer.parseInt(h.split(":")[0]);
        String half = part == null ? "" : morning ? " am" : noon && n == 11 ? " am" : part.startsWith("r") && (n == 12 || n < 5) ? " am" : " pm";
        return d + "at " + h + half;
    }

    private static final String[][] TE_NUMBERS = {{"okati", "oka"}, {"rendu"}, {"moodu", "mudu"}, {"naalugu", "nalugu"}, {"aidu", "ayidu"}, {"aaru", "aru"}, {"edu", "yedu"},
            {"enimidi"}, {"tommidi", "thommidi"}, {"padi"}, {"padakondu"}, {"pannendu"}};

    private static String number(String w) {
        for (int i = 0; i < TE_NUMBERS.length; i++) for (String n : TE_NUMBERS[i]) if (n.equals(w.toLowerCase(Locale.ROOT))) return String.valueOf(i + 1);
        return w;
    }
}
