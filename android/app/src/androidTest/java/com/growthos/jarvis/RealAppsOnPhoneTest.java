package com.growthos.jarvis;

import static org.junit.Assert.assertTrue;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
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
 * More real-world spoken flows on the (virtual) phone, through Conversation.handleCommand like the microphone's words:
 * Chrome, the Phone and Contacts apps, Messages, and deeper Settings (dark mode, Bluetooth, brightness, volume, ringer,
 * torch). Each case also times how long Jarvis took to show something (the app in front changed, the screen moved or
 * Jarvis spoke) and to finish the job; the lines "jarvis-time=..." become a table in the job summary. Apps the phone
 * lacks are skipped and logged, never failed. Nothing is ever sent, posted or called: the call is answered "no".
 */
@RunWith(AndroidJUnit4.class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public class RealAppsOnPhoneTest {
    private static final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static final String own = ctx.getPackageName();
    private static final List<String> spoken = Collections.synchronizedList(new ArrayList<>());
    private static volatile long firstSpokeAt, firstEventAt;
    private static volatile String firstEvent = "";
    private static volatile long turnStart;
    private static volatile String reply = "no";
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
        } catch (java.io.IOException e) { ErrorLog.ignored("RealAppsOnPhoneTest.shell", e); }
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
        while (SystemClock.elapsedRealtime() < end) { if (ok.getAsBoolean()) return true; SystemClock.sleep(200); }
        return ok.getAsBoolean();
    }

    private static boolean frontIs(String pkg, long ms) { return until(() -> pkg.equals(front()), ms); }

    private static boolean seen(String words, long ms) { return until(() -> WhatsAppSender.peek(words) != null, ms); }

    private static String low(String s) { return s == null ? "" : s.toLowerCase(Locale.ROOT); }

    private static String app(Intent i) {
        android.content.pm.ResolveInfo r = ctx.getPackageManager().resolveActivity(i, 0);
        return r == null || r.activityInfo == null || "android".equals(r.activityInfo.packageName) ? null : r.activityInfo.packageName;
    }

    private static boolean installed(String pkg) {
        try { ctx.getPackageManager().getPackageInfo(pkg, 0); return true; } catch (PackageManager.NameNotFoundException e) { return false; }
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
        WakeWordService.prefs(ctx).edit().putBoolean(WakeWordService.KEY_ENABLED, true)
                .putLong(WakeWordService.KEY_PAUSED_UNTIL, System.currentTimeMillis() + 3600_000L).commit();
        WakeWordService.start(ctx, null);
        end = SystemClock.elapsedRealtime() + 15000;
        while ((WakeWordService.running() == null || !WakeWordService.running) && SystemClock.elapsedRealtime() < end) SystemClock.sleep(250);
        TestHooks.said = text -> { if (firstSpokeAt == 0) firstSpokeAt = SystemClock.elapsedRealtime(); spoken.add(text); };
        TestHooks.answer = () -> Collections.singletonList(reply);
        // The first visible change after a command: a new window or page, a scroll, typed text (not Jarvis's own overlay).
        UiAutomation u = ua();
        AccessibilityServiceInfo info = u.getServiceInfo();
        if (info != null) { info.eventTypes = AccessibilityEvent.TYPES_ALL_MASK; u.setServiceInfo(info); }
        u.setOnAccessibilityEventListener(e -> {
            if (turnStart == 0 || firstEventAt != 0) return;
            int t = e.getEventType();
            String pkg = e.getPackageName() == null ? "" : e.getPackageName().toString();
            if (pkg.isEmpty() || pkg.equals(own) || pkg.equals("com.android.systemui")) return;
            if (t == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || t == AccessibilityEvent.TYPE_VIEW_SCROLLED || t == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
                firstEventAt = SystemClock.elapsedRealtime();
                firstEvent = (t == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ? "screen" : t == AccessibilityEvent.TYPE_VIEW_SCROLLED ? "scrolled" : "text") + " in " + pkg;
            }
        });
        // Chrome: no welcome pages, so the commands meet the real browser.
        shell("am set-debug-app --persistent com.android.chrome");
        shell("sh -c \"echo 'chrome --disable-fre --no-default-browser-check --no-first-run --disable-features=SigninPromo' > /data/local/tmp/chrome-command-line\"");
    }

    @AfterClass public static void stopJarvis() {
        TestHooks.said = null;
        TestHooks.answer = null;
        ua().setOnAccessibilityEventListener(null);
        WakeWordService.setEnabled(ctx, false);
        shell("cmd uimode night no");
        shell("am clear-debug-app");
        shell("input keyevent KEYCODE_HOME");
    }

    private void needJarvis() {
        shell("input keyevent KEYCODE_WAKEUP"); // the screen stays on: Jarvis works on what it shows
        shell("wm dismiss-keyguard");
        Assume.assumeTrue("Jarvis control didn't start on this phone", WhatsAppSender.running());
        Assume.assumeTrue("the Jarvis service didn't start on this phone", WakeWordService.running() != null && WakeWordService.running);
    }

    /** What one spoken sentence did, and when. */
    private static final class Turn {
        final String said, did; final boolean ended;
        Turn(String said, String did, boolean ended) { this.said = said; this.did = did; this.ended = ended; }
        @Override public String toString() { return "said \"" + said + "\", did \"" + did + "\"" + (ended ? "" : " (still running)"); }
    }

    private static Turn say(String sentence, long ms) { return say(sentence, ms, null); }

    /**
     * Says the sentence the way the microphone hands it over and waits for Jarvis's turn to end (and, when given, for
     * done to hold). Times: first sign (Jarvis spoke, the front app changed, a new screen, a scroll or typed text),
     * done (done held, else the turn's end) and the whole turn.
     */
    private static Turn say(String sentence, long ms, BooleanSupplier done) {
        WakeWordService s = WakeWordService.running();
        spoken.clear();
        String before = front();
        firstSpokeAt = 0; firstEventAt = 0; firstEvent = "";
        long t0 = SystemClock.elapsedRealtime();
        turnStart = t0;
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
        long end = t0 + ms, frontAt = 0, doneAt = 0, endedAt = 0;
        String nowFront = before;
        SystemClock.sleep(50);
        while (SystemClock.elapsedRealtime() < end) {
            long now = SystemClock.elapsedRealtime();
            if (frontAt == 0) { nowFront = front(); if (!nowFront.isEmpty() && !nowFront.equals(before) && !nowFront.equals(own)) frontAt = now; }
            if (done != null && doneAt == 0 && done.getAsBoolean()) doneAt = now;
            if (endedAt == 0 && s.mode != WakeWordService.Mode.RESPONDING) endedAt = now;
            if (endedAt != 0 && (done == null ? now - endedAt > 600 : doneAt != 0 || now - endedAt > 6000)) break;
            SystemClock.sleep(50);
        }
        turnStart = 0;
        long first = Long.MAX_VALUE; String what = "nothing";
        if (firstSpokeAt != 0 && firstSpokeAt < first) { first = firstSpokeAt; what = "spoke"; }
        if (frontAt != 0 && frontAt < first) { first = frontAt; what = "front: " + nowFront; }
        if (firstEventAt != 0 && firstEventAt < first) { first = firstEventAt; what = firstEvent; }
        Turn t = new Turn(String.join(" | ", new ArrayList<>(spoken)), s.lastResult, endedAt != 0);
        long firstMs = first == Long.MAX_VALUE ? -1 : first - t0;
        long doneMs = done != null ? (doneAt == 0 ? -1 : doneAt - t0) : (endedAt == 0 ? -1 : endedAt - t0);
        report("\"" + sentence + "\": " + t);
        report("jarvis-time=" + sentence + "|" + firstMs + "|" + what + "|" + doneMs + "|" + (endedAt == 0 ? -1 : endedAt - t0));
        return t;
    }

    private void check(String sentence, boolean ok, String why) {
        report((ok ? "PASS " : "FAIL ") + sentence + (ok ? "" : ": " + why));
        if (!ok) failures.add(sentence + ": " + why);
    }

    private void skip(String sentence, String why) { report("SKIP " + sentence + ": " + why); }

    private void done() { assertTrue(failures.size() + " spoken command(s) failed:\n" + String.join("\n", failures), failures.isEmpty()); }

    private static void home() { shell("input keyevent KEYCODE_HOME"); SystemClock.sleep(800); }

    private static String screen() { return WhatsAppSender.describeScreen(); }

    // ---------- Chrome ----------

    /** Chrome's own first-run pages, if the command line didn't skip them: their "no thanks" / accept buttons. */
    private static void pastChromeWelcome(String chrome) {
        for (int i = 0; i < 4 && chrome.equals(front()); i++) {
            boolean tapped = false;
            for (String b : new String[]{"Accept & continue", "No thanks", "No, thanks", "Use without an account", "Got it"}) {
                AccessibilityNodeInfo r = ua().getRootInActiveWindow();
                if (r == null) break;
                for (AccessibilityNodeInfo n : r.findAccessibilityNodeInfosByText(b))
                    if (n.isClickable() && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { tapped = true; SystemClock.sleep(1200); break; }
                if (tapped) break;
            }
            if (!tapped) return;
        }
    }

    /** True when Chrome shows its address bar (it is past its first-run pages). */
    private static boolean hasUrlBar() {
        try {
            AccessibilityNodeInfo r = ua().getRootInActiveWindow();
            return r != null && !r.findAccessibilityNodeInfosByViewId("com.android.chrome:id/url_bar").isEmpty();
        } catch (RuntimeException e) { ErrorLog.ignored("RealAppsOnPhoneTest.hasUrlBar", e); return false; }
    }

    /** What Chrome's address bar shows (the search or the page's address), read from the test's side. */
    private static String chromeUrl() {
        try {
            AccessibilityNodeInfo r = ua().getRootInActiveWindow();
            if (r == null) return "";
            for (AccessibilityNodeInfo n : r.findAccessibilityNodeInfosByViewId("com.android.chrome:id/url_bar"))
                if (n.getText() != null) return n.getText().toString();
        } catch (RuntimeException e) { ErrorLog.ignored("RealAppsOnPhoneTest.chromeUrl", e); }
        return "";
    }

    public void e_chromeByVoice() {
        needJarvis();
        String chrome = installed("com.android.chrome") ? "com.android.chrome" : null;
        if (chrome == null) { skip("open chrome", "no Chrome on this phone"); return; }
        home();
        Turn t = say("open chrome", 15000, () -> chrome.equals(front()));
        check("open chrome", frontIs(chrome, 8000), "in front: " + front() + "; " + t);
        pastChromeWelcome(chrome);
        // On some CI runs Chrome keeps a first-run page up that the test can't get past (it has no address bar):
        // the browser itself isn't ready, so the Chrome checks are skipped rather than failed.
        if (!until(RealAppsOnPhoneTest::hasUrlBar, 4000)) { skip("search for weather in delhi", "Chrome is still on its first-run page"); home(); return; }

        t = say("search for weather in delhi", 20000, () -> low(chromeUrl()).contains("weather") || WhatsAppSender.peek("weather") != null);
        check("search for weather in delhi", frontIs(chrome, 5000) && (until(() -> low(chromeUrl()).contains("weather"), 10000) || seen("weather", 2000)),
                "in front: " + front() + "; address bar: " + chromeUrl() + "; " + t + "; screen: " + screen());

        t = say("open youtube.com", 20000, () -> WhatsAppSender.peek("youtube") != null && !low(front()).equals(own));
        boolean ytApp = installed("com.google.android.youtube");
        check("open youtube.com", ytApp ? frontIs("com.google.android.youtube", 8000) || seen("youtube", 3000) : frontIs(chrome, 8000) && seen("youtube", 8000),
                "in front: " + front() + "; " + t + "; screen: " + screen());

        t = say("scroll down", 10000);
        check("scroll down (chrome)", t.did.startsWith("scrolled") || low(t.said).contains("can't scroll") && !t.said.isEmpty(), t + "; screen: " + screen());

        t = say("read the screen", 15000);
        check("read the screen (chrome)", !t.said.trim().isEmpty() && !low(t.said).contains("no text"), t.toString());

        t = say("go back", 8000);
        check("go back (chrome)", t.did.startsWith("done"), t + "; in front: " + front());
        // The virtual phone's YouTube app passes youtube.com on to Chrome by itself, now and then about ten seconds late:
        // Chrome then came up over the app that the next test had opened. Once stopped, it can't.
        if (ytApp) shell("am force-stop com.google.android.youtube");
        home();
        done();
    }

    // ---------- Phone, Contacts, Messages ----------

    private static boolean noCall() { return shell("dumpsys telephony.registry").replace(" ", "").contains("mCallState=0"); }

    public void f_phoneAndContactsByVoice() {
        needJarvis();
        String dialer = app(new Intent(Intent.ACTION_DIAL));
        if (dialer == null) skip("call 12345", "no phone app");
        else {
            home();
            reply = "no";
            Turn t = say("call 12345", 15000);
            SystemClock.sleep(1500);
            boolean asked = t.said.contains("?") && low(t.said).contains("call") && (t.said.contains("12345") || t.said.contains("1 2 3 4 5") || low(t.said).contains("boss"));
            check("call 12345 asks first", asked, t.toString());
            check("call 12345, no: no call placed", noCall() && !"com.android.server.telecom".equals(front()), "a call is up; in front: " + front() + "; " + t);
        }
        String contacts = app(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CONTACTS));
        if (contacts == null) { skip("open contacts", "no contacts app"); done(); return; }
        home();
        Turn t = say("open contacts", 15000, () -> contacts.equals(front()));
        check("open contacts", frontIs(contacts, 8000), "in front: " + front() + "; " + t);
        home();
        t = say("search for john in contacts", 20000, () -> contacts.equals(front()) && WhatsAppSender.peek("john") != null);
        check("search for john in contacts", frontIs(contacts, 8000) && seen("john", 8000), "in front: " + front() + "; " + t + "; screen: " + screen());
        home();
        done();
    }

    public void g_messagesByVoice() {
        needJarvis();
        String sms = app(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING));
        if (sms == null) { skip("open messages", "no messages app"); return; }
        home();
        Turn t = say("open messages", 15000, () -> sms.equals(front()));
        check("open messages", frontIs(sms, 8000), "in front: " + front() + "; " + t);
        String compose = app(new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")));
        String composer = compose == null ? sms : compose;
        t = say("start a new message", 15000, () -> composer.equals(front()) && WhatsAppSender.peek("to") != null);
        boolean opened = frontIs(composer, 8000) && (seen("to", 4000) || seen("type", 1000) || seen("name", 1000) || seen("number", 1000));
        check("start a new message (nothing sent)", opened && !low(t.said).contains("could not find"), "in front: " + front() + "; " + t + "; screen: " + screen());
        home();
        done();
    }

    // ---------- Settings ----------

    private static boolean night() { return low(shell("cmd uimode night")).contains("yes"); }

    public void h_displayAndBluetoothByVoice() {
        needJarvis();
        shell("cmd uimode night no");
        home();
        Turn t = say("turn on dark mode", 25000, RealAppsOnPhoneTest::night);
        check("turn on dark mode", until(RealAppsOnPhoneTest::night, 5000), t + "; screen: " + screen());
        home();
        t = say("turn off dark mode", 25000, () -> !night());
        check("turn off dark mode", until(() -> !night(), 5000), t + "; screen: " + screen());
        shell("cmd uimode night no");

        String settings = app(new Intent(android.provider.Settings.ACTION_SETTINGS));
        home();
        t = say("open bluetooth settings", 12000, () -> settings != null && settings.equals(front()));
        check("open bluetooth settings", settings != null && frontIs(settings, 8000) && (seen("bluetooth", 5000) || seen("connected devices", 1000) || seen("pair", 1000)),
                "in front: " + front() + "; " + t + "; screen: " + screen());
        home();
        done();
    }

    private static int brightness() { try { return Integer.parseInt(shell("settings get system screen_brightness").trim()); } catch (NumberFormatException e) { return -1; } }

    /** Temporary: when does the volume read lower again after "volume up"? */
    @Test public void h_volumeProbe() {
        needJarvis();
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        for (int k = 0; k < 12; k++) {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, 5, 0);
            long t0 = SystemClock.elapsedRealtime();
            Turn t = say("volume up", 10000, () -> am.getStreamVolume(AudioManager.STREAM_MUSIC) > 5);
            StringBuilder b = new StringBuilder("jarvis-perf probe " + k + " turn " + (SystemClock.elapsedRealtime() - t0) + " ms, then each 25 ms: ");
            String low = null;
            for (int i = 0; i < 80; i++) {
                int v = am.getStreamVolume(AudioManager.STREAM_MUSIC);
                b.append(v).append(' ');
                if (v == 5 && low == null) low = shell("dumpsys audio").replaceAll("(?s).*?(- STREAM_MUSIC:.*?)- STREAM_ALARM.*", "$1").replace('\n', ' ');
                SystemClock.sleep(25);
            }
            report(b.toString());
            if (low != null) report("jarvis-perf probe " + k + " while low: " + low);
            report("jarvis-perf probe " + k + " at the end: " + shell("dumpsys audio").replaceAll("(?s).*?(- STREAM_MUSIC:.*?)- STREAM_ALARM.*", "$1").replace('\n', ' '));
            SystemClock.sleep(600);
        }
    }

    public void i_soundBrightnessTorchByVoice() {
        needJarvis();
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        // Brightness: Jarvis may change system settings (the owner allows it once in setup; here the test does).
        shell("appops set " + own + " WRITE_SETTINGS allow");
        shell("settings put system screen_brightness_mode 0");
        shell("settings put system screen_brightness 40");
        home();
        Turn t = say("increase brightness", 10000, () -> brightness() > 40);
        check("increase brightness", until(() -> brightness() > 40, 3000), "brightness " + brightness() + "; " + t);
        t = say("set brightness to 50 percent", 10000, () -> brightness() != 40 && low(spokenNow()).contains("50"));
        int b = brightness();
        check("set brightness to 50 percent", b > 20 && b < 240 && t.said.contains("50"), "brightness " + b + "; " + t);

        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        am.setStreamVolume(AudioManager.STREAM_MUSIC, max / 3, 0);
        int vol = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        t = say("volume up", 10000, () -> am.getStreamVolume(AudioManager.STREAM_MUSIC) > vol);
        check("volume up", am.getStreamVolume(AudioManager.STREAM_MUSIC) > vol, "volume " + vol + " -> " + am.getStreamVolume(AudioManager.STREAM_MUSIC) + "; " + t);

        shell("cmd notification allow_dnd " + own);
        am.setRingerMode(AudioManager.RINGER_MODE_NORMAL);
        t = say("mute the phone", 10000, () -> am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL);
        check("mute the phone", until(() -> am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL, 3000) || low(t.said).contains("do not disturb access"),
                "ringer " + am.getRingerMode() + "; " + t);
        am.setRingerMode(AudioManager.RINGER_MODE_NORMAL);

        boolean flash = hasTorch();
        t = say("turn on flashlight", 10000);
        if (flash) check("turn on flashlight", low(t.said).contains("torch on"), t.toString());
        else check("turn on flashlight (no flash: says so)", low(t.said).contains("no torch") || low(t.said).contains("torch"), t.toString());
        if (flash) say("turn off flashlight", 8000);
        shell("settings put system screen_brightness 128");
        home();
        done();
    }

    /** A camera with a flash Android can switch on (the virtual phone may claim the feature with no camera). */
    private static boolean hasTorch() {
        android.hardware.camera2.CameraManager cm = (android.hardware.camera2.CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
        try {
            for (String id : cm.getCameraIdList())
                if (Boolean.TRUE.equals(cm.getCameraCharacteristics(id).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE))) return true;
        } catch (Exception e) { ErrorLog.ignored("RealAppsOnPhoneTest.hasTorch", e); }
        return false;
    }

    private static String spokenNow() { return String.join(" ", new ArrayList<>(spoken)); }
}
