package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Calendar;
import java.util.TimeZone;
import org.json.JSONObject;
import org.junit.Test;

/** "remind me to drink water every hour": a repeating reminder in waking hours, 8 AM to 10 PM. */
public class IntervalsTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");

    private static long at(int day, int h, int m) {
        Calendar c = Calendar.getInstance(IST); c.clear(); c.set(2026, Calendar.DECEMBER, day, h, m, 0); return c.getTimeInMillis();
    }

    @Test public void readsTheInterval() {
        assertEquals(60, Intervals.fromWords("1 hour"));
        assertEquals(120, Intervals.fromWords("2 hours"));
        assertEquals(30, Intervals.fromWords("30 minutes"));
        assertEquals(0, Intervals.fromWords("10 minutes")); // too often: Jarvis explains instead
        assertEquals(0, Intervals.fromWords("23 hours"));
        assertEquals(60, Intervals.minutes("every:60"));
        assertEquals(0, Intervals.minutes("daily"));
        assertEquals(0, Intervals.minutes("every:5"));
        assertEquals("every hour", Intervals.name(60));
        assertEquals("every 2 hours", Intervals.name(120));
        assertEquals("every 90 minutes", Intervals.name(90));
    }

    @Test public void onlyInWakingHours() {
        assertEquals(at(15, 15, 30), Intervals.next(at(15, 14, 30), 60, IST));
        assertEquals(at(15, 22, 0), Intervals.next(at(15, 21, 0), 60, IST));
        assertEquals(at(16, 8, 0), Intervals.next(at(15, 21, 30), 60, IST)); // 10:30 PM is too late: 8 AM next day
        assertEquals(at(15, 8, 0), Intervals.next(at(15, 5, 0), 60, IST)); // 6 AM is too early: 8 AM
    }

    @Test public void clockTimesStepsIt() throws Exception {
        JSONObject r = new JSONObject().put("id", "x").put("text", "drink water").put("at", at(15, 14, 30)).put("repeat", "every:60");
        assertTrue(ClockTimes.repeats(r));
        assertEquals(false, ClockTimes.ensure(r, IST));
        assertEquals(at(15, 15, 30), ClockTimes.nextFor(r, at(15, 14, 30), IST));
        assertEquals(-1, ClockTimes.retimed(r, at(15, 14, 0), IST));
        assertEquals(false, AutomationStore.deliverLate(r, at(15, 15, 0)));
    }

    @Test public void saidAndListed() {
        assertTrue(Reminders.when(at(15, 15, 30), "every:60", at(15, 14, 40)).startsWith("every hour, next today at "));
        String w = Intervals.words("drink water", 60, at(15, 15, 30), IST);
        assertTrue(w, w.startsWith("Okay Boss, I'll remind you to drink water every hour, from 8 AM to 10 PM. The first one is "));
        assertTrue(w, w.endsWith("To end it, say: stop reminding me to drink water."));
    }

    @Test public void stopping() {
        VoiceCommand c = VoiceCommand.parse("stop reminding me to drink water");
        assertEquals(VoiceCommand.Type.REMINDER_DELETE, c.type);
        assertEquals("drink water", c.target);
    }

    @Test public void hindiAndTelugu() {
        for (String[] t : new String[][]{{"har ek ghante mein paani peene ki yaad dilana", "handy:every:1 hour", "paani peene"},
                {"har do ghante yaad dilana paani peena", "handy:every:2 hours", "paani peena"},
                {"prathi ganta neellu tagali ani gurtu cheyyi", "handy:every:1 hour", "neellu tagali"}}) {
            VoiceCommand c = VoiceCommand.parse(t[0]);
            assertEquals(t[0], t[1] + "|" + t[2], c.target + "|" + c.message);
        }
    }
}
