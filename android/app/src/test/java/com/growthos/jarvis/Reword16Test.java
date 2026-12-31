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

    /** Nothing understood a time said before the call. */
    @Test public void theTimeFirst() {
        assertEquals("REMINDER 21:00|call ravi", read("tonight at 9 call ravi"));
        assertEquals("REMINDER 17:00|call ravi", read("at 5 pm call ravi"));
        assertEquals("REMINDER +600|call ravi", read("in 10 minutes call ravi"));
        assertEquals("REMINDER_PLAN tomorrow 09:00|call ravi", read("tomorrow call ravi"));
        assertEquals("REMINDER_PLAN tomorrow 09:00|call ravi", read("at 9 am tomorrow call ravi"));
        assertNull(Reword16.said("at 5 call it a day"));
        assertNull(Reword16.said("at 5 pm call ravi and amma"));
    }

    @Test public void everyNightAtTheEnd() {
        for (String t : new String[]{"turn on dnd every night at 10", "turn on dnd at 10 every night", "every night at 10 turn on dnd"}) assertEquals(t, "AUTOMATION_SAVE time:daily 22:00|turn on dnd", read(t));
        assertEquals("AUTOMATION_SAVE time:daily 22:00|turn off wifi", read("turn off wifi every day at 10 pm"));
    }

    @Test public void wishes() {
        assertEquals("SEND_MESSAGE ravi|very happy new year", read("wish ravi a very happy new year"));
        assertEquals("SEND_MESSAGE ravi and priya|happy new year", read("wish ravi and priya happy new year"));
        assertEquals("SEND_MESSAGE ravi|happy birthday", read("wish ravi happy birthday"));
        assertEquals("INFO daily12:wish:Happy New Year|", read("wish you a happy new year"));
    }

    /** On 31 December the answer is in hours, on other days in days. */
    @Test public void howLongToNewYear() {
        assertEquals("how long until midnight", Reword16.newYear(java.time.LocalDate.of(2026, 12, 31)));
        assertEquals("how many days until new year", Reword16.newYear(java.time.LocalDate.of(2026, 12, 30)));
        String now = Reword16.newYear(java.time.LocalDate.now());
        for (String t : new String[]{"how many hours until new year", "how much time left for new year", "time left for new year", "new year ki inka entha time undi", "new year ke liye kitna time bacha hai"}) assertEquals(t, read(now), read(t));
    }
}
