package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class CookTimerTest {
    @Test public void foodTimersUseTheUsualCookingTime() {
        assertArrayEquals(new String[]{"TIMER", "600", ""}, CookTimer.parse("set a timer for pasta"));
        assertEquals("120", CookTimer.parse("maggi timer")[1]);
        assertEquals("360", CookTimer.parse("set a timer for soft boiled eggs")[1]);
        assertEquals("600", CookTimer.parse("timer for boiled eggs")[1]);
        assertEquals("1080", CookTimer.parse("start a timer for the rice")[1]);
        assertEquals("300", CookTimer.parse("chai ke liye timer lagao")[1]);
    }

    @Test public void otherTimersAreLeftAlone() {
        assertNull(CookTimer.parse("set a timer for 10 minutes"));
        assertNull(CookTimer.parse("set a timer"));
        assertNull(CookTimer.parse("cancel the pasta timer"));
        assertNull(CookTimer.parse("cook pasta"));
    }

    @Test public void howLongToBoilIsAQuestionNotATrip() {
        assertNull(Everyday.parse("how long to boil an egg"));
    }
}
