package com.growthos.jarvis;

import android.content.Context;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Lists by voice: "add milk and eggs to my shopping list", "what's on my shopping list",
 * "remove milk from my shopping list", "clear my to do list". Any name works ("packing list").
 * Kept on the phone only. List logic is plain Java (unit-tested); load/save touch Android.
 */
final class Lists {
    static final int MAX_LISTS = 20, MAX_ITEMS = 100;
    private static final String FILE = "lists.json";
    private Lists() { }

    /** "grocery" and "shopping" are the same list; so are "todo", "to do" and "tasks". "the"/"my"/no name is shopping. */
    static String canonical(String name) {
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        n = n.replaceFirst("^(?:my|the|our|a)\\s+(?=\\S)", "");
        // "add milk to the list" / "to my list": no name said, so the shopping list (not a list called "the").
        if (n.matches("(?:|the|my|a|our|this|that|your)")) return "shopping";
        if (n.matches("(?:shopping|grocery|groceries|grocery shopping|kirana|market|vegetable|vegetables)")) return "shopping";
        if (n.matches("(?:to do|todo|to-do|task|tasks|things to do|work)")) return "to-do";
        return n;
    }

    /** What a list is called when spoken: "to-do" → "to do". */
    static String spoken(String list) { return list.replace("-", " "); }

    /** "milk, eggs and some bread" → [milk, eggs, bread]. */
    static List<String> items(String said) {
        List<String> out = new ArrayList<>();
        if (said == null) return out;
        for (String p : said.split("\\s*,\\s*|\\s+and\\s+|\\s+also\\s+|\\s*\\|\\s*")) {
            String i = p.trim().replaceFirst("^(?:some|a|an|the|also)\\s+", "").trim();
            if (!i.isEmpty() && !contains(out, i)) out.add(i);
        }
        return out;
    }

    private static boolean contains(List<String> list, String item) {
        for (String x : list) if (x.equalsIgnoreCase(item)) return true;
        return false;
    }

    /** "milk", "milk and eggs", "milk, eggs and bread". */
    static String join(List<String> items) {
        if (items.isEmpty()) return "";
        if (items.size() == 1) return items.get(0);
        return String.join(", ", items.subList(0, items.size() - 1)) + " and " + items.get(items.size() - 1);
    }

    /** Adds new items (duplicates skipped); returns the ones actually added. Null when there are too many lists. */
    static List<String> add(Map<String, List<String>> all, String list, List<String> items) {
        if (!all.containsKey(list) && all.size() >= MAX_LISTS) return null;
        List<String> l = all.computeIfAbsent(list, k -> new ArrayList<>());
        List<String> added = new ArrayList<>();
        for (String i : items) if (!contains(l, i) && l.size() < MAX_ITEMS) { l.add(i); added.add(i); }
        return added;
    }

    /**
     * Removes items, matching loosely ("eggs" removes "a dozen eggs"). list "" = whichever list has it.
     * Returns "list|item" for each removal.
     */
    static List<String> remove(Map<String, List<String>> all, String list, List<String> items) {
        List<String> removed = new ArrayList<>();
        for (String want : items) {
            String w = want.toLowerCase(Locale.ROOT);
            for (Map.Entry<String, List<String>> e : all.entrySet()) {
                if (!list.isEmpty() && !e.getKey().equals(list)) continue;
                String hit = null;
                for (String x : e.getValue()) if (x.equalsIgnoreCase(want)) { hit = x; break; }
                if (hit == null) for (String x : e.getValue()) if ((" " + x.toLowerCase(Locale.ROOT) + " ").contains(" " + w + " ")) { hit = x; break; }
                if (hit != null) { e.getValue().remove(hit); removed.add(e.getKey() + "|" + hit); break; }
            }
        }
        all.values().removeIf(List::isEmpty);
        return removed;
    }

    /** What Jarvis says for "what's on my shopping list". */
    static String speak(Map<String, List<String>> all, String list) {
        List<String> l = all.get(list);
        if (l == null || l.isEmpty()) {
            if (all.isEmpty()) return "Boss, your " + spoken(list) + " list is empty. Say: add milk to my " + spoken(list) + " list.";
            return "Boss, your " + spoken(list) + " list is empty. You have " + (all.size() == 1 ? "a " : "") + join(new ArrayList<>(spokenNames(all))) + (all.size() == 1 ? " list." : " lists.");
        }
        return "Boss, your " + spoken(list) + " list has " + l.size() + (l.size() == 1 ? " item: " : " items: ") + join(l) + ".";
    }

    private static List<String> spokenNames(Map<String, List<String>> all) {
        List<String> n = new ArrayList<>();
        for (String k : all.keySet()) n.add(spoken(k));
        return n;
    }

    // ---------- storage (Android) ----------
    private static java.io.File file(Context c) { return new java.io.File(c.getFilesDir(), FILE); }

    static synchronized Map<String, List<String>> load(Context c) {
        Map<String, List<String>> out = new LinkedHashMap<>();
        try {
            java.io.File f = file(c);
            if (!f.exists()) return out;
            JSONObject o = new JSONObject(new String(java.nio.file.Files.readAllBytes(f.toPath()), java.nio.charset.StandardCharsets.UTF_8));
            for (java.util.Iterator<String> it = o.keys(); it.hasNext(); ) {
                String k = it.next();
                JSONArray a = o.getJSONArray(k);
                // Lists saved before round 12 as "the" / "my" ("add milk to the list") now read as the shopping list.
                List<String> l = out.computeIfAbsent(k.matches("(?:the|my|a|our|this|that|your)") ? "shopping" : k, x -> new ArrayList<>());
                for (int i = 0; i < a.length(); i++) if (!contains(l, a.getString(i))) l.add(a.getString(i));
            }
        } catch (Exception ex) { ErrorLog.ignored("Lists.load", ex); /* unreadable: start fresh */ }
        return out;
    }

    static synchronized void save(Context c, Map<String, List<String>> all) throws Exception {
        JSONObject o = new JSONObject();
        for (Map.Entry<String, List<String>> e : all.entrySet()) o.put(e.getKey(), new JSONArray(e.getValue()));
        java.io.File tmp = new java.io.File(c.getFilesDir(), FILE + ".tmp");
        java.nio.file.Files.write(tmp.toPath(), o.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if (!tmp.renameTo(file(c))) throw new java.io.IOException("could not save lists");
    }
}
