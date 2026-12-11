package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import org.json.JSONObject;
import org.junit.Test;

public class RepeatingMessagesTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.when + "] [" + c.target + "] [" + c.message + "]";
    }

    /** December 2026 (7 December is a Monday) at hour:minute. */
    private static long at(int day, int hour, int minute) {
        Calendar c = Calendar.getInstance(); c.clear(); c.set(2026, Calendar.DECEMBER, day, hour, minute, 0); return c.getTimeInMillis();
    }

    @Test public void everyDay() {
        assertEquals("SEND_LATER [daily 09:00] [amma] [good morning]", said("every day at 9 send good morning to Amma"));
        assertEquals("SEND_LATER [daily 09:00] [amma] [good morning]", said("send good morning to Amma every day at 9 am"));
        assertEquals("SEND_LATER [daily 09:00] [amma] [good morning]", said("Every day at nine, send good morning to Amma."));
        assertEquals("SEND_LATER [daily 21:30] [ravi] [good night]", said("daily at 9:30 pm send a whatsapp message to ravi saying good night"));
        assertEquals("SEND_LATER [daily 07:00] [amma] [good morning]", said("every morning at 7 send good morning to amma"));
        assertEquals("SEND_LATER [daily 09:00] [amma] [good morning]", said("at 9 every day send good morning to amma"));
        assertEquals("SEND_LATER [daily 09:00] [amma] [good morning]", said("message amma every day at 9 saying good morning"));
        assertEquals("SEND_LATER [daily 09:00] [amma] [good morning]", said("every day send good morning to amma at 9"));
        assertEquals("SEND_LATER [daily 17:00] [ravi] [leave now]", said("every day at 5 send leave now to ravi")); // "at 5": 5 PM
    }

    @Test public void everyWeekAndWeekdays() {
        assertEquals("SEND_LATER [weekly:1 10:00] [ravi] [the report reminder]", said("every Monday at 10 send the report reminder to Ravi"));
        assertEquals("SEND_LATER [weekly:5 18:00] [ravi] [weekend plans]", said("send weekend plans to ravi every friday at 6 pm"));
        assertEquals("SEND_LATER [weekly:7 10:00] [amma] [hi]", said("on sundays at 10 am send hi to amma"));
        assertEquals("SEND_LATER [weekdays 08:00] [ravi] [leaving home]", said("every weekday at 8 message ravi saying leaving home"));
        assertEquals("SEND_LATER [weekends 10:00] [amma] [hi]", said("every weekend at 10 send hi to amma"));
    }

    @Test public void teluguAndSchedule() {
        assertTrue(said("prati roju 9 ki amma ki good morning ani message pampu"), said("prati roju 9 ki amma ki good morning ani message pampu").startsWith("SEND_LATER [daily 09:00] [amma]"));
        assertEquals("SEND_LATER [daily 09:00] [ravi] [hi]", said("schedule a daily message to ravi saying hi every day at 9"));
    }

    @Test public void repeatInsideTheWordsIsSentNow() {
        VoiceCommand c = VoiceCommand.parse("send a message to ravi saying i'll call you every day at 5");
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, c.type);
        assertTrue(c.message.contains("every day"));
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, VoiceCommand.parse("send a message to ravi saying i go to gym every monday").type);
        // The time inside the words stays there.
        VoiceCommand w = VoiceCommand.parse("every day message ravi saying meet me at 9");
        assertEquals("daily 09:00", w.when);
        assertEquals("meet me at 9", w.message);
    }

    @Test public void oneTimeMessagesUnchanged() {
        assertEquals("SEND_LATER [in 600] [ravi] [hi]", said("after 10 minutes send a WhatsApp message to Ravi saying hi"));
        assertEquals("SEND_LATER [tomorrow 09:00] [amma] [good morning]", said("tomorrow at 9 am send good morning to amma"));
        assertNull(RepeatingMessages.parse("after 10 minutes send hi to ravi"));
        assertNull(RepeatingMessages.parse("every day at 9 open youtube"));
    }

    @Test public void specs() {
        assertTrue(RepeatingMessages.isRepeat("daily 09:00"));
        assertTrue(RepeatingMessages.isRepeat("weekly:1 10:00"));
        assertTrue(RepeatingMessages.isRepeat("weekdays 08:00"));
        assertFalse(RepeatingMessages.isRepeat("today 17:00"));
        assertFalse(RepeatingMessages.isRepeat("in 600"));
        assertFalse(RepeatingMessages.isRepeat(null));
        assertEquals("daily 12:00", RepeatingMessages.spec("every day at 12"));
        assertEquals("daily 00:30", RepeatingMessages.spec("every day at 12:30 am"));
        assertEquals("daily 17:30", RepeatingMessages.spec("every day at 17:30"));
        assertEquals("daily 21:00", RepeatingMessages.spec("every night"));
        assertEquals("weekly:3 08:00", RepeatingMessages.spec("every wednesday morning"));
        assertNull(RepeatingMessages.spec("every day at 25"));
    }

    @Test public void describing() {
        assertEquals("every day at 9:00 AM", RepeatingMessages.describe("daily 09:00"));
        assertEquals("every Monday at 10:00 AM", RepeatingMessages.describe("weekly:1 10:00"));
        assertEquals("every weekday at 8:00 AM", RepeatingMessages.describe("weekdays 08:00"));
        assertEquals("every Saturday and Sunday at 10:00 AM", RepeatingMessages.describe("weekends 10:00"));
    }

    @Test public void nextOccurrence() {
        long mon8 = at(7, 8, 0); // Monday 7 December, 8 AM
        assertEquals(at(7, 9, 0), RepeatingMessages.next("daily 09:00", mon8));
        assertEquals(at(8, 9, 0), RepeatingMessages.next("daily 09:00", at(7, 9, 0))); // fired at 9: tomorrow
        assertEquals(at(14, 10, 0), RepeatingMessages.next("weekly:1 10:00", at(7, 10, 0)));
        assertEquals(at(9, 10, 0), RepeatingMessages.next("weekly:3 10:00", mon8));
        assertEquals(at(14, 8, 0), RepeatingMessages.next("weekdays 08:00", at(11, 8, 0))); // Friday's fired: Monday
        assertEquals(at(8, 8, 0), RepeatingMessages.next("weekdays 08:00", mon8)); // Monday 8:00 itself has passed: Tuesday
        assertEquals(at(12, 10, 0), RepeatingMessages.next("weekends 10:00", mon8));
        assertEquals(at(13, 10, 0), RepeatingMessages.next("weekends 10:00", at(12, 10, 0)));
        // Set at 8:59:30 for 9:00: less than a minute away, so the first one is tomorrow.
        assertEquals(at(8, 9, 0), RepeatingMessages.first("daily 09:00", at(7, 8, 59) + 30_000));
        assertEquals(at(7, 9, 0), ScheduledMessages.at("daily 09:00", mon8));
    }

    @Test public void followingKeepsTheSeriesGoing() throws Exception {
        JSONObject r = new JSONObject().put("id", "wa-1").put("series", "wa-1").put("kind", ScheduledMessages.KIND).put("to", "Amma")
                .put("message", "good morning").put("every", "daily 09:00").put("at", at(7, 9, 0)).put("firedAt", at(7, 9, 0)).put("opened", true);
        JSONObject n = RepeatingMessages.following(r, at(7, 9, 0));
        assertEquals(at(8, 9, 0), n.getLong("at"));
        assertEquals("wa-1", n.getString("series"));
        assertEquals("wa-1-" + at(8, 9, 0), n.getString("id"));
        assertEquals("good morning", n.getString("message"));
        assertFalse(n.has("firedAt"));
        assertFalse(n.has("opened"));
        // Phone off for three days: one next time, in the future, never a burst of catch-up sends.
        assertEquals(at(11, 9, 0), RepeatingMessages.following(n, at(10, 12, 0)).getLong("at"));
        assertEquals("wa-1", RepeatingMessages.following(n, at(10, 12, 0)).getString("series"));
        // A one-time message has no next time.
        assertNull(RepeatingMessages.following(new JSONObject().put("id", "wa-2").put("at", 1L), at(7, 9, 0)));
    }

    @Test public void listShowsEachSeriesOnce() throws Exception {
        JSONObject now = new JSONObject().put("id", "wa-1").put("series", "wa-1").put("every", "daily 09:00").put("at", at(7, 9, 0)).put("to", "Amma");
        JSONObject next = new JSONObject().put("id", "wa-1-x").put("series", "wa-1").put("every", "daily 09:00").put("at", at(8, 9, 0)).put("to", "Amma");
        JSONObject once = new JSONObject().put("id", "wa-3").put("at", at(7, 10, 0)).put("to", "Ravi");
        List<JSONObject> shown = RepeatingMessages.oneEach(Arrays.asList(now, once, next));
        assertEquals(2, shown.size());
        assertEquals("wa-1", RepeatingMessages.series(next));
        assertEquals("every day at 9:00 AM (next: tomorrow at 9:00 AM)", RepeatingMessages.when(next, at(7, 9, 5)));
        assertEquals("in 55 minutes", RepeatingMessages.when(once, at(7, 9, 5)));
    }

    @Test public void cancellingTheRepeatingOne() {
        assertEquals("SCHEDULED_CANCEL [] [amma] [good morning]", said("cancel the good morning message to Amma"));
        assertEquals("SCHEDULED_CANCEL [] [amma] []", said("stop the daily message to amma"));
        assertEquals("SCHEDULED_CANCEL [] [amma] [good morning]", said("stop sending good morning to amma"));
        assertEquals("SCHEDULED_CANCEL [] [ravi] []", said("cancel the message to ravi"));
        assertEquals("all", ScheduledMessages.cancelTarget("cancel all scheduled messages"));
        assertNull(ScheduledMessages.cancelTarget("delete the last message to ravi"));
    }
}
