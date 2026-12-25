package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A reminder said with what but without when: "remind me to buy milk", "remind me about the meeting", "don't let me
 * forget to buy eggs", "mujhe yaad dilana ki doodh lana hai", "doodh lana hai yaad dila dena". Jarvis never guesses a
 * time: {@link AskMissing} asks "When should I remind you, Boss?" and the answer ("at 5 pm", "in 10 minutes",
 * "tomorrow morning", "shaam 6 baje") finishes the reminder. The owner's words for what to be reminded of are kept
 * exactly as said. Pure Java (unit-tested).
 */
final class ReminderWhen {
    private ReminderWhen() { }

    private static final String START = "^(?:(?:please|pls|jarvis|hey jarvis|ok jarvis|okay jarvis|kindly|can you|could you|will you|would you)\\s+)*";
    private static final String END = "(?:\\s+(?:please|pls|plz|jarvis|boss|na|yaar|ji))*$";
    private static final Pattern EN = Pattern.compile(START + "(?:remind me|set (?:me )?(?:a |an )?reminder|(?:create|add|make|put) (?:a |an )?reminder|reminder)\\s+(to|about|of|for|that)\\s+(.+?)" + END);
    private static final Pattern FORGET = Pattern.compile(START + "(?:don't|dont|do not) let me forget\\s+(to\\s+)?(.+?)" + END);
    private static final String YAAD = "(?:yaad\\s+(?:dilana|dilaana|dilao|dila\\s+dena|dila\\s+do|dila\\s+dijiye|dila\\s+dena\\s+mujhe)|reminder\\s+(?:laga\\s+do|lagao|laga\\s+dena|set\\s+karo|set\\s+kar\\s+do))";
    private static final Pattern HI_KI = Pattern.compile(START + "(?:mujhe\\s+|muje\\s+)?" + YAAD + "(?:\\s+(?:ki|ke))?\\s+(.+?)" + END);
    private static final Pattern HI_BEFORE = Pattern.compile(START + "(?:mujhe\\s+|muje\\s+)?(.+?)\\s+" + YAAD + "(?:\\s+mujhe)?" + END);

    private static final Pattern TE_BEFORE = Pattern.compile(START + "(?:naa?ku\\s+)?(.+?)\\s+gurth?u\\s+(?:cheyi|cheyyi|chey|cheyandi|cheyyandi)" + END);

    private static final Pattern TE_FIRST = Pattern.compile(START + "(?:naa?ku\\s+)?gurth?u\\s+(?:cheyi|cheyyi|chey|cheyandi|cheyyandi)\\s+(.+?)" + END);

    /** Words that already say when (or say nothing): such a sentence is not "only the time is missing". */
    private static final Pattern WHEN_SAID = Pattern.compile("\\d|\\b(?:today|tomorrow|tonight|morning|evening|afternoon|night|noon|midnight|o'?clock|minutes?|mins?|hours?|hrs?|seconds?|secs?"
            + "|every|daily|weekly|monthly|later|soon|monday|tuesday|wednesday|thursday|friday|saturday|sunday|weekend|week|month"
            + "|kal|aaj|parso|parson|subah|savere|shaam|sham|raat|dopahar|baje|ghante|ghanta|ghanton|minat|baad|roz|rozana|hafte|mahine|repu|ellundi|roju|udayam|poddunna|madhyahnam|saayantram|sayantram|raatri|ratri|gantalaku|gantala|nimishala|nimishalu|tarvata)\\b");
    private static final Pattern NOTHING = Pattern.compile("^(?:it|this|that|me|mujhe|kuch|something|anything|everything|yaad|ki|to)$");
    private static final Pattern NO = Pattern.compile("^(?:no|nahi|nahin|nothing|cancel|stop|never ?mind|leave it|rehne do|chhodo|vaddu|forget it)(?: .*)?$");

    /** {connecting word ("to", "about", "that", "ki" or "" for Hindi said first), what to be reminded of}, or null. */
    static String[] what(String t) {
        if (t == null || t.isEmpty()) return null;
        String conn, task;
        Matcher m;
        if ((m = EN.matcher(t)).matches()) { conn = m.group(1).matches("to|that") ? m.group(1) : "about"; task = m.group(2); }
        else if ((m = FORGET.matcher(t)).matches()) { conn = m.group(1) != null ? "to" : "about"; task = m.group(2); }
        else if ((m = HI_KI.matcher(t)).matches()) { conn = "ki"; task = m.group(1); }
        else if ((m = HI_BEFORE.matcher(t)).matches()) { conn = ""; task = m.group(1); }
        else if ((m = TE_BEFORE.matcher(t)).matches()) { conn = ""; task = m.group(1); }
        else if ((m = TE_FIRST.matcher(t)).matches()) { conn = ""; task = m.group(1); }
        else return null;
        task = task.trim();
        if (task.isEmpty() || NOTHING.matcher(task).matches() || WHEN_SAID.matcher(task).find() || task.split(" ").length > 12) return null;
        if (task.matches("(?:remind|set|yaad|reminder)\\b.*")) return null;
        return new String[]{conn, task};
    }

    /**
     * The whole reminder made from what was said first and the answer to "when?", or null when the answer gives no time
     * the reminder can be set for (a no, silence, another command).
     */
    static String complete(String[] what, String a) {
        if (what == null || a == null) return null;
        a = a.trim();
        if (a.isEmpty() || NO.matcher(a).matches()) return null;
        String task = what[1];
        // The owner said it all again ("remind me at 5 to buy milk"): use it as it is.
        if (a.startsWith("remind me ") || a.contains("yaad dila")) {
            VoiceCommand whole = VoiceCommand.parse(a);
            if (isReminder(whole) && !whole.message.trim().isEmpty()) return a;
        }
        String when = a.replaceFirst("^remind me\\s+", "").replaceFirst("\\s+(?:please|pls|boss|jarvis)$", "").trim();
        if (when.isEmpty()) return null;
        when = partOfDay(when);
        if (when.matches(".*\\s(?:ki|ku|gantalaku|gantalaki)$")) when = Reword12.whenAnswer(when); // "repu 9 ki"
        // Another command ("call mom at 5", "open youtube", "set an alarm"): not an answer to "when?". Nothing is set,
        // and its words never end up in the reminder ("buy milk call mom").
        if (AskMissing.bare(when) != null || VoiceCommand.parse(when).type != VoiceCommand.Type.UNKNOWN) return null;
        // "10 minutes", "an hour", "half an hour": from now.
        String at = DURATION.matcher(when).matches() ? "in " + when : when.matches("\\d.*") ? "at " + when : when;
        String conn = what[0].matches("to|about|that") ? what[0] : "to";
        String[] english = {"remind me " + when + " " + conn + " " + task, "remind me " + at + " " + conn + " " + task, "remind me " + conn + " " + task + " " + when};
        String[] hindi = {when + " " + task + " yaad dilana", when + " yaad dilana ki " + task};
        boolean hi = what[0].equals("ki") || what[0].isEmpty();
        String[][] order = hi ? new String[][]{hindi, english} : new String[][]{english, hindi};
        // Only a reminder of exactly the owner's words: a wording that adds to them or cuts them sets nothing.
        for (String[] list : order)
            for (String cmd : list) {
                VoiceCommand c = VoiceCommand.parse(cmd);
                if (isReminder(c) && c.message.trim().equals(task)) return cmd;
            }
        return null;
    }

    /** "evening", "tonight", "after lunch", "kal shaam" alone: a part of the day, with the hour Jarvis picks for it. */
    private static final Pattern PART = Pattern.compile("^(?:(tomorrow|kal)\\s+|(?:today|aaj)\\s+)?(?:in the\\s+|this\\s+|at\\s+|by\\s+)?"
            + "(morning|subah|savere|afternoon|dopahar|dopehar|after lunch|lunch ke baad|evening|shaam|sham|night|tonight|raat)(?:\\s+(?:ko|mein|me|main|time))?$");

    /**
     * A part of the day said alone as the answer becomes a clock time, so a reminder is set and its time is said back
     * ("I'll remind you at 6 PM to buy milk"): morning 8 am, after lunch 2 pm, afternoon 3 pm, evening 6 pm, tonight or
     * night 9 pm; "tomorrow" or "kal" before it keeps the day. Any other answer is returned as it is.
     */
    static String partOfDay(String when) {
        Matcher m = PART.matcher(when);
        if (!m.matches()) return when;
        String part = m.group(2), at;
        if (part.matches("morning|subah|savere")) at = "8 am";
        else if (part.matches("after lunch|lunch ke baad")) at = "2 pm";
        else if (part.matches("afternoon|dopahar|dopehar")) at = "3 pm";
        else if (part.matches("evening|shaam|sham")) at = "6 pm";
        else at = "9 pm";
        return (m.group(1) != null ? "tomorrow " : "") + "at " + at;
    }

    private static final Pattern DURATION = Pattern.compile("^(?:\\d+|an?|one|half an?|a half)\\s+(?:minutes?|mins?|hours?|hrs?)$");

    private static boolean isReminder(VoiceCommand c) {
        return c.type == VoiceCommand.Type.REMINDER || c.type == VoiceCommand.Type.REMINDER_PLAN;
    }
}
