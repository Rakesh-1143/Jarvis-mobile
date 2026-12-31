package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.Test;

/** Messages and reminders on a day further away than tomorrow. "Now" is Thursday, 24 December 2026, 9:30 AM. */
public class LaterDayTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 24, 9, 30);

    private static VoiceCommand read(String t) { return LaterDay.read(t, new VoiceCommand(VoiceCommand.Type.UNKNOWN, t), NOW); }

    private static void later(String t, String when, String who, String words) {
        VoiceCommand v = read(t);
        assertNotNull(t, v);
        assertEquals(t, VoiceCommand.Type.SEND_LATER, v.type);
        assertEquals(t, when, v.when);
        assertEquals(t, who, v.target);
        assertEquals(t, words, v.message);
    }

    @Test public void messagesOnALaterDay() {
        later("send happy birthday to ravi on 28 december at 9 am", "date:2026-12-28 09:00", "ravi", "happy birthday");
        later("send happy birthday to ravi on saturday at 9 am", "date:2026-12-26 09:00", "ravi", "happy birthday");
        later("send happy birthday to ravi on 28th at 9 am", "date:2026-12-28 09:00", "ravi", "happy birthday");
        later("after 3 days at 9 am send ravi happy birthday", "date:2026-12-27 09:00", "ravi", "happy birthday");
        later("ellundi 9 ki ravi ki happy birthday pampu", "date:2026-12-26 09:00", "ravi", "happy birthday");
        later("parso subah 9 baje ravi ko happy birthday bhejna", "date:2026-12-26 09:00", "ravi", "happy birthday");
        later("sunday 10 ki amma ki vastunna ani message pampu", "date:2026-12-27 10:00", "amma", "vastunna");
        later("3 din baad 9 baje ravi ko happy birthday bhejna", "date:2026-12-27 09:00", "ravi", "happy birthday");
    }

    /** t was first read as a reminder with these words. */
    private static String remind(String t, String words) {
        VoiceCommand v = LaterDay.read(t, words.startsWith("ko ") || words.contains("on good") ? new VoiceCommand(VoiceCommand.Type.REMINDER_PLAN, "dow:5 09:00", words) : new VoiceCommand(VoiceCommand.Type.REMINDER, "09:00", words), NOW);
        return v == null ? "none" : v.type + " " + v.target + "|" + v.message;
    }

    /** "friday ko raat 9 baje yaad dilana gate lock karna hai" was about "ko gate lock karna". */
    @Test public void aHindiReminderKeepsItsWords() {
        assertEquals("REMINDER_PLAN date:12-25 21:00|gate lock karna", remind("friday ko raat 9 baje yaad dilana gate lock karna hai", "ko gate lock karna"));
        assertEquals("REMINDER_PLAN date:12-25 09:00|gate lock karna", remind("mujhe friday ko subah 9 baje gate lock karna yaad dilana", "ko gate lock karna"));
        assertEquals("the night after Friday", "REMINDER_PLAN date:12-26 00:00|gate lock karna", remind("friday ko raat 12 baje mujhe yaad dilana gate lock karna hai", "ko gate lock karna"));
        assertEquals("REMINDER_PLAN date:01-05 21:00|ravi ko wish karna", remind("5 january ko raat 9 baje yaad dilana ravi ko wish karna hai", "ko ravi ko wish karna"));
    }

    @Test public void daysWithAName() {
        LocalDate day = NOW.toLocalDate();
        for (String[] s : new String[][]{{"on christmas", "2026-12-25"}, {"on christmas eve", "2026-12-24"}, {"on new year's eve", "2026-12-31"}, {"on new year's day", "2027-01-01"}, {"on new year", "2027-01-01"},
                {"on diwali", "2027-10-29"}, {"holi ko", "2027-03-22"}, {"sankranti roju", "2027-01-15"}, {"on republic day", "2027-01-26"}, {"on good friday", "2027-03-26"}, {"on valentine's day", "2027-02-14"}})
            assertEquals(s[0], s[1], String.valueOf(LaterDay.find("remind me " + s[0] + " to call ravi", day, 0).date));
        assertNull("the festival itself, not a day", LaterDay.find("diwali ki shubhkamnaye ravi ko bhejo", day, 0));
        assertEquals("REMINDER_PLAN date:12-31 21:00|call ravi", remind("remind me to call ravi on new year's eve at 9 pm", "call ravi on new year's eve"));
        assertEquals("REMINDER_PLAN date:12-25 09:00|call ravi", remind("remind me on christmas at 9 to call ravi", "on christmas to call ravi"));
        assertEquals("was today, about \"on diwali to call ravi\"", "REMINDER_PLAN date:10-29 09:00|call ravi", remind("remind me on diwali at 9 am to call ravi", "on diwali to call ravi"));
        assertEquals("REMINDER_PLAN date:03-26 09:00|go to church", remind("remind me to go to church on good friday", "go to church on good"));
    }

    @Test public void aDayOfTheMonthThatIsToday() {
        LocalDate last = LocalDate.of(2026, 12, 31);
        assertEquals("date:2026-12-31 09:00", LaterDay.on(LaterDay.find("on the 31st", last, 0), "tomorrow 09:00", last.atTime(8, 0)));
        assertEquals("the 31st at 9, said at 10: next month's", "date:2027-01-31 09:00", LaterDay.on(LaterDay.find("on the 31st", last, 0), "tomorrow 09:00", last.atTime(10, 0)));
    }

    @Test public void midnightAndNextYear() {
        later("1 january ko raat 12 baje ravi ko happy new year bhejna", "date:2027-01-01 00:00", "ravi", "happy new year");
        later("send hi to ravi on 31 december at 12 am", "date:2027-01-01 00:00", "ravi", "hi");
        later("send hi to ravi on 20 december at 9 am", "date:2027-12-20 09:00", "ravi", "hi");
        // Thursday at 9 has passed today: next Thursday.
        later("send hi to ravi on thursday at 9 am", "date:2026-12-31 09:00", "ravi", "hi");
        later("send hi to ravi on thursday at 5 pm", "date:2026-12-24 17:00", "ravi", "hi");
    }

    @Test public void aDayInTheWordsStaysThere() {
        assertNull(read("ravi ko bolo shaadi 28 december ko hai"));
        assertNull(read("message ravi i will come on sunday"));
        VoiceCommand v = VoiceCommand.parse("kal 9 baje ravi ko message bhejo saturday ko milte hain");
        assertEquals(VoiceCommand.Type.SEND_LATER, v.type);
        assertTrue(v.when, v.when.startsWith("tomorrow"));
        assertEquals("saturday ko milte hain", v.message);
        assertTrue(RepeatingMessages.isRepeat(VoiceCommand.parse("every sunday at 9 am send hi to ravi").when));
    }

    @Test public void reminders() {
        assertEquals("date:01-05 09:00", read("january 5 ki rent kattali gurthu cheyyi").target);
        assertEquals("rent kattali", read("january 5 ki rent kattali gurthu cheyyi").message);
        assertEquals("date:12-28 09:00", read("28 december ko bijli ka bill bharna yaad dilana").target);
        assertEquals("date:12-27 09:00", read("sunday temple ki vellali gurthu cheyyi").target);
    }

    @Test public void daysThatDoNotExistOrHavePassed() {
        LocalDate today = NOW.toLocalDate();
        assertNull(LaterDay.find("on 31 february", today, 0).date);
        assertTrue(LaterDay.find("on 31 february", today, 0).problem.contains("31 February"));
        assertNull(LaterDay.find("yesterday", today, 0).date);
        assertEquals(LocalDate.of(2028, 2, 29), LaterDay.find("on 29 february", today, 0).date);
        String t = "send happy birthday to ravi on 31 february at 9 am";
        AskUnclear.Ask ask = LaterDay.ask(t, t, new VoiceCommand(VoiceCommand.Type.SEND_LATER, "ravi", "happy birthday"), NOW);
        assertNotNull(ask);
    }

    @Test public void asksTheTime() {
        String t = "january 1 ki ravi ki happy new year pampu";
        AskUnclear.Ask ask = LaterDay.ask(t, t, new VoiceCommand(VoiceCommand.Type.UNKNOWN, t), NOW);
        assertEquals("What time on Friday, 1 January, Boss?", ask.question);
        assertTrue(ask.complete("9 am"), ask.complete("9 am").contains("on 1 january 2027 at 9 am"));
        assertNull(ask.complete("hmm"));
    }

    @Test public void theSpecIsThatDay() {
        long at = ScheduledMessages.at("date:2026-12-28 09:00", 0);
        assertEquals(LocalDateTime.of(2026, 12, 28, 9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), at);
        long now = NOW.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        assertEquals("on Monday, 28 December at 9:00 AM", ScheduledMessages.describe(at, now));
        assertNull(ScheduledMessages.problem(at, now));
        assertFalse(RepeatingMessages.isRepeat("date:2026-12-28 09:00"));
    }

    @Test public void wordsThatEndInALaterDay() {
        VoiceCommand c = new VoiceCommand(VoiceCommand.Type.SEND_MESSAGE, "ravi", "the wedding is on saturday at 9 am");
        AskUnclear.Ask ask = EndsInTime.ask("tell ravi the wedding is on saturday at 9 am", c, LocalDate.of(2026, 12, 23));
        assertEquals("Send it on Saturday, 26 December at 9 am, Boss, or now?", ask.question);
        assertEquals("the wedding is on saturday at 9 am", ask.done("now").message);
        assertEquals("date:2026-12-26 09:00", ask.done("later").when);
        c = new VoiceCommand(VoiceCommand.Type.SEND_MESSAGE, "ravi", "happy birthday on 28 december");
        assertEquals("What time on Monday, 28 December, Boss?", EndsInTime.ask("send ravi happy birthday on 28 december", c, LocalDate.of(2026, 12, 23)).question);
    }

    @Test public void nextMonth() {
        assertEquals("date:01-05 09:00", read("next month 5th ki rent kattali gurthu chey").target);
        assertEquals("date:01-05 09:00", read("agle mahine 5 tareekh ko rent dena yaad dilana").target);
        assertTrue(LaterDay.find("next month 31st", LocalDate.of(2027, 1, 5), 0).problem.contains("no day 31"));
    }
}
