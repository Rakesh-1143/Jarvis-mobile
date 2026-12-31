package com.growthos.jarvis;

import android.Manifest;
import android.content.Context;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The calendar on any day: "what's on my calendar on Friday", "any meetings this week", "am I free tomorrow at 5", "is hafte
 * ki meetings batao", "ee varam calendar lo emundi". Only today and tomorrow were known before, and "am I free tomorrow at
 * 5" read out the whole day. The reminders of those days are said too. An event that lasts all day is stored as midnight to
 * midnight in London, so in India it used to be read out on the next day as well: days are counted on the phone's clock.
 * The words, the days and the answer are plain Java (CalendarDaysTest).
 */
final class CalendarDays {
    private CalendarDays() { }

    private static final int MOST = 6;
    private static final Pattern WEEK = Pattern.compile("\\b(?:(?<next>next|agle|agla|va(?:c+h+)+e|raaboye|rabo?ye)|(?<now>this|is|ee|ii|the))\\s+(?<unit>week\\s?end|week|ha(?:f|ph)te|ha(?:f|ph)ta|vaa?ram|vaaraniki|month|mah(?:i|ee)n[ea]|nela)(?:'s|\\s+(?:lo|mein|me|ke|ki|ka|ko|ku))?\\b"),
            TODAY = Pattern.compile("\\b(?:today|tonight|aaj|ee\\s?roju|ivv?ala|ivv?aala)(?:'s|\\s+(?:ka|ki|ke|ko|ku|lo))?\\b"), TOMORROW = Pattern.compile("\\b(?<!day after )(?:tomorrow|tmrw|kal|repu|repati)(?:'s|\\s+(?:ka|ki|ke|ko|ku|lo))?\\b"),
            PART = Pattern.compile("\\b(?:in\\s+the\\s+)?(?:(?<am>morning|subah|savere|udayam|poddunna|poddunne)|(?<pm>afternoon|evening|night|dopahar|shaam|sham|raat|madh?yah?nam|saa?yantram|ratri|raatri))(?:\\s+(?:ko|ki|ku|mein|me|lo))?\\b"),
            HOUR = Pattern.compile("\\b(?:at|by|around|after|from)\\s+(\\d{1,2})(?:[: .](\\d{2}))?\\s*(am|pm|a\\.?m\\.?|p\\.?m\\.?|o ?clock|o'clock)?(?!\\S)|\\b(\\d{1,2})(?:[: .](\\d{2}))?\\s*(am|pm|baje|bajey|gantalaku|gantalaki|gantala ki|ki|ku)(?!\\S)");

    private static final String THINGS = "(?:calendar|schedule|agenda|diary|plans?|programs?|programmes?|events?|meetings?|appointments?|classes|class|interviews?)", MY = "(?:(?:my|the|any|meri|mera|mere|naa?|naaku|naku|mujhe|muje|koi)\\s+)?";
    private static final String LO = "(?:\\s+(?:lo|mein|me|pe|par|ka|ki|ke|ko|loo))?", ASKS = "(?:kya|kuch|koi|kaunsi|kaunse|kitni|kitne|kaisa|em|emi|emiti|enti|entha|enni|emaina|emanna|ela|eppudu)", IS = "(?:emundi|emunnayi|emunnai|hai|hain|hota hai|hoga|hogi|undi|unnayi|unnay|unnaya|unda|undaa|unnadi|batao|bata do|bataiye|dikhao|sunao|cheppu|cheppandi|chupinchu|chudu|chaduvu|padho)";
    /** The question with its day taken out; "@" stands where the day was. */
    private static final Pattern[] ASK = {
            Pattern.compile("^(?:(?:what|how)(?:'s|s| is| are| does| do)?|show|read|read out|tell me|check|give me|open)?\\s*(?:me\\s+)?(?:there\\s+)?(?:on\\s+|about\\s+|in\\s+)?" + MY + THINGS + "(?:\\s+look(?:ing)?(?:\\s+like)?)?(?:\\s+(?:for|on|of|scheduled|planned|do i have|have i got|coming up|are there|happening))*\\s*@$"),
            Pattern.compile("^(?:(?:what(?:'s|s| is| are)?|show|read|tell me|check|give me)\\s+(?:me\\s+)?(?:on\\s+|about\\s+)?)?" + MY + "@\\s*" + THINGS + "$"),
            Pattern.compile("^(?:do i have|have i got|is there|are there|any|got|have i)\\s+(?:any\\s+|anything\\s+|something\\s+|some\\s+|a\\s+|an\\s+)?(?:" + THINGS + "\\s*)?(?:(?:scheduled|planned|coming up|on my calendar|in my calendar|going on|happening|for|on)\\s+)*@$"),
            Pattern.compile("^what\\s+(?:do i have|have i got|do i have to do|all do i have|am i doing|is planned|is scheduled|" + THINGS + "\\s+(?:do i have|are there|have i got))\\s*(?:(?:planned|scheduled|going on|coming up|for|on)\\s+)*@$"),
            Pattern.compile("^(?:am i|will i be|are we)\\s+(?:free|busy|available|occupied)\\s*(?:for|on)?\\s*@$|^(?:am i|will i be)\\s*@\\s*(?:free|busy|available)$"),
            Pattern.compile("^" + MY + "@\\s*" + MY + "(?:" + ASKS + "\\s+){0,2}" + THINGS + LO + "(?:\\s+(?:" + ASKS + "|" + IS + "|" + THINGS + "))*$"),
            Pattern.compile("^" + MY + THINGS + LO + "\\s+@\\s*(?:(?:" + ASKS + "|" + IS + "|" + THINGS + ")\\s*)*$"),
            Pattern.compile("^(?:kya\\s+)?(?:(?:main|mai|mein|me|nenu)\\s+)?@\\s*(?:(?:main|mai|mein|me|nenu)\\s+)?(?:free|busy|khaali|khali|kaali)\\s*(?:hoon|hun|hu|rahunga|rahungi|na|naa|naanaa|ga unnana|gaa unnaanaa|unnana|unnaanaa|ne na)?(?:\\s+kya)?$"),
    };
    private static final Pattern FREE = Pattern.compile("\\b(?:free|busy|available|occupied|khaali|khali|kaali)\\b");

    /**
     * CALENDAR "days" with "2027-01-01|7|week|17:00" (first day, how many, which kind, and the hour asked about), "today" or
     * "tomorrow" for a plain day, or null. t: plain small Latin letters.
     */
    static VoiceCommand parse(String t, LocalDate today) {
        if (t.length() > 90 || !NEEDED.matcher(t).find()) return null;
        When w = when(t, today);
        if (w == null) return null;
        LocalDate from = w.from;
        if (from == null) { if (w.at.isEmpty() || !FREE.matcher(t).find() && !t.matches("^(?:do i have|have i got|is there|are there|any|what)\\b.*")) return null; from = today; } // "am I free at 5"
        String rest = w.rest.contains("@") ? w.rest : w.rest + " @";
        boolean asked = false;
        for (Pattern p : ASK) if (p.matcher(rest).matches()) { asked = true; break; }
        if (!asked) return null;
        if (w.kind.isEmpty() && w.at.isEmpty() && !from.isAfter(today.plusDays(1))) return new VoiceCommand(VoiceCommand.Type.CALENDAR, from.equals(today) ? "today" : "tomorrow");
        return new VoiceCommand(VoiceCommand.Type.CALENDAR, "days", from + "|" + w.days + "|" + w.kind + "|" + w.at);
    }

    /** The day (null when none is said), how many days, "next week" for a longer time, "17:00" or "", and the other words with "@" where the day was. */
    static final class When {
        final LocalDate from; final int days; final String kind, at, rest;
        When(LocalDate from, int days, String kind, String at, String rest) { this.from = from; this.days = days; this.kind = kind; this.at = at; this.rest = rest; }
    }

    /** When something is, in "the dentist on friday at 5". Null for an hour that is none. */
    static When when(String t, LocalDate today) {
        String kind = "";
        LocalDate from = null;
        int days = 1, start = -1, end = -1;
        Matcher m = WEEK.matcher(t);
        if (m.find()) {
            boolean next = m.group("next") != null, month = m.group("unit").matches("mon.*|mah.*|nela"), weekend = m.group("unit").endsWith("end");
            LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(next ? 1 : 0);
            from = month ? (next ? today.withDayOfMonth(1).plusMonths(1) : today) : weekend ? monday.plusDays(5) : monday;
            LocalDate last = month ? from.withDayOfMonth(from.lengthOfMonth()) : monday.plusDays(6);
            if (from.isBefore(today)) from = today;
            days = (int) ChronoUnit.DAYS.between(from, last) + 1;
            kind = (next ? "next " : "this ") + (month ? "month" : weekend ? "weekend" : "week");
            start = m.start(); end = m.end();
        } else if ((m = TOMORROW.matcher(t)).find()) { from = today.plusDays(1); start = m.start(); end = m.end(); }
        else if ((m = TODAY.matcher(t)).find()) { from = today; start = m.start(); end = m.end(); }
        else {
            LaterDay.Day d = LaterDay.find(t, today, 0);
            if (d != null && d.date != null) { from = d.date; start = d.start; end = d.end; if (t.startsWith("'s", end)) end += 2; }
        }
        String rest = start < 0 ? t : t.substring(0, start).trim() + " @ " + t.substring(end).trim();
        String part = "";
        if ((m = PART.matcher(rest)).find()) { part = m.group("am") != null ? "am" : m.group().matches(".*\\b(?:night|raat|ratri|raatri)\\b.*") ? "night" : "pm"; rest = rest.substring(0, m.start()) + " " + rest.substring(m.end()); }
        String at = "";
        if (days == 1 && (m = HOUR.matcher(rest)).find()) {
            int g = m.group(1) != null ? 1 : 4, h = Integer.parseInt(m.group(g)), mi = m.group(g + 1) == null ? 0 : Integer.parseInt(m.group(g + 1));
            if (h > 23 || mi > 59) return null;
            String half = m.group(g + 2) == null ? "" : m.group(g + 2).replaceAll("[^apm]", "");
            if (h <= 12) h = half.equals("pm") || part.equals("pm") || part.equals("night") && h > 4 && h < 12 || !half.equals("am") && part.isEmpty() && (h < 7 || h == 12) ? h % 12 + 12 : half.equals("am") || part.equals("am") || h < 12 ? h % 12 : 0;
            at = String.format(Locale.ROOT, "%02d:%02d", h, mi);
            rest = rest.substring(0, m.start()) + " " + rest.substring(m.end());
        }
        return new When(from, days, kind, at, VoicePatterns.oneSpace(rest).trim());
    }
    /** One of these is in every such question. */
    private static final Pattern NEEDED = Pattern.compile(THINGS + "|\\bfree\\b|\\bbusy\\b|khaa?li|kaali|available|\\bdo i have\\b|have i got|am i doing|is planned|is scheduled");

    // ---------- the answer ----------

    /** target "today", "tomorrow" or "days" with parse's message. */
    static String say(Context c, String target, String message) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        String[] p = "days".equals(target) ? message.split("\\|", -1) : new String[]{today.plusDays("tomorrow".equals(target) ? 1 : 0).toString(), "1", "", ""};
        LocalDate from = LocalDate.parse(p[0]);
        int days = Integer.parseInt(p[1]);
        List<String> reminders = reminders(AutomationStore.reminders(c), from, days, TimeZone.getDefault(), System.currentTimeMillis());
        if (!Extras.has(c, Manifest.permission.READ_CALENDAR)) return "Boss, please allow calendar under Basics to get started in Jarvis setup first." + remind(reminders);
        List<NextEvent.Ev> evs = on(NextEvent.read(c, from.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(), from.plusDays(days + 1L).atStartOfDay(zone).toInstant().toEpochMilli()), from, days, zone);
        if (!p[3].isEmpty()) return at(evs, from, LocalTime.parse(p[3]), today, zone);
        return words(evs, from, days, label(from, p[2], today), today, zone) + remind(reminders);
    }

    /** The events of these days, on the phone's clock, in order. Pure. */
    static List<NextEvent.Ev> on(List<NextEvent.Ev> all, LocalDate from, int days, ZoneId zone) {
        List<NextEvent.Ev> out = new ArrayList<>();
        for (NextEvent.Ev e : all) if (!first(e, zone).isAfter(from.plusDays(days - 1L)) && !last(e, zone).isBefore(from)) out.add(e);
        out.sort((a, b) -> { int d = later(first(a, zone), from).compareTo(later(first(b, zone), from)); return d != 0 ? d : a.allDay != b.allDay ? (a.allDay ? -1 : 1) : Long.compare(a.begin, b.begin); });
        return out;
    }

    private static LocalDate later(LocalDate a, LocalDate b) { return a.isBefore(b) ? b : a; }
    private static LocalDate first(NextEvent.Ev e, ZoneId zone) { return Instant.ofEpochMilli(NextEvent.start(e, zone)).atZone(zone).toLocalDate(); }
    private static LocalDate last(NextEvent.Ev e, ZoneId zone) {
        long end = e.allDay ? NextEvent.allDayEnd(e, zone) : e.end > e.begin ? e.end : e.begin + 1;
        return Instant.ofEpochMilli(end - 1).atZone(zone).toLocalDate();
    }

    /** "today", "on Friday", "on Friday, 15 January", "this week". Pure. */
    static String label(LocalDate from, String kind, LocalDate today) {
        if (!kind.isEmpty()) return kind;
        long d = ChronoUnit.DAYS.between(today, from);
        return d == 0 ? "today" : d == 1 ? "tomorrow" : d < 7 ? "on " + weekday(from) : "on " + LaterDay.name(from, today);
    }
    private static String weekday(LocalDate d) { return d.getDayOfWeek().getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH); }

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    private static String title(NextEvent.Ev e) { return e.title.isEmpty() ? "an event" : e.title; }
    static String event(NextEvent.Ev e, ZoneId zone) { return title(e) + (e.allDay ? " all day" : " at " + CLOCK.format(Instant.ofEpochMilli(e.begin).atZone(zone))); }

    /** "Boss, you have 3 events this week. Today: Standup at 10:00 AM. Friday: Dentist at 4:00 PM." Pure. */
    static String words(List<NextEvent.Ev> evs, LocalDate from, int days, String label, LocalDate today, ZoneId zone) {
        if (evs.isEmpty()) return "Boss, your calendar is free " + label + ".";
        StringBuilder b = new StringBuilder("Boss, you have ").append(evs.size()).append(evs.size() == 1 ? " event " : " events ").append(label).append(". ");
        LocalDate day = null;
        for (int i = 0; i < Math.min(MOST, evs.size()); i++) {
            LocalDate d = later(first(evs.get(i), zone), from);
            if (days > 1 && !d.equals(day)) {
                long n = ChronoUnit.DAYS.between(today, d);
                b.append(n == 0 ? "Today" : n == 1 ? "Tomorrow" : n < 7 ? weekday(d) : LaterDay.name(d, today)).append(": ");
                day = d;
            }
            b.append(event(evs.get(i), zone)).append(". ");
        }
        if (evs.size() > MOST) b.append("And ").append(evs.size() - MOST).append(" more.");
        return b.toString().trim();
    }

    /** "Am I free tomorrow at 5": yes, or what is in the way. Pure. */
    static String at(List<NextEvent.Ev> evs, LocalDate day, LocalTime time, LocalDate today, ZoneId zone) {
        long from = day.atTime(time).atZone(zone).toInstant().toEpochMilli(), to = from + 3600_000L;
        String when = label(day, "", today) + " at " + CLOCK.format(time);
        StringBuilder busy = new StringBuilder(), whole = new StringBuilder();
        for (NextEvent.Ev e : evs) {
            if (e.allDay) { whole.append(whole.length() == 0 ? "" : " and ").append(title(e)); continue; }
            long end = e.end > e.begin ? e.end : e.begin + 1800_000L;
            if (e.begin < to && end > from) busy.append(busy.length() == 0 ? "" : ", and ").append(title(e)).append(" from ").append(CLOCK.format(Instant.ofEpochMilli(e.begin).atZone(zone))).append(" to ").append(CLOCK.format(Instant.ofEpochMilli(end).atZone(zone)));
        }
        if (busy.length() > 0) return "No Boss, " + label(day, "", today) + " you have " + busy + ".";
        return "Yes Boss, nothing on your calendar " + when + "." + (whole.length() == 0 ? "" : " But " + whole + (whole.indexOf(" and ") > 0 ? " are" : " is") + " there all day.");
    }

    /** What the reminders of these days are about, with their times: "gym at 6:00 AM". Pure. */
    static List<String> reminders(JSONArray all, LocalDate from, int days, TimeZone tz, long now) {
        ZoneId zone = tz.toZoneId();
        long start = Math.max(now, from.atStartOfDay(zone).toInstant().toEpochMilli()), end = from.plusDays(days).atStartOfDay(zone).toInstant().toEpochMilli();
        List<Object[]> hits = new ArrayList<>();
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o == null || o.optString("text").trim().isEmpty()) continue;
            long at = o.optLong("at");
            if (at < start && Reminders.repeating(o)) at = ClockTimes.nextFor(o, start - 1, tz);
            if (at < start || at >= end) continue;
            java.time.ZonedDateTime z = Instant.ofEpochMilli(at).atZone(zone);
            hits.add(new Object[]{at, o.optString("text").trim() + (days > 1 ? " " + (z.toLocalDate().equals(Instant.ofEpochMilli(now).atZone(zone).toLocalDate()) ? "today" : weekday(z.toLocalDate())) : "") + " at " + CLOCK.format(z)});
        }
        hits.sort((a, b) -> Long.compare((Long) a[0], (Long) b[0]));
        List<String> out = new ArrayList<>();
        for (Object[] h : hits) out.add((String) h[1]);
        return out;
    }

    private static String remind(List<String> r) {
        if (r.isEmpty()) return "";
        int n = Math.min(4, r.size());
        String more = r.size() > n ? ", and " + (r.size() - n) + " more" : "", first = String.join(", ", r.subList(0, more.isEmpty() ? n - 1 : n));
        return " " + (r.size() == 1 ? "Reminder: " : "Reminders: ") + (first.isEmpty() ? "" : first + (more.isEmpty() ? " and " : "")) + (more.isEmpty() ? r.get(n - 1) : more) + ".";
    }
}
