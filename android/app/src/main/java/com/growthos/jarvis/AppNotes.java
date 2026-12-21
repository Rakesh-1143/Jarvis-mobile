package com.growthos.jarvis;

import android.content.Context;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Notes for one app, like Freefall's and openSkydive's per-app notes: short instructions the screen agent follows only
 * while that app is on screen ("when you use YouTube, skip the ads", "agent note for WhatsApp: reply in Hindi").
 * Up to 10 apps with 5 notes each, 200 characters a note, kept on the phone. They never outrank the safety rules.
 */
final class AppNotes {
    static final String KEY = "agent_app_notes";
    static final int MAX_APPS = 10, MAX_NOTES = 5, MAX_CHARS = 200;

    private AppNotes() { }

    static JSONObject all(Context c) {
        try { return new JSONObject(WakeWordService.prefs(c).getString(KEY, "{}")); } catch (Exception e) { return new JSONObject(); }
    }

    static void save(Context c, JSONObject o) { WakeWordService.prefs(c).edit().putString(KEY, o.toString()).apply(); }

    // ---------- pure ----------

    /** The store with one more note for pkg. Over 5 notes the oldest goes; over 10 apps the app noted longest ago goes. */
    static JSONObject add(JSONObject store, String pkg, String label, String note) throws Exception {
        JSONObject s = store == null ? new JSONObject() : new JSONObject(store.toString());
        String n = clean(note);
        if (n.isEmpty()) return s;
        JSONObject app = s.optJSONObject(pkg);
        if (app == null) app = new JSONObject().put("label", label).put("notes", new JSONArray());
        s.remove(pkg);
        JSONArray notes = app.optJSONArray("notes");
        if (notes == null) notes = new JSONArray();
        for (int i = notes.length() - 1; i >= 0; i--) if (notes.optString(i).equalsIgnoreCase(n)) notes.remove(i);
        notes.put(n);
        while (notes.length() > MAX_NOTES) notes.remove(0);
        long top = 0;
        for (Iterator<String> it = s.keys(); it.hasNext(); ) top = Math.max(top, seq(s, it.next()));
        app.put("notes", notes).put("label", label).put("t", top + 1);
        while (s.length() >= MAX_APPS) { // the app noted longest ago goes
            String old = null;
            long min = Long.MAX_VALUE;
            for (Iterator<String> it = s.keys(); it.hasNext(); ) { String k = it.next(); long t = seq(s, k); if (t < min) { min = t; old = k; } }
            s.remove(old);
        }
        s.put(pkg, app);
        return s;
    }

    private static long seq(JSONObject s, String k) { JSONObject a = s.optJSONObject(k); return a == null ? 0 : a.optLong("t"); }

    static List<String> notes(JSONObject store, String pkg) {
        List<String> out = new ArrayList<>();
        JSONObject app = store == null || pkg == null ? null : store.optJSONObject(pkg);
        JSONArray a = app == null ? null : app.optJSONArray("notes");
        for (int i = 0; a != null && i < a.length(); i++) out.add(a.optString(i));
        return out;
    }

    /** The prompt line for the app on screen, or "". */
    static String promptLine(JSONObject store, String pkg) {
        List<String> n = notes(store, pkg);
        if (n.isEmpty()) return "";
        String label = store.optJSONObject(pkg).optString("label", "this app");
        return "Owner's notes for " + label + " (follow them while in this app, never against the rules above): " + String.join("; ", n) + "\n";
    }

    /** The notes for an app, spoken. */
    static String spoken(JSONObject store, String pkg, String label) {
        List<String> n = notes(store, pkg);
        if (n.isEmpty()) return "Boss, I have no notes for " + label + ".";
        StringBuilder b = new StringBuilder("Boss, my notes for " + label + ": ");
        for (int i = 0; i < n.size(); i++) b.append(i + 1).append(", ").append(n.get(i)).append(". ");
        return b.toString().trim();
    }

    static String clean(String note) {
        String t = note == null ? "" : note.replaceAll("\\s+", " ").trim().replaceAll("^[,:;-]+\\s*", "");
        if (AgentRules.saysSecret(t)) return ""; // never keep a password, PIN or OTP as a note
        return t.length() > MAX_CHARS ? t.substring(0, MAX_CHARS).trim() : t;
    }
}
