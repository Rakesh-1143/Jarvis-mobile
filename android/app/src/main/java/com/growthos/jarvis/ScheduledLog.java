package com.growthos.jarvis;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * What happened to each scheduled WhatsApp message, step by step, so a message that didn't go out always has a
 * reason the user can read (Jarvis setup → Scheduled WhatsApp) instead of failing silently.
 * Kept on the phone only (last {@link #MAX} lines). The message words are never written here, only who it was for.
 * Also written to logcat: {@code adb logcat -s KalkiWaLater}.
 */
final class ScheduledLog {
    private ScheduledLog() { }

    static final String TAG = "KalkiWaLater";
    static final int MAX = 60;
    private static final String PREFS = "kalki_wa_later_log", KEY = "lines";

    /** One step for the message with this id, for example "fired" or "not sent: Jarvis control is off". */
    static synchronized void add(Context c, String id, String to, String what) {
        // Android's shared system log never gets the contact's name (other tools and bug reports can read it); the in-app log keeps it.
        try { Log.i(TAG, id + ": " + what); } catch (Throwable stubOnly) { /* JVM unit tests */ }
        if (c == null) return;
        try {
            SharedPreferences p = c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            JSONArray a;
            try { a = new JSONArray(p.getString(KEY, "[]")); } catch (Exception e) { a = new JSONArray(); }
            a.put(new JSONObject().put("t", System.currentTimeMillis()).put("id", id == null ? "" : id).put("to", to == null ? "" : to).put("what", what));
            JSONArray keep = new JSONArray();
            for (int i = Math.max(0, a.length() - MAX); i < a.length(); i++) keep.put(a.get(i));
            p.edit().putString(KEY, keep.toString()).apply();
        } catch (Exception ex) { ErrorLog.ignored("ScheduledLog.add", ex); }
    }

    /** Newest first: "7 Dec 15:40 · Ravi · not sent: phone stayed locked". */
    static synchronized List<String> lines(Context c, int max) {
        List<String> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]"));
            SimpleDateFormat f = new SimpleDateFormat("d MMM HH:mm:ss", Locale.getDefault());
            for (int i = a.length() - 1; i >= 0 && out.size() < max; i--) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                out.add(f.format(new Date(o.optLong("t"))) + " · " + o.optString("to") + " · " + o.optString("what"));
            }
        } catch (Exception ex) { ErrorLog.ignored("ScheduledLog.lines", ex); }
        return out;
    }

    static synchronized void clear(Context c) {
        c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply();
    }
}
