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

    enum Kind { ALARM, TIMER, REMINDER }

    private static final String END = "(?: (?:please|pls|plz|jarvis|boss|na|yaar|ji))*$";
    private static final Pattern ALARM = Pattern.compile("^(?:(?:please|jarvis|hey jarvis) )*(?:(?:can you |could you )?(?:set|put|create|make|add|start)(?: me)? (?:an? |the |my )?(?:new )?alarm|alarm (?:laga ?do|lagao|laga dijiye|set karo|set kar do|lagana hai)|(?:ek )?alarm laga ?do|wake me(?: up)?|mujhe utha (?:dena|do))" + END);
    private static final Pattern TIMER = Pattern.compile("^(?:(?:please|jarvis|hey jarvis) )*(?:(?:can you |could you )?(?:set|put|create|make|add|start)(?: me)? (?:an? |the |my )?(?:new )?timer|timer (?:set karo|set kar do|laga ?do|lagao|chalu karo|start karo|lagana hai)|(?:ek )?timer laga ?do)" + END);
    private static final Pattern REMINDER = Pattern.compile("^(?:(?:please|jarvis|hey jarvis) )*(?:remind me|(?:can you |could you )?(?:set|create|make|add)(?: me)? (?:an? |the |my )?(?:new )?reminder|reminder (?:set karo|set kar do|laga ?do|lagao)|yaad dila ?(?:dena|do))" + END);

    /** The command that is missing its time, or null when the sentence is not such a bare command. */
    static Kind bare(String heard) {
        if (heard == null) return null;
        String t = clean(heard);
        if (t.isEmpty()) return null;
        if (ALARM.matcher(t).matches()) return Kind.ALARM;
        if (TIMER.matcher(t).matches()) return Kind.TIMER;
        if (REMINDER.matcher(t).matches()) return Kind.REMINDER;
        return null;
    }

    /** What Jarvis asks for the missing part. */
    static String question(Kind k) {
        switch (k) {
            case ALARM: return "What time should I set the alarm for, Boss?";
            case TIMER: return "For how long, Boss?";
            default: return "When should I remind you, and what about?";
        }
    }

    /**
     * The whole command made from the bare one and the owner's answer: "6 30 am" after an alarm gives
     * "set an alarm for 6 30 am". Null when the answer is empty or itself another bare command (no second question).
     */
    static String complete(Kind k, String answer) {
        if (k == null || answer == null) return null;
        String a = clean(answer);
        if (a.isEmpty() || bare(a) != null) return null;
        // The owner said the whole thing again ("set an alarm for 6"): use it as it is.
        if (a.startsWith("set ") || a.startsWith("remind me") || a.startsWith("wake me")) return a;
        switch (k) {
            case ALARM:
                if (a.startsWith("in ")) return "set an alarm " + a;
                return "set an alarm for " + a.replaceFirst("^(?:for|at) ", "");
            case TIMER:
                return "set a timer for " + a.replaceFirst("^(?:for|in) ", "");
            default:
                return "remind me " + a;
        }
    }

    private static String clean(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[.,!?।]", " ").replaceAll("\\s+", " ").trim();
    }
}
