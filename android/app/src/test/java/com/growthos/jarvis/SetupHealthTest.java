package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

public class SetupHealthTest {
    /** Every key Readiness.check makes, in its order. */
    private static final String[] KEYS = {"mic", "wake", "assistant", "battery", "saver", "unused", "data", "alarms",
            "notifications", "control", "write", "contacts", "phone", "post", "gemini"};

    private static Readiness.Item item(String key, String label, boolean ok) { return new Readiness.Item(key, label, "so it works", ok); }

    private static List<Readiness.Item> all(boolean ok) {
        List<Readiness.Item> out = new ArrayList<>();
        for (String k : KEYS) out.add(item(k, k, ok));
        return out;
    }

    @Test public void everyItemHasAGroupAButtonAndPlainSteps() {
        Set<String> groups = new HashSet<>(Arrays.asList(SetupHealth.GROUPS));
        for (String k : KEYS) {
            assertTrue(k, groups.contains(SetupHealth.group(k)));
            assertNotEquals(k, "Fix it", SetupHealth.buttonLabel(k));
            assertFalse(k, SetupHealth.howTo(k).startsWith("Allow it on the page"));
            assertTrue(k + " should be a short sentence", SetupHealth.howTo(k).endsWith(".") && SetupHealth.howTo(k).length() < 260);
        }
    }

    @Test public void groupsMatchTheHealthCheck() {
        assertEquals(SetupHealth.AI, SetupHealth.group("gemini"));
        assertEquals(SetupHealth.ACCESSIBILITY, SetupHealth.group("control"));
        for (String k : new String[]{"battery", "saver", "unused", "data"}) assertEquals(k, SetupHealth.BATTERY, SetupHealth.group(k));
        for (String k : new String[]{"mic", "contacts", "phone", "post", "alarms", "write", "notifications"}) assertEquals(k, SetupHealth.PERMISSIONS, SetupHealth.group(k));
        for (String k : new String[]{"wake", "assistant"}) assertEquals(k, SetupHealth.LISTENING, SetupHealth.group(k));
        // A new Readiness item without a group still shows up somewhere.
        assertEquals(SetupHealth.PERMISSIONS, SetupHealth.group("something_new"));
        assertEquals(SetupHealth.PERMISSIONS, SetupHealth.group(null));
    }

    @Test public void allReady() {
        List<Readiness.Item> items = all(true);
        assertTrue(SetupHealth.steps(items).isEmpty());
        assertEquals("All set · Jarvis can do everything by itself", SetupHealth.headline(items));
        List<SetupHealth.Group> g = SetupHealth.groups(items);
        assertEquals(5, g.size());
        for (SetupHealth.Group x : g) assertTrue(x.name, x.ready());
        assertEquals("Ready", g.get(0).line()); // AI key: one item
        assertEquals("Ready · all 7 allowed", g.get(1).line());
    }

    @Test public void saysWhatIsMissingPerGroup() {
        List<Readiness.Item> items = Arrays.asList(item("mic", "Microphone", true), item("contacts", "Contacts", false),
                item("phone", "Phone calls", false), item("battery", "Battery unrestricted", false), item("control", "Jarvis control", true),
                item("gemini", "AI key (Gemini or Claude)", false));
        List<SetupHealth.Group> g = SetupHealth.groups(items);
        assertEquals(Arrays.asList("AI key", "Permissions", "Battery", "Accessibility"), names(g));
        assertEquals("Missing: AI key (Gemini or Claude)", g.get(0).line());
        assertEquals("2 of 3 missing: Contacts, Phone calls", g.get(1).line());
        assertEquals("Missing: Battery unrestricted", g.get(2).line());
        assertTrue(g.get(3).ready());
        assertEquals("4 steps left · 2 of 6 ready", SetupHealth.headline(items));
    }

    @Test public void stepsKeepTheImportantOrder() {
        List<Readiness.Item> items = Arrays.asList(item("mic", "Microphone", false), item("wake", "Hey Jarvis on", true),
                item("battery", "Battery unrestricted", false), item("gemini", "AI key", false));
        List<Readiness.Item> steps = SetupHealth.steps(items);
        assertEquals(3, steps.size());
        assertEquals("Step 1 of 3: Microphone", SetupHealth.stepTitle(0, 3, steps.get(0)));
        assertEquals("Step 3 of 3: AI key", SetupHealth.stepTitle(2, 3, steps.get(2)));
        assertEquals("1 step left · 1 of 2 ready", SetupHealth.headline(Arrays.asList(item("mic", "Microphone", true), item("gemini", "AI key", false))));
        // The first step is the one the voice answer names too.
        assertEquals(Readiness.next(items).key, steps.get(0).key);
    }

    @Test public void accessibilityStepExplainsRestrictedSetting() {
        String how = SetupHealth.howTo("control");
        assertTrue(how.contains("Jarvis control"));
        assertTrue(how.contains("Allow restricted settings"));
    }

    @Test public void permissionDialogFallsBackToSettingsAfterTwoDenials() {
        for (String k : new String[]{"mic", "contacts", "phone", "post"}) assertTrue(k, SetupHealth.isDialogPermission(k));
        for (String k : new String[]{"battery", "control", "gemini", "assistant", null}) assertFalse(String.valueOf(k), SetupHealth.isDialogPermission(k));
        // Never asked: show Android's dialog.
        assertFalse(SetupHealth.needsAppSettings(false, false, false));
        // Denied once: Android still shows the dialog (it wants an explanation first).
        assertFalse(SetupHealth.needsAppSettings(false, true, true));
        // Denied twice ("don't ask again"): the dialog never shows, so open App info.
        assertTrue(SetupHealth.needsAppSettings(false, true, false));
        // Already allowed: nothing to do.
        assertFalse(SetupHealth.needsAppSettings(true, true, false));
        assertTrue(SetupHealth.blockedHowTo("mic").contains("Permissions, then Microphone"));
        assertTrue(SetupHealth.blockedHowTo("phone").contains("Permissions, then Phone"));
        assertTrue(SetupHealth.blockedHowTo("post").contains("Permissions, then Notifications"));
    }

    private static List<String> names(List<SetupHealth.Group> g) {
        List<String> out = new ArrayList<>();
        for (SetupHealth.Group x : g) out.add(x.name);
        return out;
    }
}
