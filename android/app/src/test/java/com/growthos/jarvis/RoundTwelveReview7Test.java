package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

/** Round 12 review: decimal half hours, "at 5 and 30", "ring the bell at 5", Hindi "dedh ghante mein". */
public class RoundTwelveReview7Test {
    @Test public void decimalHoursAreHalfHours() {
        assertArrayEquals(new String[]{"+9000", "reminder", ""}, Reminders.today("remind me in 2.5 hours"));
        assertArrayEquals(new String[]{"+5400", "reminder", ""}, Reminders.today("remind me in 1.5 hours"));
        assertArrayEquals(new String[]{"+9000", "sleep", ""}, Reminders.today("remind me in 2 and a half hours to sleep"));
    }

    @Test public void atFiveAndThirtyIsFiveThirty() {
        assertArrayEquals(new String[]{"05:30", "reminder", "12h"}, Reminders.today("remind me at 5 and 30"));
        assertArrayEquals(new String[]{"17:30", "call ravi", ""}, Reminders.today("remind me at 5 and 30 pm to call ravi"));
        assertArrayEquals(new String[]{"05:00", "call ravi and buy milk", "12h"}, Reminders.today("remind me at 5 to call ravi and buy milk"));
    }

    @Test public void ringTheBellWithATimeIsNoCall() {
        assertEquals("i want the bell to ring at 5", HeardGaps.fix("ring the bell at 5"));
        assertEquals("i want the bell to ring", HeardGaps.fix("ring the bell"));
    }

    @Test public void hindiDedhGhanteMein() {
        assertEquals("remind me in an hour and a half", HeardGaps.fix("dedh ghante mein yaad dilana"));
        assertEquals("remind me in half an hour", HeardGaps.fix("aadha ghanta baad yaad dilana"));
        assertFalse(HeardGaps.fix("dedh ghante mein ghar aaunga").startsWith("remind"));
    }
}
