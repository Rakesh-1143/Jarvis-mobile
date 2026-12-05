package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.ZoneId;
import java.util.Calendar;
import org.junit.Test;

/** Typed chat gets the phone's own answers for world time, conversions and dates (it used to get IST, currency help, or a guessed year). */
public class TypedAnswersTest {
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private static long at(int year, int month, int day) {
        Calendar c = Calendar.getInstance(); c.clear(); c.set(year, month, day, 10, 0, 0); return c.getTimeInMillis();
    }

    @Test public void worldTimeIsLondonNotIndia() {
        String a = TypedAnswers.answer("what time is it in London", at(2026, Calendar.DECEMBER, 5), IST);
        assertTrue(a, a.startsWith("In London it's "));
        assertTrue(a, a.contains("5 hours 30 minutes behind you"));
    }

    @Test public void kilometresToMilesIsAUnitConversion() {
        assertEquals("10 kilometres is 6.21 miles.", TypedAnswers.answer("convert 10 km to miles", 0, IST));
        assertTrue(TypedAnswers.answer("100 fahrenheit in celsius", 0, IST).contains("37.78"));
    }

    @Test public void daysUntilChristmasUsesToday() {
        String a = TypedAnswers.answer("how many days until Christmas", at(2026, Calendar.DECEMBER, 5), IST);
        assertTrue(a, a.contains("in 20 days"));
        assertTrue(a, a.contains("25 December"));
    }

    @Test public void dayOfDate() {
        assertEquals("15 August 2027 is a Sunday.", TypedAnswers.answer("what day is 15 August", at(2026, Calendar.DECEMBER, 5), IST));
    }

    @Test public void everythingElseIsLeftToTheChat() {
        assertNull(TypedAnswers.answer("time entha", 0, IST));
        assertNull(TypedAnswers.answer("flip a coin", 0, IST));
        assertNull(TypedAnswers.answer("convert 100 USD to INR", 0, IST));
        assertNull(TypedAnswers.answer("how many days until amma's birthday", 0, IST));
        assertNull(TypedAnswers.answer("who is the prime minister of india", 0, IST));
        assertNull(TypedAnswers.answer("", 0, IST));
        assertNull(TypedAnswers.answer(null, 0, IST));
    }
}
