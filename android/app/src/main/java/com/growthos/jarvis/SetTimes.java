package com.growthos.jarvis;

/**
 * Messages and calls asked for on a repeat that only reminders have ("every 2 days", "every Monday and Thursday", "every
 * day except Sunday"). Without this, "send good morning to amma every 2 days at 7 am" was set for tomorrow only, "every day
 * except sunday" was offered for Sunday, and "roju 9 ki amma ki call chey" asked to call now. Jarvis says what it can do
 * instead, and sets nothing. Pure Java (unit-tested).
 */
final class SetTimes {
    private SetTimes() { }

    private static final String EACH = "(?:every|each|har|prati|prathi)";
    private static final String DAYS = MoreRepeats.ANY_DAY + "(?:(?:,? (?:and|aur|mariyu) |, ?| )(?:" + EACH + " )?" + MoreRepeats.ANY_DAY + ")+";
    private static final String LENGTH = "(?:days?|weeks?|months?|hours?|din|hafte|mahine|ghante|rojulaki|rojulaku|vaaraalaki|nelalaki|gantalaki)";
    /** Repeats a message can't have. */
    private static final Pattern MORE = Pattern.compile("\\b(?:" + EACH + " (?:other|alternate|second|\\d{1,3}|do|teen|rendu|moodu) (?:" + LENGTH + "|" + MoreRepeats.ANY_DAY + ")|(?:on )?alternate days?"
            + "|(?:on )?" + EACH + " (?:month|year|hour|mahine|saal|nela|fortnight)(?: on the \\d{1,2}(?:st|nd|rd|th)?)?"
            + "|(?:on )?(?:" + EACH + " )?(?:the )?(?:1st|first|2nd|second|3rd|third|4th|fourth|last) " + MoreRepeats.ANY_DAY + "(?: (?:of|in) (?:every|each|the) month)?"
            + "|(?:every ?day|daily|roz|roju|(?:every |on )?weekdays?) (?:except|but not)(?: on)? " + MoreRepeats.ANY_DAY + "(?: (?:and|aur) " + MoreRepeats.ANY_DAY + ")*"
            + "|(?:on )?" + EACH + " " + DAYS + "|on " + MoreRepeats.ANY_DAY + "(?:(?:,? and |, ?)" + MoreRepeats.ANY_DAY + ")+)\\b(?: (?:ko|ki)\\b)?");
    /** Any repeat, for calls. */
    private static final Pattern ANY = Pattern.compile("\\b(?:every ?day|daily|roz|rozana|roju|(?:every|on) (?:weekdays?|weekends?)|" + EACH + " (?:day|din|roz|roju|morning|afternoon|evening|night|" + MoreRepeats.ANY_DAY + "))\\b");
    private static final String PART = "(?:subah|savere|udayam|poddunna|dopahar|madhyahnam|shaam|sham|saayantram|sayantram|raat|ratri)";
    private static final Pattern CLOCK = Pattern.compile("\\b(?:" + PART + " )?(?:(?:at|by|around) (?:half past |quarter past |quarter to )?\\d{1,2}(?:[:. ]\\d{2})?(?: ?(?:am|pm))?|\\d{1,2}(?:[:. ]\\d{2})? ?(?:am|pm)|\\d{1,2}(?:[:. ]\\d{2})? (?:baje|ki|ku|gantalaku|gantalaki))\\b(?: (?:in the (?:morning|afternoon|evening)|at night|ko|ki)\\b)?");
    /** What comes after these is only ever words. */
    private static final Pattern WORDS = Pattern.compile("\\b(?:saying|that|telling|ani|bolo|cheppu|batao)\\b");
    private static final Pattern SEND = Pattern.compile("^(?:please )?(?:send|message|msg|text|whatsapp)\\b.*|.*\\b(?:bhejo|bhejna|bhej do|pampu|pampandi|pampinchu)$");

    /** What Jarvis answers instead of doing it, or null when there is nothing wrong. */
    static String cant(String heard, VoiceCommand c) {
        if (heard == null || c == null || heard.length() > 160) return null;
        String t = Reword12.plain(heard);
        String all = everyone(t, c);
        if (all != null) return all;
        if (c.type == VoiceCommand.Type.CALL) {
            if (!CLOCK.matcher(t).find() || !ANY.matcher(t).find() && !MORE.matcher(t).find()) return null;
            int and = c.target.contains(" and ") ? t.indexOf(" and ") : -1; // "call amma and send good morning to nanna every 2 days": about the message
            String other = and < 0 ? null : cant(t.substring(and + 5), VoiceCommand.parse(t.substring(and + 5)));
            return other != null ? other : "Boss, I can't call at set times by myself, but I can remind you. Say: remind me every day at 9 to call, and the name.";
        }
        boolean later = c.type == VoiceCommand.Type.SEND_LATER;
        if (later && RepeatingMessages.isRepeat(c.when)) return null;
        if (!later && c.type != VoiceCommand.Type.SEND_MESSAGE && c.type != VoiceCommand.Type.SMS && (c.type != VoiceCommand.Type.UNKNOWN || !SEND.matcher(t).matches())) return null;
        Matcher m = MORE.matcher(t), w = WORDS.matcher(t);
        if (!m.find() || w.find() && w.start() < m.start()) return null;
        String rest = MonthlyReminder.cut(t, m).trim();
        Matcher at = CLOCK.matcher(rest);
        if (at.find()) rest = MonthlyReminder.cut(rest, at).trim();
        boolean inWords = !c.message.isEmpty() && c.message.toLowerCase(java.util.Locale.ROOT).contains(m.group().trim());
        if (!(later && !inWords) && !greeting(rest)) return null; // "message ravi i go there every 2 days": the words
        return "Boss, I can repeat a message every day, on weekdays, at weekends or on one day of the week, but not " + m.group().trim().replaceFirst(" k[oi]$", "") + ". I haven't set anything.";
    }

    /** "send good morning to amma", "send amma happy birthday", "amma ko good morning bhejo": a wish, whole without its time. */
    private static boolean greeting(String t) {
        String s = t.replaceFirst("^(?:please )?(?:send|message|msg|text|whatsapp) ", "").replaceFirst(" (?:message )?(?:bhejo|bhejna|bhej do|pampu|pampandi|pampinchu)$", "").replaceFirst(" to [a-z]+(?: [a-z]+){0,4}$", "").trim();
        for (; !s.isEmpty(); s = s.contains(" ") ? s.substring(s.indexOf(' ') + 1) : "") if (EndsInTime.wish(s)) return true;
        return false;
    }

    private static final String ALL = "(?:everyone|everybody|(?:all|each)(?: of)?(?: my)? (?:contacts?|friends|people|numbers)|my (?:whole |entire )?contact list)";
    private static final Pattern TO_ALL = Pattern.compile("^(?:please )?(?:(?:message|msg|text|whatsapp|tell|wish|inform|remind) " + ALL + "\\b.*|(?:send|forward) .+ to " + ALL + "(?: (?:in|on|except|but) .+| at .+| tomorrow.*)?|send " + ALL + " .+)$"),
            TO_ALL_IN = Pattern.compile("(?!(?:message|msg|text|tell|ask|whatsapp|reply|remind) )(?:.* )?(?:sab ?ko|sabhi ko|sab logo(?:n)? ko|andari ?ki|andhari ?ki|andaru ki|vaa?llandariki) .*(?:bhejo|bhej do|bhej dena|bhejna|bolo|bol do|pampu|pampandi|pampinchu|cheppu|cheppandi|pettu)");
    private static final Pattern UNTIL_REPLY = Pattern.compile("^(?:keep )?(?:send(?:ing)?|messag(?:e|ing)|text(?:ing)?) .+ (?:until|till) (?:he|she|they|[a-z]+) (?:replies|reply|answers?|responds?|sees?(?: it)?|reads?(?: it)?)$");

    /** "send happy new year to everyone", "sabko happy diwali bhejo", "priya ko chhodkar sabko …" (it went to Priya); "until she replies": what Jarvis can do instead, or null. */
    private static String everyone(String t, VoiceCommand c) {
        if (UNTIL_REPLY.matcher(t).matches()) return "Boss, I can send it once, but I can't keep sending until they reply. I haven't sent anything.";
        if (t.contains("group") || !TO_ALL.matcher(t).matches() && !TO_ALL_IN.matcher(t).matches()) return null;
        if (c.type != VoiceCommand.Type.UNKNOWN && c.type != VoiceCommand.Type.SEND_MESSAGE && c.type != VoiceCommand.Type.SEND_LATER && c.type != VoiceCommand.Type.SMS && c.type != VoiceCommand.Type.REPLY) return null;
        return "Boss, I can message up to 3 chats at a time, not everyone. Say their names, like: send happy new year to Amma and Ravi. Or send it to a group.";
    }
}
