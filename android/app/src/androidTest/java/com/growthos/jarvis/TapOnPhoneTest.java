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

    @Test public void clickOnTapsInAnotherApp() {
        long end = SystemClock.elapsedRealtime() + 20000;
        while (!WhatsAppSender.running() && SystemClock.elapsedRealtime() < end) SystemClock.sleep(250);
        Assume.assumeTrue("Jarvis control didn't start on this phone", WhatsAppSender.running());

        ctx.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        VoiceCommand c = VoiceCommand.parse("click on network and internet");
        assertEquals(VoiceCommand.Type.TAP, c.type);
        assertNotNull("Settings didn't show Network & internet", waitPeek(c.target, 10000));
        assertNotNull("the tap didn't happen", WhatsAppSender.tap(c.target));
        assertNotNull("the Network & internet screen didn't open", waitPeek("airplane mode", 8000));
        assertTrue(true);
    }
}
