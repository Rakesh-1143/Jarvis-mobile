package com.growthos.jarvis;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The places the owner saved ("this is home") and the reminders tied to them ("remind me to buy milk when I reach the shop").
 * Both stay in the app's private files on this phone. {@link PlaceWatch} looks where the phone is, {@link PlaceJobs} talks.
 *
 * A place: name, lat, lon, r (metres around it that count as being there).
 * A reminder: id, text, place, out (on leaving), every (each time), createdAt, after (not before this time, "tomorrow"), seen
 * ("there" or "away": where the phone was at the last look; it goes off only when that changes).
 * Everything but the storage is plain Java (unit-tested).
 */
final class Places {
    private Places() { }

    private static final String PREFS = "kalki_places", PLACES = "places", REMINDERS = "reminders";
    static final int MAX_PLACES = 30, MAX_REMINDERS = 30;
    static final String THERE = "there", AWAY = "away";
    /** Metres around a saved place that count as being there, and how much farther away counts as having left. */
    static final int NEAR = 150, NEAR_MAX = 300, LEFT = 80;
    /** A first look this long after the reminder was made no longer tells where it was made. */
    static final long FRESH_MS = 30 * 60_000L;
    /** Looks rougher than this one after the other before they count as having left: one bad mobile tower is not a trip. */
    private static final int ROUGH = 250, ROUGH_LOOKS = 3;

    // ---------- storage ----------
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    private static List<JSONObject> load(Context c, String key) {
        List<JSONObject> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString(key, "[]"));
            for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i) != null) out.add(a.optJSONObject(i));
        } catch (JSONException e) { ErrorLog.ignored("Places.load", e); }
        return out;
    }
    private static void store(Context c, String key, List<JSONObject> all) {
        JSONArray a = new JSONArray();
        for (JSONObject o : all) a.put(o);
        prefs(c).edit().putString(key, a.toString()).apply();
    }

    /** When the next look is due, 0 for none. */
    static long nextLook(Context c) { return prefs(c).getLong("next", 0); }
    static void nextLook(Context c, long at) { prefs(c).edit().putLong("next", at).apply(); }

    static synchronized List<JSONObject> places(Context c) { return load(c, PLACES); }
    static synchronized List<JSONObject> reminders(Context c) { return load(c, REMINDERS); }
    static JSONObject place(Context c, String name) { return named(places(c), name); }

    /** Saves the place, over one with the same name. The reminders for it start again from "not looked yet". False when there are too many. */
    static synchronized boolean savePlace(Context c, String name, double lat, double lon, float accuracy) throws JSONException {
        List<JSONObject> all = places(c);
        JSONObject old = named(all, name);
        if (old == null && all.size() >= MAX_PLACES) return false;
        if (old != null) all.remove(old);
        all.add(new JSONObject().put("name", name).put("lat", lat).put("lon", lon).put("r", radius(accuracy)));
        store(c, PLACES, all);
        List<JSONObject> rs = reminders(c);
        for (JSONObject r : rs) if (name.equals(r.optString("place"))) {
            r.remove("seen");
            if (old != null) r.put("since", System.currentTimeMillis()); // moved by address, maybe while he is there: only the next arrival counts
        }
        store(c, REMINDERS, rs);
        return true;
    }

    /** Forgets the place and the reminders for it. */
    static synchronized void forget(Context c, String name) {
        List<JSONObject> all = places(c), rs = reminders(c);
        all.removeIf(o -> name.equals(o.optString("name")));
        rs.removeIf(o -> name.equals(o.optString("place")));
        store(c, PLACES, all); store(c, REMINDERS, rs);
    }

    static synchronized void put(Context c, JSONObject r) {
        List<JSONObject> rs = reminders(c);
        rs.removeIf(o -> o.optString("id").equals(r.optString("id")));
        rs.add(r); store(c, REMINDERS, rs);
    }
    static synchronized void remove(Context c, String id) {
        List<JSONObject> rs = reminders(c);
        rs.removeIf(o -> o.optString("id").equals(id));
        store(c, REMINDERS, rs);
    }

    /** Where the phone is now: gives the reminders that go off, keeps the others' state, and drops those that were for once. */
    static synchronized List<JSONObject> look(Context c, double lat, double lon, float accuracy, long now) {
        List<JSONObject> due = new ArrayList<>(), rs = reminders(c), ps = places(c), keep = new ArrayList<>();
        for (JSONObject r : rs) {
            JSONObject p = named(ps, r.optString("place"));
            boolean rings = p != null && step(r, sure(r, side(metres(lat, lon, p.optDouble("lat"), p.optDouble("lon")), accuracy, p.optInt("r", NEAR)), accuracy), now);
            if (rings) due.add(r);
            if (!rings || r.optBoolean("every")) keep.add(r);
        }
        store(c, REMINDERS, keep);
        return due;
    }

    // ---------- plain Java ----------
    static JSONObject named(List<JSONObject> all, String name) {
        for (JSONObject o : all) if (o.optString("name").equals(name)) return o;
        return null;
    }

    static int radius(float accuracy) { return (int) Math.max(NEAR, Math.min(NEAR_MAX, accuracy * 1.5f)); }

    /** Metres between two points on the earth. */
    static double metres(double lat1, double lon1, double lat2, double lon2) {
        double a = Math.toRadians(lat1), b = Math.toRadians(lat2), s = Math.sin((b - a) / 2), t = Math.sin(Math.toRadians(lon2 - lon1) / 2);
        return 2 * 6_371_000d * Math.asin(Math.min(1, Math.sqrt(s * s + Math.cos(a) * Math.cos(b) * t * t)));
    }

    /** {@link #THERE}, {@link #AWAY}, or "" when a look this rough can't tell. */
    static String side(double metres, float accuracy, int r) {
        if (metres <= r + Math.min(accuracy, 50) && accuracy <= 250) return THERE;
        return metres - accuracy > r + LEFT ? AWAY : "";
    }

    /** The side, or "" for a rough look that says he left: only the third in a row is believed. */
    static String sure(JSONObject r, String side, float accuracy) {
        boolean doubt = AWAY.equals(side) && accuracy > ROUGH && THERE.equals(r.optString("seen"));
        int n = doubt ? r.optInt("rough") + 1 : 0;
        try { if (doubt && n < ROUGH_LOOKS) { r.put("rough", n); return ""; } r.remove("rough"); } catch (JSONException e) { ErrorLog.ignored("Places.sure", e); }
        return side;
    }

    /** Keeps what was seen in {@code r}; true when it goes off now. */
    static boolean step(JSONObject r, String side, long now) {
        if (side.isEmpty()) return false;
        String was = r.optString("seen"), want = r.optBoolean("out") ? AWAY : THERE;
        long after = r.optLong("after");
        try { r.put("seen", side); } catch (JSONException e) { ErrorLog.ignored("Places.step", e); }
        if (now < after || !side.equals(want)) return false;
        // Never looked before: one made a while ago was made somewhere else ("when I reach home" said on the road, with no signal).
        return was.isEmpty() ? after == 0 && now - r.optLong("since", r.optLong("createdAt")) > FRESH_MS : !was.equals(side);
    }

    private static final int NO_HURRY = 7000;

    /** Metres from here to where the next reminder could go off (0 = at its edge now), or -1 when none is waiting for a known place. */
    static double gap(List<JSONObject> reminders, List<JSONObject> places, double lat, double lon) {
        double best = -1;
        for (JSONObject r : reminders) {
            JSONObject p = named(places, r.optString("place"));
            if (p == null) continue;
            double edge = Math.abs(metres(lat, lon, p.optDouble("lat"), p.optDouble("lon")) - p.optInt("r", NEAR));
            // At home with "when I reach home": he has to leave first, so there is no hurry.
            if (r.optString("seen").equals(r.optBoolean("out") ? AWAY : THERE)) edge += NO_HURRY;
            if (best < 0 || edge < best) best = edge;
        }
        return best;
    }

    static final long SOONEST_MS = 60_000L, LATEST_MS = 15 * 60_000L;

    /**
     * How long until the next look: far away it is rare (nobody is 20 km further in two minutes), close by it is every minute while
     * the phone moves. A phone that lies still for some looks is looked at less often, never so rarely that a drive there is missed by much.
     */
    static long untilNext(double gap, int still) {
        if (gap < 0) return -1;
        long ms = (long) (gap / (still > 0 ? 12 : 25) * 1000);
        long least = still == 0 ? SOONEST_MS : still < 4 ? 2 * SOONEST_MS : 4 * SOONEST_MS;
        return Math.max(least, Math.min(LATEST_MS, ms));
    }

    /** True when some reminder waits for a place that is known (else nothing is ever looked up). */
    static boolean waiting(List<JSONObject> reminders, List<JSONObject> places) {
        for (JSONObject r : reminders) if (named(places, r.optString("place")) != null) return true;
        return false;
    }

    /** True when all of them are for tomorrow and where he is now is known: nothing can go off yet. */
    static boolean later(List<JSONObject> reminders, List<JSONObject> places, long now) {
        boolean any = false;
        for (JSONObject r : reminders) if (named(places, r.optString("place")) != null) {
            if (r.optLong("after") <= now || r.optString("seen").isEmpty()) return false;
            any = true;
        }
        return any;
    }

    private static final Pattern TOMORROW = Pattern.compile("^(?:tomorrow|kal|repu)\\s+(?:to\\s+)?|\\s+(?:tomorrow|kal|repu)$");

    /** A reminder from {@link PlaceReminder}'s words; "call ravi tomorrow" waits for tomorrow. */
    static JSONObject reminder(String id, String place, String text, boolean out, boolean every, long now) throws JSONException {
        JSONObject r = new JSONObject().put("id", id).put("place", place).put("out", out).put("every", every).put("createdAt", now);
        String rest = TOMORROW.matcher(text).replaceFirst("").trim();
        if (!rest.equals(text) && rest.length() > 1) {
            Calendar c = Calendar.getInstance(); c.setTimeInMillis(now);
            c.add(Calendar.DAY_OF_YEAR, 1); c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
            return r.put("text", rest).put("after", c.getTimeInMillis());
        }
        return r.put("text", text);
    }

    static boolean same(JSONObject a, JSONObject b) {
        return a.optString("text").equalsIgnoreCase(b.optString("text")) && a.optString("place").equals(b.optString("place"))
                && a.optBoolean("out") == b.optBoolean("out") && a.optBoolean("every") == b.optBoolean("every");
    }

    /** "when you reach the shop", "every time you leave office", "the next time you reach home from tomorrow". */
    static String when(JSONObject r, long now) {
        return (r.optBoolean("every") ? "every time you " : "when you ") + (r.optBoolean("out") ? "leave " : "reach ") + PlaceReminder.the(r.optString("place"))
                + (r.optLong("after") > now ? " from tomorrow" : "");
    }

    /** "to buy milk when you reach the shop". */
    static String line(JSONObject r, long now) { return Reminders.about(r.optString("text")) + " " + when(r, now); }

    /** What is said (and shown) on arrival: "Boss, you're at the shop. Reminder: buy milk. Also: call Ravi." */
    static String spoken(List<JSONObject> due) {
        StringBuilder b = new StringBuilder();
        String last = null;
        for (JSONObject r : due) {
            String at = at(r);
            if (!at.equals(last)) b.append(b.length() == 0 ? "Boss, " : " And ").append(at).append(". Reminder: ");
            else b.append(" Also: ");
            b.append(r.optString("text")).append('.');
            last = at;
        }
        return b.toString();
    }

    /** "you're at the shop", "you've left office". */
    static String at(JSONObject r) { return (r.optBoolean("out") ? "you've left " : "you're at ") + PlaceReminder.the(r.optString("place")); }

    /** The place reminders with every word of the request, in their text or as their place ("the shop reminder"). */
    static List<JSONObject> fit(List<JSONObject> all, String words) {
        List<JSONObject> out = new ArrayList<>();
        for (JSONObject r : all) if (Reminders.matches(r.optString("text"), words)) out.add(r);
        if (out.isEmpty()) for (JSONObject r : all) if (Reminders.matches(r.optString("text") + " " + r.optString("place"), words)) out.add(r);
        return out;
    }

    /** "3 place reminders: to buy milk when you reach the shop; …", or "" for none. */
    static String list(List<JSONObject> all, long now) {
        if (all.isEmpty()) return "";
        StringBuilder b = new StringBuilder(all.size() == 1 ? "1 reminder for a place: " : all.size() + " reminders for places: ");
        for (int i = 0; i < Math.min(5, all.size()); i++) b.append(i == 0 ? "" : ", ").append(line(all.get(i), now));
        return b.append(all.size() > 5 ? ", and " + (all.size() - 5) + " more." : ".").toString();
    }

    /** "home, office and the shop". */
    static String names(List<JSONObject> places) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < places.size(); i++) b.append(i == 0 ? "" : i == places.size() - 1 ? " and " : ", ").append(PlaceReminder.the(places.get(i).optString("name")));
        return b.toString();
    }
}
