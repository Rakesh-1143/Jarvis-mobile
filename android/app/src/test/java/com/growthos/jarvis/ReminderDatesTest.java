package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Two dates in one reminder: "on the 5th and 20th" set only one of them. */
public class ReminderDatesTest {
    private static void each(String said, String... jobs) { assertArrayEquals(said, jobs, ReminderDates.of(said).toArray()); }

    @Test public void oneSentenceForEachDate() {
        each("remind me on the 5th and 20th to pay the bills", "remind me on the 5th to pay the bills", "remind me on the 20th to pay the bills");
        each("remind me on 5 and 10 january to pay", "remind me on 5 january to pay", "remind me on 10 january to pay");
        each("remind me on the 1st and 15th of every month to pay the maid", "remind me on the 1st of every month to pay the maid", "remind me on the 15th of every month to pay the maid");
        each("remind me today and tomorrow at 9 pm to take medicine", "remind me today at 9 pm to take medicine", "remind me tomorrow at 9 pm to take medicine");
        each("5 aur 20 tarikh ko bill bharna yaad dilana", "5 tarikh ko bill bharna yaad dilana", "20 tarikh ko bill bharna yaad dilana");
    }

    @Test public void otherNumbersStay() {
        for (String s : new String[]{"remind me on the 5th to buy 2 and 3 number batteries", "remind me on monday and thursday to call", "remind me at 5 and 8 to eat", "call ravi and priya", "message ravi on the 5th and 20th"}) assertNull(s, ReminderDates.of(s));
        assertEquals("1st 2nd 3rd 4th 11th 21st 22nd 31st", ReminderDates.nth(1) + " " + ReminderDates.nth(2) + " " + ReminderDates.nth(3) + " " + ReminderDates.nth(4) + " " + ReminderDates.nth(11) + " " + ReminderDates.nth(21) + " " + ReminderDates.nth(22) + " " + ReminderDates.nth(31));
    }
}
