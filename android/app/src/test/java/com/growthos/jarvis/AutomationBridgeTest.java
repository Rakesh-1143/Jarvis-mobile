package com.growthos.jarvis;

import static org.junit.Assert.*;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.webkit.JavascriptInterface;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.json.JSONObject;
import org.junit.Test;

/** What a web page may ask of the phone through window.JarvisAutomation. */
public class AutomationBridgeTest {
    /** Notes everything the bridge asks the phone for. */
    private static final class Phone extends Activity {
        final List<String> asked = new ArrayList<>();
        @Override public void startActivity(Intent i) { asked.add("open"); }
        @Override public Object getSystemService(String name) { asked.add(name); return null; }
        @Override public SharedPreferences getSharedPreferences(String name, int mode) { asked.add("saved " + name); return null; }
        @Override public Context getApplicationContext() { asked.add("app"); return this; }
        @Override public String getPackageName() { asked.add("name"); return "com.growthos.jarvis"; }
        @Override public int checkSelfPermission(String p) { asked.add(p); return 0; }
    }

    private static Object something(Class<?> type) {
        return type == String.class ? "wifi" : type == boolean.class ? (Object) true : type == double.class ? (Object) (System.currentTimeMillis() + 3_600_000d) : (Object) 7;
    }

    @Test public void anotherWebsiteGetsNothing() throws Exception {
        int functions = 0;
        for (Method m : AutomationBridge.class.getDeclaredMethods()) {
            if (!m.isAnnotationPresent(JavascriptInterface.class)) continue;
            functions++;
            Phone phone = new Phone();
            int[] checks = {0};
            AutomationBridge bridge = new AutomationBridge(phone, () -> { checks[0]++; return false; });
            Object answer = m.invoke(bridge, Arrays.stream(m.getParameterTypes()).map(AutomationBridgeTest::something).toArray());
            assertTrue(m.getName() + " must ask whether the page may", checks[0] > 0);
            assertEquals(m.getName(), List.of(), phone.asked);
            String said = String.valueOf(answer);
            assertTrue(m.getName() + " answered " + said, List.of("null", "false", "0", "[]").contains(said) || !new JSONObject(said).getBoolean("ok"));
        }
        assertTrue("found " + functions, functions >= 11);
    }

    @Test public void refusesWhatMakesNoSense() throws Exception {
        Phone phone = new Phone();
        AutomationBridge bridge = new AutomationBridge(phone, () -> true);
        double soon = System.currentTimeMillis() + 60_000d, before = System.currentTimeMillis() - 60_000d;
        for (String id : new String[] {null, "", "a b", "../x", "r1;drop", "x".repeat(65)})
            assertEquals(String.valueOf(id), "bad id", new JSONObject(bridge.addReminder(id, "Milk", soon, "none")).getString("error"));
        assertEquals("time is in the past", new JSONObject(bridge.addReminder("r1", "Milk", before, "none")).getString("error"));
        assertEquals("an unknown repeat counts as once", "time is in the past", new JSONObject(bridge.addReminder("r1", "Milk", before, "hourly")).getString("error"));
        for (int[] t : new int[][] {{24, 0}, {-1, 0}, {7, 60}, {7, -1}}) assertFalse(t[0] + ":" + t[1], bridge.setAlarm(t[0], t[1], "Wake up"));
        for (int s : new int[] {0, -5, 24 * 3600 + 1}) assertFalse(s + " seconds", bridge.setTimer(s, "Tea"));
        for (String panel : new String[] {null, "", "developer", "WIFI"}) assertFalse(String.valueOf(panel), bridge.openPanel(panel));
        assertFalse(bridge.removeReminder(null));
        assertEquals("nothing reached the phone", List.of(), phone.asked);
    }
}
