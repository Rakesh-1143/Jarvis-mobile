package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.TimeZone;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

/**
 * Reminder wordings that only the AI understood: several dates at once, "it" after a list, moving a reminder that repeats
 * every so many hours, the days said first, and Hindi-English ones without a task. The old wordings must read as before.
 */
public class RemindMoreTest {
    private static final TimeZone TZ = TimeZone.getDefault();

    private static long at(int month, int day, int h, int m) { return LocalDateTime.of(2027, month, day, h, m).atZone(TZ.toZoneId()).toInstant().toEpochMilli(); }

    private static void is(String said, VoiceCommand.Type type, String target, String message) {
        VoiceCommand c = VoiceCommand.parse(said);
        assertEquals(said, type, c.type);
        assertEquals(said, target, c.target);
        assertEquals(said, message, c.message);
    }

    private static void dates(String said, String payload) { is(said, VoiceCommand.Type.INFO, RemindMore.JOB, payload); }

    private static void parts(String said, String... jobs) { assertEquals(said, Arrays.asList(jobs), MultiTask.parts(said)); }

    private static void every(String said, String payload) {
        String[] r = RemindEvery.parse(said);
        assertNotNull(said, r);
        assertArrayEquals(said, new String[]{"INFO", RemindEvery.JOB, payload}, r);
        is(said, VoiceCommand.Type.INFO, RemindEvery.JOB, payload); // the whole sentence reads so too
    }

    // ---------- several dates: one reminder each, one answer ----------

    @Test public void twoDatesAreTwoRemindersInOneJob() {
        dates("remind me on 5 and 10 January to pay rent", "date:01-05 09:00;date:01-10 09:00|1|pay rent");
        dates("Remind me on 5th and 10th January to pay rent.", "date:01-05 09:00;date:01-10 09:00|1|pay rent");
        dates("remind me on 5 january and 10 january to pay rent", "date:01-05 09:00;date:01-10 09:00|1|pay rent");
        dates("hey jarvis please remind me on five and ten january to pay rent", "date:01-05 09:00;date:01-10 09:00|1|pay rent");
    }

    @Test public void aTimeSaidIsForEveryDate() {
        dates("remind me on january 5 and january 10 at 8 pm to pay rent", "date:01-05 20:00;date:01-10 20:00||pay rent");
        dates("remind me on 5 and 10 january at 8 pm to pay rent", "date:01-05 20:00;date:01-10 20:00||pay rent");
    }

    @Test public void threeDatesAndMonthlyDays() {
        dates("remind me on 5, 10 and 15 january to pay rent", "date:01-05 09:00;date:01-10 09:00;date:01-15 09:00|1|pay rent");
        dates("remind me on the 5th and 20th of every month to pay rent", "monthly:5 09:00;monthly:20 09:00|1|pay rent");
    }

    @Test public void hindiEnglishDates() {
        dates("5 aur 10 january ko rent bharna yaad dilana", "date:01-05 09:00;date:01-10 09:00|1|rent bharna");
        dates("5 aur 10 january ko yaad dilana ki rent bharna hai", "date:01-05 09:00;date:01-10 09:00|1|rent bharna hai");
        dates("mujhe 5 aur 10 january ko rent bharne ki yaad dilana", "date:01-05 09:00;date:01-10 09:00|1|rent bharne");
        dates("5 aur 10 january ko shaam 6 baje yaad dilana", "date:01-05 18:00;date:01-10 18:00||reminder");
    }

    @Test public void noTaskSaidIsAskedFor() {
        dates("remind me on 5 and 10 january", "date:01-05 09:00;date:01-10 09:00|1|reminder"); // was one reminder "on 5 and" on 10 January
        dates("5 aur 10 january ko yaad dilana", "date:01-05 09:00;date:01-10 09:00|1|reminder");
        assertEquals("pay rent", RemindMore.answer("To pay rent."));
        assertEquals("call amma", RemindMore.answer("remind me to call amma please"));
    }

    @Test public void theJobIsNotSplitAgain() {
        parts("remind me on 5 and 10 january to pay rent");
        parts("5 aur 10 january ko rent bharna yaad dilana");
        assertTrue(RemindMore.many(VoiceCommand.parse("remind me on 5 and 10 january to pay rent")));
    }

    @Test public void oneSentenceSaysEveryReminder() {
        long now = at(1, 1, 10, 0);
        assertEquals("Okay Boss, two reminders: 5 January and 10 January at 9:00 AM, pay rent. You didn't say a time, so I set 9 in the morning, as usual.",
                RemindMore.words(new String[]{"date:01-05 09:00", "date:01-10 09:00"}, "pay rent", true, now));
        assertEquals("Okay Boss, three reminders: 5 January, 10 January and 15 January at 8:00 PM, pay rent.",
                RemindMore.words(new String[]{"date:01-05 20:00", "date:01-10 20:00", "date:01-15 20:00"}, "pay rent", false, now));
        assertEquals("Okay Boss, two reminders: 5 January at 9:00 AM and 10 January at 8:00 PM, pay rent.",
                RemindMore.words(new String[]{"date:01-05 09:00", "date:01-10 20:00"}, "pay rent", false, now));
        assertEquals("Okay Boss, two reminders: today and tomorrow at 9:00 PM, take medicine.",
                RemindMore.words(new String[]{"date:01-01 21:00", "tomorrow 21:00"}, "take medicine", false, now));
    }

    @Test public void eachDateIsSavedAsItsOwnReminder() throws JSONException {
        long now = at(1, 1, 10, 0);
        JSONObject r = RemindMore.reminder("date:01-10 09:00", "pay rent", now, 1, TZ);
        assertEquals(at(1, 10, 9, 0), r.getLong("at"));
        assertEquals("none", r.getString("repeat"));
        assertEquals("pay rent", r.getString("text"));
        assertEquals("voice-" + now + "-1", r.getString("id"));
        assertEquals("monthly:5", RemindMore.reminder("monthly:5 09:00", "pay rent", now, 0, TZ).getString("repeat"));
    }

    // ---------- a list, then "it" ----------

    @Test public void itIsWhatWasAddedToTheList() {
        parts("add milk to my list and remind me at 6 to buy it", "add milk to my list", "remind me at 6 to buy milk");
        parts("add milk to my shopping list and remind me tomorrow at 6 to buy it", "add milk to my shopping list", "remind me tomorrow at 6 to buy milk");
        parts("add milk and eggs to my shopping list and remind me at 6 to buy them", "add milk and eggs to my shopping list", "remind me at 6 to buy milk and eggs");
    }

    @Test public void aReminderWithoutATaskGetsTheList() {
        parts("add milk to my list and remind me at 6", "add milk to my list", "remind me at 6 to buy milk");
        parts("add call the bank to my to do list and remind me at 5 to do it", "add call the bank to my to do list", "remind me at 5 to call the bank");
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("add call the bank to my to do list and remind me at 5 to do it").type); // was a calendar event
        assertEquals("buy milk", VoiceCommand.steps("add milk to my list and remind me at 6 to buy it").get(1).message);
        assertEquals(2, VoiceCommand.steps("add call the bank to my to do list and remind me at 5 to do it").size());
    }

    // ---------- reminders every so many hours ----------

    @Test public void anHourlyReminderGetsANewInterval() {
        every("move my hourly water reminder to every 2 hours", "water|120|-1");
        every("change my water reminder to every two hours", "water|120|-1");
        every("make my water reminder every 30 minutes", "water|30|-1");
        every("change the reminder about water to every half hour", "water|30|-1");
        every("change my water reminder from hourly to every 2 hours", "water|120|-1");
        every("make my reminder hourly", "*|60|-1");
    }

    @Test public void anHourlyReminderGetsAStart() {
        every("change my water reminder to start at 9", "water|0|540");
        every("change my water reminder to every 2 hours starting at 10", "water|120|600");
        every("start my water reminder at 9 am", "water|0|540");
        every("move my hourly water reminder to 9", "water|0|540");
        every("water reminder ko 9 baje se shuru karo", "water|0|540");
        every("paani wala reminder har 2 ghante kar do", "paani|120|-1");
        assertNull(RemindEvery.parse("change my water reminder to start at 11 pm")); // after 10 PM nothing would ring
        assertEquals(14 * 60, RemindEvery.start("2", null, null, null));
    }

    @Test public void theNewRingsKeepTheStart() throws JSONException {
        JSONObject water = new JSONObject().put("id", "w").put("text", "drink water").put("repeat", "every:60").put("at", at(1, 1, 11, 0));
        JSONObject moved = RemindEvery.changed(water, 120, 540, at(1, 1, 10, 30), TZ);
        assertEquals("every:120", moved.getString("repeat"));
        assertEquals(540, moved.getInt(RemindEvery.FROM));
        assertEquals(at(1, 1, 11, 0), moved.getLong("at")); // 9, 11, 1 …: the next one after 10:30
        assertEquals(at(1, 2, 9, 0), RemindEvery.changed(water, 0, 540, at(1, 1, 22, 30), TZ).getLong("at"));
        assertEquals(at(1, 2, 9, 0), RemindEvery.next(moved, at(1, 1, 21, 0), 120, TZ)); // 11 PM is too late: tomorrow at the start
        assertEquals(at(1, 1, 9, 0), RemindEvery.next(moved, at(1, 1, 7, 0), 120, TZ));
        assertEquals(Intervals.next(at(1, 1, 7, 0), 60, TZ), RemindEvery.next(water, at(1, 1, 7, 0), 60, TZ)); // without a start: as before
        assertEquals("Okay Boss, your reminder to drink water now rings every 2 hours, from 9:00 AM to 10 PM. The next one is at 11:00 AM.", RemindEvery.words(moved, at(1, 1, 10, 30), TZ));
        assertNull(RemindEvery.changed(new JSONObject().put("repeat", "daily"), 0, 540, at(1, 1, 10, 30), TZ));
    }

    @Test public void onlyRemindersThatRepeatEverySoOftenAreFound() throws JSONException {
        JSONObject water = new JSONObject().put("text", "drink water").put("repeat", "every:60"), gym = new JSONObject().put("text", "gym").put("repeat", "daily");
        assertEquals(1, RemindEvery.find(Arrays.asList(water, gym), "paani").size());
        assertEquals(1, RemindEvery.find(Arrays.asList(water, gym), "*").size());
        assertTrue(RemindEvery.find(Arrays.asList(water, gym), "gym").isEmpty());
    }

    // ---------- days first, and Hindi-English without a task ----------

    @Test public void theDaysSaidFirst() {
        is("every monday and thursday at 8 remind me to go to the gym", VoiceCommand.Type.REMINDER_PLAN, "on:14 08:00", "go to the gym");
        is("remind me every monday and thursday at 8 to go to the gym", VoiceCommand.Type.REMINDER_PLAN, "on:14 08:00", "go to the gym");
    }

    @Test public void hindiEnglishWithoutATask() {
        is("kal subah 7 baje yaad dilao", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 07:00", Reminders.NO_TASK); // was 7 PM with the task "am"
        is("kal subah 7 baje mujhe yaad dilana", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 07:00", Reminders.NO_TASK);
        is("kal shaam 6 baje yaad dilao", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 18:00", Reminders.NO_TASK);
        is("5 january ko yaad dilana", VoiceCommand.Type.REMINDER_PLAN, "date:01-05 09:00", Reminders.NO_TASK); // was "january ko" at 5 o'clock
        is("5 tarikh ko yaad dilana", VoiceCommand.Type.REMINDER_PLAN, "date:" + Reminders.dayOfMonth(5, 9, 0, System.currentTimeMillis()) + " 09:00", Reminders.NO_TASK); // the next 5th
    }

    @Test public void onNextFriday() {
        for (String day : new String[]{"on friday", "next friday", "on next friday", "on this friday", "on coming friday", "on the next friday"}) // the task was "on to lock the gate"
            is("remind me " + day + " at 9 pm to lock the gate", VoiceCommand.Type.REMINDER_PLAN, "dow:5 21:00", "lock the gate");
    }

    // ---------- what must not change ----------

    @Test public void oldWordingsStay() {
        is("remind me tomorrow at 9 to call ravi", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 09:00", "call ravi");
        is("remind me on 25 december to wish amma", VoiceCommand.Type.REMINDER_PLAN, "date:12-25 09:00", "wish amma");
        is("remind me on 5 january to pay rent", VoiceCommand.Type.REMINDER_PLAN, "date:01-05 09:00", "pay rent");
        is("remind me every monday at 8 to go to the gym", VoiceCommand.Type.REMINDER_PLAN, "weekly:1 08:00", "go to the gym");
        is("remind me on monday and thursday to call", VoiceCommand.Type.REMINDER_PLAN, "on:14 09:00", "call");
        is("remind me in 10 minutes to check the oven", VoiceCommand.Type.REMINDER, "+600", "check the oven");
        is("remind me at 5 pm to call mom", VoiceCommand.Type.REMINDER, "17:00", "call mom");
        is("remind me to drink water every hour", VoiceCommand.Type.INFO, "handy:every:1 hour", "drink water");
        is("kal subah 7 baje dawai lene ki yaad dilao", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 07:00", "dawai lene");
        is("remind me to pay the bill until friday", VoiceCommand.Type.REMINDER_PLAN, "dow:5 09:00", "pay the bill");
        is("add milk to my shopping list", VoiceCommand.Type.LIST_ADD, "shopping", "milk");
        is("delete my water reminder", VoiceCommand.Type.REMINDER_DELETE, "water", "");
        is("stop reminding me to drink water", VoiceCommand.Type.REMINDER_DELETE, "drink water", "");
    }

    @Test public void oldSplitsAndMovesStay() {
        parts("remind me at 5 to call ravi and at 6 to go to the gym", "remind me at 5 to call ravi", "remind me at 6 to go to the gym");
        parts("remind me to take medicine at 8 am and 8 pm every day", "remind me to take medicine at 8 am every day", "remind me to take medicine at 8 pm every day");
        parts("add milk to my shopping list");
        is("move my 5 pm reminder to 6", VoiceCommand.Type.INFO, "moto14:remmove", "at:17:00|06:00||0");
        is("change my gym reminder to tuesday", VoiceCommand.Type.INFO, "moto14:remmove", "gym|||wd:2");
        is("postpone my gym reminder by 1 hour", VoiceCommand.Type.INFO, "moto14:remmove", "gym|||by:60");
        is("gym wala reminder 7 baje kar do", VoiceCommand.Type.INFO, "moto14:remmove", "gym|07:00||0");
        assertNull(RemindEvery.parse("move my 5 pm reminder to 6"));
        assertFalse(RemindMore.many(VoiceCommand.parse("remind me on 5 january to pay rent")));
    }

    @Test public void nthWeekdaysOfTheMonthStayOneMonthlyPlan() {
        assertEquals("nth:24:6 09:00", VoiceCommand.parse("remind me on the 2nd and 4th saturday of every month to go to the bank").target);
        assertNull(RemindMore.dates("remind me on the 2nd and 4th saturday of every month to go to the bank"));
    }
}
