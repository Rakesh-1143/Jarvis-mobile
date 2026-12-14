package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * On a (virtual) phone with Jarvis control (accessibility) switched on by the script: "click on network and internet"
 * really taps that item in another app (the phone's Settings), and the next screen opens.
 */
@RunWith(AndroidJUnit4.class)
public class TapOnPhoneTest {
    private final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();

    private static String waitPeek(String words, long ms) {
        long end = SystemClock.elapsedRealtime() + ms;
        String p;
        while ((p = WhatsAppSender.peek(words)) == null && SystemClock.elapsedRealtime() < end) SystemClock.sleep(250);
        return p;
    }

    /** Runs a shell command as the test (the test restarted Jarvis, so Android has to bind Jarvis control again). */
    private static void shell(android.app.UiAutomation ua, String cmd) {
        try (android.os.ParcelFileDescriptor out = ua.executeShellCommand(cmd);
             java.io.InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(out)) {
            byte[] buf = new byte[512];
            while (in.read(buf) >= 0) { /* wait for the command to finish */ }
        } catch (java.io.IOException e) { ErrorLog.ignored("TapOnPhoneTest.shell", e); }
    }

    @Test public void clickOnTapsInAnotherApp() {
        if (!WhatsAppSender.running()) { // switched on by the script before the test restarted the app: switch it off and on again
            android.app.UiAutomation ua = InstrumentationRegistry.getInstrumentation().getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
            String svc = ctx.getPackageName() + "/" + WhatsAppSender.class.getName();
            shell(ua, "settings put secure enabled_accessibility_services null");
            SystemClock.sleep(1000);
            shell(ua, "settings put secure enabled_accessibility_services " + svc);
            shell(ua, "settings put secure accessibility_enabled 1");
        }
        long end = SystemClock.elapsedRealtime() + 20000;
        while (!WhatsAppSender.running() && SystemClock.elapsedRealtime() < end) SystemClock.sleep(250);
        Assume.assumeTrue("Jarvis control didn't start on this phone", WhatsAppSender.running());

        ctx.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        VoiceCommand c = VoiceCommand.parse("click on network and internet");
        assertEquals(VoiceCommand.Type.TAP, c.type);
        assertNotNull("Settings didn't show Network & internet", waitPeek(c.target, 10000));
        assertNotNull("the tap didn't happen", WhatsAppSender.tap(c.target));
        assertNotNull("the Network & internet screen didn't open", waitPeek("airplane mode", 8000));
        // "remember this" keeps that screen's words, and "what did i save about airplane" finds them again.
        String kept = Moto14.keepable(WhatsAppSender.readScreen());
        assertTrue("remember this kept: " + kept, kept.toLowerCase(java.util.Locale.ROOT).contains("airplane"));
        java.util.List<String[]> all = new java.util.ArrayList<>();
        Moto14.add(all, new String[]{String.valueOf(System.currentTimeMillis()), "Settings", kept});
        assertTrue(Moto14.findAnswer(all, "airplane", System.currentTimeMillis()).startsWith("From Settings, today at"));
    }
}
