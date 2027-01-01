package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.KeyguardManager;
import android.app.NotificationManager;
import android.app.UiAutomation;
import android.content.Context;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.After;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.FixMethodOrder;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.MethodSorters;

/**
 * The plan of the day when the owner wakes up: the virtual phone is really locked and unlocked, and Jarvis must tell the day by
 * itself once each morning, not when it was told to stop, and only on the screen when the sound is off. The web is {@link FakeWeb}.
 */
@RunWith(AndroidJUnit4.class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public class MorningBriefOnPhoneTest {
    private static final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static final List<String> spoken = Collections.synchronizedList(new ArrayList<>());
    private static final String PIN = "1357"; // the script clears it too, should the test be cut off
    private static final LocalDateTime SEVEN = LocalDateTime.of(2027, 3, 1, 7, 0);
    private static final String PLACE = "{\"results\":[{\"name\":\"Hyderabad\",\"latitude\":17.38,\"longitude\":78.46}]}";
    private static final String RAIN = "{\"current\":{\"temperature_2m\":24.2,\"apparent_temperature\":25,\"weather_code\":3,\"relative_humidity_2m\":80},"
            + "\"daily\":{\"weather_code\":[61,2],\"temperature_2m_max\":[29,30],\"temperature_2m_min\":[21,20],\"precipitation_probability_max\":[80,10]}}";

    private static String shell(String cmd) {
        StringBuilder b = new StringBuilder();
        try (android.os.ParcelFileDescriptor out = InstrumentationRegistry.getInstrumentation().getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).executeShellCommand(cmd);
             java.io.InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(out)) {
            byte[] buf = new byte[4096]; int n;
            while ((n = in.read(buf)) >= 0) b.append(new String(buf, 0, n));
        } catch (java.io.IOException e) { ErrorLog.ignored("MorningBriefOnPhoneTest.shell", e); }
        return b.toString();
    }

    private static void report(String line) {
        android.util.Log.i("jarvis-e2e", line);
        Bundle b = new Bundle();
        b.putString("jarvis-e2e", line);
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
    }

    private interface Check { boolean ok(); }

    private static boolean until(long ms, Check c) {
        long end = SystemClock.elapsedRealtime() + ms;
        while (!c.ok()) { if (SystemClock.elapsedRealtime() > end) return false; SystemClock.sleep(100); }
        return true;
    }

    @BeforeClass public static void startJarvis() throws Exception {
        FakeWeb.install();
        FakeWeb.all(FakeWeb.Site.unreachable());
        FakeWeb.site("geocoding-api.open-meteo.com", FakeWeb.Site.ok(PLACE));
        FakeWeb.site("api.open-meteo.com", FakeWeb.Site.ok(RAIN));
        GeminiClient.removeKeyInSetup(ctx);
        WakeWordService.prefs(ctx).edit().putBoolean(WakeWordService.KEY_ENABLED, true).putLong(WakeWordService.KEY_PAUSED_UNTIL, System.currentTimeMillis() + 3600_000L).commit();
        WakeWordService.start(ctx, null);
        until(15_000, () -> WakeWordService.running() != null && WakeWordService.running);
        shell("locksettings set-pin " + PIN); // the virtual phone has no lock of its own
        shell("settings put secure lock_screen_lock_after_timeout 0");
        TestHooks.said = spoken::add;
        TestHooks.answer = () -> Collections.singletonList("no");
        Map<String, List<String>> lists = Lists.load(ctx);
        lists.put("to-do", new ArrayList<>(Collections.singletonList("pay the milkman")));
        Lists.save(ctx, lists);
    }

    @AfterClass public static void stopJarvis() throws Exception {
        TestHooks.said = null; TestHooks.answer = null; TestHooks.morning = null;
        DailyBriefing.cancel(ctx);
        Map<String, List<String>> lists = Lists.load(ctx);
        lists.remove("to-do");
        Lists.save(ctx, lists);
        WakeWordService.setEnabled(ctx, false);
        unlock();
        shell("locksettings clear --old " + PIN);
        shell("input keyevent KEYCODE_HOME");
    }

    @Before public void ready() {
        Assume.assumeTrue("the Jarvis service didn't start on this phone", WakeWordService.running() != null && WakeWordService.running);
        ((AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE)).setRingerMode(AudioManager.RINGER_MODE_NORMAL);
        ((NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(DailyBriefing.NOTIFICATION_ID);
    }

    @After public void quiet() { until(60_000, () -> WakeWordService.running().mode != WakeWordService.Mode.RESPONDING); }

    private static void lock() {
        shell("input keyevent KEYCODE_SLEEP");
        KeyguardManager km = (KeyguardManager) ctx.getSystemService(Context.KEYGUARD_SERVICE);
        assertTrue("the virtual phone did not lock", until(10_000, km::isKeyguardLocked));
        SystemClock.sleep(500);
        spoken.clear();
    }

    private static void unlock() {
        KeyguardManager km = (KeyguardManager) ctx.getSystemService(Context.KEYGUARD_SERVICE);
        shell("input keyevent KEYCODE_WAKEUP");
        for (int i = 0; i < 4 && km.isKeyguardLocked(); i++) { // the PIN page comes up slowly now and then
            shell("wm dismiss-keyguard");
            SystemClock.sleep(1_500);
            shell("input text " + PIN);
            shell("input keyevent KEYCODE_ENTER");
            until(3_000, () -> !km.isKeyguardLocked());
        }
        assertFalse("the virtual phone did not unlock", km.isKeyguardLocked());
    }

    private static String said() { return String.join(" | ", new ArrayList<>(spoken)); }

    /** Waits for the day to be told, and for the end of it. */
    private static String told() {
        long start = SystemClock.elapsedRealtime();
        until(25_000, () -> said().contains("milkman"));
        String all = said();
        report((all.contains("milkman") ? "PASS " : "FAIL ") + "unlocked: said \"" + all + "\" after " + (SystemClock.elapsedRealtime() - start) / 100 / 10.0 + " s");
        until(60_000, () -> WakeWordService.running().mode != WakeWordService.Mode.RESPONDING);
        return all;
    }

    private static void nothing(String why) {
        SystemClock.sleep(6_000);
        report((said().contains("milkman") ? "FAIL " : "PASS ") + why + ": said \"" + said() + "\"");
        assertFalse(why, said().contains("milkman"));
    }

    private static String hear(String sentence) {
        WakeWordService s = WakeWordService.running();
        spoken.clear();
        s.main.post(() -> {
            s.mode = WakeWordService.Mode.RESPONDING;
            s.sessionListen = false; s.softWake = false;
            s.session.end();
            s.pending.clear();
            s.turn++;
            s.main.removeCallbacks(s.watchdog);
            s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
            s.talk.handleCommand(Collections.singletonList(sentence));
        });
        SystemClock.sleep(300);
        until(60_000, () -> s.mode != WakeWordService.Mode.RESPONDING);
        report("NOTE \"" + sentence + "\" said \"" + said() + "\"");
        return said();
    }

    @Test public void a_theFirstUnlockTellsTheDay() {
        TestHooks.morning = SEVEN;
        lock();
        unlock();
        String day = told();
        assertTrue(day, day.contains("pay the milkman"));
        assertTrue(day, day.contains("Take an umbrella."));
        assertTrue(day, day.contains("stop the morning brief"));
        lock();
        unlock();
        nothing("a second unlock on the same morning");
    }

    @Test public void b_notAtNightOrBeforeTheAlarm() {
        TestHooks.morning = SEVEN.plusDays(1).withHour(3);
        lock();
        unlock();
        nothing("an unlock at 3 in the night");
        TestHooks.morning = SEVEN.plusDays(1).withHour(15);
        lock();
        unlock();
        nothing("an unlock in the afternoon");
    }

    @Test public void c_stoppedAndAskedForAgain() {
        assertTrue(hear("stop the morning brief").contains("no more daily briefings"));
        TestHooks.morning = SEVEN.plusDays(2);
        lock();
        unlock();
        nothing("after \"stop the morning brief\"");
        assertTrue(hear("tell me my plan when i wake up").contains("When you wake up"));
        lock();
        unlock();
        String day = told();
        assertTrue(day, day.contains("pay the milkman"));
        assertFalse("told only the first time: " + day, day.contains("stop the morning brief"));
    }

    @Test public void d_onlyShownWithTheSoundOff() {
        TestHooks.morning = SEVEN.plusDays(3);
        ((AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE)).setRingerMode(AudioManager.RINGER_MODE_VIBRATE);
        lock();
        unlock();
        assertTrue("the day is not on the screen", until(25_000, () -> shown().contains("milkman")));
        nothing("with the sound off");
        ((AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE)).setRingerMode(AudioManager.RINGER_MODE_NORMAL);
        lock();
        unlock();
        assertTrue("told once the sound is on", told().contains("milkman"));
    }

    private static String shown() {
        for (StatusBarNotification n : ((NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE)).getActiveNotifications())
            if (n.getId() == DailyBriefing.NOTIFICATION_ID) return String.valueOf(n.getNotification().extras.getCharSequence(android.app.Notification.EXTRA_TEXT));
        return "";
    }

    @Test public void e_aTimedOneOnTheLockedPhoneIsToldAtTheUnlock() {
        TestHooks.morning = SEVEN.plusDays(4);
        assertTrue(hear("tell me my plan every morning at 7").contains("7 AM") || said().contains("7:00 AM"));
        assertEquals("07:00", AutomationStore.find(ctx, DailyBriefing.ID).optString(ClockTimes.CLOCK));
        lock();
        unlock();
        nothing("before the set time");
        lock();
        DailyBriefing.fire(ctx, null); // what ReminderReceiver does at 7
        assertTrue("the briefing is not on the screen", until(25_000, () -> shown().contains("milkman")));
        nothing("while the phone is locked");
        unlock();
        assertTrue(told().contains("milkman"));
    }
}
