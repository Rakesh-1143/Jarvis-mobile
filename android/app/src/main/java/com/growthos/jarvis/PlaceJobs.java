package com.growthos.jarvis;

import android.content.Intent;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Carries out what {@link PlaceReminder} understood: "remind me to buy milk when I reach the shop", "this is home", "save office at
 * cyber towers Hyderabad", "what places do you know", "forget the gym". Main thread only.
 */
final class PlaceJobs {
    private PlaceJobs() { }

    /** A reminder made this shortly before "this is home" was made right there: it waits for the next time. */
    static final long JUST_MADE_MS = 30 * 60_000L;
    private static final String TRY_AGAIN = "Boss, I couldn't save that.";

    static void run(WakeWordService s, String heard, String payload, Runnable done) {
        String[] p = PlaceReminder.parts(payload);
        if (p.length == 5 && p[0].equals("do")) { s.remember(heard, "a job at a place: only reminders"); s.say(PlaceReminder.words(p[3], p[4]), done); return; }
        if (p.length == 5 && p[0].equals("add")) { add(s, heard, p, done); return; }
        if (s.phoneLocked()) { s.remember(heard, "places: phone locked"); s.say("Boss, please unlock your phone first. I don't do that on the lock screen.", done); return; }
        if (p[0].equals("save") && p.length > 1) here(s, heard, p[1], done);
        else if (p[0].equals("saveat") && p.length > 2) at(s, heard, p[1], p[2], false, done);
        else if (p[0].equals("forget") && p.length > 1) forget(s, heard, p[1], done);
        else list(s, heard, done);
    }

    // ---------- "remind me to buy milk when I reach the shop" ----------
    private static void add(WakeWordService s, String heard, String[] p, Runnable done) {
        long now = System.currentTimeMillis();
        List<JSONObject> all = Places.reminders(s);
        JSONObject r;
        boolean there = false;
        try {
            r = Places.reminder("place-" + now, p[3], ScreenReminder.words(s, p[4]), p[1].equals("out"), p[2].equals("every"), now);
            for (JSONObject o : all) if (Places.same(o, r)) there = true;
            if (!there && all.size() >= Places.MAX_REMINDERS) { s.say("Boss, you already have " + Places.MAX_REMINDERS + " reminders for places. Delete one first.", done); return; }
            if (!there) Places.put(s, r);
        } catch (JSONException e) { s.remember(heard, "place reminder not saved: " + e); s.say("Boss, I couldn't set that reminder.", done); return; }
        s.remember(heard, "place reminder: " + p[3]);
        String said = (there ? "Boss, that one is already set. " : "Okay Boss, ") + "I'll remind you " + Places.line(r, now) + ".";
        if (Places.place(s, p[3]) != null) { PlaceWatch.start(s); sayAndAllow(s, said, done); return; }
        // A place with a name of its own can be looked up; "the shop" could be any shop.
        if (!s.phoneLocked() && !PlaceReminder.the(p[3]).startsWith("the ") && !p[3].matches("home|office|.*'s .*") && Geocoder.isPresent()) { at(s, heard, p[3], p[3], true, done); return; }
        sayAndAllow(s, unknown(said, p[3]), done);
    }

    /** Plain Java (unit-tested). */
    static String unknown(String said, String place) {
        String the = PlaceReminder.the(place);
        return said + " I don't know where " + the + " is yet. When you're there, say: this is " + the + ".";
    }

    /** Says it, and opens Android's question when the location isn't allowed yet. */
    private static void sayAndAllow(WakeWordService s, String said, Runnable done) {
        if (!PlaceWatch.allowed(s)) {
            if (s.phoneLocked()) { s.say(said + " I need your location for that. Unlock your phone and allow it in Jarvis setup.", done); return; }
            s.say(said + " I need your location for that. Allow it, and then choose: Allow all the time.", () -> { ask(s); done.run(); });
        } else if (!PlaceWatch.switchedOn(s)) s.say(said + " Your phone's location is off, so turn it on first. Say: turn on location.", done);
        else s.say(said, done);
    }
    private static void ask(WakeWordService s) { AppOpener.open(s, new Intent(s, PlaceAccessActivity.class)); }

    // ---------- "this is home" ----------
    private static void here(WakeWordService s, String heard, String place, Runnable done) {
        String the = PlaceReminder.the(place);
        if (!PlaceWatch.allowed(s)) { s.remember(heard, "save a place: location not allowed"); s.say("Boss, I need your location for that. Allow it, choose Allow all the time, and then say again: this is " + the + ".", () -> { ask(s); done.run(); }); return; }
        if (!PlaceWatch.switchedOn(s)) { s.remember(heard, "save a place: location is off"); s.say("Boss, your phone's location is off. Say: turn on location. Then tell me again.", done); return; }
        final int turn = s.turn;
        PlaceWatch.where(s, true, fix -> {
            if (s.turn != turn || s.stopping) return; // the owner went on to something else
            if (fix == null || fix.getAccuracy() > 200) { s.remember(heard, "save a place: no good location"); s.say("Boss, I can't tell exactly where you are right now. Go near a window or outside and say it again.", done); return; }
            JSONObject old = Places.place(s, place);
            if (old != null && Places.metres(fix.getLatitude(), fix.getLongitude(), old.optDouble("lat"), old.optDouble("lon")) > 500) {
                s.say("Boss, I know " + the + " somewhere else. Should I change it to here?", () -> s.listen(r -> {
                    if (yes(r)) keep(s, heard, place, fix, done);
                    else { s.remember(heard, "place kept as it was"); s.say("Okay Boss, I kept it.", done); }
                }));
                return;
            }
            keep(s, heard, place, fix, done);
        });
    }

    private static void keep(WakeWordService s, String heard, String place, Location fix, Runnable done) {
        long now = System.currentTimeMillis();
        List<JSONObject> due = new ArrayList<>();
        int waiting = 0;
        try {
            boolean known = Places.place(s, place) != null;
            if (!Places.savePlace(s, place, fix.getLatitude(), fix.getLongitude(), fix.getAccuracy())) { s.say("Boss, I already know " + Places.MAX_PLACES + " places. Forget one first.", done); return; }
            for (JSONObject r : Places.reminders(s)) if (place.equals(r.optString("place"))) {
                if (!known && tellNow(r, now)) { due.add(r); if (!r.optBoolean("every")) { Places.remove(s, r.optString("id")); continue; } }
                else waiting++;
                Places.put(s, r.put("seen", Places.THERE)); // he stands there: the next time counts
            }
        } catch (JSONException e) { s.remember(heard, "place not saved: " + e); s.say(TRY_AGAIN, done); return; }
        PlaceWatch.start(s);
        s.remember(heard, "place saved: " + place);
        sayAndAllow(s, saved(place, due, waiting), done);
    }

    /** A reminder for a place only now known, made a while ago somewhere else, is due here. Plain Java (unit-tested). */
    static boolean tellNow(JSONObject r, long now) { return !r.optBoolean("out") && now >= r.optLong("after") && now - r.optLong("createdAt") > JUST_MADE_MS; }

    /** Plain Java (unit-tested). */
    static String saved(String place, List<JSONObject> due, int waiting) {
        StringBuilder b = new StringBuilder("Saved, Boss. Now I know " + PlaceReminder.the(place) + ".");
        for (int i = 0; i < due.size(); i++) b.append(i == 0 ? " You wanted a reminder here: " : " Also: ").append(due.get(i).optString("text")).append('.');
        if (waiting > 0) b.append(waiting == 1 ? " Your reminder comes the next time." : " Your " + waiting + " reminders come the next time.");
        return b.toString();
    }

    // ---------- "save office at cyber towers Hyderabad" ----------
    /** Looks the address up and asks before it is kept. forReminder: a reminder was just made for it, which stays either way. */
    private static void at(WakeWordService s, String heard, String place, String address, boolean forReminder, Runnable done) {
        final int turn = s.turn;
        final Location near = forReminder || PlaceWatch.precise(s) ? lastKnown(s) : null;
        new Thread(() -> {
            Address hit = find(s, address, near);
            s.main.post(() -> {
                if (s.turn != turn || s.stopping) return;
                String the = PlaceReminder.the(place);
                if (hit == null) {
                    s.remember(heard, "address not found");
                    String said = "I don't know where " + the + " is" + (forReminder ? " yet" : "") + ". When you're there, say: this is " + the + ".";
                    sayAndAllow(s, forReminder ? "Okay Boss, I've kept the reminder, but " + said : "Boss, I couldn't find that address. " + said, done);
                    return;
                }
                s.say("Boss, I found " + words(hit.getAddressLine(0), address) + ". Is that " + (forReminder ? "the place" : the) + "?", () -> s.listen(r -> {
                    if (!yes(r)) { s.remember(heard, "address not taken"); s.say("Okay Boss. " + (forReminder ? "I've kept the reminder. " : "") + "When you're there, say: this is " + the + ".", done); return; }
                    try {
                        if (!Places.savePlace(s, place, hit.getLatitude(), hit.getLongitude(), Places.NEAR)) { s.say("Boss, I already know " + Places.MAX_PLACES + " places. Forget one first.", done); return; }
                    } catch (JSONException e) { s.remember(heard, "place not saved: " + e); s.say(TRY_AGAIN, done); return; }
                    PlaceWatch.start(s);
                    s.remember(heard, "place saved: " + place);
                    sayAndAllow(s, forReminder ? "Okay Boss, I'll remind you there." : "Saved, Boss. Now I know " + the + ".", done);
                }));
                GeminiClient.noteSpoken("Boss, I found it. Is that the place?"); // the address itself is not for the AI
            });
        }, "place-address").start();
    }

    private static Location lastKnown(WakeWordService s) {
        try {
            android.location.LocationManager lm = (android.location.LocationManager) s.getSystemService(android.content.Context.LOCATION_SERVICE);
            Location best = null;
            if (lm != null && PlaceWatch.precise(s)) for (String p : lm.getAllProviders()) { Location l = lm.getLastKnownLocation(p); if (l != null && (best == null || l.getTime() > best.getTime())) best = l; }
            return best;
        } catch (RuntimeException e) { ErrorLog.ignored("PlaceJobs.lastKnown", e); return null; }
    }

    /** The phone's own address search (Google's on most phones): the hit nearest to here, or the first. Not on the main thread. */
    private static Address find(WakeWordService s, String address, Location near) {
        if (!Geocoder.isPresent()) return null;
        try {
            Geocoder g = new Geocoder(s, Locale.ENGLISH);
            List<Address> hits = near == null ? null : g.getFromLocationName(address, 3, near.getLatitude() - 0.6, near.getLongitude() - 0.6, near.getLatitude() + 0.6, near.getLongitude() + 0.6);
            if (hits == null || hits.isEmpty()) hits = g.getFromLocationName(address, 3);
            Address best = null; double far = 0;
            for (Address a : hits == null ? new ArrayList<Address>() : hits) {
                if (!a.hasLatitude() || !a.hasLongitude()) continue;
                double d = near == null ? 0 : Places.metres(near.getLatitude(), near.getLongitude(), a.getLatitude(), a.getLongitude());
                if (best == null || d < far) { best = a; far = d; }
            }
            return best;
        } catch (java.io.IOException | RuntimeException e) { ErrorLog.ignored("PlaceJobs.find", e); return null; }
    }

    /** An address short enough to listen to: its first four parts, without the PIN code. Plain Java (unit-tested). */
    static String words(String line, String asked) {
        if (line == null || line.trim().isEmpty()) return asked;
        StringBuilder b = new StringBuilder();
        int n = 0;
        for (String part : line.split(",")) {
            String p = part.replaceAll("\\b\\d{6}\\b", "").trim();
            if (p.isEmpty() || p.equalsIgnoreCase("india") || p.matches("[A-Z0-9]{4}\\+[A-Z0-9]{2,3}.*")) continue;
            if (n++ == 4) break;
            b.append(b.length() == 0 ? "" : ", ").append(p);
        }
        return b.length() == 0 ? asked : b.toString();
    }

    // ---------- "what places do you know", "forget the gym" ----------
    private static void list(WakeWordService s, String heard, Runnable done) {
        List<JSONObject> ps = Places.places(s), rs = Places.reminders(s);
        s.remember(heard, "listed " + ps.size() + " places");
        s.say(listed(ps, rs, System.currentTimeMillis()), done);
    }

    /** Plain Java (unit-tested). */
    static String listed(List<JSONObject> ps, List<JSONObject> rs, long now) {
        if (ps.isEmpty() && rs.isEmpty()) return "Boss, I don't know any places yet. When you're at home, say: this is home.";
        return "Boss, " + (ps.isEmpty() ? "I don't know any places yet." : "I know " + Places.names(ps) + ".") + (rs.isEmpty() ? "" : " You have " + Places.list(rs, now));
    }

    private static void forget(WakeWordService s, String heard, String place, Runnable done) {
        String the = PlaceReminder.the(place);
        int n = 0;
        for (JSONObject r : Places.reminders(s)) if (place.equals(r.optString("place"))) n++;
        if (Places.place(s, place) == null && n == 0) { s.remember(heard, "no such place"); s.say("Boss, I don't know " + the + " as a place.", done); return; }
        if (n == 0) { Places.forget(s, place); PlaceWatch.start(s); s.remember(heard, "place forgotten"); s.say("Done, Boss. I've forgotten where " + the + " is.", done); return; }
        s.say("Forget " + the + " and " + (n == 1 ? "the reminder" : "the " + n + " reminders") + " for it, Boss?", () -> s.listen(r -> {
            if (!yes(r)) { s.remember(heard, "place kept"); s.say("Okay Boss, I kept it.", done); return; }
            Places.forget(s, place); PlaceWatch.start(s);
            s.remember(heard, "place forgotten");
            s.say("Done, Boss. I've forgotten it.", done);
        }));
    }

    // ---------- "what are my reminders", "delete the milk reminder" ----------
    /** The sentence about place reminders for "what are my reminders", or "". */
    static String also(WakeWordService s) { return Places.list(Places.reminders(s), System.currentTimeMillis()); }

    /** "delete the milk reminder" when no timed reminder fits: true when this answered it. */
    static boolean delete(WakeWordService s, String heard, String words, Runnable done) {
        List<JSONObject> hits = Places.fit(Places.reminders(s), words);
        if (hits.isEmpty()) return false;
        long now = System.currentTimeMillis();
        if (hits.size() == 1) { gone(s, heard, hits, "Deleted your reminder " + Places.line(hits.get(0), now) + ", Boss.", done); return true; }
        s.say("Delete all " + hits.size() + ", Boss? You have " + Places.list(hits, now), () -> s.listen(r -> {
            if (yes(r)) gone(s, heard, hits, "Deleted all " + hits.size() + " reminders, Boss.", done);
            else { s.remember(heard, "reminders kept"); s.say("Okay Boss, I kept them.", done); }
        }));
        return true;
    }

    static void gone(WakeWordService s, String heard, List<JSONObject> hits, String said, Runnable done) {
        for (JSONObject o : hits) Places.remove(s, o.optString("id"));
        PlaceWatch.start(s);
        s.remember(heard, "deleted " + hits.size() + " place reminders");
        s.say(said, done);
    }

    private static boolean yes(List<String> said) {
        for (String g : said) if (g != null && VoiceCommand.isYes(g)) return true;
        return false;
    }
}
