package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** "announce calls" / "stop announcing calls" switch the caller's name on ringing; Moto settings words. */
public class CallAnnounceTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void onAndOff() {
        assertEquals("INFO|moto14:callannounce|on", said("announce calls"));
        assertEquals("INFO|moto14:callannounce|on", said("turn on caller name announcement"));
        assertEquals("INFO|moto14:callannounce|off", said("stop announcing calls"));
        assertEquals("INFO|moto14:callannounce|off", said("don't tell me who's calling"));
        assertEquals("CALL|amma|", said("call amma"));
        assertNull(CallAnnounce.parse("missed calls"));
        assertEquals("Okay Boss, I'll say who's calling when the phone rings.", CallAnnounce.words(true));
    }

    @Test public void settingsWords() {
        assertEquals("INFO|moto14:page|moto|gesture navigation", said("turn on 3 button navigation"));
        assertEquals("SETTINGS|battery|", said("turn on adaptive battery"));
        assertEquals("OPEN_SCREEN|sound|", said("set a song as ringtone"));
        assertEquals("INFO|voice13:aloud_on|", said("announce messages"));
    }

    @Test public void tellMeWhenSomebodyCalls() {
        for (String t : new String[]{"tell me when ravi calls", "tell me if someone calls", "notify me when amma calls me", "ravi ka call aaye to batana", "koi call kare to batana", "ravi call chesthe cheppu", "evaraina call cheste cheppu"}) {
            VoiceCommand v = VoiceCommand.parse(t);
            assertEquals(t, "moto14:callannounce on", v.target + " " + v.message);
        }
        for (String t : new String[]{"tell me when to call ravi", "tell ravi when amma calls", "remind me when ravi calls", "call ravi", "ravi call cheste cheppu ani message chey"}) assertFalse(t, "moto14:callannounce".equals(VoiceCommand.parse(t).target));
    }
}
