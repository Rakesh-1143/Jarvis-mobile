package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** What the bug lists still had open: statements about a call, "cancel message rahul", words lost to the name, calls to a number for later. */
public class Reword16Test {
    private static String read(String t) { VoiceCommand v = VoiceCommand.parse(t); return v.type + " " + v.target + "|" + v.message; }

    @Test public void haveToCall() {
        for (String t : new String[]{"i have to call priya", "i forgot to call priya", "i should call priya", "i was supposed to call priya"}) assertEquals(t, "CALL priya|", read(t));
        assertEquals("SEND_MESSAGE priya|", read("i have to message priya"));
        assertNull("with a time Jarvis offers a reminder", Reword16.said("i have to call priya at 5"));
        assertNull(Reword16.said("i have to call it a day"));
        assertNull(Reword16.said("i have to go"));
    }

    @Test public void cancelAMessage() {
        assertEquals("SCHEDULED_CANCEL rahul|", read("cancel message rahul"));
        assertEquals("SCHEDULED_CANCEL |", read("cancel message"));
        assertEquals("SCHEDULED_CANCEL |", read("cancel the message"));
    }

    @Test public void theWordsStayWhole() {
        assertEquals("SEND_MESSAGE amma|skip my gym reminder", read("message amma skip my gym reminder"));
        assertEquals("SEND_MESSAGE ravi|submit my form", read("message ravi submit my form"));
        assertEquals("SEND_MESSAGE rahul|tell me tomorrow", read("tell rahul tell me tomorrow"));
        assertEquals("SEND_MESSAGE rahul|no tell me tomorrow", read("tell rahul no tell me tomorrow"));
        for (String[] s : new String[][]{{"message amma bring my book", "SEND_MESSAGE amma|bring my book"}, {"message ravi the car is ready", "SEND_MESSAGE ravi|the car is ready"}, {"message ravi saying hi", "SEND_MESSAGE ravi|hi"}}) assertEquals(s[0], s[1], read(s[0]));
    }

    @Test public void aNumberForLater() {
        assertEquals("REMINDER_PLAN tomorrow 17:00|call 9876543210", read("call 9876543210 tomorrow at 5"));
        assertEquals("REMINDER_PLAN tomorrow 09:00|call 98765 43210", read("call 98765 43210 tomorrow"));
        assertEquals("CALL 9876543210|", read("call 9876543210"));
        assertEquals("remind me on 25 december to call 9876543210", ChangedMind.callThen("call 9876543210 on friday", java.time.LocalDate.of(2026, 12, 24)));
    }
}
