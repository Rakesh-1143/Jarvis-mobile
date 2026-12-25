package com.growthos.jarvis;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Every AI key pasted on KALKI's page also works for voice Jarvis. The page keeps one key per AI; the one in use there is
 * followed as before (GeminiClient.syncFromPage), and each of them is kept under its own service (Keystore-encrypted), so
 * it can stand in when another key fails (NextKey). Keys only travel this way: the page never gets one pasted in setup.
 */
final class PageKeys {
    private PageKeys() { }

    /** Run on the page: the key in use there, and the keys it keeps. */
    static final String READ = "(function(){try{return [localStorage.getItem('jarvis_api_key')||'',localStorage.getItem('jarvis_ai_keys')||'']}catch(e){return null}})()";
    /** Run on the page after Jarvis setup → Remove AI key, so the keys don't come back from there. */
    static final String CLEAR = "(function(){try{localStorage.removeItem('jarvis_api_key');localStorage.removeItem('jarvis_ai_keys')}catch(e){/* storage is blocked: nothing is kept there */}})()";

    /** A fingerprint of the page's list as last seen, and the keys copied from it ("GEMINI:fingerprint CLAUDE:fingerprint"). */
    private static final String SEEN = "page_keys_seen", COPIED = "page_keys_copied";

    /** The page's keys ({"Gemini":"AIza…","OpenRouter":"sk-or-…"}), each under the service its prefix clearly names. Plain Java. */
    static Map<AiProvider, String> read(String json) {
        Map<AiProvider, String> out = new EnumMap<>(AiProvider.class);
        if (json == null || json.isEmpty()) return out;
        try {
            JSONObject o = new JSONObject(json);
            for (Iterator<String> names = o.keys(); names.hasNext(); ) {
                String key = o.optString(names.next(), "").trim();
                AiProvider p = AiProvider.strongDetect(key);
                if (p != null && AiKeys.problem(key, p) == null) out.put(p, key);
            }
        } catch (JSONException e) { ErrorLog.ignored("PageKeys.read", null); } // not the page's list. Its message quotes the text, keys included: never logged
        return out;
    }

    /** What {@link #READ} gave. Main thread; while the page's keys stay the same, nothing is encrypted or decrypted. */
    static void fromPage(Context c, String result) {
        if (result == null || result.equals("null")) return; // the page's storage is blocked
        try {
            JSONArray r = new JSONArray(result);
            GeminiClient.syncFromPage(c, r.getString(0));
            String list = r.getString(1);
            if (!AiKeys.fingerprint(list).equals(prefs(c).getString(SEEN, ""))) new Thread(() -> keep(c, list), "page-keys").start();
        } catch (JSONException e) { ErrorLog.ignored("PageKeys.fromPage", null); } // without the message, as above
    }

    /** Copies the page's keys, and forgets a copy whose key is gone from the page (never a key that was pasted in setup). */
    private static synchronized void keep(Context c, String list) {
        Map<AiProvider, String> page = read(list), copied = marks(prefs(c).getString(COPIED, ""));
        for (Map.Entry<AiProvider, String> k : page.entrySet()) {
            if (k.getValue().equals(GeminiClient.keyFor(c, k.getKey()))) continue; // the phone has this very key
            GeminiClient.rememberKeyFor(c, k.getKey(), k.getValue());
            copied.put(k.getKey(), AiKeys.fingerprint(k.getValue()));
        }
        SharedPreferences.Editor e = prefs(c).edit();
        for (Iterator<Map.Entry<AiProvider, String>> i = copied.entrySet().iterator(); i.hasNext(); ) {
            Map.Entry<AiProvider, String> k = i.next();
            if (page.containsKey(k.getKey())) continue;
            if (k.getValue().equals(AiKeys.fingerprint(GeminiClient.keyFor(c, k.getKey())))) e.remove(GeminiClient.KEY_ENC + "_" + k.getKey());
            i.remove();
        }
        e.putString(SEEN, AiKeys.fingerprint(list)).putString(COPIED, words(copied)).apply();
        NextKey.startOver();
        // The key in use was removed on the page, but others are saved on the phone: the first of them takes over.
        if (!GeminiClient.hasKey(c)) for (AiProvider p : AiVoice.ORDER) if (GeminiClient.hasKeyFor(c, p) && AiProvider.switchTo(c, p)) break;
    }

    /** The page's keys were deleted after a removal in setup ({@link #CLEAR}). */
    static void cleared(Context c) {
        GeminiClient.pageKeyRemoved(c);
        prefs(c).edit().remove(SEEN).remove(COPIED).apply();
    }

    static Map<AiProvider, String> marks(String words) {
        Map<AiProvider, String> out = new EnumMap<>(AiProvider.class);
        for (String w : words.split(" ")) {
            String[] m = w.split(":", 2);
            AiProvider p = AiProvider.byId(m[0]);
            if (p != null && m.length == 2) out.put(p, m[1]);
        }
        return out;
    }

    static String words(Map<AiProvider, String> marks) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<AiProvider, String> m : marks.entrySet()) b.append(b.length() == 0 ? "" : " ").append(m.getKey()).append(':').append(m.getValue());
        return b.toString();
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(GeminiClient.PREFS, Context.MODE_PRIVATE); }
}
