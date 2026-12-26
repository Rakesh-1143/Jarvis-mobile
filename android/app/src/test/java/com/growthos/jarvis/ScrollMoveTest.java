package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

/** Whether a list really moved, judged from the words on screen before and after. The list here goes from 200 to 2200. */
public class ScrollMoveTest {
    private static final int TOP = 200, BOTTOM = 2200;

    /** Items of 400 pixels, "item 0" first; what doesn't fit is cut off at the list's edge. */
    private static Map<String, int[]> at(int offset) {
        Map<String, int[]> m = new HashMap<>();
        for (int i = 0; i < 40; i++) {
            int t = TOP + i * 400 - offset, b = t + 400;
            if (b > TOP && t < BOTTOM) m.put("item " + i, new int[] {Math.max(t, TOP), Math.min(b, BOTTOM)});
        }
        return m;
    }

    private static int moved(int from, int to, boolean down) { return ScrollMove.moved(at(from), at(to), TOP, BOTTOM, down); }

    @Test public void howFarItWent() {
        assertEquals(0, moved(1000, 1000, true));
        assertEquals(120, moved(1000, 1120, true)); // YouTube: a little once, then never again
        assertEquals(120, moved(1120, 1000, false));
        assertEquals(1000, moved(0, 1000, true));
        assertEquals(ScrollMove.PAGE, moved(0, 2000, true)); // nothing of the first screen is left
        assertEquals("not the way that was asked", 0, moved(1000, 1120, false));
        assertEquals("a few pixels are no scroll", 0, moved(1000, 1010, true));
        assertEquals(ScrollMove.UNKNOWN, ScrollMove.moved(new HashMap<>(), at(0), TOP, BOTTOM, true));
    }

    @Test public void aLittleIsNotEnough() {
        assertFalse(ScrollMove.enough(120, BOTTOM - TOP));
        assertTrue(ScrollMove.enough(900, BOTTOM - TOP));
        assertTrue(ScrollMove.enough(ScrollMove.PAGE, BOTTOM - TOP));
        assertFalse(ScrollMove.enough(ScrollMove.UNKNOWN, BOTTOM - TOP));
    }

    @Test public void theFingerStaysAwayFromTheEdges() {
        List<int[]> none = new ArrayList<>();
        int[] down = ScrollMove.finger(TOP, BOTTOM, none, true, false), up = ScrollMove.finger(TOP, BOTTOM, none, false, false);
        assertTrue("up the screen to go down", down[0] > down[1] && down[1] > TOP + 100 && down[0] < BOTTOM - 100);
        assertTrue(up[0] < up[1] && up[0] > TOP + 100 && up[1] < BOTTOM - 100);
        assertTrue("half of the list at least", down[0] - down[1] >= 900 && up[1] - up[0] >= 900);
        assertNotEquals("a second try starts elsewhere", down[0], ScrollMove.finger(TOP, BOTTOM, none, true, true)[0]);
    }

    /** A shelf of Shorts inside YouTube's results keeps a swipe that starts on it. */
    @Test public void theFingerStartsOutsideAListInsideTheList() {
        List<int[]> shelf = new ArrayList<>();
        shelf.add(new int[] {1500, 2150});
        int[] y = ScrollMove.finger(TOP, BOTTOM, shelf, true, false);
        assertTrue(y[0] < 1500 && y[1] > TOP);
    }

    @Test public void clocksAndCountersAreNoWords() {
        assertTrue(ScrollMove.tells("Believer by Imagine Dragons"));
        assertTrue(ScrollMove.tells("అమ్మ"));
        for (String s : new String[] {"0:42", "12", "3 minutes 4 seconds", "59 seconds", "…"}) assertFalse(s, ScrollMove.tells(s));
    }

    @Test public void anotherReelHasOtherWords() {
        Map<String, int[]> a = new HashMap<>(), b = new HashMap<>();
        for (String s : new String[] {"First short", "@one", "Like", "Share"}) a.put(s, new int[] {0, 10});
        for (String s : new String[] {"Second short", "@two", "Like", "Share"}) b.put(s, new int[] {0, 10});
        assertTrue(ScrollMove.otherReel(a, b));
        assertFalse(ScrollMove.otherReel(a, new HashMap<>(a)));
    }
}
