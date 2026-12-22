package com.growthos.jarvis;

import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Test only: a tiny rule-based stand-in for the screen agent's AI (TestHooks.agentAi), since CI has no AI key. It reads
 * the same words the real AI gets (the job, "Done so far" and the numbered screen lines) and answers with real step
 * JSON: the first rule that fits the screen wins (done when the goal is on screen, open the app, tap the element whose
 * label matches, type into the box, find when it isn't visible). Each call is logged with how long the agent took
 * since the last reply (acting, waiting for the screen, looking again), so slow or wrong steps show in the CI log.
 */
final class ScriptedAi implements TestHooks.AgentAi {
    /** One element of the screen as the agent listed it: [id] kind "label" (states) @(x%,y%). */
    static final class El {
        final int id, x, y; final String kind, label, line;
        El(int id, String kind, String label, int x, int y, String line) { this.id = id; this.kind = kind; this.label = label; this.x = x; this.y = y; this.line = line; }
    }

    /** What the agent sent: the app, the elements, the steps done so far. */
    static final class Screen {
        String app = "", done = "", raw = "";
        final List<El> els = new ArrayList<>();

        /** The first element that can be tapped (not plain text, a heading or a picture) whose whole label matches, case ignored. */
        El find(String regex) {
            Pattern p = Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
            for (El e : els) if (p.matcher(e.label).matches() && !e.kind.startsWith("text") && !e.kind.startsWith("heading") && !e.kind.startsWith("image")) return e;
            return null;
        }

        El findKind(String kindRegex, String labelRegex) {
            Pattern k = Pattern.compile(kindRegex, Pattern.CASE_INSENSITIVE), l = Pattern.compile(labelRegex, Pattern.CASE_INSENSITIVE);
            for (El e : els) if (k.matcher(e.kind).find() && l.matcher(e.label).find()) return e;
            return null;
        }

        /** The text box (or password box, with password) whose label or hint matches (find, case ignored). */
        El box(String purposeRegex, boolean password) {
            Pattern p = Pattern.compile(purposeRegex, Pattern.CASE_INSENSITIVE);
            for (El e : els) if ((password ? e.kind.startsWith("password box") : e.kind.startsWith("text box")) && (p.matcher(e.label).find() || p.matcher(e.line).find())) return e;
            return null;
        }

        /** The words of the first screen line that matches, else "". */
        String lineWith(String regex) {
            Matcher m = Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.MULTILINE).matcher(screenPart());
            return m.find() ? m.group() : "";
        }

        /** Some line of the screen matches (find, case ignored). */
        boolean has(String regex) { return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.MULTILINE).matcher(screenPart()).find(); }

        boolean didStep(String regex) { return Pattern.compile(regex, Pattern.CASE_INSENSITIVE).matcher(done).find(); }

        /** How many of the steps so far match. */
        int times(String regex) { Matcher m = Pattern.compile(regex, Pattern.CASE_INSENSITIVE).matcher(done); int n = 0; while (m.find()) n++; return n; }

        String screenPart() { int i = raw.indexOf("Screen now:"); return i < 0 ? raw : raw.substring(i); }
    }

    interface Rule { JSONObject step(Screen s) throws JSONException; }

    private static final Pattern LINE = Pattern.compile("^\\[(\\d+)] (.+?)(?: \"(.*?)\")?(?: \\(no label\\) next to \"(.*?)\")?(?: \\(([^)]*)\\))? @\\((\\d+)%,(\\d+)%\\)$");

    static Screen parse(String prompt) {
        Screen s = new Screen();
        s.raw = prompt == null ? "" : prompt;
        int d = s.raw.indexOf("Done so far:"), st = s.raw.indexOf("\nStep ");
        if (d >= 0) s.done = s.raw.substring(d, st > d ? st : s.raw.length());
        for (String line : s.raw.split("\n")) {
            if (line.startsWith("App: ")) s.app = line.substring(5).split(" \\| ")[0].trim();
            Matcher m = LINE.matcher(line.trim());
            if (!m.matches()) continue;
            String label = m.group(3) != null ? m.group(3) : m.group(4) != null ? m.group(4) : "";
            s.els.add(new El(Integer.parseInt(m.group(1)), m.group(2), label, Integer.parseInt(m.group(6)), Integer.parseInt(m.group(7)), line.trim()));
        }
        return s;
    }

    // ---------- rules ----------

    static JSONObject act(String action) throws JSONException { return new JSONObject().put("action", action).put("sensitive", false); }

    static JSONObject tapOf(El e) throws JSONException { return act("tap").put("id", e.id); }

    static Rule doneWhen(String screenRegex, String say) { return s -> s.has(screenRegex) ? act("done").put("say", say) : null; }

    static Rule openApp(String appRegex, String name) {
        return s -> Pattern.compile(appRegex, Pattern.CASE_INSENSITIVE).matcher(s.app).find() ? null : act("open_app").put("text", name);
    }

    static Rule tap(String labelRegex) { return s -> { El e = s.find(labelRegex); return e == null ? null : tapOf(e); }; }

    static Rule find(String words) { return s -> act("find").put("text", words); }

    /** Types into the box whose label or hint matches, unless it already holds the words. */
    static Rule typeIn(String purposeRegex, String words) {
        return s -> { El e = s.box(purposeRegex, false); return e == null || e.label.equalsIgnoreCase(words) ? null : act("type").put("id", e.id).put("text", words); };
    }

    static Rule back() { return s -> act("back"); }

    static Rule fail(String why) { return s -> act("fail").put("say", why); }

    // ---------- the AI ----------

    final String name;
    private final List<Rule> rules = new ArrayList<>();
    final List<String> steps = Collections.synchronizedList(new ArrayList<>());
    volatile Screen last;
    private volatile long lastAt;

    ScriptedAi(String name, Rule... rs) { this.name = name; Collections.addAll(rules, rs); }

    int calls() { return steps.size(); }

    /** When the AI last replied (elapsedRealtime), 0 before the first reply. */
    long lastReplyAt() { return lastAt; }

    @Override public String reply(String system, String prompt) {
        long now = SystemClock.elapsedRealtime();
        long took = lastAt == 0 ? 0 : now - lastAt;
        Screen s = parse(prompt);
        last = s;
        JSONObject out = null;
        try {
            if (system == null || !system.contains("Reply with ONE JSON object")) out = act("fail").put("say", "no rules were sent");
            for (int i = 0; out == null && i < rules.size(); i++) out = rules.get(i).step(s);
            if (out == null) out = act("fail").put("say", "the scripted AI had no rule for this screen");
        } catch (JSONException e) { return null; }
        String what = out.optString("action");
        int id = out.optInt("id", 0);
        for (El e : s.els) if (e.id == id) { what += " [" + id + "] " + e.kind + " \"" + e.label + "\""; break; }
        if (out.has("text")) what += " text=\"" + out.optString("text") + "\"";
        if (out.has("x")) what += " at (" + out.optInt("x") + "%," + out.optInt("y") + "%)";
        if (out.has("then")) what += " then " + out.optJSONArray("then").length() + " more";
        if ("fail".equals(out.optString("action"))) { // what it saw, so a CI log shows why no rule fitted
            String seen = s.screenPart().replace('\n', '/').replace('|', '/');
            what += " (screen: " + (seen.length() > 900 ? seen.substring(0, 900) + "..." : seen) + ")";
        }
        String[] done = s.done.split("\n");
        String lastStep = done.length > 1 ? done[done.length - 1].replaceFirst("^- ", "") : "-";
        String line = name + "|" + (steps.size() + 1) + "|" + took + "|" + s.app + ", " + s.els.size() + " elements|" + lastStep + "|" + what;
        steps.add(line);
        android.util.Log.i("jarvis-agent", line);
        lastAt = SystemClock.elapsedRealtime();
        return out.toString();
    }

    /** A reply that also plans the next step on the same screen ("then"), like the real AI may. */
    static JSONObject withThen(JSONObject first, JSONObject next) throws JSONException {
        return first.put("then", new JSONArray().put(next));
    }

    static String low(String t) { return t == null ? "" : t.toLowerCase(Locale.ROOT); }
}
