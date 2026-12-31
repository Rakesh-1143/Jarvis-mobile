package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import org.junit.Test;

/** A repeat that messages and calls can't have is said so, never done once or now ({@link SetTimes}). */
public class SetTimesTest {
    private static String cant(String t) { return SetTimes.cant(t, VoiceCommand.parse(t)); }

    @Test public void aRepeatMessagesCantHaveIsRefused() {
        for (String t : new String[]{"send good morning to amma every 2 days at 7 am", "send good morning to amma every 3 months at 7 am", "send good morning to amma every monday and thursday at 7 am",
                "send amma happy birthday every monday and thursday at 9 am", "send amma good morning every 2nd saturday at 9 am", "send amma good morning every day except sunday at 7 am",
                "send good morning to amma on alternate days at 7 am", "send amma good morning every 2 days", "send amma good morning every 2 days at half past 6", "send good morning to amma and nanna every monday and thursday at 7 am",
                "call amma and send good morning to nanna every 2 days at 7 am"}) {
            assertNotNull(t, cant(t));
            assertTrue(t, cant(t).contains("I haven't set anything"));
        }
    }

    @Test public void aCallAtSetTimesIsNotACallNow() {
        for (String t : new String[]{"call amma every monday and thursday at 6 pm", "roju 9 ki amma ki call chey", "har somvar aur guruvar ko 6 baje amma ko call karo"}) assertNotNull(t, cant(t));
        for (String t : new String[]{"call amma", "call ravi kumar", "amma ki call chey"}) assertNull(t, cant(t));
    }

    @Test public void everyoneIsMoreThanJarvisCanMessage() {
        for (String t : new String[]{"send happy new year to everyone", "message everyone happy new year", "wish everyone happy new year", "sabko happy new year bhejo", "andariki happy new year pampu", "priya ko chhodkar sabko happy new year bhejo", "tell everyone i am late"}) {
            assertNotNull(t, cant(t));
            assertTrue(t, cant(t).contains("up to 3 chats"));
        }
        assertTrue(cant("send hi to priya until she replies").contains("I haven't sent anything"));
        for (String t : new String[]{"tell ravi everyone is coming", "message ravi sabko bolo", "send happy new year to the family group", "message everyone in the family group", "remind me to message everyone"}) assertNull(t, cant(t));
    }

    @Test public void otherMessagesAreLeftAlone() {
        for (String t : new String[]{"send good morning to amma every weekday at 7 am", "send good morning to amma every day at 7 am", "every monday at 10 send good morning to ravi", "send amma happy birthday tomorrow at 9 am",
                "message ravi saying i go to the gym every 2 days at 7 am", "message ravi i go to the gym every monday and thursday at 6", "send hi to ravi", "message ravi i go there every 2 days", "remind me every monday and thursday at 6 pm to go to the gym",
                "tell amma to remind me every monday and thursday at 6"}) assertNull(t, cant(t));
    }

    @Test public void repeatsAMessageCanHaveAreSet() {
        String[][] all = {{"good morning on weekdays at 9 am", "weekdays 09:00"}, {"prathi roju 7 am ki good morning", "daily 07:00"}, {"roz 7 baje good morning", "daily 07:00"}, {"good morning every day at 7 am", "daily 07:00"}};
        for (String[] a : all) {
            AskUnclear.Ask k = EndsInTime.ask("", VoiceCommand.message("amma", a[0]), LocalDate.of(2026, 12, 24));
            assertNotNull(a[0], k);
            assertNull(a[0], k.question);
            assertEquals(a[0], "good morning@" + a[1], k.done("").message + "@" + k.done("").when);
        }
    }

    @Test public void goodMorningStaysInTheReminder() {
        VoiceCommand c = VoiceCommand.parse("remind me every weekday at 8 am to message amma saying good morning");
        assertEquals("on:12345 08:00|message amma saying good morning", c.target + "|" + c.message);
    }
}
