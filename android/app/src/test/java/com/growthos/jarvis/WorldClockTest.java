package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.time.Instant;
import java.time.ZoneId;
import org.junit.Test;

public class WorldClockTest {
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    // 2026-12-01 10:30 in India = 05:00 UTC
    private static final Instant NOW = Instant.parse("2026-12-01T05:00:00Z");

    @Test public void understandsTheQuestion() {
        assertEquals("london", WorldClock.place("what time is it in london"));
        assertEquals("new york", WorldClock.place("what's the time in new york"));
        assertEquals("dubai", WorldClock.place("time in dubai"));
        assertEquals("tokyo", WorldClock.place("tokyo time"));
        assertEquals("us", WorldClock.place("what time is it in the us"));
        assertNull(WorldClock.place("screen time"));
        assertNull(WorldClock.place("what time is it"));
    }

    @Test public void saysTheTimeThere() {
        assertEquals("In London it's 5:00 AM. That's 5 hours 30 minutes behind you.", WorldClock.say("london", NOW, INDIA));
        assertEquals("In Dubai it's 9:00 AM. That's 1 hour 30 minutes behind you.", WorldClock.say("dubai", NOW, INDIA));
        assertEquals("In Tokyo it's 2:00 PM. That's 3 hours 30 minutes ahead of you.", WorldClock.say("tokyo", NOW, INDIA));
        assertEquals("In New York it's 12:00 AM. That's 10 hours 30 minutes behind you.", WorldClock.say("new york", NOW, INDIA));
        assertEquals("In Los Angeles it's 9:00 PM, Monday. That's 13 hours 30 minutes behind you.", WorldClock.say("los angeles", NOW, INDIA));
        assertEquals("In Hyderabad it's 10:30 AM. Same time as you.", WorldClock.say("hyderabad", NOW, INDIA));
        assertEquals("In Lisbon it's 5:00 AM. That's 5 hours 30 minutes behind you.", WorldClock.say("lisbon", NOW, INDIA)); // from the zone list
        assertEquals("Boss, I don't know the time zone for atlantis.", WorldClock.say("atlantis", NOW, INDIA));
    }
}
