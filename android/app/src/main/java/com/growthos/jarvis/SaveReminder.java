package com.growthos.jarvis;

import android.content.Context;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Saves a reminder, and says so. The same reminder said twice was saved twice and rang twice at the same time: now it stays
 * one, with the last day and the extra rings that were said last. {@link #same} is plain Java (unit-tested).
 */
final class SaveReminder {
    private SaveReminder() { }

    static final String LATE = " It may be a few minutes late until you allow alarms and reminders under Always on in Jarvis setup.";

    /** Saves it (over the same one, when that is there) and gives the answer. words: "I'll remind you to call Ravi at 5 PM." */
    static String save(Context c, JSONObject r, String words) throws JSONException {
        JSONObject old = same(AutomationStore.all(c), r, TimeZone.getDefault());
        boolean there = old != null && !old.has(ReminderSkip.SKIP) && !old.has(ClockTimes.INSTEAD) && old.optString(RepeatSpan.LAST).equals(r.optString(RepeatSpan.LAST)) && old.optLong(RepeatSpan.END) == r.optLong(RepeatSpan.END) && old.optInt(Nag.LEFT) == r.optInt(Nag.LEFT);
        if (old != null) r.put("id", old.optString("id"));
        boolean exact = there ? AutomationStore.canExact(c) : AutomationStore.put(c, r);
        return (there ? "Boss, that one is already set. " : "Okay Boss, ") + words + (exact ? "" : LATE);
    }

    /** The saved reminder with the same words that rings at the same times, or null. */
    static JSONObject same(JSONArray all, JSONObject r, TimeZone tz) {
        String text = words(r), repeat = r.optString("repeat", "none");
        for (int i = 0; all != null && i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o == null || !AutomationStore.isReminder(o) || o.optString("id").matches("(?:" + Nag.PREFIX + "|snooze-).*") || !words(o).equals(text) || !repeat.equals(o.optString("repeat", "none"))) continue;
            long was = o.optLong(ClockTimes.INSTEAD, o.optLong("at")), at = r.optLong("at");
            boolean same = Intervals.minutes(repeat) > 0
                    || (ClockTimes.repeats(repeat) ? ClockTimes.clockOf(was, tz).equals(ClockTimes.clockOf(at, tz)) && (!repeat.equals("weekly") || ClockTimes.weekdayOf(was, tz) == ClockTimes.weekdayOf(at, tz)) : was / 60_000 == at / 60_000);
            if (same) return o;
        }
        return null;
    }

    private static String words(JSONObject o) { return VoicePatterns.oneSpace(o.optString("text").toLowerCase(Locale.ROOT)).trim(); }
}
