package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Monthly reminders and "until I do it" on the phone: its own pattern engine, saved reminders and alarms. */
@RunWith(AndroidJUnit4.class)
public class RemindersOnPhoneTest {
    private static final String ID = "test-nag", MONTHLY = "test-monthly";
    private final Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();

    @After public void tidyUp() {
        AutomationStore.remove(c, ID);
        AutomationStore.remove(c, MONTHLY);
    }

    private void fire(String id) { new ReminderReceiver().onReceive(c, new Intent(AutomationStore.ACTION_FIRE).putExtra("id", id)); }

    private static JSONObject reminder(String id, String repeat) throws Exception {
        return new JSONObject().put("id", id).put("text", "pay rent").put("at", System.currentTimeMillis() + 3_600_000L).put("repeat", repeat);
    }

    @Test public void theNewSentencesAreUnderstoodOnThePhone() {
        assertEquals("monthly:5 09:00", VoiceCommand.parse("remind me on the 5th of every month to pay rent").target);
        assertEquals("monthly:5 09:00", VoiceCommand.parse("हर महीने 5 तारीख को किराया देना याद दिलाना").target);
        assertEquals("17:00||call the bank", VoiceCommand.parse("remind me at 5 pm to call the bank until i do it").message);
        assertEquals("on:14 18:00", VoiceCommand.parse("remind me every monday and thursday at 6 pm to go to the gym").target);
        assertEquals("nth:24:6 09:00", VoiceCommand.parse("remind me on the 2nd and 4th saturday of every month to go to the bank").target);
        assertEquals("skip|tomorrow|gym", VoiceCommand.parse("skip my gym reminder tomorrow").message);
        assertEquals("medicine|07:00|am|0", VoiceCommand.parse("medicine wala reminder subah 7 baje kar do").message);
        assertEquals("moto14:cheaper", VoiceCommand.parse("which is cheaper 500 grams for 60 or 1 kg for 110").target);
        assertEquals("last|did|0|change|gas cylinder", VoiceCommand.parse("nenu gas cylinder marchanu").message);
        assertEquals("last|when||change|gas cylinder", VoiceCommand.parse("when did i last change the gas cylinder").message);
        assertEquals("1|acre|cent", VoiceCommand.parse("how many cents in an acre").target);
    }

    @Test public void itRingsAgainUntilDone() throws Exception {
        AutomationStore.put(c, reminder(ID, "daily").put(Nag.LEFT, Nag.TIMES));
        fire(ID);
        assertNotNull(AutomationStore.find(c, Nag.PREFIX + ID));
        fire(Nag.PREFIX + ID);
        assertEquals(Nag.TIMES - 2, AutomationStore.find(c, Nag.PREFIX + ID).getInt(Nag.LEFT));
        assertTrue(Nag.settle(c, ID.hashCode()) > 0);
        assertNull(AutomationStore.find(c, Nag.PREFIX + ID));
        assertNotNull(AutomationStore.find(c, ID)); // the daily one stays
    }

    @Test public void aMonthlyOneMovesToTheNextMonth() throws Exception {
        JSONObject r = reminder(MONTHLY, "monthly:31");
        AutomationStore.put(c, r);
        long first = r.getLong("at");
        fire(MONTHLY);
        assertTrue(AutomationStore.find(c, MONTHLY).getLong("at") > first);
        assertNull(AutomationStore.find(c, Nag.PREFIX + MONTHLY));
    }

    @Test public void oneMovedJustOnceGoesBackToItsOwnTime() throws Exception {
        long now = System.currentTimeMillis();
        JSONObject r = reminder(MONTHLY, "daily").put("at", now + 1_000L).put("clock", ClockTimes.clockOf(now + 7_200_000L, java.util.TimeZone.getDefault())).put(ClockTimes.INSTEAD, now + 7_200_000L);
        AutomationStore.put(c, r);
        AutomationStore.rescheduleAll(c); // a restart keeps the moved ring
        assertEquals(now + 1_000L, AutomationStore.find(c, MONTHLY).getLong("at"));
        fire(MONTHLY);
        assertTrue(AutomationStore.find(c, MONTHLY).getLong("at") > now + 7_200_000L); // tomorrow's, not the one it stood in for
    }
}
