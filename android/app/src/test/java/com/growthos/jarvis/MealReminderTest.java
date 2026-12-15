package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "remind me to take medicine after lunch": meal words become a clock time (breakfast 9 AM, lunch 2 PM, dinner 9 PM, bed 10 PM). */
public class MealReminderTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void mealTimes() {
        assertEquals("REMINDER|14:00|take medicine", said("remind me to take medicine after lunch"));
        assertEquals("REMINDER|21:00|take my tablets", said("remind me after dinner to take my tablets"));
        assertEquals("REMINDER|22:00|brush", said("remind me to brush before bed"));
        assertEquals("REMINDER|09:00|take vitamins", said("remind me to take vitamins after breakfast"));
        assertEquals("REMINDER|12:30|wash hands", said("remind me to wash hands before lunch"));
        assertEquals("REMINDER|14:00|call ravi", said("remind me in the afternoon to call ravi"));
    }
}
