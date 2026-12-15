package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.json.JSONObject;

/**
 * "Move my 5 PM reminder to 6", "change my reminder about the gas bill to 7 pm", "push my call ravi reminder to tomorrow
 * at 9": a one-time reminder gets a new time. A reminder that repeats is left as it is (Ali deletes it and sets a new
 * one), so a daily habit never moves by accident. The parsing and the new time are plain Java (unit-tested).
 */
final class ReminderMove {
    private ReminderMove() { }

    private static final String VERB = "^(?:move|change|shift|push|reschedule|postpone|update)\\s+(?:my\\s+|the\\s+)";
    private static final String TO = "\\s+to\\s+(tomorrow\\s+(?:at\\s+)?)?(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm|a m|p m)?(\\s+tomorrow)?$";
    private static final Pattern AT = Pattern.compile(VERB + "(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm|a m|p m)?\\s+reminder" + TO);
    private static final Pattern ABOUT = Pattern.compile(VERB + "reminder\\s+(?:to|about|for)\\s+(.{2,40}?)" + TO);
    private static final Pattern NAMED = Pattern.compile(VERB + "(?!reminder\\b)(.{2,40}?)\\s+reminder" + TO);

    /** {INFO, moto14:remmove, "which|HH:MM|ap|tomorrow"}: which is "at:HH:MM" (with ";12h" when no AM/PM) or the words. Null when not one. */
    static String[] parse(String t) {
        if (t == null || !t.contains("reminder")) return null;
        Matcher m = AT.matcher(t);
        String which;
        int g;
        if (m.matches()) {
            String c = VoiceCommand.clock(m.group(1), m.group(2), m.group(3));
            if (c == null) return null;
            which = "at:" + c + (m.group(3) == null ? ";12h" : "");
            g = 4;
        } else {
            m = ABOUT.matcher(t);
            if (!m.matches()) { m = NAMED.matcher(t); if (!m.matches()) return null; }
            which = m.group(1).trim();
            g = 2;
        }
        int h = Integer.parseInt(m.group(g + 1));
        int mi = m.group(g + 2) == null ? 0 : Integer.parseInt(m.group(g + 2));
        if (h > 23 || mi > 59 || h == 0 && m.group(g + 3) != null) return null;
        String ap = m.group(g + 3) == null ? "" : m.group(g + 3).replace(" ", "");
        if (!ap.isEmpty() && h > 12) return null;
        boolean tomorrow = m.group(g) != null || m.group(g + 4) != null;
        return new String[]{"INFO", "moto14:remmove", which + "|" + String.format(java.util.Locale.ROOT, "%02d:%02d", h, mi) + "|" + ap + "|" + (tomorrow ? "1" : "0")};
    }

    /**
     * The new time. With AM or PM (or a 24-hour clock) that hour; without, the half of the day the reminder was already in
     * when that time is still ahead, else the next one ahead ("tomorrow at 9" is 9 AM, "tomorrow at 4" 4 PM). "Tomorrow"
     * means tomorrow; otherwise the reminder's own day,
     * or the next day when that time has passed.
     */
    static long newAt(long oldAt, String hhmm, String ap, boolean tomorrow, long now) {
        String[] p = hhmm.split(":");
        int h = Integer.parseInt(p[0]), mi = Integer.parseInt(p[1]);
        List<Integer> hours = new ArrayList<>();
        if ("pm".equals(ap)) hours.add(h % 12 + 12);
        else if ("am".equals(ap)) hours.add(h % 12);
        else if (h > 12) hours.add(h);
        else if (tomorrow) hours.add(h >= 7 && h <= 11 ? h : h % 12 + 12); // "tomorrow at 9": the morning; "tomorrow at 4": the afternoon
        else {
            Calendar o = Calendar.getInstance(); o.setTimeInMillis(oldAt);
            boolean wasPm = o.get(Calendar.HOUR_OF_DAY) >= 12;
            int am = h % 12, pm = h % 12 + 12;
            hours.add(wasPm ? pm : am); hours.add(wasPm ? am : pm);
        }
        Calendar day = Calendar.getInstance();
        day.setTimeInMillis(tomorrow ? now : Math.max(now, oldAt));
        if (tomorrow) day.add(Calendar.DAY_OF_MONTH, 1);
        for (int add = 0; add < 2; add++) {
            for (int hour : hours) {
                Calendar c = (Calendar) day.clone();
                c.add(Calendar.DAY_OF_MONTH, add);
                c.set(Calendar.HOUR_OF_DAY, hour); c.set(Calendar.MINUTE, mi); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
                if (c.getTimeInMillis() > now) return c.getTimeInMillis();
            }
            if (tomorrow) break;
        }
        return -1;
    }

    /** The one-time reminders ahead that the words or the time point to. */
    static List<JSONObject> find(List<JSONObject> reminders, String which, long now) {
        List<JSONObject> hits = new ArrayList<>();
        if (which.startsWith("at:")) {
            String[] w = which.split(";");
            for (JSONObject o : Reminders.atTimeSoon(reminders, w[0], w.length > 1 ? "12h" : "", now)) hits.add(o);
        } else {
            for (JSONObject o : reminders) if (o != null && o.optLong("at") > now && Reminders.matches(o.optString("text"), which)) hits.add(o);
        }
        return hits;
    }

    static void run(WakeWordService s, String heard, String payload, Runnable done) {
        String[] p = payload.split("\\|", -1);
        long now = System.currentTimeMillis();
        org.json.JSONArray a = AutomationStore.all(s);
        List<JSONObject> mine = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (AutomationStore.isReminder(o)) mine.add(o); }
        List<JSONObject> hits = find(mine, p[0], now);
        if (hits.isEmpty()) { s.remember(heard, "no reminder to move"); s.say("Boss, I didn't find that reminder. Say: what are my reminders.", done); return; }
        if (hits.size() > 1) {
            s.remember(heard, hits.size() + " reminders fit, none moved");
            s.say("Boss, " + hits.size() + " reminders fit. Say it with the words, like: move my reminder about " + hits.get(0).optString("text") + " to 6 PM.", done);
            return;
        }
        JSONObject one = hits.get(0);
        if (Reminders.repeating(one)) {
            s.remember(heard, "repeating reminder not moved");
            s.say("Boss, your reminder to " + one.optString("text") + " repeats, so I left it. Delete it and set a new one.", done);
            return;
        }
        long at = newAt(one.optLong("at"), p[1], p[2], "1".equals(p[3]), now);
        if (at <= now) { s.say("Boss, I couldn't work out that time.", done); return; }
        try {
            JSONObject moved = new JSONObject(one.toString());
            moved.put("at", at);
            AutomationStore.put(s, moved);
        } catch (Exception e) { ErrorLog.ignored("ReminderMove.run", e); s.say("Boss, I couldn't move it.", done); return; }
        s.remember(heard, "reminder moved");
        s.say("Moved your reminder to " + one.optString("text") + ". It's set for " + Reminders.when(at, "none", now) + ", Boss.", done);
    }
}
