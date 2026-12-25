package com.growthos.jarvis;

import android.content.Context;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The code Jarvis is working on: the file, the last few things said about it, and earlier versions for "undo". Kept in
 * the app's own storage, so "make the button blue" still works after a restart. Main thread only, except the file writing.
 */
final class CodeDesk {
    /** Earlier versions kept, and how much of the talk goes back to the AI. */
    static final int UNDO = 5, TURNS = 6;
    /** After this long without a word about it, only sentences that say "code" come back to it. */
    static final long RECENT_MS = 60 * 60 * 1000L;

    /** One version of the file. */
    static final class Version {
        final String name, lang, code;
        /** False when the AI's reply ended before the file did. */
        final boolean complete;
        Version(String name, String lang, String code, boolean complete) { this.name = name; this.lang = lang; this.code = code; this.complete = complete; }

        JSONObject json() throws org.json.JSONException { return new JSONObject().put("name", name).put("lang", lang).put("code", code).put("complete", complete); }
        static Version of(JSONObject o) { return o == null ? null : new Version(o.optString("name", "code.txt"), o.optString("lang", ""), o.optString("code", ""), o.optBoolean("complete", true)); }
    }

    /** What the owner asked and what Jarvis said back, without the code. */
    static final class Turn {
        final String asked, said;
        Turn(String asked, String said) { this.asked = asked; this.said = said; }
    }

    Version now;
    final List<Version> before = new ArrayList<>();
    final List<Turn> turns = new ArrayList<>();
    /** System time of the last word about this code. */
    long at;

    /** A new version. fresh = a new piece of work: the talk about the old one is over (its code can still be undone to). */
    void put(Version v, boolean fresh) {
        if (now != null) { before.add(now); if (before.size() > UNDO) before.remove(0); }
        now = v;
        if (fresh) turns.clear();
    }

    /** The finished form of a file that was cut off: replaces the half, so undo goes back to what was there before it. */
    void finish(Version v) { now = v; }

    void talked(String asked, String said) {
        turns.add(new Turn(asked, said));
        if (turns.size() > TURNS) turns.remove(0);
    }

    /** Back to the version before; false when there is none. */
    boolean undo() {
        if (before.isEmpty()) return false;
        now = before.remove(before.size() - 1);
        return true;
    }

    String json() throws org.json.JSONException {
        JSONArray b = new JSONArray(), t = new JSONArray();
        for (Version v : before) b.put(v.json());
        for (Turn u : turns) t.put(new JSONObject().put("asked", u.asked).put("said", u.said));
        return new JSONObject().put("now", now == null ? null : now.json()).put("before", b).put("turns", t).put("at", at).toString();
    }

    static CodeDesk of(String json) throws org.json.JSONException {
        JSONObject o = new JSONObject(json);
        CodeDesk d = new CodeDesk();
        d.now = Version.of(o.optJSONObject("now"));
        d.at = o.optLong("at");
        JSONArray b = o.optJSONArray("before"), t = o.optJSONArray("turns");
        for (int i = 0; b != null && i < b.length(); i++) d.before.add(Version.of(b.getJSONObject(i)));
        for (int i = 0; t != null && i < t.length(); i++) d.turns.add(new Turn(t.getJSONObject(i).optString("asked"), t.getJSONObject(i).optString("said")));
        return d;
    }

    // ---- Kept on the phone ----

    private static CodeDesk open;

    private static File file(Context c) { return new File(c.getFilesDir(), "code-desk.json"); }

    static CodeDesk get(Context c) {
        if (open != null) return open;
        File f = file(c);
        if (f.exists()) {
            try { open = of(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)); }
            catch (Exception e) { ErrorLog.ignored("CodeDesk.get", e); } // unreadable: start with an empty desk
        }
        if (open == null) open = new CodeDesk();
        return open;
    }

    /** Is there code that was talked about lately? */
    boolean recent(long nowMs) { return now != null && nowMs - at < RECENT_MS && nowMs >= at; }

    private static final Object WRITING = new Object();
    private static long saves, written;

    /** Writes the desk to storage, off the main thread; an older save never overwrites a newer one. */
    void save(Context c) {
        at = System.currentTimeMillis();
        final String json;
        try { json = json(); } catch (org.json.JSONException e) { ErrorLog.ignored("CodeDesk.save", e); return; }
        final File f = file(c.getApplicationContext());
        final long id = ++saves;
        new Thread(() -> {
            synchronized (WRITING) {
                if (id < written) return;
                File tmp = new File(f.getPath() + ".new");
                try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(json.getBytes(StandardCharsets.UTF_8)); }
                catch (java.io.IOException e) { ErrorLog.ignored("CodeDesk.save", e); return; }
                if (tmp.renameTo(f)) written = id;
            }
        }, "jarvis-code-save").start();
    }
}
