package com.growthos.jarvis;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * "Set an alarm for 6 for the next 3 days". Android's AlarmClock intents can't give an alarm a date or an end: an alarm rings
 * once at the next 6:00, or every week on the days it is given (EXTRA_DAYS). Three alarms for 6:00 would all be the same one.
 * So for up to 6 days the one real way is an alarm that repeats on exactly those days of the week, and the question says
 * that it comes back the next week until it is switched off. "Remind me" picks the reminder that was offered before.
 * Plain Java (AlarmSpanTest).
 */
final class AlarmSpan {
    private AlarmSpan() { }

    private static final Pattern REMIND = Pattern.compile("(?i).*\\b(?:remind(?:er)?|yaad|gurthu)\\b.*");

    /**
     * The question for an alarm on the days from first to last (first null: from its first ring), or null for one day or a week
     * and more. remind: the sentence for the reminder instead.
     */
    static AskUnclear.Ask few(int hour, int minute, LocalDate first, LocalDate last, LocalDateTime now, String remind) {
        List<DayOfWeek> days = days(hour, minute, first, last, now);
        if (days == null) return null;
        final String at = DailyBriefing.spokenTime(hour, minute), said = said(hour, minute), end = name(days.get(days.size() - 1));
        List<String> names = new ArrayList<>(), lower = new ArrayList<>();
        for (DayOfWeek d : days) { names.add(name(d)); lower.add(name(d).toLowerCase(Locale.ROOT)); }
        final String set = "set an alarm for " + said + " every " + Lists.join(lower);
        return new AskUnclear.Ask("Boss, the Clock app can't stop an alarm after a few days. Shall I set a " + at + " alarm that repeats every " + Lists.join(names)
                + "? It comes back the next week, so switch it off in the Clock app after " + end + ". Or say remind me, and I'll remind you those days instead.") {
            @Override String complete(String answer) {
                if (answer == null) return null;
                if (REMIND.matcher(answer).matches()) return remind;
                return VoiceCommand.isYes(answer) ? set : null;
            }
        };
    }

    private static final Pattern COUNT = Pattern.compile("\\b" + LaterDay.COUNT + " (?:days?|din|dino|rojulu|rojula)\\b");

    /**
     * The last day for "the next 3 days", "for 5 days", "3 din tak": as many rings as days said, from the first ring (or the day
     * said to start, "kal se"), whether today's time has gone or not. Else the last day read before (until sunday).
     */
    static LocalDate last(String said, LocalDate first, LocalDate last, int hour, int minute, LocalDateTime now) {
        Matcher m = COUNT.matcher(said == null ? "" : said);
        int n = m.find() ? LaterDay.count(m.group(1)) : 0;
        if (n < 1) return last;
        LocalDate ring = AlarmThere.rings(String.format(Locale.ROOT, "%02d:%02d", hour, minute), null, now).toLocalDate();
        return (first != null && first.isAfter(ring) ? first : ring).plusDays(n - 1);
    }

    /** The days of the week an alarm at this time rings from first (or its first ring) to last, in order; null for one day or 7 and more. */
    static List<DayOfWeek> days(int hour, int minute, LocalDate first, LocalDate last, LocalDateTime now) {
        if (last == null) return null;
        LocalDate ring = AlarmThere.rings(String.format(Locale.ROOT, "%02d:%02d", hour, minute), null, now).toLocalDate();
        LocalDate from = first == null || first.isBefore(ring) ? ring : first;
        long count = ChronoUnit.DAYS.between(from, last) + 1;
        if (count < 2 || count > 6) return null;
        List<DayOfWeek> out = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(last); d = d.plusDays(1)) out.add(d.getDayOfWeek());
        return out;
    }

    /** "6:00 am", "7:30 pm": as the alarm command reads it. */
    private static String said(int hour, int minute) { return (hour % 12 == 0 ? 12 : hour % 12) + String.format(Locale.ROOT, ":%02d", minute) + (hour < 12 ? " am" : " pm"); }

    private static String name(DayOfWeek d) { String n = d.name(); return n.charAt(0) + n.substring(1).toLowerCase(Locale.ROOT); }
}
