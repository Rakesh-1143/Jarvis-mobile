package com.growthos.jarvis;

import static org.junit.Assert.*;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

/** What the owner says they have or must do is answered with the offer of a reminder; "before my meeting" looks in the calendar. */
public class PlansTest {
    /** A Thursday at two in the afternoon. */
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 31, 14, 0);

    private static AskUnclear.Ask ask(String said) { return AskUnclear.of(said, VoiceCommand.parse(said), NOW); }
    private static String q(String said) { AskUnclear.Ask a = ask(said); return a == null ? null : a.question; }
    private static String to(String said, String answer) { VoiceCommand v = ask(said).done(answer); return v == null ? null : v.type + "|" + v.target + "|" + v.message; }

    @Test public void offersAReminderALittleBefore() {
        assertEquals("Shall I remind you tomorrow at 4:45 PM, Boss?", q("I have a meeting tomorrow at 5"));
        assertEquals("Shall I remind you tomorrow at 10:30 AM, Boss?", q("I have a doctor appointment on Friday at 11"));
        assertEquals("Shall I remind you today at 4:45 PM, Boss?", q("i have a meeting at 5"));
        assertEquals("a flight needs three hours", "Shall I remind you tomorrow at 3:00 AM, Boss?", q("my flight is at 6 am tomorrow"));
        assertEquals("a train an hour", "Shall I remind you today at 8:00 PM, Boss?", q("my train is at 9 pm today"));
        assertEquals("a call when it is due", "Shall I remind you today at 6:00 PM, Boss?", q("i have to call amma at 6"));
        assertEquals("no time said", "Shall I remind you tomorrow at 9:00 AM, Boss?", q("i need to pay the rent tomorrow"));
    }

    @Test public void inTeluguAndHindi() {
        for (String t : new String[]{"naaku repu 5 ki meeting undi", "kal 5 baje meri meeting hai", "రేపు ఐదు గంటలకు మీటింగ్ ఉంది", "कल पांच बजे मीटिंग है"}) assertEquals(t, "Shall I remind you tomorrow at 4:45 PM, Boss?", q(t));
        for (String t : new String[]{"repu 10 gantalaku doctor daggariki vellali", "రేపు పది గంటలకు డాక్టర్ దగ్గరికి వెళ్ళాలి"}) assertEquals(t, "Shall I remind you tomorrow at 9:30 AM, Boss?", q(t));
        // it started the way to a place called "kal 6 baje airport"
        assertEquals("Shall I remind you tomorrow at 3:00 PM, Boss?", q("mujhe kal 6 baje airport jana hai"));
        assertEquals("the owner's own letters", "REMINDER_PLAN|tomorrow 10:30|డాక్టర్ అపాయింట్మెంట్ at 11:00 AM", to("నాకు రేపు 11 గంటలకు డాక్టర్ అపాయింట్మెంట్ ఉంది", "yes"));
    }

    @Test public void theAnswers() {
        String said = "i have a meeting with ravi tomorrow at 5";
        assertEquals("REMINDER_PLAN|tomorrow 16:45|your meeting with ravi at 5:00 PM", to(said, "yes"));
        assertEquals("REMINDER_PLAN|tomorrow 16:00|your meeting with ravi at 5:00 PM", to(said, "one hour before"));
        assertEquals("REMINDER_PLAN|tomorrow 16:30|your meeting with ravi at 5:00 PM", to(said, "yes 30 minutes before"));
        assertEquals("REMINDER_PLAN|tomorrow 16:00|your meeting with ravi at 5:00 PM", to(said, "at 4"));
        assertEquals("CAL_ADD|tomorrow 17:00|Meeting with ravi", to(said, "put it in my calendar"));
        for (String no : new String[]{"no", "nahi", "vaddu", ""}) assertNull(no, to(said, no));
    }

    @Test public void notAPlan() {
        for (String t : new String[]{"do i have a meeting tomorrow at 5", "i have a headache", "i have 5 messages", "kal bahut garmi hai", "what if i have a meeting tomorrow at 5", "i have a meeting tomorrow", "i had a meeting yesterday at 5", "remind me about my meeting tomorrow at 5",
                "kal meeting hai kya", "i need to know the weather tomorrow", "i have to go", "call amma at 6", "i have a meeting at 5?"}) assertNull(t + ": " + q(t), q(t));
    }

    @Test public void beforeTheMeetingInTheCalendar() {
        String[][] said = {{"remind me 10 minutes before my meeting", "10|meeting"}, {"remind me before my next meeting", "0|meeting"}, {"remind me one hour before my flight", "60|flight"}, {"remind me 5 minutes before the meeting with ravi", "5|meeting with ravi"},
                {"meeting ki 10 nimishala mundu gurtu chey", "10|meeting"}, {"meeting se 10 minute pehle yaad dilana", "10|meeting"}, {"మీటింగ్ కి పది నిమిషాల ముందు గుర్తు చెయ్యి", "10|meeting"}, {"मीटिंग से दस मिनट पहले याद दिलाना", "10|meeting"}};
        for (String[] s : said) { VoiceCommand c = VoiceCommand.parse(s[0]); assertEquals(s[0], "CALENDAR|before|" + s[1], c.type + "|" + c.target + "|" + c.message); }
        long now = NOW.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), hour = 3600_000L;
        NextEvent.Ev team = new NextEvent.Ev("Team sync", now + 3 * hour, now + 4 * hour, false), dentist = new NextEvent.Ev("Dentist", now + 26 * hour, now + 27 * hour, false);
        VoiceCommand r = Plans.from(Arrays.asList(dentist, team), 10, "meeting", now);
        assertEquals("REMINDER|16:50|Team sync at 5:00 PM", r.type + "|" + r.target + "|" + r.message);
        r = Plans.from(Arrays.asList(dentist, team), 60, "dentist appointment", now);
        assertEquals("REMINDER_PLAN|tomorrow 15:00|Dentist at 4:00 PM", r.type + "|" + r.target + "|" + r.message);
        assertNull(Plans.from(Collections.emptyList(), 10, "meeting", now));
    }

    @Test public void anEventWithItsEnd() {
        String[][] said = {{"block my calendar tomorrow from 5 to 6", "tomorrow 17:00+60|busy"}, {"add a meeting tomorrow from 10 to 11 30", "tomorrow 10:00+90|Meeting"}, {"schedule a meeting with ravi tomorrow at 5 for 2 hours", "tomorrow 17:00+120|Meeting with ravi"},
                {"schedule a call with amma tomorrow from 6 to 7 pm", "tomorrow 18:00+60|Call with amma"}, {"add dentist appointment on 5 january at 11 am", "date:01-05 11:00|dentist appointment"}, {"add a meeting tomorrow at 3 pm", "tomorrow 15:00|Meeting"}};
        for (String[] s : said) { VoiceCommand c = VoiceCommand.parse(s[0]); assertEquals(s[0], "CAL_ADD|" + s[1], c.type + "|" + c.target + "|" + c.message); }
    }
}
