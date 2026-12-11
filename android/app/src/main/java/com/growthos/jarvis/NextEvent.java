package com.growthos.jarvis;

import android.Manifest;
import android.content.Context;
import android.database.Cursor;
import android.provider.CalendarContract;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "what's my next meeting", "when is my next appointment", "when's my dentist appointment": the next event on the
 * phone's calendar (one whose title has "dentist" when that word is said). Parsed as CALENDAR with target "next" and
 * message the thing asked about ("meeting", "dentist appointment"). Read on the phone, no internet needed.
 */
final class NextEvent {
    private NextEvent() { }

    static final long LOOK_AHEAD_MS = 60L * 24 * 3600 * 1000;
    private static final String KIND = "(meeting|meetings|appointment|appt|event|call|class|interview|session)";
    private static final String WORDS = "([a-z][a-z' ]{0,30}?\\s+)?";
    static final Pattern ASK = Pattern.compile(
            "^(?:what(?:'s|s| is)|when(?:'s|s| is)|what time is|tell me|read|check)\\s+(?:me\\s+)?(?:my|the)\\s+next\\s+" + WORDS + KIND + "$"
            + "|^(?:when(?:'s|s| is| do i have)|what time is|what day is)\\s+(?:my|the)\\s+" + WORDS + "(meeting|appointment|appt|interview)$"
            + "|^(?:my\\s+)?next\\s+()(meeting|appointment|event)$");
    /** Words that only say what kind of event: not looked for in the title. */
    private static final Pattern GENERIC = Pattern.compile("(?:meetings?|appointment|appt|event|call|class|interview|session|calendar|upcoming|the|my|a|an|with|and)");

    /** CALENDAR "next" with the thing asked about, or null. */
    static VoiceCommand parse(String t) {
        // "what time is my meeting with ravi": the person is looked for in the title too.
        Matcher with = Pattern.compile("^(.+?\\s+(?:meeting|appointment|call|interview|session))\\s+with\\s+([a-z][a-z' ]{0,30})$").matcher(t);
        String who = with.matches() ? with.group(2).trim() : "";
        Matcher m = ASK.matcher(with.matches() ? with.group(1) : t);
        if (!m.matches()) return null;
        String words = null, kind = null;
        for (int g = 1; g + 1 <= m.groupCount(); g += 2) if (m.group(g + 1) != null) { words = m.group(g); kind = m.group(g + 1); break; }
        if (kind == null) return null;
        String phrase = ((words == null ? "" : words.trim()) + " " + (kind.equals("meetings") ? "meeting" : kind.equals("appt") ? "appointment" : kind)).trim();
        return new VoiceCommand(VoiceCommand.Type.CALENDAR, "next", who.isEmpty() ? phrase : phrase + " with " + who);
    }

    /** The words to find in an event's title: "dentist appointment" gives "dentist", "next meeting" gives "". */
    static String keyword(String phrase) {
        StringBuilder b = new StringBuilder();
        for (String w : (phrase == null ? "" : phrase.toLowerCase(Locale.ROOT)).split("\\s+")) {
            w = w.replaceFirst("'s$", "").replaceAll("[^a-z0-9]", "");
            if (w.length() < 2 || GENERIC.matcher(w).matches()) continue;
            b.append(b.length() == 0 ? "" : " ").append(w);
        }
        return b.toString();
    }

    /** One calendar event: its title, start time and whether it lasts all day (all-day starts are midnight UTC). */
    static final class Ev {
        final String title; final long begin; final boolean allDay;
        Ev(String title, long begin, boolean allDay) { this.title = title == null ? "" : title.trim(); this.begin = begin; this.allDay = allDay; }
    }

    /**
     * The next event that hasn't started yet (an all-day one counts until its day ends). Without a keyword all-day
     * events are skipped (holidays and birthdays are not meetings); with one, every word must be in the title.
     */
    static Ev pick(List<Ev> evs, String keyword, long now) {
        String[] want = keyword == null || keyword.isEmpty() ? new String[0] : keyword.split(" ");
        Ev best = null;
        for (Ev e : evs) {
            if (e == null) continue;
            if (e.allDay ? e.begin + 24L * 3600 * 1000 <= now : e.begin < now) continue;
            if (want.length == 0 && e.allDay) continue;
            String title = e.title.toLowerCase(Locale.ROOT);
            boolean all = true;
            for (String w : want) if (!has(title, w)) { all = false; break; }
            if (!all) continue;
            if (best == null || e.begin < best.begin) best = e;
        }
        return best;
    }

    /** The word in the title; "doctor" also matches "Dr" ("Dr Rao checkup"). */
    private static boolean has(String title, String w) {
        if (title.contains(w)) return true;
        return (w.equals("doctor") || w.equals("doctors")) && Pattern.compile("\\bdr\\b").matcher(title).find();
    }

    /** "Boss, your next meeting is Standup at 10:30 AM today." */
    static String words(Ev e, String phrase, long now, TimeZone tz) {
        ZoneId zone = tz.toZoneId();
        LocalDate today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        LocalDate day = Instant.ofEpochMilli(e.begin).atZone(e.allDay ? ZoneOffset.UTC : zone).toLocalDate();
        long d = ChronoUnit.DAYS.between(today, day);
        String when = d <= 0 ? "today" : d == 1 ? "tomorrow" : d < 7 ? "on " + day.format(DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH))
                : "on " + day.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH));
        String at = e.allDay ? "all day " + when
                : DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH).format(Instant.ofEpochMilli(e.begin).atZone(zone)) + " " + when;
        String what = keyword(phrase).isEmpty() ? "next " + (phrase == null || phrase.isEmpty() ? "event" : phrase) : phrase;
        String title = e.title.isEmpty() ? "an event" : e.title;
        return "Boss, your " + what + " is " + title + (e.allDay ? ", " : " at ") + at + ".";
    }

    /** What to say: the calendar first, then what the owner told Jarvis, then that there is none. */
    static String say(Context c, String phrase) {
        long now = System.currentTimeMillis();
        String kw = keyword(phrase);
        if (!Extras.has(c, Manifest.permission.READ_CALENDAR)) {
            String fact = told(c, phrase, kw);
            return fact != null ? "Boss, you told me: " + Memory.toYou(fact) + "." : "Boss, please allow calendar in Jarvis setup first.";
        }
        Ev e = pick(read(c, now), kw, now);
        if (e != null) return words(e, phrase, now, TimeZone.getDefault());
        String fact = told(c, phrase, kw);
        if (fact != null) return "Boss, it's not on your calendar, but you told me: " + Memory.toYou(fact) + ".";
        return kw.isEmpty() ? "Boss, there's no " + phrase + " on your calendar in the next 60 days."
                : "Boss, I don't see a " + phrase + " on your calendar in the next 60 days.";
    }

    /** A fact the owner told Jarvis about it ("my dentist appointment is on Friday"); only when a keyword was said. */
    private static String told(Context c, String phrase, String kw) {
        if (kw.isEmpty()) return null;
        try { return Memory.recall(Memory.all(c), phrase); } catch (Exception ex) { ErrorLog.ignored("NextEvent.told", ex); return null; }
    }

    /** Events from a day ago (all-day ones of today) to 60 days ahead. */
    private static List<Ev> read(Context c, long now) {
        List<Ev> out = new ArrayList<>();
        String[] cols = {CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY};
        try (Cursor cur = CalendarContract.Instances.query(c.getContentResolver(), cols, now - 24L * 3600 * 1000, now + LOOK_AHEAD_MS)) {
            while (cur != null && cur.moveToNext()) out.add(new Ev(cur.getString(0), cur.getLong(1), cur.getInt(2) == 1));
        } catch (Exception ex) { ErrorLog.ignored("NextEvent.read", ex); }
        return out;
    }
}
