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
}
