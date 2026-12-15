package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

/** Round 12 leftovers: wordings that called someone or went to the wrong contact. Pure Java, no Android calls. */
public class RoundTwelveLeftovers2Test {

    private static VoiceCommand p(String s) { return VoiceCommand.parse(s); }

    @Test public void phoneSilentLaterNeverCalls() {
        for (String s : new String[] {"phone silent tonight", "phone silent at night", "mobile vibrate mode tonight", "phone off tonight"}) {
            assertEquals(s, VoiceCommand.Type.UNKNOWN, p(s).type);
        }
        assertEquals(VoiceCommand.Type.RINGER, p("phone silent").type);
        assertEquals(VoiceCommand.Type.CALL, p("phone ravi").type);
    }

    @Test public void ringAlarmNeverCalls() {
        assertEquals(VoiceCommand.Type.UNKNOWN, p("ring alarm at night").type);
        assertEquals(VoiceCommand.Type.UNKNOWN, p("ring alarm").type);
        VoiceCommand at = p("ring the alarm at 6 am");
        assertEquals(VoiceCommand.Type.ALARM, at.type);
        assertEquals("06:00", at.target);
    }

    @Test public void callBackLaterIsNotAContact() {
        assertEquals(VoiceCommand.Type.UNKNOWN, p("call back later").type);
        assertNotEquals(VoiceCommand.Type.UNKNOWN, p("call back").type);
    }

    @Test public void baadMeinIsNotPartOfTheName() {
        VoiceCommand c = p("baad mein ravi ko message karo ki main aa raha hoon");
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, c.type);
        assertEquals("ravi", c.target);
        assertEquals("main aa raha hoon", c.message);
    }

    @Test public void mujheCallKarnaAtFiveIsAnAlarm() {
        VoiceCommand en = p("call me tomorrow at 5"), hi = p("mujhe kal 5 baje call karna");
        assertEquals(VoiceCommand.Type.ALARM, hi.type);
        assertEquals(en.type + "|" + en.target, hi.type + "|" + hi.target);
        VoiceCommand pm = p("mujhe kal shaam 5 baje call karo");
        assertEquals(VoiceCommand.Type.ALARM, pm.type);
        assertEquals("17:00", pm.target);
        assertEquals("mujhe kal subah call karna", HeardGaps.fix("mujhe kal subah call karna"));
    }

    @Test public void teluguDanglingAniIsDropped() {
        for (String s : new String[] {"ravi ki message pampu 25 nimishalu lo vastanu ani", "ravi ki whatsapp lo message pampu 25 nimishalu lo vastanu ani",
                "ravi ki message pampu ani 25 nimishalu lo vastanu"}) {
            VoiceCommand c = p(s);
            assertEquals(s, VoiceCommand.Type.SEND_MESSAGE, c.type);
            assertEquals(s, "ravi", c.target);
            assertEquals(s, "25 nimishalu lo vastanu", c.message);
        }
        assertEquals("hi", p("ravi ki message pampu hi").message);
    }
}
