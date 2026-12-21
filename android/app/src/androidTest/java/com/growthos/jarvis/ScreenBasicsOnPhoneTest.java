package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;

/**
 * The screen basics, end to end on a (virtual) phone, through the same code a voice command runs: "open clock" opens
 * the Clock; with Jarvis control on, "click on the three lines", "tap the three dots", "tap search", "tap the back arrow"
 * press those icon-only buttons; "click on the text area at the bottom", "type hi", "tap send" sends hi; "scroll down",
 * "scroll up" and "go back" work. The screen used is ScreenBasicsActivity (test app only).
 */
@RunWith(AndroidJUnit4.class)
public class ScreenBasicsOnPhoneTest {
    private final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final String testPkg = InstrumentationRegistry.getInstrumentation().getContext().getPackageName();

    /** Never suppress Jarvis control: a plain UiAutomation would switch the accessibility service off. */
    private static UiAutomation ua() {
        return InstrumentationRegistry.getInstrumentation().getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
    }

    private static void shell(String cmd) {
        try (android.os.ParcelFileDescriptor out = ua().executeShellCommand(cmd);
             java.io.InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(out)) {
            byte[] buf = new byte[512];
            while (in.read(buf) >= 0) { /* wait for the command to finish */ }
        } catch (java.io.IOException e) { ErrorLog.ignored("ScreenBasicsOnPhoneTest.shell", e); }
    }

    private static List<android.view.accessibility.AccessibilityWindowInfo> windows() {
        UiAutomation u = ua();
        android.accessibilityservice.AccessibilityServiceInfo info = u.getServiceInfo();
        if (info != null && (info.flags & android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS) == 0) {
            info.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            u.setServiceInfo(info);
        }
        return u.getWindows();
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

    /** The test screen shows exactly this text (read from the accessibility tree, as a person would see it). */
    private static boolean shows(String text, long ms) {
        long end = SystemClock.elapsedRealtime() + ms;
        while (SystemClock.elapsedRealtime() < end) {
            List<AccessibilityNodeInfo> roots = new java.util.ArrayList<>();
            roots.add(ua().getRootInActiveWindow());
            for (android.view.accessibility.AccessibilityWindowInfo w : windows()) roots.add(w.getRoot()); // a popup menu is its own window
            for (AccessibilityNodeInfo r : roots) if (r != null) for (AccessibilityNodeInfo n : r.findAccessibilityNodeInfosByText(text))
                if (n.getText() != null && n.getText().toString().equals(text)) return true;
            SystemClock.sleep(200);
        }
        return false;
    }

    private void controlOn() {
        if (!WhatsAppSender.running()) {
            String svc = ctx.getPackageName() + "/" + WhatsAppSender.class.getName();
            shell("settings put secure enabled_accessibility_services null");
            SystemClock.sleep(1000);
            shell("settings put secure enabled_accessibility_services " + svc);
            shell("settings put secure accessibility_enabled 1");
        }
        long end = SystemClock.elapsedRealtime() + 20000;
        while (!WhatsAppSender.running() && SystemClock.elapsedRealtime() < end) SystemClock.sleep(250);
        Assume.assumeTrue("Jarvis control didn't start on this phone", WhatsAppSender.running());
    }

    private void openTestScreen(boolean up) {
        ctx.startActivity(new Intent().setClassName(testPkg, ScreenBasicsActivity.class.getName())
                .putExtra("up", up).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        assertTrue("the test screen didn't open; in front: " + front(), frontIs(testPkg, 10000) && shows("Clicked: nothing", 5000));
    }

    /** Says the words, checks they are understood as a tap, and taps through Jarvis control (WhatsAppSender.tap). */
    private static String tapBySaying(String said) {
        VoiceCommand c = VoiceCommand.parse(said);
        assertEquals(said, VoiceCommand.Type.TAP, c.type);
        String hit = null;
        long end = SystemClock.elapsedRealtime() + 5000;
        while ((hit = WhatsAppSender.tap(c.target)) == null && SystemClock.elapsedRealtime() < end) SystemClock.sleep(250);
        assertNotNull("nothing tapped for \"" + said + "\" (target " + c.target + "); screen: " + WhatsAppSender.describeScreen(), hit);
        return hit;
    }

    // ---------- 1. opening apps by name, the way "open ..." does (CommandRunner OPEN_APP) ----------

    private String openBySaying(String said) {
        VoiceCommand c = VoiceCommand.parse(said);
        assertEquals(said, VoiceCommand.Type.OPEN_APP, c.type);
        List<AppMatcher.App> apps = WakeWordService.launcherApps(ctx);
        AppMatcher.App app = AppMatcher.match(c.target, apps);
        if (app == null) app = AppMatcher.tolerant(c.target, apps);
        if (app == null) return null;
        Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(app.packageName);
        assertNotNull(app.label + " cannot be opened", launch);
        AppOpener.open(ctx, launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        return app.packageName;
    }

    private String systemApp(Intent i) {
        android.content.pm.ResolveInfo r = ctx.getPackageManager().resolveActivity(i, 0);
        return r == null || r.activityInfo == null ? null : r.activityInfo.packageName;
    }

    @Test public void openAppsByName() {
        String[][] cases = {
            {"open settings", systemApp(new Intent(android.provider.Settings.ACTION_SETTINGS))},
            {"open clock", systemApp(new Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS))},
            {"open calculator", systemApp(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR))},
        };
        int opened = 0;
        for (String[] k : cases) {
            if (k[1] == null || "android".equals(k[1])) { android.util.Log.i("jarvis-test", "no app on this phone for: " + k[0]); continue; }
            shell("input keyevent KEYCODE_HOME");
            SystemClock.sleep(800);
            String pkg = openBySaying(k[0]);
            assertEquals(k[0] + " picked the wrong app", k[1], pkg);
            assertTrue(k[0] + " didn't bring " + pkg + " to the front; in front: " + front(), frontIs(pkg, 10000));
            opened++;
        }
        assertTrue("no app could be checked", opened >= 1);
        // "open cloud" means Claude: with Claude not installed, never the Clock (the owner's phone opened the Clock).
        List<AppMatcher.App> apps = WakeWordService.launcherApps(ctx);
        AppMatcher.App cloud = AppMatcher.matchSpoken("cloud", apps);
        assertTrue("\"open cloud\" picked " + (cloud == null ? "" : cloud.label), cloud == null || cloud.label.toLowerCase(java.util.Locale.ROOT).contains("claude"));
        shell("input keyevent KEYCODE_HOME");
    }

    // ---------- 2-4. icon-only buttons, typing and sending, scrolling, going back ----------

    @Test public void tapsIconOnlyButtons() {
        controlOn();
        openTestScreen(false);
        tapBySaying("click on the three lines");
        assertTrue("three lines didn't press the hamburger", shows("Clicked: Open navigation drawer #1", 5000));
        tapBySaying("tap on the hamburger");
        assertTrue("hamburger didn't press the hamburger", shows("Clicked: Open navigation drawer #2", 5000));
        tapBySaying("tap search");
        assertTrue("search icon not pressed", shows("Clicked: Search #3", 5000));
        tapBySaying("tap the three dots");
        assertTrue("the three dots didn't open the overflow menu", shows("Help and feedback", 5000));
        WhatsAppSender.back(); // close the menu
        assertTrue(shows("Clicked: Search #3", 5000));

        openTestScreen(true);
        tapBySaying("tap the back arrow");
        assertTrue("the back arrow didn't press Navigate up", shows("Clicked: Navigate up #1", 5000));
    }

    @Test public void typesHiInTheBottomBoxAndSendsIt() {
        controlOn();
        openTestScreen(false);
        tapBySaying("click on the text area at the bottom");
        VoiceCommand type = VoiceCommand.parse("type hi");
        assertEquals(VoiceCommand.Type.TYPE, type.type);
        assertEquals("ok", WhatsAppSender.type(type.message));
        String hit = tapBySaying("tap send");
        assertTrue("send tapped " + hit, hit.equalsIgnoreCase("send"));
        assertTrue("the screen didn't receive hi", shows("Sent: hi", 5000));
    }

    @Test public void scrollsDownAndUpThenGoesBack() {
        controlOn();
        openTestScreen(false);
        assertEquals(VoiceCommand.Type.SCROLL, VoiceCommand.parse("scroll down").type);
        assertTrue("scroll down failed", WhatsAppSender.scroll(true));
        assertTrue("the list didn't move down", shows("Scrolled down", 5000));
        for (int i = 0; i < 3 && !shows("At the top", 1500); i++) assertTrue("scroll up failed", WhatsAppSender.scroll(false));
        assertTrue("the list didn't come back up", shows("At the top", 3000));
        assertEquals(VoiceCommand.Type.BACK, VoiceCommand.parse("go back").type);
        for (int i = 0; i < 2 && testPkg.equals(front()); i++) { assertTrue(WhatsAppSender.back()); SystemClock.sleep(1200); }
        assertFalse("go back didn't leave the screen", testPkg.equals(front()));
    }
}
