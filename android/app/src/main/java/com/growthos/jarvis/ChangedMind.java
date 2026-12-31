package com.growthos.jarvis;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

/**
 * A call or a message that is not for the first name said, or not for now:
 * <ul>
 * <li>"message rahul no message priya hi" put "priya hi" in Rahul's chat; "send hi to rahul no don't" still made it.</li>
 * <li>"rahul ko bolo aa raha hu aur priya ko bolo mat aana" told Rahul what was meant for Priya.</li>
 * <li>"call priya on friday", "call priya on 28 december at 5 pm" asked to call at once; now a reminder for then.</li>
 * <li>"send hi to priya in the morning" was sent at once.</li>
 * </ul>
 * Pure Java (unit-tested).
 */
final class ChangedMind {
    private ChangedMind() { }

    /** What the owner says when nothing is to be done any more. */
    static final String NOTHING = "never mind";

    private static final String NAME = "((?:my\\s+)?[a-z]{2,}(?:\\s[a-z]+)?)", KO = "\\s?(?:ko|ki|ku)\\s+";
    private static final String NO = "(?:(?:no|nope|nahi|nahin|kaadu|kadu|vaddu|sorry|wait|oh|i mean|not him|not her)\\s+)+";
    private static final String SEND = "(?:pampu|pampinchu|pampandi|pettu|bhejo|bhej do|bhejna|bolo|bol do|cheppu)";
    private static final Pattern AGAIN = Pattern.compile("^(?:message|msg|text|whatsapp|tell|send\\s+(?:a\\s+)?(?:message|msg|text)\\s+to)\\s+" + NAME + "\\s+" + NO + "((?:message|msg|text|whatsapp|tell|send\\s+(?:a\\s+)?(?:message|msg|text)\\s+to)\\s+([a-z]+)\\b.*)$");
    private static final Pattern MEAN = Pattern.compile("^(message|msg|text|whatsapp|tell)\\s+" + NAME + "\\s+(?:(?:no|sorry|oh|wait)\\s+)*(?:i mean|no sorry|sorry no)\\s+(?:to\\s+)?(([a-z]+)\\s+.+)$");
    private static final Pattern MEAN_LAST = Pattern.compile("^send\\s+(.+?)\\s+to\\s+" + NAME + "\\s+" + NO + "(?:to\\s+)?([a-z]+(?:\\s[a-z]+)?)$");
    private static final Pattern MEAN_END = Pattern.compile("^(message|msg|text|whatsapp|tell)\\s+([a-z]+)\\s+(.+?)\\s+(?:no sorry|sorry no|no i mean|sorry i mean|i mean|no no)\\s+(?:to\\s+)?([a-z]+)$");
    private static final Pattern AGAIN_IN = Pattern.compile("^([a-z]+)" + KO + "(.+?)\\s+" + SEND + "\\s+" + NO + "(([a-z]+)" + KO + ".*" + SEND + "\\b.*)$");
    private static final Pattern NAME_LAST = Pattern.compile("^([a-z]+)(" + KO + "(?:message|msg|call|phone)\\s+(?:karo|kar do|chey|cheyyi|" + SEND + "))\\s+" + NO + "([a-z]+)\\s?(?:ko|ki|ku)$");

    /** "no don't" at the end takes the whole thing back. A bare "don't send it" may be the message itself, so only after a wish. */
    private static final Pattern BACK = Pattern.compile("^(?:(?:message|msg|text|whatsapp|tell|send|call|phone)\\s+.+\\s+(?:no|wait|no no|no wait)\\s+(?:don'?t|do not|cancel|stop|leave it|never mind|forget it)(?:\\s+(?:send|call|message|text)?(?:\\s*(?:it|that|him|her|them))?)?"
            + "|(?:call|phone)\\s+[a-z]+(?:\\s[a-z]+)?\\s+(?:don'?t(?:\\s+call)?|cancel(?: it)?|stop|leave it|never mind|forget it))$");
    private static final Pattern BACK_WISH = Pattern.compile("^(?:message|msg|text|whatsapp|send)\\s+(.+?)\\s+(?:don'?t|do not)\\s+send(?:\\s+(?:it|that))?$");

    /**
     * "message rahul cancel", "rahul ki call chey vaddu le": nothing is done. "tell rahul cancel it" and "message rahul saying cancel" are for Rahul,
     * and so is "message rahul meeting cancel": two words before "cancel" are a name only when they are in the contacts.
     */
    private static final Pattern BACK_AT_ONCE = Pattern.compile("^(?:message|msg|text|whatsapp|send (?:a )?(?:message|msg|text) to)\\s+([a-z]+(?:\\s[a-z]+)?)\\s+(?:cancel(?: it| that)?|never mind|forget it|rehne do|vaddu(?: le)?|vaddule)$"
            + "|^[a-z]+(?:\\s[a-z]+)?\\s?(?:ko|ki|ku)\\s+(?:call|phone|message|msg)\\s+(?:karo|kar do|karna|lagao|chey|cheyyi|cheyi|bhejo|pampu|pettu)\\s+(?:vaddu(?: le)?|vaddule|oddu|nako|rehne do|mat karo|nahi|cancel(?: karo| chey)?|aagu|ruko)$");
    /** "message rahul no priya hi": the second name, when the words after it start like a message. "Tell rahul no priya is late" stays for Rahul. */
    private static final Pattern NO_NAME = Pattern.compile("^(message|msg|text|whatsapp|tell)\\s+((?:my\\s+)?[a-z]+(?:\\s[a-z]+)??)\\s+(?:(?:no|nahi|kaadu|sorry|wait)\\s+)+(?:to\\s+)?([a-z]+)\\s+((?:i|i'm|im|i'll|we|we're|please|pls|(?:can|could|will|are|did|do|have) (?:you|we)|what|where|when|why|how|come|call|send|bring|let's|lets|let|don't|ok|okay|you|your|good|happy|hi|hello|hey|thanks|thank|meet|wait|get|buy|take|give|tell|merry)\\b.*)$");
    private static final Pattern NO_NAME_LAST = Pattern.compile("^(message|msg|text|whatsapp|tell)\\s+([a-z]+)\\s+(.+?)\\s+(?:(?:no|nahi|kaadu|wait|sorry)\\s+)+(?:to\\s+)?([a-z]+)$");
    /** "tell rahul i am coming and priya to wait": the second person's part has no "tell" of its own. */
    private static final Pattern AND_NAME = Pattern.compile("^((?:tell|message|msg|text|inform)\\s+(?:my\\s+)?([a-z]+)\\s+.+?)\\s+and\\s+((?:my\\s+)?([a-z]+)\\s+(?:to|that)\\s+\\S.*)$");

    /** The sentence as it was meant in the end; any other sentence as it is. contact = this name is in the contacts. */
    static String fix(String text, Predicate<String> contact) {
        if (text == null || text.length() > 200) return text;
        String t = Reword12.plain(text);
        Matcher m;
        if (BACK.matcher(t).matches() || (m = BACK_AT_ONCE.matcher(t)).matches() && (m.group(1) == null || m.group(1).indexOf(' ') < 0 || m.group(1).startsWith("my ") || contact.test(m.group(1)))) return NOTHING;
        if ((m = BACK_WISH.matcher(t)).matches()) for (String w = m.group(1).replaceFirst("\\s+to\\s+[a-z]+(?:\\s[a-z]+)?$", ""); ; w = w.substring(w.indexOf(' ') + 1)) {
            if (EndsInTime.wish(w)) return NOTHING;
            if (w.indexOf(' ') < 0) break;
        }
        if ((m = AGAIN.matcher(t)).matches() && contact.test(m.group(3))) return m.group(2);
        if ((m = MEAN.matcher(t)).matches() && contact.test(m.group(4))) return m.group(1) + " " + m.group(3);
        if ((m = MEAN_LAST.matcher(t)).matches() && contact.test(m.group(3))) return "send " + m.group(1) + " to " + m.group(3);
        if ((m = MEAN_END.matcher(t)).matches() && contact.test(m.group(2)) && contact.test(m.group(4))) return m.group(1) + " " + m.group(4) + " " + m.group(3);
        if ((m = NO_NAME.matcher(t)).matches() && contact.test(m.group(3)) && contact.test(m.group(2))) return m.group(1) + " " + m.group(3) + " " + m.group(4);
        if ((m = NO_NAME_LAST.matcher(t)).matches() && contact.test(m.group(2)) && contact.test(m.group(4))) { // "message rahul good morning no priya", "message ravi kumar good night no priya"
            String words = m.group(3), less = words.replaceFirst("^[a-z]+ (?=.)", "");
            if (EndsInTime.wish(words) || EndsInTime.wish(less)) return m.group(1) + " " + m.group(4) + " " + (EndsInTime.wish(words) ? words : less);
        }
        if ((m = AND_NAME.matcher(t)).matches() && contact.test(m.group(2)) && contact.test(m.group(4)) && !m.group(1).matches(".* (?:tell|ask) [a-z]+")) return m.group(1) + " and tell " + m.group(3);
        if ((m = NAME_LAST.matcher(t)).matches() && contact.test(m.group(3))) return m.group(3) + m.group(2);
        if ((m = AGAIN_IN.matcher(t)).matches() && contact.test(m.group(4))) {
            String job = m.group(3);
            return job.matches("[a-z]+" + KO + SEND) ? m.group(4) + " ki " + m.group(2) + " pampu" : job.replaceFirst("(" + KO + ")(?:pampu|bhejo|pettu)\\s+(?=\\S)", "$1message pampu ");
        }
        String then = inTheMorning(t);
        if (then == null) then = callThen(t, LocalDate.now());
        return then == null ? text : then;
    }

    // ---------- two people ----------

    private static final String SAY = "(?:cheppu|cheppandi|bolo|bol do|bol dena|batao|bata do)";
    private static final Pattern BOTH_SAID = Pattern.compile("^([a-z]+" + KO + SAY + "\\s+.+?)\\s+(?:aur|mariyu|and)\\s+([a-z]+" + KO + SAY + "\\s+.+)$");

    /** "rahul ko bolo aa raha hu aur priya ko bolo mat aana": one message each, or null. */
    static List<String> both(String t) {
        Matcher m = BOTH_SAID.matcher(t);
        if (!m.matches()) return null;
        for (int i = 1; i <= 2; i++) {
            VoiceCommand v = VoiceCommand.parse(m.group(i));
            if (v.type != VoiceCommand.Type.SEND_MESSAGE || v.message.isEmpty() || Reword12.nobody(v.target)) return null;
        }
        return Arrays.asList(m.group(1), m.group(2));
    }

    // ---------- not for now ----------

    private static final Pattern PART_LAST = Pattern.compile("^(?:send|text|message)\\s+(.+?)\\s+to\\s+((?:my\\s+)?[a-z]+(?:\\s[a-z]+)?)\\s+(?:in the (morning|afternoon|evening)|at (night))$");

    /** "send hi to priya in the morning": the hour Jarvis uses for that part of the day, read back before it is set. */
    private static String inTheMorning(String t) {
        Matcher m = PART_LAST.matcher(t);
        if (!m.matches() || m.group(1).matches("(?:a |the )?(?:message|msg|text)") || SendWhen.thing(m.group(1))) return null;
        String part = m.group(3) == null ? m.group(4) : m.group(3);
        return "schedule a message to " + m.group(2) + " " + (part.equals("morning") ? "at 8 am" : part.equals("afternoon") ? "at 2 pm" : part.equals("evening") ? "at 6 pm" : "at 9 pm") + " saying " + m.group(1);
    }

    private static final Pattern LATER = Pattern.compile("^(?:send|text|message)\\s+(.+?)(?:\\s+to\\s+[a-z]+(?:\\s[a-z]+)?)?\\s+(?:later|after some time|after a while|in a while|in some time)$");
    private static final Pattern LATER_FIRST = Pattern.compile("^(?:thodi der (?:baad|mein|me)|baad (?:mein|me)|konchem sepu (?:tarvata|taruvata|ayyaka|aagi)|kaasepu (?:tarvata|aagi)|tarvata|taruvata|later|after some time)\\s+(.+)$");
    private static final Pattern EACH_FIRST = Pattern.compile("^(?:(?:har|prathi|prati|every)\\s+)?(roz|roju|rozana|day|din|daily|" + LaterDay.WEEK_WORDS + ")\\s+(?:ko\\s+|ki\\s+)?(?:(\\d{1,2}(?:[:. ]\\d{2})?\\s*(?:am|pm)?)\\s+(?:baje|ki|ku|gantalaku)?\\s*(?:ko\\s+)?)?(.+)$");
    private static final Pattern DAYS_FIRST = Pattern.compile("^(\\d{1,2}\\s+(?:din|days?|rojula|rojulu|rojul|hafte|weeks?|vaaraala)\\s+(?:ke\\s+)?(?:baad|tarvata|taruvata|later))\\s+(.+)$");

    /** "send hi to priya later", "priya ko har roz good morning bhejo", "2 rojula tarvata": a greeting for then, never now. Null: nothing to ask. */
    static AskUnclear.Ask whenToSend(String heard, VoiceCommand c) {
        if (c.type != VoiceCommand.Type.SEND_MESSAGE) return null;
        String said = Reword12.plain(heard), t = Reword12.plain(c.message);
        Matcher m;
        if ((m = EACH_FIRST.matcher(t)).matches() && t.matches("(?:har|prathi|prati|every|roz|roju|rozana|daily)\\b.*") && EndsInTime.wish(m.group(3))) {
            java.time.DayOfWeek day = AskUnclear.day(m.group(1));
            return asked(c, m.group(3), day == null ? "every day" : "every " + day.name().toLowerCase(java.util.Locale.ROOT), m.group(2));
        }
        if ((m = DAYS_FIRST.matcher(t)).matches() && EndsInTime.wish(m.group(2))) {
            LaterDay.Day d = LaterDay.find(m.group(1), LocalDate.now(), 0);
            return d == null || d.date == null ? null : asked(c, m.group(2), "on " + LaterDay.name(d.date, LocalDate.now()), null);
        }
        if ((m = LATER_FIRST.matcher(t)).matches() && EndsInTime.wish(m.group(1))) return asked(c, m.group(1), "", null);
        if ((m = LATER.matcher(said)).matches()) {
            if (EndsInTime.wish(t) || said.matches(".*\\sto\\s+[a-z]+(?:\\s[a-z]+)?\\s+(?:later|after .+|in .+)") && !t.matches(".*\\b(?:later|after|in)\\b.*")) return asked(c, c.message, "", null);
            if (t.matches("(?:after|in) (?:some time|a while)") && EndsInTime.wish(m.group(1))) return asked(c, m.group(1), "", null); // "send hi to priya after some time" sent "after some time"
        }
        return null;
    }

    /** day: "every day", "every sunday", "on Sunday, 27 December" or "" for any; clock: the time when it was said. */
    private static AskUnclear.Ask asked(VoiceCommand c, String words, String day, String clock) {
        return new EndsInTime.Asked(clock != null ? null : day.isEmpty() ? "When should I send it, Boss? Say a time, like at 6 PM." : "What time " + day + ", Boss?") {
            @Override VoiceCommand done(String a) {
                String t = clock != null ? clock : Reword12.plain(a), spec;
                if (day.isEmpty() && t.matches("(?:send it |right )?(?:now|abhi|ippudu|ippude)(?: bhejo| pampu)?")) {
                    VoiceCommand now = VoiceCommand.message(c.target, words);
                    now.sendAsSaid = true;
                    return now;
                }
                Matcher in = Pattern.compile("^(?:in|after) (\\d{1,3}) (?:minutes?|hours?)$").matcher(t);
                if (day.isEmpty() && in.matches()) spec = ScheduledMessages.spec(t.replaceFirst("^after", "in"));
                else {
                    boolean tomorrow = day.isEmpty() && t.matches(".*\\b(?:tomorrow|kal|repu)\\b.*");
                    String at = AskUnclear.clock(t.replaceAll("\\b(?:tomorrow|today|kal|repu|aaj)\\b", " ").trim(), null);
                    if (at == null) return null;
                    if (day.startsWith("every")) spec = RepeatingMessages.spec(day + " at " + at);
                    else if (day.isEmpty()) spec = ScheduledMessages.spec((tomorrow ? "tomorrow " : "") + "at " + at);
                    else spec = LaterDay.on(LaterDay.find(day.toLowerCase(java.util.Locale.ROOT).replaceFirst("^on [a-z]+, ", "on "), LocalDate.now(), 0), ScheduledMessages.spec("tomorrow at " + at), java.time.LocalDateTime.now());
                }
                if (spec == null) return null;
                VoiceCommand v = new VoiceCommand(VoiceCommand.Type.SEND_LATER, c.target, words);
                v.when = spec;
                return v;
            }
        };
    }

    /** "good night on saturday at 10" was offered for 10 AM: without am or pm, a greeting goes in its own half of the day. */
    static String forWish(String when, String words, String heard) {
        if (when == null || words == null || heard == null || !when.matches(".*\\S \\d\\d:\\d\\d")) return when;
        int cut = when.length() - 5, h = Integer.parseInt(when.substring(cut, cut + 2));
        String t = Reword12.plain(heard), w = Reword12.plain(words);
        // Only a time said in this sentence, not one from an answer ("10 am").
        if (!t.matches(".*(?<![\\d:])0?" + (h % 12 == 0 ? 12 : h % 12) + "(?!\\d).*") || t.matches(".*(?:\\d ?|\\b)(?:am|pm|a m|p m)\\b.*") || t.replace(w, " ").matches(".*\\b(?:in the|" + PART + ")\\b.*")) return when;
        boolean morning = w.matches("(?:good ?morning|gm|su?prabha+t|shubh? prabhat|s(?:h)?ubho?dayam)\\b.*"), night = w.matches("(?:good ?(?:night|evening)|gn|shubh? ra+tri|s(?:h)?ubha ?ra+tri|sweet dreams)\\b.*");
        int to = morning && h >= 16 && h <= 23 && !t.matches(".*\\b" + h + "\\b.*") ? h - 12 : night && h >= 5 && h <= 11 ? h + 12 : h;
        return when.substring(0, cut) + String.format(java.util.Locale.ROOT, "%02d", to) + when.substring(cut + 2);
    }

    private static final Pattern REPEATS = Pattern.compile("\\b(?:every|each|har|prathi|prati|roju|roz|rozana|daily|weekly|monthly)\\b");
    private static final String PART = "(?:subah|savere|udayam|poddunna|morning|dopahar|madhyahnam|afternoon|shaam|sham|sayantram|saayantram|evening|raat|ratri|raatri|night)";
    private static final Pattern CLOCK = Pattern.compile("\\b(?:at\\s+)?(\\d{1,2}(?:[:. ]\\d{2})?)(?:\\s*(am|pm))?\\b(?:\\s+(?:o'?clock|baje|gantalaku|gantalaki|ki|ku))?"), IN_PART = Pattern.compile("\\b(?:in the |at )?(" + PART + ")\\b(?: (?:ko|ki)\\b)?");
    private static final Pattern CALL = Pattern.compile("^(?:(?:video|whatsapp|voice)\\s+)*(?:call|phone|ring|dial)\\s+(?:to\\s+)?([a-z]+\\s+(?:and|aur)\\s+[a-z]+|(?:my\\s+|the\\s+)?[a-z]{2,}(?:\\s[a-z]+)?)$|^" + NAME + "\\s?(?:ko|ki|ku)\\s+(?:(?:video|whatsapp|voice)\\s+)?(?:call|phone)\\s+(?:karo|kar do|karna|lagao|laga do|chey|cheyyi|cheyi|kottu)$");
    static final Pattern NUMBER = Pattern.compile("(?<![\\d:])\\+?\\d[\\d ]{6,13}\\d(?![\\d:])");
    private static final Pattern SOME_DAY = Pattern.compile("\\b(?:next week|agle hafte|vachh?e vaa?ram|after (?:lunch|dinner|breakfast|work|office|some time|a while)|later)\\b");

    /** "call priya on 28 december at 5 pm": "remind me on 28 december at 5 pm to call priya", or null when the call is for now. */
    static String callThen(String t, LocalDate today) {
        Matcher number = NUMBER.matcher(t);
        if (number.find()) { // "call 9876543210 on friday at 5": the digits are no time
            String then = callThen(t.substring(0, number.start()) + "qznumber" + t.substring(number.end()), today);
            return then == null ? null : then.replace("qznumber", number.group());
        }
        if (!t.matches(".*\\b(?:call|phone|ring|dial)\\b.*") || REPEATS.matcher(t).find()) return null;
        Matcher some = SOME_DAY.matcher(t);
        if (some.find()) {
            Matcher c = CALL.matcher(cut(t, some.start(), some.end()));
            return c.matches() && !Reword12.nobody(who(c)) ? "remind me to call " + who(c) : null; // Jarvis asks when
        }
        LaterDay.Day d = LaterDay.find(t, today, 0);
        if (d == null || d.date == null || !d.date.isAfter(today)) return null;
        String rest = cut(t, d.start, d.end), at = "";
        String part = null;
        Matcher p = IN_PART.matcher(rest);
        if (p.find()) { part = p.group(1); rest = cut(rest, p.start(), p.end()); }
        Matcher k = CLOCK.matcher(rest);
        if (k.find()) {
            at = AskUnclear.clock(k.group(1) + (k.group(2) == null ? "" : " " + k.group(2)), part);
            if (at == null) return null;
            rest = cut(rest, k.start(), k.end());
        } else if (part != null) at = part.matches("subah|savere|udayam|poddunna|morning") ? "9 am" : part.matches("dop.*|madh.*|aft.*") ? "2 pm" : part.matches("ra.*|night") ? "9 pm" : "6 pm";
        Matcher c = CALL.matcher(rest.replaceFirst("\\s+(?:at|on|for)$", ""));
        if (!c.matches() || Reword12.nobody(who(c))) return null;
        String how = rest.contains("video") ? "video call " : rest.contains("whatsapp") ? "whatsapp call " : "call ";
        String day = d.date.getDayOfMonth() + " " + d.date.getMonth().name().toLowerCase(java.util.Locale.ROOT);
        return "remind me on " + day + (at.isEmpty() ? "" : " at " + at) + " to " + how + who(c);
    }

    private static String who(Matcher c) { return c.group(1) != null ? c.group(1) : c.group(2); }
    private static String cut(String t, int from, int to) { return (t.substring(0, from) + " " + t.substring(to)).replaceAll("\\s+", " ").trim(); }

    // ---------- reminders ----------

    private static final Pattern FOR_ME = Pattern.compile("^(?:naa?ku|mujhe|muje)\\s+((?:har|roz|rozana|roju|prathi|prati|daily)\\s.+\\s(?:gurth?u\\s*\\S+|yaad\\s+\\S+(?:\\s\\S+)?))$");
    private static final Pattern ONE_DAY = Pattern.compile("^remind me to (.+?) (tomorrow|today|tonight)((?: (?:at|by) \\d{1,2}(?:[:. ]\\d{2})?(?: ?(?:am|pm))?)?)$");
    private static final Pattern REPEAT_WORD = Pattern.compile("\\b(?:every ?day|daily|weekly|monthly|quarterly|yearly|weekdays?|fortnightly|half ?yearly)\\b");

    /**
     * "naku roju 7 ki yoga gurthu chey" rang once; "remind me to join the daily standup tomorrow at 10" rang every day. The
     * same said so that it is read right, or null.
     */
    static String reminder(String t) {
        Matcher m = FOR_ME.matcher(t);
        if (m.matches()) return m.group(1);
        if (!(m = ONE_DAY.matcher(t)).matches()) return null;
        String task = m.group(1);
        if (!REPEAT_WORD.matcher(task).find() || task.matches(".*\\b(?:from|starting|start|every ?day|daily|weekly|monthly|weekdays)")) return null; // "every day from tomorrow"
        return "remind me " + m.group(2) + (m.group(3).isEmpty() ? "" : m.group(3)) + " to something";
    }

    /** "har 2 din mein 7 baje paani dena yaad dilana" was set for 9 AM with "7" in its words: read whole, with its own time; else null. */
    static VoiceCommand repeats(String t) {
        if (!Pattern.matches(".*\\b(?:yaad|gurth?u)\\b.*", t) || !Pattern.matches(".*\\d\\s+(?:baje|ki|ku|gantalaku|gantalaki)\\b.*", t)) return null;
        String said = Pattern.replaceFirst(Pattern.replaceAll(t, "\\b(?:prathi|prathee|pratee)\\b", "prati"), "\\b(\\d{1,2}(?:[:. ]\\d{2})?)\\s+(?:ki|ku)\\s", "$1 gantalaku ");
        String[] r = MoreRepeats.parse(said);
        if (r == null) r = MonthlyReminder.parse(said);
        if (r != null && r[1].equals("moto14:monthly") && !said.equals(t.replaceAll("\\b(?:prathi|prathee|pratee)\\b", "prati"))) return null; // "prathi nela 5 ki": the 5th, not 5 o'clock
        return r == null ? null : new VoiceCommand(VoiceCommand.Type.valueOf(r[0]), r[1], r[2]);
    }

    /** The task of a sentence {@link #reminder} rewrote with "something" in its place, or null. */
    static String task(String t) { Matcher m = ONE_DAY.matcher(t); return m.matches() ? m.group(1) : null; }
}
