package com.growthos.jarvis;

import android.content.Context;
import android.os.SystemClock;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The screen agent's job history and usage, like openSkydive's and Freefall's local task history and replay, and Valen's
 * per-task report (time, actions, requests):
 *  - The last 20 screen jobs, kept on the phone only: the job, how it ended, steps, AI requests, time taken, and a short
 *    list of what was done. Never screenshots. Long numbers and e-mail addresses are hidden, as in what the AI sees.
 *  - "What did you do last time", "agent history", "run the last job again", "forget agent history",
 *    "turn off agent history". Nothing is kept while private mode is on (AgentPrivacy) or after history is turned off.
 *  - Today's usage: jobs, steps, AI requests and screenshots ("agent usage today"), so the owner knows what a key costs.
 */
final class AgentHistory {
    static final String KEY = "agent_history", KEY_ON = "agent_history_on", KEY_USAGE = "agent_usage";
    static final int MAX = 20, MAX_LOG = 12, LOG_CHARS = 100, SAY_CHARS = 160;
    /** How a job ended. */
    static final String DONE = "done", FAILED = "failed", STOPPED = "stopped", PAUSED = "paused", HANDED = "handed", LIMIT = "limit";

    private AgentHistory() { }

    static boolean on(Context c) { return c != null && WakeWordService.prefs(c).getBoolean(KEY_ON, true); }

    static void setOn(Context c, boolean on) { WakeWordService.prefs(c).edit().putBoolean(KEY_ON, on).apply(); }

    static JSONArray all(Context c) {
        try { return new JSONArray(WakeWordService.prefs(c).getString(KEY, "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    static void clear(Context c) { WakeWordService.prefs(c).edit().remove(KEY).apply(); }

    /** The newest job, or null. */
    static JSONObject last(Context c) {
        JSONArray a = c == null ? new JSONArray() : all(c);
        return a.length() == 0 ? null : a.optJSONObject(a.length() - 1);
    }

    /** A job ended (any way). kind may be null: it is then read from what Jarvis said. Counts usage; keeps history when allowed. */
    static void record(Context c, String goal, int steps, int aiCalls, long startedAt, List<String> log, String say, String kind) {
        if (c == null || goal == null) return;
        try {
            long ms = Math.max(0, SystemClock.elapsedRealtime() - startedAt);
            String k = kind != null ? kind : kindOf(say);
            WakeWordService.prefs(c).edit().putString(KEY_USAGE, count(usage(c), day(System.currentTimeMillis()), k, steps, aiCalls, 0, ms).toString()).apply();
            if (!on(c) || AgentPrivacy.privateApp(c) != null) return;
            JSONObject e = entry(goal, k, say, steps, aiCalls, ms, System.currentTimeMillis(), log);
            WakeWordService.prefs(c).edit().putString(KEY, add(all(c), e, MAX).toString()).apply();
            if (FAILED.equals(k) || LIMIT.equals(k)) CommandLog.add(c, e.optString("goal"), "screen job failed after " + plural(steps, "step") + ": " + e.optString("say"));
        } catch (Exception ex) { ErrorLog.ignored("AgentHistory.record", ex); }
    }

    /** A screenshot went to the AI (today's usage). */
    static void shot(Context c) {
        if (c == null) return;
        try { WakeWordService.prefs(c).edit().putString(KEY_USAGE, count(usage(c), day(System.currentTimeMillis()), null, 0, 0, 1, 0).toString()).apply(); }
        catch (Exception ex) { ErrorLog.ignored("AgentHistory.shot", ex); }
    }

    static JSONObject usage(Context c) {
        try { return new JSONObject(WakeWordService.prefs(c).getString(KEY_USAGE, "{}")); } catch (Exception e) { return new JSONObject(); }
    }

    // ---------- pure ----------

    static String day(long epochMs) { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(epochMs)); }

    /** Today's counters with one more job (kind != null) or screenshot added; a new day starts from zero. */
    static JSONObject count(JSONObject u, String today, String kind, int steps, int ai, int shots, long ms) throws Exception {
        JSONObject o = u != null && today.equals(u.optString("day")) ? new JSONObject(u.toString()) : new JSONObject().put("day", today);
        if (kind != null && !PAUSED.equals(kind) && !HANDED.equals(kind)) o.put("jobs", o.optInt("jobs") + 1);
        o.put("steps", o.optInt("steps") + Math.max(0, steps)).put("ai", o.optInt("ai") + Math.max(0, ai))
                .put("shots", o.optInt("shots") + Math.max(0, shots)).put("ms", o.optLong("ms") + Math.max(0, ms));
        return o;
    }

    /** "Today: 3 screen jobs, 27 steps, 24 AI requests and 5 screenshots, about 4 minutes." */
    static String usageText(JSONObject u, String today) {
        if (u == null || !today.equals(u.optString("day")) || u.optInt("ai") + u.optInt("jobs") + u.optInt("shots") == 0)
            return "Boss, no screen jobs used the AI today.";
        long min = Math.round(u.optLong("ms") / 60000.0);
        return "Today, Boss: " + plural(u.optInt("jobs"), "screen job") + ", " + plural(u.optInt("steps"), "step") + ", "
                + plural(u.optInt("ai"), "AI request") + " and " + plural(u.optInt("shots"), "screenshot")
                + (min >= 1 ? ", about " + plural((int) min, "minute") : ", under a minute") + " of work.";
    }

    static String plural(int n, String word) { return n + " " + word + (n == 1 ? "" : "s"); }

    /** How a job ended, from what Jarvis said at the end. */
    static String kindOf(String say) {
        String s = say == null ? "" : say.toLowerCase(Locale.ROOT);
        if (s.contains("tap continue") || s.contains("hey jarvis, done")) return HANDED;
        if (s.contains("try again")) return FAILED;
        if (s.contains("stopped after") && s.contains("steps")) return LIMIT;
        if (s.contains("okay boss, stopped") || s.contains("didn't do it") || s.contains("i left it")) return STOPPED;
        if (s.matches(".*\\b(?:couldn't|could not|can't|cannot|don't|not changing|confused|unavailable|turned off|locked|no answer|did not)\\b.*")) return FAILED;
        return DONE;
    }

    static JSONObject entry(String goal, String kind, String say, int steps, int ai, long ms, long at, List<String> log) throws Exception {
        JSONArray l = new JSONArray();
        if (log != null) for (int i = Math.max(0, log.size() - MAX_LOG); i < log.size(); i++) l.put(cut(AgentRules.redact(log.get(i)), LOG_CHARS));
        return new JSONObject().put("goal", cut(AgentRules.redact(goal), 300)).put("kind", kind).put("say", cut(AgentRules.redact(say == null ? "" : say), SAY_CHARS))
                .put("steps", steps).put("ai", ai).put("ms", ms).put("at", at).put("log", l);
    }

    /**
     * The list with e added at the end, at most max long. A job that was paused or handed to the owner and then carried
     * on comes back with the same goal (plus any new direction): it replaces its earlier entry, keeping the first start.
     */
    static JSONArray add(JSONArray old, JSONObject e, int max) throws Exception {
        JSONArray a = new JSONArray();
        for (int i = 0; old != null && i < old.length(); i++) a.put(old.get(i));
        JSONObject prev = a.length() == 0 ? null : a.optJSONObject(a.length() - 1);
        if (prev != null && (PAUSED.equals(prev.optString("kind")) || HANDED.equals(prev.optString("kind")))
                && !prev.optString("goal").isEmpty() && e.optString("goal").startsWith(prev.optString("goal"))) {
            e.put("at", prev.optLong("at", e.optLong("at")));
            e.put("ms", prev.optLong("ms") + e.optLong("ms"));
            e.put("ai", prev.optInt("ai") + e.optInt("ai"));
            a.remove(a.length() - 1);
        }
        a.put(e);
        while (a.length() > max) a.remove(0);
        return a;
    }

    /** "search shoes (Then the owner said: actually red)" -> "search shoes, then: actually red". */
    static String goalText(String goal) {
        return goal == null ? "" : goal.replaceAll(" \\(Then the owner said: (.*?)\\)", ", then: $1").replaceAll("\\s+", " ").trim();
    }

    /** The job to run again: the newest finished-or-not job's goal ("" when none). Dry runs run for real. */
    static String rerunGoal(JSONArray a) {
        for (int i = a == null ? -1 : a.length() - 1; i >= 0; i--) {
            JSONObject o = a.optJSONObject(i);
            String g = o == null ? "" : o.optString("goal");
            if (!g.isEmpty()) return g.replaceFirst("^" + java.util.regex.Pattern.quote(AgentModes.DRY_TAG), "");
        }
        return "";
    }

    private static final String[] KIND_WORDS = {DONE, "finished", FAILED, "didn't finish", STOPPED, "you stopped it", PAUSED, "you interrupted it",
            HANDED, "waited for you", LIMIT, "ran out of steps"};

    static String kindWords(String kind) {
        for (int i = 0; i < KIND_WORDS.length; i += 2) if (KIND_WORDS[i].equals(kind)) return KIND_WORDS[i + 1];
        return "ended";
    }

    /** The last job, spoken: what, how it ended, how long, and its last few steps. */
    static String lastText(JSONArray a, long now) {
        JSONObject o = a == null || a.length() == 0 ? null : a.optJSONObject(a.length() - 1);
        if (o == null) return "Boss, I have no screen jobs in my history.";
        StringBuilder b = new StringBuilder("Last job, Boss, " + ago(now - o.optLong("at"), "") + ": " + goalText(o.optString("goal")) + ". ");
        b.append("It ").append(kindWords(o.optString("kind"))).append(" after ").append(plural(o.optInt("steps"), "step"))
                .append(" in ").append(seconds(o.optLong("ms"))).append(". ");
        JSONArray l = o.optJSONArray("log");
        int n = l == null ? 0 : l.length();
        if (n > 0) {
            b.append("The last steps: ");
            for (int i = Math.max(0, n - 4); i < n; i++) b.append(l.optString(i)).append(i == n - 1 ? ". " : "; ");
        }
        String say = o.optString("say");
        if (!say.isEmpty() && DONE.equals(o.optString("kind"))) b.append("I said: ").append(say);
        return b.toString().trim();
    }

    /** Up to n newest jobs, spoken briefly. */
    static String listText(JSONArray a, int n, long now) {
        if (a == null || a.length() == 0) return "Boss, I have no screen jobs in my history.";
        StringBuilder b = new StringBuilder("Boss, my last " + (Math.min(n, a.length()) == 1 ? "job" : Math.min(n, a.length()) + " jobs") + ": ");
        int k = 0;
        for (int i = a.length() - 1; i >= 0 && k < n; i--, k++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            b.append(k + 1).append(", ").append(goalText(o.optString("goal"))).append(", ").append(kindWords(o.optString("kind")))
                    .append(", ").append(ago(now - o.optLong("at"), "")).append(". ");
        }
        return b.toString().trim();
    }

    static String ago(long ms, String none) {
        if (ms < 0) return none.isEmpty() ? "just now" : none;
        long m = ms / 60000;
        if (m < 1) return "just now";
        if (m < 60) return plural((int) m, "minute") + " ago";
        long h = m / 60;
        if (h < 24) return plural((int) h, "hour") + " ago";
        return plural((int) (h / 24), "day") + " ago";
    }

    static String seconds(long ms) {
        long s = Math.round(ms / 1000.0);
        return s < 60 ? plural((int) Math.max(1, s), "second") : plural((int) Math.round(s / 60.0), "minute");
    }

    static String cut(String s, int n) {
        String t = s == null ? "" : s.replaceAll("\\s+", " ").trim();
        return t.length() > n ? t.substring(0, n - 1).trim() + "…" : t;
    }
}
