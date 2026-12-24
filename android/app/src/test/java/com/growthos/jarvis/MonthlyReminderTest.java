package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.TimeZone;
import org.json.JSONObject;
import org.junit.Test;

public class MonthlyReminderTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");

    private static void plan(String said, String spec, String task) {
        VoiceCommand v = VoiceCommand.parse(said);
        assertEquals(said, VoiceCommand.Type.REMINDER_PLAN, v.type);
        assertEquals(said, spec, v.target);
        assertEquals(said, task, v.message);
    }

    private static long at(int y, int mo, int d, int h, int mi) { return LocalDateTime.of(y, mo, d, h, mi).atZone(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli(); }

    @Test public void monthlyInEnglish() {
        plan("remind me on the 1st of every month to pay rent", "monthly:1 09:00", "pay rent");
        plan("remind me every month on the 5th at 10 am to pay rent", "monthly:5 10:00", "pay rent");
        plan("remind me to pay flat 12 rent every month on the 10th at 6 pm", "monthly:10 18:00", "pay flat 12 rent");
        plan("remind me to pay rent every month on the 10th", "monthly:10 09:00", "pay rent");
        plan("remind me every 5th to pay emi", "monthly:5 09:00", "pay emi");
        plan("set a monthly reminder on the 5th to pay rent", "monthly:5 09:00", "pay rent");
        plan("remind me on the last day of every month to send the report", "monthly:31 09:00", "send the report");
    }

    @Test public void monthlyAndYearlyInHindiAndTelugu() {
        plan("har mahine 5 tarikh ko rent bharna yaad dilana", "monthly:5 09:00", "rent bharna");
        plan("mujhe har mahine ki 5 tarikh ko yaad dilana ki rent bharna hai", "monthly:5 09:00", "rent bharna hai");
        plan("prati nela 5 na rent kattali ani gurthu cheyyi", "monthly:5 09:00", "rent kattali");
        plan("prati nela 1 tariku udayam 8 gantalaku current bill kattali ani gurthu cheyyi", "monthly:1 08:00", "current bill kattali");
        plan("har saal 12 march ko insurance renew karna yaad dilana", "yearly:03-12 09:00", "insurance renew karna");
        plan("हर महीने 5 तारीख को किराया देना याद दिलाना", "monthly:5 09:00", "किराया देना");
    }

    @Test public void yearlyIsNotOneTime() {
        plan("remind me every year on 12 march to renew bike insurance", "yearly:03-12 09:00", "renew bike insurance");
        plan("remind me on march 12 every year to renew insurance", "yearly:03-12 09:00", "renew insurance");
        assertNull(MonthlyReminder.parse("remind me every year on 31 april to pay tax"));
    }

    @Test public void otherRemindersStayAsTheyWere() {
        assertNull(MonthlyReminder.parse("remind me on the 15th to pay rent"));
        assertNull(MonthlyReminder.parse("what happens every month on the 5th"));
        assertTrue(VoiceCommand.parse("remind me on the 15th to pay rent").target.startsWith("date:"));
        assertEquals("daily 20:00", VoiceCommand.parse("remind me every day at 8 pm to take medicine").target);
        assertEquals("weekly:1 09:00", VoiceCommand.parse("remind me every monday at 9 to submit timesheet").target);
        assertEquals("CALENDAR", VoiceCommand.parse("do i have anything tomorrow").type.name());
    }

    @Test public void aMissingDayIsAskedAndAnswered() {
        VoiceCommand v = VoiceCommand.parse("remind me every month to pay the credit card bill");
        assertEquals("moto14:monthly", v.target);
        assertEquals("monthly|09:00|pay the credit card bill", v.message);
        assertEquals("monthly:5 09:00", MonthlyReminder.complete(v.message, "5"));
        assertEquals("monthly:5 09:00", MonthlyReminder.complete(v.message, "The 5th"));
        assertEquals("monthly:15 09:00", MonthlyReminder.complete(v.message, "fifteen"));
        assertEquals("monthly:31 09:00", MonthlyReminder.complete(v.message, "last day"));
        assertEquals("monthly:5 18:00", MonthlyReminder.complete(v.message, "5th at 6 pm"));
        assertEquals("yearly:03-12 10:00", MonthlyReminder.complete("yearly|10:00|renew", "12 March"));
        assertNull(MonthlyReminder.complete(v.message, "no leave it"));
        assertNull(MonthlyReminder.complete(v.message, "35"));
        assertNull(MonthlyReminder.complete(v.message, "call ravi on 5"));
    }

    @Test public void shortMonthsUseTheirLastDay() {
        assertEquals(at(2027, 1, 31, 9, 0), MonthlyReminder.next("monthly:31", "09:00", at(2026, 12, 31, 9, 0), IST));
        assertEquals(at(2027, 2, 28, 9, 0), MonthlyReminder.next("monthly:31", "09:00", at(2027, 1, 31, 9, 0), IST));
        assertEquals(at(2027, 3, 31, 9, 0), MonthlyReminder.next("monthly:31", "09:00", at(2027, 2, 28, 9, 0), IST));
        assertEquals(at(2026, 12, 24, 18, 0), MonthlyReminder.next("monthly:24", "18:00", at(2026, 12, 24, 9, 0), IST));
        assertEquals(at(2027, 3, 12, 9, 0), MonthlyReminder.next("yearly:03-12", "09:00", at(2026, 3, 12, 9, 0), IST));
        assertEquals(at(2027, 2, 28, 9, 0), MonthlyReminder.next("yearly:02-29", "09:00", at(2026, 12, 1, 9, 0), IST));
        assertEquals(at(2028, 2, 29, 9, 0), MonthlyReminder.next("yearly:02-29", "09:00", at(2027, 2, 28, 9, 0), IST));
    }

    @Test public void aSavedOneMovesToTheNextMonth() throws Exception {
        JSONObject r = new JSONObject().put("at", at(2027, 1, 5, 10, 0)).put("repeat", "monthly:5");
        assertTrue(ClockTimes.repeats(r));
        assertEquals(at(2027, 2, 5, 10, 0), ClockTimes.nextFor(r, at(2027, 1, 5, 10, 0), IST));
        assertFalse(ClockTimes.repeats("monthly:0"));
        assertFalse(ClockTimes.repeats("monthly:32"));
        assertFalse(ClockTimes.repeats("monthly"));
        // After a flight to London it keeps its day and clock time.
        ClockTimes.stamp(r, IST);
        TimeZone london = TimeZone.getTimeZone("Europe/London");
        assertEquals(LocalDateTime.of(2027, 1, 5, 10, 0).atZone(ZoneId.of("Europe/London")).toInstant().toEpochMilli(), ClockTimes.retimed(r, at(2027, 1, 1, 0, 0), london));
    }

    @Test public void itIsSaidInWords() {
        assertEquals("on the 22nd of every month at 9:00 AM", Reminders.describe("monthly:22 09:00").replace("at 9 AM", "at 9:00 AM"));
        assertEquals("on the last day of every month", MonthlyReminder.name("monthly:31"));
        assertEquals("every year on 12 March", MonthlyReminder.name("yearly:03-12"));
        assertEquals("on the 11th of every month", MonthlyReminder.name("monthly:11"));
        assertEquals("monthly:5", Reminders.repeatOf("monthly:5 09:00"));
        assertEquals("weekly", Reminders.repeatOf("weekly:1 10:00"));
        assertEquals("daily", Reminders.repeatOf("daily 08:00"));
        assertEquals("none", Reminders.repeatOf("tomorrow 09:00"));
    }

    /** "and 30th" went into the words and the 30th was never set. */
    @Test public void twoDaysAreNotOne() {
        for (String s : new String[]{"remind me on 15th and 30th of every month to pay staff", "har mahine 5 aur 20 tarikh ko rent bharna yaad dilana"}) {
            String[] r = MonthlyReminder.parse(s);
            assertEquals(s, "moto14:monthly", r[1]);
            assertTrue(s, r[2].startsWith("two|"));
        }
        assertEquals("pay flat 12 and 13 rent", MonthlyReminder.parse("remind me on the 5th of every month to pay flat 12 and 13 rent")[2]);
    }
}
