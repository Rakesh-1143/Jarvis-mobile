package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "we are out of sugar", "doodh khatam ho gaya", "buy milk": the item goes on the shopping list (nothing is ordered). */
public class OutOfGroceriesTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void goesOnTheList() {
        assertEquals("LIST_ADD|shopping|eggs", said("i need to buy eggs"));
        assertEquals("LIST_ADD|shopping|milk", said("buy milk"));
        assertEquals("LIST_ADD|shopping|sugar", said("we are out of sugar"));
        assertEquals("LIST_ADD|shopping|rice", said("we are running low on rice"));
        assertEquals("LIST_ADD|shopping|doodh", said("doodh khatam ho gaya"));
        assertEquals("LIST_ADD|shopping|paalu", said("paalu aipoyindi"));
    }

    @Test public void othersStay() {
        assertEquals("BATTERY||", said("battery khatam ho gayi"));
        assertEquals("DND|off|", said("meeting khatam ho gayi"));
        assertEquals("UNKNOWN", VoiceCommand.parse("buy a phone").type.toString());
        assertEquals("INFO|moto14:grocery|milk", said("order milk"));
    }
}
