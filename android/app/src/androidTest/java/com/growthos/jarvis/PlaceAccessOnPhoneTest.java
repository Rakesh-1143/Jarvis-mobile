package com.growthos.jarvis;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Android's two questions for reminders at a place, answered by taps as the owner would. The script takes the permission away first. */
@RunWith(AndroidJUnit4.class)
public class PlaceAccessOnPhoneTest {
    private final Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final UiAutomation ui = InstrumentationRegistry.getInstrumentation().getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);

    /** Taps what starts with these words, or what holds it. */
    private boolean tap(String words) {
        long end = SystemClock.elapsedRealtime() + 15000;
        while (SystemClock.elapsedRealtime() < end) {
            AccessibilityNodeInfo r = ui.getRootInActiveWindow();
            if (r != null) for (AccessibilityNodeInfo n : r.findAccessibilityNodeInfosByText(words))
                for (AccessibilityNodeInfo x = n; x != null; x = x.getParent()) if (x.isClickable() && x.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
            SystemClock.sleep(300);
        }
        return false;
    }

    @Test public void twoTapsAllowIt() {
        assertFalse("the script takes it away first", PlaceWatch.precise(c));
        c.startActivity(new Intent(c, PlaceAccessActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        assertTrue("the first question", tap("While using the app"));
        assertTrue("the page for all the time", tap("Allow all the time"));
        long end = SystemClock.elapsedRealtime() + 5000;
        while (!PlaceWatch.allowed(c) && SystemClock.elapsedRealtime() < end) SystemClock.sleep(200);
        ui.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK);
        assertTrue(PlaceWatch.allowed(c));
    }
}
