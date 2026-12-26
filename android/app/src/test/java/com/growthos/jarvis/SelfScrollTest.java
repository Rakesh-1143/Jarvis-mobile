package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.After;
import org.junit.Test;

/** When Jarvis lets go of a screen that it scrolls by itself. */
public class SelfScrollTest {
    private static final String WA = "com.whatsapp";

    @After public void end() { TouchWatch.stop(TouchWatch.start()); }

    @Test public void itStopsForTheOwner() {
        assertNull(SelfScroll.why(false, WA, WA));
        assertEquals("you touched the screen", SelfScroll.why(true, WA, WA));
        assertEquals("another app came up", SelfScroll.why(false, WA, "com.instagram.android"));
        assertNull("Android can't say for a moment", SelfScroll.why(false, WA, null));
        assertNull("it began on a screen without a known app", SelfScroll.why(false, null, WA));
    }

    /** WhatsApp was scrolled up to 50 pages for a name; the AI's own search came back three times as far as it went. */
    @Test public void aSearchIsAFewPages() {
        assertTrue(SelfScroll.LOOK <= 10);
        assertTrue(AgentFind.MAX_SCROLLS + AgentFind.BACK_SCROLLS <= 18);
        assertTrue("from the end of 80 rows (9 pages) back to the top in one go", AgentFind.backLimit("up", 0) >= 10);
    }

    @Test public void onlyTheOwnersFingerCounts() {
        TouchWatch.start();
        assertFalse(TouchWatch.touched());
        TouchWatch.own(350); // Jarvis swipes: JVM time stands still at 0
        TouchWatch.touch(20);
        TouchWatch.touch(350 + TouchWatch.LATE_MS); // sent on time, arrived late on a slow phone
        assertFalse(TouchWatch.touched());
        TouchWatch.touch(351 + TouchWatch.LATE_MS);
        assertTrue(TouchWatch.touched());
        TouchWatch.start(); // the next job starts fresh
        assertFalse(TouchWatch.touched());
    }

    @Test public void anOlderJobDoesntEndANewerOnesWatch() {
        int first = TouchWatch.start(), second = TouchWatch.start();
        assertNotEquals(first, second);
        TouchWatch.stop(first);
        TouchWatch.touch(10_000);
        assertTrue(TouchWatch.touched());
        TouchWatch.stop(second);
    }
}
