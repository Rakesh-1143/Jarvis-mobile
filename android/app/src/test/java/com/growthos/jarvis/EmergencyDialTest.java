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

    @Test public void showMeMyThings() {
        assertEquals("BRIEFING||", w("show me my day"));
        assertEquals("BRIEFING||", w("how does my day look"));
        assertEquals("CALENDAR|today|", w("show me my calendar"));
        assertEquals("MISSED_CALLS||", w("show me my missed calls"));
        assertEquals("RECENTS||", w("show me my recent apps"));
        assertEquals("OPEN_APP|contacts|", w("show me my contacts"));
        assertEquals("SETTINGS|data usage|", w("show me my data usage"));
    }

    @Test public void systemUpdatePage() {
        for (String x : new String[]{"check for updates", "check for system update", "update my phone", "is there a software update", "system update"})
            assertEquals(x, "INFO|moto14:update|", w(x));
        assertNull(SystemUpdate.parse("update whatsapp"));
        assertNull(SystemUpdate.parse("any updates from ravi"));
        assertEquals("Here's system update, Boss. Tap check for update.", SystemUpdate.words(true));
    }

    @Test public void plainIWantToAsks() {
        assertEquals("WEATHER||", w("i want to know the weather"));
        assertEquals("OPEN_APP|photos|", w("i want to see my photos"));
        assertEquals("NAVIGATE|the airport|", w("i need directions to the airport"));
        assertEquals("TIMER|600|", w("i need a timer for 10 minutes"));
        assertEquals("ALARM|06:00|", w("i need an alarm for 6 am"));
        assertEquals("OPEN_APP|youtube|", w("i want to watch youtube"));
        assertEquals("OPEN_APP|netflix|", w("i wanna watch netflix"));
        assertEquals("ALARM|07:00|", w("do me a favour and set an alarm for 7"));
        assertEquals("CALL|amma|", w("do me a favor and call amma"));
    }

    @Test public void askSomeoneSomething() {
        String[][] c = {{"ask ravi if he's coming", "ravi|are you coming"}, {"ask amma if she can pick me up", "amma|can you pick me up"},
                {"ask ravi if he wants tea", "ravi|do you want tea"}, {"ask ravi if he has the keys", "ravi|do you have the keys"},
                {"ask amma if she has eaten", "amma|have you eaten"}, {"ask ravi what time he's coming", "ravi|what time are you coming"},
                {"ask amma what to buy", "amma|what should i buy"}, {"ask ravi kumar to send the file", "ravi kumar|please send the file"}};
        for (String[] x : c) assertEquals(x[0], "SEND_MESSAGE|" + x[1], w(x[0]));
        assertEquals("ASK_APP|claude|write a poem", w("ask cloud to write a poem"));
        assertEquals("ASK_APP|chatgpt|write a poem", w("ask chatgpt to write a poem"));
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("ask me later").type);
    }
}
