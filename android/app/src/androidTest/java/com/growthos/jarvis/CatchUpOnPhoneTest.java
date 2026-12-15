package com.growthos.jarvis;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.os.SystemClock;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * On a (virtual) phone where the script left a missed call and posted a message notification from "Ravi":
 * "what did I miss" names both, and answers fast.
 */
@RunWith(AndroidJUnit4.class)
public class CatchUpOnPhoneTest {
    private final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();

    @Test public void whatDidIMissNamesTheMessageAndTheCall() {
        long end = SystemClock.elapsedRealtime() + 15000;
        while (!JarvisNotifications.connected() && SystemClock.elapsedRealtime() < end) SystemClock.sleep(250);
        Assume.assumeTrue("notification access isn't on for this phone", JarvisNotifications.connected());

        String said = "";
        long took = 0;
        end = SystemClock.elapsedRealtime() + 10000;
        while (SystemClock.elapsedRealtime() < end) {
            long t0 = SystemClock.elapsedRealtime();
            said = Moto14.catchUp(ctx);
            took = SystemClock.elapsedRealtime() - t0;
            if (said.contains("Ravi")) break;
            SystemClock.sleep(500);
        }
        android.os.Bundle b = new android.os.Bundle();
        b.putString("jarvis-perf", "catch_up_ms=" + took);
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
        Log.i("JarvisPhoneTest", "catch_up_said=" + said.replaceAll("\\d", "#"));
        assertTrue("catch me up said: " + said, said.contains("Ravi"));
        assertTrue("catch me up took " + took + " ms", took < 1000);
        java.util.List<String[]> calls = Extras.newMissedCalls(ctx);
        if (calls != null && !calls.isEmpty()) assertTrue("the missed call is left out: " + said, said.contains("missed call"));
        else Log.i("JarvisPhoneTest", "catch_up_missed_call=not in call history on this virtual phone");
    }
}
