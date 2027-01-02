package com.growthos.jarvis;

import static org.junit.Assert.assertTrue;

import android.app.UiAutomation;
import android.content.ComponentName;
import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.FixMethodOrder;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.MethodSorters;

import java.util.function.BooleanSupplier;

/**
 * How long Jarvis takes from the end of the spoken words to its answer or action, on a (virtual) phone, through the real
 * listening code with {@link PretendRecognizer} as the phone's recognizer. Runs alone in a fresh process, so the first
 * command is the first one after Jarvis starts. The numbers go to the test log as "jarvis-perf" lines:
 * NAME_ms from the last word to the answer, NAME_think_ms the part of it after the recognizer handed the words over.
 */
@RunWith(AndroidJUnit4.class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public class SpeedOnPhoneTest {
    private static final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static volatile long heardAt, firstSaidAt, lastSaidAt;
    private static volatile int saidCount;
    private static volatile String lastSaid = "";
    private static final String DEFAULT_RECOGNIZER = "voice_recognition_service";
    /** The phone's default recognizer before the test ("null" when there was none), put back after it. */
    private static String phonesRecognizer;

    private static final VoiceBus.Listener listener = new VoiceBus.Listener() {
        @Override public void onHeard(String text) { if (heardAt == 0) heardAt = SystemClock.elapsedRealtime(); }
    };

    private static UiAutomation ua() {
        return InstrumentationRegistry.getInstrumentation().getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
    }

    /** Runs a shell command to its end and returns what it printed. */
    private static String shell(String cmd) {
        java.io.ByteArrayOutputStream printed = new java.io.ByteArrayOutputStream();
        try (android.os.ParcelFileDescriptor out = ua().executeShellCommand(cmd);
             java.io.InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(out)) {
            byte[] buf = new byte[4096];
            for (int n = in.read(buf); n >= 0; n = in.read(buf)) printed.write(buf, 0, n);
        } catch (java.io.IOException e) { ErrorLog.ignored("SpeedOnPhoneTest.shell", e); }
        return printed.toString().trim();
    }

    private static void report(String key, long value) {
        Bundle b = new Bundle();
        b.putString("jarvis-perf", key + "=" + value);
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
    }

    private static boolean until(BooleanSupplier ok, long ms) {
        long end = SystemClock.elapsedRealtime() + ms;
        while (SystemClock.elapsedRealtime() < end) { if (ok.getAsBoolean()) return true; SystemClock.sleep(10); }
        return ok.getAsBoolean();
    }

    @BeforeClass public static void startJarvis() {
        for (int i = 0; i < 3 && !until(WhatsAppSender::running, i == 0 ? 3_000 : 12_000); i++) { // starting a test closes the app, and Android then switches Jarvis control off
            shell("settings put secure enabled_accessibility_services null");
            SystemClock.sleep(1000);
            shell("settings put secure enabled_accessibility_services " + ctx.getPackageName() + "/" + WhatsAppSender.class.getName());
            shell("settings put secure accessibility_enabled 1");
        }
        assertTrue("Jarvis control didn't start", until(WhatsAppSender::running, 20_000));
        ComponentName pretend = new ComponentName(InstrumentationRegistry.getInstrumentation().getContext().getPackageName(), PretendRecognizer.class.getName());
        // From Android 15 on, only the phone's default recognizer and those that came with the phone may use the microphone in the background.
        phonesRecognizer = shell("settings get secure " + DEFAULT_RECOGNIZER);
        shell("settings put secure " + DEFAULT_RECOGNIZER + " " + pretend.flattenToString());
        JarvisRecognitionService.worked(pretend);
        QuickRecognizers.forget();
        // The service runs with its own microphone listening paused, so only the pretend recognizer hears anything.
        WakeWordService.prefs(ctx).edit().putBoolean(WakeWordService.KEY_ENABLED, true)
                .putLong(WakeWordService.KEY_PAUSED_UNTIL, System.currentTimeMillis() + 3600_000L).commit();
        WakeWordService.start(ctx, null);
        assertTrue("the Jarvis service didn't start", until(() -> WakeWordService.running() != null && WakeWordService.running, 15_000));
        VoiceBus.addListener(listener);
        TestHooks.said = text -> { lastSaid = text; lastSaidAt = SystemClock.elapsedRealtime(); if (firstSaidAt == 0) firstSaidAt = lastSaidAt; saidCount++; };
        SystemClock.sleep(8000); // nobody speaks in the first seconds; whatever Jarvis prepares at its start is done by now
    }

    @AfterClass public static void stopJarvis() {
        TestHooks.said = null;
        VoiceBus.removeListener(listener);
        shell("settings delete global " + PretendRecognizer.KEY);
        if (phonesRecognizer != null) shell(phonesRecognizer.isEmpty() || phonesRecognizer.equals("null") ? "settings delete secure " + DEFAULT_RECOGNIZER
                : "settings put secure " + DEFAULT_RECOGNIZER + " " + phonesRecognizer);
        WakeWordService.setEnabled(ctx, false);
        shell("input keyevent KEYCODE_HOME");
    }

    /** Says words to Jarvis and waits for done; returns the moment the last word ended. */
    private static long say(String name, String words, BooleanSupplier done) {
        WakeWordService s = WakeWordService.running();
        assertTrue("Jarvis is still busy before " + name, until(() -> s.mode != WakeWordService.Mode.RESPONDING, 20_000));
        SystemClock.sleep(500);
        heardAt = firstSaidAt = lastSaidAt = 0; saidCount = 0; lastSaid = "";
        long end = SystemClock.elapsedRealtime() + 2500;
        shell("settings put global " + PretendRecognizer.KEY + " " + end + "|" + words.replace(' ', '_')); // no quotes here: a space would end the value
        assertTrue(WakeWordService.start(ctx, WakeWordService.ACTION_LISTEN_NOW));
        if (!until(done, 25_000)) throw new AssertionError(name + ": no answer; said: " + lastSaid + "; did: " + s.lastResult + "; mode " + s.mode + "; steps left " + s.pending.size() + "; log: "
                + WakeWordService.prefs(ctx).getString(WakeWordService.KEY_COMMAND_LOG, "").replace('\n', '/'));
        return end;
    }

    private static void answered(String name, String words) {
        long end = say(name, words, () -> firstSaidAt != 0);
        assertTrue(name + ": nothing was heard, but Jarvis said: " + lastSaid, heardAt != 0);
        report(name + "_ms", firstSaidAt - end);
        report(name + "_think_ms", firstSaidAt - heardAt);
    }

    @Test public void a_firstCommandAfterStart() { answered("speed_first_command", "what time is it"); }

    @Test public void b_laterCommands() {
        answered("speed_time", "what time is it");
        answered("speed_torch", "turn on the torch");
        answered("speed_volume", "volume full karo");
        answered("speed_battery", "battery kitna hai");
        answered("speed_wifi_words", "is the wifi on");
    }

    @Test public void c_twoThingsInOneSentence() {
        long end = say("speed_two_steps", "turn off the torch and set the volume to 50 percent", () -> saidCount >= 2);
        report("speed_two_steps_ms", lastSaidAt - end);
    }

    @Test public void d_openAnAppThenUseIt() {
        long end = say("speed_open_then_scroll", "open settings and scroll down", () -> lastSaid.startsWith("Done"));
        report("speed_open_then_scroll_ms", lastSaidAt - end); // both done; the wait for the app and for the page to rest is in it
    }

    /** The plan of the day is read from the phone and said at once; what the phone knows is no slower for "search …". */
    @Test public void e_planAndSearch() {
        answered("speed_plan", "what is my plan for today");
        answered("speed_plan_tomorrow", "what is my plan for tomorrow");
        answered("speed_search_known", "search what is the capital of japan");
        answered("speed_question_known", "what is the capital of france");
    }
}
