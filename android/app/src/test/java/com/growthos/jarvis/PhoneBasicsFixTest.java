package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

/** Bugs the owner hit on a real phone, found again by the virtual-phone checks (ScreenBasicsOnPhoneTest). */
public class PhoneBasicsFixTest {
    private static List<AppMatcher.App> phone(boolean claude) {
        List<AppMatcher.App> apps = new ArrayList<>();
        for (String[] p : new String[][]{{"Clock", "com.google.android.deskclock"}, {"Calculator", "com.google.android.calculator"},
                {"Settings", "com.android.settings"}, {"Chrome", "com.android.chrome"}, {"Calendar", "com.google.android.calendar"}})
            apps.add(new AppMatcher.App(p[0], p[1]));
        if (claude) apps.add(new AppMatcher.App("Claude", "com.anthropic.claude"));
        return apps;
    }

    @Test public void openCloudNeverOpensTheClock() {
        assertEquals("com.anthropic.claude", AppMatcher.matchSpoken("cloud", phone(true)).packageName);
        // Claude not installed: say so (or ask the brain), never open the Clock because "cloud" looks like "clock".
        assertNull(AppMatcher.matchSpoken("cloud", phone(false)));
        assertNull(AppMatcher.tolerant("claud", phone(false)));
        assertEquals("Clock", AppMatcher.matchSpoken("clock", phone(false)).label);
        assertEquals("Settings", AppMatcher.matchSpoken("settigns", phone(false)).label); // real slips still work
    }

    @Test public void threeLinesIsTheHamburgerMenuNotThreeDots() {
        VoiceCommand c = VoiceCommand.parse("click on the three lines");
        assertEquals(VoiceCommand.Type.TAP, c.type);
        assertEquals("top-left", ScreenControl.icon(c.target)[ScreenControl.icon(c.target).length - 1]);
        assertEquals("more options", VoiceCommand.parse("tap the three dots").target);
        assertEquals("menu", ScreenControl.icon(VoiceCommand.parse("tap on the hamburger").target)[0]);
    }

    @Test public void theTextAreaAtTheBottomIsTheTypingBox() {
        VoiceCommand c = VoiceCommand.parse("click on the text area at the bottom");
        assertEquals(VoiceCommand.Type.TAP, c.type);
        String[] wp = ScreenControl.place(c.target);
        assertEquals("bottom", wp[1]);
        org.junit.Assert.assertTrue(ScreenControl.textBox(wp[0]));
        for (String w : new String[]{"text box", "the message field", "typing area", "chat box", "input"}) org.junit.Assert.assertTrue(w, ScreenControl.textBox(w));
        for (String w : new String[]{"send", "more options", "textbooks", "settings"}) org.junit.Assert.assertFalse(w, ScreenControl.textBox(w));
    }
}
