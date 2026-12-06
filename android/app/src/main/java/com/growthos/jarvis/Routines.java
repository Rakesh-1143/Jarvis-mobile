package com.growthos.jarvis;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Voice routines: "when I say good night, turn on do not disturb and set an alarm for 6 am".
 * Saying "good night" (or "run good night", "start my good night routine") then does each step.
 * Kept on the phone only. Steps are saved as the words that were said and understood again when the
 * routine runs, so they get every later improvement, and risky steps (calls, messages) still ask first.
 */
final class Routines {
    static final int MAX_ROUTINES = 20;
    private static final String PREFS = "kalki_routines", KEY = "routines";
    private static final Pattern VERB = Pattern.compile("^(?:please\\s+)?(?:run|start|do|begin|activate|launch|turn on)\\s+(?:the\\s+|my\\s+)?");
    private static final Pattern SUFFIX = Pattern.compile("\\s+routine$");
    private Routines() { }

    /**
     * Names to look up for what was said, most exact first: "start work mode" → "start work mode", "work mode";
     * "run my good night routine" → … "good night". Plain Java, unit-tested.
     */
    static List<String> candidates(String heard) {
        List<String> out = new ArrayList<>();
        String n = AppMatcher.norm(heard).replaceFirst("^(?:hey\\s+)?(?:jarvis|kalki)\\s+", "");
        out.add(n);
        String noVerb = VERB.matcher(n).replaceFirst("").trim();
        if (!out.contains(noVerb)) out.add(noVerb);
        String bare = SUFFIX.matcher(noVerb).replaceFirst("").trim();
        if (!out.contains(bare)) out.add(bare);
        String bare2 = SUFFIX.matcher(n).replaceFirst("").trim();
        if (!out.contains(bare2)) out.add(bare2);
        return out;
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    /** name → steps, in the order they were made. */
    static synchronized Map<String, List<String>> all(Context c) {
        Map<String, List<String>> out = new LinkedHashMap<>();
        try {
            JSONObject o = new JSONObject(prefs(c).getString(KEY, "{}"));
            for (java.util.Iterator<String> it = o.keys(); it.hasNext(); ) {
                String name = it.next();
                JSONArray a = o.getJSONArray(name);
                List<String> steps = new ArrayList<>();
                for (int i = 0; i < a.length(); i++) steps.add(a.getString(i));
                out.put(name, steps);
            }
        } catch (Exception ex) { ErrorLog.ignored("Routines.all", ex); /* nothing saved yet */ }
        return out;
    }

    private static synchronized void write(Context c, Map<String, List<String>> all) {
        JSONObject o = new JSONObject();
        try { for (Map.Entry<String, List<String>> e : all.entrySet()) o.put(e.getKey(), new JSONArray(e.getValue())); } catch (Exception ex) { ErrorLog.ignored("Routines.write", ex); }
        prefs(c).edit().putString(KEY, o.toString()).apply();
    }

    /** Saves (or replaces) a routine. False when there are already too many. */
    static synchronized boolean save(Context c, String name, List<String> steps) {
        Map<String, List<String>> all = all(c);
        String key = AppMatcher.norm(name);
        if (!all.containsKey(key) && all.size() >= MAX_ROUTINES) return false;
        all.put(key, new ArrayList<>(steps));
        write(c, all);
        return true;
    }

    static synchronized boolean delete(Context c, String name) {
        Map<String, List<String>> all = all(c);
        boolean found = false;
        for (String k : candidates(name)) if (all.remove(k) != null) { found = true; break; }
        if (found) write(c, all);
        return found;
    }

    /** Steps of the routine that was just said, or null. */
    static List<String> find(Context c, String heard) {
        Map<String, List<String>> all = all(c);
        if (all.isEmpty()) return null;
        for (String k : candidates(heard)) { List<String> hit = all.get(k); if (hit != null) return hit; }
        return null;
    }

    /** "good night and office" for speaking. */
    static String names(Context c) {
        List<String> n = new ArrayList<>(all(c).keySet());
        if (n.isEmpty()) return "";
        if (n.size() == 1) return n.get(0);
        return String.join(", ", n.subList(0, n.size() - 1)) + " and " + n.get(n.size() - 1);
    }

    /** "turn on do not disturb, then set an alarm for 6 am" */
    static String describe(List<String> steps) {
        return String.join(", then ", steps).toLowerCase(Locale.ROOT);
    }
}
