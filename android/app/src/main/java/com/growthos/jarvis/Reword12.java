package com.growthos.jarvis;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.Locale;

/**
 * Twelfth look at a sentence. Found by saying about 600 everyday commands to the whole app
 * ({@link Conversation#handleCommand}), not to the parser alone:
 * <ul>
 * <li>Wrong things done: "send message to priya good night" lost the message, "amma ki na location pampu" sent the
 * words "na location", "rahul ko sms bhejo ki …" went to WhatsApp, "ravi ki saayantram 6 ki message pampu …" was sent
 * at once, "remind me on 28th at 10 am …" was set for tomorrow, "phone ettaku" called someone named "ettaku".</li>
 * <li>Common wordings not understood: "raviki call cheyyi", "ravi ki hi cheppu", "nannu 7 gantalaku lepandi", "mujhe
 * subah 6 baje jagao", "prathi roju 6 ki alarm pettu", "naku repu 9 ki meeting gurthu cheyyi", "ravi ko 500 bhejo".</li>
 * </ul>
 * Each rule reads the whole sentence and gives a sentence the parser already knows, so calls, messages and money keep
 * the same questions as before. Pure Java.
 */
final class Reword12 {
    private Reword12() { }

    /** Set while a reworded sentence is read, so a rewording is never reworded again. */
    private static final ThreadLocal<Boolean> BUSY = ReadOnce.mark();
    private static final Pattern TAIL = Pattern.compile("\\s+(?:please|pls|yaar|na|ra|jarvis|boss)$");

    private static final String CHEY = "(?:chey|cheyi|cheyyi|cheyyandi|cheyandi|chesey|cheseyi|cheyyava|cheyava|cheyyu)";
    private static final String KARO = "(?:karo|kar do|kardo|kar de|kar dena|karna|kijiye|kar)";
    private static final String DO = "(?:" + KARO + "|" + CHEY + ")";
    private static final String PUT = "(?:pettu|pettandi|pettava|pettey|" + CHEY + ")";
    private static final String SEND_TE = "(?:pampu|pampinchu|pampandi|pampey|pampava|pettu|pettandi)";
    private static final String SEND_HI = "(?:bhejo|bhej do|bhej de|bhej dena|bhejna)";
    private static final String SEND = "(?:" + SEND_TE + "|" + SEND_HI + "|send " + DO + "|share " + DO + ")";
    private static final String NAME = "([a-z]{2,}(?:\\s(?!ko\\b|ki\\b|ku\\b)[a-z]+)?)";
    /** "ravi ki", "raviki", "ravi gariki", "nannagariki", "ravi ko": who it goes to. */
    private static final String TO = "([a-z]{2,}?(?:\\s(?!ko\\b|ki\\b|ku\\b|gariki\\b)[a-z]{2,}?)?)(?:\\s?gari)?(?:\\s?(?:ki|ku)|\\s(?:ko|ni))\\s+";
    private static final String MORE = "(?:up|badhao|badha do|badha de|badhana|badao|zyada " + KARO + "|penchu|penchandi|penchava|pencheyi|increase " + DO + ")";
    private static final String LESS = "(?:down|ghatao|ghata do|kam " + KARO + "|taggichu|taggchu|tagginchu|thagginchu|thaggichu|taggincheyi|reduce " + DO + "|decrease " + DO + ")";
    /** Two to four names, the last one after "aur" or "mariyu": "amma nanna aur ravi ko hi bhejo". */
    private static final String NAMES = "((?!(?:kal|repu|aaj|tomorrow|today|subah|shaam)\\b)(?:[a-z]{2,}\\s+){1,3}(?:aur|mariyu|and)\\s+[a-z]{2,}?)\\s?(?:ko|ki|ku)\\s+";
    private static final String GREETING = "(good (?:morning|night|afternoon|evening)|happy [a-z ]+|merry christmas|congratulations|congrats|thank you|thanks|sorry|hi|hello)";

    private static final String THING = "(chabi|chaabi|keys?|passport|wallet|purse|charger|glasses|chashma|aadhaar(?: card)?|aadhar(?: card)?|pan card|licen[cs]e|documents|earphones|earbuds|umbrella|remote)";

    private static final String DAYPART = "(?:subah|savere|udayam|poddunna|poddunne|dopahar|madhyahnam|shaam|sham|saayantram|sayantram|raat|raatri|ratri)";
    private static final String CLOCK = "\\d{1,2}(?:[: ]\\d{2})?";
    private static final String AT = "(?:gantalaku|gantalaki|gantala ki|ki|ku|baje|pe|par)";
    /** Day, part of the day and hour in Hindi or Telugu: "repu udayam 8 ki", "kal subah 8 baje", "saayantram 6 ki". */
    private static final String WHEN = "((?:(?:kal|repu|aaj|ee roju)\\s+)?(?:" + DAYPART + "\\s+)?(?:ko\\s+)?" + CLOCK + "\\s+" + AT + ")";
    private static final String GURTHU = "gurth?u\\s*" + CHEY;
    private static final String YAAD = "yaad\\s+(?:dilana|dila dena|dila do|dilao)";
    private static final String DAY_TE = "(somavaram|mangalavaram|budhavaram|guruvaram|shukravaram|sukravaram|shanivaram|sanivaram|adivaram|aadivaram)";

    /** Whole sentences read as something else before, so these win over the first reading. */
    private static final String[][] SURE = {
            // "Click a photo of me" is a photo in India, not a button called "a photo of me".
            {"^(?:click|take|capture|snap)\\s+(?:an?|one|our|my)\\s+(?:nice\\s+|good\\s+|quick\\s+)?(photo|picture|pic|selfie)(?:\\s+(?:of|with)\\s+(?:me|us|this|that|it|him|her|them|(?:my|the|this)\\s+[a-z]+))?$", "take a $1"},
            {"^send\\s+(?:a\\s+)?(?:whatsapp\\s+)?(?:message|msg|whatsapp)\\s+to\\s+([a-z]{2,}(?:\\s(?!saying\\b|that\\b|telling\\b)[a-z]+)?)\\s+(good (?:morning|night|afternoon|evening)|happy [a-z ]+|merry christmas|congratulations|congrats|thank you)$", "message $1 saying $2"},
            {"^" + TO + "(?:na|naa|my|meri|mera|apni)\\s+location\\s+" + SEND + "$", "send my location to $1"},
            {"^" + TO + "sms\\s+(?:" + SEND + "|" + DO + ")\\s+(?:ki\\s+|ani\\s+)?(.+?)(?:\\s+ani)?$", "send an sms to $1 saying $2"},
            {"^send\\s+(?:an?\\s+)?sms\\s+to\\s+([a-z]+)\\s+(good (?:morning|night|afternoon|evening).*|happy .+|merry christmas.*|congratulations.*|congrats.*|thank you.*)$", "send an sms to $1 saying $2"},
            {"^send\\s+(him|her|them)\\s+a\\s+(?:message|text|msg)\\s+(?:saying\\s+|that\\s+)(.+)$", "message $1 $2"},
            {"^(?:call|phone)\\s+(?:kattey|kattesey|katteyi|kat do|kaat do|kat karo)$", "hang up"},
            {"^(?:call|phone)\\s+(?:ettaku|ettakandi|ettoddu|mat uthao|mat uthana|lift cheyaku)$", "cancel"},
            {"^(?:message|msg)\\s+(?:" + SEND + "|" + CHEY + ")$", "send a message"},
            {"^(?:phone|call)\\s+(?:karo|lagao|" + CHEY + ")$", "make a call"},
            {"^(?:last|pichli)\\s+missed\\s+call\\s+(?:ko|ki)\\s+(?:call|phone)\\s+(?:back\\s+)?" + DO + "$", "call back"},
            {"^daggara?\\s*lo\\s+(?:unna\\s+)?(.+?)(?:\\s+(?:ekkada|ekkada undi|chupinchu))?$", "nearest $1"},
    };

    /** Whole sentences nothing understood. */
    private static final String[][] SAID = {
            // calls
            {"^" + TO + "(?:okasari\\s+|malli\\s+|oka\\s+)?(?:call|phone)\\s+(?:kalupu|kottu|" + CHEY + ")$", "$1 ko call karo"},
            {"^(?:zara\\s+|ek baar\\s+)?" + NAME + "\\s+ko\\s+(?:call|phone)\\s+(?:lagana|milana|milao|laga|kar sakte ho kya|kar sakte ho)$", "$1 ko call karo"},
            {"^(?:phone|call)\\s+(?:laga|lagao|laga do|milao)\\s+" + NAME + "\\s+ko$|^ek\\s+(?:call|phone)\\s+(?:karo|lagao)\\s+" + NAME + "\\s+ko$", "$1$2 ko call karo"},
            {"^(?:evari|evaridi)\\s+missed\\s+calls?(?:\\s+(?:undi|unnayi|vachindi))?$", "who called me"},
            {"^speaker\\s+(?:lo|pe|par)\\s+(?:pettu|daalo|dalo|karo|rakho)$", "put the call on speaker"},
            // messages
            {"^" + TO + "(?:whatsapp\\s+(?:lo|pe|par)\\s+)?" + GREETING + "\\s+(?:message\\s+)?(?:" + SEND + "|cheppu|cheppandi|bolo|bol do)$", "message $1 saying $2"},
            {"^" + NAMES + GREETING + "\\s+(?:message\\s+)?(?:" + SEND + "|cheppu|bolo|bol do)$", "message $1 saying $2"},
            {"^" + TO + "(?:whatsapp\\s+(?:lo\\s+)?)?(?:message|msg)\\s+(?:" + SEND_TE + "|" + CHEY + ")$", "send a message to $1"},
            {"^" + TO + "(?:whatsapp\\s+(?:lo\\s+)?)?(?:message|msg)\\s+(?:" + SEND_TE + "|" + CHEY + "|likho|likh do)\\s+(?:ki\\s+)?(.+?)(?:\\s+ani)?$", "message $1 saying $2"},
            {"^" + TO + "cheppu\\s+(.+?)(?:\\s+ani)?$", "message $1 saying $2"},
            {"^" + TO + "adugu\\s+(.+?)(?:\\s+ani)?$|^" + TO + "(.+?)\\s+(?:ani\\s+)?adugu$", "message $1$3 saying $2$4"},
            {"^inform\\s+(?:my\\s+)?" + "([a-z]+)\\s+(?:that\\s+)?(i|we|the|my|about)\\s+(.+)$", "message $1 saying $2 $3"},
            {"^say\\s+" + GREETING + "\\s+to\\s+" + NAME + "(?:\\s+on\\s+whatsapp)?$", "message $2 saying $1"},
            {"^(?:kotha|new)\\s+messages?\\s+(?:unnaya|vachaya|emaina unnaya)$|^whatsapp\\s+lo\\s+(?:emi|em)\\s+messages?\\s+(?:vachayi|unnayi)$", "who messaged me"},
            {"^read\\s+(?:the\\s+)?last\\s+message$", "read my last message"},
            // money: Jarvis says it never sends any
            {"^" + TO + "(\\d+)\\s*(?:rs|rupees|rupaye|rupay|rupayalu|rupaya)?\\s+(?:" + SEND + "|transfer " + DO + ")$", "send $2 to $1"},
            {"^" + TO + "(?:[a-z]+\\s+){1,3}(?:rupees|rupaye|rupay|rupayalu|rupaya)\\s+(?:" + SEND + "|transfer " + DO + ")$", "send money to $1"},
            // alarms
            {"^(?:set\\s+)?(?:an?\\s+)?alarm\\s+(?:for|on)\\s+(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\s+(?:at\\s+)?(" + CLOCK + "\\s*(?:am|pm)?)$", "set an alarm at $2 every $1"},
            {"^(?:set\\s+(?:an?\\s+)?)?(?:midnight|12\\s*am)\\s+alarm$", "set an alarm for 12 am"},
            // reminders
            {"^(?:ee roju|aaj ke|aaj)\\s+reminders?(?:\\s+(?:enti|cheppu|batao|kya hain|kya hai))?$|^what\\s+reminders?\\s+do\\s+i\\s+have(?:\\s+(?:today|tomorrow))?$", "what are my reminders"},
            // phone
            {"^(volume|sound|awaaz|brightness|screen brightness)\\s+(?:konchem\\s+|koncham\\s+|thoda\\s+|thodi\\s+)?(?:taggichu|taggchu|tagginchu|thagginchu|thaggichu|kam " + KARO + ")$", "$1 down"},
            {"^silent\\s+(?:nundi|se)\\s+(?:teeyi|teesey|hatao|hata do)$", "silent mode off"},
            {"^(?:phone\\s+)?(?:ram|memory)\\s+(?:kitni|kitna|entha|enta)(?:\\s+(?:hai|undi|bacha hai|khali hai))?$", "how much ram is free"},
            {"^phone\\s+(?:kitna\\s+charge\\s+hai|ki\\s+charge\\s+entha\\s+undi|charge\\s+entha\\s+undi|mein kitni battery hai)$", "how much battery"},
            {"^phone\\s+storage(?:\\s+(?:check\\s+" + DO + "|entha undi|kitna hai))?$", "how much storage is left"},
            {"^(?:back|venakki)\\s+(?:ki\\s+)?vellu$", "go back"},
            {"^(?:naa\\s+)?notes?\\s+(?:chupinchu|dikhao|chaduvu|padho)$", "read my notes"},
            {"^photos?\\s+(?:chupinchu|dikhao)$", "open gallery"},
            {"^([a-z]+(?:\\s[a-z]+)?)\\s+(?:kholna|kholdo|khol dena|kholiye)$", "open $1"},
            {"^(?:(?:screen|display)\\s+(?:timeout|time out|off time)\\s+(?:ko\\s+)?(?:thoda\\s+|konchem\\s+|koncham\\s+)?" + MORE + "|(?:increase|extend|raise)\\s+(?:the\\s+|my\\s+)?(?:screen|display)\\s+(?:timeout|time out|off time))$", "screen timeout up"},
            {"^(?:(?:screen|display)\\s+(?:timeout|time out|off time)\\s+(?:ko\\s+)?(?:thoda\\s+|konchem\\s+|koncham\\s+)?" + LESS + "|(?:reduce|decrease|lower|shorten)\\s+(?:the\\s+|my\\s+)?(?:screen|display)\\s+(?:timeout|time out|off time))$", "screen timeout down"},
            {"^(?:keep|make)\\s+(?:the\\s+|my\\s+)?screen\\s+(?:stay\\s+)?on\\s+(?:for\\s+)?longer$|^(?:the\\s+|my\\s+)?screen\\s+(?:turns|goes)\\s+off\\s+too\\s+(?:soon|fast|quickly|early)$|^screen\\s+(?:bahut\\s+)?jaldi\\s+(?:band|off)\\s+ho\\s+(?:jata|jati|raha|rahi)\\s+hai$|^screen\\s+twaraga\\s+(?:off|aaripotundi|off avutundi|off aipotundi)$", "screen timeout up"},
            {"^dhaa?i\\s+(?:minute|minat)\\s+(?:ka\\s+)?timer(?:\\s+(?:lagao|laga do|set " + DO + "|" + PUT + "))?$|^rendunnara\\s+nimish[a-z]+\\s+timer\\s+" + PUT + "$", "set a timer for 150 seconds"},
            {"^dedh\\s+(?:minute|minat)\\s+(?:ka\\s+)?timer(?:\\s+(?:lagao|laga do|set " + DO + "|" + PUT + "))?$", "set a timer for 90 seconds"},
            // information
            {"^(?:ee roju\\s+|ivala\\s+)?vaarthalu$|^aaj\\s+ki\\s+(?:taaza|taza)\\s+khabar(?:ein)?$", "news today"},
            {"^(?:bayata\\s+)?(?:entha\\s+undi\\s+temperature|temperature\\s+(?:entha undi|entha|kitna hai|kitni hai))$|^bayata\\s+(?:weather|temperature)\\s+(?:ela|entha)\\s+undi$", "what's the temperature"},
            {"^(\\d+)\\s+(?:mein|me|lo|ka)\\s+(\\d+)\\s+percent(?:\\s+(?:kitna|kitna hai|entha|kitna hota hai))?$", "$2 percent of $1"},
            {"^(\\d+)\\s+ka\\s+square\\s+root(?:\\s+(?:kya hai|kitna hai))?$", "square root of $1"},
            {"^(?:entha|enta)\\s+time\\s+(?:ayyindi|aindi)$", "what time is it"},
            {"^calendar\\s+lo\\s+repu\\s+(?:em|emi)\\s+(?:undi|unnayi)$", "what's on my calendar tomorrow"},
            {"^intiki\\s+(?:teesukellu|daari chupinchu|vellali)$", "navigate home"},
            {"^(?!back |repu |kal |nenu |naku )([a-z ]+?)\\s+ki\\s+vellali$|^daari\\s+chupinchu\\s+([a-z ]+?)\\s+ki$", "navigate to $1$2"},
            {"^kisne\\s+(?:mujhe\\s+)?paise\\s+(?:lene|dene)\\s+hain?$", "who owes me money"},
            {"^(?:dhanyavaad|dhanyavad|shukriya|shukriyaa|chala\\s+thanks|bahut\\s+shukriya)$", "thank you"},
            {"^(?:meri\\s+|mera\\s+|mere\\s+|naa\\s+|na\\s+)?" + THING + "\\s+(?:kahan|kaha|kidhar)\\s+(?:hai|hain|rakhi hai|rakha hai|rakhi thi|rakha tha)$", "where is my $1"},
            {"^(?:naa\\s+|na\\s+)?" + THING + "\\s+(.+?)\\s+lo\\s+pett(?:anu|esanu)$", "i kept my $1 in the $2"},
            {"^(?:bas|bass)$", "never mind"},
    };
    /** "naku cheppu", "mujhe …", "repu ki …": words before "ki" or "ko" that are nobody's name. */
    private static final Pattern NOBODY = Pattern.compile("(?:na|naa|nak|naak|nee|ni|me|mee|mujhe|manak|mana|humko|hum|repu|kal|aaj|idi|adi|ee|aa|em|emi|evar|evari|intik|inti|back|home|phone|jarvis|app|time|roju|ippudu|ikkada|akkada"
            + "|aame|ame|atani|atan|aayana|vaadi|vaalla|tana|unko|usko|unhe|isko|kis|kisi|sab|andari|andarik)");
    /** "aame ki message pettu …", "unko call karo": the person of the last call or message ("message him …"). */
    private static final Pattern THEM = Pattern.compile("^(?:(?:aame|ame|atani|atana|aayana|vaadi|vaalla|tana)\\s?(?:ki|ku)|unko|usko|unhe|isko)\\s+(?:message|msg|whatsapp)\\s+(?:" + SEND + "|" + DO + ")\\s+(?:ki\\s+)?(.+?)(?:\\s+ani)?$");
    private static final Pattern[] SURE_P = compile(SURE), SAID_P = compile(SAID);

    private static Pattern[] compile(String[][] rules) {
        Pattern[] p = new Pattern[rules.length];
        for (int i = 0; i < rules.length; i++) p[i] = Pattern.compile(rules[i][0]);
        return p;
    }

    /** The sentence in small Latin letters, without the wake word, polite words and fillers around it. */
    static String plain(String text) {
        String own = TeluguScript.has(text) ? TeluguScript.latin(text) : HindiScript.latin(text);
        String t = VoicePatterns.stripRepeated(VoicePatterns.WAKE_START.matcher(HeardCleanup.tidy(own)).replaceFirst(""), VoiceCommand.POLITE_START);
        return TAIL.matcher(t).replaceFirst("").trim();
    }

    /** "naku", "mujhe", "repu": a word before "ki" or "ko" that names nobody. */
    static boolean nobody(String who) { return NOBODY.matcher(who).matches(); }

    static VoiceCommand fix(String text, VoiceCommand c) { return fix(text, c, LocalDate.now()); }

    static VoiceCommand fix(String text, VoiceCommand c, LocalDate today) {
        if (c == null || text == null || BUSY.get() || SheetWords.TARGET.equals(c.target) || PlaceReminder.TARGET.equals(c.target)) return c; // "every day when i reach office" is no daily 9 o'clock
        boolean telugu = TeluguScript.has(text), hindi = !telugu && HindiScript.has(text);
        String asked = plain(text);
        if (asked.isEmpty()) return c;
        if (Pattern.matches("(?:ani|ka) (?:reply|message|msg)\\b.*", asked)) asked = "ok " + asked; // "ok" went as a filler: "ok ani reply ivvu"
        BUSY.set(true);
        try {
            VoiceCommand often = RemindWords.read(asked, today, s -> { VoiceCommand r = fixedReminder(s, s, today); return r != null ? r : VoiceCommand.parse(s); }); // "every day for 5 days", "every monday until march", "kal se roz 8 baje", "this weekend"
            String repeat = often != null ? null : ChangedMind.reminder(asked); // "naku roju 7 ki yoga gurthu chey", "the daily standup tomorrow at 10"
            if (often == null) often = repeat == null ? ChangedMind.repeats(asked) : fixedReminder(asked, repeat, today);
            if (often != null) return telugu ? TeluguScript.ownWords(text, often) : hindi ? HindiScript.ownWords(text, often) : often;
            VoiceCommand span = RepeatSpan.message(asked, today, s -> { VoiceCommand r = VoiceCommand.parse(s), b = better(s, r, today); return b != null ? b : r; }); // "good morning to amma every day at 7 for 5 days"
            if (span != null) return telugu ? TeluguScript.ownWords(text, span) : hindi ? HindiScript.ownWords(text, span) : span;
            if (!telugu && !hindi) c = Reword16.whole(asked, c); // "message amma skip my gym reminder"
            VoiceCommand v = Framed.fix(asked, c);
            if (v == null && c.type == VoiceCommand.Type.REMINDER_PLAN && MoreRepeats.is(Pattern.replaceFirst(c.target, " .*", ""))) return c; // "the 2nd saturday of every month": read whole
            String hours = v == null ? Reword13.joinedHours(asked) : asked; // "ratri tommidintiki mandulu gurthu chey"
            if (!hours.equals(asked)) {
                VoiceCommand r = VoiceCommand.parse(hours), b = better(hours, r, today);
                VoiceCommand inside = Framed.fix(hours, b != null ? b : r); // "message ravi saying hospital ekkadundi"
                v = inside != null ? inside : b != null ? b : r;
                if (v.type == VoiceCommand.Type.UNKNOWN || v.type == VoiceCommand.Type.SEND_MESSAGE || v.type == VoiceCommand.Type.SMS) v = null; // their own words stay as said
            }
            if (v == null) {
                v = better(asked, c, today);
                VoiceCommand turned = WordOrder.wrong(asked, v != null ? v : c) ? turned(asked, today) : null; // "sunao news", "search karo youtube pe believer"
                if (turned != null) v = turned;
                VoiceCommand words = v == null ? null : Framed.fix(asked, v);
                if (words != null) v = words;
            }
            VoiceCommand read = v == null || v.type == VoiceCommand.Type.UNKNOWN ? c : v;
            if (Reword13.onlyTold(asked, read) || Reword14.compose(asked, read)) return new VoiceCommand(VoiceCommand.Type.UNKNOWN, asked);
            if (v == null || v.type == VoiceCommand.Type.UNKNOWN) return c;
            return telugu ? TeluguScript.ownWords(text, v) : hindi ? HindiScript.ownWords(text, v) : v;
        } finally {
            BUSY.set(false);
        }
    }

    private static VoiceCommand fixedReminder(String asked, String said, LocalDate today) {
        VoiceCommand whole = ChangedMind.repeats(said);
        if (whole != null) return whole;
        VoiceCommand r = VoiceCommand.parse(said), b = better(said, r, today), v = b != null ? b : r;
        if (v.type != VoiceCommand.Type.REMINDER && v.type != VoiceCommand.Type.REMINDER_PLAN) return null;
        String task = ChangedMind.task(asked);
        if (task == null) return v;
        VoiceCommand own = new VoiceCommand(v.type, v.target, task);
        own.when = v.when;
        return own;
    }

    private static VoiceCommand turned(String t, LocalDate today) {
        return WordOrder.read(t, s -> { VoiceCommand r = VoiceCommand.parse(s), b = better(s, r, today); return b != null ? b : r; });
    }

    private static final ThreadLocal<Boolean> DEEP = ReadOnce.mark();

    /** The job in "exam undi repu 5 ki lepu", read like any other sentence, but only one level deep. */
    private static VoiceCommand reason(String t, LocalDate today) {
        DEEP.set(true);
        try {
            return Reword13.withoutReason(t, job -> {
                VoiceCommand r = VoiceCommand.parse(job), b = better(job, r, today);
                return b != null ? b : r;
            });
        } finally {
            DEEP.set(false);
        }
    }

    private static VoiceCommand better(String t, VoiceCommand c, LocalDate today) {
        if (c.type == VoiceCommand.Type.BATTERY && !t.startsWith("battery") && !DEEP.get()) { // "wifi off chey battery takkuva undi"
            VoiceCommand job = reason(t, today);
            if (job != null) return job;
        }
        VoiceCommand worded = Reword14.worded(t, said -> { VoiceCommand often = ChangedMind.repeats(said), r = often != null ? often : VoiceCommand.parse(said), b = better(said, r, today); return b != null ? b : r; });
        if (worded != null) return worded;
        VoiceCommand digits = Reword16.number(t, c, said -> { VoiceCommand r = VoiceCommand.parse(said), b = better(said, r, today); return b != null ? b : r; }); // "call 9876543210 tomorrow at 5"
        if (digits != null) return digits;
        VoiceCommand seek = Seek.parse(t); // "skip 30 seconds", "video 2 minute se chalao", "how much of this video is left"
        if (seek != null) return seek;
        if ((seek = Plans.before(t)) != null || (seek = StopWay.parse(t)) != null || c.type != VoiceCommand.Type.ALARM_CONTROL && (seek = AlarmChange.parse(t)) != null || (seek = TimerByName.parse(t, c)) != null || (seek = TimeApart.parse(t, c.type)) != null || (seek = EventPage.parse(t, today)) != null || (seek = ContactPage.parse(t)) != null) return seek; // "remind me 10 minutes before my meeting", "stop navigation", "change my alarm to 7", "how far behind is london", "cancel my meeting on friday", "edit ravi's contact"
        if ((seek = WeatherWords.parse(t, c, today)) != null && (c.type == VoiceCommand.Type.UNKNOWN || c.type == VoiceCommand.Type.INFO || seek.type != c.type || WeatherAsk.place(c.target) == null && !c.target.isEmpty())) return seek; // "will it rain on sunday", "weather this evening"
        VoiceCommand day = DayPlan.command(t); // "what's my plan for today": the whole day, not only the calendar
        if (day == null) day = CalendarDays.parse(t, today); // "any meetings on friday", "am i free tomorrow at 5"
        if (day != null) return day;
        if (Reword13.wrongName(c) || Reword14.dateAsHour(c)) c = new VoiceCommand(VoiceCommand.Type.UNKNOWN, t);
        String weekly = Reword13.weekly(t, c);
        if (weekly != null) return known(weekly);
        Matcher them = THEM.matcher(t);
        VoiceCommand v = them.matches() ? known("message him " + them.group(1)) : first(t, SURE, SURE_P);
        if (v != null) return v;
        String sure = Reword14.sure(t);
        if (sure == null) sure = Reword15.sure(t);
        if (sure == null) sure = Reword16.sure(t);
        if (sure != null && (v = known(sure)) != null) return v;
        String early = Reword13.before(t); // "5 ki meeting undi 10 minutes mundu gurthu chey"
        VoiceCommand sooner = early == null ? null : known(early);
        if (sooner != null) return sooner;
        String again = Reword13.sure(t, c);
        if (again != null && (v = known(again)) != null) return v;
        // "every month on the 10th", "until I do it": already read whole, never one reminder on the next 10th.
        boolean whole = c.target != null && (c.target.startsWith("monthly:") || c.target.startsWith("yearly:") || c.target.startsWith("moto14:nag") || c.target.equals("moto14:monthly"));
        if (!whole && (v = LaterDay.read(t, c, today.equals(LocalDate.now()) ? java.time.LocalDateTime.now() : today.atStartOfDay())) != null) return v;
        if (!whole && !WHEN_DEEP.get() && (v = sendWhen(t, c, today)) != null) return v; // "priya ko parso good morning bhejna"
        String said = whole ? null : onDate(t, today);
        if (said == null && c.type != VoiceCommand.Type.SEND_LATER) {
            said = sendLater(t);
            String n = said == null ? Reword13.numbers(t) : null; // "ravi ko nau baje good morning bhej do"
            if (n != null) said = sendLater(n);
        }
        if (said != null && (v = known(said)) != null) return v;
        if ((v = withBaje(t, c)) != c) return v;
        if (c.type != VoiceCommand.Type.UNKNOWN) return null;
        if ((v = SendWhen.remindThem(t, today.equals(LocalDate.now()) ? java.time.LocalDateTime.now() : today.atStartOfDay())) != null) return v; // "remind amma to take medicine at 8 pm"
        if ((v = AlarmDays.parse(t)) != null) return v; // "wake me up at 6 from monday to friday"
        if ((said = ReminderPick.said(t)) != null && (v = known(said)) != null) return v.type == VoiceCommand.Type.REMINDER_DELETE && v.message.isEmpty() ? new VoiceCommand(v.type, v.target, ReminderPick.EACH) : v;
        if ((said = AskUnclear.everyWeek(t)) != null && (v = known(said)) != null) return v;
        if ((said = alarm(t)) != null && (v = known(said)) != null) return v;
        if ((said = reminder(t)) != null && (v = known(said)) != null) return v;
        if ((v = first(t, SAID, SAID_P)) != null || (said = Reword13.said(t)) != null && (v = known(said)) != null || (said = Reword14.said(t)) != null && (v = known(said)) != null || (said = Reword15.said(t)) != null && (v = known(said)) != null || (said = Reword16.said(t)) != null && (v = known(said)) != null) return v;
        // Heard a little wrong, or a quarter past: put right, then read again from the start.
        for (String s : new String[]{EndWords.withoutObject(t), Reword14.dayFirst(t, today), Reword13.monthEnd(t, today), Reword13.tellTo(t), Reword13.nameKi(t), Reword13.quarters(t), Reword13.numbers(t), GROUP_IN.matcher(t).find() ? GROUP_IN.matcher(t).replaceAll("$1 ko ") : null, NO_AT.matcher(t).find() ? NO_AT.matcher(t).replaceAll("$1 at $2") : null, Reword13.heard(t), Reword13.verbFirst(t), Reword13.spokenTo(t)}) {
            if (s == null || s.equals(t)) continue;
            VoiceCommand r = VoiceCommand.parse(s), b = better(s, r, today);
            if (b != null && b.type != VoiceCommand.Type.UNKNOWN) return b;
            if (r.type != VoiceCommand.Type.UNKNOWN && r.type != VoiceCommand.Type.OPEN_APP && !Reword13.wrongName(r)) return r;
        }
        String number = NumberWords.digits(t); // "volume yabhai chey", "nuta iravai aidu intu nalugu entha"
        if (number == null && !Spoken.numbers(t).trim().equals(t)) number = Spoken.numbers(t).trim(); // "volume fifty chey"
        if (number != null) {
            VoiceCommand r = VoiceCommand.parse(number), b = r.type == VoiceCommand.Type.UNKNOWN ? better(number, r, today) : r;
            if (b != null && NumberWords.USES.contains(b.type)) return b;
        }
        if (Reword13.negative(t)) return new VoiceCommand(VoiceCommand.Type.CANCEL, "");
        VoiceCommand why = DEEP.get() ? null : reason(t, today);
        if (why != null) return why;
        return turned(t, today); // "weather batao hyderabad ka"
    }

    private static final ThreadLocal<Boolean> WHEN_DEEP = ReadOnce.mark();

    private static VoiceCommand sendWhen(String t, VoiceCommand c, LocalDate today) {
        WHEN_DEEP.set(true);
        try {
            return SendWhen.read(t, c, today.equals(LocalDate.now()) ? java.time.LocalDateTime.now() : today.atStartOfDay(), s -> { VoiceCommand r = VoiceCommand.parse(s), b = better(s, r, today); return b != null ? b : r; });
        } finally {
            WHEN_DEEP.set(false);
        }
    }

    /** "family group lo good morning pettu", "office group mein bhejo": the group it goes to. */
    private static final Pattern GROUP_IN = Pattern.compile("\\b(group|grp)\\s+(?:lo|mein|me|pe|par|ki|ku)\\s+");
    /** "tomorrow 9 am": the "at" people leave out. */
    private static final Pattern NO_AT = Pattern.compile("\\b(today|tomorrow|tonight|(?:mon|tues|wednes|thurs|fri|satur|sun)day)\\s+(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm))\\b");

    private static VoiceCommand first(String t, String[][] rules, Pattern[] patterns) {
        for (int i = 0; i < rules.length; i++) {
            Matcher m = patterns[i].matcher(t);
            if (!m.matches() || rules[i][0].contains(TO) && m.group(1) != null && NOBODY.matcher(m.group(1)).matches()) continue;
            String said = rules[i][1];
            for (int g = 1; g <= m.groupCount(); g++) said = said.replace("$" + g, m.group(g) == null ? "" : m.group(g));
            VoiceCommand v = known(said);
            if (v != null) return v;
        }
        return null;
    }

    private static VoiceCommand known(String said) {
        VoiceCommand v = VoiceCommand.parse(said), dated = LaterDay.read(said, v, java.time.LocalDateTime.now());
        VoiceCommand words = Framed.fix(said, v); // "message ravi saying 9 pm ki call cheyyi" is no call
        if (words != null) return words;
        if (dated != null) return dated; // "on sunday at 8 am" was read as the next 8 am
        return v.type == VoiceCommand.Type.UNKNOWN ? null : withBaje(said, v);
    }

    private static final Pattern SAYING = Pattern.compile("\\ssaying\\s+(.*\\b(?:baje|repu)\\b.*)$");

    /** "message ravi saying 5 baje aaja" lost its "baje" ("5 aaja"): the owner's words go out whole. */
    private static VoiceCommand withBaje(String t, VoiceCommand c) {
        if (c.type != VoiceCommand.Type.SEND_MESSAGE && c.type != VoiceCommand.Type.SEND_LATER && c.type != VoiceCommand.Type.SMS || Pattern.matches("(?i).*\\b(?:baje|repu)\\b.*", c.message)) return c;
        Matcher m = SAYING.matcher(t);
        return m.find() ? VoiceCommand.withMessage(c, m.group(1)) : c;
    }

    // ---------- times ----------

    /** "repu udayam 8 ki" → "tomorrow at 8 am", "saayantram 6 30 ki" → "at 6:30 pm", "7 baje" → "at 7". */
    static String when(String w) {
        Matcher h = Pattern.compile("(\\d{1,2})(?:[: ](\\d{2}))?").matcher(w);
        if (!h.find()) return null;
        int hour = Integer.parseInt(h.group(1));
        if (hour > 23) return null;
        String half = "";
        if (hour <= 12) {
            if (Pattern.matches(".*\\b(?:subah|savere|udayam|poddunna|poddunne)\\b.*", w)) half = " am";
            else if (Pattern.matches(".*\\b(?:shaam|sham|saayantram|sayantram)\\b.*", w)) half = " pm";
            else if (Pattern.matches(".*\\b(?:dopahar|madhyahnam)\\b.*", w)) half = hour == 11 ? " am" : " pm";
            else if (Pattern.matches(".*\\b(?:raat|raatri|ratri)\\b.*", w)) half = hour == 12 || hour < 5 ? " am" : " pm";
        }
        String day = !Pattern.matches("^(?:kal|repu)\\b.*", w) ? "" : "tomorrow ";
        if (!day.isEmpty() && hour == 12 && half.equals(" am")) { day = "tomorrow night "; half = ""; } // "kal raat 12 baje" is the night after tomorrow: see Midnight
        return day + "at " + hour + (h.group(2) == null ? "" : ":" + h.group(2)) + half;
    }

    /** An answer to "when?" in Telugu or Hindi ("repu 9 ki", "kal subah 9 baje") in the parser's words; any other answer as it is. */
    static String whenAnswer(String a) {
        String w = a.matches("^" + WHEN + "$") ? when(a) : null;
        return w == null ? a : w;
    }

    /** The same with what it is about ("repu 9 ki paalu"): "tomorrow at 9 to paalu"; null when it isn't both. */
    static String whenAndWhat(String a) {
        Matcher m = WHEN_WHAT.matcher(a);
        String w = m.matches() ? when(m.group(1)) : null;
        return w == null ? null : w + " to " + m.group(2);
    }
    private static final Pattern WHEN_WHAT = Pattern.compile("^" + WHEN + "\\s+(?!ani$|gurth?u\\b|yaad\\b)(.+?)(?:\\s+ani)?$");

    // ---------- messages for later ----------

    private static final Pattern LATER_EN = Pattern.compile("^((?:today|tomorrow)\\s+at\\s+" + CLOCK + "\\s*(?:am|pm)?)\\s+(?:send|message|text|whatsapp|wish|tell)\\s+([a-z]+)\\s+(?:saying\\s+|that\\s+)?(.+)$");
    private static final Pattern LATER_NAME = Pattern.compile("^" + TO + WHEN + "\\s+(?:message|msg)\\s+" + SEND + "\\s+(?:ki\\s+)?(.+?)(?:\\s+ani)?$");
    /** "ravi ko 9 baje good morning bhejna"; other words keep the time ("ravi ki 9 ki meeting undi ani pampu"). */
    private static final Pattern LATER_WISH = Pattern.compile("^(?:(kal|repu|aaj|ivala)\\s+)?(?!(?:kal|repu|aaj|ivala|subah|udayam|raat|ratri|shaam|sayantram)\\s)" + TO + WHEN + "\\s+(.+?)\\s+(?:ani\\s+)?(?:(?:message|msg)\\s+)?" + SEND + "$");
    private static final Pattern LATER_WISH_ALL = Pattern.compile(LATER_WISH.pattern().replace(TO, NAMES));
    /** "ravi ko shaam 5 baje bolna meeting cancel hai". */
    private static final Pattern LATER_TELL = Pattern.compile("^(?!(?:kal|repu|aaj|ivala|subah|udayam|raat|ratri|shaam|sayantram)\\s)" + TO + WHEN + "\\s+(?:bolna|bol dena|bata dena|batana)\\s+(?:ki\\s+)?(.+)$");
    private static final Pattern LATER_MSG = Pattern.compile("^" + WHEN + "\\s+" + TO + "(?:whatsapp\\s+(?:pe\\s+|par\\s+|lo\\s+)?)?(?:message|msg|whatsapp)\\s+" + SEND + "\\s+(?:ki\\s+)?(.+?)(?:\\s+ani)?$");
    private static final Pattern LATER_LAST = Pattern.compile("^" + TO + "(.+?)\\s+(?:" + SEND_HI + "|pampu|pampinchu|pampandi)\\s+" + WHEN + "$"); // "ravi ko good night bhejo raat 10 baje"
    private static final Pattern LATER_FIRST = Pattern.compile("^" + WHEN + "\\s+" + TO + "(.+?)\\s+" + SEND + "$");
    /** The same two with several names ("kal subah 9 baje amma aur nanna ko message bhejo …"), which were sent at once. */
    private static final Pattern LATER_MSG_ALL = Pattern.compile(LATER_MSG.pattern().replace(TO, NAMES));
    private static final Pattern LATER_FIRST_ALL = Pattern.compile(LATER_FIRST.pattern().replace(TO, NAMES));

    /** A message with its time ("ravi ki saayantram 6 ki message pampu …"): sent then (Jarvis asks first), never at once. */
    static String sendLater(String t) {
        Matcher m = LATER_EN.matcher(t);
        if (m.matches() && !m.group(2).matches("a|an|the|my|me|it|this|that|him|her|them|message|email|mail")) return "schedule a message to " + m.group(2) + " " + m.group(1) + " saying " + m.group(3);
        String who, at, words;
        if ((m = LATER_NAME.matcher(t)).matches()) { who = m.group(1); at = when(m.group(2)); words = m.group(3); }
        else if (((m = LATER_WISH.matcher(t)).matches() || (m = LATER_WISH_ALL.matcher(t)).matches()) && EndsInTime.wish(m.group(4))) { who = m.group(2); at = when(m.group(1) == null ? m.group(3) : m.group(1) + " " + m.group(3)); words = m.group(4); }
        else if ((m = LATER_TELL.matcher(t)).matches()) { who = m.group(1); at = when(m.group(2)); words = m.group(3); }
        else if ((m = LATER_MSG.matcher(t)).matches()) { at = when(m.group(1)); who = m.group(2); words = m.group(3); }
        else if ((m = LATER_MSG_ALL.matcher(t)).matches() || (m = LATER_FIRST_ALL.matcher(t)).matches()) { at = when(m.group(1)); who = m.group(2); words = m.group(3); }
        else if ((m = LATER_LAST.matcher(t)).matches()) { who = m.group(1); words = m.group(2); at = when(m.group(3)); }
        else if ((m = LATER_FIRST.matcher(t)).matches()) { at = when(m.group(1)); who = m.group(2); words = m.group(3); }
        else return null;
        if (at == null || NOBODY.matcher(who).matches() || words.matches("(?:alarm|timer|reminder|message|msg|whatsapp|sms|photo|location|(?:na|naa|meri|my) location|\\d+.*)")) return null;
        return "schedule a message to " + who + " " + at + " saying " + words;
    }

    // ---------- reminders on a date ----------

    private static final String NTH = "(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th)";
    private static final Pattern ON_FIRST = Pattern.compile("^remind me on\\s+" + NTH + "(?:\\s+(at\\s+" + CLOCK + "\\s*(?:am|pm)?))?\\s+(to|about)\\s+(.+)$");
    /** "remind me at 9 am on 5th to pay rent": it rang at the next 9, about "on 5th to pay rent". */
    private static final Pattern ON_SECOND = Pattern.compile("^remind me\\s+(at\\s+" + CLOCK + "\\s*(?:am|pm)?)\\s+on\\s+" + NTH + "\\s+(to|about)\\s+(.+)$");
    private static final Pattern ON_LAST = Pattern.compile("^remind me (to|about)\\s+(.+?)\\s+on\\s+" + NTH + "(?:\\s+(at\\s+" + CLOCK + "\\s*(?:am|pm)?))?$");

    /** "remind me on 28th at 10 am to pay rent": the next 28th, today included. */
    static String onDate(String t, LocalDate today) {
        Matcher m = ON_FIRST.matcher(t);
        String nth, at, conn, what;
        if (m.matches()) { nth = m.group(1); at = m.group(2); conn = m.group(3); what = m.group(4); }
        else if ((m = ON_LAST.matcher(t)).matches()) { nth = m.group(3); at = m.group(4); conn = m.group(1); what = m.group(2); }
        else if ((m = ON_SECOND.matcher(t)).matches()) { nth = m.group(2); at = m.group(1); conn = m.group(3); what = m.group(4); }
        else return null;
        int day = Integer.parseInt(nth);
        if (day < 1 || day > 31) return null;
        LocalDate first = today.withDayOfMonth(1);
        boolean midnight = at != null && at.matches("at 12(?:[:. ]00)?\\s*am");
        boolean over = !midnight && day == today.getDayOfMonth() && today.equals(LocalDate.now()) && over(at); // "on the 31st" said on the 31st, after that time: next month's
        for (int i = 0; i < 12; i++, first = first.plusMonths(1)) {
            if (day > first.lengthOfMonth() || first.withDayOfMonth(day).isBefore(today) || over && first.withDayOfMonth(day).equals(today)) continue;
            LocalDate then = midnight ? Midnight.start(first.withDayOfMonth(day), today) : first.withDayOfMonth(day);
            return "remind me on " + then.getDayOfMonth() + " " + then.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH).toLowerCase(Locale.ROOT)
                    + (at == null ? "" : " " + at) + " " + conn + " " + what;
        }
        return null;
    }

    /** True when this time of today ("at 5 pm"; 9 in the morning when none was said) has passed. */
    private static boolean over(String at) {
        String[] r = Reminders.parse("remind me tomorrow " + (at == null ? "" : at + " ") + "to go");
        return r != null && !java.time.LocalTime.parse(r[0].substring(r[0].indexOf(' ') + 1)).isAfter(java.time.LocalTime.now());
    }

    // ---------- alarms ----------

    private static final String LEPU = "(?:nidra\\s+)?(?:lepu|lepandi|lepava|lepey)";
    private static final Pattern WAKE_TE = Pattern.compile("^(?:nannu\\s+|naku\\s+)?" + WHEN + "\\s+(?:nannu\\s+)?" + LEPU + "$");
    private static final Pattern WAKE_HI = Pattern.compile("^(?:mujhe\\s+)?((?:kal\\s+)?(?:mujhe\\s+)?(?:" + DAYPART + "\\s+)?)(?:jaldi\\s+)?(" + CLOCK + "\\s+(?:baje|pe))\\s+(?:jagao|jaga do|jaga dena|jagana|uthao|utha do|utha dena|uthana)$");
    private static final Pattern ALARM_TE = Pattern.compile("^" + WHEN + "\\s+alarm\\s+" + PUT + "$");
    private static final Pattern DAILY_TE = Pattern.compile("^(?:rojoo|roju|prathi roju|prati roju|daily)\\s+((?:" + DAYPART + "\\s+)?" + CLOCK + "\\s+" + AT + ")\\s+(?:alarm\\s+" + PUT + "|" + LEPU + ")$");
    private static final Pattern DAY_ALARM_TE = Pattern.compile("^" + DAY_TE + "\\s+((?:" + DAYPART + "\\s+)?" + CLOCK + "\\s+" + AT + ")\\s+alarm\\s+" + PUT + "$");
    private static final Pattern OFF_HI = Pattern.compile("^((?:" + DAYPART + "\\s+)?" + CLOCK + "\\s+(?:baje))\\s+(?:ka|wala)\\s+alarm\\s+(?:band|off|cancel|delete)\\s+" + DO + "$|^((?:" + DAYPART + "\\s+)?" + CLOCK + "\\s+(?:baje))\\s+(?:ka|wala)\\s+alarm\\s+(?:hatao|hata do|hata dena)$");

    static String alarm(String t) {
        Matcher m;
        if ((m = WAKE_TE.matcher(t)).matches() || (m = ALARM_TE.matcher(t)).matches()) return alarmAt(when(m.group(1)), "");
        if ((m = WAKE_HI.matcher(t)).matches()) return alarmAt(when(m.group(1).replace("mujhe ", "") + m.group(2)), "");
        if ((m = DAILY_TE.matcher(t)).matches()) return alarmAt(when(m.group(1)), " every day");
        if ((m = DAY_ALARM_TE.matcher(t)).matches()) return alarmAt(when(m.group(2)), " every " + weekday(m.group(1)));
        if ((m = OFF_HI.matcher(t)).matches()) {
            String at = when(m.group(1) != null ? m.group(1) : m.group(2));
            return at == null ? null : "cancel my alarm for " + at.replaceFirst("^at ", "");
        }
        return null;
    }

    private static String alarmAt(String at, String repeat) { return at == null ? null : "set an alarm for " + at.replaceFirst("^(tomorrow )?at ", "") + repeat; }

    private static final String ONE_TIME = CLOCK + "\\s*(?:am|pm)?";
    private static final Pattern TWO_EN = Pattern.compile("^(?:set\\s+)?(?:an?\\s+|two\\s+|2\\s+)?alarms?\\s+(?:for|at)\\s+(" + ONE_TIME + ")\\s+and\\s+(?:for\\s+|at\\s+)?(" + ONE_TIME + ")$");
    private static final Pattern TWO_HI = Pattern.compile("^((?:kal\\s+)?(?:" + DAYPART + "\\s+)?)(" + CLOCK + ")\\s+(?:baje\\s+)?aur\\s+(" + CLOCK + ")\\s+baje\\s+(?:ka|ke|ki)?\\s*alarms?\\s+(?:lagao|laga do|laga dena|set " + DO + ")$");

    /** "set alarm for 6 and 7 am", "subah 6 aur 7 baje ka alarm lagao": one command for each alarm, or null. */
    static java.util.List<String> twoAlarms(String text) {
        String t = VoicePatterns.WAKE_START.matcher(HeardCleanup.tidy(text)).replaceFirst("");
        Matcher m = TWO_EN.matcher(t);
        if (m.matches()) {
            String first = m.group(1), second = m.group(2);
            Matcher half = Pattern.compile("\\s*(am|pm)$").matcher(second);
            if (!first.matches(".*(?:am|pm)$") && half.find()) first += " " + half.group(1); // "6 and 7 am": both in the morning
            return java.util.Arrays.asList("set an alarm for " + first, "set an alarm for " + second);
        }
        if (!(m = TWO_HI.matcher(t)).matches()) return null;
        String a = alarmAt(when(m.group(1) + m.group(2) + " baje"), ""), b = alarmAt(when(m.group(1) + m.group(3) + " baje"), "");
        return a == null || b == null ? null : java.util.Arrays.asList(a, b);
    }

    private static String weekday(String te) {
        return te.startsWith("so") ? "monday" : te.startsWith("m") ? "tuesday" : te.startsWith("b") ? "wednesday" : te.startsWith("g") ? "thursday"
                : te.matches("shuk.*|suk.*") ? "friday" : te.startsWith("s") ? "saturday" : "sunday";
    }

    // ---------- reminders ----------

    private static final Pattern GURTHU_MID = Pattern.compile("^(?:naku\\s+|naaku\\s+)?(rojoo\\s+|prathi roju\\s+)?" + WHEN + "\\s+(?:(.+?)\\s+)?" + GURTHU + "(?:\\s+(.+))?$");
    private static final Pattern GURTHU_LATE = Pattern.compile("^(?:naku\\s+|naaku\\s+)?(.+?)\\s+" + WHEN + "\\s+(?:(.+?)\\s+)?" + GURTHU + "$");
    private static final Pattern YAAD_AT = Pattern.compile("^(?:mujhe\\s+)?" + WHEN + "\\s+(?:mujhe\\s+)?" + YAAD + "$");
    private static final Pattern YAAD_KAL = Pattern.compile("^(?:mujhe\\s+)?kal\\s+(?:mujhe\\s+)?" + YAAD + "\\s+(?:ki\\s+)?(.+)$");
    private static final Pattern PETTU = Pattern.compile("^reminder\\s+(?:lagao|laga do|" + PUT + ")\\s+" + WHEN + "\\s+(.+)$");
    private static final Pattern DONT_FORGET = Pattern.compile("^(?:don't|do not|dont)\\s+forget\\s+to\\s+(remind\\s+me\\s+.+)$");

    static String reminder(String t) {
        Matcher m = GURTHU_MID.matcher(t);
        if (m.matches()) {
            String what = m.group(3) != null ? m.group(3) : m.group(4), at = when(m.group(2));
            if (at == null || m.group(3) != null && m.group(4) != null) return null;
            return "remind me " + (m.group(1) != null ? "every day " : "") + at + (what == null ? "" : " to " + tidy(what));
        }
        if ((m = GURTHU_LATE.matcher(t)).matches()) {
            String at = when(m.group(2));
            return at == null ? null : "remind me " + at + " to " + tidy(m.group(1) + (m.group(3) == null ? "" : " " + m.group(3)));
        }
        if ((m = YAAD_AT.matcher(t)).matches()) { String at = when(m.group(1)); return at == null ? null : "remind me " + at; }
        if ((m = YAAD_KAL.matcher(t)).matches()) return "remind me tomorrow to " + m.group(1);
        if ((m = PETTU.matcher(t)).matches()) { String at = when(m.group(1)); return at == null ? null : "remind me " + at + " to " + tidy(m.group(2)); }
        if ((m = DONT_FORGET.matcher(t)).matches()) return m.group(1);
        return null;
    }

    private static String tidy(String what) { return what.replaceFirst("\\s+(?:ani|undi)$", "").trim(); }
}
