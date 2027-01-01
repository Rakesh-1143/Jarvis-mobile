package com.growthos.jarvis;

import static org.junit.Assert.assertTrue;

import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.FixMethodOrder;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.MethodSorters;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The whole spoken-command path on a (virtual) phone, in real apps: each sentence goes to Conversation.handleCommand,
 * the same entry the microphone's words take after speech-to-text, inside the real Jarvis service (started with its
 * microphone paused). What Jarvis says is caught by TestHooks.said; when Jarvis asks "Tap Send, Boss?", TestHooks.answer
 * gives the owner's "yes". Cases whose app the phone lacks are skipped and logged, never failed.
 */
@RunWith(AndroidJUnit4.class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public class SpokenCommandsOnPhoneTest {
    private static final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static final String testPkg = InstrumentationRegistry.getInstrumentation().getContext().getPackageName();
    private static final List<String> spoken = Collections.synchronizedList(new ArrayList<>());
    private static volatile String reply = "no"; // the owner's answer when Jarvis listens (never the microphone here)
    private final List<String> failures = new ArrayList<>();

    private static UiAutomation ua() {
        return InstrumentationRegistry.getInstrumentation().getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
    }

    private static String shell(String cmd) {
        StringBuilder b = new StringBuilder();
        try (android.os.ParcelFileDescriptor out = ua().executeShellCommand(cmd);
             java.io.InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(out)) {
            byte[] buf = new byte[4096]; int n;
            while ((n = in.read(buf)) >= 0) b.append(new String(buf, 0, n));
        } catch (java.io.IOException e) { ErrorLog.ignored("SpokenCommandsOnPhoneTest.shell", e); }
        return b.toString();
    }

    private static void report(String line) {
        android.util.Log.i("jarvis-e2e", line);
        Bundle b = new Bundle();
        b.putString("jarvis-e2e", line);
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
    }

    private static String front() {
        AccessibilityNodeInfo r = ua().getRootInActiveWindow();
        return r == null || r.getPackageName() == null ? "" : r.getPackageName().toString();
    }

    private static boolean frontIs(String pkg, long ms) {
        long end = SystemClock.elapsedRealtime() + ms;
        while (SystemClock.elapsedRealtime() < end) { if (pkg.equals(front())) return true; SystemClock.sleep(250); }
        return false;
    }

    private static boolean seen(String words, long ms) {
        long end = SystemClock.elapsedRealtime() + ms;
        while (SystemClock.elapsedRealtime() < end) { if (WhatsAppSender.peek(words) != null) return true; SystemClock.sleep(250); }
        return false;
    }

    /** The test screen shows exactly this text. */
    private static boolean shows(String text, long ms) {
        long end = SystemClock.elapsedRealtime() + ms;
        while (SystemClock.elapsedRealtime() < end) {
            AccessibilityNodeInfo r = ua().getRootInActiveWindow();
            if (r != null) for (AccessibilityNodeInfo n : r.findAccessibilityNodeInfosByText(text))
                if (n.getText() != null && n.getText().toString().equals(text)) return true;
            SystemClock.sleep(200);
        }
        return false;
    }

    private static String systemApp(Intent i) {
        android.content.pm.ResolveInfo r = ctx.getPackageManager().resolveActivity(i, 0);
        return r == null || r.activityInfo == null || "android".equals(r.activityInfo.packageName) ? null : r.activityInfo.packageName;
    }

    @BeforeClass public static void startJarvis() {
        if (!WhatsAppSender.running()) {
            String svc = ctx.getPackageName() + "/" + WhatsAppSender.class.getName();
            shell("settings put secure enabled_accessibility_services null");
            SystemClock.sleep(1000);
            shell("settings put secure enabled_accessibility_services " + svc);
            shell("settings put secure accessibility_enabled 1");
        }
        long end = SystemClock.elapsedRealtime() + 20000;
        while (!WhatsAppSender.running() && SystemClock.elapsedRealtime() < end) SystemClock.sleep(250);
        // Listening on, but paused: the service runs (as after "Hey Jarvis") with the microphone off between commands.
        WakeWordService.prefs(ctx).edit().putBoolean(WakeWordService.KEY_ENABLED, true)
                .putLong(WakeWordService.KEY_PAUSED_UNTIL, System.currentTimeMillis() + 3600_000L).commit();
        WakeWordService.start(ctx, null);
        end = SystemClock.elapsedRealtime() + 15000;
        while ((WakeWordService.running() == null || !WakeWordService.running) && SystemClock.elapsedRealtime() < end) SystemClock.sleep(250);
        TestHooks.said = spoken::add;
        TestHooks.answer = () -> Collections.singletonList(reply);
    }

    @AfterClass public static void stopJarvis() {
        TestHooks.said = null;
        TestHooks.answer = null;
        WakeWordService.setEnabled(ctx, false);
        shell("svc wifi enable");
        shell("input keyevent KEYCODE_HOME");
    }

    private void needJarvis() {
        Assume.assumeTrue("Jarvis control didn't start on this phone", WhatsAppSender.running());
        Assume.assumeTrue("the Jarvis service didn't start on this phone", WakeWordService.running() != null && WakeWordService.running);
    }

    /** What one spoken sentence did: what Jarvis said, and the line it wrote to its log. */
    private static final class Turn {
        final String said, did; final boolean ended;
        Turn(String said, String did, boolean ended) { this.said = said; this.did = did; this.ended = ended; }
        @Override public String toString() { return "said \"" + said + "\", did \"" + did + "\"" + (ended ? "" : " (still running)"); }
    }

    /** Says the sentence the way the microphone hands it over, and waits for Jarvis to finish its turn. */
    private static Turn say(String sentence, long ms) {
        WakeWordService s = WakeWordService.running();
        spoken.clear();
        s.main.post(() -> {
            s.mode = WakeWordService.Mode.RESPONDING;
            s.sessionListen = false; s.softWake = false;
            s.pending.clear();
            s.turn++;
            s.lastResult = "";
            s.main.removeCallbacks(s.watchdog);
            s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
            s.talk.handleCommand(Collections.singletonList(sentence));
        });
        SystemClock.sleep(300);
        long end = SystemClock.elapsedRealtime() + ms;
        while (s.mode == WakeWordService.Mode.RESPONDING && SystemClock.elapsedRealtime() < end) SystemClock.sleep(200);
        boolean ended = s.mode != WakeWordService.Mode.RESPONDING;
        SystemClock.sleep(600); // an app opened after speaking needs a moment
        Turn t = new Turn(String.join(" | ", new ArrayList<>(spoken)), s.lastResult, ended);
        report("\"" + sentence + "\": " + t);
        return t;
    }

    private void check(String sentence, boolean ok, String why) {
        report((ok ? "PASS " : "FAIL ") + sentence + (ok ? "" : ": " + why));
        if (!ok) failures.add(sentence + ": " + why);
    }

    private void skip(String sentence, String why) { report("SKIP " + sentence + ": " + why); }

    private void done() { assertTrue(failures.size() + " spoken command(s) failed:\n" + String.join("\n", failures), failures.isEmpty()); }

    private static void home() { shell("input keyevent KEYCODE_HOME"); SystemClock.sleep(800); }

    private static String low(String s) { return s.toLowerCase(Locale.ROOT); }

    // ---------- Settings, Clock, Calculator: real apps ----------

    @Test public void a_settingsByVoice() {
        needJarvis();
        String settings = systemApp(new Intent(android.provider.Settings.ACTION_SETTINGS));
        Assume.assumeTrue("no Settings app", settings != null);
        home();
        Turn t = say("open settings", 10000);
        check("open settings", frontIs(settings, 8000), "in front: " + front() + "; " + t);

        t = say("scroll down", 8000);
        check("scroll down", t.did.startsWith("scrolled"), t.toString());
        say("scroll up", 8000);

        t = say("click on network and internet", 15000);
        check("click on network and internet", seen("airplane mode", 8000), "the Network & internet page didn't open; " + t + "; screen: " + WhatsAppSender.describeScreen());

        t = say("read the screen", 10000);
        check("read the screen", !t.said.isEmpty() && low(t.said).contains("airplane"), t.toString());

        t = say("go back", 8000);
        check("go back", frontIs(settings, 3000) && seen("network", 5000) && !seen("airplane mode", 1000), t + "; screen: " + WhatsAppSender.describeScreen());

        t = say("what's on my screen", 15000);
        check("what's on my screen", !t.said.trim().isEmpty() && !low(t.said).contains("no text"), t.toString());

        t = say("search for wifi", 15000);
        check("search for wifi", t.did.endsWith("-> searched") && !low(t.said).contains("couldn't"), t + "; screen: " + WhatsAppSender.describeScreen());

        t = say("go home", 8000);
        check("go home", !settings.equals(front()) && t.did.startsWith("done"), "in front: " + front() + "; " + t);

        t = say("search for cricket score", 30000); // the home screen is no app to search in: looked up and said, no page opens
        check("search from the home screen", !t.said.trim().isEmpty() && !t.did.startsWith("searched") && !low(front()).contains("chrome"), t + "; screen: " + WhatsAppSender.describeScreen());
        done();
    }

    @Test public void b_clockAndCalculatorByVoice() {
        needJarvis();
        String clock = systemApp(new Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS));
        if (clock == null) skip("open clock", "no clock app");
        else {
            home();
            Turn t = say("open clock", 10000);
            check("open clock", frontIs(clock, 8000), "in front: " + front() + "; " + t);
        }
        if (clock != null) { // an app and a message in one sentence once closed Jarvis; nobody is called zzyzx, so nothing is sent
            home();
            Turn t = say("open clock and send hi to zzyzx", 20000);
            check("open clock and send hi to zzyzx", t.ended && frontIs(clock, 8000) && WakeWordService.running() != null, "in front: " + front() + "; " + t);
        }
        String calc = systemApp(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR));
        if (calc == null) skip("open calculator", "no calculator app");
        else {
            home();
            Turn t = say("open calculator", 10000);
            check("open calculator", frontIs(calc, 8000), "in front: " + front() + "; " + t);
        }
        if (clock == null) { done(); return; }

        android.app.AlarmManager am = (android.app.AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        home();
        Turn t = say("set an alarm for 7 am", 12000);
        boolean alarm = false;
        for (int i = 0; i < 20 && !alarm; i++) { android.app.AlarmManager.AlarmClockInfo next = am.getNextAlarmClock(); alarm = next != null; if (!alarm) SystemClock.sleep(250); }
        check("set an alarm for 7 am", t.said.contains("7:00 AM") && (alarm || frontIs(clock, 1000)), "no alarm on the phone; " + t);

        home();
        t = say("set a timer for 1 minute", 12000);
        SystemClock.sleep(1500);
        String notes = shell("dumpsys notification --noredact");
        check("set a timer for 1 minute", t.said.contains("1 minute") && (notes.contains("pkg=" + clock) || frontIs(clock, 1000)), "no timer shown by " + clock + "; " + t);
        shell("am force-stop " + clock); // the timer and the 7 AM alarm must not ring over the next tests
        done();
    }

    /** Wifi on or off, read the way the shell does (the app itself has no permission to read the wifi state). */
    private static boolean wifiOn() { return "1".equals(shell("settings get global wifi_on").trim()); }

    private static boolean wifiBecomes(boolean on, long ms) {
        long end = SystemClock.elapsedRealtime() + ms;
        while (SystemClock.elapsedRealtime() < end) { if (wifiOn() == on) return true; SystemClock.sleep(300); }
        return false;
    }

    @Test public void c_wifiByVoice() {
        needJarvis();
        shell("svc wifi enable");
        if (!wifiBecomes(true, 5000)) { skip("turn off wifi", "wifi can't be switched on here"); return; }
        home();
        Turn t = say("turn off wifi", 20000);
        check("turn off wifi", wifiBecomes(false, 6000), t + "; screen: " + WhatsAppSender.describeScreen());
        home();
        t = say("turn on wifi", 20000);
        check("turn on wifi", wifiBecomes(true, 6000), t + "; screen: " + WhatsAppSender.describeScreen());
        home();
        done();
    }

    // ---------- the test screen (a chat-like app: toolbar icons, a list, a text box and send at the bottom) ----------

    private void openTestScreen() {
        ctx.startActivity(new Intent().setClassName(testPkg, ScreenBasicsActivity.class.getName())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        assertTrue("the test screen didn't open; in front: " + front(), frontIs(testPkg, 10000) && shows("Clicked: nothing", 5000));
    }

    @Test public void d_testScreenByVoice() {
        needJarvis();
        openTestScreen();
        Turn t = say("click on the three lines", 10000);
        check("click on the three lines", shows("Clicked: Open navigation drawer #1", 4000), t.toString());
        t = say("tap the search icon", 10000);
        check("tap the search icon", shows("Clicked: Search #2", 4000), t.toString());
        t = say("tap the second item", 10000);
        check("tap the second item", shows("Clicked: Chat row 2 #3", 4000), t + "; screen: " + WhatsAppSender.describeScreen());

        // "type hello", then "tap send": Jarvis asks first and taps only after the owner's yes.
        t = say("type hello", 10000);
        check("type hello", "type: ok".equals(t.did), t.toString());
        reply = "no";
        t = say("tap send", 12000);
        check("tap send asks first", low(t.said).contains("tap send") && t.said.contains("?") && !shows("Sent: hello", 1500), "no question before sending; " + t);
        reply = "yes";
        t = say("tap send", 12000);
        reply = "no";
        check("tap send, yes", shows("Sent: hello", 4000), t.toString());

        // The owner's own words say send, with the message: typed, then "Send "hi", Boss?" and sent after a yes.
        reply = "yes";
        t = say("click the text box and send hi", 15000);
        reply = "no";
        check("click the text box and send hi", low(t.said).contains("send") && shows("Sent: hi", 5000), t.toString());

        t = say("scroll to the bottom", 20000);
        check("scroll to the bottom", shows("At the bottom", 5000) || seen("Chat row 80", 2000), t.toString());
        for (int i = 0; i < 2 && testPkg.equals(front()); i++) t = say("go back", 8000); // the first back may only close the keyboard
        check("go back (test screen)", !testPkg.equals(front()), t + "; in front: " + front());
        done();
    }
}
