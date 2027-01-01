package com.growthos.jarvis;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The Google Sheets the owner gave Jarvis (each by its link), and the address of his own sheet helper ({@link SheetLink}).
 * Kept on the phone only; the helper's address and key are kept encrypted. Forgetting a sheet here never touches the sheet.
 * Reading links, names and columns is plain Java (SheetBookTest).
 */
final class SheetBook {
    private static final String PREFS = "kalki_sheets", KEY_LIST = "list", KEY_HELPER = "helper";
    static final int MAX = 30;
    private SheetBook() { }

    /** One sheet. name: what the owner calls it; title: what Google calls it ("" until the helper has read it); tab: "" = the first one. */
    static final class Sheet {
        final String id; String name = "", title = "", tab = ""; long used; List<SheetAnswer.Column> columns = new ArrayList<>();
        Sheet(String id) { this.id = id; }
        String url() { return "https://docs.google.com/spreadsheets/d/" + id + "/edit"; }
        /** "sales sheet", "sheet 1". */
        String said() { String n = name.isEmpty() ? title : name; return n.isEmpty() ? "sheet" : Pattern.matches("(?i).*\\b(?:sheet|sheets|spreadsheet)\\b.*", n) ? n : n + " sheet"; }
    }

    // ---------- links (plain Java) ----------

    private static final Pattern SHEET = Pattern.compile("https?://docs\\.google\\.com/(?:a/[^/\\s]+/)?spreadsheets/(?:u/\\d+/)?d/(?!e/)([A-Za-z0-9_-]{20,80})");
    private static final Pattern HELPER = Pattern.compile("https://script\\.google\\.com/(?:a/(?:macros/)?[A-Za-z0-9.-]+/)?(?:macros/)?s/([A-Za-z0-9_-]{20,200})/exec\\b");
    private static final Pattern HELPER_DEV = Pattern.compile("https://script\\.google\\.com/\\S*");

    /** The id of the Google Sheet whose link is in this text, or null. */
    static String sheetIn(String text) { Matcher m = SHEET.matcher(text == null ? "" : text); return m.find() ? m.group(1) : null; }

    /** The address of the owner's sheet helper in this text, or null. */
    static String helperIn(String text) { Matcher m = HELPER.matcher(text == null ? "" : text); return m.find() ? m.group() : null; }

    /** True for an address of Apps Script that is not the web app's own (the editor's page, a test address). */
    static boolean wrongHelper(String text) { return helperIn(text) == null && HELPER_DEV.matcher(text == null ? "" : text).find(); }

    // ---------- names (plain Java) ----------

    /** Small letters, no "sheet", no marks: "My Sales Sheet 2027" → "sales 2027". */
    static String plain(String name) {
        String n = name == null ? "" : TeluguScript.has(name) ? TeluguScript.latin(name) : HindiScript.has(name) ? HindiScript.latin(name) : name;
        return Pattern.replaceAll(Spoken.numbers(n.toLowerCase(Locale.ROOT)), "[^\\p{L}\\p{N}]+", " ", "\\b(?:my|the|google|excel|sheets?|spreadsheets?|copy of)\\b", " ", "\\s+", " ").trim();
    }

    /** The sheets a said name can mean: the exact ones, else those that hold all its words, else the ones that sound like it. Empty: none. */
    static List<Sheet> called(List<Sheet> all, String said) {
        String want = plain(said);
        List<Sheet> exact = new ArrayList<>(), holds = new ArrayList<>(), near = new ArrayList<>();
        if (want.isEmpty()) return exact;
        for (Sheet s : all) for (String have : new String[]{plain(s.name), plain(s.title)}) {
            if (have.isEmpty()) continue;
            if (have.equals(want)) { if (!exact.contains(s)) exact.add(s); }
            else if (holdsAll(have, want) || holdsAll(want, have)) { if (!holds.contains(s)) holds.add(s); }
            else if (alike(have, want) && !near.contains(s)) near.add(s);
        }
        return !exact.isEmpty() ? exact : !holds.isEmpty() ? holds : near;
    }

    private static boolean holdsAll(String have, String want) {
        List<String> h = java.util.Arrays.asList(have.split(" "));
        for (String w : want.split(" ")) { boolean in = false; for (String x : h) in |= same(x, w); if (!in) return false; }
        return true;
    }

    private static boolean same(String a, String b) { return a.equals(b) || a.length() > 3 && b.length() > 3 && (a.equals(b + "s") || b.equals(a + "s")); }

    /** The same but for its vowels ("sels" is "sales"), or about one letter in five wrong; "may" is not "day". */
    private static boolean alike(String a, String b) {
        int n = Math.max(a.length(), b.length());
        if (n < 4) return false;
        String x = Pattern.replaceAll(a, "[aeiouy]+", ""), y = Pattern.replaceAll(b, "[aeiouy]+", "");
        if (x.length() > 2 && x.equals(y) && a.charAt(0) == b.charAt(0)) return true;
        int[] d = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) d[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int was = d[0];
            d[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int keep = d[j];
                d[j] = Math.min(Math.min(d[j], d[j - 1]) + 1, was + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                was = keep;
            }
        }
        return d[b.length()] <= Math.max(1, n / 4);
    }

    /** The name for a sheet given without one: what came with the link ("Sales - Google Sheets"), else "Sheet 1". */
    static String nameFrom(String subject, int count) {
        String n = subject == null ? "" : Pattern.replaceAll(subject, "https?://\\S+", " ", "(?i)\\s*[-|:]\\s*google (?:sheets|drive|docs)\\s*$", "", "(?i)^.*?shared (?:a )?(?:spreadsheet|sheet|file)?(?: with you)?:\\s*", "", "[\"“”]", "", "\\s+", " ").trim();
        return n.isEmpty() || n.length() > 60 ? "Sheet " + (count + 1) : n;
    }

    // ---------- columns (plain Java) ----------

    static List<SheetAnswer.Column> columns(JSONArray a) {
        List<SheetAnswer.Column> out = new ArrayList<>();
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null || o.optString("name").isEmpty()) continue;
            List<String> choices = new ArrayList<>();
            JSONArray c = o.optJSONArray("choices");
            for (int j = 0; c != null && j < c.length(); j++) choices.add(c.optString(j));
            out.add(new SheetAnswer.Column(o.optString("name"), o.optString("kind", "text"), choices));
        }
        return out;
    }

    static JSONArray toJson(List<SheetAnswer.Column> columns) throws JSONException {
        JSONArray a = new JSONArray();
        for (SheetAnswer.Column c : columns) a.put(new JSONObject().put("name", c.name).put("kind", c.kind).put("choices", new JSONArray(c.choices == null ? new ArrayList<>() : c.choices)));
        return a;
    }

    /** The columns the owner fills himself: not the date and not a sum. */
    static List<SheetAnswer.Column> open(List<SheetAnswer.Column> all) {
        List<SheetAnswer.Column> out = new ArrayList<>();
        for (SheetAnswer.Column c : all) if (!"date".equals(c.kind) && !"formula".equals(c.kind)) out.add(c);
        return out;
    }

    /** "sales, expenses and notes"; with more than most of them, "sales, expenses, notes and 4 more". */
    static String names(List<SheetAnswer.Column> columns, int most) {
        List<String> n = new ArrayList<>();
        for (SheetAnswer.Column c : columns) n.add(c.name);
        int more = n.size() - most;
        if (more > 1) { n = new ArrayList<>(n.subList(0, most)); n.add(more + " more"); }
        return listed(n);
    }

    static String listed(List<String> n) { return n.isEmpty() ? "" : n.size() == 1 ? n.get(0) : String.join(", ", n.subList(0, n.size() - 1)) + " and " + n.get(n.size() - 1); }

    /** {"Sales": "5,000"} of an answer, in the sheet's own order as far as JSON kept it. */
    static Map<String, String> shown(JSONObject o) {
        Map<String, String> out = new LinkedHashMap<>();
        if (o != null) for (java.util.Iterator<String> it = o.keys(); it.hasNext(); ) { String k = it.next(); out.put(k, o.optString(k)); }
        return out;
    }

    // ---------- storage (Android) ----------

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    static synchronized List<Sheet> all(Context c) { return read(prefs(c).getString(KEY_LIST, "[]")); }

    static List<Sheet> read(String json) {
        List<Sheet> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Sheet s = new Sheet(o.getString("id"));
                s.name = o.optString("name"); s.title = o.optString("title"); s.tab = o.optString("tab"); s.used = o.optLong("used");
                s.columns = columns(o.optJSONArray("columns"));
                out.add(s);
            }
        } catch (JSONException ex) { ErrorLog.ignored("SheetBook.read", ex); }
        return out;
    }

    static String write(List<Sheet> all) throws JSONException {
        JSONArray a = new JSONArray();
        for (Sheet s : all) a.put(new JSONObject().put("id", s.id).put("name", s.name).put("title", s.title).put("tab", s.tab).put("used", s.used).put("columns", toJson(s.columns)));
        return a.toString();
    }

    private static void save(Context c, List<Sheet> all) {
        try { prefs(c).edit().putString(KEY_LIST, write(all)).apply(); } catch (JSONException ex) { ErrorLog.ignored("SheetBook.save", ex); }
    }

    static Sheet byId(Context c, String id) { for (Sheet s : all(c)) if (s.id.equals(id)) return s; return null; }

    /** Saves this sheet over the one with its id, or adds it; the oldest unused one goes when there are too many. */
    static synchronized void put(Context c, Sheet sheet) {
        List<Sheet> all = all(c);
        int at = -1;
        for (int i = 0; i < all.size(); i++) if (all.get(i).id.equals(sheet.id)) at = i;
        if (at >= 0) all.set(at, sheet); else all.add(sheet);
        while (all.size() > MAX) {
            Sheet old = null;
            for (Sheet s : all) if (s != sheet && (old == null || s.used < old.used)) old = s;
            all.remove(old);
        }
        save(c, all);
    }

    static synchronized void remove(Context c, String id) {
        List<Sheet> all = all(c);
        all.removeIf(s -> s.id.equals(id));
        save(c, all);
        SheetReminder.cancel(c, id);
    }

    static void used(Context c, Sheet s) { s.used = System.currentTimeMillis(); put(c, s); }

    /** What the helper said about the sheet: its title, tab and columns. */
    static void learned(Context c, Sheet s, JSONObject info) {
        String title = info.optString("title", s.title);
        if (Pattern.matches("Sheet \\d+", s.name) && !title.isEmpty()) s.name = ""; // the made-up name goes once the real one is known
        s.title = title;
        if (info.optJSONArray("columns") != null) s.columns = columns(info.optJSONArray("columns"));
        put(c, s);
    }

    // ---------- the helper ----------

    private static final KeySafe SAFE = new KeySafe("kalki_sheet_helper");

    /** {address, key}, or null when it isn't connected. */
    static String[] helper(Context c) {
        String saved = prefs(c).getString(KEY_HELPER, "");
        if (saved.isEmpty()) return null;
        try {
            String[] p = (saved.startsWith("p|") ? saved.substring(2) : SAFE.decrypt(saved)).split("\\|", 2);
            return p.length == 2 && helperIn(p[0]) != null ? p : null;
        } catch (Exception ex) { ErrorLog.ignored("SheetBook.helper", ex); return null; }
    }

    static boolean connected(Context c) { return prefs(c).contains(KEY_HELPER); }

    static void connect(Context c, String address, String key) {
        String sealed = SAFE.sealed(address + "|" + key);
        prefs(c).edit().putString(KEY_HELPER, sealed != null ? sealed : "p|" + address + "|" + key).apply(); // this phone's Keystore is broken: kept in the app's private files
    }

    static void disconnect(Context c) { prefs(c).edit().remove(KEY_HELPER).apply(); }

    /** The key this phone pairs with. The same one is used again for a new address, so a re-deployed helper still knows this phone. */
    static String key(Context c) {
        String[] h = helper(c);
        if (h != null) return h[1];
        byte[] b = new byte[32];
        new java.security.SecureRandom().nextBytes(b);
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format(Locale.ROOT, "%02x", x & 0xff));
        return s.toString();
    }
}
