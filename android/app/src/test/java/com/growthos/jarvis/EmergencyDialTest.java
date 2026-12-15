package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** "Call an ambulance" opens 108 on the dialer at once; "reply to Ravi's message" means Ravi. */
public class EmergencyDialTest {
    private static String w(String s) { VoiceCommand v = VoiceCommand.parse(s); return v.type + "|" + v.target + "|" + v.message; }

    @Test public void emergencyNumbersOnTheDialer() {
        for (String x : new String[]{"call ambulance", "call an ambulance now", "i need an ambulance", "ambulance bulao"})
            assertEquals(x, "INFO|moto14:sos|108", w(x));
        for (String x : new String[]{"call the police", "police ko call karo", "call emergency", "emergency call"})
            assertEquals(x, "INFO|moto14:sos|112", w(x));
        assertEquals("INFO|moto14:sos|101", w("call the fire brigade"));
        assertEquals("CALL|112|", w("call 112"));
        assertEquals("CALL|ravi|", w("call ravi"));
        assertNull(EmergencyDial.parse("what's the police number"));
        assertNull(EmergencyDial.parse("fire"));
        assertEquals("Ambulance, 1 0 8, is ready on the dialer, Boss. Tap call.", EmergencyDial.words("108"));
        assertEquals("Emergency, 1 1 2, is ready on the dialer, Boss. Tap call.", EmergencyDial.words("112"));
    }

    @Test public void replyToSomeonesMessage() {
        assertEquals("SEND_MESSAGE|ravi|ok", w("reply to ravi's message saying ok"));
        assertEquals("SEND_MESSAGE|amma|", w("reply to amma's message"));
        assertEquals("SEND_MESSAGE|ravi kumar|i'll call you back", w("reply to ravi kumar's message saying i'll call you back"));
        assertEquals("SEND_MESSAGE|ravi|yes", w("reply to ravi's whatsapp message saying yes"));
    }
}
