package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.time.LocalDateTime;
import org.junit.Test;

/** A new alarm the Clock app lost is noticed from the phone's next alarm. */
public class AlarmThereTest {
    private static final LocalDateTime THURSDAY_10_PM = LocalDateTime.of(2026, 12, 31, 22, 0);

    private static LocalDateTime at(int day, int h, int m) { return LocalDateTime.of(2027, 1, day, h, m); }

    @Test public void whenItRingsFirst() {
        assertEquals(at(1, 6, 0), AlarmThere.rings("06:00", null, THURSDAY_10_PM));
        assertEquals(LocalDateTime.of(2026, 12, 31, 22, 30), AlarmThere.rings("22:30", null, THURSDAY_10_PM));
        assertEquals("the minute it is now: tomorrow", at(1, 22, 0), AlarmThere.rings("22:00", null, THURSDAY_10_PM));
        assertEquals("every Monday and Wednesday", at(4, 6, 0), AlarmThere.rings("06:00", AlarmDays.of("weekly:24"), THURSDAY_10_PM));
        assertEquals("on weekends", at(2, 8, 0), AlarmThere.rings("08:00", AlarmDays.of("weekends"), THURSDAY_10_PM));
        assertEquals("every Thursday, still today", LocalDateTime.of(2026, 12, 31, 23, 0), AlarmThere.rings("23:00", AlarmDays.of("weekly:5"), THURSDAY_10_PM));
    }

    @Test public void isItMissing() {
        LocalDateTime seven = at(1, 7, 0);
        assertTrue("no alarm at all", AlarmThere.missing(null, seven, THURSDAY_10_PM));
        assertTrue("only a later one", AlarmThere.missing(at(1, 7, 30), seven, THURSDAY_10_PM));
        assertFalse("there it is", AlarmThere.missing(seven, seven, THURSDAY_10_PM));
        assertFalse("an earlier one hides it", AlarmThere.missing(at(1, 6, 0), seven, THURSDAY_10_PM));
        assertFalse("it has rung", AlarmThere.missing(null, seven, seven));
    }
}
