package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Calendar;
import org.junit.Test;

public class RemindersTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "] [" + c.message + "]";
    }
    /** November/December 2026; 30 November is a Monday. */
    private static long at(int month, int day, int hour, int minute) {
        Calendar c = Calendar.getInstance(); c.clear(); c.set(2026, month, day, hour, minute, 0); return c.getTimeInMillis();
    }

    @Test public void understandsOtherDaysAndRepeats() {
        assertEquals("REMINDER_PLAN [tomorrow 09:00] [call ravi]", said("remind me tomorrow at 9 to call ravi"));
        assertEquals("REMINDER_PLAN [tomorrow 09:00] [call ravi]", said("remind me to call ravi tomorrow"));
        assertEquals("REMINDER_PLAN [tomorrow 18:30] [buy milk]", said("remind me to buy milk tomorrow evening at 6:30"));
        assertEquals("REMINDER_PLAN [daily 08:00] [take medicine]", said("remind me to take medicine every day at 8 am"));
        assertEquals("REMINDER_PLAN [daily 08:00] [take medicine]", said("remind me every morning at 8 to take medicine"));
        assertEquals("REMINDER_PLAN [daily 21:00] [drink water]", said("remind me daily at 9 pm to drink water"));
        assertEquals("REMINDER_PLAN [weekly:1 10:00] [water the plants]", said("remind me every monday at 10 am to water the plants"));
        assertEquals("REMINDER_PLAN [dow:5 17:00] [pay rent]", said("remind me on friday at 5 pm to pay rent"));
        assertEquals("REMINDER_PLAN [date:12-25 09:00] [wish amma]", said("remind me on 25 december to wish amma"));
        assertEquals("REMINDER_PLAN [date:01-14 07:30] [sankranti shopping]", said("remind me about sankranti shopping on january 14th at 7:30 am"));
        assertEquals("REMINDER_PLAN [tomorrow 09:00] [pay the bill]", said("remind me tomorrow at nine to pay the bill"));
        // Today and "in 10 minutes" keep using the Clock app as before.
        assertEquals("REMINDER [17:00] [call ravi]", said("remind me to call ravi at 5 pm"));
        assertEquals("REMINDER [+600] [check the oven]", said("remind me in 10 minutes to check the oven"));
        // Listing and deleting
        assertEquals("REMINDER_LIST [] []", said("what are my reminders"));
        assertEquals("REMINDER_LIST [] []", said("do i have any reminders"));
        assertEquals("REMINDER_DELETE [medicine] []", said("cancel the medicine reminder"));
        assertEquals("REMINDER_DELETE [pay rent] []", said("delete my reminder to pay rent"));
        // Still the daily briefing and routines
        assertEquals(VoiceCommand.Type.DAILY_BRIEFING, VoiceCommand.parse("stop my daily briefing").type);
        assertEquals(VoiceCommand.Type.ROUTINE_LIST, VoiceCommand.parse("what are my routines").type);
    }

    @Test public void nextTimes() {
        long now = at(Calendar.NOVEMBER, 30, 10, 0); // Monday 10:00
        assertEquals(at(Calendar.DECEMBER, 1, 9, 0), Reminders.next("tomorrow 09:00", now)[0]);
        assertEquals(at(Calendar.DECEMBER, 1, 8, 0), Reminders.next("daily 08:00", now)[0]); // 8:00 today has passed
        assertEquals(at(Calendar.NOVEMBER, 30, 21, 0), Reminders.next("daily 21:00", now)[0]);
        assertEquals(1, Reminders.next("daily 21:00", now)[1]);
        assertEquals(at(Calendar.DECEMBER, 4, 17, 0), Reminders.next("dow:5 17:00", now)[0]); // Friday
        assertEquals(at(Calendar.DECEMBER, 7, 9, 0), Reminders.next("weekly:1 09:00", now)[0]); // Monday 9:00 passed today
        assertEquals(2, Reminders.next("weekly:1 09:00", now)[1]);
        assertEquals(at(Calendar.DECEMBER, 25, 9, 0), Reminders.next("date:12-25 09:00", now)[0]);
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(Reminders.next("date:01-14 07:30", now)[0]);
        assertEquals(2027, c.get(Calendar.YEAR)); // next January
    }

    @Test public void spokenWording() {
        assertEquals("tomorrow at 9:00 AM", Reminders.describe("tomorrow 09:00"));
        assertEquals("every day at 8:00 AM", Reminders.describe("daily 08:00"));
        assertEquals("every Monday at 10:00 AM", Reminders.describe("weekly:1 10:00"));
        assertEquals("on Friday at 5:00 PM", Reminders.describe("dow:5 17:00"));
        long now = at(Calendar.NOVEMBER, 30, 10, 0);
        assertEquals("on 25 December at 9:00 AM", Reminders.describe("date:12-25 09:00", now));
        String next = " " + (Calendar.getInstance().get(Calendar.YEAR) + 1);
        assertEquals("over for this year: Jarvis says which year", "on 25 November" + next + " at 9:00 AM", Reminders.describe("date:11-25 09:00", now));
        assertEquals("tomorrow at 9:00 AM", Reminders.when(at(Calendar.DECEMBER, 1, 9, 0), "none", now));
        assertEquals("Friday at 5:00 PM", Reminders.when(at(Calendar.DECEMBER, 4, 17, 0), "none", now));
        assertEquals("on 25 December at 9:00 AM", Reminders.when(at(Calendar.DECEMBER, 25, 9, 0), "none", now));
        assertEquals("every day at 8:00 AM", Reminders.when(at(Calendar.DECEMBER, 1, 8, 0), "daily", now));
        assertTrue(Reminders.matches("take medicine", "medicine"));
        assertFalse(Reminders.matches("take medicine", "rent"));
    }

    @Test public void theSameThingInAnotherLanguage() {
        assertTrue(Reminders.matches("take medicine", "dawai"));
        assertTrue(Reminders.matches("take medicine", "mandulu"));
        assertTrue(Reminders.matches("mandulu", "tablets"));
        assertTrue(Reminders.matches("మందులు", "medicine"));
        assertTrue(Reminders.matches("दवाई", "mandula"));
        assertTrue(Reminders.matches("pay the kiraya", "rent"));
        assertFalse(Reminders.matches("take medicine", "paani"));
        assertFalse(Reminders.matches("walk the dog", "gym"));
    }

    @Test public void deletedByItsTime() {
        String[][] said = {{"delete my 6 pm reminder", "at:18:00"}, {"cancel the 6:30 pm reminder", "at:18:30"}, {"6 pm wala reminder hatao", "at:18:00"}, {"shaam 6 baje wala reminder hatao", "at:18:00"}, {"udayam 8 gantala reminder teesey", "at:08:00"}};
        for (String[] s : said) { VoiceCommand c = VoiceCommand.parse(s[0]); assertEquals(s[0], "REMINDER_DELETE " + s[1], c.type + " " + c.message); }
        assertEquals("either half of the day", "12h", VoiceCommand.parse("6 baje wala reminder hatao").when);
        assertEquals("REMINDER_DELETE dawai", VoiceCommand.parse("dawai ka reminder band karo").type + " " + VoiceCommand.parse("dawai ka reminder band karo").target);
    }

    @Test public void wakingUpIsInTheMorning() {
        assertEquals("06:00", VoiceCommand.parse("remind me at 6 to wake up").target.replaceFirst("^\\S+ ", ""));
        assertEquals("daily 06:00", VoiceCommand.parse("remind me every day at 6 to wake up").target);
    }
}
