package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** More Moto features by name (peek display, chop chop, twist for camera), backups and a charge limit said without "percent". */
public class MotoGesturesTest {
    private static String page(String t) { VoiceCommand c = VoiceCommand.parse(t); return "moto14:page".equals(c.target) ? c.message : c.type + ""; }

    @Test public void motoFeatures() {
        assertEquals("moto|peek display", page("turn on peak display"));
        assertEquals("moto|chop chop", page("chop chop for flashlight"));
        assertEquals("moto|chop chop", page("chop for the torch"));
        assertEquals("moto|twist for camera", page("twist to open camera"));
        assertEquals("moto|moto gestures", page("open moto actions"));
        assertEquals("moto|gesture navigation", page("turn on gesture navigation"));
        assertEquals("moto|flip for do not disturb", page("flip to silence"));
    }

    @Test public void backupAndCharge() {
        assertEquals("backup", page("backup my phone"));
        assertEquals("backup", page("is my phone backed up"));
        assertEquals("charge", page("stop charging at 80"));
    }

    @Test public void motoAppParts() {
        assertEquals("moto|family space", page("open family space"));
        assertEquals("moto|moto secure", page("turn on moto secure"));
        assertEquals("Boss, Family space is in the Moto app. Open it from the list there.", PhonePages.motoWords("family space", true));
    }

    @Test public void soundAndDisplayPages() {
        assertEquals("dolby", page("turn on dolby atmos"));
        assertEquals("dolby", page("open equalizer"));
        assertEquals("display", page("set refresh rate to 120"));
        assertEquals("display", page("turn on 120hz"));
        assertEquals("display", page("change screen timeout"));
        assertEquals("SCREEN_TIMEOUT", page("set screen timeout to 2 minutes"));
        assertEquals("OPEN_SCREEN", page("set a new ringtone"));
        assertEquals("ring", page("turn on vibration for calls"));
    }

    @Test public void words() {
        assertEquals("Boss, Peek display is in the Moto app, under Display. Switch it on there.", PhonePages.motoWords("peek display", true));
        assertTrue(PhonePages.motoWords("gesture navigation", false).contains("System navigation"));
    }
}
