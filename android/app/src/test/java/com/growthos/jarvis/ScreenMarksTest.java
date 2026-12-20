package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

public class ScreenMarksTest {
    @Test public void badgeSitsAtTheElementsCorner() {
        // A 1080-wide screen shrunk to 540: the element at (200, 400) gets its number at (100, 200).
        assertArrayEquals(new int[] {100, 200}, ScreenMarks.place(200, 400, 0.5f, 540, 1170, 20, 16));
    }

    @Test public void badgeStaysInsideThePicture() {
        assertArrayEquals(new int[] {520, 1154}, ScreenMarks.place(1078, 2338, 0.5f, 540, 1170, 20, 16));
        assertArrayEquals(new int[] {0, 0}, ScreenMarks.place(-30, -10, 0.5f, 540, 1170, 20, 16));
    }

    @Test public void tinyElementsGetNoNumber() {
        assertFalse(ScreenMarks.worthMarking(8, 40, 0.5f));
        assertTrue(ScreenMarks.worthMarking(48, 48, 0.5f));
    }

    @Test public void nothingToDrawKeepsThePicture() {
        assertNull(ScreenMarks.draw(null, null, 0.5f));
    }
}
