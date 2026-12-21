package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hindi-English ("Hinglish") as the phone's recognizer writes it in Latin letters, turned into the plain English
 * commands {@link VoiceCommand} already understands: "ravi ko call karo" → "call ravi", "kal subah 7 baje alarm
 * laga do" → "set alarm for 7 am tomorrow", "torch band karo" → "turn off torch".
 *
 * Also the times of day in Hindi and Telugu ("subah 7 baje" = 7 am, "sayantram 6" = 6 pm, "raat 9" = 9 pm,
 * "repu"/"kal" = tomorrow), so a time is never read with the wrong half of the day.
 *
 * Whole-sentence rules only, and VoiceCommand only uses the result when it is a command it knows, so an English
 * sentence that was already understood never changes meaning. Plain Java, unit-tested.
 */
final class Hinglish {
    private Hinglish() { }

    /** Strong Hindi words; English look-alikes ("do", "band", "bas", "hai") alone are not enough. */
    private static final Pattern HINDI = Pattern.compile("\\b(?:karo|kardo|kar do|karna|kariye|kijiye|lagao|laga do|lagado|lagana|bhejo|bhej do|bhejdo|kholo|khol do|"
            + "chalao|chala do|bajao|baja do|sunao|suna do|baje|bajey|subah|savere|shaam|sham|raat|dopahar|yaad|kitne|kitna|kitni|kya|hua|chalu|jalao|jala do|bujhao|"
            + "badhao|badha do|ghatao|bujha do|mujhe|muje|usko|unko|unhe|isko|ruko|ruk jao|dhundo|dhoondo|khojo|bolo|bol do|batao|bata do|kaho|keh do|mausam|tareekh|tarikh|roko|rok do|band kar|daal do|dal do|padho|padh do|padh ke|kaise|rasta|agla|agle|pichla|pichle|aaj|kaunsa|konsa|gaana|gaane|"
            + "bachi|milao|mila do|rakho|rakh do|daalo|kheencho|khicho|chahiye|wapas|dobara|phir se|baad|ghanta|ghante|minat|aadha|adha|dedh|saade|sava|paune|dhai|dhaai)\\b|\\b(?:lo|le lo|lelo|le)$");

    static boolean has(String t) { return t != null && HINDI.matcher(t).find(); }

    private static final String DO = "(?:karo|kar do|kardo|kar|kariye|kijiye|karna|kar dena|kar dijiye)";
    /** Words said before "kaise jaun" / "kitna door hai" that are never the place ("main kaise jaun", "aur kitna door hai"). */
    private static final String NOT_A_PLACE = "main|mai|mein|hum|ham|ab|abhi|aur|or|wo|woh|vo|voh|ye|yeh|yah|yaha|yahan|waha|wahan|vaha|vahan|phir|fir|aage|tum|aap|kya|kab|kahan";
    private static final String PUT = "(?:lagao|laga do|lagado|laga dena|lagana|set " + DO + "|rakho|rakh do|kar do|karo)";
    private static final String SEND = "(?:bhejo|bhej do|bhejdo|bhej dena|send " + DO + "|" + DO + ")";
    private static final String TO = "(?:ko|ku|ke liye)";
    private static final String ON = "(?:on|chalu|shuru|start|jalao|jala do|jaladu)(?:\\s+" + DO + ")?";
    private static final String OFF = "(?:off|band|bandh|bujhao|bujha do|stop)(?:\\s+" + DO + ")?";
    private static final String THINGS = "(torch|flashlight|flash light|flash|wifi|wi-fi|bluetooth|hotspot|mobile data|data|location|gps|dnd|do not disturb|airplane mode|flight mode|dark mode|battery saver|nfc)";
    private static final String REMIND = "(?:yaad dilana|yaad dila dena|yaad dilao|yaad dila do|yaad karwana|yaad karana|remind " + DO + ")";

    private static final String[][] NUMBERS = {
            {"ek", "1"}, {"teen", "3"}, {"char", "4"}, {"chaar", "4"}, {"paanch", "5"}, {"panch", "5"}, {"chhe", "6"}, {"chhah", "6"}, {"chah", "6"},
            {"saat", "7"}, {"aath", "8"}, {"nau", "9"}, {"das", "10"}, {"gyarah", "11"}, {"gyara", "11"}, {"barah", "12"}, {"bara", "12"},
            {"pandrah", "15"}, {"bees", "20"}, {"pachees", "25"}, {"tees", "30"}, {"chalees", "40"}, {"pachaas", "50"}, {"pachas", "50"}};
    private static final String UNIT_AFTER = "(?=\\s+(?:baje|bajey|minute|minutes|minat|min|mins|ghanta|ghante|ghanton|second|seconds|sekand|percent|pratishat))";

    /**
     * Times and durations in Hindi or Telugu words → English: "kal subah 7 baje" → "tomorrow 7 am", "saade 6 shaam" →
     * "6:30 pm", "10 minute baad" → "in 10 minutes", "aadha ghanta" → "30 minutes", "repu udayam 7 ki" → "tomorrow 7 am".
     */
    // Compiled once: times() runs on every utterance, so none of its patterns is compiled per call.
    private static final Pattern SPACES = Pattern.compile("\\s+");
    /** "do" and every number word, right before a unit; what they become (digits) is never one of them. */
    private static final Pattern NUMBER_BEFORE_UNIT = Pattern.compile("\\b(do|" + numberWords() + ")" + UNIT_AFTER);
    private static final Pattern HALF_HOUR = Pattern.compile("\\b(?:aadha|adha|half) (?:ghanta|ghante|ganta|hour)\\b");
    private static final Pattern DEDH_HOURS = Pattern.compile("\\bdedh (?:ghanta|ghante|ganta)\\b");
    private static final Pattern DHAI_HOURS = Pattern.compile("\\bdhai (?:ghanta|ghante|ganta)\\b");
    private static final Pattern DEDH_BAJE = Pattern.compile("\\bdedh (?=baje|bajey)");
    private static final Pattern DHAI_BAJE = Pattern.compile("\\b(?:dhai|dhaai|adhai) (?=baje|bajey)");
    private static final Pattern N_MINUTES = Pattern.compile("\\b(\\d+) (?:minute|minat|mint|min|mins|nimishalu|nimishala|nimisham)\\b");
    private static final Pattern N_HOURS = Pattern.compile("\\b(\\d+) (?:ghanta|ghante|ghanton|gantalu|gantala|ganta)\\b");
    private static final Pattern N_SECONDS = Pattern.compile("\\b(\\d+) (?:second|sekand|sekanlu)\\b");
    private static final Pattern AFTER_LENGTH = Pattern.compile("\\b(\\d+ (?:minutes|hours|seconds)) (?:baad|ke baad|mein|me|lo|tarvata|taruvata)\\b");
    private static final Pattern SAADE = Pattern.compile("\\bsaade (\\d{1,2})\\b");
    private static final Pattern SAVA = Pattern.compile("\\bsava (\\d{1,2})\\b");
    private static final Pattern PAUNE = Pattern.compile("\\bpaune (\\d{1,2})\\b");
    private static final String CLOCK = "(\\d{1,2}(?::\\d{2})?)";
    private static final String CLOCK_TAIL = "(?:\\s+(?:baje|bajey|o'clock|oclock|ki|ku|ke|ko|gantalaki|gantalaku|gantaki))?";
    private static final Pattern[] MORNING = dayPartPatterns("(?:subah|savere|subha|morning|udayam|poddunna|podduna|tellavari)");
    private static final Pattern[] NOON = dayPartPatterns("(?:dopahar|dopehar|madhyaham|madhyahnam|afternoon)");
    private static final Pattern[] EVENING = dayPartPatterns("(?:shaam|sham|evening|sayantram|saayantram|sayantaram)");
    private static final Pattern[] NIGHT = dayPartPatterns("(?:raat|rat|night|ratri|raatri|rathri)");
    private static final Pattern ENGLISH_PART = Pattern.compile("\\b" + CLOCK + " (?:in the |at )(morning|afternoon|evening|night)\\b|\\btonight (?:at )?" + CLOCK + "\\b");
    private static final Pattern BAJE = Pattern.compile("\\b(\\d{1,2}(?::\\d{2})?) (?:baje|bajey)\\b");
    private static final Pattern DAY_AFTER = Pattern.compile("\\b(?:parso|parson|parsoon|parsho)\\b(?=.*\\b(?:\\d|am|pm|alarm|remind|reminder|yaad|meeting)\\b)");
    private static final Pattern TOMORROW = Pattern.compile("\\b(?:repu|kal|kaal)\\b(?=.*\\b(?:\\d|am|pm|alarm|remind|reminder|yaad|briefing|meeting)\\b)");
    private static final Pattern TODAY = Pattern.compile("\\b(?:aaj|ivvala|ivala|ee roju)\\b(?=.*\\b(?:\\d|am|pm|alarm|remind|reminder|yaad)\\b)");

    private static String numberWords() {
        StringBuilder b = new StringBuilder();
        for (String[] n : NUMBERS) b.append(b.length() == 0 ? "" : "|").append(n[0]);
        return b.toString();
    }

    private static String numberValue(String w) {
        if (w.equals("do")) return "2";
        for (String[] n : NUMBERS) if (n[0].equals(w)) return n[1];
        return w;
    }

    /** The part of the day before the clock ("subah 7 baje"), then after it ("7 baje subah"). */
    private static Pattern[] dayPartPatterns(String word) {
        return new Pattern[]{Pattern.compile("\\b" + word + "\\s+(?:ke\\s+|ki\\s+|ko\\s+)?" + CLOCK + CLOCK_TAIL + "\\b"),
                Pattern.compile("\\b" + CLOCK + CLOCK_TAIL + "\\s+" + word + "\\b")};
    }

    /**
     * Times and durations in Hindi or Telugu words → English: "kal subah 7 baje" → "tomorrow 7 am", "saade 6 shaam" →
     * "6:30 pm", "10 minute baad" → "in 10 minutes", "aadha ghanta" → "30 minutes", "repu udayam 7 ki" → "tomorrow 7 am".
     */
    static String times(String text) {
        if (text == null) return "";
        String t = " " + SPACES.matcher(text.toLowerCase(Locale.ROOT)).replaceAll(" ").trim() + " ";
        // Number words only right before a unit ("do" alone is English).
        Matcher m = NUMBER_BEFORE_UNIT.matcher(t);
        StringBuffer b = new StringBuffer();
        while (m.find()) m.appendReplacement(b, numberValue(m.group(1)));
        m.appendTail(b); t = b.toString();
        // Durations
        t = HALF_HOUR.matcher(t).replaceAll("30 minutes");
        t = DEDH_HOURS.matcher(t).replaceAll("90 minutes");
        t = DHAI_HOURS.matcher(t).replaceAll("150 minutes");
        t = DEDH_BAJE.matcher(t).replaceAll("1:30 ");
        t = DHAI_BAJE.matcher(t).replaceAll("2:30 ");
        t = N_MINUTES.matcher(t).replaceAll("$1 minutes");
        t = N_HOURS.matcher(t).replaceAll("$1 hours");
        t = N_SECONDS.matcher(t).replaceAll("$1 seconds");
        t = AFTER_LENGTH.matcher(t).replaceAll("in $1");
        // Half and quarter hours: "saade 6" = 6:30, "sava 6" = 6:15, "paune 7" = 6:45.
        m = SAADE.matcher(t); b = new StringBuffer();
        while (m.find()) m.appendReplacement(b, m.group(1) + ":30");
        m.appendTail(b); t = b.toString();
        m = SAVA.matcher(t); b = new StringBuffer();
        while (m.find()) m.appendReplacement(b, m.group(1) + ":15");
        m.appendTail(b); t = b.toString();
        m = PAUNE.matcher(t); b = new StringBuffer();
        while (m.find()) { int h = Integer.parseInt(m.group(1)); m.appendReplacement(b, (h <= 1 ? 12 : h - 1) + ":45"); }
        m.appendTail(b); t = b.toString();
        // Part of the day before or after the clock: "subah 7 baje", "7 baje subah", "sayantram 6 ki".
        t = dayPart(t, MORNING, "am");
        t = dayPart(t, NOON, "noon");
        t = dayPart(t, EVENING, "pm");
        t = dayPart(t, NIGHT, "night");
        // English: "7 in the morning", "6 in the evening", "9 at night", "tonight at 9".
        m = ENGLISH_PART.matcher(t); b = new StringBuffer();
        while (m.find()) {
            String c = m.group(1) != null ? m.group(1) : m.group(3), w = m.group(2) == null ? "night" : m.group(2);
            m.appendReplacement(b, Matcher.quoteReplacement((m.group(3) != null ? "tonight " : "") + withHalf(c, w.equals("morning") ? "am" : w.equals("afternoon") ? "noon" : w.equals("evening") ? "pm" : "night")));
        }
        m.appendTail(b); t = b.toString();
        t = BAJE.matcher(t).replaceAll("$1");
        // Days: "kal" with a time or an alarm word is tomorrow (a command is never about yesterday).
        t = DAY_AFTER.matcher(t).replaceAll("day after tomorrow"); // "parso 4 baje ..." is the day after tomorrow, never two days ago
        t = TOMORROW.matcher(t).replaceAll("tomorrow");
        t = TODAY.matcher(t).replaceAll("today");
        return SPACES.matcher(t).replaceAll(" ").trim();
    }

    /** "subah 7" / "7 baje subah" → "7 am"; noon and night pick the half of the day the hour means there. */
    private static String dayPart(String t, Pattern[] beforeAndAfter, String half) {
        for (Pattern p : beforeAndAfter) {
            Matcher m = p.matcher(t);
            StringBuffer b = new StringBuffer();
            while (m.find()) m.appendReplacement(b, Matcher.quoteReplacement(withHalf(m.group(1), half)));
            m.appendTail(b);
            t = b.toString();
        }
        return t;
    }

    private static String withHalf(String clock, String half) {
        int h = Integer.parseInt(clock.split(":")[0]);
        if (h > 12) return clock; // already 24-hour
        String ampm;
        switch (half) {
            case "am": ampm = "am"; break;
            case "pm": ampm = "pm"; break;
            case "noon": ampm = h >= 7 && h <= 11 ? "am" : "pm"; break; // "dopahar 12" = 12 pm, "dopahar 2" = 2 pm
            default: ampm = h == 12 || h <= 4 ? "am" : "pm"; // night: "raat 9" = 9 pm, "raat 12" = midnight, "raat 2" = 2 am
        }
        return clock + " " + ampm;
    }

    /** Messages keep the user's own words, so these are matched before any time words are changed. */
    private static final Object[][] RAW_RULES = {
            {"^(.+?)\\s+" + TO + "\\s+(?:whatsapp\\s+)?(?:message|msg|text|sms)\\s+" + SEND + "\\s+(?:ki|ke|that|saying)\\s+(.+)$", "send message to $1 saying $2"},
            {"^(.+?)\\s+" + TO + "\\s+(?:whatsapp\\s+)?(?:message|msg|text|sms)\\s+" + SEND + "\\s+(.+)$", "send message to $1 saying $2"},
            {"^(.+?)\\s+" + TO + "\\s+(?:bolo|bol do|boldo|batao|bata do|kaho|keh do|message karo)\\s+(?:ki|ke|that)\\s+(.+)$", "send message to $1 saying $2"},
            {"^(.+?)\\s+" + TO + "\\s+(?:whatsapp\\s+)?(?:message|msg|text)\\s+" + SEND + "$", "send message to $1"},
    };

    /** Rules applied in order; the first that matches the whole (time-normalised) sentence wins. */
    private static final Object[][] RULES = {
            // "stopwatch start karo" starts Jarvis's own stopwatch (FunVoice), not the Clock app
            {"^(?:stop ?watch)\\s+(?:start|chalu|shuru|on)\\s+" + DO + "$", "start the stopwatch"},
            // Calls
            {"^(.+?)\\s+" + TO + "\\s+whatsapp\\s+(?:se\\s+|pe\\s+|par\\s+)?(?:call|phone)\\s+(?:" + DO + "|lagao|laga do|milao|mila do)$", "whatsapp call $1"},
            {"^(.+?)\\s+" + TO + "\\s+whatsapp\\s+(?:se\\s+|pe\\s+|par\\s+)?video\\s+call\\s+(?:" + DO + "|lagao|laga do|milao|mila do)$", "whatsapp video call $1"},
            {"^(?:usko|use|unko|unhe|isko|inko)\\s+(?:call|phone|fone)\\s+(?:" + DO + "|lagao|laga do|milao|mila do)$", "call him"},
            {"^(?:wapas|wapis|back)\\s+(?:call|phone)\\s+(?:" + DO + "|lagao|laga do|milao)$|^call back\\s+" + DO + "$", "call back"},
            {"^(.+?)\\s+" + TO + "\\s+(?:video call)\\s+(?:" + DO + "|lagao|laga do|milao)$", "whatsapp video call $1"},
            {"^(.+?)\\s+" + TO + "\\s+(?:call|phone|fone)\\s+(?:" + DO + "|lagao|laga do|lagado|milao|mila do)$", "call $1"},
            // Songs in an app: "youtube pe believer chalao", "spotify par arijit singh ke gaane bajao"
            {"^(youtube|you tube|spotify|youtube music|jiosaavn|saavn|gaana|wynk)\\s+(?:pe|par|mein|me|main)\\s+(.+?)\\s+(?:ke|ka|ki)\\s+(?:gaane|gane|gaana|gana|songs?)\\s+(?:chalao|chala do|bajao|baja do|lagao|laga do|sunao|suna do|play " + DO + ")$", "play $2 songs on $1"},
            {"^(youtube|you tube|spotify|youtube music|jiosaavn|saavn|gaana|wynk)\\s+(?:pe|par|mein|me|main)\\s+(.+?)\\s+(?:chalao|chala do|bajao|baja do|lagao|laga do|sunao|suna do|play " + DO + ")$", "play $2 on $1"},
            // Alarms, timers, reminders. "alarm snooze karo" snoozes; "alarm band karo" stops it like "turn off my alarm"
            // (before the alarm-set rules, whose PUT has "karo"). No time to cancel: AskMissing asks which.
            {"^(?:alarm|alarm ko)\\s+snooze\\s+" + DO + "$", "snooze the alarm"},
            {"^(?:alarm|alarm ko)\\s+(?:off|band|bandh|stop)\\s+" + DO + "$", "turn off my alarm"},
            // Timers: "timer band karo" stops it; "timer kitna bacha", "timer lo inka entha time undi" asks what's left (TimerLeft).
            {"^(?:timer|timer ko)\\s+(?:(?:off|band|bandh|stop|cancel|khatam)\\s+" + DO + "|roko|rok do|aapu|aapey|aapandi|apu)$", "stop the timer"},
            {"^(?:timer|timer mein|timer me|timer main|timer ka|timer ki)\\s+(?:abhi\\s+|aur\\s+|abhi aur\\s+)?(?:kitna|kitni|kitne)\\s+(?:time\\s+|der\\s+|samay\\s+|minute\\s+|minutes\\s+)?(?:bacha|bachi|bache|baaki|baki)(?:\\s+(?:hai|he|h|hain))?$"
                    + "|^(?:abhi\\s+|aur\\s+)?(?:kitna|kitni)\\s+(?:time|der|samay)\\s+(?:bacha|bachi|baaki|baki)(?:\\s+(?:hai|he|h))?$"
                    + "|^timer\\s*(?:lo|ki|ku)?\\s+(?:inka\\s+)?(?:entha|enta|enni nimishalu|enni minutes)\\s+(?:time\\s+|samayam\\s+)?(?:undi|vundi|migilindi|migilundi|unnayi)$", "how much time is left on the timer"},
            // Auto-rotate: "auto rotate on karo", "rotation band karo", "screen rotation chalu kar do", "auto rotate off cheyyi"
            {"^(?:auto[ -]?rotate|auto[ -]?rotation|screen rotation|screen rotate|rotation|rotate)\\s+" + ON + "$|^(?:auto[ -]?rotate|rotation)\\s+on\\s+(?:cheyyi|chey|cheyandi)$", "turn on auto rotate"},
            {"^(?:auto[ -]?rotate|auto[ -]?rotation|screen rotation|screen rotate|rotation|rotate)\\s+" + OFF + "$|^(?:auto[ -]?rotate|rotation)\\s+off\\s+(?:cheyyi|chey|cheyandi)$", "turn off auto rotate"},
            // Shuffle: "gaane shuffle karo", "shuffle pe chalao", "shuffle band karo", "patalu shuffle cheyyi"
            // Repeat: "yeh gaana repeat karo", "gaana repeat pe lagao", "repeat band karo"
            {"^(?:(?:yeh|ye|is|isi)\\s+)?(?:gaana|gana|gaane|song)\\s+(?:ko\\s+)?(?:repeat|loop)\\s+(?:(?:pe|par|mein|me)\\s+)?(?:" + DO + "|lagao|laga do|chalao|chala do|rakho|rakh do|cheyyi|chey|pettu)$", "repeat this song"},
            {"^(?:repeat|repeat mode)\\s+(?:off|band|bandh|hatao|hata do)(?:\\s+" + DO + ")?$", "repeat off"},
            {"^(?:shuffle|shuffle mode)\\s+(?:off|band|bandh|hatao|hata do)(?:\\s+" + DO + ")?$", "shuffle off"},
            {"^(?:(?:gaane|gane|gaana|gana|songs?|music|playlist|patalu|paatalu)\\s+(?:ko\\s+)?)?shuffle\\s+(?:(?:mein|me|main|pe|par)\\s+)?(?:" + DO + "|on " + DO + "|chalu " + DO + "|chalao|chala do|bajao|baja do|lagao|laga do|cheyyi|chey|cheyandi|pettu)$", "shuffle music"},
            {"^(tomorrow\\s+|today\\s+)?(.+?)\\s+(?:ka\\s+|ki\\s+|ke\\s+liye\\s+|pe\\s+|par\\s+)?alarm\\s+(?:" + PUT + "|pettu|pettandi|pettey|petti|set cheyyi|set chey)$", "set alarm for $2 $1"},
            {"^alarm\\s+" + PUT + "\\s+(tomorrow\\s+)?(.+?)(?:\\s+(?:ka|ki|ke liye|pe|par))?$", "set alarm for $2 $1"},
            // "saade paanch baje ka alarm" (no verb: still an alarm for that time)
            {"^(tomorrow\\s+|today\\s+)?(\\d[\\d: ]*(?:\\s+(?:am|pm))?)\\s+(?:ka|ki|ke liye)\\s+alarm$", "set alarm for $2 $1"},
            // "alarm 6 baje laga do", "alarm kal subah 7 baje ka laga do": the time between "alarm" and the verb.
            {"^alarm\\s+(tomorrow\\s+|today\\s+)?(\\d.*?)(?:\\s+(?:ka|ki|ke liye|pe|par))?\\s+(?:" + PUT + "|pettu|pettandi|set cheyyi|set chey)$", "set alarm for $2 $1"},
            {"^(.+?)\\s+(?:ka|ki|ke liye)\\s+timer\\s+(?:" + PUT + "|chalu " + DO + "|start " + DO + ")$", "set timer for $1"},
            {"^timer\\s+(?:" + PUT + ")\\s+(.+?)(?:\\s+(?:ka|ki|ke liye))?$", "set timer for $1"},
            {"^(in\\s+\\d+\\s+(?:minutes|hours|seconds))\\s+(?:mujhe\\s+|muje\\s+)?(.+?)\\s+(?:ki\\s+|ka\\s+|ke\\s+)?" + REMIND + "$", "remind me $1 to $2"},
            // "5 minute baad yaad dilana paani peena": what to remember after the verb
            {"^(in\\s+\\d+\\s+(?:minutes|hours|seconds))\\s+(?:mujhe\\s+|muje\\s+)?" + REMIND + "\\s+(?:ki\\s+|ke\\s+)?(.+)$", "remind me $1 to $2"},
            {"^(day after tomorrow\\s+|tomorrow\\s+|today\\s+)?(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?)\\s+(?:mujhe\\s+|muje\\s+)?(.+?)\\s+(?:ki\\s+|ka\\s+|ke\\s+)?" + REMIND + "$", "remind me $1at $2 to $3"},
            {"^(?:mujhe\\s+|muje\\s+)?(.+?)\\s+(?:ki\\s+|ka\\s+|ke\\s+)?" + REMIND + "\\s+(in\\s+\\d+\\s+(?:minutes|hours|seconds))$", "remind me $2 to $1"},
            {"^(?:mujhe\\s+|muje\\s+)?(tomorrow\\s+|today\\s+)?(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?)\\s+(?:mujhe\\s+|muje\\s+)?(?:utha dena|utha do|uthana|jaga dena|jaga do|jagana)$", "wake me up at $2 $1"},
            // Switches
            {"^(?:mobile\\s+)?data\\s+" + ON + "$", "turn on mobile data"},
            {"^(?:mobile\\s+)?data\\s+" + OFF + "$", "turn off mobile data"},
            {"^(?:net|internet)\\s+" + ON + "$", "turn on mobile data"},
            {"^(?:net|internet)\\s+" + OFF + "$", "turn off mobile data"},
            {"^(?:the\\s+|my\\s+)?" + THINGS + "\\s+" + ON + "$", "turn on $1"},
            {"^(?:the\\s+|my\\s+)?" + THINGS + "\\s+" + OFF + "$", "turn off $1"},
            {"^(?:thoda\\s+|aur\\s+)?(?:volume|awaaz|awaz|aawaz|aavaaz)\\s+(?:thoda\\s+|aur\\s+|thoda aur\\s+)?(?:badhao|badha do|badhaiye|tez " + DO + "|zyada " + DO + "|jyada " + DO + "|upar " + DO + ")$", "volume up"},
            {"^(?:volume|awaaz|awaz|aawaz|aavaaz)\\s+(?:full|poora|pura|max|maximum)\\s+" + DO + "$", "volume max"},
            // "volume 50 karo", "volume 30 percent pe rakho", "volume zero karo"
            {"^(?:volume|awaaz|awaz|sound)\\s+(\\d{1,3}|zero)\\s*(?:percent|%)?\\s*(?:ki|ku|ka|pe|par|tak|mein)?\\s+(?:" + PUT + "|" + DO + "|pettu|cheyyi|chey)$", "volume $1"},
            // "volume aadha karo", "awaaz half kar do", "brightness aadhi karo": half way
            {"^(?:volume|awaaz|awaz|aawaz|aavaaz|sound)\\s+(?:aadha|adha|aadhi|adhi|half)\\s+(?:" + PUT + "|" + DO + ")$", "volume 50"},
            {"^(?:brightness|roshni)\\s+(?:aadha|adha|aadhi|adhi|half)\\s+(?:" + PUT + "|" + DO + ")$", "set brightness to 50"},
            // "kaunsa gaana chal raha hai", "gaane ka naam batao"; "last notification kya tha"
            {"^(?:ye\\s+|yeh\\s+|abhi\\s+)?(?:kaunsa|kaun sa|konsa|kon sa)\\s+(?:gaana|gana|song)\\s+(?:chal raha hai|chal rha hai|baj raha hai|baj rha hai|hai)$"
                    + "|^(?:ye\\s+|yeh\\s+|is\\s+)?(?:gaane|gane|song)\\s+ka\\s+naam\\s+(?:kya\\s+)?(?:hai|batao|bata do|bolo)$", "what song is this"},
            {"^(?:last|aakhri|akhri|pichla|pichli)\\s+(?:notification|notifiction)\\s+(?:kya|kiska)\\s+(?:tha|thi|hai|aaya|aayi|aaya tha|aayi thi)$"
                    + "|^(?:last|aakhri|akhri|pichla|pichli)\\s+(?:notification|notifiction)\\s+(?:padho|padh do|sunao|suna do|batao|bata do)$", "read my last notification"},
            {"^mute\\s+" + DO + "$", "mute"}, {"^unmute\\s+" + DO + "$", "unmute"},
            {"^(?:thoda\\s+|aur\\s+)?(?:volume|awaaz|awaz|aawaz|aavaaz)\\s+(?:thoda\\s+|aur\\s+|thoda aur\\s+)?(?:kam " + DO + "|ghatao|ghata do|dheere " + DO + "|dheemi " + DO + "|neeche " + DO + ")$", "volume down"},
            {"^(?:volume|awaaz|awaz|aawaz|aavaaz)\\s+(?:band|mute)\\s+" + DO + "$", "mute"},
            {"^(?:brightness|roshni|light)\\s+(?:badhao|badha do|tez " + DO + "|zyada " + DO + "|jyada " + DO + ")$", "brightness up"},
            {"^(?:brightness|roshni|light)\\s+(?:kam " + DO + "|ghatao|ghata do|dheemi " + DO + ")$", "brightness down"},
            {"^(?:phone\\s+|mobile\\s+)?(?:ko\\s+)?(silent|vibrate)\\s+(?:mode\\s+)?(?:pe\\s+|par\\s+|mein\\s+|me\\s+)?(?:" + DO + "|rakho|rakh do|daalo|dal do|daal do)$", "put the phone on $1"},
            {"^(?:phone|mobile|screen)\\s+lock\\s+" + DO + "$|^lock\\s+" + DO + "$", "lock the phone"},
            // Questions
            {"^(?:abhi\\s+)?(?:kya\\s+)?(?:time|samay|waqt|tym)\\s+(?:kya\\s+)?(?:hua|hai|hua hai|ho gaya|ho raha hai)(?:\\s+hai)?$|^kitne\\s+baje\\s+(?:hai|hain|hue|ho gaye)$|^kitna\\s+baja\\s+(?:hai|hua)?$", "what time is it"},
            {"^(?:aaj\\s+)?(?:ki\\s+)?(?:kya\\s+)?(?:date|tareekh|tarikh)\\s+(?:kya\\s+)?hai$|^aaj\\s+(?:kaun\\s+sa|kaunsa|konsa|kon\\s+sa|kaun|kya)\\s+(?:din|date|tareekh|tarikh|vaar|var)\\s+hai$", "what is the date"},
            {"^(?:battery|charge|charging)\\s+(?:kitni|kitna)\\s+(?:hai|bachi hai|bachi|bacha hai)$", "how much battery"},
            {"^(?:aaj\\s+(?:ka\\s+)?)?(?:mausam|weather)\\s+(?:kaisa|kaisi|kya)\\s+(?:hai|rahega|hoga)$", "what's the weather"},
            {"^(?:kal|kaal)\\s+(?:ka\\s+)?(?:mausam|weather)(?:\\s+(?:kaisa|kaisi|kya)\\s+(?:hai|rahega|hoga))?$", "weather tomorrow"},
            {"^camera\\s+(?:on|chalu|start)\\s+" + DO + "$", "open camera"},
            // Apps, music, search, camera
            // Reading messages: "last message padho", "notification padho", "message padh ke sunao" (not a song called that)
            {"^(?:mera\\s+|meri\\s+)?(?:last|aakhri|akhri|latest|naya|nayi)\\s+(?:message|msg)\\s+(?:padho|padh do|padh ke sunao|padhkar sunao|sunao|suna do|batao)$", "read my last message"},
            {"^(?:mere\\s+|meri\\s+)?(?:notifications?|messages?|msg)\\s+(?:padho|padh do|padh ke sunao|padhkar sunao|sunao|suna do)$", "read my notifications"},
            // Directions: "charminar kaise jaye", "charminar ka rasta batao", "airport kitni door hai"
            // "main kaise jaun", "aur kitna door hai": no place named (a word like "main" or "aur" is never the place).
            {"^(?!(?:" + NOT_A_PLACE + ")\\s+(?:kaise|kaisay)\\s)(.+?)\\s+(?:kaise|kaisay)\\s+(?:jaye|jayen|jaaye|jau|jaun|jaana hai|jana hai|pahunche|pahunchu)$|^(.+?)\\s+(?:ka|ki|ke)\\s+(?:rasta|raasta|route|direction|directions)\\s+(?:batao|bata do|dikhao|dikha do)$", "navigate to $1$2"},
            {"^(?!(?:" + NOT_A_PLACE + ")\\s+(?:kitni|kitna)\\s)(.+?)\\s+(?:kitni|kitna)\\s+(?:door|dur|duur)\\s+(?:hai|he)$", "how far is $1"},
            // Music controls: "gaana band karo", "agla gaana", "pichla gaana chalao", "gaana bajao" (not the Gaana app: "gaana app kholo" opens it)
            {"^(?:gaana|gana|gaane|gane|music|song|songs|video)\\s+(?:band|bandh|rok|roko|rok do|pause|stop|ruko)(?:\\s+" + DO + ")?$", "pause"},
            {"^(?:agla|agle|next)\\s+(?:gaana|gana|gaane|gane|song|video|track)(?:\\s+(?:chalao|chala do|bajao|baja do|lagao|laga do|sunao|suna do|play " + DO + "))?$"
                    + "|^(?:gaana|gana|song|video)\\s+(?:next|aage|badlo|badal do|change)(?:\\s+" + DO + ")?$", "next song"},
            {"^(?:pichla|pichle|previous|purana)\\s+(?:gaana|gana|gaane|gane|song|video|track)(?:\\s+(?:chalao|chala do|bajao|baja do|lagao|laga do|sunao|suna do|play " + DO + "))?$", "previous song"},
            {"^(?:koi\\s+|ek\\s+)?(?:gaana|gana|gaane|gane|music|songs?)\\s+(?:chalao|chala do|bajao|baja do|lagao|laga do|sunao|suna do|shuru " + DO + "|chalu " + DO + "|play " + DO + "|start " + DO + ")$", "play music"},
            {"^(?:ek\\s+)?(?:screenshot|screen shot)\\s+(?:lo|le lo|lelo|le|le do|lena|kheencho|khicho|khinch do|capture " + DO + "|click " + DO + "|" + DO + ")$", "take a screenshot"},
            {"^(.+?)\\s+(?:ka\\s+|ke\\s+)?(?:gaana|gana|gaane|gane|song|songs)\\s+(?:bajao|baja do|chalao|chala do|lagao|laga do|sunao|suna do|play " + DO + ")$", "play $1 songs"},
            {"^(.+?)\\s+(?:bajao|baja do|sunao|suna do|play " + DO + ")$", "play $1"},
            {"^(.+?)\\s+(?:kholo|khol do|kholdo|open " + DO + "|chalao|chala do|start " + DO + ")$", "open $1"},
            {"^(.+?)\\s+(?:search " + DO + "|dhundo|dhoondo|dhundho|khojo|google " + DO + ")$", "search $1"},
            {"^(?:photo|foto|pic|picture|tasveer)\\s+(?:lo|le lo|kheencho|khicho|khinch do|click " + DO + ")$", "take a photo"},
            {"^(?:selfie)\\s+(?:lo|le lo|kheencho|khicho|click " + DO + ")$", "take a selfie"},
            {"^(?:ruko|ruk jao|bas|bas karo|rehne do|chhodo|chodo|cancel " + DO + ")$", "cancel"},
            {"^(?:phir se|dobara|fir se)\\s+(?:bolo|batao|kaho)$", "repeat"},
    };
    private static final Pattern[] RAW = compile(RAW_RULES), COMPILED = compile(RULES);

    private static Pattern[] compile(Object[][] rules) {
        Pattern[] out = new Pattern[rules.length];
        for (int i = 0; i < rules.length; i++) out[i] = Pattern.compile((String) rules[i][0]);
        return out;
    }

    /** English command for a Hinglish (or Telugu-time) sentence, or the sentence with only its times normalised. */
    static String english(String text) {
        String raw = text == null ? "" : SPACES.matcher(text.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
        String r = Hindi14.rewrite(raw); // whole everyday sentences first: "pehla video chalao" is the first video, not an app
        if (r != null) return r;
        r = apply(RAW, RAW_RULES, raw);
        if (r != null) return r;
        String t = times(raw);
        r = apply(COMPILED, RULES, t);
        // "aaj 5 baje alarm lagao": an alarm is always the next time that comes, so "today" adds nothing (and isn't understood).
        if (r != null) r = r.replaceFirst("^(set alarm for .+?) today$", "$1");
        return r != null ? r : t;
    }

    private static String apply(Pattern[] patterns, Object[][] rules, String t) {
        for (int i = 0; i < patterns.length; i++) {
            Matcher m = patterns[i].matcher(t);
            if (!m.matches()) continue;
            String out = (String) rules[i][1];
            for (int g = m.groupCount(); g >= 1; g--) out = out.replace("$" + g, m.group(g) == null ? "" : m.group(g).trim() + " ");
            return SPACES.matcher(out).replaceAll(" ").trim();
        }
        return null;
    }
}
