package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class PlaceReminderTest {
    private static String parse(String x) { VoiceCommand v = VoiceCommand.parse(x); return v.type + "|" + v.target + "|" + v.message; }

    @Test public void placeRemindersAskForATimeInsteadOfSendingNow() {
        assertEquals("INFO|moto14:place|call ravi", parse("remind me to call ravi when i reach home"));
        assertEquals("INFO|moto14:place|send the report", parse("remind me when i reach office to send the report"));
        assertEquals("INFO|moto14:place|message ravi", parse("send a message to ravi when i reach office"));
        assertEquals("SEND_MESSAGE|ravi|i reached home", parse("send message to ravi i reached home"));
        assertNull(PlaceReminder.parse("remind me to call ravi at 5 pm"));
        assertEquals("Boss, I can't tell when you get somewhere, because I don't use your location. Say a time instead, like: remind me at 7 PM to call ravi.", PlaceReminder.words("call ravi"));
    }

    @Test public void bedtimeAndSpendingWordings() {
        assertEquals("REMINDER|22:00|take medicine", parse("remind me before i sleep to take medicine"));
        assertEquals("REMINDER|22:00|take medicine", parse("remind me to take medicine before bed"));
        assertEquals("EXPENSE_ADD|500|petrol", parse("add 500 for petrol"));
        assertEquals("EXPENSE_ADD|300|groceries", parse("paid 300 for groceries"));
    }
}
