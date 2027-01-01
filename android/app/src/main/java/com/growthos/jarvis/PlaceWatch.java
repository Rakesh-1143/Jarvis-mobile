package com.growthos.jarvis;

import android.Manifest;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.json.JSONObject;

/**
 * Notices that the phone reached (or left) a place a reminder waits for. Light on the battery: with no such reminder nothing runs at
 * all. Otherwise an alarm takes one quick look (Wi-Fi and mobile towers, not GPS), says when the next look is worth it ({@link
 * Places#untilNext}) and ends. GPS is used only when that look is too rough to tell, for at most 20 seconds. Where the phone is isn't
 * sent anywhere, logged or kept; only the saved places are.
 */
public final class PlaceWatch extends BroadcastReceiver {
    static final String ACTION_LOOK = "com.growthos.jarvis.PLACE_LOOK";
    private static final int REQUEST = 8140;
    private static final long QUICK_MS = 10_000L, GPS_MS = 20_000L, EXACT_MS = 12_000L, GPS_AGAIN_MS = 5 * 60_000L, RECENT_MS = 40_000L, OLD_MS = 10 * 60_000L;
    /** Rougher than this can't tell whether the phone is at a place. */
    private static final float ROUGH = 120f;

    /** The last look, to tell whether the phone moves. Main thread only; lost when the app ends, which only makes the next look sooner. */
    private static Location last;
    private static int still;
    private static long gpsFailedAt = -GPS_AGAIN_MS;
    private static boolean looking;

    @Override public void onReceive(Context c, Intent i) {
        if (i == null || !ACTION_LOOK.equals(i.getAction())) return;
        final PendingResult r = goAsync();
        look(c.getApplicationContext(), () -> { if (r != null) r.finish(); });
    }

    // ---------- what it needs ----------
    /** Exact location, also while Jarvis isn't on the screen ("Allow all the time"). */
    static boolean allowed(Context c) { return precise(c) && (Build.VERSION.SDK_INT < 29 || Extras.has(c, Manifest.permission.ACCESS_BACKGROUND_LOCATION)); }
    static boolean precise(Context c) { return Extras.has(c, Manifest.permission.ACCESS_FINE_LOCATION); }
    /** The phone's own location switch. */
    static boolean switchedOn(Context c) {
        LocationManager lm = manager(c);
        return lm != null && (Build.VERSION.SDK_INT >= 28 ? lm.isLocationEnabled() : lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) || lm.isProviderEnabled(LocationManager.GPS_PROVIDER));
    }
    private static LocationManager manager(Context c) { return (LocationManager) c.getSystemService(Context.LOCATION_SERVICE); }

    // ---------- the alarm ----------
    /** After a change (a new reminder, a saved place, a restart, the permission): looks soon, or stops when nothing waits. */
    static void start(Context c) { plan(c, 1_000L); }

    /** The looks go on: after a force stop, or when the location was taken away and allowed again. Asked now and then by what runs anyway. */
    static void ensure(Context c) {
        try { if (!looking && System.currentTimeMillis() > Places.nextLook(c) + 2 * 60_000L && allowed(c) && Places.waiting(Places.reminders(c), Places.places(c))) start(c); }
        catch (RuntimeException e) { ErrorLog.ignored("PlaceWatch.ensure", e); }
    }

    private static void plan(Context c, long delay) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent p = PendingIntent.getBroadcast(c, REQUEST, new Intent(c, PlaceWatch.class).setAction(ACTION_LOOK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        List<JSONObject> rs = Places.reminders(c), ps = Places.places(c);
        if (!Places.waiting(rs, ps) || !allowed(c) || delay < 0) { am.cancel(p); Places.nextLook(c, 0); return; }
        if (Places.later(rs, ps, System.currentTimeMillis())) delay = Places.LATEST_MS; // all for tomorrow: only where he is meanwhile
        long at = System.currentTimeMillis() + delay;
        Places.nextLook(c, at);
        // Close by, a minute matters; farther away Android may put it together with other wake-ups.
        try { if (delay <= 3 * 60_000L && AutomationStore.canExact(c)) { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p); return; } }
        catch (SecurityException e) { ErrorLog.ignored("PlaceWatch.plan", e); }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
    }

    /** One look, then the next alarm. done always runs, within about half a minute. */
    static void look(Context c, Runnable done) {
        if (looking || !allowed(c) || !Places.waiting(Places.reminders(c), Places.places(c))) { if (!looking) plan(c, -1); done.run(); return; }
        looking = true;
        plan(c, Places.LATEST_MS); // if the app ends in the middle of this look, there is another one
        final PowerManager.WakeLock awake = awake(c);
        where(c, false, fix -> {
            try { if (fix == null) { still++; plan(c, switchedOn(c) ? 5 * 60_000L : Places.LATEST_MS); } else seen(c, fix); }
            catch (RuntimeException e) { ErrorLog.ignored("PlaceWatch.look", e); plan(c, Places.LATEST_MS); }
            looking = false;
            if (awake != null && awake.isHeld()) awake.release();
            done.run();
        });
    }

    private static PowerManager.WakeLock awake(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        if (pm == null) return null;
        PowerManager.WakeLock w = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kalki:place");
        w.acquire(QUICK_MS + GPS_MS + 5_000L);
        return w;
    }

    private static void seen(Context c, Location at) {
        long now = System.currentTimeMillis();
        still = last != null && at.distanceTo(last) < 60 + Math.max(at.getAccuracy(), last.getAccuracy()) ? still + 1 : 0;
        last = at;
        List<JSONObject> due = Places.look(c, at.getLatitude(), at.getLongitude(), at.getAccuracy(), now);
        if (!due.isEmpty()) tell(c, due);
        plan(c, Places.untilNext(Places.gap(Places.reminders(c), Places.places(c), at.getLatitude(), at.getLongitude()), still));
    }

    /** A notification for each, as any reminder's, and said aloud when Jarvis is listening and it won't disturb. */
    static void tell(Context c, List<JSONObject> due) {
        for (JSONObject r : due) ReminderReceiver.show(c, r.optString("id"), r.optString("text"), " (" + Places.at(r) + ")");
        if (WakeWordService.running && DailyBriefing.quietToSpeak(c)) WakeWordService.announce(Places.spoken(due));
    }

    // ---------- where the phone is ----------
    /** Where the phone is, or null. exact = GPS too (the owner saves this place). The answer comes on the main thread. */
    static void where(Context c, boolean exact, Consumer<Location> then) {
        LocationManager lm = manager(c);
        if (lm == null || !precise(c)) { then.accept(null); return; }
        Location known = exact ? null : recent(lm, RECENT_MS);
        if (known != null) { then.accept(known); return; }
        List<String> quick = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 31 && on(lm, LocationManager.FUSED_PROVIDER)) quick.add(LocationManager.FUSED_PROVIDER);
        if (on(lm, LocationManager.NETWORK_PROVIDER)) quick.add(LocationManager.NETWORK_PROVIDER);
        boolean gps = on(lm, LocationManager.GPS_PROVIDER);
        if (exact) { if (gps) quick.add(LocationManager.GPS_PROVIDER); new Fix(lm, 25f, then).start(quick, EXACT_MS); return; }
        new Fix(lm, ROUGH, found -> {
            Location rough = found;
            long now = SystemClock.elapsedRealtime();
            if (rough == null) rough = recent(lm, OLD_MS); // with "Hey Jarvis" off Android gives the background a new one only now and then
            final Location one = rough;
            if (one != null && !unclear(c, one) || !gps || now - gpsFailedAt < GPS_AGAIN_MS) { then.accept(one); return; }
            List<String> only = new ArrayList<>(); only.add(LocationManager.GPS_PROVIDER);
            new Fix(lm, 60f, sharp -> {
                if (sharp == null) gpsFailedAt = now; // indoors: not again for a while
                then.accept(sharp != null ? sharp : one);
            }).start(only, GPS_MS);
        }).start(quick, QUICK_MS);
    }

    /** The look is too rough to tell, and the phone may be at a place a reminder waits for, or seems to have left one. */
    private static boolean unclear(Context c, Location at) {
        if (at.getAccuracy() <= ROUGH) return false;
        for (JSONObject r : Places.reminders(c)) if (Places.THERE.equals(r.optString("seen"))) return true;
        double gap = Places.gap(Places.reminders(c), Places.places(c), at.getLatitude(), at.getLongitude());
        return gap >= 0 && gap <= at.getAccuracy() + Places.LEFT;
    }

    private static boolean on(LocationManager lm, String provider) {
        try { return lm.getAllProviders().contains(provider) && lm.isProviderEnabled(provider); } catch (RuntimeException e) { ErrorLog.ignored("PlaceWatch.on", e); return false; }
    }

    /** One that another app (Maps, a cab app) asked for a moment ago costs nothing. */
    private static Location recent(LocationManager lm, long within) {
        Location best = null;
        try {
            for (String p : lm.getAllProviders()) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && l.hasAccuracy() && l.getAccuracy() <= 60 && age(l) < within && (best == null || age(l) < age(best))) best = l;
            }
        } catch (RuntimeException e) { ErrorLog.ignored("PlaceWatch.recent", e); }
        return best;
    }
    private static long age(Location l) { return Math.max(0, (SystemClock.elapsedRealtimeNanos() - l.getElapsedRealtimeNanos()) / 1_000_000L); }

    /** Listens until a location is good enough or the time is up, then gives the best one and stops at once. */
    private static final class Fix implements LocationListener {
        private final LocationManager lm; private final float enough; private final Consumer<Location> then;
        private final Handler main = new Handler(Looper.getMainLooper());
        private Location best; private boolean over;
        Fix(LocationManager lm, float enough, Consumer<Location> then) { this.lm = lm; this.enough = enough; this.then = then; }

        void start(List<String> providers, long ms) {
            boolean asked = false;
            for (String p : providers) try { lm.requestLocationUpdates(p, 0L, 0f, this, Looper.getMainLooper()); asked = true; } catch (RuntimeException e) { ErrorLog.ignored("PlaceWatch.start", e); }
            main.postDelayed(this::end, asked ? ms : 0);
            main.postDelayed(() -> { if (best != null && best.getAccuracy() <= 2 * enough) end(); }, ms / 3); // good enough, and nobody waits longer than needed
        }
        @Override public void onLocationChanged(Location l) {
            if (over || l == null || age(l) > 2 * RECENT_MS) return;
            if (best == null || !l.hasAccuracy() || l.getAccuracy() <= best.getAccuracy()) best = l;
            if (best.getAccuracy() <= enough) end();
        }
        private void end() {
            if (over) return;
            over = true;
            main.removeCallbacksAndMessages(null);
            lm.removeUpdates(this);
            then.accept(best);
        }
        // Android 10 and older call these; without them the app would stop there.
        @Override public void onStatusChanged(String provider, int status, Bundle extras) { }
        @Override public void onProviderEnabled(String provider) { }
        @Override public void onProviderDisabled(String provider) { }
    }
}
