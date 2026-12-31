package com.growthos.jarvis;

/**
 * Sixteenth look at a sentence: what the bug lists of the last days still had open. "I have to call priya", "cancel message
 * rahul", and messages whose words went into the name ("message amma skip my gym reminder" was for "amma skip"). Each rule
 * gives a sentence the parser already knows. Plain Java (Reword16Test).
 */
final class Reword16 {
    private Reword16() { }

    /** What a timer is for: food or anything else, never the music, the screen or a camera, whose timers are other jobs. */
    private static final String TIMED = "((?!(?:an?|the|my|new|another|sleep|music|song|screen|camera|photo|selfie|first|second|third|next|last|count ?down|stop)\\b)[a-z]+(?: (?!off\\b)[a-z]+)?)";
    private static final String LONG = "(seconds?|secs?|minutes?|mins?|minat|hours?|hrs?|ghante|ghanta|nimishalu|nimishala|gantalu|gantala|ganta)";

    private static final String AT = "(at \\d{1,2}(?:[: ]\\d{2})?(?: ?(?:am|pm))?)", DAY = "(?:mon|tues|wednes|thurs|fri|satur|sun)day", OFTEN = "(every ?day|daily|each day|every (?:morning|afternoon|evening|night|" + DAY + "))";
    private static final String DO = "((?:turn|switch|put|set|play|stop|open|close|lock|mute|unmute|start|enable|disable|make|increase|decrease|reduce)\\b.+?)", GREETS = "((?:very |wonderful |great |lovely )*(?:happy|merry|good) .+)";
    /** A time said before the job. */
    private static final String FIRST = "((?:(?:today|tomorrow|tonight|(?:on )?(?:this |next )?" + DAY + ") (?:(?:morning|afternoon|evening|night) )?)?at \\d{1,2}(?:[: ]\\d{2})?(?: ?(?:am|pm))?(?: (?:today|tomorrow|tonight))?|(?:in|after) (?:\\d{1,3}|an?|half an) (?:minutes?|mins?|hours?)|(?:tomorrow|tonight|day after tomorrow|(?:on )?" + DAY + ")(?: (?:morning|afternoon|evening|night))?)";

    /** Nothing understood these. */
    private static final WordRules SAID = new WordRules(new String[][]{
            {"^" + FIRST + " (?:please )?((?:whats ?app |video |voice |whats ?app video )?call|phone|ring) (?!me\\b|it\\b)([a-z]+(?: (?!and\\b|then\\b|to\\b)[a-z]+){0,2})$", "$2 $3 $1"}, // "tonight at 9 call ravi"
            {"^" + DO + " " + OFTEN + " " + AT + "$", "$2 $3 $1"}, {"^" + DO + " " + AT + " " + OFTEN + "$", "$3 $2 $1"}, // "turn on dnd every night at 10"
            {"^wish ((?!you\\b|u\\b|me\\b)[a-z]+(?: (?!and\\b|an?\\b|very\\b)[a-z]+)?) (?:an? )?((?:very |wonderful |great |lovely )+(?:happy|merry|good) .+)$", "message $1 saying $2"},
            {"^wish ([a-z]+(?: (?!and\\b)[a-z]+)?(?:,? (?:and |aur )?[a-z]+)?,? (?:and|aur) [a-z]+(?: (?!an?\\b|very\\b|happy\\b|merry\\b|good\\b)[a-z]+)?) (?:an? )?" + GREETS + "$", "message $1 saying $2"},
            {"^i (?:have to|have got to|gotta|must|should|need to|forgot to|was supposed to|am supposed to|was going to) (call|phone|ring|message|text|whatsapp) ((?!me\\b|it\\b|this\\b|that\\b)(?!.*\\b(?:at|on|in|by|before|after|today|tomorrow|tonight|next|later|every|\\d+)\\b)[a-z].*)$", "$1 $2"}, // with a time Jarvis offers a reminder
            {"^(?:cancel|delete|remove|stop) (?:the |that |this |my )?(?:message|msg)$", "cancel the scheduled message"},
            {"^(?:cancel|delete|remove) (?:the |that |my )?(?:message|msg) (?!(?:to|for|from|of|in|about|at|on|saying|this|that)\\b)([a-z]+(?: [a-z]+)?)$", "cancel the message to $1"},
            {"^(?:mera |meri |mere |naa? )?(?:aaj|ivvala|ivala|ee ?roju) (?:ka |ke |ki )?(?:([a-z]+(?: [a-z]+)?) (?:ka |ke |ki |wala )?)?reminder (?:hatao|hata do|mita do|nikal do|teesey|teeseyi|teeseyyi)$", "delete the today $1 reminder"},
            {"^(?:mera |meri |mere |naa? )?(?:kal|repu|repati) (?:ka |ke |ki )?(?:([a-z]+(?: [a-z]+)?) (?:ka |ke |ki |wala )?)?reminder (?:hatao|hata do|mita do|nikal do|teesey|teeseyi|teeseyyi)$", "delete the tomorrow $1 reminder"},
            // "rice cooker timer 15 minutes", "15 minutes ka rice timer lagao": the name comes first, or last
            {"^(?:(?:set|start|put|keep) )?(?:an? |the |my )?" + TIMED + " timer (?:for |of |to )?(\\d{1,3}|[a-z]+) ?" + LONG + "(?: (?:ka |ki )?(?:lagao|laga do|set karo|pettu|pettandi|set chey|set cheyyi))?$", "set a $1 timer for $2 $3"},
            {"^(\\d{1,3}|[a-z]+) ?" + LONG + " (?:ka|ki|ke) " + TIMED + " timer(?: (?:lagao|laga do|set karo|pettu|pettandi|set chey|set cheyyi|chalu karo|start karo))?$", "set a $3 timer for $1 $2"},
            {"^(?:mera|meraa|apna|naa?) ((?:phone|mobile) (?:ko |ni )?(?:silent|vibrate|dnd)\\b.*)$", "$1"}, // "mera phone silent kar dena"
    });

    /** Read as something else: "start countdown timer 5 minutes" looked for an app of that name. */
    private static final WordRules SURE = new WordRules(new String[][]{
            {"^(?:set|start|put|run) (?:an? |the |my )?(?:count ?down|new|quick|short) timer (?:for |of |to )?(\\d{1,3}|[a-z]+) ?" + LONG + "$", "set a timer for $1 $2"},
    });

    static String sure(String t) { return SURE.say(t); }

    static String said(String t) {
        String quiet = ForAWhile.quiet(t); // "phone 1 ghante ke liye silent karo"
        if (quiet == null && NEW_YEAR.matcher(t).matches()) quiet = newYear(java.time.LocalDate.now());
        return quiet != null ? quiet : SAID.say(t);
    }

    /** "how many hours until new year", "how much time is left this year", "new year ki inka entha time undi". */
    private static final Pattern NEW_YEAR = Pattern.compile("^(?:how (?:many (?:more )?(?:hours|minutes|seconds|hours and minutes)|much (?:more )?time|long)(?: (?:is|are))?(?: (?:it|there|left|more|remaining|to go|do we have))*|(?:time|hours|minutes) (?:left|remaining)) (?:for|until|till|to|before|in) (?:the |this )?(?:new year|year)(?:'?s)?(?: (?:20\\d\\d|eve|day|comes|starts|begins|ends))?$"
            + "|^(?:new year|kotha samvatsaram|naya saal|naye saal) ?(?:ki|ku|ke liye|mein|me|ko|aane mein)(?: (?:inka|aur|abhi|still))? (?:entha|enta|enni|kitna|kitne|kitni) (?:time|samayam|samay|sepu|der|gantalu|ghante|hours|minutes|nimishalu)(?: (?:undi|unnayi|hai|hain|baki|baaki|bacha|bache|left|migilindi))*$");

    /** On 31 December it is the time to midnight, on other days the days. */
    static String newYear(java.time.LocalDate today) { return today.getMonthValue() == 12 && today.getDayOfMonth() == 31 ? "how long until midnight" : "how many days until new year"; }

    /** Words that start what is said to somebody, never the end of a name. */
    private static final String STARTS = "(?:skip|bring|buy|call|get|take|make|come|go|pick|drop|check|clean|cook|delete|pause|stop|open|close|start|cancel|finish|submit|pay|wake|eat|drink|order|book|keep|leave|meet|wait|read|write|wash|give|put|turn|switch|charge|feed|lock|iron|move|post|print|remove|return|share|show|sign|sleep"
            + "|study|update|use|visit|walk|watch|wear|collect|complete|send|find|fix|help|forget|remember|see|hear|play|say|try|tell|ask|no|yes|ok|okay|please|sorry|don't)";
    private static final Pattern TOLD = Pattern.compile("^(?:message|msg|text|whatsapp|tell|ask)\\s+(?:to\\s+)?(.+)$"), LAST_VERB = Pattern.compile("^(.+?)\\s+(" + STARTS + ")$");

    /** The same message with every word it lost to the name, or left out ("tell rahul tell me tomorrow" sent "me tomorrow"). Any other command as it is. t = the sentence in small Latin letters. */
    static VoiceCommand whole(String t, VoiceCommand c) {
        if (c == null || c.type != VoiceCommand.Type.SEND_MESSAGE || c.message.isEmpty() || c.target.isEmpty()) return c;
        Matcher told = TOLD.matcher(t);
        String who = c.target.toLowerCase(java.util.Locale.ROOT), words = c.message;
        if (!told.matches() || !told.group(1).startsWith(who + " ")) return c;
        String rest = told.group(1).substring(who.length() + 1);
        if (rest.equals("tell " + words.toLowerCase(java.util.Locale.ROOT))) words = "tell " + words;
        else if (!rest.equals(words.toLowerCase(java.util.Locale.ROOT))) return c; // "ask ravi to call": the words were already changed on purpose
        for (Matcher m = LAST_VERB.matcher(who); m.matches(); m = LAST_VERB.matcher(who)) { who = m.group(1); words = m.group(2) + " " + words; }
        return words.equals(c.message) ? c : VoiceCommand.message(who, words);
    }

    /** "call 9876543210 tomorrow at 5" looked for that whole line in the contacts: read like a name's, a reminder with the number in it. Null when it is a call for now. */
    static VoiceCommand number(String t, VoiceCommand c, java.util.function.Function<String, VoiceCommand> reader) {
        Matcher m = c.type == VoiceCommand.Type.CALL ? ChangedMind.NUMBER.matcher(t) : null;
        if (m == null || !m.find() || m.end() == t.length()) return null;
        VoiceCommand v = reader.apply(t.substring(0, m.start()) + "qznumber" + t.substring(m.end()));
        return v != null && (v.type == VoiceCommand.Type.REMINDER || v.type == VoiceCommand.Type.REMINDER_PLAN) && v.message.contains("qznumber") ? VoiceCommand.withMessage(v, v.message.replace("qznumber", m.group())) : null;
    }
}
