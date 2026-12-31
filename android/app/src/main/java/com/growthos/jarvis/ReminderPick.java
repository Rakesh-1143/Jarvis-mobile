package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Which reminders "cancel the medicine reminder" deletes. "Remind me to take medicine at 8 am and 8 pm" makes two with the
 * same words, so all with the words of the first that fits go; with a time or a part of the day in it ("the 8 pm medicine
 * reminder", "the morning medicine reminder") only the one at that time. Plain Java but for the JSON (ReminderPickTest).
 */
final class ReminderPick {
    private ReminderPick() { }

    private static final Pattern TIME = Pattern.compile("(?:^|\\s)(?:at\\s+)?(\\d{1,2})(?:[: ](\\d{2}))?(?!\\d)\\s*(am|pm|o'?clock)?(?=\\s|$)"), PART = Pattern.compile("(?:^|\\s)(?:in\\s+the\\s+|at\\s+)?(morning|afternoon|evening|night)(?:'s)?(?=\\s|$)");
    private static final Pattern MANY = Pattern.compile("^(?:delete|cancel|remove|stop|clear|erase)\\s+(?:both|all)\\s+(?:of\\s+)?(?:(?:the|my)\\s+)?(?!my\\b|the\\b|of\\b)(?:reminders?\\s+(?:about|for|to)\\s+(.+)|(.+?)\\s+reminders?)$");

    /** The message of a REMINDER_DELETE that means every reminder with these words ("cancel all call reminders"), not one of them. */
    static final String EACH = "each";

    /** "cancel all medicine reminders", "delete both reminders about medicine": as "cancel the medicine reminder"; or null. */
    static String said(String t) {
        String day = ReminderDay.all(t); // "cancel today's reminders"
        if (day != null) return "cancel the " + day + " reminder";
        Matcher m = MANY.matcher(t);
        String about = !m.matches() ? "" : m.group(1) != null ? m.group(1) : m.group(2);
        return about.isEmpty() || Pattern.matches("\\d+|two|three|four|five|other|old|past|upcoming|(?:today|tomorrow|yesterday)(?:'?s)?", about) ? null : "cancel the " + about + " reminder"; // "delete all 3 reminders" names none
    }

    /** The reminders to delete, none when nothing fits. which as in {@link Reminders#toDelete}. */
    static List<JSONObject> of(JSONArray all, String words, String which, long now) {
        List<JSONObject> out = new ArrayList<>();
        if (EACH.equals(which)) return fit(all, words);
        Matcher time = TIME.matcher(words), part = PART.matcher(words);
        boolean clock = time.find(), day = !clock && part.find();
        String rest = clock ? time.replaceFirst(" ").trim() : day ? part.replaceFirst(" ").trim() : words;
        if ((clock || day) && !rest.isEmpty()) {
            for (JSONObject o : same(all, Reminders.toDelete(all, rest, which, now))) if (clock ? at(o, time) : in(o, part.group(1))) out.add(o);
            if (!out.isEmpty()) return out;
        }
        JSONObject hit = Reminders.toDelete(all, words, which, now);
        if (hit == null) return out;
        if (which != null && !which.isEmpty()) out.add(hit); else out.addAll(same(all, hit));
        return out;
    }

    /** The reminders with every word of the request. */
    static List<JSONObject> fit(JSONArray all, String words) {
        List<JSONObject> out = new ArrayList<>();
        for (int i = 0; all != null && i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o != null && AutomationStore.isReminder(o) && Reminders.matches(o.optString("text"), words)) out.add(o);
        }
        return out;
    }

    /**
     * "delete my call reminder" with "call Ravi" and "call Priya" set: both fit, so Jarvis asks which one instead of deleting the first.
     * Empty when it is clear: one fits, they all have the same words, or one has exactly the words that were said.
     */
    static List<JSONObject> unclear(JSONArray all, String words, List<JSONObject> hits) {
        List<JSONObject> fit = fit(all, words), none = new ArrayList<>();
        if (hits.isEmpty() || fit.size() == hits.size()) return none;
        String asked = plain(words);
        for (JSONObject o : hits) if (plain(o.optString("text")).equals(asked)) return none;
        for (JSONObject o : fit) if (plain(o.optString("text")).equals(asked)) return new ArrayList<>(same(all, o));
        return fit;
    }

    private static String plain(String s) { return s.toLowerCase(java.util.Locale.ROOT).replaceAll("\\b(?:the|my|a|an|to|about)\\b", " ").replaceAll("\\s+", " ").trim(); }

    /** All reminders with the same words. */
    private static List<JSONObject> same(JSONArray all, JSONObject hit) {
        List<JSONObject> out = new ArrayList<>();
        for (int i = 0; hit != null && i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o != null && AutomationStore.isReminder(o) && o.optString("text").trim().equalsIgnoreCase(hit.optString("text").trim())) out.add(o);
        }
        return out;
    }

    private static int minute(JSONObject o) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(o.optLong(ClockTimes.INSTEAD, o.optLong("at")));
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    static boolean at(JSONObject o, Matcher said) {
        int h = Integer.parseInt(said.group(1)), m = said.group(2) == null ? 0 : Integer.parseInt(said.group(2)), is = minute(o);
        String half = said.group(3) == null ? "" : said.group(3);
        if (half.equals("am") || half.equals("pm")) return is == (h % 12 + (half.equals("pm") ? 12 : 0)) * 60 + m;
        return is % 720 == h % 12 * 60 + m;
    }

    static boolean in(JSONObject o, String part) {
        int h = minute(o) / 60;
        return part.equals("morning") ? h >= 4 && h < 12 : part.equals("afternoon") ? h >= 12 && h < 17 : part.equals("evening") ? h >= 16 && h < 21 : h >= 18 || h < 4;
    }

    /** "Deleted the reminder to take medicine, Boss.", "Deleted both reminders to take medicine, Boss." */
    static String words(List<JSONObject> gone) {
        int n = gone.size();
        java.util.Set<String> texts = new java.util.LinkedHashSet<>();
        for (JSONObject o : gone) texts.add(o.optString("text").trim());
        if (texts.size() > 1) { // "Deleted 2 reminders, Boss: call Ravi and call Priya."
            StringBuilder b = new StringBuilder("Deleted ").append(n).append(" reminders, Boss: ");
            int i = 0;
            for (String t : texts) { b.append(i == 0 ? "" : i == texts.size() - 1 ? " and " : ", ").append(t); i++; }
            return b.append(".").toString();
        }
        return "Deleted " + (n == 1 ? "the reminder " : n == 2 ? "both reminders " : "the " + n + " reminders ") + Reminders.about(gone.get(0).optString("text")) + ", Boss.";
    }
}
