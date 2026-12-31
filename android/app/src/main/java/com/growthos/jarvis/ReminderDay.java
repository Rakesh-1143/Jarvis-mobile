package com.growthos.jarvis;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * "Delete today's reminder", "aaj ka reminder hatao", "cancel tomorrow's reminders", "delete my friday call reminder": the ones
 * that ring on that day (it looked for a reminder with the word "today" in it). One that rings once is deleted. A repeating one
 * only stays quiet that day, unless it is the weekly one of the day that was named. Plain Java apart from {@link #delete}.
 */
final class ReminderDay {
    private ReminderDay() { }

    private static final String TODAY = "today|tonight|aaj|ivvala|ivala|ee ?roju", TOMORROW = "tomorrow|kal|repu|repati";
    private static final Pattern DAY = Pattern.compile("(?:^|\\s)(" + TODAY + "|" + TOMORROW + "|" + MoreRepeats.ANY_DAY + ")(?:'?s)?(?:\\s+(?:ka|ke|ki|roju))?(?=\\s|$)"), MINE = Pattern.compile("\\b(?:mera|meri|mere|naa?|my|the|reminders?|for|on|about|to|ka|ki|ke)\\b");
    private static final String GONE = "(?:delete|cancel|remove|clear|erase)", EACH = "(?:(?:both|all)\\s+(?:of\\s+)?)?(?:(?:the|my)\\s+)?", EN = "(today|tomorrow|tonight|" + MoreRepeats.ANY_DAY + ")(?:'?s)?";
    /** Every reminder of a day: "cancel today's reminders", "delete all my reminders for tomorrow", "kal ke reminders hatao". */
    private static final Pattern ALL_OF = Pattern.compile("^" + GONE + "\\s+" + EACH + EN + "\\s+reminders$|^" + GONE + "\\s+" + EACH + "reminders\\s+(?:for|on|of)\\s+" + EN + "$"
            + "|^(?:mere\\s+|naa?\\s+)?(" + TODAY + "|" + TOMORROW + "|" + MoreRepeats.ANY_DAY + ")\\s+(?:ka\\s+|ke\\s+|ki\\s+)?(?:saare\\s+|sab\\s+|sabhi\\s+|anni\\s+)?reminders\\s+(?:hatao|hata do|mita do|nikal do|(?:delete|cancel|band|remove|clear)\\s+(?:karo|kar do|chey|cheyi|cheyyi)|teesey|teeseyi|teeseyyi|theesey|theeseyi)$");

    /** "today" for "cancel today's reminders", or null. */
    static String all(String t) {
        Matcher m = ALL_OF.matcher(t);
        return !m.matches() ? null : english(m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3));
    }

    private static String english(String day) {
        return Pattern.matches(TODAY, day) ? "today" : Pattern.matches(TOMORROW, day) ? "tomorrow" : MoreRepeats.day(day).name().toLowerCase(java.util.Locale.ROOT);
    }

    /** {"today", "tomorrow" or "friday", the other words} of "today's call", "kal ka"; null when no day is named. */
    static String[] of(String words) {
        Matcher m = DAY.matcher(words == null ? "" : words.toLowerCase(java.util.Locale.ROOT).trim());
        return m.find() ? new String[]{english(m.group(1)), VoicePatterns.oneSpace(MINE.matcher(m.replaceFirst(" ")).replaceAll(" ")).trim()} : null;
    }

    /** The reminders whose next ring is on that day, with the other words in them. */
    static List<JSONObject> on(JSONArray all, String[] day, long now) {
        TimeZone tz = TimeZone.getDefault();
        LocalDate today = ReminderSkip.date(now, tz);
        List<JSONObject> out = new ArrayList<>();
        for (int i = 0; all != null && i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o == null || !AutomationStore.isReminder(o) || !day[1].isEmpty() && !Reminders.matches(o.optString("text"), day[1])) continue;
            long at = o.optLong(ClockTimes.INSTEAD, o.optLong("at"));
            LocalDate rings = ReminderSkip.date(at, tz);
            if (at > now && (day[0].equals("today") ? rings.equals(today) : day[0].equals("tomorrow") ? rings.equals(today.plusDays(1)) : rings.getDayOfWeek() == MoreRepeats.day(day[0]) && rings.isBefore(today.plusDays(7)))) out.add(o);
        }
        return out;
    }

    /** A repeating one stays, and is only quiet that day; the weekly one of the day that was named goes. */
    static boolean stays(JSONObject o, String day) { return Reminders.repeating(o) && !(MoreRepeats.day(day) != null && o.optString("repeat").equals("weekly")); }

    /** Deletes them (or asks which one). False when no day is named, or a reminder has these very words: then it is found by its words. */
    static boolean delete(WakeWordService s, String heard, VoiceCommand c) {
        String[] day = c.message.isEmpty() || ReminderPick.EACH.equals(c.message) ? of(c.target) : null;
        JSONArray all = day == null ? null : AutomationStore.all(s);
        if (day == null || !ReminderPick.fit(all, c.target).isEmpty()) return false;
        long now = System.currentTimeMillis();
        List<JSONObject> hits = on(all, day, now);
        if (hits.isEmpty() && !day[1].isEmpty()) return false;
        String when = MoreRepeats.day(day[0]) == null ? day[0] : "on " + Character.toUpperCase(day[0].charAt(0)) + day[0].substring(1);
        if (hits.isEmpty()) { s.remember(heard, "no reminder " + when); s.say("Boss, you have no reminder " + when + ".", s::endInteraction); return true; }
        if (hits.size() > 1 && c.message.isEmpty()) ReminderWhich.ask(s, heard, hits, true, s::endInteraction, some -> s.say(gone(s, heard, some, day[0]), s::endInteraction));
        else s.say(gone(s, heard, hits, day[0]), s::endInteraction);
        return true;
    }

    private static String gone(WakeWordService s, String heard, List<JSONObject> some, String day) {
        List<JSONObject> once = new ArrayList<>(), often = new ArrayList<>();
        for (JSONObject o : some) (stays(o, day) ? often : once).add(o);
        for (JSONObject o : once) AutomationStore.remove(s, o.optString("id"));
        s.remember(heard, once.size() + " reminders deleted, " + often.size() + " quiet " + day);
        String skipped = often.isEmpty() ? "" : ReminderSkip.change(s, often, false, false, day);
        return once.isEmpty() ? skipped : ReminderPick.words(once) + (skipped.isEmpty() ? "" : " " + skipped.replaceFirst("^Okay Boss, (.)", "And $1"));
    }
}
