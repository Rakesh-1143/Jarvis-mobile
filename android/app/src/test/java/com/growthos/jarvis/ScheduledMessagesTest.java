package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class ScheduledMessagesTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.when + "] [" + c.target + "] [" + c.message + "]";
    }

    /** 7 December 2026 (a Monday) at hour:minute. */
    private static long at(int day, int hour, int minute) {
        Calendar c = Calendar.getInstance(); c.clear(); c.set(2026, Calendar.DECEMBER, day, hour, minute, 0); return c.getTimeInMillis();
    }

    @Test public void relativeTimesInEnglish() {
        assertEquals("SEND_LATER [in 600] [ravi] [hi]", said("after 10 min can you send WhatsApp message to ravi by saying hi"));
        assertEquals("SEND_LATER [in 600] [ravi] [hi]", said("After 10 minutes, send a WhatsApp message to Ravi saying hi."));
        assertEquals("SEND_LATER [in 600] [ravi] [hi]", said("hey jarvis after ten minutes send message to ravi saying hi"));
        assertEquals("SEND_LATER [in 1800] [amma] [i reached home]", said("after half an hour message amma saying i reached home"));
        assertEquals("SEND_LATER [in 3600] [ravi] [call me]", said("in an hour tell ravi that call me"));
        assertEquals("SEND_LATER [in 7200] [ravi kumar] [good night]", said("in 2 hours send good night to ravi kumar"));
        assertEquals("SEND_LATER [in 5400] [ravi] [hi]", said("after 1 hour 30 minutes send message to ravi saying hi"));
        assertEquals("SEND_LATER [in 900] [ravi] [hi]", said("15 minutes later send a message to ravi saying hi"));
    }

    @Test public void timeAfterTheName() {
        assertEquals("SEND_LATER [in 600] [ravi] [hi]", said("send hi to ravi after 10 minutes"));
        assertEquals("SEND_LATER [in 600] [ravi] [hi]", said("message ravi after 10 minutes saying hi"));
        assertEquals("SEND_LATER [today 17:00] [ravi] [happy birthday]", said("send a message to ravi at 5 pm saying happy birthday"));
        assertEquals("SEND_LATER [in 600] [ravi] [hi]", said("send whatsapp message to ravi saying hi after 10 minutes"));
        assertEquals("SEND_LATER [today 17:00] [ravi] [i will call you]", said("schedule a whatsapp message to ravi saying i will call you at 5 pm"));
    }

    @Test public void aTimeInsideTheWordsIsSentNow() {
        assertEquals("SEND_MESSAGE [] [ravi] [i will come in 10 minutes]", said("send a message to ravi saying i will come in 10 minutes"));
        assertEquals("SEND_MESSAGE [] [ravi] [meet me at 5 pm]", said("send a message to ravi saying meet me at 5 pm"));
        assertEquals("SEND_MESSAGE [] [ravi] [i will reach home after 10 minutes]", said("send a message to ravi saying i will reach home after 10 minutes"));
        assertEquals("SEND_MESSAGE [] [ravi] [hi]", said("send a message to ravi saying hi"));
    }

    @Test public void clockTimes() {
        assertEquals("SEND_LATER [today 17:00] [ravi] [hi]", said("at 5 pm send a whatsapp message to ravi saying hi"));
        assertEquals("SEND_LATER [today~ 05:30] [ravi] [hi]", said("at 5:30 send message to ravi saying hi"));
        assertEquals("SEND_LATER [today 21:00] [amma] [good night]", said("tonight at 9 send good night to amma"));
        assertEquals("SEND_LATER [tomorrow 09:00] [ravi] [happy birthday]", said("tomorrow at 9 am send a message to ravi saying happy birthday"));
        assertEquals("SEND_LATER [tomorrow 08:00] [amma] [good morning]", said("tomorrow morning send good morning to amma"));
        assertEquals("SEND_LATER [today 17:45] [ravi] [hi]", said("at 17:45 send message to ravi saying hi"));
        assertEquals("SEND_LATER [today 18:00] [ravi] [hi]", said("today evening at 6 message ravi saying hi"));
    }

    @Test public void telugu() {
        assertEquals("SEND_LATER [in 600] [ravi] [hi]", said("10 nimishala tarvata ravi ki hi ani message pampu"));
        assertEquals("SEND_LATER [in 600] [ravi] [hi]", said("padi nimishala taruvata ravi ki hi ani message pampu"));
        assertEquals("SEND_LATER [in 7200] [amma] [vastunna]", said("2 gantala tarvata amma ki vastunna ani message pampu"));
        assertEquals("SEND_LATER [in 1800] [ravi] [hi]", said("ara ganta tarvata ravi ki hi ani message pampu"));
        assertEquals("SEND_LATER [in 3600] [ravi] [hi]", said("oka ganta lo ravi ki message pampu hi"));
        assertEquals("SEND_LATER [today 17:00] [ravi] [hi]", said("sayantram 5 gantalaki ravi ki hi ani message pampu"));
        assertEquals("SEND_LATER [tomorrow 09:00] [amma] [good morning]", said("repu udayam 9 ki amma ki good morning ani message pampu"));
        assertEquals("SEND_LATER [in 600] [ravi] [hi]", said("ravi ki hi ani message pampu 10 nimishala tarvata"));
        // The words keep Telugu number words that are not a time.
        assertEquals("SEND_LATER [in 600] [ravi] [oka sari call cheyyi]", said("10 nimishala tarvata ravi ki oka sari call cheyyi ani message pampu"));
    }

    @Test public void otherCommandsAreUnchanged() {
        assertEquals("REMINDER", VoiceCommand.parse("remind me to call ravi in 10 minutes").type.name());
        assertEquals("REMINDER_PLAN", VoiceCommand.parse("remind me tomorrow at 9 to call ravi").type.name());
        assertEquals("TIMER", VoiceCommand.parse("set a timer for 10 minutes").type.name());
        assertEquals("SEND_MESSAGE", VoiceCommand.parse("ravi ki hi ani message pampu").type.name());
        assertEquals("AUTOMATION_SAVE", VoiceCommand.parse("every day at 10 pm turn on do not disturb").type.name());
        assertEquals("CANCEL", VoiceCommand.parse("cancel").type.name());
        // One job, not two: the "and" belongs to the words.
        assertTrue(VoiceCommand.stepTexts("after 10 minutes send a message to ravi saying hi and bye").isEmpty());
        assertEquals("SEND_LATER [in 600] [ravi] [hi and bye]", said("after 10 minutes send a message to ravi saying hi and bye"));
    }

    @Test public void listAndCancel() {
        assertEquals("SCHEDULED_LIST", VoiceCommand.parse("list my scheduled messages").type.name());
        assertEquals("SCHEDULED_LIST", VoiceCommand.parse("what are my pending whatsapp messages").type.name());
        assertEquals("SCHEDULED_LIST", VoiceCommand.parse("do i have any scheduled messages").type.name());
        assertEquals("SCHEDULED_LIST", VoiceCommand.parse("scheduled messages chupinchu").type.name());
        assertEquals("SCHEDULED_CANCEL [] [ravi] []", said("cancel the message to ravi"));
        assertEquals("SCHEDULED_CANCEL [] [ravi] []", said("don't send the message to ravi"));
        assertEquals("SCHEDULED_CANCEL [] [ravi] []", said("ravi ki message pampoddu"));
        assertEquals("SCHEDULED_CANCEL [] [ravi] []", said("ravi ki message cancel cheyyi"));
        assertEquals("SCHEDULED_CANCEL [] [all] []", said("cancel all scheduled messages"));
        assertEquals("SCHEDULED_CANCEL [] [] []", said("cancel the scheduled message"));
        assertTrue(VoiceCommand.isPrivate(VoiceCommand.Type.SEND_LATER));
        assertFalse(VoiceCommand.automationSafe(VoiceCommand.Type.SEND_LATER));
    }

    @Test public void whenItHappens() {
        long now = at(7, 12, 0);
        assertEquals(at(7, 12, 10), ScheduledMessages.at("in 600", now));
        assertEquals(at(7, 17, 0), ScheduledMessages.at("today 17:00", now));
        assertEquals(at(8, 9, 0), ScheduledMessages.at("today 09:00", now)); // 9 AM has passed: tomorrow
        assertEquals(at(7, 17, 30), ScheduledMessages.at("today~ 05:30", now)); // "at 5:30" at noon: this evening
        assertEquals(at(8, 9, 0), ScheduledMessages.at("today~ 09:00", at(7, 21, 30))); // "at 9" at 9:30 PM: tomorrow morning
        assertEquals(at(7, 12, 30), ScheduledMessages.at("today~ 12:30", at(7, 11, 0)));
        assertEquals(at(8, 17, 0), ScheduledMessages.at("tomorrow~ 05:00", now));
        assertEquals(at(8, 9, 0), ScheduledMessages.at("tomorrow~ 09:00", now));
        assertEquals(at(8, 9, 0), ScheduledMessages.at("tomorrow 09:00", now));
    }

    @Test public void describesAndChecksTimes() {
        long now = at(7, 12, 0);
        assertEquals("in 10 minutes", ScheduledMessages.describe(at(7, 12, 10), now));
        assertEquals("in 1 minute", ScheduledMessages.describe(at(7, 12, 1), now));
        assertEquals("in 1 hour and 30 minutes", ScheduledMessages.describe(at(7, 13, 30), now));
        assertEquals("in 2 hours", ScheduledMessages.describe(at(7, 14, 0), now));
        assertEquals("today at 5:00 PM", ScheduledMessages.describe(at(7, 17, 0), now));
        assertEquals("tomorrow at 9:00 AM", ScheduledMessages.describe(at(8, 9, 0), now));
        assertEquals("soon", ScheduledMessages.problem(now + 30_000, now));
        assertEquals("far", ScheduledMessages.problem(now + 367L * 24 * 3600_000, now));
        assertNull(ScheduledMessages.problem(now + 8L * 24 * 3600_000, now)); // a later day this year
        assertNull(ScheduledMessages.problem(now + 600_000, now));
        assertTrue(ScheduledMessages.stillSend(now - 5 * 60_000, now));
        assertFalse(ScheduledMessages.stillSend(now - 60 * 60_000, now));
    }

    @Test public void aGreetingSaysMorningOrNight() {
        assertEquals("today 09:00", ScheduledMessages.forWish("today~ 09:00", "good morning"));
        assertEquals("tomorrow 07:00", ScheduledMessages.forWish("tomorrow~ 07:00", "గుడ్ మార్నింగ్ అమ్మ"));
        assertEquals("tomorrow 21:00", ScheduledMessages.forWish("tomorrow~ 09:00", "good night"));
        for (String w : new String[]{"today~ 09:00", "today 21:00", "daily 09:00"}) assertEquals(w, ScheduledMessages.forWish(w, "hi"));
        assertEquals("today 21:00", ScheduledMessages.forWish("today 21:00", "good morning"));
    }

    @Test public void asksWhichContactWhenTheNameFitsSeveral() {
        List<String> two = Arrays.asList("Ravi Kumar", "Ravi Teja", "Amma", "Ravindra");
        assertEquals(Arrays.asList("Ravi Kumar", "Ravi Teja"), ScheduledMessages.sameName("ravi", two));
        assertEquals(Collections.emptyList(), ScheduledMessages.sameName("ravi", Arrays.asList("Ravi", "Ravi Kumar", "Ravi Teja"))); // plain "Ravi" exists
        assertEquals(Collections.emptyList(), ScheduledMessages.sameName("ravi kumar", two));
        assertEquals(Collections.emptyList(), ScheduledMessages.sameName("amma", two));
        assertEquals(Collections.emptyList(), ScheduledMessages.sameName("ravi", Arrays.asList("Ravi Kumar", "ravi kumar"))); // one person twice
        assertEquals("Boss, which ravi: Ravi Kumar or Ravi Teja?", ScheduledMessages.askWhich("ravi", Arrays.asList("Ravi Kumar", "Ravi Teja")));
        assertEquals(1, NameSuggest.pick("ravi teja", Arrays.asList("Ravi Kumar", "Ravi Teja")));
        assertEquals(0, NameSuggest.pick("the first one", Arrays.asList("Ravi Kumar", "Ravi Teja")));
    }

    @Test public void findsPendingMessagesByName() {
        List<String> names = Arrays.asList("Ravi Kumar", "Amma", "Ravi Teja");
        assertEquals(Arrays.asList(0, 2), ScheduledMessages.matching(names, "ravi"));
        assertEquals(Collections.singletonList(1), ScheduledMessages.matching(names, "amma"));
        assertEquals(Collections.singletonList(0), ScheduledMessages.matching(names, "ravi kumar"));
        assertEquals(Collections.emptyList(), ScheduledMessages.matching(names, "suresh"));
    }

    @Test public void whatToDoWhenTheTimeComes() {
        assertEquals(ScheduledMessages.Step.SEND, ScheduledMessages.step(true, true, false, false, false));
        assertEquals(ScheduledMessages.Step.UNLOCK_THEN_SEND, ScheduledMessages.step(true, true, true, false, false)); // swipe lock or Smart Lock
        assertEquals(ScheduledMessages.Step.WAIT_FOR_UNLOCK, ScheduledMessages.step(true, true, true, true, false)); // PIN or fingerprint
        assertEquals(ScheduledMessages.Step.TAP_TO_SEND, ScheduledMessages.step(true, false, false, false, false)); // Jarvis control off
        assertEquals(ScheduledMessages.Step.NO_WHATSAPP, ScheduledMessages.step(false, true, false, false, false));
        assertEquals(ScheduledMessages.Step.WAIT_BUSY, ScheduledMessages.step(true, true, false, false, true)); // in a call
        assertEquals("Sending your WhatsApp message to Ravi in 10 seconds.", ScheduledMessages.heads("Ravi", 10));
    }

    @Test public void replyOnlyToTheExactChat() {
        assertTrue(ScheduledMessages.sameChat("Ravi Kumar", "Ravi Kumar"));
        assertTrue(ScheduledMessages.sameChat("ravi kumar (3 messages)", "Ravi Kumar"));
        assertTrue(ScheduledMessages.sameChat("Ravi Kumar (2 new messages)", "Ravi Kumar"));
        assertFalse(ScheduledMessages.sameChat("Ravi", "Ravi Kumar"));
        assertFalse(ScheduledMessages.sameChat("Ravi Kumar Teja", "Ravi Kumar"));
        assertFalse(ScheduledMessages.sameChat("Family group", "Ravi Kumar"));
        assertFalse(ScheduledMessages.sameChat("", ""));
        assertFalse(ScheduledMessages.sameChat(null, "Ravi"));
    }

    @Test public void notSentBysurpriseAfterHalfAnHour() {
        long t = at(7, 15, 0);
        assertFalse(ScheduledMessages.tooLate(t, t + 29 * 60_000L));
        assertTrue(ScheduledMessages.tooLate(t, t + 31 * 60_000L));
        assertFalse(ScheduledMessages.tooLate(0, t)); // never fired
    }

    @Test public void saysWhyJarvisControlCouldNotPressSend() {
        assertNull(ScheduledMessages.controlProblem(true, true, -1));
        assertTrue(ScheduledMessages.controlProblem(true, false, -1).contains("Android stopped it"));
        assertTrue(ScheduledMessages.controlProblem(false, false, 60_000L).contains("payment app"));
        assertTrue(ScheduledMessages.controlProblem(false, false, 30L * 24 * 60 * 60_000L).contains("Jarvis control is off"));
        assertTrue(ScheduledMessages.controlProblem(false, false, -1).contains("Jarvis control is off"));
    }

    @Test public void aNotificationReplyNeverGoesToAnotherNumberWithTheSameName() {
        assertEquals(Boolean.TRUE, ScheduledMessages.sameNumber("+91 98765 43210", "919876543210@s.whatsapp.net"));
        assertEquals(Boolean.TRUE, ScheduledMessages.sameNumber("9876543210", null, "0|com.whatsapp|1|919876543210@s.whatsapp.net|10012"));
        assertEquals(Boolean.FALSE, ScheduledMessages.sameNumber("9876543210", "919999911111@s.whatsapp.net"));
        assertNull(ScheduledMessages.sameNumber("9876543210", "some-shortcut", null));
        assertNull(ScheduledMessages.sameNumber("", "919876543210@s.whatsapp.net"));
    }
}
