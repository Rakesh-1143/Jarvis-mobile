package com.growthos.jarvis;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The owner's smart lights, plugs and fans, kept on this phone only, and the keys for Home Assistant and Atomberg (encrypted with
 * {@link KeySafe}). The list is also held in memory, because every sentence is checked against it ({@link HomeWords}); it is empty
 * until the owner adds something, and then nothing anywhere in Jarvis is understood differently.
 */
final class HomeStore {
    private HomeStore() { }

    private static final String PREFS = "jarvis_smart_home", DEVICES = "devices", SECRET = "secret_";
    private static final int MOST = 200;
    private static final KeySafe SAFE = new KeySafe("jarvis_smart_home");
    private static volatile List<HomeDevice> saved = Collections.emptyList();
    private static volatile boolean loaded;

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    /** What is known now, without touching the phone's storage. */
    static List<HomeDevice> saved() { return saved; }

    /** From now on these are the devices (without writing them down). */
    static void know(List<HomeDevice> devices) { saved = Collections.unmodifiableList(devices); loaded = true; }

    /** Reads the list once after Jarvis starts. */
    static List<HomeDevice> load(Context c) {
        if (loaded) return saved;
        synchronized (HomeStore.class) {
            if (loaded) return saved;
            List<HomeDevice> out = new ArrayList<>();
            try {
                JSONArray a = new JSONArray(prefs(c).getString(DEVICES, "[]"));
                for (int i = 0; i < a.length() && i < MOST; i++) { JSONObject o = a.optJSONObject(i); if (o != null) out.add(HomeDevice.from(o)); }
            } catch (Exception e) { ErrorLog.ignored("HomeStore.load", e); }
            know(out);
            return saved;
        }
    }

    static synchronized void save(Context c, List<HomeDevice> devices) {
        List<HomeDevice> keep = new ArrayList<>(devices.subList(0, Math.min(MOST, devices.size())));
        JSONArray a = new JSONArray();
        try { for (HomeDevice d : keep) a.put(d.json()); } catch (Exception e) { ErrorLog.ignored("HomeStore.save", e); return; }
        prefs(c).edit().putString(DEVICES, a.toString()).apply();
        know(keep);
    }

    /** Puts d in the place of the same device. */
    static synchronized void change(Context c, HomeDevice d) {
        List<HomeDevice> now = new ArrayList<>(load(c));
        for (int i = 0; i < now.size(); i++) if (now.get(i).same(d)) { now.set(i, d); save(c, now); return; }
    }

    static synchronized void remove(Context c, HomeDevice d) {
        List<HomeDevice> now = new ArrayList<>(load(c));
        if (now.removeIf(x -> x.same(d))) save(c, now);
    }

    /** A service was disconnected: its devices go too. */
    static synchronized void removeBrand(Context c, String brand) {
        List<HomeDevice> now = new ArrayList<>(load(c));
        if (now.removeIf(x -> x.brand.equals(brand))) save(c, now);
    }

    static String secret(Context c, String name) {
        String enc = prefs(c).getString(SECRET + name, "");
        if (enc.isEmpty()) return "";
        try { return SAFE.decrypt(enc); } catch (Exception e) { ErrorLog.ignored("HomeStore.secret", e); return ""; }
    }

    /** False when this phone can't encrypt it: then it is not written down. Empty text deletes it. */
    static boolean secret(Context c, String name, String value) {
        if (value.isEmpty()) { prefs(c).edit().remove(SECRET + name).apply(); return true; }
        String enc = SAFE.sealed(value);
        if (enc == null) return false;
        prefs(c).edit().putString(SECRET + name, enc).apply();
        return true;
    }
}
