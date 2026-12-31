package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.json.JSONObject;

/**
 * WhatsApp messages sent later, by themselves: "after 10 minutes send a WhatsApp message to Ravi saying hi",
 * "at 5 pm message Ravi saying happy birthday", "10 nimishala tarvata ravi ki hi ani message pampu",
 * "list my scheduled messages", "cancel the message to Ravi". This class only reads the words and works out times
 * and choices (plain Java, unit-tested); {@link ScheduledSender} does the sending on the phone.
 *
 * The "when" is kept as a small spec until the user says yes, so "in 10 minutes" counts from the yes:
 *   "in 600"          600 seconds from now
 *   "today 17:00"     5 PM (tomorrow if 5 PM has passed)
 *   "today~ 05:00"    "at 5": 5 AM or 5 PM, whichever comes first
 *   "tomorrow 09:00"  "tomorrow~ 05:00" (tomorrow at 5: 5 PM; 7 to 11 are mornings)
 *   "date:2026-12-28 09:00"  that day ({@link LaterDay})
 * Repeating ones ("every day at 9 …", spec "daily 09:00") are read by {@link RepeatingMessages}.
 */
final class ScheduledMessages {
    private ScheduledMessages() { }

    /** Kind of a scheduled message in {@link AutomationStore}. */
    static final String KIND = "whatsapp_later";
    /** Shorter waits are just "send it now"; the furthest is the same day next year. */
    static final long MIN_MS = 60_000L, MAX_MS = 366L * 24 * 60 * 60 * 1000;
    /** A message whose time passed while the phone was off is still sent if it is at most this late. */
    static final long LATE_OK_MS = 15 * 60_000L;
    static final int MAX_PENDING = 20;

    // ---------- times ----------
    private static final String UNIT = "(seconds?|secs?|minutes?|mins?|min|hours?|hrs?|hr)";
    private static final String MORE_MIN = "(?:\\s+(?:and\\s+)?(\\d{1,2})\\s*(?:minutes?|mins?|min))?";
    /** "after 10 minutes", "in 2 hours and 15 minutes", "after 10 min from now". */
    private static final String REL = "(?:after|in)\\s+(\\d{1,4})\\s*" + UNIT + MORE_MIN + "(?:\\s+(?:from now|later|time))?";
    /** "10 minutes later", "2 hours from now". */
    private static final String REL2 = "(\\d{1,4})\\s*" + UNIT + MORE_MIN + "\\s+(?:later|from now)";
    /** Telugu: "10 nimishala tarvata", "2 gantala taruvata", "ganta lo", "ara ganta tarvata". */
    private static final String TE_MIN = "(?:nimishala|nimishalu|nimushalu|nimushala|nimishaalu|nimisham|nimishaala|minutes?|mins?|min)";
    private static final String TE_HOUR = "(?:gantala|gantalu|ganta|gantalaku|gantal|hours?|hrs?)";
    private static final String TE_AFTER = "(?:tarvata|taruvata|tharvatha|taravata|taruvatha|tarvatha|ayyaka|lo)";
    private static final String TE_REL = "(\\d{1,4}|half)?\\s*(" + TE_MIN + "|" + TE_HOUR + ")\\s+" + TE_AFTER;

    private static final String DAY = "(today|tonight|tomorrow|tmrw|tommorow|repu|ivala|ivvala|eeroju|ee roju)";
    private static final String PART = "(morning|afternoon|evening|night|udayam|udhayam|poddunna|madhyanam|sayantram|saayantram|sayankalam|ratri|raatri)";
    private static final String AMPM = "(am|pm|a m|p m|o'?clock|in the morning|in the afternoon|in the evening|at night)";
    /** "at 5 pm", "tomorrow at 9", "tonight at 9:30", "today evening at 6", "at 7 am tomorrow". */
    private static final String ABS = "(?:" + DAY + "\\s+)?(?:" + PART + "\\s+)?(?:at|by|around)\\s+(\\d{1,2})(?:[:. ](\\d{2}))?\\s*" + AMPM + "?(?:\\s+" + DAY + ")?";
    /** Telugu: "sayantram 5 gantalaki", "repu udayam 9 ki", "5:30 ki". */
    private static final String TE_ABS = "(?:" + DAY + "\\s+)?(?:" + PART + "\\s+)?(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm)?\\s*(?:gantalaki|gantalaku|gantaki|ki|ku)";
    /** "tomorrow morning", "tonight": a day part with no clock time. */
    private static final String DAY_PART = DAY + "(?:\\s+" + PART + ")?";

    private static final Pattern[] LEAD = {
        Pattern.compile("^" + REL + "\\b"), Pattern.compile("^" + REL2 + "\\b"), Pattern.compile("^" + TE_REL + "\\b"),
        Pattern.compile("^" + ABS + "\\b"), Pattern.compile("^" + TE_ABS + "\\s"), Pattern.compile("^" + DAY_PART + "\\b"),
    };
    private static final Pattern[] TRAIL = {
        Pattern.compile("\\s" + REL + "$"), Pattern.compile("\\s" + REL2 + "$"), Pattern.compile("\\s" + TE_REL + "$"),
        Pattern.compile("\\s" + ABS + "$"),
    };
    /** "message Ravi after 10 minutes saying hi": the time right before the words. */
    private static final Pattern[] MIDDLE = {
        Pattern.compile("\\s" + REL + "(?=\\s+(?:by\\s+)?(?:saying|telling|that)\\s)"), Pattern.compile("\\s" + ABS + "(?=\\s+(?:by\\s+)?(?:saying|telling|that)\\s)"),
    };
    private static final Pattern SCHEDULE = Pattern.compile("^(?:schedule|plan|set|queue)\\s+(?:a\\s+|an\\s+)?(?:whatsapp\\s+|whats app\\s+)?(message|msg|text)\\b(.*)$");
    private static final Pattern GLUE = Pattern.compile("^(?:,|and|then|and then|please|jarvis|kalki)\\s+");

    /** Words of numbers in Telugu (and "an hour"), so the time patterns only see digits. */
    private static final String[][] NUMS = {
        {"okati", "1"}, {"oka", "1"}, {"rendu", "2"}, {"moodu", "3"}, {"mudu", "3"}, {"naalugu", "4"}, {"nalugu", "4"}, {"aidu", "5"},
        {"aaru", "6"}, {"edu", "7"}, {"enimidi", "8"}, {"tommidi", "9"}, {"padi", "10"}, {"padihenu", "15"}, {"iravai", "20"}, {"muppai", "30"},
        {"ara", "half"},
    };

    /** A time found in a sentence: the spec, what is left, and where it was. */
    static final class Found {
        final String spec, rest, phrase;
        final boolean leading;
        Found(String spec, String rest, String phrase, boolean leading) { this.spec = spec; this.rest = rest; this.phrase = phrase; this.leading = leading; }
    }

    /** Numbers as digits: "after ten minutes" → "after 10 minutes", "padi nimishala tarvata" → "10 nimishala tarvata". */
    static String digits(String t) {
        String s = Spoken.numbers(t == null ? "" : t).trim();
        // Only before a time word, so the message itself keeps its words ("oka sari" stays).
        Matcher m = NUM_BEFORE_TIME.matcher(s);
        if (m.find()) {
            StringBuffer b = new StringBuffer();
            do { m.appendReplacement(b, numWord(m.group(1))); } while (m.find());
            m.appendTail(b);
            s = b.toString();
        }
        s = AFTER_AN_HOUR.matcher(s).replaceAll("$1 1 $2");
        s = HALF_GANTA.matcher(s).replaceAll("30 nimishala");
        return SPACES.matcher(s).replaceAll(" ").trim();
    }

    // Compiled once: digits() runs for every utterance that is checked for a scheduled message.
    // One pass for all the number words: what they become (digits, "half") is never a number or time word itself.
    private static final Pattern NUM_BEFORE_TIME = Pattern.compile("\\b(" + numAlternatives() + ")(?=\\s+(?:nimish|nimush|ganta|minute|min\\b|mins\\b|hour))");

    private static String numAlternatives() {
        StringBuilder b = new StringBuilder();
        for (String[] n : NUMS) b.append(b.length() == 0 ? "" : "|").append(n[0]);
        return b.toString();
    }

    private static String numWord(String w) {
        for (String[] n : NUMS) if (n[0].equals(w)) return n[1];
        return w;
    }
    private static final Pattern AFTER_AN_HOUR = Pattern.compile("\\b(after|in)\\s+(?:an|a)\\s+(hour|minute)\\b");
    private static final Pattern HALF_GANTA = Pattern.compile("\\bhalf\\s+(?:gantala|ganta|gantalu)\\b");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    /** The first time in the sentence (start, end, or right before "saying"), or null. t is lower-case. */
    static Found find(String t) {
        String s = digits(t);
        for (Pattern p : LEAD) {
            Matcher m = p.matcher(s);
            if (!m.find()) continue;
            String spec = spec(m.group().trim());
            if (spec == null) continue;
            String rest = s.substring(m.end()).trim();
            String before;
            do { before = rest; rest = GLUE.matcher(rest).replaceFirst(""); } while (!rest.equals(before));
            if (!rest.isEmpty()) return new Found(spec, rest, m.group().trim(), true);
        }
        for (Pattern[] group : new Pattern[][]{MIDDLE, TRAIL})
            for (Pattern p : group) {
                Matcher m = p.matcher(s);
                if (!m.find()) continue;
                String spec = spec(m.group().trim());
                if (spec == null) continue;
                String rest = Pattern.replaceAll(s.substring(0, m.start()) + " " + s.substring(m.end()), "\\s+", " ").trim();
                if (!rest.isEmpty()) return new Found(spec, rest, m.group().trim(), false);
            }
        return null;
    }

    private static final Pattern MESSAGE_NEXT = Pattern.compile("^(?:message|msg|text|tell|whatsapp|wish|send)\\s+\\S+\\s+.+$");

    /** "at 12 message ravi happy new year": a time and then a message whose name only the contacts can end ({@link Conversation}); null for anything else. */
    static Found messageFirst(String text) {
        Found f = find(Pattern.replaceAll(Reword12.plain(text), "\\bat (?:12 )?midnight\\b", "at 12 am", "\\bat (?:12 )?(?:noon|midday)\\b", "at 12 pm"));
        return f != null && f.leading && MESSAGE_NEXT.matcher(f.rest).matches() ? f : null;
    }

    private static final Pattern REL_P = Pattern.compile("^(?:after\\s+|in\\s+)?(\\d{1,4})\\s*" + UNIT + MORE_MIN + ".*$");
    private static final Pattern TE_REL_P = Pattern.compile("^" + TE_REL + "$");
    private static final Pattern ABS_P = Pattern.compile("^" + ABS + "$");
    private static final Pattern TE_ABS_P = Pattern.compile("^" + TE_ABS + "$");
    private static final Pattern DAY_PART_P = Pattern.compile("^" + DAY_PART + "$");

    /** The spec for a time phrase ("after 10 minutes" → "in 600"), or null when it isn't a usable time. */
    static String spec(String phrase) {
        Matcher m;
        if ((m = TE_REL_P.matcher(phrase)).matches()) {
            boolean hours = Pattern.matches(TE_HOUR, m.group(2));
            String n = m.group(1);
            long sec = n == null ? (hours ? 3600 : 60) : n.equals("half") ? (hours ? 1800 : 30) : Long.parseLong(n) * (hours ? 3600 : 60);
            return "in " + sec;
        }
        if ((m = REL_P.matcher(phrase)).matches()) {
            long n = Long.parseLong(m.group(1));
            String u = m.group(2);
            long sec = u.startsWith("h") ? n * 3600 : u.startsWith("s") ? n : n * 60;
            if (m.group(3) != null) sec += Long.parseLong(m.group(3)) * 60;
            return "in " + sec;
        }
        String day = null, part = null, h = null, mi = null, ap = null;
        if ((m = ABS_P.matcher(phrase)).matches()) { day = m.group(1) != null ? m.group(1) : m.group(6); part = m.group(2); h = m.group(3); mi = m.group(4); ap = m.group(5); }
        else if ((m = TE_ABS_P.matcher(phrase)).matches()) { day = m.group(1); part = m.group(2); h = m.group(3); mi = m.group(4); ap = m.group(5); }
        else if ((m = DAY_PART_P.matcher(phrase)).matches()) {
            day = m.group(1); part = m.group(2);
            if (part == null && !day.equals("tonight")) return null; // "tomorrow" alone: what time?
            String p = part == null ? "night" : english(part);
            return (day.equals("tonight") || today(day) ? "today " : "tomorrow ") + (p.equals("morning") ? "08:00" : p.equals("afternoon") ? "14:00" : p.equals("evening") ? "18:00" : "21:00");
        }
        else return null;
        int hh = Integer.parseInt(h), mm = mi == null ? 0 : Integer.parseInt(mi);
        if (hh > 23 || mm > 59) return null;
        boolean tomorrow = day != null && !today(day) && !day.equals("tonight");
        if (day != null && day.equals("tonight") && part == null) part = "night";
        if (hh == 12 && (Midnight.night(part) || Midnight.night(ap))) return Midnight.spec(tomorrow, mm); // "tonight at 12" was noon
        String a = ap == null ? "" : ap.replace(" ", "");
        if (a.isEmpty() || a.startsWith("o")) a = part == null ? "" : english(part).equals("morning") ? "am" : "pm";
        else if (a.contains("morning")) a = "am";
        else if (a.contains("afternoon") || a.contains("evening") || a.contains("night")) a = "pm";
        if (hh > 12 || hh == 0) a = ""; // 24-hour clock: "at 17:30"
        else if (a.isEmpty()) return (tomorrow ? "tomorrow~ " : "today~ ") + String.format(Locale.ROOT, "%02d:%02d", hh, mm);
        if (a.equals("pm") && hh < 12) hh += 12;
        if (a.equals("am") && hh == 12) hh = 0;
        return (tomorrow ? "tomorrow " : "today ") + String.format(Locale.ROOT, "%02d:%02d", hh, mm);
    }

    private static boolean today(String day) { return Pattern.matches("today|ivala|ivvala|eeroju|ee roju", day); }

    private static String english(String part) {
        if (Pattern.matches("udayam|udhayam|poddunna|morning", part)) return "morning";
        if (part.matches("madhyanam|afternoon")) return "afternoon";
        if (part.matches("sayantram|saayantram|sayankalam|evening")) return "evening";
        return "night";
    }

    /** When a spec happens, in millis, counted from now. */
    static long at(String spec, long now) {
        if (RepeatingMessages.isRepeat(spec)) return RepeatingMessages.first(spec, now);
        String[] p = spec.split(" ");
        if (LaterDay.isDated(spec)) return java.time.LocalDate.parse(p[0].substring(5)).atTime(java.time.LocalTime.parse(p[1])).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        if (p[0].equals("in")) return now + Long.parseLong(p[1]) * 1000L;
        String[] hm = p[1].split(":");
        int h = Integer.parseInt(hm[0]), mi = Integer.parseInt(hm[1]);
        boolean unsure = p[0].endsWith("~"), tomorrow = p[0].startsWith("tomorrow");
        if (tomorrow) {
            if (unsure) h = h == 12 ? 12 : h <= 6 ? h + 12 : h; // "tomorrow at 5" is 5 PM, "tomorrow at 9" is 9 AM
            return clock(now, 1, h, mi);
        }
        if (unsure) { // "at 5": the next 5 o'clock, morning or evening
            long best = Long.MAX_VALUE;
            for (int hh : new int[]{h % 12, h % 12 + 12}) {
                long t = clock(now, 0, hh, mi);
                if (t <= now) t = clock(now, 1, hh, mi);
                best = Math.min(best, t);
            }
            return best;
        }
        long t = clock(now, 0, h, mi);
        return t <= now ? clock(now, 1, h, mi) : t;
    }

    private static long clock(long now, int addDays, int h, int mi) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.add(Calendar.DAY_OF_YEAR, addDays);
        c.set(Calendar.HOUR_OF_DAY, h); c.set(Calendar.MINUTE, mi); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /** "in 10 minutes", "in 2 hours and 5 minutes", "today at 5:00 PM", "tomorrow at 9:00 AM", "on Monday, 28 December at 9:00 AM". */
    static String describe(long at, long now) {
        long min = Math.round((at - now) / 60_000.0);
        if (min <= 0) return "due now, waiting to be sent"; // its time came: counting down, or waiting for you to unlock
        if (min < 60) return "in " + min + (min == 1 ? " minute" : " minutes");
        if (min < 180) {
            String hours = "in " + (min / 60) + (min / 60 == 1 ? " hour" : " hours");
            return min % 60 == 0 ? hours : hours + " and " + (min % 60) + (min % 60 == 1 ? " minute" : " minutes");
        }
        String said = Reminders.when(at, "none", now);
        if (said.startsWith("today") || said.startsWith("tomorrow")) return said;
        java.time.ZonedDateTime t = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault());
        return "on " + LaterDay.name(t.toLocalDate(), java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalDate()) + " at " + DailyBriefing.spokenTime(t.getHour(), t.getMinute());
    }

    /** Null when the time is fine, else why it can't be scheduled. */
    static String problem(long at, long now) {
        if (at - now < MIN_MS) return "soon";
        if (at - now > MAX_MS) return "far";
        return null;
    }

    // ---------- the sentence ----------

    /**
     * A WhatsApp message for later: {spec, who, words}, or null. The time must not be part of the words:
     * "send a message to Ravi saying I'll come in 10 minutes" is sent now. A time after the words counts only with
     * "after" and short words ("…saying hi after 10 minutes"), or when the sentence starts with "schedule".
     */
    private static final Pattern TIME_THEN_WORDS = Pattern.compile("^((?:send|schedule)\\s+(?:a\\s+)?(?:whatsapp\\s+)?(?:message|msg|text)\\s+to|message|text|whatsapp)\\s+([a-z]+(?:\\s+[a-z]+)??)\\s+"
            + "((?:tomorrow\\s+|today\\s+|tonight\\s+)?at\\s+\\d{1,2}(?:[:.]\\d{2})?\\s*(?:am|pm)(?:\\s+(?:tomorrow|today|tonight))?)\\s+(?!saying\\b|that\\b|with\\b)([a-z].{1,120})$");

    static String[] parse(String t) {
        if (t == null || t.isEmpty()) return null;
        if (t.contains("midnight") || t.contains("noon") || t.contains("midday")) // "at midnight" is 12 am, "at noon" 12 pm
            t = Pattern.replaceAll(t, "\\bat (?:12 )?midnight\\b", "at 12 am", "\\bat (?:12 )?(?:noon|midday)\\b", "at 12 pm");
        String[] repeat = RepeatingMessages.parse(t); // "every day at 9 send good morning to amma"
        if (repeat != null) return repeat;
        Matcher said = TIME_THEN_WORDS.matcher(t); // "text dad at 12 am happy birthday": the words after the time are the message
        if (said.matches()) t = said.group(1) + " " + said.group(2) + " " + said.group(3) + " saying " + said.group(4);
        boolean explicit = false;
        Matcher sm = SCHEDULE.matcher(t);
        if (sm.matches()) { t = ("send " + sm.group(1) + " " + sm.group(2)).replaceAll("\\s+", " ").trim(); explicit = true; }
        Found f = find(t);
        if (f == null) return null;
        VoiceCommand inner = VoiceCommand.parseNow(f.rest);
        if (inner.type != VoiceCommand.Type.SEND_MESSAGE || inner.target.isEmpty()) return null;
        if (!f.leading && !explicit) {
            VoiceCommand whole = VoiceCommand.parseNow(digits(t));
            String words = whole.type == VoiceCommand.Type.SEND_MESSAGE ? whole.message : "";
            // "message family group at 8 pm saying …": the time was said before the words began.
            if (!words.isEmpty() && words.contains(f.phrase) && !words.startsWith(f.phrase + " saying ")) {
                String left = words.replace(f.phrase, "").trim();
                boolean shortHi = f.phrase.startsWith("after") && words.endsWith(f.phrase) && !left.isEmpty() && left.split(" ").length <= 3;
                if (!shortHi) return null;
            }
        }
        if (Pattern.matches(".*\\d+\\s*(?:minutes?|mins?|hours?|pm|am)\\b.*", inner.target) || RepeatingMessages.mentionsRepeat(inner.target)) return null; // a time left in the name
        return new String[]{f.spec, inner.target, inner.message};
    }

    private static final Pattern LIST_P = Pattern.compile("^(?:what are|list|show|read|tell me|check)\\s+(?:me\\s+)?(?:all\\s+)?(?:of\\s+)?(?:my\\s+|the\\s+)?(?:scheduled|pending|upcoming|planned|later)\\s+(?:whatsapp\\s+|whats app\\s+)?(?:messages|msgs|texts)$"
            + "|^(?:my\\s+|any\\s+|do i have\\s+(?:any\\s+)?)?(?:scheduled|pending|upcoming)\\s+(?:whatsapp\\s+|whats app\\s+)?messages$"
            + "|^(?:which|what)\\s+messages\\s+(?:are|will you)\\s+(?:scheduled|pending|send later|sending later)$"
            + "|^(?:scheduled|pending)\\s+(?:whatsapp\\s+)?messages\\s+(?:chupinchu|choopinchu|cheppu|chadhuvu|chaduvu|enti|emiti)$");
    private static final Pattern CANCEL_ALL = Pattern.compile("^(?:cancel|delete|remove|clear|stop)\\s+all\\s+(?:of\\s+)?(?:my\\s+|the\\s+)?(?:scheduled\\s+|pending\\s+|later\\s+)?(?:whatsapp\\s+)?messages$"
            + "|^(?:scheduled|pending)\\s+messages\\s+(?:anni\\s+)?cancel\\s+(?:cheyyi|cheyi|chey|cheyandi)$");
    private static final Pattern CANCEL_TO = Pattern.compile("^(?:cancel|delete|remove|stop|don't send|do not send|dont send)\\s+(?:the\\s+|my\\s+)?(?:scheduled\\s+|pending\\s+|later\\s+)?(?:whatsapp\\s+)?(?:message|msg|text)\\s+(?:to|for)\\s+(.+?)$"
            + "|^(.+?)\\s+(?:ki|ku)\\s+(?:scheduled\\s+)?(?:message|msg)\\s+(?:cancel\\s+(?:cheyyi|cheyi|chey|cheyandi)|pampoddu|pampakandi|pampaku)$");
    private static final Pattern CANCEL_ONE = Pattern.compile("^(?:cancel|delete|remove|stop)\\s+(?:the\\s+|my\\s+|that\\s+)?(?:scheduled|pending|later)\\s+(?:whatsapp\\s+)?(?:message|msg|text)$|^don't send (?:the|that) (?:whatsapp )?message$");

    /** "cancel the good morning message to Amma", "stop the daily message to Amma", "stop sending good morning to Amma". */
    private static final Pattern CANCEL_WORDS = Pattern.compile("^(?:cancel|delete|remove|stop|don't send|do not send|dont send)\\s+(?:the\\s+|my\\s+|that\\s+)?(.+?)\\s+(?:whatsapp\\s+)?(?:message|msg|text|messages)\\s+(?:to|for)\\s+(.+?)$"
            + "|^stop\\s+sending\\s+(?:the\\s+)?(.+?)\\s+(?:messages?\\s+)?to\\s+(.+?)$");
    private static final String KIND_WORDS = "\\b(?:scheduled|pending|later|daily|weekly|repeating|recurring|everyday|every day|every week|whatsapp|whats app)\\b";

    static boolean isList(String t) { return LIST_P.matcher(t).matches(); }

    /**
     * The words that pick which message to cancel ("good morning" in "cancel the good morning message to Amma"), or ""
     * when none were said ("cancel the daily message to Amma").
     */
    static String cancelWords(String t) {
        if (t == null || CANCEL_TO.matcher(t).matches()) return "";
        Matcher m = CANCEL_WORDS.matcher(t);
        if (!m.matches()) return "";
        String w = m.group(1) != null ? m.group(1) : m.group(3);
        return w.replaceAll(KIND_WORDS, " ").replaceAll("\\bsending\\b", " ").replaceAll("\\s+", " ").trim();
    }

    private static final Pattern PICK_CLOCK = Pattern.compile("\\b(?:at\\s+)?(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm|a m|p m|o'?clock)?(?=\\s|$)");
    private static final Pattern PICK_DAY = Pattern.compile("\\b(?:on\\s+|every\\s+)?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)s?\\b");
    private static final Pattern PICK_KIND = Pattern.compile("\\b(?:every\\s+|on\\s+)?(weekdays?|weekends?|daily|every\\s*day)\\b");
    private static final Pattern PICK_PART = Pattern.compile("(?<!good )\\b(?:in\\s+the\\s+|at\\s+|every\\s+)?(morning|afternoon|evening|night)\\b");

    /**
     * Which of one person's waiting messages "cancel the 9 am / Monday / weekday / good morning message to Ravi"
     * means. A time, weekday or kind is matched against when each one is sent, other words against its text. When
     * nothing matches but the person has only one, that one; empty when nothing matches among several. No usable
     * words at all ("stop sending messages to Ravi") means all of them.
     */
    static List<JSONObject> pick(List<JSONObject> theirs, String words) {
        String w = words == null ? "" : words.toLowerCase(Locale.ROOT).replaceAll("\\bsending\\b", " ").trim();
        int hour = -1, minute = -1, day = 0;
        String ampm = "", kind = null, part = null;
        Matcher m = PICK_CLOCK.matcher(w);
        if (m.find() && Integer.parseInt(m.group(1)) <= 23) {
            hour = Integer.parseInt(m.group(1));
            minute = m.group(2) == null ? -1 : Integer.parseInt(m.group(2));
            ampm = m.group(3) == null ? "" : m.group(3).replace(" ", "");
            w = w.substring(0, m.start()) + " " + w.substring(m.end());
        }
        if ((m = PICK_DAY.matcher(w)).find()) { day = Arrays.asList(Reminders.DAYS).indexOf(m.group(1)) + 1; w = m.replaceAll(" "); }
        if ((m = PICK_KIND.matcher(w)).find()) { String k = m.group(1); kind = k.startsWith("weekday") ? "weekdays" : k.startsWith("weekend") ? "weekends" : "daily"; w = m.replaceAll(" "); }
        if ((m = PICK_PART.matcher(w)).find()) { part = m.group(1); w = m.replaceAll(" "); }
        String text = w.replaceAll("\\b(?:every|o'?clock)\\b", " ").replaceAll("\\s+", " ").trim();
        boolean useText = Reminders.hasWords(text), useWhen = hour >= 0 || day > 0 || kind != null || part != null;
        if (!useText && !useWhen) return new ArrayList<>(theirs);
        List<JSONObject> out = new ArrayList<>();
        for (JSONObject o : theirs) {
            if (useText && !Reminders.matches(o.optString("message"), text)) continue;
            if (useWhen && !sentAt(o, hour, minute, ampm, day, kind, part)) continue;
            out.add(o);
        }
        if (hour >= 0 && minute < 0 && out.size() > 1) { // "the 9 message" with 9:00 and 9:30: the one on the hour
            List<JSONObject> onHour = new ArrayList<>();
            for (JSONObject o : out) if (sentAt(o, hour, 0, ampm, day, kind, part)) onHour.add(o);
            if (!onHour.isEmpty()) out = onHour;
        }
        if (day > 0 && out.size() > 1) { // "the Monday message" with an every-Monday one and a weekday one: every Monday
            List<JSONObject> thatDay = new ArrayList<>();
            for (JSONObject o : out) if (!o.optString("every", "").matches("week(?:day|end)s .*")) thatDay.add(o);
            if (!thatDay.isEmpty()) out = thatDay;
        }
        // "the meet at 5 message": the time may be part of the words.
        if (out.isEmpty() && words != null) for (JSONObject o : theirs) if (Reminders.matches(o.optString("message"), words)) out.add(o);
        if (out.isEmpty() && theirs.size() == 1) out.add(theirs.get(0));
        return out;
    }

    /** True when a saved message is sent at that hour (-1: any), on that weekday (0: any), of that kind and day part. */
    private static boolean sentAt(JSONObject o, int hour, int minute, String ampm, int day, String kind, String part) {
        String every = o.optString("every", "");
        boolean repeat = RepeatingMessages.isRepeat(every);
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(o.optLong("at"));
        int h = c.get(Calendar.HOUR_OF_DAY), mi = c.get(Calendar.MINUTE), dow = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1;
        if (repeat) { String[] hm = every.split(" ")[1].split(":"); h = Integer.parseInt(hm[0]); mi = Integer.parseInt(hm[1]); }
        if (hour >= 0) {
            boolean pm = ampm.startsWith("p"), am = ampm.startsWith("a");
            int want = pm && hour < 12 ? hour + 12 : am && hour == 12 ? 0 : hour;
            if ((am || pm || hour > 12 || hour == 0) ? h != want : h % 12 != hour % 12) return false;
            if (minute >= 0 && mi != minute) return false;
        }
        if (kind != null && !every.startsWith(kind)) return false;
        if (day > 0) {
            boolean ok = repeat ? every.startsWith("weekly:" + day + " ") || (every.startsWith("weekdays") && day <= 5) || (every.startsWith("weekends") && day >= 6)
                    : dow == day;
            if (!ok) return false;
        }
        if (part != null && hour < 0) {
            boolean ok = part.equals("morning") ? h >= 4 && h < 12 : part.equals("afternoon") ? h >= 12 && h < 17 : part.equals("evening") ? h >= 17 && h < 21 : h >= 20 || h < 4;
            if (!ok) return false;
        }
        return true;
    }

    /** "all", "" (the only one), the person's name, or null when it isn't about scheduled messages. */
    static String cancelTarget(String t) {
        if (CANCEL_ALL.matcher(t).matches()) return "all";
        if (CANCEL_ONE.matcher(t).matches()) return "";
        Matcher m = CANCEL_TO.matcher(t);
        String who;
        if (m.matches()) who = m.group(1) != null ? m.group(1) : m.group(2);
        else if ((m = CANCEL_WORDS.matcher(t)).matches() && !(m.group(1) != null ? m.group(1) : m.group(3)).matches("(?:last|previous|latest|sent|voice|old|new|unread)\\b.*"))
            who = m.group(2) != null ? m.group(2) : m.group(4);
        else return null;
        who = Pattern.replaceFirst(who, "\\s+(?:on|in)\\s+whatsapp$", "", "\\s+(?:every\\s*day|daily|every week|weekly)$", "").trim();
        return who.isEmpty() ? null : who;
    }

    // ---------- people ----------

    /**
     * Two or more contacts the heard name fits equally well: "Ravi" with "Ravi Kumar" and "Ravi Teja" (but no plain
     * "Ravi") → ask which. Empty when one contact is meant (an exact name, or only one fits).
     */
    static List<String> sameName(String spoken, List<String> labels) {
        String q = AppMatcher.norm(spoken).replaceFirst("^(?:the|my|to)\\s+", "").replaceFirst("\\s+(?:garu|gaaru|ji|sir)$", "");
        List<String> out = new ArrayList<>();
        if (q.isEmpty() || labels == null) return out;
        Set<String> exact = new LinkedHashSet<>(), word = new LinkedHashSet<>();
        for (String l : labels) {
            String n = AppMatcher.norm(l);
            if (n.equals(q)) exact.add(n);
            else if ((" " + n + " ").contains(" " + q + " ")) word.add(l);
        }
        if (exact.size() == 1) return out;
        Set<String> seen = new LinkedHashSet<>();
        for (String l : word) if (seen.add(AppMatcher.norm(l))) out.add(l);
        return out.size() >= 2 ? out.subList(0, Math.min(3, out.size())) : new ArrayList<>();
    }

    /** "Boss, which Ravi: Ravi Kumar or Ravi Teja?" */
    static String askWhich(String heard, List<String> options) {
        StringBuilder b = new StringBuilder("Boss, which ").append(heard).append(": ");
        for (int i = 0; i < options.size(); i++) b.append(i == 0 ? "" : i == options.size() - 1 ? " or " : ", ").append(options.get(i));
        return b.append("?").toString();
    }

    /** Which of the pending messages' names the words mean: "Ravi" finds "Ravi Kumar", "Ravee" finds "Ravi". */
    static List<Integer> matching(List<String> names, String request) {
        List<Integer> out = new ArrayList<>();
        String q = AppMatcher.norm(request);
        for (int i = 0; i < names.size(); i++) {
            String n = AppMatcher.norm(names.get(i));
            if (n.equals(q) || (" " + n + " ").contains(" " + q + " ") || NameSuggest.sound(n).equals(NameSuggest.sound(q))) out.add(i);
        }
        if (out.isEmpty()) {
            List<String> close = NameSuggest.similar(request, names, 1);
            if (!close.isEmpty()) for (int i = 0; i < names.size(); i++) if (names.get(i).equals(close.get(0))) out.add(i);
        }
        return out;
    }

    // ---------- when the time comes ----------

    /** What to do when the time comes. */
    enum Step { SEND, UNLOCK_THEN_SEND, WAIT_FOR_UNLOCK, TAP_TO_SEND, NO_WHATSAPP, WAIT_BUSY }

    /**
     * whatsapp: installed; control: Jarvis control (accessibility) is on; keyguard: the lock screen is showing;
     * secure: it needs a PIN, pattern or fingerprint (no Smart Lock); busy: in a call or talking to Jarvis.
     */
    static Step step(boolean whatsapp, boolean control, boolean keyguard, boolean secure, boolean busy) {
        if (!whatsapp) return Step.NO_WHATSAPP;
        if (!control) return Step.TAP_TO_SEND;
        if (busy) return Step.WAIT_BUSY;
        if (keyguard && secure) return Step.WAIT_FOR_UNLOCK;
        return keyguard ? Step.UNLOCK_THEN_SEND : Step.SEND;
    }

    /** After a restart: a message at most 15 minutes late is still sent, older ones are reported as not sent. */
    static boolean stillSend(long at, long now) { return now - at <= LATE_OK_MS; }

    /** The notification / spoken line before sending: "Sending your WhatsApp message to Ravi in 10 seconds." (no words, others may hear) */
    static String heads(String to, int seconds) { return "Sending your WhatsApp message to " + to + " in " + seconds + " seconds."; }

    /** How long a message whose time came may still be sent after the phone is unlocked or Jarvis restarts. */
    static final long UNLOCK_WAIT_MS = 30 * 60_000L;

    /** Its time came more than 30 minutes ago: don't send it by surprise now, offer "tap to send" instead. */
    static boolean tooLate(long firedAt, long now) { return firedAt > 0 && now - firedAt > UNLOCK_WAIT_MS; }

    /**
     * Whether a WhatsApp notification's chat id (its shortcut id, tag or key, which hold "919876543210@s.whatsapp.net"
     * for a one-to-one chat) is this phone number: TRUE or FALSE, or null when none of them holds a chat id. Two
     * contacts with the same name must never get each other's message, so a different number always loses.
     */
    static Boolean sameNumber(String number, String... ids) {
        String want = number == null ? "" : number.replaceAll("\\D", "");
        if (want.length() < 7) return null;
        for (String id : ids) {
            if (id == null) continue;
            Matcher m = Pattern.compile("(\\d{7,15})@(?:s\\.whatsapp\\.net|c\\.us)").matcher(id);
            if (!m.find()) continue;
            String got = m.group(1);
            int n = Math.min(10, Math.min(got.length(), want.length()));
            return got.substring(got.length() - n).equals(want.substring(want.length() - n));
        }
        return null;
    }

    /**
     * Whether a WhatsApp notification title is the one-to-one chat with this contact: "Ravi Kumar" or
     * "Ravi Kumar (3 messages)" for "Ravi Kumar", ignoring case. Never a near match: a reply must go to the exact person.
     */
    static boolean sameChat(String title, String name) {
        if (title == null || name == null) return false;
        String t = title.replaceFirst("\\s*\\(\\d+\\s+(?:new\\s+)?messages?\\)\\s*$", "").trim();
        String n = name.trim();
        return !n.isEmpty() && t.equalsIgnoreCase(n);
    }

    /**
     * Why Jarvis control can't press Send, in words for the "Not sent" notification. on: switched on in Android's
     * accessibility settings; running: Android has it connected now; payOffAgoMs: how long ago it switched itself off
     * for a payment app (negative: never).
     */
    static String controlProblem(boolean on, boolean running, long payOffAgoMs) {
        if (on && running) return null;
        if (on) return "Jarvis control is switched on, but Android stopped it, so I couldn't press Send. In Settings → Accessibility turn Jarvis control off and on again, and set KALKI's battery to Unrestricted.";
        if (payOffAgoMs >= 0 && payOffAgoMs < 7L * 24 * 60 * 60_000L) return "Jarvis control switched itself off when you opened a payment app, so I couldn't press Send. Turn it on again under Basics to get started in Jarvis setup.";
        return "Jarvis control is off, so I couldn't press Send. Turn it on under Basics to get started in Jarvis setup so scheduled messages go out by themselves.";
    }

    /** "good morning" at 9 is 9 AM and "good night" at 9 is 9 PM: a time said without am or pm goes with the greeting. */
    static String forWish(String when, String words) {
        if (when == null || words == null || !when.matches("(?:today|tomorrow)~ \\d\\d:\\d\\d")) return when;
        String w = (TeluguScript.has(words) ? TeluguScript.latin(words) : HindiScript.latin(words)).toLowerCase(Locale.ROOT);
        int h = Integer.parseInt(when.substring(when.length() - 5, when.length() - 3));
        boolean morning = w.matches("(?:good ?morning|gm|su?prabha+t|shubh? prabhat|s(?:h)?ubho?dayam)\\b.*"), night = w.matches("(?:good ?(?:night|evening)|gn|shubh? ra+tri|s(?:h)?ubha ?ra+tri|sweet dreams)\\b.*");
        if (morning && h >= 4 && h <= 11) return when.replace("~", "");
        return night && h >= 5 && h <= 11 ? when.replaceFirst("~ \\d\\d", " " + (h + 12)) : when;
    }
}
