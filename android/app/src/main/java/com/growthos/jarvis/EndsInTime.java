package com.growthos.jarvis;

import java.util.Locale;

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
    private static final Pattern END_REL = Pattern.compile("^(.+?)\\s+(?:(?:in|after)\\s+(\\d{1,3}|half an|an?)\\s+(minutes?|mins?|hours?|hrs?)|(\\d{1,3})\\s+(minutes?|minat|ghante|ghanta|hours?|nimishala|nimishalu|gantala|gantalu)\\s+(?:mein|me|baad|ke baad|lo|tarvata))$");
    private static final Pattern START_REL = Pattern.compile("^(\\d{1,3})\\s+(minutes?|minat|ghante|ghanta|hours?|nimishal|gantal|nimishala|nimishalu|gantala|gantalu)\\s*(?:mein|me|baad|ke baad|lo|tarvata)\\s+(.+)$");
    private static final Pattern END_DAY = Pattern.compile("^(.+?)\\s+" + DAY_ONLY + "$"), START_DAY = Pattern.compile("^" + DAY_ONLY + "\\s+(.+)$"),
            WEEK_FIRST = Pattern.compile("^((?:(?:next|this|coming|agle)\\s+)?(?:" + LaterDay.WEEK_WORDS + "))(?:\\s+" + PART + ")?(?:\\s+(?:ko|ki))?\\s+(.+)$"), WEEK_LAST = Pattern.compile("^(.+?)\\s+(" + LaterDay.WEEK_WORDS + ")(?:\\s+" + PART + ")?\\s+(?:ko|ki)$");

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
        if ((m = START_REL.matcher(t)).matches() && wish(m.group(3))) return new Late(m.group(3), "in " + m.group(1) + (m.group(2).matches("h.*|g.*") ? " hours" : " minutes"), null, true); // "ravi ki 5 nimishallo hi pampu"
        // A time first ("kal 9 baje aana") belongs to the words, unless they are a wish.
        if ((m = START_IN.matcher(t)).matches() && wish(m.group(5))) return late(m.group(5), m.group(1), m.group(2), m.group(3), m.group(4));
        if ((m = END_DAY.matcher(t)).matches() && wish(m.group(1))) return new Late(m.group(1), null, m.group(3), true, m.group(2));
        if ((m = START_DAY.matcher(t)).matches() && wish(m.group(3))) return new Late(m.group(3), null, m.group(2), true, m.group(1));
        // "priya ko sunday ko happy birthday bhejo": the words on their own are whole, the day is when.
        if ((m = WEEK_FIRST.matcher(t)).matches() && wish(m.group(3))) return new Late(m.group(3), null, m.group(2), true, m.group(1));
        if ((m = WEEK_LAST.matcher(t)).matches() && wish(m.group(1))) return new Late(m.group(1), null, m.group(3), true, m.group(2));
        return null;
    }

    /** False when there are words besides a time at the end, so the name ends before them. */
    static boolean timeOnly(String message) { Late l = find(message); return l == null || l.words.isEmpty(); }

    static boolean wish(String words) { return words.isEmpty() || WISH.matcher(words).matches(); }

    private static Late late(String words, String day, String part, String clock, String half) {
        if (part != null && words.endsWith("good")) { words += " " + part; part = null; } // "good night at 10 pm": not "night at 10 pm"
        String at = AskUnclear.clock(clock + (half == null ? "" : " " + half), part);
        if (at == null) return null;
        String next = at.matches("12\\b.* am") && Midnight.night(part) ? Midnight.after(day) : null; // "friday night at 12" is Saturday's first minute
        String d = next != null ? next + " " : day == null ? "" : day.matches("kal|repu") ? "tomorrow " : day.matches("aaj|ivala|ee roju|eeroju") ? "today " : day + " ";
        return new Late(words, d + "at " + at, part, wish(words));
    }

    /**
     * What to do with a message whose words end in a time: a question, or (question null) the scheduled message at once.
     * Null: nothing to ask, it goes on as before. today = the date now, for "on friday".
     */
    static AskUnclear.Ask ask(String heard, VoiceCommand c, java.time.LocalDate today) {
        if (c.sendAsSaid || c.type != VoiceCommand.Type.SEND_MESSAGE && c.type != VoiceCommand.Type.SMS || c.target.trim().isEmpty()) return null;
        final VoiceCommand often = repeatingFirst(heard, c);
        if (often != null) return new Asked(null) { @Override VoiceCommand done(String a) { return often; } };
        final Late l = find(c.message);
        if (l == null) return ChangedMind.whenToSend(heard, c);
        // "ravi ki meeting 5 ki ani cheppu", "ask ravi to come at 5": the time is in what is said to Ravi.
        if (!l.wish && c.type == VoiceCommand.Type.SEND_MESSAGE && IN_WORDS.matcher(latin(heard).toLowerCase(Locale.ROOT).trim()).find()) return null;
        if (!l.wish && c.type == VoiceCommand.Type.SEND_MESSAGE && NEWS.matcher(l.words + " ").find()) return null;
        VoiceCommand repeat = repeating(heard, c, l);
        if (repeat != null) return new Asked(null) { @Override VoiceCommand done(String a) { return repeat; } };
        final String own = script(heard) ? original(heard, l.words) : c.message.toLowerCase(Locale.ROOT).startsWith(l.words) ? c.message.substring(0, l.words.length()) : l.words;
        final VoiceCommand now = new VoiceCommand(c.type, c.target, script(heard) ? fromHere(heard, own, c.message) : c.message), bare = new VoiceCommand(c.type, c.target, own);
        now.sendAsSaid = bare.sendAsSaid = true;
        final java.time.LocalDateTime now0 = today.equals(java.time.LocalDate.now()) ? java.time.LocalDateTime.now() : today.atStartOfDay();
        if (l.when == null) {
            final LaterDay.Day d = LaterDay.find(l.day, today, 0);
            if (d != null && d.date == null) return null;
            if (l.part != null) { // "good morning on friday morning": at that part's hour, read back first
                final VoiceCommand then = d == null ? later(c.target, own, "tomorrow at " + SendWhen.hour(l.part)) : later(c.target, own, d, SendWhen.hour(l.part), now0);
                if (then != null) return new Asked(null) { @Override VoiceCommand done(String a) { return then; } };
            }
            return new Asked("What time " + (d == null ? "tomorrow" : "on " + LaterDay.name(d.date, today)) + ", Boss?") {
                @Override VoiceCommand done(String a) {
                    String at = AskUnclear.clock(latin(a), l.part);
                    return at == null ? null : d == null ? later(c.target, own, "tomorrow at " + at) : later(c.target, own, d, at, now0);
                }
            };
        }
        final String when = near(l.when, today);
        if (when == null) return null; // "on 31 february": the words are sent as they are, read back first
        final boolean sms = c.type == VoiceCommand.Type.SMS;
        if (when.startsWith("today ") && over(when)) return new Asked("That time is already over today, Boss. What time, or now?") {
            @Override VoiceCommand done(String a) {
                String t = latin(a);
                String w = time(t, today);
                if (means(t, NOT)) return null;
                if (means(t, NOW)) return w != null ? null : l.wish ? bare : now;
                // "the meeting is on sunday at 9": the words need their own time, whenever they are sent.
                return w == null ? null : schedule(c.target, l.wish ? own : now.message, w, today, now0);
            }
        };
        // "the meeting is tomorrow at 9", sent later: without its time it would say nothing, so it keeps it.
        String text = OPEN_END.matcher(l.words).find() ? now.message : own;
        final VoiceCommand later = schedule(c.target, text, when, today, now0);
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
                boolean tomorrow = means(t, "tomorrow|kal|repu"), is = means(t, "today|tonight|aaj|ivala");
                if (!tomorrow && !is) return later;
                if (when.startsWith("in ")) return null;
                if (when.startsWith("tomorrow ")) return tomorrow ? later : null;
                if (when.startsWith("on ")) return later(c.target, now.message.equals(later.message) ? later.message : own, (is ? "today " : "tomorrow ") + when.substring(when.lastIndexOf("at ")));
                return is ? later : later(c.target, own, "tomorrow " + when.replaceFirst("^today ", ""));
            }
            /** Another time than the one asked about ("at 7" to "Send it at 5, or now?"): then, with the whole words. */
            private VoiceCommand at(String w, VoiceCommand later) {
                String said = !w.startsWith("at ") ? w : when.startsWith("on ") ? when.substring(0, when.lastIndexOf("at ")) + w : when.matches("(?:today|tomorrow|tonight) .*") ? when.substring(0, when.indexOf(' ') + 1) + w : w;
                String clock = when.replaceFirst("^(?:today|tomorrow|tonight|on .*) (?=at )", "");
                if (said.equals(when) || w.equals(clock) || later.when.equals(ScheduledMessages.spec(said))) return later;
                return schedule(c.target, said.endsWith(clock) ? text : l.wish ? own : now.message, said, today, now0);
            }
        };
    }

    private static final Pattern IN_WORDS = Pattern.compile("\\sani(?:\\s+(?:cheppu|cheppandi|cheppava|message|msg|whatsapp|pampu|pampinchu|pampandi|pettu|adugu)(?:\\s+[a-z]+)?)?$|^(?:ask|tell|remind)\\s+(?:my\\s+)?[a-z]+\\s+to\\s");
    /** "i will call you at 5", "if he is free on saturday at 5": news or a question about that time, never a time to send. */
    private static final Pattern NEWS = Pattern.compile("^(?:i'?ll|i will|i'?m|i am|we'?ll|we will|we are|we're|he|she|they|if (?:he|she|they|you|we)|are you|will you|can you|shall we|main|mai|hum|nenu|memu)\\s");
    private static final Pattern OPEN_END = Pattern.compile("(?:^|\\s)(?:is|are|was|be|starts?|begins?|ends?|opens?|closes?|leaves?|arrives?|reaches|on|from|by|till|until|hai|undi|ka|ke|ki)$");
    private static final String NOW = "now|right away|immediately|abhi|turant|ippudu|ippude|ventane|the second one|as a text";
    private static final String THEN = "later|then|tomorrow|tonight|today|schedule|kal|repu|baad|baad mein|tarvata|appudu|us time|tab|on (?:" + LaterDay.WEEK_WORDS + ")|(?:" + LaterDay.WEEK_WORDS + ")(?: ko| ki)?|the first one|on whatsapp";
    private static boolean means(String t, String words) { return t.matches("(?:.*\\s)?(?:" + words + ")(?:\\s.*)?"); }

    abstract static class Asked extends AskUnclear.Ask {
        Asked(String question) { super(question); }
        @Override String complete(String answer) { return null; }
    }

    /** Said every day: "good morning every day | at 7 am". */
    private static final Pattern EVERY = Pattern.compile("(?:^|\\s)((?:every ?day|daily|(?:on )?(?:weekdays|weekends)|every (?:morning|afternoon|evening|night|weekday|weekend|monday|tuesday|wednesday|thursday|friday|saturday|sunday))|har roz|roz|roju|prathi roju|prati roju)$");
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

    private static final Pattern EVERY_FIRST = Pattern.compile("^(?:every ?day|daily|(?:har |prathi |prati )?ro[zj]u?)\\s+(?:at\\s+)?" + CLOCK + "(?:\\s+(?:baje|ki|ku|gantalaku|gantalaki))?(?:\\s+ko)?\\s+(.+)$");

    /** "amma ki prathi roju 7 am ki good morning pampu": the repeat comes before the words. */
    private static VoiceCommand repeatingFirst(String heard, VoiceCommand c) {
        Matcher m = EVERY_FIRST.matcher(latin(c.message).toLowerCase(Locale.ROOT).trim());
        if (c.type != VoiceCommand.Type.SEND_MESSAGE || !m.matches() || !wish(m.group(3))) return null;
        String spec = RepeatingMessages.spec("every day at " + m.group(1) + (m.group(2) == null ? "" : " " + m.group(2)));
        if (spec == null) return null;
        VoiceCommand v = new VoiceCommand(VoiceCommand.Type.SEND_LATER, c.target, script(heard) ? original(heard, m.group(3)) : m.group(3));
        v.when = spec;
        return v;
    }

    /** The time in an answer ("send it at 7", "9 am", "tomorrow at 9 am"), or null. */
    private static String time(String t, java.time.LocalDate today) {
        Late at = find("hi " + t);
        if (at != null && at.when != null) return near(at.when, today);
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

    /** "friday at 9 am" as "tomorrow at 9 am" when that is Friday, else "on Monday, 28 December at 9 am"; null for a day that can't be used. */
    private static String near(String when, java.time.LocalDate today) {
        LaterDay.Day day = LaterDay.find(when, today, 0);
        if (day == null) return when;
        if (day.date == null) return null;
        String at = when.substring(when.lastIndexOf("at "));
        return (day.date.equals(today) && day.weekday ? "today " : day.date.equals(today.plusDays(1)) ? "tomorrow " : "on " + LaterDay.name(day.date, today) + " ") + at;
    }

    /** Scheduled at any time {@link #near} gives. */
    private static VoiceCommand schedule(String who, String words, String when, java.time.LocalDate today, java.time.LocalDateTime now) {
        if (!when.startsWith("on ")) return later(who, words, when);
        LaterDay.Day day = LaterDay.find(when.toLowerCase(Locale.ROOT).replaceFirst("^on [a-z]+, ", "on "), today, 0); // "on Monday, 28 December": the date
        return day == null || day.date == null ? null : later(who, words, day, when.substring(when.lastIndexOf("at ") + 3), now);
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
