package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import org.json.JSONObject;

/**
 * Several reminders fit what was said ("move my call reminder to 6"): Jarvis names them with their times and asks which one,
 * instead of "say more of the words" and nothing more. The answer can be its words, its time ("the 5 pm one"), its day, its
 * place ("the first one"), or "both". The question and the choice are plain Java (unit-tested).
 */
final class ReminderWhich {
    private ReminderWhich() { }

    static final int MOST = 5;

    /** Soonest first, as they are read out. */
    static List<JSONObject> sorted(List<JSONObject> hits) {
        List<JSONObject> s = new ArrayList<>(hits);
        s.sort((x, y) -> Long.compare(x.optLong("at"), y.optLong("at")));
        return s;
    }

    /** "Boss, 2 reminders fit: call Ravi, today at 5:00 PM; and call Ravi Kumar, Friday at 9:00 AM. Which one?" */
    static String question(List<JSONObject> hits, long now) {
        List<JSONObject> s = sorted(hits);
        int n = Math.min(MOST, s.size());
        StringBuilder b = new StringBuilder("Boss, ").append(s.size()).append(" reminders fit: ");
        for (int i = 0; i < n; i++)
            b.append(i == 0 ? "" : i == n - 1 && s.size() <= MOST ? "; and " : "; ").append(s.get(i).optString("text")).append(", ").append(Reminders.when(s.get(i).optLong(ClockTimes.INSTEAD, s.get(i).optLong("at")), s.get(i).optString("repeat"), now));
        if (s.size() > MOST) b.append("; and ").append(s.size() - MOST).append(" more");
        return b.append(". Which one?").toString();
    }

    private static final Pattern ALL = Pattern.compile("(?:.* )?(?:both|all|dono|donon|sab|saare|sabhi|rendu|rendoo|anni|andaru)(?: .*)?"), NOT = Pattern.compile("(?:.* )?(?:no|none|nothing|neither|cancel|stop|never mind|leave|nahi|nahin|vaddu|oddu|kaadu)(?: .*)?");
    private static final String[] PLACES = {"first|1st|pehla|pehle|pehli|modati|modatidi|mundu", "second|2nd|doosra|dusra|doosri|rendo|rendodi|rendava", "third|3rd|teesra|teesri|moodo|moododi|moodava", "fourth|4th|chautha|nalugo|nalugodi", "fifth|5th|paanchva|aido|aidodi"};
    private static final Pattern LAST = Pattern.compile("(?:.* )?(?:last|aakhri|akhri|chivari|chivaridi)(?: .*)?"), CLOCK = Pattern.compile("(?:^|\\s)(?:at\\s+)?(\\d{1,2})(?:[: ](\\d{2}))?(?!\\d)\\s*(am|pm|o'?clock)?(?=\\s|$)");
    private static final Pattern PART = Pattern.compile("\\b(?:morning|afternoon|evening|night|subah|dopahar|shaam|sham|raat|udayam|madhyahnam|saa?yantram|raa?tri)\\b"), OFTEN = Pattern.compile("\\b(?:daily|every day|roz|roju|weekly|monthly|every week|every month|repeating)\\b");

    /** The reminders the answer names (all of them only when several are allowed); none for a no or an answer that settles nothing. */
    static List<JSONObject> pick(List<JSONObject> hits, List<String> said, boolean several, long now) {
        List<JSONObject> s = sorted(hits), none = new ArrayList<>();
        if (said != null) for (String g : said) {
            if (g == null) continue;
            String a = Reword12.plain(g).replaceAll("[^a-z0-9: ]", " ").replaceAll("\\s+", " ").trim();
            if (NOT.matcher(a).matches()) return none;
            List<JSONObject> one = named(s, a, several, now);
            if (!one.isEmpty()) return one;
        }
        return none;
    }

    private static List<JSONObject> named(List<JSONObject> s, String a, boolean several, long now) {
        List<JSONObject> out = new ArrayList<>();
        for (JSONObject o : s) if (o.optString("text").equalsIgnoreCase(a.replaceFirst("^(?:the |my )?(?:one )?(?:to |about )?", ""))) out.add(o);
        if (out.size() == 1) return out;
        out.clear();
        if (Reminders.hasWords(a)) for (JSONObject o : s) if (Reminders.matches(o.optString("text"), a.replaceAll("\\b(?:one|wala|wali|reminder|please|the)\\b", " "))) out.add(o);
        if (out.size() == 1) return out;
        out.clear();
        if (several && ALL.matcher(a).matches()) return new ArrayList<>(s);
        Matcher clock = CLOCK.matcher(a), part = PART.matcher(a), often = OFTEN.matcher(a);
        boolean ordinal = a.matches(".*\\b\\d(?:st|nd|rd|th)\\b.*");
        if (!ordinal && clock.find()) for (JSONObject o : s) if (ReminderPick.at(o, clock)) out.add(o);
        if (out.isEmpty() && part.find()) for (JSONObject o : s) if (ReminderPick.in(o, english(part.group()))) out.add(o);
        if (out.isEmpty()) for (JSONObject o : s) if (day(o, a, now)) out.add(o);
        if (out.isEmpty() && often.find()) for (JSONObject o : s) if (Reminders.repeating(o)) out.add(o);
        if (out.size() == 1) return out;
        out.clear();
        for (int i = 0; i < PLACES.length && i < s.size(); i++) if (a.matches("(?:.* )?(?:" + PLACES[i] + ")(?: .*)?")) out.add(s.get(i));
        if (out.isEmpty() && LAST.matcher(a).matches()) out.add(s.get(s.size() - 1));
        if (out.size() != 1) out.clear();
        return out;
    }

    static String english(String p) { return p.matches("subah|savere|udayam|poddunn[ae]|morning") ? "morning" : p.matches("dop.*|madh.*|after.*") ? "afternoon" : p.matches("shaam|sham|sa.*|evening") ? "evening" : "night"; }

    /** "the one tomorrow", "friday wala": its next ring is on that day. */
    private static boolean day(JSONObject o, String a, long now) {
        java.util.TimeZone tz = java.util.TimeZone.getDefault();
        java.time.LocalDate today = ReminderSkip.date(now, tz), at = ReminderSkip.date(o.optLong("at"), tz);
        if (a.matches("(?:.* )?(?:today|aaj|ivala|ee roju)(?:'s| .*)?")) return at.equals(today);
        if (a.matches("(?:.* )?(?:tomorrow|kal|repu)(?:'s| .*)?")) return at.equals(today.plusDays(1));
        LaterDay.Day d = LaterDay.find(a, today, 0);
        return d != null && d.date != null && (d.weekday ? at.getDayOfWeek() == d.date.getDayOfWeek() : at.equals(d.date));
    }

    /** Asks which one, and goes on with it (or them). An answer that names none is asked once more; then nothing changes. */
    static void ask(WakeWordService s, String heard, List<JSONObject> hits, boolean several, Runnable done, Consumer<List<JSONObject>> then) { ask(s, heard, hits, several, done, then, true); }

    private static void ask(WakeWordService s, String heard, List<JSONObject> hits, boolean several, Runnable done, Consumer<List<JSONObject>> then, boolean first) {
        final long now = System.currentTimeMillis();
        s.say(first ? question(hits, now) : "Which one, Boss? Say its time, or the first one or the second one.", () -> s.listen(r -> {
            List<String> said = (List<String>) r;
            List<JSONObject> one = pick(hits, said, several, now);
            if (!one.isEmpty()) { then.accept(one); return; }
            boolean no = false;
            if (said != null) for (String g : said) if (g != null && NOT.matcher(Reword12.plain(g)).matches()) no = true;
            if (first && !no && said != null && !said.isEmpty()) { ask(s, heard, hits, several, done, then, false); return; }
            s.remember(heard, hits.size() + " reminders fit, none picked");
            s.say("Okay Boss, I changed nothing.", done);
        }));
    }
}
