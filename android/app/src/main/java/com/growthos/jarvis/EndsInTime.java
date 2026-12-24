package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A message whose words end in a time: "send ravi happy birthday tomorrow at 9 am" was read as words to send now, time
 * included. A greeting is sent at that time (read back first, as every scheduled message is). Words the time could belong
 * to ("the meeting is tomorrow at 9") get one question: "Send it tomorrow at 9, Boss, or now?". English, Hindi and Telugu.
 * Pure Java (unit-tested); {@link CommandRunner} asks before the message goes on.
 */
final class EndsInTime {
    private EndsInTime() { }

    /** A message taken apart: the words without the time, and the time ("tomorrow at 9 am"; null when only the day was said, which is then in day). */
    static final class Late {
        final String words, when, part, day;
        final boolean wish;
        Late(String words, String when, String part, boolean wish) { this(words, when, part, wish, null); }
        Late(String words, String when, String part, boolean wish, String day) { this.words = words; this.when = when; this.part = part; this.wish = wish; this.day = day; }
    }

    private static final String PART = "(morning|afternoon|evening|night|subah|savere|udayam|poddunna|poddunne|dopahar|madhyahnam|shaam|sham|saayantram|sayantram|raat|raatri|ratri)";
    /** A day further away ({@link LaterDay} reads it). */
    private static final String DATE = "(?:(?:(?:next|this|coming|agle)\\s+)?(?:" + LaterDay.WEEK_WORDS + ")|(?:the\\s+)?\\d{1,2}(?:st|nd|rd|th)?\\s+(?:of\\s+)?(?:" + LaterDay.MONTH_WORDS + ")(?:\\s+20\\d{2})?"
            + "|(?:" + LaterDay.MONTH_WORDS + ")\\s+\\d{1,2}(?:st|nd|rd|th)?|(?:the\\s+)?\\d{1,2}(?:st|nd|rd|th)|(?:the\\s+)?day after tomorrow|parson?|y?ell?u+ndi)";
    private static final String DAY = "(today|tonight|tomorrow|aaj|kal|repu|ivala|ee roju|eeroju|" + DATE + ")";
    private static final String BEFORE = "(?:(?:on\\s+)?" + DAY + "\\s+)?(?:ko\\s+)?(?:" + PART + "\\s+)?(?:ko\\s+)?";
    private static final String CLOCK = "(\\d{1,2}(?:[:. ]\\d{2})?)\\s*(am|pm)?";
    private static final String AT_EN = BEFORE + "at\\s+" + CLOCK + "(?:\\s+o'?clock)?(?:\\s+(?:in the|at)\\s+" + PART + ")?(?:\\s+(?:on\\s+)?" + DAY + ")?";
    private static final String AT_IN = BEFORE + CLOCK + "\\s+(?:baje|ki|ku|gantalaku|gantalaki|gantala ki)(?:\\s+ko)?";
    private static final String DAY_ONLY = "(tomorrow|kal|repu|on\\s+" + DATE + "|(?!(?:" + LaterDay.WEEK_WORDS + ")(?:\\s|$))" + DATE + ")(?:\\s+" + PART + ")?(?:\\s+(?:ko|ki))?";
    private static final Pattern END_EN = Pattern.compile("^(.+?)\\s+" + AT_EN + "$"), END_IN = Pattern.compile("^(.+?)\\s+" + AT_IN + "$"), START_IN = Pattern.compile("^" + AT_IN + "\\s+(.+)$");
    private static final Pattern END_REL = Pattern.compile("^(.+?)\\s+(?:(?:in|after)\\s+(\\d{1,3}|an?)\\s+(minutes?|mins?|hours?|hrs?)|(\\d{1,3})\\s+(minutes?|minat|ghante|ghanta|hours?|nimishala|nimishalu|gantala|gantalu)\\s+(?:mein|me|baad|ke baad|lo|tarvata))$");
    private static final Pattern START_REL = Pattern.compile("^(\\d{1,3})\\s+(minutes?|minat|ghante|ghanta|hours?|nimishal|gantal|nimishala|nimishalu|gantala|gantalu)\\s*(?:mein|me|baad|ke baad|lo|tarvata)\\s+(.+)$");
    private static final Pattern END_DAY = Pattern.compile("^(.+?)\\s+" + DAY_ONLY + "$"), START_DAY = Pattern.compile("^" + DAY_ONLY + "\\s+(.+)$");

    /** Words that are whole without a time: a wish, a greeting, thanks. Nobody writes "happy birthday tomorrow at 9". */
    private static final Pattern WISH = Pattern.compile("^(?:(?:wish(?:ing)? you|have) (?:all )?)?(?:an? )?(?:very )?(?:"
            + "happy (?!to\\b|that\\b|with\\b|about\\b|for\\b)[a-z]+(?: [a-z]+){0,3}|merry christmas|good ?(?:morning|afternoon|evening|night|luck|day)|congrats|congratulations|all the best|best wishes|best of luck"
            + "|get well soon|thanks|thank you(?: so much| very much)?|(?:i )?(?:love|miss) you|hi|hello|hey|sorry|happy journey|safe journey|sweet dreams|eid mubarak"
            + "|(?:[a-z]+ ){0,3}muba+r+a+k(?: ho)?|(?:[a-z]+ ){0,3}(?:shubh?|subh?)a?k[a-z]+lu|(?:[a-z]+ ){0,3}(?:shubhkaamnaa?[a-z]*|shubhkamna[a-z]*|badhai)(?: ho)?"
            + "|su?prabha+t|shubh? (?:ratri|raatri|prabhat|sandhya)|s(?:h)?ubho?dayam|s(?:h)?ubha ?ra+tri|namaste|namaskaram|dhanyavaad|dhanyavadalu|shukriya)(?: (?:dear|bro|sir|madam|bhai|yaar|ra|andi|ji|anna|akka|amma|nanna))?$");

    /** The message taken apart, or null when it has no time that could be meant for sending. */
    static Late find(String message) {
        if (message == null) return null;
        String t = latin(message).toLowerCase(Locale.ROOT).replaceAll("\\b([ap])\\.\\s?m\\.?(?=\\s|$)", "$1m").replaceFirst("[\\s.!?।,]+$", "")
                .replaceAll("\\bat (?:12 )?midnight\\b", "at 12 am").replaceAll("\\bat (?:12 )?(?:noon|midday)\\b", "at 12 pm").trim();
        Matcher m;
        // "message ravi kumar tomorrow at 9": no words yet, only the time (Jarvis then asks what to say).
        if ((m = END_EN.matcher("- " + t)).matches() && m.group(1).equals("-")) return late("", or(m.group(2), m.group(7)), or(m.group(3), m.group(6)), m.group(4), m.group(5));
        if ((m = END_EN.matcher(t)).matches()) return late(m.group(1), or(m.group(2), m.group(7)), or(m.group(3), m.group(6)), m.group(4), m.group(5));
        if ((m = END_IN.matcher(t)).matches()) return late(m.group(1), m.group(2), m.group(3), m.group(4), m.group(5));
        if ((m = END_REL.matcher(t)).matches()) {
            // "i will reach in 10 minutes": nearly always the news itself, so only a wish waits.
            if (!wish(m.group(1))) return null;
            String n = or(m.group(2), m.group(4)), unit = or(m.group(3), m.group(5));
            return new Late(m.group(1), "in " + (n.startsWith("a") ? "1" : n) + (unit.matches("h.*|g.*") ? " hours" : " minutes"), null, true);
        }
        if ((m = START_REL.matcher(t)).matches() && wish(m.group(3))) return new Late(m.group(3), "in " + m.group(1) + (m.group(2).matches("h.*|g.*") ? " hours" : " minutes"), null, true); // "ravi ki 5 nimishallo hi pampu"
        // A time first ("kal 9 baje aana") belongs to the words, unless they are a wish.
        if ((m = START_IN.matcher(t)).matches() && wish(m.group(5))) return late(m.group(5), m.group(1), m.group(2), m.group(3), m.group(4));
        if ((m = END_DAY.matcher(t)).matches() && wish(m.group(1))) return new Late(m.group(1), null, m.group(3), true, m.group(2));
        if ((m = START_DAY.matcher(t)).matches() && wish(m.group(3))) return new Late(m.group(3), null, m.group(2), true, m.group(1));
        return null;
    }

    /** False when there are words besides a time at the end, so the name ends before them. */
    static boolean timeOnly(String message) { Late l = find(message); return l == null || l.words.isEmpty(); }

    static boolean wish(String words) { return words.isEmpty() || WISH.matcher(words).matches(); }

    private static Late late(String words, String day, String part, String clock, String half) {
        if (part != null && words.endsWith("good")) { words += " " + part; part = null; } // "good night at 10 pm": not "night at 10 pm"
        String at = AskUnclear.clock(clock + (half == null ? "" : " " + half), part);
        if (at == null) return null;
        String d = day == null ? "" : day.matches("kal|repu") ? "tomorrow " : day.matches("aaj|ivala|ee roju|eeroju") ? "today " : day + " ";
        return new Late(words, d + "at " + at, part, wish(words));
    }

    /**
     * What to do with a message whose words end in a time: a question, or (question null) the scheduled message at once.
     * Null: nothing to ask, it goes on as before. today = the date now, for "on friday".
     */
    static AskUnclear.Ask ask(String heard, VoiceCommand c, java.time.LocalDate today) {
        if (c.sendAsSaid || c.type != VoiceCommand.Type.SEND_MESSAGE && c.type != VoiceCommand.Type.SMS || c.target.trim().isEmpty()) return null;
        final Late l = find(c.message);
        if (l == null) return null;
        // "ravi ki meeting 5 ki ani cheppu", "ask ravi to come at 5": the time is in what is said to Ravi.
        if (!l.wish && c.type == VoiceCommand.Type.SEND_MESSAGE && IN_WORDS.matcher(latin(heard).toLowerCase(Locale.ROOT).trim()).find()) return null;
        final String own = script(heard) ? original(heard, l.words) : c.message.toLowerCase(Locale.ROOT).startsWith(l.words) ? c.message.substring(0, l.words.length()) : l.words;
        final VoiceCommand now = new VoiceCommand(c.type, c.target, script(heard) ? fromHere(heard, own, c.message) : c.message), bare = new VoiceCommand(c.type, c.target, own);
        now.sendAsSaid = bare.sendAsSaid = true;
        final java.time.LocalDateTime now0 = today.equals(java.time.LocalDate.now()) ? java.time.LocalDateTime.now() : today.atStartOfDay();
        if (l.when == null) {
            final LaterDay.Day d = LaterDay.find(l.day, today, 0);
            if (d != null && d.date == null) return null;
            return new Asked("What time " + (d == null ? "tomorrow" : "on " + LaterDay.name(d.date, today)) + ", Boss?") {
                @Override VoiceCommand done(String a) {
                    String at = AskUnclear.clock(latin(a), l.part);
                    return at == null ? null : d == null ? later(c.target, own, "tomorrow at " + at) : later(c.target, own, d, at, now0);
                }
            };
        }
        final LaterDay.Day day = LaterDay.find(l.when, today, 0);
        if (day != null && day.date == null) return null; // "on 31 february": the words are sent as they are, read back first
        String clock = l.when.substring(l.when.lastIndexOf("at ") + 3);
        // "friday at 9 am" as "tomorrow at 9 am" when that is Friday.
        String when = day == null ? l.when : day.date.equals(today) && day.weekday ? "today at " + clock : day.date.equals(today.plusDays(1)) ? "tomorrow at " + clock
                : "on " + LaterDay.name(day.date, today) + " at " + clock;
        final boolean sms = c.type == VoiceCommand.Type.SMS;
        // "the meeting is tomorrow at 9", sent later: without its time it would say nothing, so it keeps it.
        String text = OPEN_END.matcher(l.words).find() ? now.message : own;
        final VoiceCommand later = when.startsWith("on ") ? later(c.target, text, day, clock, now0) : later(c.target, text, when);
        if (later == null) return null;
        if (l.wish && !sms) return new Asked(null) { @Override VoiceCommand done(String a) { return later; } };
        return new Asked(sms ? "Send it on WhatsApp " + when + ", Boss, or as a text now?" : "Send it " + when + ", Boss, or now?") {
            @Override VoiceCommand done(String a) {
                String t = latin(a).replaceAll("\\b(?:not now|abhi nahi|abhi nahin|abhi mat|ippudu vaddu|ippudu kaadu)\\b", " later ");
                boolean n = means(t, NOW), then = means(t, THEN) || t.matches(".*\\d.*");
                return n == then ? null : n ? (l.wish ? bare : now) : later;
            }
        };
    }

    private static final Pattern IN_WORDS = Pattern.compile("\\sani(?:\\s+(?:cheppu|cheppandi|cheppava|message|msg|whatsapp|pampu|pampinchu|pampandi|pettu|adugu)(?:\\s+[a-z]+)?)?$|^(?:ask|tell|remind)\\s+(?:my\\s+)?[a-z]+\\s+to\\s");
    private static final Pattern OPEN_END = Pattern.compile("(?:^|\\s)(?:is|are|was|be|starts?|begins?|ends?|opens?|closes?|leaves?|arrives?|reaches|on|from|by|till|until|hai|undi|ka|ke|ki)$");
    private static final String NOW = "now|right away|immediately|abhi|turant|ippudu|ippude|ventane|the second one|as a text";
    private static final String THEN = "later|then|tomorrow|tonight|today|schedule|kal|repu|baad|baad mein|tarvata|appudu|us time|tab|on (?:" + LaterDay.WEEK_WORDS + ")|(?:" + LaterDay.WEEK_WORDS + ")(?: ko| ki)?|the first one|on whatsapp";
    private static boolean means(String t, String words) { return t.matches("(?:.*\\s)?(?:" + words + ")(?:\\s.*)?"); }

    private abstract static class Asked extends AskUnclear.Ask {
        Asked(String question) { super(question); }
        @Override String complete(String answer) { return null; }
    }

    /** The same message to someone else. */
    static VoiceCommand to(VoiceCommand c, String who) { return to(c, who, c.message); }
    static VoiceCommand to(VoiceCommand c, String who, String words) { VoiceCommand v = new VoiceCommand(c.type, who, words); v.when = c.when; return v; }

    /** The scheduled message, or null when the time can't be used. */
    private static VoiceCommand later(String who, String words, String when) {
        String spec = ScheduledMessages.spec(when);
        if (spec == null) return null;
        VoiceCommand v = new VoiceCommand(VoiceCommand.Type.SEND_LATER, who, words);
        v.when = spec;
        return v;
    }

    /** The same on a later day. */
    private static VoiceCommand later(String who, String words, LaterDay.Day day, String clock, java.time.LocalDateTime now) {
        String spec = LaterDay.on(day, ScheduledMessages.spec("tomorrow at " + clock), now);
        if (spec == null) return null;
        VoiceCommand v = new VoiceCommand(VoiceCommand.Type.SEND_LATER, who, words);
        v.when = spec;
        return v;
    }

    private static String or(String a, String b) { return a != null ? a : b; }
    private static boolean script(String s) { return TeluguScript.has(s) || HindiScript.has(s); }
    private static String latin(String s) { return s == null ? "" : TeluguScript.has(s) ? TeluguScript.latin(s) : HindiScript.latin(s); }
    private static String original(String heard, String words) { return TeluguScript.has(heard) ? TeluguScript.original(heard, words) : HindiScript.original(heard, words); }

    /** The owner's own script from the first of these words to the end; the message as read when it can't be found. */
    private static String fromHere(String heard, String own, String message) {
        int i = script(own) ? heard.indexOf(own) : -1;
        return i < 0 ? message : heard.substring(i).trim();
    }
}
