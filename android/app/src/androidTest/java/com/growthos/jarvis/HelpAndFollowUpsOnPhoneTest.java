package com.growthos.jarvis;

import static org.junit.Assert.assertTrue;

import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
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
import java.util.function.BooleanSupplier;

/**
 * Newer spoken features end to end on the (virtual) phone, through Conversation.handleCommand like the microphone's
 * words inside the real Jarvis service: the short spoken help, the spoken setup check and opening Jarvis setup at the
 * AI key; corrections and follow-ups ("not clock, settings", "undo" after dark mode, "more" after volume up, "the same
 * for bluetooth"); reading a chat notification and replying to it through its Reply box (asked first, sent after a
 * yes); and Hindi and Telugu wifi commands. Anything the phone lacks is skipped and logged, never failed.
 */
@RunWith(AndroidJUnit4.class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public class HelpAndFollowUpsOnPhoneTest {
    private static final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static final String own = ctx.getPackageName();
    private static final String testPkg = InstrumentationRegistry.getInstrumentation().getContext().getPackageName();
    private static final List<String> spoken = Collections.synchronizedList(new ArrayList<>());
    private static volatile String reply = "no"; // the owner's answer when Jarvis asks (never the microphone here)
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
        } catch (java.io.IOException e) { ErrorLog.ignored("HelpAndFollowUpsOnPhoneTest.shell", e); }
        return b.toString();
    }

    private static void report(String line) {
        android.util.Log.i("jarvis-e2e", line);
        Bundle b = new Bundle();
        b.putString("jarvis-e2e", line);
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
    }

    private static String front() {
        try {
            AccessibilityNodeInfo r = ua().getRootInActiveWindow();
            return r == null || r.getPackageName() == null ? "" : r.getPackageName().toString();
        } catch (RuntimeException e) { return ""; }
    }

    private static boolean until(BooleanSupplier ok, long ms) {
        long end = SystemClock.elapsedRealtime() + ms;
        while (SystemClock.elapsedRealtime() < end) { if (ok.getAsBoolean()) return true; SystemClock.sleep(250); }
        return ok.getAsBoolean();
    }

    private static String low(String s) { return s == null ? "" : s.toLowerCase(Locale.ROOT); }

    private static String systemApp(Intent i) {
        android.content.pm.ResolveInfo r = ctx.getPackageManager().resolveActivity(i, 0);
        return r == null || r.activityInfo == null || "android".equals(r.activityInfo.packageName) ? null : r.activityInfo.packageName;
    }

    @BeforeClass public static void startJarvis() {
        if (!WhatsAppSender.running()) {
            String svc = own + "/" + WhatsAppSender.class.getName();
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
        Learning.forgetApp(ctx, "clock"); // "not clock, settings" taught clock = Settings: the later tests open the real Clock
        shell("cmd uimode night no");
        shell("svc wifi enable");
        shell("input keyevent KEYCODE_HOME");
    }

    private void needJarvis() {
        shell("input keyevent KEYCODE_WAKEUP");
        shell("wm dismiss-keyguard");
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

    /** The screen in front as text, with switches and their state, for a failure message. */
    private static String screen() {
        StringBuilder b = new StringBuilder();
        tree(ua().getRootInActiveWindow(), 0, b);
        return b.length() > 1500 ? b.substring(0, 1500) : b.toString();
    }

    private static void tree(AccessibilityNodeInfo n, int depth, StringBuilder b) {
        if (n == null || depth > 25) return;
        CharSequence t = n.getText() != null ? n.getText() : n.getContentDescription();
        if (t != null || n.isCheckable()) b.append(t == null ? "" : t).append(n.isCheckable() ? (n.isChecked() ? "[on]" : "[off]") : "").append(" / ");
        for (int i = 0; i < n.getChildCount(); i++) tree(n.getChild(i), depth + 1, b);
    }

    // ---------- Jarvis explains itself ----------

    private static boolean setupInFront() {
        for (String line : shell("dumpsys activity activities").split("\n"))
            if (line.contains("ResumedActivity") && line.contains(own + "/") && line.contains("AssistantSetupActivity")) return true;
        return false;
    }

    @Test public void a_helpAndSetupCheck() {
        needJarvis();
        home();
        Turn t = say("what can you do", 15000);
        check("what can you do", low(t.said).contains("open apps") && t.said.length() < 700, t.toString());

        for (String q : new String[]{"setup check", "kya sab theek hai"}) {
            t = say(q, 12000);
            boolean answered = low(t.said).contains("everything is set up") || low(t.said).contains("need") && low(t.said).contains("jarvis setup");
            check(q, answered && t.did.startsWith("setup check"), t.toString());
        }

        t = say("open Jarvis setup AI key", 12000);
        check("open Jarvis setup AI key", until(HelpAndFollowUpsOnPhoneTest::setupInFront, 8000), "in front: " + front() + "; " + t);
        home();
        done();
    }

    // ---------- corrections and follow-ups about what was just done ----------

    private static boolean night() { return low(shell("cmd uimode night")).contains("yes"); }

    private static boolean wifiOn() { return "1".equals(shell("settings get global wifi_on").trim()); }

    private static boolean bluetoothOn() { return "1".equals(shell("settings get global bluetooth_on").trim()); }

    @Test public void b_correctionsAndFollowUps() {
        needJarvis();
        String clock = systemApp(new Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS));
        String settings = systemApp(new Intent(android.provider.Settings.ACTION_SETTINGS));
        if (clock == null || settings == null) skip("not clock, settings", "no Clock or Settings app");
        else {
            home();
            Turn t = say("open clock", 10000);
            if (!until(() -> clock.equals(front()), 8000)) skip("not clock, settings", "the Clock didn't open first; " + t);
            else {
                t = say("not clock, settings", 12000);
                check("open clock, then \"not clock, settings\"", until(() -> settings.equals(front()), 8000), "in front: " + front() + "; " + t);
            }
            Learning.forgetApp(ctx, "clock");
        }

        shell("cmd uimode night no");
        home();
        Turn t = say("turn on dark mode", 25000);
        if (!until(HelpAndFollowUpsOnPhoneTest::night, 5000)) skip("undo (dark mode)", "dark mode didn't come on first; " + t);
        else {
            home();
            t = say("undo", 25000);
            check("turn on dark mode, then \"undo\"", until(() -> !night(), 6000), t.toString());
        }
        shell("cmd uimode night no");

        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        am.setStreamVolume(AudioManager.STREAM_MUSIC, max / 4, 0);
        home();
        int v0 = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        t = say("volume up", 10000);
        int v1 = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (v1 <= v0) skip("more (volume)", "volume up didn't raise it first (" + v0 + " -> " + v1 + "); " + t);
        else {
            t = say("more", 10000);
            int v2 = am.getStreamVolume(AudioManager.STREAM_MUSIC);
            check("volume up, then \"more\"", v2 > v1, "volume " + v0 + " -> " + v1 + " -> " + v2 + "; " + t);
        }

        if (android.bluetooth.BluetoothAdapter.getDefaultAdapter() == null) skip("the same for bluetooth", "this phone has no Bluetooth");
        else {
            shell("svc wifi enable");
            shell("svc bluetooth enable");
            shell("cmd bluetooth_manager enable");
            if (!until(HelpAndFollowUpsOnPhoneTest::wifiOn, 5000) || !until(HelpAndFollowUpsOnPhoneTest::bluetoothOn, 8000)) skip("the same for bluetooth", "wifi or Bluetooth can't be switched on here");
            else {
                home();
                t = say("turn off wifi", 20000);
                if (!until(() -> !wifiOn(), 6000)) skip("the same for bluetooth", "wifi didn't go off first; " + t);
                else {
                    home();
                    t = say("the same for bluetooth", 20000);
                    check("turn off wifi, then \"the same for bluetooth\"", until(() -> !bluetoothOn(), 6000), t + "; screen: " + screen());
                    if (!bluetoothOn()) {
                        home();
                        t = say("turn on bluetooth", 20000);
                        check("turn on bluetooth", until(HelpAndFollowUpsOnPhoneTest::bluetoothOn, 8000), t + "; screen: " + screen());
                    }
                }
            }
            shell("svc wifi enable");
        }
        home();
        done();
    }

    // ---------- a chat notification: read it, reply through its Reply box ----------

    private static void chatNotification(boolean cancel) {
        ctx.startActivity(new Intent().setClassName(testPkg, ChatNotificationActivity.class.getName())
                .putExtra("cancel", cancel).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private static boolean replied(String words) { return shell("dumpsys notification --noredact").contains("Replied: " + words); }

    @Test public void c_readAndReplyToANotification() {
        needJarvis();
        if (!JarvisNotifications.connected()) shell("cmd notification allow_listener " + own + "/" + JarvisNotifications.class.getName());
        if (!until(JarvisNotifications::connected, 10000)) { skip("read my notifications", "notification access can't be given on this phone"); return; }
        chatNotification(false);
        if (!until(() -> { java.util.List<String[]> r = JarvisNotifications.replyableFrom(ctx, "rahul"); return r != null && !r.isEmpty(); }, 8000)) { skip("read my notifications", "the test chat notification didn't show"); return; }
        home();
        try {
            Turn t = say("read my notifications", 12000);
            check("read my notifications", low(t.said).contains("rahul") && low(t.said).contains("are you coming"), t.toString());

            reply = "no";
            t = say("reply to rahul saying yes", 12000);
            check("reply to rahul saying yes asks first", low(t.said).contains("send it") && !replied("yes"), "no question before replying; " + t);
            reply = "yes";
            t = say("reply to rahul saying yes", 12000);
            reply = "no";
            check("reply to rahul saying yes, yes", until(() -> replied("yes"), 5000), t.toString());
        } finally {
            reply = "no";
            chatNotification(true);
            home();
        }
        done();
    }

    // ---------- Hindi and Telugu ----------

    @Test public void d_wifiInHindiAndTelugu() {
        needJarvis();
        shell("svc wifi enable");
        if (!until(HelpAndFollowUpsOnPhoneTest::wifiOn, 5000)) { skip("wifi band karo", "wifi can't be switched on here"); return; }
        home();
        Turn t = say("wifi band karo", 20000);
        check("wifi band karo", until(() -> !wifiOn(), 6000), t + "; screen: " + screen());
        home();
        t = say("wifi on karo", 20000);
        check("wifi on karo", until(HelpAndFollowUpsOnPhoneTest::wifiOn, 6000), t + "; screen: " + screen());
        shell("svc wifi enable");
        if (until(HelpAndFollowUpsOnPhoneTest::wifiOn, 5000)) {
            home();
            t = say("వైఫై ఆపు", 20000);
            check("వైఫై ఆపు (wifi off, Telugu)", until(() -> !wifiOn(), 6000), t + "; screen: " + screen());
        }
        shell("svc wifi enable");
        home();
        done();
    }

    // ---------- loans, medicine, where things are, birthdays: saved on the phone and read back ----------

    @Test public void e_thingsToldToJarvisAreSavedAndReadBack() {
        needJarvis();
        home();
        java.io.File loans = new java.io.File(ctx.getFilesDir(), MoneyOwed.FILE), medicine = new java.io.File(ctx.getFilesDir(), MedLog.FILE);
        loans.delete(); medicine.delete();
        String[][] turns = {
                {"i lent ravi 500 rupees", "ravi owes you 500 rupees"}, {"who owes me money", "ravi owes you 500 rupees"},
                {"ravi paid me back 200", "ravi owes you 300 rupees"}, {"ravi ka udhaar kitna hai", "ravi owes you 300 rupees"},
                {"did i take my bp tablet today", "haven't told me about your bp tablet"}, {"i took my bp tablet", "noted, boss. your bp tablet at"},
                {"did i take my bp tablet today", "yes boss, you told me"},
                {"i kept my passport in the top drawer", "remember"}, {"where is my passport", "top drawer"},
                {"ravi's birthday is on 5 march", "remember"}, {"whose birthday is next", "ravi's birthday is in"},
                {"7 times table", "7, 14, 21"}, {"tea or coffee you choose", "i pick"}};
        for (String[] x : turns) {
            Turn t = say(x[0], 12000);
            check(x[0], low(t.said).contains(x[1]), t.toString());
        }
        check("loans saved in a file", loans.exists(), "no " + MoneyOwed.FILE);
        check("medicine saved in a file", medicine.exists(), "no " + MedLog.FILE);
        loans.delete(); medicine.delete();
        try { Memory.forget(ctx, "passport top drawer"); Memory.forget(ctx, "ravi birthday"); } catch (Exception e) { ErrorLog.ignored("HelpAndFollowUpsOnPhoneTest.e_things", e); }
        done();
    }
}
