package com.growthos.jarvis;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Appointments and reminders together.
 * <ul>
 * <li>The owner says what they have or must do, and asks for nothing: "I have a meeting tomorrow at 5", "repu 11 gantalaku
 * doctor daggariki vellali", "mujhe kal 6 baje airport jana hai" (that one started the way to "kal 6 baje airport"). Jarvis
 * offers a reminder a little before; "one hour before", "at 4" and "put it in my calendar" answer it too.</li>
 * <li>"Remind me 10 minutes before my meeting", "meeting ki 10 nimishala mundu gurtu chey": the time comes from the
 * calendar.</li>
 * </ul>
 * The words are plain Java (PlansTest).
 */
final class Plans {
    private Plans() { }

    private static final String EVENT = "(?:meetings?|appointments?|apayintment|exams?|test|interview|flight|train|bus|class(?:es)?|call|party|function|wedding|marriage|match|movie|event|session|presentation|viva|lunch|dinner|haircut|check\\s?up|surgery|operation"
            + "|shift|duty|webinar|seminar|rehearsal|reservation|booking|shaadi|shadi|pelli|pooja|puja|tuition|coaching|trip|journey|review|demo|stand\\s?up|visit|scan|deadline)";
    private static final Pattern HAS_EVENT = Pattern.compile(".*\\b" + EVENT + "\\b.*");
    private static final String FIRST = "^(?:(?:so|and|also|actually|by the way|you know)\\s+)?";
    /** 1 = the day said first, 2 = the rest. */
    private static final Pattern HAVE = Pattern.compile(FIRST + "(?:(today|tomorrow|tonight|on\\s+[a-z]+day)\\s+)?(?:i|we|there)(?:\\s+have|'ve|\\s+is|'s|\\s+will\\s+be|\\s+got|'ll\\s+have|\\s+will\\s+have)(?:\\s+got)?\\s+(?:(?:a|an|the|my|our|one|some)\\s+)?(.+)$");
    private static final Pattern MINE = Pattern.compile(FIRST + "(?:my|our)\\s+((?:[a-z']+\\s+){0,2}?" + EVENT + "(?:\\s+(?:with|to)\\s+[a-z]+)?)\\s+(?:is|starts?|begins?|leaves?|departs?|will\\s+(?:be|start))(?:\\s+(?:scheduled|booked|fixed))?\\s+(.+)$");
    private static final Pattern MUST = Pattern.compile(FIRST + "(?:(today|tomorrow|tonight|on\\s+[a-z]+day)\\s+)?i(?:\\s+have\\s+to|\\s+need\\s+to|\\s+must|\\s+gotta|'ve\\s+(?:got\\s+)?to|\\s+(?:have\\s+)?got\\s+to|\\s+am\\s+supposed\\s+to|'m\\s+supposed\\s+to|\\s+should)\\s+(?!(?:know|see|check|find|tell|talk|speak|hear|say|listen|search|look|watch|think|be|remember|set|play|open)\\b)(.+)$");
    private static final Pattern QUESTION = Pattern.compile("^(?:do|does|did|is|are|was|were|when|what|which|where|who|why|how|am|will|would|can|could|should|any|kya|kab|eppudu|kaun\\w*|ye|yeh)\\b.*|.*\\b(?:kya|unda+|unnaya+|enti|emiti|kab|eppudu|kitn[aei]|entha|na)$");
    /** "Kal 5 baje meeting hai", "kal doctor ke paas jana hai"; "repu 5 ki meeting undi", "repu bank ki vellali". */
    private static final Pattern HINDI = Pattern.compile("^.*\\b(?:" + EVENT + "|[a-z]{2,}n[ai])\\s+(?:hai|h|hain|hogi|hoga|padega|padegi)$"), TELUGU = Pattern.compile("^.*\\b" + EVENT + "\\s+(?:undi|undhi|vundi|unnadi|unnayi)$|^.*\\b[a-z]{2,}a+li$");
    private static final Pattern DAY = Pattern.compile(".*\\b(?:today|tomorrow|tonight|[a-z]+day|kal|aaj|parso|repu|ee ?roju|ellundi|[a-z]+vaa?r(?:am)?|january|february|march|april|may|june|july|august|september|october|november|december|tareekh?u?|\\d{1,2}(?:st|nd|rd|th))\\b.*");
    private static final Pattern HOUR = Pattern.compile(".*(?:\\b\\d{1,2}(?:[: ]\\d{2})?\\s*(?:am|pm|baje|bajey|gantala\\w*|ki|ku|o'?clock)\\b|\\bat\\s+(?:\\d|noon)|\\b[a-z]+\\s+(?:baje|gantala\\w*)\\b|\\b\\d{1,2}:\\d{2}\\b).*");

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);

    /** The offer for a sentence that only says what is planned, or null. c = how it reads now. */
    static AskUnclear.Ask of(String heard, String plain, VoiceCommand c, LocalDateTime now) {
        final boolean telugu = TeluguScript.has(heard), hindi = HindiScript.has(heard);
        // "i need to" is left out of the plain words
        String t = telugu || hindi ? plain : heard.toLowerCase(Locale.ROOT).replace('\u2019', '\'').replaceAll("[.,!]+(?=\\s|$)", " ").replaceAll("\\s+", " ").trim();
        boolean hour = HOUR.matcher(t).matches();
        if (t.length() > 90 || t.endsWith("?") || !hour && !DAY.matcher(t).matches() || QUESTION.matcher(t).matches()) return null;
        // A question without a mark ("kal meeting hai"): the calendar answers. Nobody asks with the exact hour.
        if (c.type != VoiceCommand.Type.UNKNOWN && c.type != VoiceCommand.Type.NAVIGATE && !(c.type == VoiceCommand.Type.CALENDAR && hour)) return null;
        String said = sentence(t);
        VoiceCommand r = said == null ? null : VoiceCommand.parse(said);
        if (r == null || r.type != VoiceCommand.Type.REMINDER && r.type != VoiceCommand.Type.REMINDER_PLAN || r.message.isEmpty() || Reminders.NO_TASK.equals(r.message)) return null;
        ZoneId zone = ZoneId.systemDefault();
        final long ms = now.atZone(zone).toInstant().toEpochMilli(), at;
        if (r.type == VoiceCommand.Type.REMINDER) at = Reminders.todayAt(r.target, r.when, ms);
        else if (r.target.matches("(?:today|tomorrow|dow:\\d|in:\\d+|date:[\\d-]+) \\d{2}:\\d{2}")) at = Reminders.next(r.target, ms)[0];
        else return null; // it comes again and again
        if (at <= ms) return null;
        String latin = thing(r.message);
        int before = !hour ? 0 : MUST.matcher(t).matches() ? lead(latin.replaceAll("\\b(?:call|test|visit|review|scan)\\b", " ")) : lead(latin + " " + t);
        final long first = at - before * 60_000L > ms + 60_000 ? at - before * 60_000L : at;
        final String what = thing(telugu ? TeluguScript.original(heard, latin) : hindi ? HindiScript.original(heard, latin) : latin);
        final String clocked = hour ? what + " at " + CLOCK.format(Instant.ofEpochMilli(at).atZone(zone)) : what; // it comes before that
        return new AskUnclear.Ask("Shall I remind you " + Reminders.when(first, "none", ms) + ", Boss?") {
            @Override String complete(String answer) { return null; }
            @Override VoiceCommand done(String answer) {
                String a = Reword12.plain(answer == null ? "" : answer);
                if (a.contains("calendar") && !a.matches(".*\\b(?:no|not|nahi|vaddu|vadhu)\\b.*")) return new VoiceCommand(VoiceCommand.Type.CAL_ADD, spec(at, ms, true), WakeWordService.cap(what.replaceFirst("^your\\s+", "")));
                Matcher m = EARLIER.matcher(a);
                int secs = m.matches() ? AskUnclear.length(m.group(1)) : -1;
                if (secs > 0) return reminder(clocked, Math.max(at - secs * 1000L, ms + 60_000), ms);
                String clock = AskUnclear.clock(a.replaceFirst("^(?:yes|haan|avunu|no|nahi)\\s+", ""), null);
                if (clock != null) {
                    VoiceCommand v = VoiceCommand.parse("remind me tomorrow at " + clock + " to go");
                    if (v.type != VoiceCommand.Type.REMINDER_PLAN) return null;
                    java.time.LocalTime time = java.time.LocalTime.parse(v.target.substring(v.target.indexOf(' ') + 1));
                    java.time.LocalDate day = Instant.ofEpochMilli(at).atZone(zone).toLocalDate();
                    long then = day.atTime(time).atZone(zone).toInstant().toEpochMilli();
                    return then <= ms ? null : reminder(then < at ? clocked : what, then, ms);
                }
                return VoiceCommand.isYes(a) ? reminder(first < at ? clocked : what, first, ms) : null;
            }
        };
    }

    /** "one hour before", "30 minutes", "ek ghanta pehle", "aragantala mundu". */
    private static final Pattern EARLIER = Pattern.compile("^(?:(?:yes|haan|avunu|ok|okay|no|nahi)\\s+)?(?:remind me\\s+)?(.*?(?:min[a-z]*|hours?|hrs?|ghant[a-z]*|gant[a-z]*|nimish[a-z]*|sec[a-z]*))(?:\\s+(?:before|early|earlier|prior|pehle|pahle|mundu|munde|mundhu|mundhe))?(?:\\s+(?:that|it|the\\s+[a-z]+|yaad\\s+[a-z]+|gurth?u\\s+[a-z]+))?$");

    /** The words as a request for a reminder, or null when nothing is planned in them. */
    static String sentence(String t) {
        Matcher m = MUST.matcher(t);
        if (m.matches()) return "remind me to " + m.group(2) + (m.group(1) == null ? "" : " " + m.group(1));
        if ((m = MINE.matcher(t)).matches()) return "remind me about my " + m.group(1) + " " + m.group(2);
        if ((m = HAVE.matcher(t)).matches()) return HAS_EVENT.matcher(m.group(2)).matches() ? "remind me about my " + m.group(2) + (m.group(1) == null ? "" : " " + m.group(1)) : null;
        if (HINDI.matcher(t).matches()) return t + " yaad dilana";
        return TELUGU.matcher(t).matches() ? t + " ani gurtu chey" : null;
    }

    /** "doctor appointment undi" is the "doctor appointment", "my meeting" is "your meeting" when Jarvis says it. */
    private static String thing(String message) {
        String m = message.trim(), less = m.replaceFirst("(?i)^(?:meri|mera|mere|naaku|naku|naa|mujhe|muje|maaku|maku)\\s+", "").replaceFirst("(?i)\\s+(?:undi|undhi|vundi|unnadi|unnayi|hai|hain|hogi|hoga)$", "").replaceFirst("\\s+(?:ఉంది|ఉన్నాయి|है|हैं|होगी|होगा)$", "");
        less = less.replaceFirst("^(?:my|our)\\s+", "your ").replaceFirst("\\s+(?:by|before|on|at)$", "");
        return less.isEmpty() ? m : less;
    }

    /** So many minutes before it the reminder comes, when nothing else is said. Pure. */
    static int lead(String what) {
        String w = what.toLowerCase(Locale.ROOT);
        if (w.matches(".*\\b(?:flight|airport)\\b.*")) return 180;
        if (w.matches(".*\\b(?:train|bus|exams?|interview|viva|station|surgery|operation|wedding|marriage|shaadi|shadi|pelli)\\b.*")) return 60;
        if (w.matches(".*\\b(?:go(?:ing)? to|leave|reach|jaa?na|vell?a+li|pahunch\\w*|nikal\\w*|bayal\\w*|appointment|apayintment|movie|function|party|match)\\b.*")) return 30;
        return HAS_EVENT.matcher(w).matches() ? 15 : 0;
    }

    private static String spec(long at, long now, boolean today) {
        java.time.ZonedDateTime z = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault());
        String day = z.toLocalDate().equals(Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()) && today ? "today" : z.toLocalDate().equals(Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().plusDays(1)) ? "tomorrow" : "date:" + DateTimeFormatter.ofPattern("MM-dd").format(z);
        return day + " " + DateTimeFormatter.ofPattern("HH:mm").format(z);
    }

    /** A reminder at this moment, as if it had been asked for. */
    static VoiceCommand reminder(String what, long at, long now) {
        String s = spec(at, now, true);
        return s.startsWith("today ") ? new VoiceCommand(VoiceCommand.Type.REMINDER, s.substring(6), what) : new VoiceCommand(VoiceCommand.Type.REMINDER_PLAN, s, what);
    }

    // ---------- "remind me 10 minutes before my meeting" ----------

    private static final String SPAN = "(?:(\\d{1,3}\\s*(?:minutes?|mins?|hours?|hrs?|nimish[a-z]*|ghant[a-z]*|gant[a-z]*)|(?:[a-z]+\\s+){1,2}?(?:minutes?|mins?|hours?|nimish[a-z]*|ghant[a-z]*|gant[a-z]*)|aragant[a-z]*)\\s+)?";
    private static final String KIND = "(?:meetings?|appointments?|calls?|class|interview|event|session|exam|flight|train|movie|match)", NAMED = "((?:(?!(?:the|my|next|this|a|an|before|and)\\s)[a-z]+\\s+){0,3}?" + KIND + "(?:\\s+with\\s+[a-z]+)?)";
    private static final Pattern BEFORE = Pattern.compile("^(?:remind|alert|notify|tell|wake)\\s+me(?:\\s+up)?\\s+" + SPAN + "before\\s+(?:(?:my|the|every|each|next)\\s+)*" + NAMED + "(?:\\s+(?:starts?|begins?))?$"
            + "|^(?:mujhe\\s+|muje\\s+)?(?:meri\\s+|mera\\s+|agli\\s+|next\\s+)*" + NAMED + "\\s+(?:se|ke|ki)\\s+" + SPAN + "(?:pehle|pahle|pehele)\\s+(?:mujhe\\s+)?(?:yaad\\s+(?:dilana|dila\\s*do|dilao|dila\\s*dena)|bata\\s*(?:na|dena|do)|batana)$"
            + "|^(?:naa\\s+|naaku\\s+|next\\s+)*" + NAMED + "\\s*(?:ki|ku)?\\s+" + SPAN + "(?:mundu|munde|mundhu|mundhe)\\s+(?:naa?ku\\s+|nannu\\s+)?(?:gurth?u\\s+(?:chey[a-z]*|chesi|pettu)|cheppu|cheppandi|lepu)$");

    /** CALENDAR "before" with "minutes|which event", or null. */
    static VoiceCommand before(String t) {
        if (!t.matches(".*\\b(?:before|pehle|pahle|pehele|mund(?:h)?[ue])\\b.*")) return null;
        Matcher m = BEFORE.matcher(t);
        if (!m.matches()) return null;
        String span = m.group(1) != null ? m.group(1) : m.group(4) != null ? m.group(4) : m.group(6), what = m.group(2) != null ? m.group(2) : m.group(3) != null ? m.group(3) : m.group(5);
        int secs = span == null ? 0 : AskUnclear.length(span.trim().replaceFirst("^aragant[a-z]*$", "half an hour"));
        if (secs < 0 || secs > 48 * 3600) return null;
        return new VoiceCommand(VoiceCommand.Type.CALENDAR, "before", secs / 60 + "|" + what.trim());
    }

    /** Sets it, or says why not. Null when the reminder itself has been said. */
    static String set(WakeWordService s, String heard, String message) {
        if (!Extras.has(s, android.Manifest.permission.READ_CALENDAR)) return "Boss, please allow calendar under Basics to get started in Jarvis setup first.";
        long now = System.currentTimeMillis();
        String[] p = message.split("\\|", 2);
        VoiceCommand r = from(NextEvent.read(s, now, now + NextEvent.LOOK_AHEAD_MS), Integer.parseInt(p[0]), p[1], now);
        if (r == null) return "Boss, I don't see a " + p[1].replaceFirst("s$", "") + " on your calendar. Tell me its time, like: I have a meeting tomorrow at 5.";
        s.commands.execute(heard, r, java.util.Collections.singletonList(heard), null, false);
        return null;
    }

    /** The reminder before the next such event, or null when there is none. minutes = 0 when none were said. Pure. */
    static VoiceCommand from(List<NextEvent.Ev> evs, int minutes, String what, long now) {
        NextEvent.Ev e = NextEvent.pick(evs, NextEvent.keyword(what), now);
        if (e == null || e.allDay) return null;
        long at = e.begin - (minutes == 0 ? Math.max(10, lead(e.title)) : minutes) * 60_000L;
        String clock = CLOCK.format(Instant.ofEpochMilli(e.begin).atZone(ZoneId.systemDefault()));
        return reminder((e.title.isEmpty() ? what : e.title) + " at " + clock, Math.max(at, now + 60_000), now);
    }
}
