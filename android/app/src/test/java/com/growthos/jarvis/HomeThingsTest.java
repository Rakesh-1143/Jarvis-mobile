package com.growthos.jarvis;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/** One honest line for a fan, a TV or an OTP, and nothing for what Jarvis can do. */
public class HomeThingsTest {
    private static final List<AppMatcher.App> NONE = Collections.singletonList(new AppMatcher.App("WhatsApp", "com.whatsapp")), SMART = Arrays.asList(NONE.get(0), new AppMatcher.App("Google Home", "com.google.home"));

    private static String cant(String t, List<AppMatcher.App> apps) { return HomeThings.cant(t, VoiceCommand.parse(t), () -> apps); }

    @Test public void thingsInTheHouse() {
        for (String t : new String[]{"turn on the fan", "fan on karo", "fan on chey", "ac band karo", "turn off the ac", "tv on karo", "switch off the lights", "geyser on karo", "bedroom light off karo", "tube light on karo", "start the washing machine", "open the garage door", "lock the door", "fan chalao"}) {
            assertNotNull(t, cant(t, NONE));
            assertTrue(t, cant(t, NONE).startsWith("Boss, I can't reach the "));
            assertNull("an app may do it: " + t, cant(t, SMART));
        }
        assertTrue(cant("ac band karo", NONE).contains("the AC from"));
    }

    private static String byApp(String t, String... apps) {
        List<AppMatcher.App> on = new java.util.ArrayList<>(NONE);
        for (String a : apps) on.add(new AppMatcher.App(a, "x." + a));
        VoiceCommand c = HomeThings.byApp(t, VoiceCommand.parse(t), () -> on);
        if (c != null) { assertTrue(c.type == VoiceCommand.Type.SCREEN_TASK && c.target.isEmpty()); return c.message; }
        return null;
    }

    @Test public void anAppForTheHouseDoesIt() {
        org.junit.Assert.assertEquals("open Google Home and turn on the bedroom light", byApp("turn on the bedroom light", "Smart Life", "Google Home"));
        org.junit.Assert.assertEquals("open Smart Life and turn off the fan", byApp("fan band karo", "Smart Life"));
        org.junit.Assert.assertEquals("open Atomberg Home and turn on the fan", byApp("fan on chey", "Atomberg Home"));
        org.junit.Assert.assertEquals("open Google Home and turn off the lights", byApp("switch off the lights", "Google Home"));
        assertNull("no such app", byApp("turn on the fan"));
        assertNull("a TV remote is no such app", byApp("turn on the fan", "Mi Remote", "Fire TV"));
        for (String t : new String[]{"turn on the gas stove", "oven on karo", "start the washing machine now please boss", "turn on the torch", "light on karo", "open the door", "what's my otp", "remind me to turn off the fan", "turn on wifi"}) assertNull(t, byApp(t, "Google Home"));
    }

    @Test public void whatJarvisCanDoIsLeftAlone() {
        for (String t : new String[]{"turn on the light", "light on karo", "turn on the torch", "turn on wifi", "open youtube", "play fan songs", "open tv", "remind me to turn off the ac", "message ravi turn on the fan", "set the ac to 24", "turn on the radio", "turn off the alarm", "open jio tv"}) assertNull(t, cant(t, NONE));
        assertNull("an app of that name", HomeThings.cant("start the vacuum", VoiceCommand.parse("start the vacuum"), () -> Collections.singletonList(new AppMatcher.App("The Vacuum", "a.b"))));
    }

    @Test public void codesAreNeverRead() {
        for (String t : new String[]{"what's my otp", "whats my otp", "what is my otp", "read my otp", "naa otp cheppu", "mera otp batao", "otp cheppu"}) assertTrue(t, cant(t, NONE).startsWith("Boss, I never read OTPs"));
        for (String t : new String[]{"what is an otp", "otp kya hai", "otp enti", "copy the otp"}) assertNull(t, cant(t, NONE));
    }
}
