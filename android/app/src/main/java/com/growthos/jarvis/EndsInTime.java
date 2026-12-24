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

    /** A message taken apart: the words without the time, and the time ("tomorrow at 9 am"; null when only the day was said). */
    static final class Late {
        final String words, when, part;
        final boolean wish;
        Late(String words, String when, String part, boolean wish) { this.words = words; this.when = when; this.part = part; this.wish = wish; }
    }

    private static final String PART = "(morning|afternoon|evening|night|subah|savere|udayam|poddunna|poddunne|dopahar|madhyahnam|shaam|sham|saayantram|sayantram|raat|raatri|ratri)";
    private static final String DAY = "(today|tonight|tomorrow|aaj|kal|repu|ivala|ee roju|eeroju|monday|tuesday|wednesday|thursday|friday|saturday|sunday)";
    private static final String BEFORE = "(?:(?:on\\s+)?" + DAY + "\\s+)?(?:ko\\s+)?(?:" + PART + "\\s+)?(?:ko\\s+)?";
    private static final String CLOCK = "(\\d{1,2}(?:[:. ]\\d{2})?)\\s*(am|pm)?";
    private static final String AT_EN = BEFORE + "at\\s+" + CLOCK + "(?:\\s+o'?clock)?(?:\\s+(?:in the|at)\\s+" + PART + ")?(?:\\s+(?:on\\s+)?" + DAY + ")?";
    private static final String AT_IN = BEFORE + CLOCK + "\\s+(?:baje|ki|ku|gantalaku|gantalaki|gantala ki)(?:\\s+ko)?";
    private static final String DAY_ONLY = "(tomorrow|kal|repu)(?:\\s+" + PART + ")?";
    private static final Pattern END_EN = Pattern.compile("^(.+?)\\s+" + AT_EN + "$"), END_IN = Pattern.compile("^(.+?)\\s+" + AT_IN + "$"), START_IN = Pattern.compile("^" + AT_IN + "\\s+(.+)$");
    private static final Pattern END_REL = Pattern.compile("^(.+?)\\s+(?:(?:in|after)\\s+(\\d{1,3}|half an|an?)\\s+(minutes?|mins?|hours?|hrs?)|(\\d{1,3})\\s+(minutes?|minat|ghante|ghanta|hours?|nimishala|nimishalu|gantala|gantalu)\\s+(?:mein|me|baad|ke baad|lo|tarvata))$");
    private static final Pattern END_DAY = Pattern.compile("^(.+?)\\s+" + DAY_ONLY + "$"), START_DAY = Pattern.compile("^" + DAY_ONLY + "\\s+(.+)$");

    /** Words that are whole without a time: a wish, a greeting, thanks. Nobody writes "happy birthday tomorrow at 9". */
    private static final Pattern WISH = Pattern.compile("^(?:(?:wish(?:ing)? you|have) (?:all )?)?(?:an? )?(?:very )?(?:"
            + "happy (?!to\\b|that\\b|with\\b|about\\b|for\\b)(?![a-z ]*\\b(?:party|starts?|begins?|ends?|is|are|function|celebrations?|dinner|lunch|meals?|hours?)\\b)[a-z]+(?: [a-z]+){0,3}|merry christmas|good ?(?:morning|afternoon|evening|night|luck|day)|congrats|congratulations|all the best|best wishes|best of luck"
            + "|get well soon|thanks|thank you(?: so much| very much)?|(?:i )?(?:love|miss) you|hi|hello|hey|sorry|happy journey|safe journey|sweet dreams|eid mubarak"
            + "|(?:[a-z]+ ){0,3}muba+r+a+k(?: ho)?|(?:[a-z]+ ){0,3}(?:shubh?|subh?)a?k[a-z]+lu|(?:[a-z]+ ){0,3}(?:shubhkaamnaa?[a-z]*|shubhkamna[a-z]*|badhai)(?: ho)?"
            + "|su?prabha+t|shubh? (?:ratri|raatri|prabhat|sandhya)|s(?:h)?ubho?dayam|s(?:h)?ubha ?ra+tri|namaste|namaskaram|dhanyavaad|dhanyavadalu|shukriya)(?: (?:dear|bro|sir|madam|bhai|yaar|ra|andi|ji|anna|akka|amma|nanna))?$");

    private static final String[] HOURS = {"one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve"};
    private static final Pattern HOUR_WORD = Pattern.compile("\\bat (" + String.join("|", HOURS) + ")(?=$| (?:am|pm|o'?clock|in the|at night|tomorrow|today|tonight)\\b)");

    /** The message taken apart, or null when it has no time that could be meant for sending. */
    static Late find(String message) {
        if (message == null) return null;
        String t = latin(message).toLowerCase(Locale.ROOT).replaceAll("\\b([ap])\\.\\s?m\\.?(?=\\s|$)", "$1m").replaceFirst("[\\s.!?।,]+$", "")
                .replaceAll("\\bat (?:12 )?midnight\\b", "at 12 am").replaceAll("\\bat (?:12 )?(?:noon|midday)\\b", "at 12 pm").trim();
        Matcher m = HOUR_WORD.matcher(t);
        if (m.find()) t = t.substring(0, m.start(1)) + (java.util.Arrays.asList(HOURS).indexOf(m.group(1)) + 1) + t.substring(m.end(1));
        // "message ravi kumar tomorrow at 9": no words yet, only the time (Jarvis then asks what to say).
        if ((m = END_EN.matcher("- " + t)).matches() && m.group(1).equals("-")) return late("", or(m.group(2), m.group(7)), or(m.group(3), m.group(6)), m.group(4), m.group(5));
        if ((m = END_EN.matcher(t)).matches()) return late(m.group(1), or(m.group(2), m.group(7)), or(m.group(3), m.group(6)), m.group(4), m.group(5));
        if ((m = END_IN.matcher(t)).matches()) return late(m.group(1), m.group(2), m.group(3), m.group(4), m.group(5));
        if ((m = END_REL.matcher(t)).matches()) {
            // "i will reach in 10 minutes": nearly always the news itself, so only a wish waits.
            if (!wish(m.group(1))) return null;
            String n = or(m.group(2), m.group(4)), unit = or(m.group(3), m.group(5));
            if (n.equals("half an")) return new Late(m.group(1), "in 30 minutes", null, true);
            return new Late(m.group(1), "in " + (n.startsWith("a") ? "1" : n) + (unit.matches("h.*|g.*") ? " hours" : " minutes"), null, true);
        }
        // A time first ("kal 9 baje aana") belongs to the words, unless they are a wish.
        if ((m = START_IN.matcher(t)).matches() && wish(m.group(5))) return late(m.group(5), m.group(1), m.group(2), m.group(3), m.group(4));
        if ((m = END_DAY.matcher(t)).matches() && wish(m.group(1))) return new Late(m.group(1), null, m.group(3), true);
        if ((m = START_DAY.matcher(t)).matches() && wish(m.group(3))) return new Late(m.group(3), null, m.group(2), true);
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
     * Null: nothing to ask, it goes on as before. today = the day's name now, for "on friday".
     */
    static AskUnclear.Ask ask(String heard, VoiceCommand c, java.time.LocalDate today) {
        if (c.sendAsSaid || c.type != VoiceCommand.Type.SEND_MESSAGE && c.type != VoiceCommand.Type.SMS || c.target.trim().isEmpty()) return null;
        final Late l = find(c.message);
        if (l == null) return null;
        VoiceCommand repeat = repeating(heard, c, l);
        if (repeat != null) return new Asked(null) { @Override VoiceCommand done(String a) { return repeat; } };
        final Matcher other = OTHER_DAY.matcher(l.words); // "happy birthday day after | tomorrow at 9 am": not tomorrow
        final boolean far = l.when != null && other.find();
        final String said = far ? l.words.substring(0, other.start()).trim() : l.words;
        final String own = script(heard) ? original(heard, said) : c.message.toLowerCase(Locale.ROOT).startsWith(said) ? c.message.substring(0, said.length()) : said;
        final VoiceCommand now = new VoiceCommand(c.type, c.target, script(heard) ? fromHere(heard, own, c.message) : c.message), bare = new VoiceCommand(c.type, c.target, own);
        now.sendAsSaid = bare.sendAsSaid = true;
        if (l.when == null) return new Asked("What time tomorrow, Boss?") {
            @Override VoiceCommand done(String a) {
                String at = AskUnclear.clock(latin(a), l.part);
                return at == null ? null : later(c.target, own, "tomorrow at " + at);
            }
        };
        final boolean wish = l.wish || far && wish(said);
        final String when = far ? null : weekday(l.when, today);
        final boolean past = when != null && when.startsWith("today ") && over(when);
        final boolean sms = c.type == VoiceCommand.Type.SMS;
        if (when == null || past) return new Asked(past ? "That time is already over today, Boss. What time, or now?" : "I can only send it later today or tomorrow, Boss. What time, or now?") { // "on friday at 9"
            @Override VoiceCommand done(String a) {
                String t = latin(a);
                String w = time(t, today);
                if (means(t, NOT)) return null;
                if (means(t, NOW)) return w != null ? null : wish ? bare : now;
                // "the meeting is on sunday at 9": the words need their own time, whenever they are sent.
                return w == null ? null : later(c.target, wish ? own : now.message, w);
            }
        };
        // "the meeting is tomorrow at 9", sent later: without its time it would say nothing, so it keeps it.
        final VoiceCommand later = later(c.target, OPEN_END.matcher(l.words).find() ? now.message : own, when);
        if (later == null) return null;
        if (l.wish && !sms) return new Asked(null) { @Override VoiceCommand done(String a) { return later; } };
        return new Asked(sms ? "Send it on WhatsApp " + when + ", Boss, or as a text now?" : "Send it " + when + ", Boss, or now?") {
            @Override VoiceCommand done(String a) {
                String t = latin(a).replaceAll("\\b(?:not now|abhi nahi|abhi nahin|abhi mat|ippudu vaddu|ippudu kaadu)\\b", " later ");
                if (means(t, NOT)) return null; // "don't send it now" was sent now
                String w = time(t, today);
                boolean n = means(t, NOW), then = means(t, THEN) || t.matches(".*\\d.*");
                if (n == then) return null;
                if (n) return l.wish ? bare : now;
                return w == null ? (t.matches(".*\\d.*") ? null : dayOnly(t, later)) : at(w, later);
            }
            /** "tomorrow" to "Send it at 5, or now?" is tomorrow at 5; "today" to "tomorrow at 9" fits neither. */
            private VoiceCommand dayOnly(String t, VoiceCommand later) {
                boolean tomorrow = means(t, "tomorrow|kal|repu"), today = means(t, "today|tonight|aaj|ivala");
                if (!tomorrow && !today) return later;
                if (when.startsWith("in ")) return null;
                if (when.startsWith("tomorrow ")) return tomorrow ? later : null;
                return today ? later : later(c.target, own, "tomorrow " + when.replaceFirst("^today ", ""));
            }
            /** Another time than the one asked about ("at 7" to "Send it at 5, or now?"): then, with the whole words. */
            private VoiceCommand at(String w, VoiceCommand later) {
                String said = w.startsWith("at ") && when.matches("(?:today|tomorrow|tonight) .*") ? when.substring(0, when.indexOf(' ') + 1) + w : w;
                String clock = when.replaceFirst("^(?:today|tomorrow|tonight) ", "");
                if (said.equals(when) || w.equals(clock) || later.when.equals(ScheduledMessages.spec(said))) return later;
                return later(c.target, l.wish || said.endsWith(clock) ? own : now.message, said);
            }
        };
    }

    private static final Pattern OPEN_END = Pattern.compile("(?:^|\\s)(?:is|are|was|be|starts?|begins?|ends?|opens?|closes?|leaves?|arrives?|reaches|on|from|by|till|until|hai|undi|ka|ke|ki)$");
    private static final String NOW = "now|right away|immediately|abhi|turant|ippudu|ippude|ventane|the second one|as a text";
    private static final String THEN = "later|then|tomorrow|tonight|today|schedule|kal|repu|baad|baad mein|tarvata|appudu|us time|tab|the first one|on whatsapp";
    private static boolean means(String t, String words) { return t.matches("(?:.*\\s)?(?:" + words + ")(?:\\s.*)?"); }

    private abstract static class Asked extends AskUnclear.Ask {
        Asked(String question) { super(question); }
        @Override String complete(String answer) { return null; }
    }

    /** Words left before the time that name another day: "day after | tomorrow at 9", "on 1 january | at 12 am", "next | friday at 9". */
    private static final String MONTH = "(?:january|february|march|april|may|june|july|august|september|october|november|december|jan|feb|mar|apr|jun|jul|aug|sept?|oct|nov|dec)";
    private static final Pattern OTHER_DAY = Pattern.compile("(?:^|\\s)(?:on\\s+)?(?:the\\s+)?(?:day after|next|coming|parso|ellundi|yellundi|next (?:week|month|year)|\\d{1,2}(?:st|nd|rd|th)?\\s+(?:of\\s+)?" + MONTH + "|" + MONTH + "\\s+\\d{1,2}(?:st|nd|rd|th)?|\\d{1,2}(?:st|nd|rd|th))$");
    private static final Pattern EVERY = Pattern.compile("(?:^|\\s)((?:every ?day|daily|every (?:morning|afternoon|evening|night|weekday|weekend|monday|tuesday|wednesday|thursday|friday|saturday|sunday))|har roz|roz|roju|prathi roju|prati roju)$");
    /** A no or a "don't" in the answer: never read as "now" or "later". */
    private static final String NOT = "don'?t|do not|not|never|cancel|stop|forget|leave it|mat|nahi|nahin|nako|vaddu|oddu|kaadu|pampaku|pampakandi|pampoddu";

    /** "good morning every day at 7 am" to Ravi: a repeating message (read back first), not one with "every day" in it. Null for anything else. */
    private static VoiceCommand repeating(String heard, VoiceCommand c, Late l) {
        Matcher m = EVERY.matcher(l.words);
        if (l.when == null || !m.find() || c.type != VoiceCommand.Type.SEND_MESSAGE) return null;
        String said = l.words.substring(0, m.start()).trim(), every = m.group(1).matches("(?:har |prathi |prati )?ro[zj]u?") ? "every day" : m.group(1);
        if (said.isEmpty() || !wish(said)) return null;
        String spec = RepeatingMessages.spec(every + " " + l.when.replaceFirst("^(?:today|tomorrow) ", ""));
        if (spec == null) return null;
        VoiceCommand v = new VoiceCommand(VoiceCommand.Type.SEND_LATER, c.target, script(heard) ? original(heard, said) : c.message.toLowerCase(Locale.ROOT).startsWith(said) ? c.message.substring(0, said.length()) : said);
        v.when = spec;
        return v;
    }

    /** The time in an answer ("send it at 7", "9 am", "tomorrow at 9 am"), or null. */
    private static String time(String t, java.time.LocalDate today) {
        Late at = find("hi " + t);
        if (at != null && at.when != null) return OTHER_DAY.matcher(at.words).find() ? null : weekday(at.when, today);
        Matcher m = ANSWER.matcher(t);
        String clock = m.matches() ? AskUnclear.clock(m.group(2), null) : null;
        return clock == null ? null : (m.group(1) == null ? "" : m.group(1).matches("kal|repu|tomorrow") ? "tomorrow " : "today ") + "at " + clock;
    }
    private static final Pattern ANSWER = Pattern.compile("^(?:(today|tomorrow|aaj|kal|repu)\\s+)?(.+)$");

    /** True when this time of today has passed: scheduled, it would go tomorrow. */
    private static boolean over(String when) {
        String spec = ScheduledMessages.spec(when);
        if (spec == null) return false;
        long now = System.currentTimeMillis();
        java.time.ZoneId z = java.time.ZoneId.systemDefault();
        return java.time.Instant.ofEpochMilli(ScheduledMessages.at(spec, now)).atZone(z).toLocalDate().isAfter(java.time.Instant.ofEpochMilli(now).atZone(z).toLocalDate());
    }

    /** The same message to someone else. */
    static VoiceCommand to(VoiceCommand c, String who) { return to(c, who, c.message); }
    static VoiceCommand to(VoiceCommand c, String who, String words) { VoiceCommand v = new VoiceCommand(c.type, who, words); v.when = c.when; v.sendAsSaid = c.sendAsSaid; return v; }

    /** The scheduled message, or null when the time can't be used. */
    private static VoiceCommand later(String who, String words, String when) {
        String spec = ScheduledMessages.spec(when);
        if (spec == null) return null;
        VoiceCommand v = new VoiceCommand(VoiceCommand.Type.SEND_LATER, who, words);
        v.when = spec;
        return v;
    }

    /** "friday at 9 am" as "tomorrow at 9 am" when that is Friday; null for a later day, which can't be scheduled. */
    private static String weekday(String when, java.time.LocalDate today) {
        java.time.DayOfWeek d = AskUnclear.day(when.split(" ")[0]);
        if (d == null) return when;
        String rest = when.substring(when.indexOf(' '));
        return today.getDayOfWeek() == d ? "today" + rest : today.plusDays(1).getDayOfWeek() == d ? "tomorrow" + rest : null;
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
