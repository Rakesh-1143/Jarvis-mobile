package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * A bare "set an alarm", "set a timer", "remind me" or "wake me up" with no time: Jarvis asks for the missing part
 * and the next answer ("6 30 am", "5 minutes", "at 7 to call amma") completes the command. Pure Java (unit-tested);
 * {@link Conversation} asks and listens the same way it asks "did you say 15 or 50?".
 */
final class AskMissing {
    private AskMissing() {}

    /** REMINDER_WHEN: what to be reminded of was said ("remind me to buy milk"), only the time is missing. */
    enum Kind { ALARM, TIMER, REMINDER, CANCEL_ALARM, LOCATION, NOTE, PLACE, REMINDER_WHEN }

    private static final String END = "(?: (?:please|pls|plz|jarvis|boss|na|yaar|ji))*$";
    private static final Pattern ALARM = Pattern.compile("^(?:(?:please|jarvis|hey jarvis) )*(?:(?:can you |could you )?(?:set|put|create|make|add|start)(?: me)? (?:an? |the |my )?(?:new )?alarm(?: for tomorrow(?: morning)?)?|alarm (?:laga ?do|laga dena|lagao|laga dijiye|set karo|set kar do|lagana hai|pettu|pettandi|set cheyi|set cheyyi|set chey)|(?:ek )?alarm laga ?do|wake me(?: up)?(?: tomorrow)?(?: morning)?|mujhe utha (?:dena|do)|(?:i need|i want) (?:an? )?alarm|i want to set an alarm|(?:mujhe |muje )?(?:ek )?alarm (?:lagana hai|set karna hai|chahiye))(?: for(?: me)?)?" + END);
    private static final Pattern TIMER = Pattern.compile("^(?:(?:please|jarvis|hey jarvis) )*(?:(?:can you |could you )?(?:set|put|create|make|add|start)(?: me)? (?:an? |the |my )?(?:new )?(?:countdown )?timer|timer (?:set karo|set kar do|laga ?do|laga dena|lagao|chalu karo|start karo|lagana hai|pettu|pettandi|set cheyi|set chey|start cheyi)|(?:ek )?timer laga ?do|(?:i need|i want) (?:an? )?timer|i want to set a timer|(?:mujhe |muje )?(?:ek )?timer (?:set karna hai|chahiye))(?: for(?: me)?)?" + END);
    private static final Pattern REMINDER = Pattern.compile("^(?:(?:please|jarvis|hey jarvis) )*(?:remind me|(?:can you |could you )?(?:set|create|make|add)(?: me)? (?:an? |the |my )?(?:new )?reminder|reminder (?:set karo|set kar do|laga ?do|laga dena|lagao|pettu|set cheyi)|(?:mujhe |muje )?yaad dila ?(?:dena|do|na|o)|(?:naa?ku )?gurth?u (?:cheyi|cheyyi|chey|cheyandi))(?: (?:to|about|for|of|that|for me))?" + END);

    /**
     * "cancel the alarm", "delete my alarm", "alarm cancel karo", "alarm hatao", "alarm teeseyi": which alarm is not said,
     * and cancelling needs its time. Jarvis asks "Which alarm?" and never guesses (and never cancels them all).
     */
    private static final Pattern CANCEL_ALARM = Pattern.compile("^(?:(?:please|jarvis|hey jarvis) )*(?:(?:can you |could you )?(?:cancel|delete|remove|clear|skip)(?: (?:the|my|that|an?))?(?: (?:tomorrow's|tomorrows|today's|todays|next|morning|tomorrow morning's|upcoming))? alarm(?: (?:for )?tomorrow)?"
            + "|(?:mera |my |the |kal ka |kal wala |kal vala |subah ka |subah wala |subah vala |shaam ka |shaam wala |raat ka |raat wala |repu |poddunna )?alarm (?:cancel|delete|remove|hatao|hata do|hata dijiye|nikalo|nikal do|mitao|mita do|teeseyi|teesey|teeseyandi|teesesey|teeseyyi|cancel cheyyi|cancel chey|delete cheyyi|delete chey)"
            + "(?: (?:karo|kar do|kardo|kar dijiye|kijiye|cheyyi|chey|cheyandi))?)" + END);
    /** "share my location", "location bhejo", "naa location pampu": nobody named, so Jarvis asks who gets it. */
    private static final Pattern LOCATION = Pattern.compile("^(?:(?:please|jarvis|hey jarvis) )*(?:(?:can you |could you )?(?:share|send)(?: (?:my|the))?(?: (?:live|current))? location"
            + "|(?:mera |meri |apna |apni |naa |na )?(?:live |current )?location (?:bhejo|bhej do|bhejdo|share karo|share kar do|send karo|pampu|pampandi|share cheyi|share chey|send cheyi))" + END);
    /** "take a note", "note banao", "ek note likho", "note raasko": nothing to write yet, so Jarvis asks what. */
    private static final Pattern NOTE = Pattern.compile("^(?:(?:please|jarvis|hey jarvis) )*(?:(?:can you |could you )?(?:take|make|write|create|add)(?: me)? (?:an? |the )?(?:new |quick )?note"
            + "|(?:ek |oka |a )?(?:new )?note (?:banao|bana do|banado|likho|likh do|likhdo|lo|le lo|raasko|rasko|raayi|rayi|raasuko|rasuko|cheyi|chey|pettu))" + END);

    /** "navigate", "show me the way", "start navigation", "rasta dikhao", "take me there": no place said, so Jarvis asks where. */
    private static final Pattern PLACE = Pattern.compile("^(?:(?:please|jarvis|hey jarvis) )*(?:(?:can you |could you )?(?:navigate|start navigation|start (?:the )?navigation|open navigation|start directions"
            + "|(?:show|give|tell)(?: me)? (?:the )?(?:way|route|directions|rasta|raasta)|(?:get|find)(?: me)? (?:the )?(?:directions|route)|directions|navigation|take me there|navigate there|lead the way"
            + "|(?:navigation|directions) (?:start karo|start kar do|chalu karo|chalu kar do|shuru karo|on karo)|(?:rasta|raasta) (?:dikhao|dikha do|batao|bata do)))" + END);

    /** No to "what should I write?": the note is not taken ("nahin", "mat likho", "kuch nahi", "chhodo"). */
    private static final String NOTE_NO = "(?:no|nahi|nahin|nai|nope|nothing|kuch nahi|kuchh nahi|kuch bhi nahi|cancel|stop|rehne do|chhodo|chodo|jane do|jaane do"
            + "|mat likho|mat karo|vaddu|leave it|forget it|never mind|nevermind)(?: (?:yaar|boss|jarvis|please))?";
    /** Nobody, said other ways, after "who should get your location?". */
    private static final String NO_ONE = "(?:none|no one|noone|nobody|koi nahi|koi bhi nahi|kisi ko nahi|kisi ko bhi nahi|kisi ko mat|kisiko nahi|evariki vaddu|evariki ledu)(?: .*)?";

    /** An answer to "who?": one to three plain words, without "to", "with", "ko" or "ki". */
    private static final Pattern WHO = Pattern.compile("^(?:(?:send it |share it |send |share )?(?:to|with) )?([a-z]+(?: [a-z]+){0,2}?)(?: (?:ko|ki|ku|kosam|ke saath|ke sath))?$");

    /** "this one", "the ringing one": the alarm that is ringing now, which "stop the alarm" turns off. */
    private static final Pattern RINGING = Pattern.compile("^(?:(?:this|that|the) (?:one|ringing one|ringing alarm|one ringing)|ringing one|(?:the one )?(?:that's |that is |which is )?ringing(?: now)?|stop it|yeh wala|ye wala|idi)$");

    /** The command that is missing its time, or null when the sentence is not such a bare command. */
    static Kind bare(String heard) {
        if (heard == null) return null;
        heard = latin(heard); // "అలారం పెట్టు" is "alarm pettu"
        String t = clean(heard);
        if (t.isEmpty()) return null;
        if (ALARM.matcher(t).matches()) return Kind.ALARM;
        if (TIMER.matcher(t).matches()) return Kind.TIMER;
        if (REMINDER.matcher(t).matches()) return Kind.REMINDER;
        if (CANCEL_ALARM.matcher(t).matches()) return Kind.CANCEL_ALARM;
        if (LOCATION.matcher(t).matches()) return Kind.LOCATION;
        if (NOTE.matcher(t).matches()) return Kind.NOTE;
        if (PLACE.matcher(t).matches()) return Kind.PLACE;
        if (what(t) != null) return Kind.REMINDER_WHEN;
        return null;
    }

    /** {connecting word, what to be reminded of} for a reminder said without its time, or null (see {@link ReminderWhen}). */
    static String[] what(String t) { return ReminderWhen.what(t); }

    /** What Jarvis asks for the missing part. */
    static String question(Kind k) {
        switch (k) {
            case ALARM: return "What time should I set the alarm for, Boss?";
            case TIMER: return "For how long, Boss?";
            case CANCEL_ALARM: return "Which alarm, Boss? Say the time.";
            case LOCATION: return "Who should I send your location to, Boss?";
            case NOTE: return "What should I write in the note, Boss?";
            case PLACE: return "Where to, Boss?";
            case REMINDER_WHEN: return "When should I remind you, Boss?";
            default: return "When should I remind you, and what about?";
        }
    }

    /** "Cancel my alarm" with an alarm waiting on the phone ("5:30 AM tomorrow"): that one is named, and yes is enough. */
    static String thatAlarm(String next) { return "Turn off your " + next.replaceFirst("^(\\S+ [AP]M) (.*)$", "$1 alarm $2") + ", Boss? For another one, say its time."; }

    /** Yes to {@link #thatAlarm}: its time ("5:30 am") cancelled; any other answer null, and {@link #complete} reads it. */
    static String thatOne(String next, String answer) { return AnswerYesNo.read(answer) == AnswerYesNo.Answer.YES ? cancelAlarm(next) : null; }

    /**
     * The whole command made from the bare one and the owner's answer: "6 30 am" after an alarm gives
     * "set an alarm for 6 30 am". Null when the answer is empty or itself another bare command (no second question).
     */
    static String complete(Kind k, String answer) { return complete(k, null, answer); }

    /**
     * As {@link #complete(Kind, String)}; {@code heard} is the bare command itself, which a reminder that only lacks
     * its time ("remind me to buy milk") needs: "at 5 pm" then gives "remind me at 5 pm to buy milk".
     */
    static String complete(Kind k, String heard, String answer) {
        if (k == Kind.REMINDER_WHEN) return ReminderWhen.complete(heard == null ? null : what(clean(heard)), answer == null ? null : clean(answer));
        if (k == null || answer == null) return null;
        String a = clean(answer);
        if (a.isEmpty() || bare(a) != null) return null;
        if (k == Kind.CANCEL_ALARM) return cancelAlarm(a);
        if (k == Kind.PLACE) return place(a);
        if (k == Kind.NOTE) return a.matches(NOTE_NO) ? null : "take a note " + a.replaceFirst("^(?:write|likho|note) ", "");
        if (k == Kind.LOCATION) {
            // "nahin", "mat bhejo", "koi nahi", "wait", "call rahul": a no or another command, never a person to send it to.
            java.util.regex.Matcher m = WHO.matcher(a);
            if (!m.matches() || m.group(1).matches("(?:no|nahi|nobody|nothing|cancel|stop|leave it|rehne do|vaddu)(?: .*)?") || a.matches(NO_ONE)) return null;
            if (AnswerYesNo.read(a) == AnswerYesNo.Answer.NO || VoiceCommand.parse(a).type != VoiceCommand.Type.UNKNOWN) return null;
            return "send my location to " + m.group(1);
        }
        // The owner said the whole thing again ("set an alarm for 6"): use it as it is.
        if (a.startsWith("set ") || a.startsWith("remind me") || a.startsWith("wake me")) return a;
        if (k == Kind.ALARM || k == Kind.TIMER) a = latin(a);
        switch (k) {
            case ALARM:
                if (a.startsWith("in ")) return "set an alarm " + a;
                return "set an alarm for " + a.replaceFirst("^(?:for|at) ", "").replaceFirst(" (?:ki|ku|kii|gantalaki|gantalaku|gantaki)$", ""); // Telugu "6 ki"
            case TIMER:
                a = a.replaceFirst("^(?:for|in) ", "");
                if (VoiceCommand.parse("set a timer for " + a).type == VoiceCommand.Type.TIMER) return "set a timer for " + a;
                int secs = AskUnclear.length(a); // "aidu nimishalu", "aadha ghanta"
                return "set a timer for " + (secs > 0 ? secs + " seconds" : a);
            default:
                // "రేపు 9 కి", "कल 9 बजे": a time, in our letters; anything else keeps the owner's own script.
                String at = Reword12.whenAnswer(latin(a));
                if (!at.equals(latin(a))) return "remind me " + at;
                a = a.replaceFirst("^to (?=[a-z])", ""); // "to buy milk" was asked about for ever
                String both = latin(a).equals(a) ? Reword12.whenAndWhat(a) : null; // "repu 9 ki paalu" lost its time to the words
                if (both != null) return "remind me " + both;
                // "buy milk" to "when, and what about?": the time is still missing, so Jarvis asks only for that next.
                if (what("remind me to " + a) != null) return "remind me to " + a;
                // Telugu "repu 7 ki gym ani" ("… that it's gym") finishes the sentence it was asked for.
                return a.endsWith(" ani") ? a + " gurtu cheyi" : "remind me " + Reword12.whenAnswer(a);
        }
    }

    /**
     * "6 am" after "which alarm?" gives "cancel my alarm for 6 am"; "the ringing one" gives "stop the alarm". Only a
     * command that names one alarm time comes back (never "all", never a guess): anything else is null.
     */
    private static String cancelAlarm(String a) {
        if (RINGING.matcher(a).matches()) return "stop the alarm";
        String cmd = a.matches("^(?:cancel|delete|remove|turn off|disable|switch off) .*") ? a : "cancel my alarm for " + when(a);
        VoiceCommand c = VoiceCommand.parse(cmd);
        return c.type == VoiceCommand.Type.ALARM_CONTROL && c.target.startsWith("cancel:") ? cmd : null;
    }

    /** "the airport", "to mg road", "ghar": "navigate to the airport"; a no, or another command, asks nothing more. */
    private static String place(String a) {
        String p = a.replaceFirst("^(?:take me |navigate |go |directions )?(?:to|till|towards) ", "").replaceFirst(" (?:jana hai|jaana hai|chalo|tak|ko)$", "").trim();
        if (p.isEmpty() || p.matches("(?:no|nahi|nothing|nowhere|cancel|stop|leave it|rehne do|vaddu|never mind|nevermind)(?: .*)?")) return null;
        if (p.matches("(?:ghar|home|mera ghar|my home|my house)")) p = "home";
        else if (otherCommand(a)) return null; // "call rahul" after "where to?": a new command, not a place to drive to
        String cmd = "navigate to " + p;
        return VoiceCommand.parse(cmd).type == VoiceCommand.Type.NAVIGATE ? cmd : null;
    }

    /**
     * An answer that is itself another command ("call rahul", "set an alarm for 6", "open whatsapp", "turn on wifi"),
     * which must not become "navigate to call rahul". A place name reads as nothing, or as a navigation.
     */
    private static boolean otherCommand(String a) {
        VoiceCommand c = VoiceCommand.parse(a);
        if (c.type == VoiceCommand.Type.UNKNOWN || c.type == VoiceCommand.Type.NAVIGATE || c.type == VoiceCommand.Type.MAP_SEARCH) return false; // "nearest petrol pump" is a place
        return c.type != VoiceCommand.Type.OPEN_APP || a.matches("^(?:open|launch|start) .*");
    }

    /** Words around the time in an answer to "which alarm?" that are not the time ("one" only as "the one"/"one at", never the hour "one am"). */
    private static final Pattern AROUND = Pattern.compile("^(?:(?:the|that|my)(?: one)? |(?:alarm|for|at|of|set for|wala|vala) |one (?=(?:for|at|of) ))+|(?: (?:one|wala|wali|waala|vala|alarm|ka|ki|ke|di|dhi|idi|please|boss|o'clock|oclock|o clock|gantala|gantalaki|gantaki|ganta))+$");

    /** "the 6 am one" → "6 am", "6 baje wala" → "6 baje", "the 7 o'clock one" → "7", "6 gantala di" → "6". */
    static String when(String a) { return AROUND.matcher(a).replaceAll("").trim(); }

    private static String latin(String s) { return TeluguScript.has(s) ? TeluguScript.latin(s) : HindiScript.latin(s); }

    private static String clean(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[.,!?।]", " ").replaceAll("\\s+", " ").trim();
    }
}
