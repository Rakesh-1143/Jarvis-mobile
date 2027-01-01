package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.UiAutomation;
import android.content.Context;
import android.location.Criteria;
import android.location.Location;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * "Remind me to call mom when I reach home" from the words to the arrival: a made-up location moves the phone about, Jarvis's own alarm
 * looks where it is, the notification comes, Jarvis says it, and nothing keeps running afterwards.
 */
@RunWith(AndroidJUnit4.class)
public class PlacesOnPhoneTest {
    private static final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static final List<String> spoken = Collections.synchronizedList(new ArrayList<>());
    private static final String[] PROVIDERS = {LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER};
    private static final double LAT = 17.4400, LON = 78.3900;
    private static volatile double metresNorth;
    private static volatile boolean moving = true;
    private static final LocationManager lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);

    private static String shell(String cmd) {
        StringBuilder b = new StringBuilder();
        try (java.io.InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(ua().executeShellCommand(cmd))) {
            byte[] buf = new byte[4096]; int n;
            while ((n = in.read(buf)) >= 0) b.append(new String(buf, 0, n));
        } catch (java.io.IOException e) { ErrorLog.ignored("PlacesOnPhoneTest.shell", e); }
        return b.toString();
    }
    private static UiAutomation ua() { return InstrumentationRegistry.getInstrumentation().getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES); }
    private static void report(String line) {
        android.util.Log.i("jarvis-e2e", line);
        Bundle b = new Bundle(); b.putString("jarvis-e2e", line);
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
    }

    @BeforeClass public static void start() {
        for (String p : new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_BACKGROUND_LOCATION})
            ua().grantRuntimePermission(ctx.getPackageName(), p);
        shell("settings put secure location_mode 3");
        shell("appops set " + ctx.getPackageName() + " android:mock_location allow");
        clear();
        for (String p : PROVIDERS) {
            lm.addTestProvider(p, false, false, false, false, true, true, true, Criteria.POWER_LOW, Criteria.ACCURACY_FINE);
            lm.setTestProviderEnabled(p, true);
        }
        new Thread(() -> { while (moving) { put(); SystemClock.sleep(500); } }, "made-up-location").start();
        WakeWordService.prefs(ctx).edit().putBoolean(WakeWordService.KEY_ENABLED, true).putLong(WakeWordService.KEY_PAUSED_UNTIL, System.currentTimeMillis() + 3600_000L).commit();
        WakeWordService.start(ctx, null);
        until(15000, () -> WakeWordService.running() != null && WakeWordService.running);
        TestHooks.said = spoken::add;
        TestHooks.noted = spoken::add;
        TestHooks.answer = () -> Collections.singletonList("yes");
    }

    @AfterClass public static void stop() {
        TestHooks.said = null; TestHooks.noted = null; TestHooks.answer = null;
        moving = false; SystemClock.sleep(700);
        for (String p : PROVIDERS) try { lm.removeTestProvider(p); } catch (RuntimeException e) { ErrorLog.ignored("PlacesOnPhoneTest.stop", e); }
        clear();
        WakeWordService.setEnabled(ctx, false);
    }

    private static void clear() {
        for (org.json.JSONObject r : Places.reminders(ctx)) Places.remove(ctx, r.optString("id"));
        for (org.json.JSONObject p : Places.places(ctx)) Places.forget(ctx, p.optString("name"));
        PlaceWatch.start(ctx);
    }

    private static void put() {
        for (String p : PROVIDERS) {
            Location l = new Location(p);
            l.setLatitude(LAT + metresNorth / 111_195d); l.setLongitude(LON); l.setAccuracy(12f);
            l.setTime(System.currentTimeMillis()); l.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
            try { lm.setTestProviderLocation(p, l); } catch (RuntimeException e) { ErrorLog.ignored("PlacesOnPhoneTest.put", e); }
        }
    }
    private static void go(double metres) { metresNorth = metres; SystemClock.sleep(1500); }

    private interface Check { boolean ok(); }
    private static boolean until(long ms, Check c) {
        long end = SystemClock.elapsedRealtime() + ms;
        while (SystemClock.elapsedRealtime() < end) { if (c.ok()) return true; SystemClock.sleep(200); }
        return c.ok();
    }

    private static String say(String sentence) {
        WakeWordService s = WakeWordService.running();
        spoken.clear();
        s.main.post(() -> {
            s.mode = WakeWordService.Mode.RESPONDING; s.sessionListen = false; s.softWake = false;
            s.pending.clear(); s.turn++; s.lastResult = "";
            s.main.removeCallbacks(s.watchdog); s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
            s.talk.handleCommand(Collections.singletonList(sentence));
        });
        SystemClock.sleep(300);
        until(35000, () -> s.mode != WakeWordService.Mode.RESPONDING);
        SystemClock.sleep(300);
        String all = String.join(" | ", new ArrayList<>(spoken));
        report("\"" + sentence + "\": " + all);
        return all;
    }

    private static void says(String sentence, String words) { String said = say(sentence); assertTrue("\"" + sentence + "\": " + said + "; did: " + WakeWordService.running().lastResult, said.contains(words)); }

    private static String shown(String text) {
        for (StatusBarNotification n : ((NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE)).getActiveNotifications()) {
            CharSequence t = n.getNotification().extras.getCharSequence(Notification.EXTRA_TEXT);
            if (t != null && t.toString().startsWith(text)) return t.toString();
        }
        return null;
    }
    private static String seen(String place) {
        for (org.json.JSONObject r : Places.reminders(ctx)) if (place.equals(r.optString("place"))) return r.optString("seen");
        return "gone";
    }

    @Test public void heIsRemindedWhenHeGetsHome() {
        Assume.assumeTrue("the Jarvis service didn't start on this phone", WakeWordService.running() != null && WakeWordService.running);
        assertTrue(PlaceWatch.allowed(ctx));
        // Without a reminder nothing is looked up.
        go(0);
        says("this is home", "Now I know home");
        assertNotNull(Places.place(ctx, "home"));
        assertEquals("nothing to wait for", "gone", seen("home"));

        go(3000);
        assertEquals("Okay Boss, I'll remind you to call mom when you reach home.", say("remind me to call mom when I reach home"));
        assertTrue("its own alarm looked and saw he is away: " + seen("home"), until(30000, () -> Places.AWAY.equals(seen("home"))));
        says("what are my reminders", "to call mom when you reach home");
        assertEquals("nothing yet", null, shown("call mom"));

        go(20);
        spoken.clear();
        long from = SystemClock.elapsedRealtime();
        PlaceWatch.start(ctx); // the next look now, not in two minutes
        assertTrue("the notification", until(30000, () -> shown("call mom") != null));
        report("PASS reminded " + (SystemClock.elapsedRealtime() - from) + " ms after the look was due: " + shown("call mom"));
        assertEquals("call mom (you're at home)", shown("call mom"));
        boolean aloud = until(25000, () -> String.join(" ", new ArrayList<>(spoken)).contains("you're at home. Reminder: call mom"));
        WakeWordService w = WakeWordService.running();
        if (!aloud && !w.ttsReady && !JarvisVoice.on(w)) report("SKIP said aloud: this virtual phone has no voice of its own (Android 12 and newer ones have)");
        else assertTrue("said aloud; fine to speak now: " + DailyBriefing.quietToSpeak(ctx) + ", phone voice ready: " + w.ttsReady + ", own voice: " + JarvisVoice.on(w) + ", talking: " + JarvisVoice.talking() + ", mode: " + w.mode
                + ", stopped after: " + (w.speech.stoppedAt >= from) + ", said: " + spoken + ", log: " + shell("logcat -d -t 40 -s JarvisWake"), aloud);
        assertEquals("only once", "gone", seen("home"));
        SystemClock.sleep(1500);
        assertFalse("no more looks", Places.waiting(Places.reminders(ctx), Places.places(ctx)));
    }

    @Test public void leavingAndAPlaceHeHasNotShownYet() {
        Assume.assumeTrue("the Jarvis service didn't start on this phone", WakeWordService.running() != null && WakeWordService.running);
        go(0);
        says("this is my office", "Now I know office");
        says("when I leave office remind me to take the charger", "to take the charger when you leave office");
        assertTrue(until(30000, () -> Places.THERE.equals(seen("office"))));
        go(900);
        PlaceWatch.start(ctx);
        assertTrue(until(30000, () -> shown("take the charger") != null));
        assertEquals("take the charger (you've left office)", shown("take the charger"));

        says("remind me to buy milk when I reach the shop", "say: this is the shop");
        says("what places do you know", "office");
        says("delete the milk reminder", "Deleted your reminder to buy milk");
        assertEquals("gone", seen("shop"));
        says("forget where my office is", "forgotten");
        assertEquals(null, Places.place(ctx, "office"));
    }
}
