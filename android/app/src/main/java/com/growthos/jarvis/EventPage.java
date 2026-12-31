package com.growthos.jarvis;

import android.Manifest;
import android.content.ContentUris;
import android.content.Intent;
import android.provider.CalendarContract;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Cancel my meeting on friday", "move the dentist appointment to friday at 4", "repu meeting cancel chey": it used to open the
 * calendar and leave the owner to look for it. Now the event itself opens, and for a move its change page. Jarvis may only
 * read the calendar, so the last tap stays with the owner.
 */
final class EventPage {
    private EventPage() { }

    static final String JOB = "moto14:event";

    private static final String OFF = "cancel|delete|remove|call off|drop", MOVE = "move|reschedule|shift|postpone|prepone|change|push|marchu";
    private static final String DO = "(?:karo|kar do|kardo|kar dena|karna|chey|cheyi|cheyyi|cheyandi|cheyyandi|chesey|chesei)";
    private static final Pattern FIRST = Pattern.compile("^(?:please\\s+)?(?:can you\\s+|could you\\s+)?(?:(" + OFF + ")|(" + MOVE + "))\\s+(.+)$");
    private static final Pattern LAST = Pattern.compile("^(.+?)\\s+(?:ni\\s+|ko\\s+)?(?:(" + OFF + ")(?:\\s+" + DO + ")?|(" + MOVE + ")(?:\\s+" + DO + ")?)$");
    private static final Pattern KIND = Pattern.compile("\\b(?:meetings?|appointments?|appt|events?|interview|session)\\b");
    private static final Pattern NOT = Pattern.compile("\\b(?:all|every|each|reminders?|remind|alarms?|timers?|call|message|invite|invitation|link|notes?|photos?|video|zoom|google meet|calendar app|subscription|order|booking|ticket|cab|name|title|location|place)\\b");
    private static final Pattern BY = Pattern.compile("\\s+by\\s+(\\d{1,3}|an?|one|half an|half a)\\s+(hours?|hrs?|minutes?|mins?|days?|weeks?)$");
    private static final Pattern BARE = Pattern.compile("(?:^|\\s)(?:at\\s+)?(1[0-2]|[1-9])(?:[: ]([0-5]\\d))?$");
    private static final Pattern TO = Pattern.compile("^(.+)\\s+(?:to|till|until|for)\\s+(.+)$"), KI = Pattern.compile("^(.+?\\b(?:meetings?|appointments?|appt|events?|interview|session))\\s+(?:ni\\s+|ko\\s+)?(.+?)$");

    /** {@link #JOB} with "off|dentist appointment|2027-01-01|17:00||", "move|meeting|||2027-01-01|16:00" or "by|meeting|||60|", or null. t: plain small Latin letters. */
    static VoiceCommand parse(String t, LocalDate today) {
        if (t.length() > 100 || !KIND.matcher(t).find() || NOT.matcher(t).find()) return null;
        Matcher m = FIRST.matcher(t), l = LAST.matcher(t);
        boolean first = m.matches();
        if (!first && !l.matches()) return null;
        String what = first ? m.group(3) : l.group(1);
        boolean move = (first ? m.group(2) : l.group(3)) != null;
        if (!move) return of("off", what, today, "", "");
        Matcher by = BY.matcher(what);
        if (by.find()) {
            String n = by.group(1), u = by.group(2);
            int per = u.startsWith("m") ? 1 : u.startsWith("h") ? 60 : u.startsWith("d") ? 1440 : 10080, k = n.startsWith("half") ? per / 2 : (n.matches("an?|one") ? 1 : Integer.parseInt(n)) * per;
            return of("by", what.substring(0, by.start()), today, String.valueOf(t.matches(".*\\b(?:prepone|earlier|before)\\b.*") ? -k : k), "");
        }
        Matcher to = first ? TO.matcher(what) : KI.matcher(what);
        if (!to.matches()) return first ? of("move", what, today, "", "") : null;
        String when = to.group(2).replaceFirst("\\s+(?:ki|ku|ko|pe|par|baje|gantalaki|o'?\\s?clock)$", ""), hour = "";
        Matcher bare = BARE.matcher(when); // "to 6", "to friday 6:30": in the morning or the evening, as the event is now
        if (bare.find()) { hour = bare.group(1) + ":" + (bare.group(2) == null ? "00" : bare.group(2)) + "?"; when = when.substring(0, bare.start()).trim(); }
        if (!hour.isEmpty() && when.isEmpty()) return of("move", to.group(1), today, "", hour);
        CalendarDays.When w = CalendarDays.when(when, today);
        if (w == null || w.days != 1 || !w.rest.replaceAll("\\b(?:at|on|the|ki|ku|ko|pe|par|baje|gantalaki)\\b|@", " ").trim().isEmpty() || w.from == null && w.at.isEmpty()) return null;
        return of("move", to.group(1), today, w.from == null ? "" : w.from.toString(), hour.isEmpty() ? w.at : hour);
    }

    private static VoiceCommand of(String what, String which, LocalDate today, String day, String at) {
        CalendarDays.When w = CalendarDays.when(which, today);
        if (w == null || w.days != 1) return null;
        String name = w.rest.replaceAll("\\b(?:my|the|our|a|an|for|on|at|of|in|this|that|naa?|mera|meri|mere|ki|ka|ke|ku|ko|ni|unna|wali|wala|baje|gantala|next|is)\\b|@|'s?\\b", " ").replaceAll("\\s+", " ").trim();
        if (name.split(" ").length > 5 || name.matches(".*\\d.*")) return null;
        return new VoiceCommand(VoiceCommand.Type.INFO, JOB, String.join("|", what, name, w.from == null ? "" : w.from.toString(), w.at, day, at));
    }

    /** The first event still to come that has these words in its title, on this day and at this hour when they were said. Pure. */
    static NextEvent.Ev pick(List<NextEvent.Ev> all, String name, String day, String at, long now, ZoneId zone) {
        String kw = NextEvent.keyword(name);
        NextEvent.Ev best = null;
        for (NextEvent.Ev e : all) {
            ZonedDateTime b = Instant.ofEpochMilli(NextEvent.start(e, zone)).atZone(zone);
            if (e.allDay ? kw.isEmpty() || NextEvent.allDayEnd(e, zone) <= now : (e.end > e.begin ? e.end : e.begin) < now) continue;
            if (!day.isEmpty() && !b.toLocalDate().toString().equals(day) || !at.isEmpty() && (e.allDay || !b.toLocalTime().equals(LocalTime.parse(at)))) continue;
            boolean fits = true;
            for (String w : kw.split(" ")) if (!w.isEmpty() && !NextEvent.has(e.title.toLowerCase(Locale.ROOT), w)) fits = false;
            if (fits && (best == null || e.begin < best.begin)) best = e;
        }
        return best;
    }

    /** When it starts after the change. Pure. */
    static ZonedDateTime moved(NextEvent.Ev e, String[] p, long now, ZoneId zone) {
        ZonedDateTime b = Instant.ofEpochMilli(e.begin).atZone(zone);
        if (p[0].equals("by")) return b.plusMinutes(Integer.parseInt(p[4]));
        if (!p[4].isEmpty()) b = b.with(LocalDate.parse(p[4]));
        if (p[5].isEmpty()) return b;
        if (!p[5].endsWith("?")) return b.with(LocalTime.parse(p[5]));
        String[] hm = p[5].replace("?", "").split(":");
        int h = Integer.parseInt(hm[0]); // "to 5" is 5 in the afternoon, "to 9" the morning, or the evening for something in the evening
        ZonedDateTime to = b.with(LocalTime.of(h <= 6 || h == 12 || b.getHour() >= 17 ? h % 12 + 12 : h, Integer.parseInt(hm[1])));
        return h > 6 && h < 12 && to.getHour() < 12 && to.toInstant().toEpochMilli() < now ? to.plusHours(12) : to;
    }

    static void run(WakeWordService s, String heard, String payload, Runnable done) {
        String[] p = payload.split("\\|", -1);
        s.remember(heard, "calendar event " + payload);
        if (!Extras.has(s, Manifest.permission.READ_CALENDAR)) { s.say("Boss, please allow calendar under Basics to get started in Jarvis setup first.", done); return; }
        ZoneId zone = ZoneId.systemDefault();
        long now = System.currentTimeMillis();
        LocalDate today = LocalDate.now(zone);
        NextEvent.Ev e = pick(NextEvent.read(s, now - 86_400_000L, now + NextEvent.LOOK_AHEAD_MS), p[1], p[2], p[3], now, zone);
        String when = p[2].isEmpty() ? " in the next 60 days" : " " + CalendarDays.label(LocalDate.parse(p[2]), "", today);
        if (e == null || e.id < 0) {
            s.say("Boss, I don't see " + (p[1].isEmpty() ? "an event" : p[1].matches("[aeiou].*") ? "an " + p[1] : "a " + p[1]) + (p[3].isEmpty() ? "" : " at " + clock(LocalTime.parse(p[3]))) + " on your calendar" + when + ".", done);
            return;
        }
        ZonedDateTime b = Instant.ofEpochMilli(NextEvent.start(e, zone)).atZone(zone);
        String title = e.title.isEmpty() ? "the event" : e.title, day = CalendarDays.label(b.toLocalDate(), "", today), was = e.allDay ? day : "at " + clock(b.toLocalTime()) + " " + day;
        boolean off = p[0].equals("off"), open = !off && p[4].isEmpty() && p[5].isEmpty();
        Intent page = new Intent(off ? Intent.ACTION_VIEW : Intent.ACTION_EDIT).setData(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        long begin = e.begin, end = e.end > e.begin ? e.end : e.begin + 3_600_000L;
        String words;
        if (off) words = "Here's " + title + " " + was + ", Boss. Tap delete there, and it's cancelled.";
        else if (open || e.allDay) words = "Here's " + title + " " + was + ", Boss. Pick the new time there, then tap save.";
        else {
            ZonedDateTime to = moved(e, p, now, zone);
            long shift = to.toInstant().toEpochMilli() - begin;
            begin += shift; end += shift;
            words = "Here's " + title + ", Boss. Check that it says " + clock(to.toLocalTime()) + " " + CalendarDays.label(to.toLocalDate(), "", today) + ", then tap save.";
        }
        page.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end);
        s.say(words, () -> { AppOpener.open(s, page); done.run(); });
    }

    private static String clock(LocalTime t) { return DailyBriefing.spokenTime(t.getHour(), t.getMinute()); }
}
