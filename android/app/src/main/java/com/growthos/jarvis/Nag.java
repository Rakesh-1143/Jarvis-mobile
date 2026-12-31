package com.growthos.jarvis;

import android.app.NotificationManager;
import android.content.Context;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * A reminder that isn't easy to miss: "remind me at 5 PM to call the bank until I do it", "keep reminding me to take my
 * tablet every day at 8", "baar baar yaad dilana". It rings again every 10 minutes, at most 6 more times, until Done is
 * tapped or the owner says "I did it". Each ring only sets the next alarm, so nothing runs in between.
 * Saved as an ordinary reminder with "nag": the rings left. The next ring is its own item "nag-ID", so a daily reminder
 * keeps its own times. Parsing is plain Java (unit-tested).
 */
final class Nag {
    private Nag() { }

    static final int TIMES = 6;
    static final long GAP_MS = 10 * 60_000L;
    /** nag: rings left. shown: the notification the ring belongs to, so each ring replaces the last one. */
    static final String LEFT = "nag", SHOWN = "shown", PREFIX = "nag-";

    private static final String TILL_DONE = " (?:until|till|til|unless) (?:i (?:have |'ve )?(?:do|did|done|finish|finished|complete|completed|say|take|took|taken|pay|paid|answer|confirm|tell you|mark)(?: (?:it|that|this|them|so|you|done|stop|it's|its|is|as|i|did))*|(?:it's|it is|its|it gets|that's) (?:done|finished|over))";
    /** At the end, or said before what to do: "every monday until i do it to submit the report". */
    private static final Pattern UNTIL = Pattern.compile(TILL_DONE + "$| (?:again and again|repeatedly|over and over(?: again)?)$"), UNTIL_FIRST = Pattern.compile(TILL_DONE + "(?= (?:to|about|at|on|in|every|daily|today|tonight|tomorrow) )");
    private static final Pattern KEEP = Pattern.compile("^(?:please )?(?:keep (?:on )?reminding me|nag me|don't stop reminding me|do not stop reminding me|remind me (?:again and again|repeatedly))\\b");
    private static final Pattern HI_TE = Pattern.compile("\\b(?:baar baar|bar bar|malli malli)\\b ?|\\bjab tak (?:main |mai |mein )?(?:ye |yeh |kaam )?(?:na kar ?(?:u|lu|loon|lun|doon|du)|kar na (?:lu|loon|lun|doon|du)|na karu|na karun|ho na jaye|na ho jaye|khatam na ho)(?: tab tak)?\\b ?|\\b(?:nenu )?(?:chese|chesey|ayye|ayyey|ayipoye) (?:varaku|varuku|daaka|daka)\\b ?");
    private static final Pattern DID = Pattern.compile("^(?:ok |okay |yes |yeah )?(?:i(?:'ve| have)? (?:already |just )?(?:did|done|finished|completed) (?:it|that|this)|(?:it's|it is|its|that's) (?:already )?(?:done|finished)|i'm done with (?:it|that)|stop reminding me|(?:you can )?stop reminding(?: me)?(?: now)?"
            + "|(?:maine |mainne )?(?:wo |woh |ye |yeh )?(?:kaam )?(?:kar diya|kar liya|ho gaya)(?: hai| maine)?|(?:nenu )?(?:adi |pani )?(?:chesesanu|chesesa|chesanu|ayipoyindi|aipoyindi|ayyindi))(?: (?:boss|jarvis|now|thanks))?$");
    private static final Pattern MAYBE = Pattern.compile("remind|nag me|yaad|gurt");

    /** {"INFO", "moto14:nag", "spec|flag|task"}, {"INFO", "moto14:nagdone", ""} or null. */
    static String[] parse(String t) {
        if (t == null || t.length() > 160) return null;
        if (DID.matcher(t).matches()) return new String[]{"INFO", "moto14:nagdone", ""};
        if (!MAYBE.matcher(t).find()) return null;
        String plain = t;
        Matcher m = KEEP.matcher(plain);
        if (m.find()) plain = "remind me" + plain.substring(m.end());
        m = UNTIL.matcher(plain);
        if (m.find()) plain = plain.substring(0, m.start());
        else if ((m = UNTIL_FIRST.matcher(plain)).find()) plain = plain.substring(0, m.start()) + plain.substring(m.end());
        if (plain.contains("yaad") || plain.contains("gurt")) plain = HI_TE.matcher(plain).replaceAll("").trim();
        if (plain.equals(t)) return null;
        VoiceCommand c = VoiceCommand.parse(plain);
        if (c.type == VoiceCommand.Type.REMINDER || c.type == VoiceCommand.Type.REMINDER_PLAN)
            return new String[]{"INFO", "moto14:nag", c.target + "|" + (c.when == null ? "" : c.when) + "|" + c.message};
        // "keep reminding me to call the bank": no time said, so the first ring is one gap from now.
        String[] what = ReminderWhen.what(plain);
        return what == null ? null : new String[]{"INFO", "moto14:nag", "+" + GAP_MS / 1000 + "||" + what[1]};
    }

    static void run(WakeWordService s, String heard, String payload, Runnable done) {
        String[] p = payload.split("\\|", 3);
        save(s, heard, p[0], p[1], p[2], TIMES, done);
    }

    /** Saves a reminder for a {@link Reminders} spec, "17:00" or "+600", and says so. {@code rings}: extra rings, 0 for an ordinary one. */
    static void save(WakeWordService s, String heard, String spec, String flag, String task, int rings, Runnable done) {
        long now = System.currentTimeMillis();
        boolean plan = spec.contains(" ");
        long at = plan ? Reminders.next(spec, now)[0] : Reminders.todayAt(spec, flag, now);
        if (at <= now) { s.remember(heard, "reminder time unclear: " + spec); s.say("Boss, I didn't catch when to remind you.", done); return; }
        String what = ScreenReminder.words(s, task);
        try {
            JSONObject r = new JSONObject().put("id", "voice-" + now).put("text", what).put("at", at)
                    .put("repeat", plan ? Reminders.repeatOf(spec) : "none").put("createdAt", now);
            if (rings > 0) r.put(LEFT, rings);
            String said = SaveReminder.save(s, r, "I'll remind you " + Reminders.about(what) + " " + (plan ? Reminders.describe(spec) : Reminders.sayToday(spec, flag, at, now)) + "."
                    + (rings > 0 ? " If you miss it, I'll ring again every 10 minutes for an hour. Tap Done or say I did it to stop." : ""));
            s.remember(heard, "reminder " + spec + (rings > 0 ? ", until done" : "") + ": " + what);
            s.say(said, done);
        } catch (JSONException e) { s.remember(heard, "reminder not saved: " + e); s.say("Boss, I couldn't set that reminder.", done); }
    }

    /** The next ring after {@code r} rang, or null when there is none left. Plain Java (unit-tested). */
    static JSONObject following(JSONObject r, long now) throws JSONException {
        int left = r.optInt(LEFT, 0);
        if (left <= 0) return null;
        String id = r.optString("id");
        return new JSONObject().put("id", id.startsWith(PREFIX) ? id : PREFIX + id).put("text", r.optString("text", "Reminder")).put("at", now + GAP_MS)
                .put("repeat", "none").put("createdAt", now).put(LEFT, left - 1).put(SHOWN, shown(r));
    }

    static int shown(JSONObject r) { return r.optInt(SHOWN, r.optString("id").hashCode()); }

    /** Sets the next ring, after {@link AutomationStore#afterFire} has dealt with this one. */
    static void rang(Context c, JSONObject r) {
        try { JSONObject next = following(r, System.currentTimeMillis()); if (next != null) AutomationStore.put(c, next); }
        catch (JSONException e) { ErrorLog.ignored("Nag.rang", e); }
    }

    /** The reminder was dismissed, snoozed or done: no more rings for it. Returns the rings it had left (0: none waiting). */
    static int settle(Context c, int notification) {
        for (JSONObject o : waiting(c)) if (shown(o) == notification) {
            AutomationStore.remove(c, o.optString("id"));
            return o.optInt(LEFT, 0) + 1;
        }
        return 0;
    }

    private static java.util.List<JSONObject> waiting(Context c) {
        java.util.List<JSONObject> out = new java.util.ArrayList<>();
        JSONArray a = AutomationStore.all(c);
        for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (rung(o)) out.add(o); }
        return out;
    }

    /** One that has rung and will ring again: the next ring, or a snoozed one ("I did it" after a snooze still rang). Plain Java. */
    static boolean rung(JSONObject o) {
        String id = o == null ? "" : o.optString("id");
        return id.startsWith(PREFIX) || id.startsWith("snooze-") && o.optInt(LEFT, 0) > 0;
    }

    /** "It's done" said in the room while nothing is ringing is talk, not an answer to Jarvis. */
    static boolean overheard(Context c, VoiceCommand v) { return v.type == VoiceCommand.Type.INFO && "moto14:nagdone".equals(v.target) && waiting(c).isEmpty(); }

    /** "I did it": the reminder still ringing is done. With several, the one that rang last. */
    static void done(WakeWordService s, String heard, Runnable done) {
        JSONObject last = null;
        for (JSONObject o : waiting(s)) if (last == null || o.optLong("createdAt") > last.optLong("createdAt")) last = o;
        if (last == null) { 
            s.remember(heard, "nothing was waiting");
            boolean stop = heard != null && heard.toLowerCase(java.util.Locale.ROOT).contains("stop");
            s.say(stop ? "Boss, no reminder is ringing now. To remove one, say: delete my reminder, and what it is about." : "Nice, Boss.", done);
            return;
        }
        settle(s, shown(last));
        NotificationManager nm = (NotificationManager) s.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(shown(last));
        s.remember(heard, "reminder done");
        s.say("Good job, Boss. I'll stop reminding you to " + last.optString("text") + ".", done);
    }
}
