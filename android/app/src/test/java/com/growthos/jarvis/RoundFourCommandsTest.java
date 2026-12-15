package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Calendar;
import org.json.JSONObject;
import org.junit.Test;

/** WhatsApp wording, same-day reminders saved as KALKI reminders, times of day, calendar days, alarms in N minutes, tomorrow's weather. */
public class RoundFourCommandsTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "] [" + c.message + "]" + (c.when.isEmpty() ? "" : " " + c.when);
    }

    /** 11 December 2026 at the given time (a Friday). */
    private static long at(int day, int hour, int minute) {
        Calendar c = Calendar.getInstance(); c.clear(); c.set(2026, Calendar.DECEMBER, day, hour, minute, 0); return c.getTimeInMillis();
    }

    @Test public void whatsappWithoutTheWordMessage() {
        assertEquals("SEND_MESSAGE [9876543210] [i am on the way]", said("send WhatsApp to 9876543210 saying I am on the way"));
        assertEquals("SEND_MESSAGE [ravi] [hello]", said("send a whatsapp to ravi saying hello"));
        assertEquals("SEND_MESSAGE [ravi] [hello]", said("send a whatsapp message to ravi that says hello"));
        assertEquals("SEND_MESSAGE [ravi] [hello there]", said("send whatsapp to ravi: hello there"));
        assertEquals("SEND_MESSAGE [ravi] [i am late]", said("tell ravi on whatsapp that i am late"));
        // Unchanged
        assertEquals("SEND_MESSAGE [ravi] [hi]", said("send whatsapp message to ravi saying hi"));
        assertEquals("SEND_MESSAGE [ravi] [meet at 5:30]", said("send message to ravi saying meet at 5:30"));
        assertEquals("SEND_MESSAGE [ravi] [hi]", said("send hi to ravi"));
        assertEquals("SEND_MESSAGE [ravi] [hi]", said("send ravi a message saying hi"));
    }

    @Test public void remindersLaterToday() {
        assertEquals("REMINDER [21:00] [call ravi]", said("remind me to call ravi tonight at 9"));
        assertEquals("REMINDER [18:00] [call mom]", said("remind me this evening at 6 to call mom"));
        assertEquals("REMINDER [21:00] [lock the door]", said("remind me at 9 tonight to lock the door"));
        assertEquals("REMINDER [03:00] [call ravi] 12h", said("remind me at 3 to call ravi"));
        assertEquals("REMINDER [20:00] [call ravi] default", said("remind me to call ravi tonight"));
        assertEquals("REMINDER [+600] [call ravi]", said("remind me after 10 minutes to call ravi"));
        assertEquals("REMINDER [+3600] [call ravi]", said("remind me in an hour to call ravi"));
        assertEquals("REMINDER [17:00] [call mom]", said("remind me at 5 pm to call mom"));
        assertEquals("REMINDER [18:00] [buy milk]", said("remind me to buy milk at 6 pm today"));
        assertEquals("REMINDER [+600] [check the oven]", said("remind me to check the oven in 10 minutes"));
        assertNull(Reminders.today("remind me in 10 minutes"));
        assertNull(Reminders.today("remind me to call ravi"));
        assertTrue(OrganizerCommands.handles(VoiceCommand.Type.REMINDER)); // saved as a KALKI reminder, not a Clock alarm
    }

    @Test public void whenTodayRemindersGoOff() {
        long morning = at(11, 10, 0), late = at(11, 16, 0), night = at(11, 23, 0);
        assertEquals(at(11, 10, 10), Reminders.todayAt("+600", "", morning));
        assertEquals(at(11, 17, 0), Reminders.todayAt("17:00", "", morning));
        assertEquals(at(12, 9, 0), Reminders.todayAt("09:00", "", morning)); // 9 AM has passed: tomorrow
        // A bare hour is the next one of AM / PM
        assertEquals(at(11, 15, 0), Reminders.todayAt("03:00", "12h", morning));
        assertEquals(at(12, 3, 0), Reminders.todayAt("03:00", "12h", late));
        assertEquals(at(12, 6, 0), Reminders.todayAt("06:00", "12h", night));
        assertEquals(at(11, 12, 0), Reminders.todayAt("12:00", "12h", morning));
        // "tonight" without a time: 8 PM, or the next full hour once 8 PM has passed; "in the morning" said late: tomorrow
        assertEquals(at(11, 20, 0), Reminders.todayAt("20:00", "default", morning));
        assertEquals(at(12, 0, 0), Reminders.todayAt("20:00", "default", night));
        assertEquals(at(12, 9, 0), Reminders.todayAt("09:00", "default", morning));
        assertEquals(-1, Reminders.todayAt("soon", "", morning));
        // What Jarvis says
        assertEquals("at 5 PM", Reminders.sayToday("17:00", "", at(11, 17, 0), morning));
        assertEquals("at 5:30 PM", Reminders.sayToday("17:30", "", at(11, 17, 30), morning));
        assertEquals("tomorrow at 9 AM", Reminders.sayToday("09:00", "", at(12, 9, 0), morning));
        assertEquals("tonight at 8 PM", Reminders.sayToday("20:00", "default", at(11, 20, 0), morning));
        assertEquals("in 10 minutes", Reminders.sayToday("+600", "", at(11, 10, 10), morning));
        assertEquals("in 1 hour", Reminders.sayToday("+3600", "", at(11, 11, 0), morning));
    }

    @Test public void deletingAllOrByTime() {
        assertEquals("REMINDER_DELETE [] [all]", said("delete all reminders"));
        assertEquals("REMINDER_DELETE [] [all]", said("cancel all my reminders"));
        assertEquals("REMINDER_DELETE [] [at:17:00]", said("delete the reminder at 5 pm"));
        assertEquals("REMINDER_DELETE [] [at:18:00]", said("remove the reminder for 6 pm"));
        assertEquals("REMINDER_DELETE [] [at:05:00] 12h", said("delete the reminder at 5"));
        // By words, as before
        assertEquals("REMINDER_DELETE [pay rent] []", said("delete my reminder to pay rent"));
        assertEquals("REMINDER_DELETE [medicine] []", said("cancel the medicine reminder"));
        assertTrue(Reminders.atTime(at(11, 17, 0), "at:17:00", ""));
        assertTrue(Reminders.atTime(at(11, 17, 0), "at:05:00", "12h"));
        assertTrue(!Reminders.atTime(at(11, 17, 0), "at:05:00", ""));
        assertTrue(!Reminders.atTime(at(11, 17, 30), "at:17:00", ""));
    }

    @Test public void calendarDaysLeaveTheTitle() {
        assertEquals("CAL_ADD [tomorrow 15:00] [Meeting]", said("add a meeting tomorrow at 3 pm"));
        assertEquals("CAL_ADD [tomorrow 15:00] [Meeting]", said("add a meeting tomorrow at 3"));
        assertEquals("CAL_ADD [dow:5 10:00] [Meeting]", said("add a meeting on friday at 10 am"));
        assertTrue(said("add a meeting on the 15th at 3 pm").matches("CAL_ADD \\[date:\\d\\d-15 15:00] \\[Meeting]"));
        assertEquals("CAL_ADD [tomorrow 10:00] [Meeting with ravi]", said("add a meeting with ravi tomorrow at 10 am"));
        assertEquals("CAL_ADD [today 15:00] [Meeting]", said("schedule a meeting at 3"));
        assertEquals("12-15", Reminders.dayOfMonth(15, at(11, 10, 0)));
        assertEquals("01-05", Reminders.dayOfMonth(5, at(11, 10, 0))); // the 5th has passed: next month
        assertEquals("12-31", Reminders.dayOfMonth(31, at(11, 10, 0)));
        assertNull(Reminders.dayOfMonth(32, at(11, 10, 0)));
    }

    @Test public void alarmsInSomeMinutes() {
        assertEquals("TIMER [1800] []", said("wake me up in 30 minutes"));
        assertEquals("TIMER [3600] []", said("set an alarm in 1 hour"));
        assertEquals("TIMER [3600] []", said("wake me up in an hour"));
        assertEquals("ALARM [06:00] []", said("set alarm for 6 am"));
        assertEquals("TIMER [300] []", said("set a timer for 5 minutes"));
    }

    @Test public void tomorrowsWeather() throws Exception {
        assertEquals("WEATHER [] [tomorrow]", said("weather tomorrow"));
        assertEquals("WEATHER [] [tomorrow]", said("is it going to rain tomorrow"));
        assertEquals("WEATHER [] [tomorrow]", said("what's tomorrow's weather"));
        assertEquals("WEATHER [delhi] [tomorrow]", said("what's the weather in delhi tomorrow"));
        assertEquals("WEATHER [mumbai] [tomorrow]", said("how will the weather be tomorrow in mumbai"));
        assertEquals("WEATHER [] []", said("will it rain today"));
        assertEquals("WEATHER [delhi] []", said("weather in delhi"));
        JSONObject w = new JSONObject("{\"current\":{\"temperature_2m\":27.2,\"weather_code\":0},\"daily\":{\"weather_code\":[0,61],"
                + "\"temperature_2m_max\":[31.4,29.6],\"temperature_2m_min\":[19.2,20.5],\"precipitation_probability_max\":[10,70]}}");
        assertEquals("Boss, tomorrow in Hyderabad looks rainy, with a high of 30 and a low of 21, and a 70 percent chance of rain.", Weather.tomorrow("Hyderabad", w));
        assertTrue(Weather.sentence("Hyderabad", w).contains("Today's high is 31 and low 19, with a 10 percent chance of rain."));
    }
}
