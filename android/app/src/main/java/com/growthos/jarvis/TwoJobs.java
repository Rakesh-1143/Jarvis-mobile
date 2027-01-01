package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Several jobs in one sentence without a clear "and" between them, used by {@link MultiTask}:
 * <ul>
 * <li>"set alarms for 6, 6:15 and 6:30", "wake me up at 6 and also at 6 30": an alarm for each time;</li>
 * <li>"remind me at 5 to call ravi and at 6 to go to the gym": two reminders (it was one, with all the words in it);</li>
 * <li>"remind me to take medicine at 8 am and 8 pm every day": the same reminder at each time (the second time was part of the task);</li>
 * <li>"message ravi i'm on the way and share my location with him": the second half was sent as part of the words;</li>
 * <li>"battery entha undi time entha ayindi", "repu 6 gantalaku alarm pettu amma ki good night ani message pampu",
 * "lower the brightness turn on battery saver": two complete jobs, one after the other.</li>
 * </ul>
 * Plain Java (TwoJobsTest).
 */
final class TwoJobs {
    private TwoJobs() { }

    /** The words of each job, or null when the sentence is none of these. t = small letters; whole = how it reads as one job. */
    static List<String> of(String t, VoiceCommand whole) {
        List<String> two = reminders(t);
        if (two == null) two = reminderTimes(t);
        if (two == null) two = ReminderDates.of(t); // "remind me on 5th and 20th to pay the bill"
        if (two == null) two = withLocation(t);
        return two != null ? two : listAndRead(t);
    }

    /** Each part said in a chain, or the whole sentence when it is no chain, once more: two complete jobs may stand in it with nothing between them. */
    static List<String> each(String t, List<String> parts) {
        if (Reword14.onSpeaker(t) != null) return parts; // "call amma turn on the speaker": one job
        if (parts.isEmpty()) { List<String> two = unjoined(t, VoiceCommand.parse(t)); return two == null ? parts : two; }
        List<String> out = new ArrayList<>();
        for (String p : parts) { List<String> two = unjoined(p.trim(), VoiceCommand.parse(p)); if (two == null) out.add(p); else out.addAll(two); }
        return out.size() > MultiTask.MAX ? parts : out;
    }

    // ---------- alarms ----------

    private static final String TIME = "\\d{1,2}(?:[: ]\\d{2})?(?!\\d)\\s*(?:am|pm)?", FILLER = "(?:[,\\s]|\\b(?:and|also|at|for|one|another|again|then|aur|mariyu|baje|ki|ku|ka|ke|gantalaku|gantalaki|o'?clock|bhi|kuda|kooda|inkoti|ek|okati)\\b)";
    private static final String TIMES = "((?:" + FILLER + "*" + TIME + FILLER + "*){2,6})", OFTEN = "((?:\\s*(?:every\\s?day|daily|on\\s+weekdays|every\\s+weekday|tomorrow|tomorrow\\s+morning|every\\s+morning))?)";
    private static final Pattern ALARMS = Pattern.compile("^(?:set|put|keep|make|create|add)?\\s*(?:me\\s+)?(?:(?:two|three|four|five|[2-5]|multiple|some|a\\s+few|an?|the)\\s+)?alarms?\\b" + TIMES + OFTEN + "$|^wake\\s+me(?:\\s+up)?\\b" + TIMES + OFTEN + "$");
    private static final Pattern ALARMS_HI = Pattern.compile("^((?:(?:kal|repu|roz|roju)\\s+)?(?:(?:subah|savere|udayam|poddunna|poddunne|dopahar|shaam|sham|saayantram|sayantram|raat|raatri|ratri)\\s+)?)" + TIMES + "\\s*alarms?\\s+(?:lagao|laga\\s*do|laga\\s+dena|set\\s+karo|set\\s+kar\\s*do|pettu|pettandi|set\\s+chey|set\\s+cheyyi|chey|cheyyi)$");
    private static final Pattern ONE = Pattern.compile("(\\d{1,2})(?:[: ](\\d{2}))?(?!\\d)\\s*(am|pm)?");

    /** One command for each time, or null when fewer than two times are said. */
    static List<String> alarms(String t) {
        if (t.indexOf("alarm") < 0 && t.indexOf("wake") < 0) return null;
        Matcher m = ALARMS.matcher(t);
        boolean native_ = false;
        if (!m.matches()) { if (!(m = ALARMS_HI.matcher(t)).matches()) return null; native_ = true; }
        String times = native_ ? m.group(2) : m.group(1) != null ? m.group(1) : m.group(3), often = native_ ? "" : (m.group(1) != null ? m.group(2) : m.group(4)).trim();
        List<String[]> at = new ArrayList<>();
        for (Matcher o = ONE.matcher(times); o.find(); ) {
            int h = Integer.parseInt(o.group(1)), min = o.group(2) == null ? 0 : Integer.parseInt(o.group(2));
            if (h > 23 || min > 59 || h == 0 && o.group(3) != null) return null;
            at.add(new String[]{h + (min == 0 ? "" : ":" + o.group(2)), o.group(3)});
        }
        if (at.size() < 2) return null;
        // "6, 6:30 and 7 am": all in the morning
        for (int i = at.size() - 2; i >= 0; i--) if (at.get(i)[1] == null) at.get(i)[1] = at.get(i + 1)[1];
        for (int i = 1; i < at.size(); i++) if (at.get(i)[1] == null) at.get(i)[1] = at.get(i - 1)[1];
        List<String> out = new ArrayList<>();
        for (String[] a : at) out.add(native_ ? m.group(1) + a[0].replace(':', ' ') + " baje alarm lagao" : "set an alarm for " + a[0] + (a[1] == null ? "" : " " + a[1]) + (often.isEmpty() ? "" : " " + often));
        for (String s : out) if (VoiceCommand.parse(s).type != VoiceCommand.Type.ALARM) return null;
        return out;
    }

    // ---------- reminders ----------

    private static final String DAY = "(?:today|tomorrow|tonight|(?:on\\s+)?(?:mon|tues|wednes|thurs|fri|satur|sun)day)", AT = "(?:(?:" + DAY + "\\s+)?at\\s+\\d{1,2}(?:[: ]\\d{2})?\\s*(?:am|pm|o'?clock)?(?:\\s+" + DAY + ")?|" + DAY + "|in\\s+\\d{1,3}\\s+(?:minutes?|hours?))";
    private static final Pattern TASK_FIRST = Pattern.compile("^remind\\s+me\\s+to\\s+(.+?)\\s+(" + AT + ")\\s*(?:,|and|then|and\\s+then)\\s+(?:also\\s+)?(?:remind\\s+me\\s+)?(?:to\\s+)?(.+?)\\s+(" + AT + ")$");
    private static final Pattern TIME_FIRST = Pattern.compile("^remind\\s+me\\s+(" + AT + ")\\s+to\\s+(.+?)\\s*(?:,|and|then|and\\s+then)\\s+(?:also\\s+)?(?:remind\\s+me\\s+)?(" + AT + ")\\s+to\\s+(.+)$");
    private static final String CLOCK = "((?:(?:kal|repu|aaj)\\s+)?(?:(?:subah|savere|udayam|poddunna|dopahar|shaam|sham|saayantram|sayantram|raat|raatri|ratri)\\s+)?\\d{1,2}(?:[: ]\\d{2})?\\s+(?:baje|ki|ku|gantalaku|gantalaki))";
    private static final Pattern NATIVE = Pattern.compile("^(?:mujhe\\s+|naaku\\s+|naku\\s+)?" + CLOCK + "\\s+(.+?)\\s+(?:aur|mariyu|ani|and)\\s+" + CLOCK + "\\s+(.+?)\\s+((?:ani\\s+)?(?:yaad\\s+(?:dilana|dilao|dila\\s*do|dila\\s*dena)|gurth?u\\s+(?:chey[a-z]*|chesi|pettu)))$");

    private static final Pattern VERB = Pattern.compile("^(call|phone|ring|message|text|email|pay|buy|get|bring|meet|take|visit|return|check)\\s+\\S.*");

    /** "call ravi at 5 and amma at 6": the second one is "call amma" as well. */
    private static String sameVerb(String first, String second) {
        Matcher m = VERB.matcher(first);
        return !m.matches() || second.indexOf(' ') > 0 || VERB.matcher(second + " it").matches() ? second : m.group(1) + " " + second;
    }

    static List<String> reminders(String t) {
        Matcher m = TASK_FIRST.matcher(t);
        List<String> out = null;
        if (m.matches() && !Pattern.matches(".*\\b(?:the|my|our|his|her|their|this|every|a|an)", m.group(1))) out = Arrays.asList("remind me to " + m.group(1) + " " + m.group(2), "remind me to " + sameVerb(m.group(1), m.group(3)) + " " + m.group(4)); // not "call the monday and tuesday teacher tomorrow at 4"
        else if ((m = TIME_FIRST.matcher(t)).matches()) out = Arrays.asList("remind me " + m.group(1) + " to " + m.group(2), "remind me " + m.group(3) + " to " + m.group(4));
        else if ((m = NATIVE.matcher(t)).matches()) out = Arrays.asList(m.group(1) + " " + m.group(2) + " " + m.group(5), m.group(3) + " " + m.group(4) + " " + m.group(5));
        if (out != null) for (String s : out) { VoiceCommand.Type k = VoiceCommand.parse(s).type; if (k != VoiceCommand.Type.REMINDER && k != VoiceCommand.Type.REMINDER_PLAN) return null; }
        return out;
    }

    private static final String DAY_PART = "(?:subah|savere|udayam|poddunna|poddunne|dopahar|madhyahnam|shaam|sham|saayantram|sayantram|raat|raatri|ratri|morning|afternoon|evening|night)(?:\\s+(?:ko|ki|ku))?";
    private static final String CLOCK_TIME = "(?:at\\s+)?(?:" + DAY_PART + "\\s+(?:at\\s+)?)?\\d{1,2}(?:[: ]\\d{2})?(?!\\d)(?:\\s*(?:am|pm|o'?clock|baje|gantalaku|gantalaki|ki|ku)\\b)?(?:\\s+(?:in\\s+the\\s+(?:morning|afternoon|evening)|at\\s+(?:night|noon)))?";
    private static final Pattern EACH_TIME = Pattern.compile(CLOCK_TIME), SEVERAL_TIMES = Pattern.compile("(?<![a-z\\d])(" + CLOCK_TIME + ")(?:(?:\\s*,\\s*(?:and\\s+)?|\\s+(?:and|aur|mariyu|inka)\\s+(?:also\\s+)?|\\s+(?=" + DAY_PART + "\\s+\\d)|(?<=[ap]m)\\s+(?=\\d{1,2}(?:[: ]\\d{2})?\\s*[ap]m\\b))" + CLOCK_TIME + ")+(?=$|\\s)"); // speech gives no commas: "8 am 2 pm and 8 pm"
    private static final Pattern REMINDS = Pattern.compile("\\b(?:remind(?:er)?|yaad\\s+(?:dila|karwa|karva)[a-z]*|gurth?u\\s+(?:chey|ches|pett)[a-z]*)\\b");
    /** Said to be a time: "at 8", "8 pm", "8 baje", "udayam 8". */
    private static final Pattern MARKED = Pattern.compile("^at\\b|^" + DAY_PART + "|\\b(?:am|pm|o'?clock|baje|gantalaku|gantalaki|ki|ku|morning|afternoon|evening|night|noon)\\b|\\d(?:am|pm)\\b");
    /** What may follow the times in English; "at 5 and 6 people are coming" is one time. */
    private static final Pattern AFTER_TIMES = Pattern.compile("^\\s*(?:$|(?:to|about|that|for|every|each|daily|everyday|today|tomorrow|tonight|on)\\b)");

    /** "remind me to take medicine at 8 am and 8 pm every day", "roz subah 8 baje aur raat 8 baje dawai lene ki yaad dilana": the same reminder at each time, or null. */
    static List<String> reminderTimes(String t) {
        if (!REMINDS.matcher(t).find()) return null;
        t = TIMES_A_DAY.matcher(t).replaceAll("every day");
        boolean english = t.startsWith("remind");
        for (Matcher m = SEVERAL_TIMES.matcher(t); m.find(); ) {
            String before = t.substring(0, m.start()), after = t.substring(m.end());
            if (!MARKED.matcher(m.group(1)).find() || english && !AFTER_TIMES.matcher(after).find()) continue;
            List<String> at = new ArrayList<>(), out = new ArrayList<>();
            for (Matcher o = EACH_TIME.matcher(m.group()); o.find(); ) at.add(o.group().trim());
            if (at.size() > 5) return null;
            if (english) halves(at, DAILY.matcher(t).find());
            for (String a : at) out.add(before + (english && !a.startsWith("at ") ? "at " : "") + a + " " + after);
            return sameTask(out);
        }
        Matcher m = SEVERAL_PARTS.matcher(t); // "tomorrow morning and evening", "subah aur shaam"
        if (!m.find() || t.matches(".*\\d.*")) return null; // "about the evening and morning shift at 5 pm"
        String before = t.substring(0, m.start()), after = t.substring(m.end());
        if (english && !AFTER_TIMES.matcher(after).find()) return null;
        boolean named = !english || NAMED_DAY.matcher(before).find(); // "tomorrow morning"; else "in the morning"
        List<String> out = new ArrayList<>();
        for (Matcher o = ONE_PART.matcher(m.group()); o.find(); ) out.add(before + (named ? "" : o.group().equals("night") ? "at " : "in the ") + o.group() + (english ? "" : hour(o.group())) + " " + after);
        return out.size() > 5 ? null : sameTask(out);
    }

    private static final Pattern TIMES_A_DAY = Pattern.compile("\\b(?:once|twice|thrice|(?:two|three|four|five|[2-5])\\s+times)\\s+(?:a|per|every|each|in\\s+a)\\s+day\\b"), DAILY = Pattern.compile("\\b(?:every\\s?day|daily|each\\s+day)\\b");
    private static final Pattern ONE_PART = Pattern.compile("\\b(?:subah|savere|udayam|poddunna|poddunne|dopahar|madhyahnam|shaam|sham|saayantram|sayantram|raat|raatri|ratri|morning|afternoon|evening|night)\\b");
    private static final Pattern SEVERAL_PARTS = Pattern.compile("\\b(?:in\\s+the\\s+|at\\s+)?" + DAY_PART + "(?:(?:\\s*,\\s*(?:and\\s+)?|\\s+(?:and|aur|mariyu)\\s+|\\s+)(?:in\\s+the\\s+|at\\s+|every\\s+)?" + DAY_PART + ")+\\b(?!\\s+\\d)");
    private static final Pattern NAMED_DAY = Pattern.compile("\\b(?:every|each|today|tomorrow|this|(?:mon|tues|wednes|thurs|fri|satur|sun)day)\\s+$");

    /** "subah" is 8 in the morning, as "tomorrow morning" is. */
    private static String hour(String part) {
        char c = part.startsWith("sub") || part.startsWith("sav") || part.startsWith("u") || part.startsWith("p") ? '8' : part.startsWith("d") || part.startsWith("m") ? '1' : part.startsWith("s") ? '6' : '9';
        return " " + c + (Pattern.matches("subah|savere|dopahar|shaam|sham|raat", part) ? " baje" : " ki");
    }

    /** The sentences when each is a reminder for the same task, else null. */
    static List<String> sameTask(List<String> said) {
        List<String> out = new ArrayList<>();
        Set<String> times = new java.util.HashSet<>();
        String task = null;
        for (String s : said) {
            String one = Pattern.replaceAll(s, "\\s+", " ").trim();
            VoiceCommand v = VoiceCommand.parse(one);
            if (v.type != VoiceCommand.Type.REMINDER && v.type != VoiceCommand.Type.REMINDER_PLAN || task != null && !task.equals(v.message) || !times.add(v.target)) return null;
            task = v.message;
            out.add(one);
        }
        return out;
    }

    /** "8 am, 2 and 8 pm": 2 is in the afternoon; "10, 12 and 4 pm": 10 is in the morning. The times go forward through the day. With no "am" or "pm" at all they stay as said, but every day starts in the morning: "at 8, 2 and 9". */
    private static void halves(List<String> at, boolean daily) {
        int[] half = new int[at.size()], hour = new int[at.size()]; // half: 0 am, 1 pm, -1 not said, 2 said in words
        for (int i = 0; i < half.length; i++) {
            String a = at.get(i);
            Matcher h = ONE.matcher(a);
            hour[i] = h.find() ? Integer.parseInt(h.group(1)) % 12 : 0;
            half[i] = Pattern.matches(".*\\d\\s*am\\b.*", a) ? 0 : Pattern.matches(".*\\d\\s*pm\\b.*", a) ? 1 : Pattern.matches(".*[a-z]{4,}.*", a) ? 2 : -1;
        }
        if (daily && Arrays.stream(half).allMatch(h -> h < 0)) half[0] = put(at, 0, hour[0] >= 5 ? 0 : 1);
        for (int i = half.length - 2; i >= 0; i--) if (half[i] < 0 && (half[i + 1] == 0 || half[i + 1] == 1)) half[i] = put(at, i, hour[i] < hour[i + 1] ? half[i + 1] : 1 - half[i + 1]);
        for (int i = 1; i < half.length; i++) if (half[i] < 0 && (half[i - 1] == 0 || half[i - 1] == 1)) half[i] = put(at, i, hour[i] > hour[i - 1] ? half[i - 1] : 1 - half[i - 1]);
    }

    private static int put(List<String> at, int i, int half) { at.set(i, at.get(i) + (half == 0 ? " am" : " pm")); return half; }

    // ---------- a message, and where I am ----------

    private static final String MINE = "(?:my|the|mera|meri|apni|apna|na|naa)\\s+", WHERE = "(?:live\\s+|current\\s+)?location", THEM = "(?:him|her|them|usko|unko|use|unhe|vadiki|vaadiki|athaniki|ameki|vallaki)";
    private static final Pattern THEN_WHERE = Pattern.compile("^(.+?)\\s+(?:and|aur|mariyu|phir|and\\s+then)\\s+(?:also\\s+)?(?:(?:share|send)\\s+(?:" + THEM + "\\s+)?" + MINE + WHERE + "(?:\\s+(?:with|to)\\s+(?:" + THEM + "|[a-z]+))?(?:\\s+(?:also|too|as\\s+well))?"
            + "|(?:" + THEM + "\\s+)?(?:" + MINE + ")?" + WHERE + "\\s+(?:bhi\\s+|kuda\\s+|kooda\\s+)?(?:bhejo|bhej\\s*do|bhej\\s*dena|bhejna|share\\s+karo|share\\s+kar\\s*do|send\\s+karo|send\\s+kar\\s*do|pampu|pampandi|share\\s+chey[a-z]*|send\\s+chey[a-z]*))$");

    static List<String> withLocation(String t) {
        if (t.indexOf("location") < 0) return null;
        Matcher m = THEN_WHERE.matcher(t);
        if (!m.matches()) return null;
        VoiceCommand v = VoiceCommand.parse(m.group(1));
        if (v.type != VoiceCommand.Type.SEND_MESSAGE || v.target.isEmpty() || v.message.isEmpty() || Reword12.nobody(v.target)) return null;
        return Arrays.asList(m.group(1), "share my location with " + v.target);
    }

    // ---------- a list ----------

    private static final Pattern ADD_READ = Pattern.compile("^((?:add|put)\\s+.+?\\s+(?:to|in|on)\\s+(?:my|the)\\s+(?:[a-z]+\\s+)?list)\\s+and\\s+(?:then\\s+)?(?:read|show|tell)(?:\\s+(?:it|me|the|my|whole|list|out|to|back|again))*$");

    static List<String> listAndRead(String t) {
        Matcher m = ADD_READ.matcher(t);
        VoiceCommand v = m.matches() ? VoiceCommand.parse(m.group(1)) : null;
        return v == null || v.type != VoiceCommand.Type.LIST_ADD ? null : Arrays.asList(m.group(1), "read my " + v.target + " list");
    }

    // ---------- two complete jobs, nothing between them ----------

    /** Jobs and questions without free words in them: they are over when their words are. */
    private static final Set<VoiceCommand.Type> PLAIN = EnumSet.of(VoiceCommand.Type.HOME_DEVICE, VoiceCommand.Type.TOGGLE, VoiceCommand.Type.TORCH, VoiceCommand.Type.VOLUME, VoiceCommand.Type.VOLUME_SET, VoiceCommand.Type.BRIGHTNESS, VoiceCommand.Type.DND, VoiceCommand.Type.RINGER,
            VoiceCommand.Type.ALARM, VoiceCommand.Type.TIMER, VoiceCommand.Type.MEDIA, VoiceCommand.Type.TIME, VoiceCommand.Type.DATE, VoiceCommand.Type.BATTERY, VoiceCommand.Type.WEATHER, VoiceCommand.Type.CALL, VoiceCommand.Type.OPEN_APP, VoiceCommand.Type.ROTATE, VoiceCommand.Type.NEWS);
    private static final Set<VoiceCommand.Type> THEN = EnumSet.of(VoiceCommand.Type.SEND_MESSAGE, VoiceCommand.Type.SEARCH, VoiceCommand.Type.CALL_CONTROL, VoiceCommand.Type.REMINDER, VoiceCommand.Type.REMINDER_PLAN, VoiceCommand.Type.CALENDAR, VoiceCommand.Type.READ_NOTIFICATIONS, VoiceCommand.Type.REMINDER_LIST, VoiceCommand.Type.NEXT_ALARM);
    private static final Pattern STARTS = Pattern.compile("^(?:(?:turn|switch)\\s+(?:on|off|up|down|the)|set|open|close|mute|unmute|pause|lower|raise|increase|decrease|reduce|enable|disable|call|play|start|stop|remind\\s+me|what's|what\\s+is|tell\\s+me|read|message)\\s+\\S");
    private static final Pattern NOT_OVER = Pattern.compile("(?:^|\\s)(?:to|the|a|an|and|or|of|for|in|on|at|with|my|is|are|was|how|that|say|saying|called|named|please|not|don't|never|by|from|if|when|then|i|you|it|before|after|until|about|song|movie|video|no|sorry|nahi|kaadu|kadu|wait|actually|mean|rather|oops|instead)$"), ONLY_VERB = Pattern.compile("^\\S+\\s+(?:karo|kar\\s*do|kardo|karna|kar\\s+dena|chey|cheyyi|cheyi|cheyyandi)$");
    /** Verbs and questions that end a job in Hindi and Telugu. */
    private static final String ENDS = "(?:karo|kar\\s*do|kardo|karna|lagao|laga\\s*do|jalao|jala\\s*do|bujhao|badhao|badha\\s*do|ghatao|kholo|khol\\s*do|chalao|bajao|bhejo|bhej\\s*do|batao|bata\\s*do|sunao|dikhao|hai|chey|cheyyi|cheyi|cheyyandi|pettu|pettandi|penchu|tagginchu|thagginchu|aapu|aapeyi|aapeyyi|teruvu|cheppu|cheppandi|pampu|pampandi|undi|ayindi|enti)";
    private static final Pattern OVER = Pattern.compile("(?:^|\\s)" + ENDS + "$"), GOES_ON = Pattern.compile("^(?:ani|ane|ki|ko|ku|ka|ke|se|lo|mein|me|pe|par|aur|mariyu|and|kya|na|toh?|jab|varaku|tak|baad|tarvata|taruvata|please|now|abhi|ippudu)\\b"), HAS_END = Pattern.compile("(?:^|\\s)" + ENDS + "(?:\\s|$)");

    private static final String TELL = "(?:chey|cheyi|cheyyi|cheyyandi|pampu|pampandi|pampinchu|pettu|cheppu|cheppandi)", MSG = "(?:message|msg|whatsapp|sms|reply)";
    private static final Pattern SAYING_THEN = Pattern.compile("^(\\S+(?:\\s\\S+)?\\s+(?:ki|ku|tho|to)\\s+(?:(?:" + MSG + "\\s+)?" + TELL + "\\s+.+?\\s+ani|.+?\\s+ani\\s+(?:" + MSG + "\\s+)?" + TELL + "))\\s+((?:(?:and|aur|phir|mariyu|inka|then|tarvata|taruvata|tarvatha|taruvatha|aa)\\s+)*)(.+)$");

    /** {the message with its "ani", the job after it}: "ravi ki message chey vastunna ani tarvata amma ki call chey"; null when the rest is no whole job. */
    static List<String> sayingThen(String t) {
        Matcher m = SAYING_THEN.matcher(t);
        if (!m.matches() || VoiceCommand.parse(m.group(1)).type != VoiceCommand.Type.SEND_MESSAGE) return null;
        String rest = m.group(3).trim();
        List<String> more = MultiTask.parts(rest);
        VoiceCommand job = more.isEmpty() ? VoiceCommand.parse(rest) : null;
        if (job != null && (job.loose || !PLAIN.contains(job.type) && !THEN.contains(job.type) && job.type != VoiceCommand.Type.CALL || job.type == VoiceCommand.Type.SEND_MESSAGE && job.message.isEmpty())) return null;
        List<String> out = new ArrayList<>();
        out.add(m.group(1));
        if (more.isEmpty()) out.add(rest); else out.addAll(more);
        return out;
    }

    private static final Pattern QUOTED = Pattern.compile(".*\\sani\\s+(?:(?:message|msg|whatsapp|reply)\\s+)?(?:pampu|pampandi|cheppu|cheppandi|chey|cheyyi|cheyi|pettu|ivvu)$|^(?:(?:message|msg|whatsapp)\\s+)?(?:pampu|pampandi|cheppu|chey|cheyyi|pettu)\\s+.+\\s(?:ki|ku)\\s+.+\\sani$");

    static List<String> unjoined(String t, VoiceCommand whole) {
        if (whole.type == VoiceCommand.Type.AUTOMATION_SAVE || whole.type == VoiceCommand.Type.ROUTINE_SAVE) return null;
        String[] w = t.split(" ");
        if (w.length < 4 || w.length > 30) return null;
        StringBuilder first = new StringBuilder(w[0]);
        for (int i = 1; i < w.length - 1; first.append(' ').append(w[i++])) {
            String a = first.toString(), rest = String.join(" ", Arrays.copyOfRange(w, i, w.length));
            boolean english = i > 1 && STARTS.matcher(rest).find() && !ONLY_VERB.matcher(rest).matches() && !NOT_OVER.matcher(a).find(), other = i > 1 && (OVER.matcher(a).find() || QUOTED.matcher(a).matches()) && !GOES_ON.matcher(rest).find() && HAS_END.matcher(rest).find();
            if (!english && !other) continue;
            VoiceCommand one = VoiceCommand.parse(a);
            boolean quoted = one.type == VoiceCommand.Type.SEND_MESSAGE && QUOTED.matcher(a).matches(); // "… nenu vastunna ani message pampu": their words ended with "ani"
            if (!quoted && !PLAIN.contains(one.type) || one.loose || AskMissing.bare(a) != null) continue;
            List<String> more = MultiTask.parts(rest);
            if (more.isEmpty()) {
                VoiceCommand two = VoiceCommand.parse(rest);
                if (!PLAIN.contains(two.type) && !THEN.contains(two.type) || two.loose) continue;
                if (one.type == VoiceCommand.Type.OPEN_APP && two.type == whole.type) return null; // "open youtube play believer": one job
                more = Arrays.asList(rest);
            }
            List<String> out = new ArrayList<>();
            out.add(a);
            out.addAll(more);
            return out.size() > MultiTask.MAX ? null : out;
        }
        return null;
    }
}
