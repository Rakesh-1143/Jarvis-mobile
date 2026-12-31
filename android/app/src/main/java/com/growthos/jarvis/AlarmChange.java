package com.growthos.jarvis;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * An alarm that is already set: "change my alarm to 7", "make my 6 am alarm 7:30", "postpone my alarm by 30 minutes",
 * "turn off tomorrow's alarm", "wake me up at 7 instead of 6", "alarm 7 ki marchu", "6 baje ka alarm 7 baje kar do",
 * "kal ka alarm band karo", with the words in any order. Android tells apps only when the next alarm rings, so a sentence
 * without the old time is about that one. The new alarm is set before the old one is turned off: one is always there.
 */
final class AlarmChange {
    private AlarmChange() { }

    static final String JOB = "moto14:alarm";

    private static final Pattern ALARM = Pattern.compile("\\b(?:alarm|alaram|alarams|alarms|alarmni|alarmnu)\\b"), WAKE = Pattern.compile("\\b(?:wake|get) me(?: up)?\\b");
    private static final String N = "(\\d{1,2})(?:[.: ]([0-5]\\d))?", AMPM = "(?:\\s*(am|pm|a\\.?m\\.?|p\\.?m\\.?)(?![a-z]))?";
    private static final Pattern TIME = Pattern.compile("\\b" + N + "(?![\\d:])" + AMPM);
    private static final String UNIT = "(minutes?|mins?|minutes?u?lu|nimishaa?lu|nimishaa?la|nimushaa?lu|hours?|hrs?|gh?ant[aeiu]|gh?antalu|gantala)";
    private static final Pattern LENGTH = Pattern.compile("\\b(\\d{1,3}|an?|one|ek|oka|half an|half a|aadha|aadhe|ara) ?" + UNIT + "\\b(?:\\s+(?:se|ke\\s+liye|paatu|patu))?");
    private static final Pattern IN_PART = Pattern.compile("(\\d{1,2}(?:[.: ][0-5]\\d)?)(?:\\s*(?:o'?\\s?clock|baje|gantalaki|gantalaku|gantala))?\\s+(?:in\\s+the\\s+|at\\s+)?(morning|afternoon|evening|night|subah|shaam|sham|raat|dopahar|udayam|poddunna|sayantram|saayantram|ratri|raatri)\\b");
    private static final Pattern PART_FIRST = Pattern.compile("\\b(morning|evening|night|subah|shaam|sham|raat|dopahar|udayam|poddunna|poddunne|sayantram|saayantram|ratri|raatri)\\s+(?:ke\\s+|ko\\s+|at\\s+)?(\\d{1,2}(?:[.: ][0-5]\\d)?)(?!\\s*(?:am|pm|minute|nimish|[\\d:]))");

    private static final Pattern CHANGE = Pattern.compile("\\b(?:change|move|shift|reschedule|update|edit|adjust|modify|marchu|maarchu|marchandi|maarchandi|maarchey|marchey|marchesey|maarchesey|jarupu|jarapu|badlo|badal|badaldo|instead|postpone|prepone|delay|extend|push|bring)\\b");
    private static final Pattern MAKE = Pattern.compile("\\b(?:make|set|put|kar|karo|kardo|karna|chey|cheyi|cheyyi|cheyandi|pettu|pettandi|petti|rakho|rakh|laga|lagao)\\b");
    private static final Pattern OFF = Pattern.compile("\\b(?:cancel|delete|remove|turn off|switch off|disable|skip|clear|off|teesey|theesey|teeseyi|teeseyyi|tiseyi|tisey|tiseyyi|teeseyandi|teesesey|vaddu|voddu|hatao|hata|hatado|band|nikal|aapu|aapey|aapeyi|don't need|do not need|don't want|no)\\b|\\bdon't (?=wake|get)");
    private static final Pattern LATER = Pattern.compile("\\b(?:later|late|back|postpone|delay|extend|push|aage|baad|tarvata|tarvataki|taruvata|venakki|venakaki|more|zyada)\\b"), EARLIER = Pattern.compile("\\b(?:earlier|early|prepone|advance|before|forward|pehle|jaldi|munde|mundu|munduga|munduku|sooner)\\b");
    private static final Pattern ASKS = Pattern.compile("\\b(?:is|did|do (?=i |we )|does|have|any|there|unda|undaa|undha|pettana|pettanaa|pettinda|hai|kya|laga (?=hai|hua)|ayyinda|confirm|check)\\b");
    /** The time that is there now: "from 6", "instead of 6", "6 se", "6 nunchi", "6 am alarm", "6 baje ka alarm". */
    private static final Pattern OLD_BEFORE = Pattern.compile("(?:from|instead of|not at|not|rather than|badulu|the|my|naa|mera)\\s+$"), OLD_FROM = Pattern.compile("(?:from|instead of|not at|not|rather than)\\s+$");
    private static final Pattern OLD_AFTER = Pattern.compile("^\\s*(?:o'?\\s?clock|baje|gantala|gantalaki|gantalaku|gantalanu|ki|ku|di|dhi)?\\s*(?:ka|wala|waala|wali|unna|pettina|ki)?\\s*(?:wala\\s+)?(?:alarm|alaram)\\b"), OLD_SE = Pattern.compile("^\\s*(?:baje|gantala|gantalaku|gantalaki)?\\s*(?:se|nunchi|nundi|badulu|ki badulu|ke badle|ki jagah)\\b");

    private static final Set<String> OWN = new HashSet<>(Arrays.asList(("i me my mine the a an it its it's this that that's which is was one ones please to at for from on of by and now just only then up be will want wants need needs can could you instead rather than not time timing "
            + "next upcoming coming ring rings ringing set alarm alaram alarms alarmni alarmnu wake get wakeup o'clock oclock clock am pm in "
            + "naa na nenu ni nu ki ku lo ti di dhi nunchi nundi badulu gantala gantalaki gantalaku gantalanu ganta unna pettina chey cheyi cheyyi cheyandi cheyyandi pettu pettandi petti konchem daanni aa tarvati "
            + "mera mere meri apna ka ke ko ki se par pe tak wala waala wali baje liye karo kar kardo do dena dijiye karna rakho rakh lagao laga hua hai kya agla agle badle jagah ek thoda badhao badha set "
            + "have any there did does do kuch koi undi").split(" ")));
    private static final String PARTS = "tomorrow's|tomorrows|tomorrow|today's|todays|today|tonight's|tonights|tonight|morning's|morning|afternoon|evening's|evening|night's|night|repu|repati|repatiki|repatidi|ivala|ivvala|eeroju|udayam|udayanne|udayaniki|poddunna|poddunne|poddunnadi|sayantram|saayantram|ratri|raatri|kal|aaj|subah|shaam|sham|raat|dopahar", DAYS = MoreRepeats.ANY_DAY + "'?s?";
    private static final Pattern PART = Pattern.compile("\\b(?:(?:(?:on|for|next|this|coming) )?" + DAYS + "|" + PARTS + ")\\b"), WEEKDAY = Pattern.compile("(?:.* )?(" + MoreRepeats.ANY_DAY + ")(?:'?s)?");

    /** ALARM_CONTROL for a time to turn off, {@link #JOB} with "what|old time or day|new time or minutes", NEXT_ALARM for "is my alarm on"; or null. */
    static VoiceCommand parse(String heard) {
        if (heard == null || heard.length() > 90) return null;
        String t = heard;
        boolean wake = false;
        if (!ALARM.matcher(t).find()) { if (!(wake = WAKE.matcher(t).find())) return null; }
        if (Pattern.matches(".*\\b(?:all|both|every|daily|weekdays?|weekends?|roz|roju|pratiroju|sab|saare|anni|remind|reminder|timer|snooze|ringing|sound|tone|ringtone|volume|app|page|clock app|name|label|song)\\b.*", t)) return null;
        t = numbers(t);
        Matcher len = LENGTH.matcher(t);
        boolean change = CHANGE.matcher(t).find(), off = OFF.matcher(t).find();
        if (len.find()) { // "postpone my alarm by 30 minutes", "wake me up 10 minutes earlier"
            boolean late = LATER.matcher(t).find(), early = EARLIER.matcher(t).find();
            if (late == early && !(early && t.matches(".*\\b(?:bring|push|move)\\b.*\\bforward\\b.*")) || off) return null;
            if (t.matches(".*\\bin\\s+" + Pattern.quote(len.group()) + ".*") || t.matches(".*\\b(?:push|move|shift)\\b.*\\bforward\\b.*")) return null; // "wake me in 30 minutes"; "forward" can be both
            if (!change && !wake && !MAKE.matcher(t).find() && !t.matches(".*\\b(?:late|later|earlier|early|badha\\w*)\\b.*")) return null;
            String rest = t.substring(0, len.start()) + " " + t.substring(len.end());
            Matcher old = TIME.matcher(rest);
            String which = old.find() ? time(old) : "";
            if (!which.isEmpty()) rest = rest.substring(0, old.start()) + " " + rest.substring(old.end());
            Matcher day = PART.matcher(rest);
            if (which.isEmpty() && day.find()) which = part(day.group());
            rest = PART.matcher(rest).replaceAll(" ");
            return own(LATER.matcher(EARLIER.matcher(CHANGE.matcher(MAKE.matcher(rest).replaceAll(" ")).replaceAll(" ")).replaceAll(" ")).replaceAll(" ")) ? job("by", which, String.valueOf((late ? 1 : -1) * minutes(len))) : null;
        }
        List<String> old = new ArrayList<>(), fresh = new ArrayList<>();
        StringBuilder rest = new StringBuilder();
        Matcher m = TIME.matcher(t);
        int from = 0;
        while (m.find()) {
            String before = t.substring(0, m.start()), after = t.substring(m.end());
            boolean was = OLD_FROM.matcher(before).find() || OLD_SE.matcher(after).find() || OLD_AFTER.matcher(after).find();
            (was ? old : fresh).add(time(m));
            rest.append(t, from, m.start()).append(' ');
            from = m.end();
        }
        rest.append(t.substring(from));
        if (old.size() + fresh.size() > 2 || old.size() == 2) return null;
        String words = rest.toString();
        Matcher day = PART.matcher(words);
        String which = day.find() ? part(day.group()) : "";
        if (day.find()) { String more = part(day.group()); if (!more.equals(which)) which = which.equals("tomorrow") || which.equals("today") ? which + " " + more : more + " " + which; }
        String left = PART.matcher(words).replaceAll(" ");
        if (fresh.size() == 1 && old.size() == 0 && change && !off || fresh.size() == 1 && old.size() == 1 && !off && (change || MAKE.matcher(t).find() || wake)) {
            if (!own(CHANGE.matcher(MAKE.matcher(left).replaceAll(" ")).replaceAll(" "))) return null;
            return job("to", old.isEmpty() ? which : old.get(0), fresh.get(0));
        }
        if (change) return null;
        if (off) {
            if (!own(OFF.matcher(left).replaceAll(" "))) return null;
            String at = old.size() == 1 ? old.get(0) : fresh.size() == 1 ? fresh.get(0) : null;
            if (at != null && onDay(which)) return old.size() + fresh.size() == 1 ? job("off", which, at) : null; // "cancel monday's 6 am alarm": not tomorrow's
            if (at != null) return old.size() + fresh.size() == 1 && !wake ? new VoiceCommand(VoiceCommand.Type.ALARM_CONTROL, "cancel:" + near(at, null, false)) : null;
            boolean next = Pattern.matches(".*\\b(?:next|upcoming|coming|agla|agle|tarvati)\\b.*", t) || wake;
            return which.isEmpty() && !next ? null : job("off", which, "");
        }
        if (fresh.size() == 1 && old.isEmpty() && (Pattern.matches("make\\s+(?:my|the)\\s+(?:next\\s+|[a-z]+day(?:'s)?\\s+)?alarm\\b.*", t) || Pattern.matches("(?:mera\\s+|apna\\s+)?alarm\\s+ko\\b.*", t) || Pattern.matches("mera\\s+alarm\\b.*\\bkar\\s?(?:do|dena|dijiye)$|mera\\s+alarm\\b.*\\bkaro$", t) && !Pattern.matches(".*\\bset\\b.*", t))) return own(MAKE.matcher(left).replaceAll(" ")) ? job("to", which, fresh.get(0)) : null;
        if (ASKS.matcher(t).find() && !wake && own(ASKS.matcher(left).replaceAll(" ")) && !t.matches(".*\\b(?:set|pettu|lagao|laga do|kar do|karo)$")) {
            String at = old.size() == 1 ? old.get(0) : fresh.size() == 1 ? fresh.get(0) : null;
            return at == null ? t.matches("(?:is|do|did)\\b.*|.*\\b(?:unda|undaa|undha|kya|pettana|pettanaa|pettinda)\\b.*|.*\\bhai$") ? new VoiceCommand(VoiceCommand.Type.NEXT_ALARM, "") : null : old.size() + fresh.size() == 1 ? job("ask", at, "") : null;
        }
        return null;
    }

    private static VoiceCommand job(String what, String which, String to) { return new VoiceCommand(VoiceCommand.Type.INFO, JOB, what + "|" + which + "|" + to); }

    private static boolean own(String rest) {
        for (String w : Pattern.of("\\s+").split(rest.trim())) if (!w.isEmpty() && !OWN.contains(w)) return false;
        return true;
    }

    /** "seven thirty" → "7 30", "half past six" → "6:30", "7 in the morning" → "7 am", "subah 7 baje" → "7 am". */
    static String numbers(String t) {
        String q = Reword13.quarters(t); if (q != null) t = q;
        q = Reword13.numbers(t); if (q != null) t = q;
        Matcher past = Pattern.compile("\\b(half past|quarter past|quarter to)\\s+(\\S+)").matcher(Spoken.numbers(t));
        t = Spoken.numbers(t);
        if (past.find() && past.group(2).matches("\\d{1,2}")) {
            int h = Integer.parseInt(past.group(2));
            String at = past.group(1).equals("half past") ? h + ":30" : past.group(1).equals("quarter past") ? h + ":15" : (h == 1 ? 12 : h - 1) + ":45";
            t = t.substring(0, past.start()) + at + t.substring(past.end());
        }
        Matcher m = IN_PART.matcher(t);
        if (m.find()) t = t.substring(0, m.start()) + m.group(1).trim() + " " + half(m.group(2), m.group(1)) + t.substring(m.end());
        else if ((m = PART_FIRST.matcher(t)).find()) t = t.substring(0, m.start()) + m.group(2).trim() + " " + half(m.group(1), m.group(2)) + t.substring(m.end());
        return Pattern.replaceAll(t, "\\s+", " ").trim();
    }

    private static String half(String part, String at) {
        int h = Integer.parseInt(Pattern.replaceFirst(at, "\\D.*", ""));
        String p = part(part);
        return p.equals("morning") ? "am" : p.equals("night") ? h <= 4 || h == 12 ? "am" : "pm" : "pm";
    }

    /** "6:30 pm" from a time that was said; "6" and "6:30" stay without am or pm. */
    private static String time(Matcher m) {
        String half = m.group(3) == null ? "" : m.group(3).charAt(0) == 'a' ? " am" : " pm";
        return Integer.parseInt(m.group(1)) + (m.group(2) == null ? "" : ":" + m.group(2)) + half;
    }

    private static int minutes(Matcher m) {
        String n = m.group(1), u = m.group(2);
        int per = u.startsWith("m") || u.startsWith("n") ? 1 : 60;
        return n.matches("half an|half a|aadha|aadhe|ara") ? 30 : (n.matches("an?|one|ek|oka") ? 1 : Integer.parseInt(n)) * per;
    }

    private static String part(String w) {
        Matcher on = WEEKDAY.matcher(w);
        if (on.matches()) return MoreRepeats.day(on.group(1)).name().toLowerCase(Locale.ROOT);
        w = Pattern.replaceFirst(w, "'?s$", "");
        return Pattern.matches("tomorrow|repu|repati|repatiki|repatidi|kal", w) ? "tomorrow" : Pattern.matches("today|ivv?ala|eeroju|aaj", w) ? "today" : Pattern.matches("tonight", w) ? "today night"
                : Pattern.matches("morning|udaya.*|poddunn.*|subah", w) ? "morning" : Pattern.matches("afternoon|dopahar", w) ? "afternoon" : Pattern.matches("evening|saa?yantram|sha+m", w) ? "evening" : "night";
    }

    // ---------- what to do ----------

    /** What to turn off and to set, "" for nothing, and what to say. */
    static final class Plan {
        final String off, set, words;
        Plan(String off, String set, String words) { this.off = off; this.set = set; this.words = words; }
    }

    /** payload: "what|which|to" from {@link #parse}; next: when the next alarm rings, or null when none is set. Plain Java (unit-tested). */
    static Plan plan(String payload, LocalDateTime next, LocalDateTime now) {
        String[] p = payload.split("\\|", -1);
        String what = p[0], which = p[1], to = p[2], nextAt = next == null ? null : hhmm(next.getHour(), next.getMinute());
        boolean said = which.matches("\\d.*");
        String base = said ? near(which, nextAt, nextAt != null && sameFace(which, next)) : nextAt;
        if (onDay(which) && next == null && !what.equals("ask")) return new Plan("", "", "Boss, you have no alarms set.");
        if (onDay(which) && next != null && (!fits(which, next, now) || what.equals("off") && !to.isEmpty() && !near(to, nextAt, sameFace(to, next)).equals(nextAt)))
            return new Plan("", "", "Boss, the phone shows me only your next alarm, at " + clock(nextAt) + " " + day(next, now) + ", so I haven't changed anything. Say open the clock, and change the other one there.");
        if (what.equals("ask")) {
            if (next == null) return new Plan("", "", "No Boss, no alarm is set.");
            if (base.equals(nextAt)) return new Plan("", "", "Yes Boss, your next alarm is at " + clock(nextAt) + " " + day(next, now) + ".");
            return new Plan("", "", "Boss, your next alarm is at " + clock(nextAt) + " " + day(next, now) + ". The phone shows me only the next one.");
        }
        if (what.equals("off")) {
            if (said) return new Plan(base, "", "Turning off your " + clock(base) + " alarm, Boss.");
            if (next == null) return new Plan("", "", "Boss, you have no alarms set.");
            if (!fits(which, next, now)) return new Plan("", "", "Boss, your next alarm is at " + clock(nextAt) + " " + day(next, now) + ". Say the time of the one to turn off, like turn off the 6 AM alarm.");
            return new Plan(nextAt, "", "Turning off your " + clock(nextAt) + " alarm for " + day(next, now) + ", Boss.");
        }
        if (what.equals("by")) {
            if (base == null) return new Plan("", "", "Boss, you have no alarms set.");
            if (!said && !fits(which, next, now)) return new Plan("", "", "Boss, your next alarm is at " + clock(nextAt) + " " + day(next, now) + ". Say the time of the one to move.");
            int m = Math.floorMod(minute(base) + Integer.parseInt(to), 24 * 60);
            return moved(base, hhmm(m / 60, m % 60));
        }
        String fresh = near(to, base, false);
        if (base == null) return new Plan("", fresh, "Boss, no other alarm was set, so I set one for " + clock(fresh) + ".");
        if (!said && !fits(which, next, now)) return new Plan("", fresh, "Alarm set for " + clock(fresh) + ", Boss. Your " + clock(nextAt) + " alarm " + day(next, now) + " stays.");
        return moved(base, fresh);
    }

    private static Plan moved(String was, String now) {
        return was.equals(now) ? new Plan("", "", "Boss, your alarm is already at " + clock(now) + ".") : new Plan(was, now, "Your " + clock(was) + " alarm is now at " + clock(now) + ", Boss.");
    }

    /** Does it name a day of the week ("monday", "monday morning")? */
    private static boolean onDay(String which) {
        for (String w : which.split(" ")) if (MoreRepeats.day(w) != null) return true;
        return false;
    }

    /** Is the next alarm the one meant with "tomorrow", "morning", "today night"? After midnight, "tomorrow" is still the coming morning. */
    private static boolean fits(String which, LocalDateTime next, LocalDateTime now) {
        LocalDate day = next.toLocalDate(), today = now.toLocalDate();
        int h = next.getHour();
        for (String w : which.split(" ")) {
            java.time.DayOfWeek on = MoreRepeats.day(w);
            if (on != null && on != next.getDayOfWeek()) return false;
            if (w.equals("tomorrow") && !day.equals(today.plusDays(1)) && !(now.getHour() < 5 && day.equals(today))) return false;
            if (w.equals("today") && !day.equals(today) && !(which.contains("night") && Duration.between(now, next).toHours() < 12)) return false;
            if (w.equals("morning") && (h < 3 || h >= 12) || w.equals("afternoon") && (h < 12 || h > 16) || w.equals("evening") && (h < 15 || h > 21) || w.equals("night") && h > 4 && h < 18) return false;
        }
        return true;
    }

    /** "6 am", "6:30" or "18" as "06:30": with no am or pm, the one nearest to the other alarm's time, or as an alarm is set when there is none. */
    static String near(String said, String base, boolean exact) {
        Matcher m = TIME.matcher(said);
        if (!m.find()) return base;
        int h = Integer.parseInt(m.group(1)), min = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
        if (exact) return base;
        if (m.group(3) != null) h = h % 12 + (m.group(3).startsWith("p") ? 12 : 0);
        else if (h <= 12 && base != null) {
            int am = h % 12 * 60 + min, b = minute(base);
            h = apart(am, b) < apart(am + 720, b) || apart(am, b) == apart(am + 720, b) && b < 720 && h != 12 ? h % 12 : h % 12 + 12;
        }
        return hhmm(h % 24, min);
    }

    private static int apart(int a, int b) { int d = Math.abs(a - b); return Math.min(d, 1440 - d); }
    /** "6" or "6:30" with no am or pm is the next alarm's own time, in the morning or in the evening. */
    private static boolean sameFace(String said, LocalDateTime next) {
        Matcher m = TIME.matcher(said);
        return m.find() && m.group(3) == null && Integer.parseInt(m.group(1)) % 12 == next.getHour() % 12 && (m.group(2) == null ? 0 : Integer.parseInt(m.group(2))) == next.getMinute();
    }
    private static int minute(String hhmm) { return Integer.parseInt(hhmm.substring(0, 2)) * 60 + Integer.parseInt(hhmm.substring(3)); }
    private static String hhmm(int h, int m) { return String.format(Locale.ROOT, "%02d:%02d", h, m); }
    private static String clock(String hhmm) { return DailyBriefing.spokenTime(Integer.parseInt(hhmm.substring(0, 2)), Integer.parseInt(hhmm.substring(3))); }
    private static String day(LocalDateTime at, LocalDateTime now) { return WeatherWords.dayName(at.toLocalDate(), now.toLocalDate()); }

    // ---------- doing it ----------

    /** Stops, snoozes or turns off an alarm or a timer. With nothing ringing it says so, or what the Clock app turned off instead. */
    static void control(WakeWordService s, String heard, String target) {
        LocalDateTime next = Extras.nextAlarmAt(s);
        String at = meant(heard, target, next);
        if (at.equals("timer")) { Ringing.timer(s, heard); return; }
        if (at.startsWith("cancel:")) { run(s, heard, "off|" + said(at.substring(7)) + "|", s::endInteraction); return; }
        s.remember(heard, "alarm " + at);
        boolean now = at.matches("dismiss|snooze.*"), quiet = now && !Ringing.alarm(s);
        if (now && !quiet) {
            if (at.startsWith("snooze")) Ringing.snooze(s, at.contains(":") ? Integer.parseInt(at.substring(7)) : 0);
            else { Ringing.stop(s); s.say(SystemControl.alarmWords(at), s::endInteraction); }
            return;
        }
        AppOpener.open(s, SystemControl.alarmIntent(at).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        if (quiet) s.main.postDelayed(() -> s.say(quietWords(at, next, Extras.nextAlarmAt(s), LocalDateTime.now()), s::endInteraction), 1200);
        else s.say(SystemControl.alarmWords(at), s::endInteraction);
    }

    /** "18:00" → "6:00 pm", as {@link #plan} reads it. */
    static String said(String hhmm) { int h = minute(hhmm) / 60; return (h % 12 == 0 ? 12 : h % 12) + hhmm.substring(2) + (h < 12 ? " am" : " pm"); }

    /** "Cancel the 6 o'clock alarm" with the next one at 6 in the evening: "cancel:18:00", not the morning. */
    static String meant(String heard, String target, LocalDateTime next) {
        if (next == null || heard == null || !target.startsWith("cancel:") || heard.matches("(?i).*(?:\\b[ap]\\.?\\s?m\\b|\\d[ap]m\\b|morning|evening|night|noon|subah|shaam|raat|udayam|sayantram|ratri).*")) return target;
        String at = target.substring(7);
        return next.getHour() % 12 == Integer.parseInt(at.substring(0, 2)) % 12 && next.getMinute() == Integer.parseInt(at.substring(3)) ? "cancel:" + hhmm(next.getHour(), next.getMinute()) : target;
    }

    /** "Turn off the alarm" or "snooze" with nothing ringing. The Clock app turns off an alarm that is the only one: left is the next one after that. */
    static String quietWords(String target, LocalDateTime next, LocalDateTime left, LocalDateTime now) {
        if (target.startsWith("snooze")) return "Boss, no alarm is ringing.";
        if (next == null) return "Boss, no alarm is ringing, and none is set.";
        String which = clock(hhmm(next.getHour(), next.getMinute()));
        return next.equals(left) ? "Boss, no alarm is ringing. Your next alarm is at " + which + " " + day(next, now) + ". To turn it off, say cancel my next alarm." : "Your " + which + " alarm for " + day(next, now) + " is off, Boss.";
    }

    /** A slow phone's Clock app takes a moment to turn an alarm off: only after this long it is told that it still has it. */
    private static final int OFF_MS = 8000;

    /** An app can't end an alarm that repeats: the Clock app only skips its next ring. Says when it rings again, or "" when the alarm (off, the next one before) is really off. left: the next alarm now. Plain Java (unit-tested). */
    static String repeats(String off, LocalDateTime next, LocalDateTime left, LocalDateTime now) {
        if (off.isEmpty() || next == null || left == null || !left.isAfter(next) || !hhmm(next.getHour(), next.getMinute()).equals(off) || !hhmm(left.getHour(), left.getMinute()).equals(off)) return "";
        return "That alarm repeats, so only the next one is off. It rings again " + (day(left, now).equals("tomorrow") ? "tomorrow" : "on " + day(left, now)) + ". To end it, switch it off in the Clock app.";
    }

    static void run(WakeWordService s, String heard, String payload, Runnable done) {
        LocalDateTime now = LocalDateTime.now(), next = Extras.nextAlarmAt(s);
        Plan p = plan(payload, next, now);
        AlarmThere.tells(s);
        s.remember(heard, "alarm: " + (p.set.isEmpty() ? "" : "set " + p.set + " ") + (p.off.isEmpty() ? "" : "off " + p.off));
        if (!p.set.isEmpty()) s.lastAction = new VoiceCommand(VoiceCommand.Type.ALARM, p.set, ""); // then "make it 7:15" is about the new one
        if (p.off.isEmpty() && p.set.isEmpty()) { s.say(p.words, done); return; }
        Runnable off = () -> AppOpener.open(s, SystemControl.alarmIntent("cancel:" + p.off).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        Runnable set = () -> AppOpener.open(s, PhoneActions.alarm(minute(p.set) / 60, minute(p.set) % 60));
        QuickAct.act(s, p.words, () -> {
            if (p.set.isEmpty()) { off.run(); return; }
            set.run();
            if (!p.off.isEmpty()) s.main.postDelayed(off, 900); // the Clock app takes them one after the other
        }, () -> {
            Runnable end = p.set.isEmpty() ? done : () -> AlarmThere.check(s, AlarmThere.rings(p.set, null, now), set, done); // the old one is off: the new one has to be there
            java.util.function.BooleanSupplier gone = () -> { LocalDateTime left = Extras.nextAlarmAt(s); return left == null || !left.equals(next) || !hhmm(left.getHour(), left.getMinute()).equals(p.off); };
            Runnable isOff = () -> { String more = repeats(p.off, next, Extras.nextAlarmAt(s), LocalDateTime.now()); if (more.isEmpty()) end.run(); else s.say(more, end); };
            if (p.off.isEmpty() || gone.getAsBoolean()) { isOff.run(); return; }
            WaitUntil.then(s.main, OFF_MS, gone, () -> {
                if (gone.getAsBoolean()) { isOff.run(); return; }
                AppOpener.open(s, new android.content.Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
                s.say("Boss, the Clock app still has the " + clock(p.off) + " alarm. I've opened it, please switch it off there.", done);
            });
        });
    }
}
