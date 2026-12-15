package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import org.junit.Test;

/** Second review of round 12: messages without "saying", calls, switches, power menu, Hindi reminders, more answers. */
public class RoundTwelveReview2Test {

    private static void is(String heard, VoiceCommand.Type type, String target, String message) {
        VoiceCommand c = VoiceCommand.parse(heard);
        assertEquals(heard, type, c.type);
        assertEquals(heard + " (target)", target, c.target.trim());
        if (message != null) assertEquals(heard + " (message)", message, c.message.trim());
    }

    // ---- Messages to two- and three-word names, said without "saying" ----

    @Test public void twoWordNamesAreSplitFromTheMessage() {
        is("send whatsapp to ravi kumar I am late", VoiceCommand.Type.SEND_MESSAGE, "ravi kumar", "i am late");
        is("whatsapp ravi kumar i'm late", VoiceCommand.Type.SEND_MESSAGE, "ravi kumar", "i'm late");
        is("text priya sharma call me", VoiceCommand.Type.SEND_MESSAGE, "priya sharma", "call me");
        is("text priya sharma i am late", VoiceCommand.Type.SEND_MESSAGE, "priya sharma", "i am late");
        is("message to mom and dad I'm coming", VoiceCommand.Type.SEND_MESSAGE, "mom and dad", "i'm coming");
        is("whatsapp to ravi kumar", VoiceCommand.Type.SEND_MESSAGE, "ravi kumar", null);
    }

    @Test public void oneWordNamesStillWork() {
        is("send whatsapp to ravi I am late", VoiceCommand.Type.SEND_MESSAGE, "ravi", "i am late");
        is("send whatsapp to ravi i'm coming", VoiceCommand.Type.SEND_MESSAGE, "ravi", "i'm coming");
        is("text priya call me", VoiceCommand.Type.SEND_MESSAGE, "priya", "call me");
        is("message ravi", VoiceCommand.Type.SEND_MESSAGE, "ravi", null);
    }

    @Test public void appAndStatusWordsAreNotNames() {
        for (String s : new String[]{"text later", "message later", "message deleted", "whatsapp web i want to open",
                "whatsapp status i want to see", "message everyone i'm late", "text mom now i'm coming", "message to ravi later",
                "text me later", "message received", "whatsapp web"})
            assertNotEquals(s, VoiceCommand.Type.SEND_MESSAGE, VoiceCommand.parse(s).type);
    }

    // ---- Calls ----

    @Test public void aCallWithATimeIsAReminderNotACallNow() {
        is("give a call to ravi at 5 pm", VoiceCommand.Type.REMINDER, "17:00", "call ravi");
        is("put a call to ravi in 10 minutes", VoiceCommand.Type.REMINDER, "+600", "call ravi");
        assertEquals("remind me tomorrow at 5 to call ravi", Phrasings.rewrite("give a call to ravi tomorrow at 5"));
        for (String s : new String[]{"place a call to ravi later", "give a call to ravi tomorrow at 5", "call of duty", "call of duty mobile"})
            assertNotEquals(s, VoiceCommand.Type.CALL, VoiceCommand.parse(s).type);
        assertEquals("open call of duty", Phrasings.rewrite("call of duty"));
        for (String s : new String[]{"place a call to ravi later", "give a call to ravi tomorrow at 5"})
            assertNotEquals(s, VoiceCommand.Type.CALL, VoiceCommand.parse(s).type);
        is("put a call to ravi", VoiceCommand.Type.CALL, "ravi", null);
        is("dial papa's number", VoiceCommand.Type.CALL, "papa", null);
    }

    @Test public void whatsappPeCallIsAWhatsAppCall() {
        is("whatsapp pe ravi ko call karo", VoiceCommand.Type.WHATSAPP_CALL, "ravi", "voice");
        is("whatsapp pe ravi ko video call karo", VoiceCommand.Type.WHATSAPP_CALL, "ravi", "video");
        is("whatsapp se ravi ko message bhejo ki main late hu", VoiceCommand.Type.SEND_MESSAGE, "ravi", "main late hu");
    }

    // ---- Switches and the power menu ----

    @Test public void onOffOnlyForSwitches() {
        for (String s : new String[]{"on the record", "off the record", "on the way home", "on the phone with ravi", "on my way", "off the hook"})
            assertEquals(s, VoiceCommand.Type.UNKNOWN, VoiceCommand.parse(s).type);
        is("on the wifi", VoiceCommand.Type.TOGGLE, "wifi", "on");
    }

    @Test public void restartOnlyOpensThePowerMenu() {
        for (String s : new String[]{"restart the phone", "switch off the phone", "turn off my phone", "shut down the phone"})
            is(s, VoiceCommand.Type.PHONE_ACTION, "power_menu", null);
        assertNotEquals(VoiceCommand.Type.PHONE_ACTION, VoiceCommand.parse("switch off the phone after 10 minutes").type);
    }

    // ---- Hindi reminders that cancel or refuse are not new reminders ----

    @Test public void cancellingAHindiReminderIsNotANewOne() {
        for (String s : new String[]{"5 baje wala yaad dilana band karo", "kal 10 baje yaad dilana mat", "5 baje yaad dilana cancel karo",
                "kya maine 5 baje yaad dilana bola tha"})
            assertEquals(s, s, SaidInIndia.reminder(s));
        assertTrue(SaidInIndia.reminder("yaad dilana kal 10 baje meeting hai").startsWith("remind me "));
    }

    // ---- More answers ----

    @Test public void otherCommandsAreNotTipSplitOrAge() {
        assertEquals(VoiceCommand.Type.CALCULATE, VoiceCommand.parse("15 percent of 2400").type);
        assertEquals("split_screen", VoiceCommand.parse("split screen").target);
        for (String s : new String[]{"split 2 apps", "how old is the universe", "split 1500 between 0 people", "split 100 between 1 person"})
            assertNull(s, MoreAnswers.parse(s));
    }

    @Test public void hugeAmountsAreSaidNotCrashed() {
        String a = MoreAnswers.answer("more:split:99999999999999999999:4", LocalDate.of(2026, 12, 13));
        assertTrue(a, a.contains("24,999,999,999,999,999,999.75") || a.contains("25,000,000,000,000,000,000"));
        assertFalse(MoreAnswers.answer("more:tip:20:99999999999999999999999999", LocalDate.of(2026, 12, 13)).contains("couldn't"));
    }

    @Test public void leapDayAndFutureDates() {
        LocalDate today = LocalDate.of(2026, 12, 13);
        String a = MoreAnswers.answer("more:since:02-29", today);
        assertTrue(a, a.contains("29 February 2024"));
        assertTrue(MoreAnswers.answer("more:since:2030-01-01", today).contains("away"));
        assertTrue(MoreAnswers.answer("more:since:12-25", today).contains("25 December 2025"));
        assertTrue(MoreAnswers.answer("more:age:2030", today).contains("hasn't come"));
        assertTrue(MoreAnswers.answer("more:since:02-30", today).contains("couldn't")); // no such date: no endless loop
    }

    @Test public void someoneElsesAgeDoesNotSayYou() {
        String heard = "how old is my son born in 2015";
        assertEquals("more:age:2015", MoreAnswers.parse(heard)[1]);
        assertTrue(MoreAnswers.aboutSomeoneElse(heard));
        assertFalse(MoreAnswers.aboutSomeoneElse("how old am i if i was born in 1995"));
        String a = MoreAnswers.answer("more:age:2015", heard, LocalDate.of(2026, 12, 13));
        assertFalse(a, a.contains("you"));
        assertTrue(a, a.contains("11"));
        String b = MoreAnswers.answer("more:age:2015-03-05", "how old is my daughter born on 5 march 2015", LocalDate.of(2026, 12, 13));
        assertFalse(b, b.contains("you"));
        assertTrue(MoreAnswers.answer("more:age:1995", "how old am i if i was born in 1995", LocalDate.of(2026, 12, 13)).contains("you turn 31"));
    }
}
