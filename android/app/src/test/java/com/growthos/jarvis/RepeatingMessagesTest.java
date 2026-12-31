package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;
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

    @Test public void nightAndEveningTimes() {
        assertEquals("SEND_LATER [daily 00:00] [amma] [good night]", said("every night at 12 send good night to amma"));
        assertEquals("SEND_LATER [daily 01:00] [ravi] [hi]", said("every night at 1 send hi to ravi"));
        assertEquals("daily 05:00", RepeatingMessages.spec("every night at 5"));
        assertEquals("daily 18:00", RepeatingMessages.spec("every night at 6"));
        assertEquals("daily 22:30", RepeatingMessages.spec("every night at 10:30"));
        assertEquals("daily 21:00", RepeatingMessages.spec("every day at 9 at night"));
        assertEquals("daily 00:00", RepeatingMessages.spec("every day at 12 at night"));
        assertEquals("daily 02:00", RepeatingMessages.spec("every day at 2 at night"));
        assertEquals("daily 00:00", RepeatingMessages.spec("every evening at 12"));
        assertEquals("daily 19:00", RepeatingMessages.spec("every evening at 7"));
        assertEquals("daily 17:00", RepeatingMessages.spec("every day at 5 in the evening"));
        assertEquals("daily 07:00", RepeatingMessages.spec("every morning at 7"));
        assertEquals("daily 11:30", RepeatingMessages.spec("every morning at 11:30"));
        assertEquals("daily 14:00", RepeatingMessages.spec("every afternoon at 2"));
        assertEquals("daily 23:00", RepeatingMessages.spec("every night at 11 pm")); // a said am/pm still wins
        assertEquals("daily 13:00", RepeatingMessages.spec("every day at 13:00"));
    }

    @Test public void aTimeLeftInTheNameIsNotARepeat() {
        assertNull(RepeatingMessages.parse("every day at 9 pm send hi to ravi at 10"));
        assertFalse(said("every day at 9 pm send hi to ravi at 10").startsWith("SEND")); // never saved for "ravi at 10"
        assertEquals("SEND_LATER [daily 21:00] [ravi] [hi]", said("every day at 9 pm send hi to ravi"));
    }

    private static JSONObject waiting(String id, String to, String text, String every, long at) throws Exception {
        JSONObject o = new JSONObject().put("id", id).put("series", id).put("kind", ScheduledMessages.KIND).put("to", to).put("message", text).put("at", at);
        return every == null ? o : o.put("every", every);
    }

    @Test public void stopPhrasesThatNameNoWords() throws Exception {
        assertEquals("SCHEDULED_CANCEL [] [ravi] []", said("stop sending messages to ravi"));
        JSONObject daily = waiting("a", "Ravi", "good morning", "daily 09:00", at(8, 9, 0));
        List<JSONObject> one = Arrays.asList(daily);
        assertEquals(one, ScheduledMessages.pick(one, ""));
        // A time or a weekday is matched against when it's sent; with only one, that one either way.
        VoiceCommand nine = VoiceCommand.parse("cancel the 9 am message to amma");
        assertEquals(VoiceCommand.Type.SCHEDULED_CANCEL, nine.type);
        assertEquals("amma", nine.target);
        assertEquals(one, ScheduledMessages.pick(one, nine.message));
        VoiceCommand monday = VoiceCommand.parse("cancel the monday message to ravi");
        assertEquals(VoiceCommand.Type.SCHEDULED_CANCEL, monday.type);
        assertEquals(one, ScheduledMessages.pick(one, monday.message));
        assertEquals(one, ScheduledMessages.pick(one, "unrelated words"));
    }

    @Test public void pickingOneOfSeveral() throws Exception {
        JSONObject morning = waiting("a", "Amma", "good morning", "daily 09:00", at(8, 9, 0));
        JSONObject night = waiting("b", "Amma", "good night", "daily 21:30", at(7, 21, 30));
        JSONObject mon = waiting("c", "Amma", "weekly call", "weekly:1 10:00", at(14, 10, 0));
        JSONObject wkd = waiting("d", "Amma", "leaving office", "weekdays 18:00", at(8, 18, 0));
        JSONObject once = waiting("e", "Amma", "meet me at 5", null, at(9, 17, 0)); // Wednesday 5 PM
        List<JSONObject> all = Arrays.asList(morning, night, mon, wkd, once);
        assertEquals(Arrays.asList(morning), ScheduledMessages.pick(all, "good morning"));
        assertEquals(Arrays.asList(night), ScheduledMessages.pick(all, "good night"));
        assertEquals(Arrays.asList(morning), ScheduledMessages.pick(all, "9 am"));
        assertEquals(Arrays.asList(morning), ScheduledMessages.pick(all, "9"));
        assertEquals(Arrays.asList(night), ScheduledMessages.pick(all, "9:30"));
        assertEquals(Arrays.asList(night), ScheduledMessages.pick(all, "9:30 pm"));
        assertEquals(Arrays.asList(mon), ScheduledMessages.pick(all, "monday"));
        assertEquals(Arrays.asList(wkd), ScheduledMessages.pick(all, "weekday"));
        assertEquals(Arrays.asList(once), ScheduledMessages.pick(all, "wednesday"));
        assertEquals(Arrays.asList(morning), ScheduledMessages.pick(Arrays.asList(morning, night, wkd), "morning"));
        assertEquals(Arrays.asList(wkd), ScheduledMessages.pick(Arrays.asList(morning, night, wkd), "evening"));
        assertEquals(Arrays.asList(night), ScheduledMessages.pick(Arrays.asList(morning, night, wkd), "night"));
        assertEquals(Arrays.asList(once), ScheduledMessages.pick(all, "meet at 5")); // the time is part of the words
        assertEquals(all, ScheduledMessages.pick(all, "sending"));
        assertTrue(ScheduledMessages.pick(all, "birthday").isEmpty()); // several and nothing fits: ask, cancel nothing
        assertTrue(ScheduledMessages.pick(all, "11 am").isEmpty());
    }

    @Test public void travelKeepsTheClockTime() throws Exception {
        TimeZone was = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));
            long now = at(7, 8, 0), nine = at(7, 9, 0);
            JSONObject r = waiting("a", "Amma", "good morning", "daily 09:00", nine);
            assertEquals(-1, RepeatingMessages.retimed(r, now)); // same zone: nothing moves
            TimeZone.setDefault(TimeZone.getTimeZone("Europe/London"));
            long moved = RepeatingMessages.retimed(r, now);
            Calendar c = Calendar.getInstance(); c.setTimeInMillis(moved);
            assertEquals(9, c.get(Calendar.HOUR_OF_DAY));
            assertEquals(0, c.get(Calendar.MINUTE));
            assertTrue(moved > now);
            assertEquals(-1, RepeatingMessages.retimed(new JSONObject(r.toString()).put("firedAt", now), now)); // counting down
            assertEquals(-1, RepeatingMessages.retimed(waiting("b", "Amma", "hi", null, nine), now)); // one-time
        } finally {
            TimeZone.setDefault(was);
        }
    }

    @Test public void endsAfterItsLastDay() throws Exception {
        long now = java.time.LocalDateTime.of(2026, 12, 24, 10, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        java.util.function.BiFunction<Integer, Integer, Long> at = (day, hour) -> java.time.LocalDateTime.of(2026, 12, day, hour, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        String spec = "daily 09:00 last:2026-12-26";
        assertTrue(RepeatingMessages.isRepeat(spec));
        assertEquals((long) at.apply(25, 9), RepeatingMessages.first(spec, now));
        JSONObject r = new JSONObject().put("id", "wa-1").put("at", (long) at.apply(25, 9)).put("every", spec);
        JSONObject next = RepeatingMessages.following(r, at.apply(25, 9));
        assertEquals((long) at.apply(26, 9), next.getLong("at"));
        assertNull("that was the last one", RepeatingMessages.following(next, at.apply(26, 9)));
        assertEquals((long) at.apply(28, 9), RepeatingMessages.first("daily 09:00 from:2026-12-28", now));
        assertEquals("daily 09:00 last:2026-12-26", "daily 09:00 last:2026-12-26", r.getString("every"));
    }

    @Test public void firstAndLastDaySaid() {
        java.time.LocalDate today = java.time.LocalDate.of(2026, 12, 24);
        String[][] all = {{"send good morning to priya every day at 9 am for 3 days", "priya|good morning|daily 09:00 last:2026-12-26"}, {"send good morning to priya every day at 9 am until friday", "priya|good morning|daily 09:00 last:2026-12-25"},
                {"send hi to priya for the next 3 days", "priya|hi|daily 09:00 last:2026-12-26"}, {"send good morning to amma every day from monday at 7 am", "amma|good morning|daily 07:00 from:2026-12-28"}, {"priya ko 5 din tak roz good morning bhejo", "priya|good morning|daily 08:00 last:2026-12-28"}};
        for (String[] s : all) {
            VoiceCommand v = RepeatSpan.message(s[0], today, VoiceCommand::parse);
            assertEquals(s[0], s[1], v == null ? "none" : v.target + "|" + v.message + "|" + v.when);
        }
        for (String t : new String[]{"message ravi i am on leave for the next 3 days", "message ravi saying i am on leave for 3 days", "send good morning to priya every day at 9 am", "send good morning to priya", "remind me every day for 3 days to walk"})
            assertNull(t, RepeatSpan.message(t, today, VoiceCommand::parse));
    }
}
