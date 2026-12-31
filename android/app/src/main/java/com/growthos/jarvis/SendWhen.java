package com.growthos.jarvis;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;
import java.util.function.Function;

/**
 * A greeting for a day, a part of the day or midnight, wherever the owner says it: "priya ko parso good morning bhejna",
 * "priya ki ellundi happy birthday cheppu", "schedule good night to priya on sunday at 10", "priya ki ardharatri happy birthday
 * pampu". They were not understood, or the day went out as a part of the message. The day is taken out, the rest is read like
 * any other message, and only words that are whole without a day (a wish, or what stands after "message pampu") are sent later.
 * Everything is read back before it is saved. Plain Java (unit-tested).
 */
final class SendWhen {
    private SendWhen() { }

    private static final Pattern SENDS = Pattern.compile("\\b(?:send|schedule|message|msg|text|wish|whatsapp|pamp[a-z]+|pettu|bhej[a-z]*|bolo|bol|cheppu|cheppandi|kehna|bolna)\\b");
    private static final Pattern NEAR = Pattern.compile("^(?:(today|tonight|aaj|ivala|ivvala|ee ?roju)|(tomorrow|kal|repu))(?:\\s+(?:ko|ki))?(?![a-z\\d'])"), NEXT_WEEK = Pattern.compile("^(?:next week|agle hafte|agla hafta|vac+h+e vaa?ram)(?:\\s+(?:ko|ki|lo|mein|me))?(?![a-z\\d])");
    private static final Pattern MIDNIGHT = Pattern.compile("^(?:at\\s+)?(?:ardha\\s?raa?tri|aa?dhi raat|(?:12\\s+)?midnight|((?:raat|raa?tri)\\s+(?:ke\\s+|ko\\s+)?(?:12|baarah|barah|pannendu|pannendinti)(?:\\s+(?:baje|gantalaku))?|night\\s+(?:at\\s+)?12(?![\\d:.])))(?:\\s+(?:ko|ki|ku|mein|me|lo))?(?![a-z\\d])");
    private static final Pattern PART = Pattern.compile("^(?:in the |at )?(subah|savere|udayam|poddunna|poddunne|morning|dopahar|madhyahnam|afternoon|shaam|sham|saa?yantram|evening|raat|raa?tri|night)(?:\\s+(?:ko|ki|lo|mein|me))?(?![a-z\\d])");
    private static final Pattern CLOCK = Pattern.compile("^(?:at\\s+(\\d{1,2}(?:[:. ]\\d{2})?)\\s*(am|pm)?(?:\\s+o'?clock)?|(\\d{1,2}(?:[:. ]\\d{2})?)\\s*(?:(am|pm)|baje|gantalaku|gantalaki|ki|ku))(?:\\s+(?:ko|ki|ku))?(?![a-z\\d])");
    private static final Pattern OFTEN = Pattern.compile("\\b(?:every|each|daily|weekly|monthly|har|roz|rozana|roju|prathi|prati)\\b(?<!\\bee roju)");
    /** "good morning", "shubh ratri": the part of the day belongs to the wish. */
    private static final Pattern WISHED = Pattern.compile("(?:good|shubh?a?|su|happy|gud|the)\\s$");
    private static final Pattern AFTER_MESSAGE = Pattern.compile("^(?:oka\\s+|ek\\s+|a\\s+)?(?:whatsapp\\s+)?(?:message|msg)\\s+(?:pamp[a-z]+|pettu|bhej[a-z]*|kar[a-z]*|chey[a-z]*)\\b");

    /** When it goes, and the sentence without it. */
    static final class When {
        LocalDate date;
        boolean today, week, midnight, beforeMessage;
        /** The day has a name ("friday", "tomorrow"), and "raat 12 baje" is at the end of it. */
        boolean named, twelve;
        String part, clock, half, rest;
        boolean any() { return date != null || today || week || midnight || part != null || clock != null; }
    }

    /** The first when-words cut out of the sentence, or null. */
    static When cut(String t, LocalDate today) {
        for (int i = 0; i >= 0 && i < t.length(); i = t.indexOf(' ', i) < 0 ? -1 : t.indexOf(' ', i) + 1) {
            if (WISHED.matcher(t.substring(0, i)).find()) continue;
            When w = new When();
            int p = i;
            while (true) {
                int n = piece(t, p, w, today);
                if (n < 0) break;
                p = n < t.length() && t.charAt(n) == ' ' ? n + 1 : n;
                if (p >= t.length()) break;
            }
            if (!w.any()) continue;
            w.rest = VoicePatterns.oneSpace(t.substring(0, i) + " " + t.substring(Math.min(p, t.length()))).trim();
            w.beforeMessage = AFTER_MESSAGE.matcher(t.substring(Math.min(p, t.length()))).find();
            return w;
        }
        return null;
    }

    /** Reads one piece of a time at p into w: where it ends, or -1. */
    private static int piece(String t, int p, When w, LocalDate today) {
        String s = t.substring(p);
        Matcher m;
        if (!w.midnight && w.clock == null && (m = MIDNIGHT.matcher(s)).find()) { w.midnight = true; w.twelve = m.group(1) != null; return p + m.end(); }
        if (w.date == null && !w.today && !w.week) {
            if ((m = NEAR.matcher(s)).find()) {
                if (m.group(1) != null) { w.today = true; if (m.group(1).equals("tonight")) w.part = "night"; } else { w.date = today.plusDays(1); w.named = true; }
                return p + m.end();
            }
            if ((m = NEXT_WEEK.matcher(s)).find()) { w.week = true; return p + m.end(); }
            LaterDay.Day d = LaterDay.find(t, today, p);
            if (d != null && d.start == p && d.date != null && !d.date.isBefore(today)) { w.date = d.date; w.named = d.weekday; return d.end; }
        }
        if (w.clock == null && !w.midnight && (m = CLOCK.matcher(s)).find()) { w.clock = m.group(1) != null ? m.group(1) : m.group(3); w.half = m.group(2) != null ? m.group(2) : m.group(4); return p + m.end(); }
        if (w.part == null && (m = PART.matcher(s)).find()) { w.part = m.group(1); return p + m.end(); }
        return -1;
    }

    /** What is to be sent, to whom and when: time is null when it wasn't said. */
    private static final class Job {
        VoiceCommand to;
        When when;
        String time;
    }

    private static Job job(String t, VoiceCommand c, LocalDate today, Function<String, VoiceCommand> reader) {
        if (t.length() > 170 || !SENDS.matcher(t).find() || OFTEN.matcher(t).find()) return null;
        if (c.type != VoiceCommand.Type.UNKNOWN && c.type != VoiceCommand.Type.SEND_MESSAGE || c.type == VoiceCommand.Type.SEND_MESSAGE && (c.sendAsSaid || EndsInTime.wish(plain(c.message)) && cut(plain(c.target), today) == null)) return null; // "send good morning to priya on friday": the day stands in the name
        When w = cut(t, today);
        if (w == null || w.rest.isEmpty()) return null;
        VoiceCommand v = reader.apply(sent(w.rest));
        When more = v == null || v.type != VoiceCommand.Type.SEND_MESSAGE || !EndsInTime.wish(plain(v.message)) ? cut(w.rest, today) : null; // "kal priya ko subah good morning bhejna"
        if (more != null && (w.date == null && !w.today && !w.week || more.date == null && !more.today && !more.week) && (w.clock == null && !w.midnight || more.clock == null && !more.midnight) && (w.part == null || more.part == null)) {
            VoiceCommand both = reader.apply(sent(more.rest));
            if (both != null && both.type == VoiceCommand.Type.SEND_MESSAGE) {
                v = both;
                if (w.date == null) { w.date = more.date; w.named = more.named; }
                if (w.clock == null) { w.clock = more.clock; w.half = more.half; }
                if (w.part == null) w.part = more.part;
                w.today |= more.today; w.week |= more.week; w.midnight |= more.midnight; w.twelve |= more.twelve; w.beforeMessage |= more.beforeMessage;
            }
        }
        if (v == null || v.type != VoiceCommand.Type.SEND_MESSAGE || v.message.isEmpty() || Reword12.nobody(v.target) || v.target.isEmpty()) return null;
        String words = plain(v.message);
        if (!EndsInTime.wish(words) && !w.beforeMessage) return null; // "priya ko kal aana bolo": the day is in what is said to Priya
        Job j = new Job();
        j.to = v;
        j.when = w;
        j.time = w.midnight ? "12 am" : w.clock != null ? AskUnclear.clock(w.clock + (w.half == null ? "" : " " + w.half), w.part) : w.part != null ? hour(w.part) : w.date != null ? own(words) : null;
        if (w.clock != null && j.time == null) return null;
        if (w.named && (w.twelve || Midnight.night(w.part) && j.time != null && j.time.matches("12\\b.* am"))) w.date = w.date.plusDays(1); // "kal raat 12 baje"
        return j;
    }

    /** "schedule good night to priya" is "send good night to priya"; "wish priya happy birthday" is read as it is. */
    private static String sent(String rest) { return rest.replaceFirst("^schedule (?!(?:a |an )?(?:message|msg|text|whatsapp|meeting|call|event)\\b)(.+?) (?:to|for) ", "send $1 to ").replaceFirst("^schedule (?:to )?send ", "send "); }

    private static String plain(String words) { return Reword12.plain(words); }

    /** The hour Jarvis uses for a part of the day. */
    static String hour(String part) { return part.matches("subah|savere|udayam|poddunn[ae]|morning") ? "8 am" : part.matches("dop.*|madh.*|after.*") ? "2 pm" : part.matches("shaam|sham|sa.*|evening") ? "6 pm" : "9 pm"; }

    /** The hour of a greeting that has one: "good morning" on Friday goes at 8 AM. Null for the others. */
    private static String own(String words) {
        return words.matches("(?:good ?morning|gm|su?prabha+t|shubh? prabhat|s(?:h)?ubho?dayam)\\b.*") ? "8 am" : words.matches("good ?afternoon\\b.*") ? "1 pm" : words.matches("good ?evening\\b.*|shubh? sandhya\\b.*") ? "6 pm"
                : words.matches("(?:good ?night|gn|shubh? ra+tri|s(?:h)?ubha ?ra+tri|sweet dreams)\\b.*") ? "9 pm" : null;
    }

    /** The hour a greeting goes at every day when none was said: its own, or 9 AM. */
    static String usual(String words) { String at = own(plain(words)); return at == null ? "9 am" : at; }

    /** The message for later when its time is known, the message for now when only "today" was said, else null. */
    static VoiceCommand read(String t, VoiceCommand c, LocalDateTime now, Function<String, VoiceCommand> reader) {
        Job j = job(t, c, now.toLocalDate(), reader);
        if (j == null || j.when.week) return null;
        if (j.time == null) return j.when.today && j.when.date == null ? j.to : null; // "priya ko aaj happy birthday bhejo"
        String spec = spec(j.when.date, j.time, now);
        if (spec == null) return null;
        VoiceCommand v = new VoiceCommand(VoiceCommand.Type.SEND_LATER, j.to.target, j.to.message);
        v.when = spec;
        return v;
    }

    /** date null: the next time it is that hour. */
    private static String spec(LocalDate date, String time, LocalDateTime now) {
        if (date == null) return ScheduledMessages.spec("at " + time);
        if (date.equals(now.toLocalDate().plusDays(1))) return ScheduledMessages.spec("tomorrow at " + time);
        return LaterDay.on(LaterDay.find(on(date), now.toLocalDate(), 0), ScheduledMessages.spec("tomorrow at " + time), now);
    }

    private static String on(LocalDate d) { return "on " + d.getDayOfMonth() + " " + d.getMonth().name().toLowerCase(Locale.ROOT) + " " + d.getYear(); }

    /** "priya ki ellundi happy birthday cheppu": "What time on Saturday, 2 January, Boss?"; "next week": which day. Null when nothing is missing. */
    static AskUnclear.Ask ask(String heard, String t, VoiceCommand c, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        Job j = job(t, c, today, VoiceCommand::parse);
        if (j == null || j.time != null && !j.when.week || !j.when.week && j.when.date == null) return null;
        final String words = HindiScript.has(heard) ? HindiScript.original(heard, j.to.message) : TeluguScript.has(heard) ? TeluguScript.original(heard, j.to.message) : j.to.message, who = j.to.target;
        final LocalDate date = j.when.date;
        final String part = j.when.part, time = j.time;
        if (j.when.week) {
            final LocalDate monday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
            return new AskUnclear.Ask("Which day next week, Boss?") {
                @Override String complete(String answer) {
                    When w = cut(Reword12.plain(answer == null ? "" : answer), monday);
                    LocalDate d = w == null ? null : w.date;
                    if (d == null || d.isBefore(today)) return null;
                    String at = w.clock != null ? AskUnclear.clock(w.clock + (w.half == null ? "" : " " + w.half), w.part) : w.part != null ? hour(w.part) : time != null ? time : own(plain(words)) != null ? own(plain(words)) : "9 am";
                    return at == null ? null : "schedule a message to " + who + " " + on(d) + " at " + at + " saying " + words;
                }
            };
        }
        final boolean tomorrow = date.equals(today.plusDays(1));
        return new AskUnclear.Ask("What time " + (tomorrow ? "tomorrow" : "on " + LaterDay.name(date, today)) + ", Boss?") {
            @Override String complete(String answer) {
                String at = AskUnclear.clock(answer == null ? "" : Reword12.plain(answer), part);
                return at == null ? null : "schedule a message to " + who + " " + (tomorrow ? "tomorrow" : on(date)) + " at " + at + " saying " + words;
            }
        };
    }

    /**
     * Another time in the answer to "tomorrow at 8:00 AM I'll send good morning to Priya. Okay?" ("no, at 9", "make it 9 30",
     * "subah 7 baje"): the same day then, or null when the answer names none.
     */
    static String otherTime(String when, String answer) {
        if (when == null || answer == null || !when.matches("\\S+ \\d{2}:\\d{2}")) return null;
        String a = Reword12.plain(answer).replaceFirst("^(?:(?:no|nope|nahi|nahin|vaddu|kaadu|yes|ok|okay|haan|avunu|but|make it|send it|change it to|change to)\\s+)+", "").replaceFirst("\\s+(?:karo|kar do|chey|cheyyi|pampu|bhejo)$", "");
        if (!a.matches(".*\\d.*") || a.length() > 40) return null;
        int cut = when.length() - 5, h = Integer.parseInt(when.substring(cut, cut + 2));
        When w = cut(a, LocalDate.now());
        String part = w != null && w.part != null ? w.part : h < 12 ? "morning" : h < 17 ? "afternoon" : h < 20 ? "evening" : "night";
        String at = AskUnclear.clock(w != null && w.clock != null ? w.clock + (w.half == null ? "" : " " + w.half) : a.replaceFirst("^(?:at|to) ", ""), part);
        String spec = at == null || w != null && (w.date != null || w.today || w.week) ? null : ScheduledMessages.spec("tomorrow at " + at);
        return spec == null ? null : when.substring(0, cut) + spec.substring(spec.length() - 5);
    }

    // ---------- "remind amma to take medicine at 8 pm": a message to her then ----------

    private static final String NOT_THEM = "(?!(?:me|us|myself|ourselves|about|to|the|a|an|every|each|at|on|in|by|tomorrow|today|tonight|again|that|this|it|everyone|everybody|all|people|someone)\\b)";
    private static final Pattern THEM = Pattern.compile("^(?:please )?(?:remind|give a reminder to|send a reminder to) " + NOT_THEM + "((?:my )?[a-z]+) (.+)$"), TASK = Pattern.compile("^(to|about|that|of) (.+)$");
    private static final Pattern THEIR = Pattern.compile("\\b(take|bring|wear|carry|charge|pack|finish|do|submit|pay|eat|have|drink|check|call) (?:her|his|their) ");

    /** "remind priya to call me", "remind amma to take medicine every day at 8 pm": a message to them, now or at that time (read back first). Null for "remind me". */
    static VoiceCommand remindThem(String t, LocalDateTime now) {
        Matcher m = t.contains("remind") && t.length() <= 170 ? THEM.matcher(t) : null;
        if (m == null || !m.matches()) return null;
        String who = m.group(1), rest = m.group(2);
        Matcher task = TASK.matcher(rest);
        String[] at = null; // {the rest without the time, the spec}
        for (int i = 0; i < 2 && !task.matches(); i++) { // "remind amma at 8 pm to ...", "remind ravi kumar to ..."
            int to = 0;
            while (at == null && (to = next(rest, to)) > 0) { String spec = Pattern.compile("^(?:to|about|that|of) ").matcher(rest.substring(to)).find() ? when(rest.substring(0, to - 1), now) : null; if (spec != null) at = new String[]{rest.substring(to), spec}; }
            if (at != null) rest = at[0];
            else if (i == 0 && rest.matches("[a-z]+ .+")) { who += " " + rest.substring(0, rest.indexOf(' ')); rest = rest.substring(rest.indexOf(' ') + 1); }
            else return null;
            task = TASK.matcher(rest);
        }
        if (!task.matches()) return null;
        String how = task.group(1), words = task.group(2);
        if (at == null && how.equals("to")) for (int i = 0; at == null && (i = next(words, i)) > 0; ) { String spec = when(words.substring(i), now); if (spec != null) at = new String[]{words.substring(0, i - 1), spec}; }
        if (at != null && how.equals("to") && !rest.equals(at[0])) words = at[0];
        words = THEIR.matcher(words).replaceAll("$1 your ").trim();
        String said = how.equals("that") ? "please remember that " + words : how.equals("to") ? "please remember to " + words : "please remember " + words;
        if (at == null) {
            if (who.matches("him|her|them")) return VoiceCommand.parse("message " + who + " " + said);
            VoiceCommand v = VoiceCommand.message(who, said);
            v.sendAsSaid = true; // "to call me tomorrow at 5" was looked at already
            return v;
        }
        VoiceCommand v = new VoiceCommand(VoiceCommand.Type.SEND_LATER, who, said);
        v.when = at[1];
        return v;
    }

    private static int next(String t, int i) { int s = t.indexOf(' ', i); return s < 0 ? -1 : s + 1; }

    /** The spec for words that are only a time with its hour ("tomorrow at 5", "every day at 8 pm"), or null. */
    private static String when(String s, LocalDateTime now) {
        String every = RepeatingMessages.spec(s);
        if (every != null) return every;
        When w = new When();
        for (int p = 0; p < s.length(); ) {
            int n = piece(s, p, w, now.toLocalDate());
            if (n < 0) return null;
            p = n < s.length() && s.charAt(n) == ' ' ? n + 1 : n;
        }
        if (w.week || w.clock == null && !w.midnight) return null; // "to call me tomorrow": now, with the day in the words
        String time = w.midnight ? "12 am" : AskUnclear.clock(w.clock + (w.half == null ? "" : " " + w.half), w.part);
        return time == null ? null : spec(w.date, time, now);
    }

    // ---------- "send photo to priya in the evening" ----------

    private static final Pattern THING = Pattern.compile("(?:an? |the |this |that |my |these |those |some |our |new )*(?:photos?|pictures?|pics?|images?|videos?|files?|documents?|docs?|pdfs?|(?:live |current )?location|stickers?|gifs?|audio|voice (?:message|note|msg)s?|contacts?|screenshots?|songs?|selfies?)");
    private static final Pattern SEND_THING = Pattern.compile("^(?:send|share|forward) (.+?) to ((?:my )?[a-z]+(?: [a-z]+)?)$"), SEND_THING_IN = Pattern.compile("^([a-z]+(?: [a-z]+)?) ?(?:ko|ki|ku) (.+?) (?:bhejna|bhejo|bhej do|bhej dena|pampu|pampandi|pampinchu|pampali|share karo|share chey)$");

    /** "photo", "the pdf", "my location": Jarvis can't send these later by itself. */
    static boolean thing(String words) { return THING.matcher(words).matches(); }

    /** "send the pdf to ravi tomorrow at 9" opened the chat at once: "I can't send that later by myself, Boss. Shall I remind you then?" Null for anything else. */
    static AskUnclear.Ask thing(String t, LocalDateTime now) {
        if (t.length() > 120 || !Pattern.compile("^(?:send|share|forward) |\\b(?:bhej|pamp|share)").matcher(t).find()) return null;
        When w = cut(t, now.toLocalDate());
        if (w == null || w.today && w.part == null && w.clock == null) return null;
        Matcher m = SEND_THING.matcher(w.rest);
        boolean in = !m.matches();
        if (in && !(m = SEND_THING_IN.matcher(w.rest)).matches() || !thing(m.group(in ? 2 : 1)) || Reword12.nobody(m.group(in ? 1 : 2))) return null;
        String time = w.midnight ? "12 am" : w.clock != null ? AskUnclear.clock(w.clock + (w.half == null ? "" : " " + w.half), w.part) : w.part != null ? hour(w.part) : null;
        if (w.clock != null && time == null) return null;
        final String day = w.week ? "on monday " : w.date == null ? "" : w.date.equals(now.toLocalDate().plusDays(1)) ? "tomorrow " : on(w.date).replaceFirst(" \\d{4}$", "") + " ";
        final String remind = "remind me " + day + (time == null ? "" : "at " + time + " ") + "to send " + m.group(in ? 2 : 1) + " to " + m.group(in ? 1 : 2);
        return new AskUnclear.Ask("I can't send that later by myself, Boss. Shall I remind you then?") {
            @Override String complete(String answer) { return VoiceCommand.isYes(answer) ? remind : null; }
        };
    }
}
