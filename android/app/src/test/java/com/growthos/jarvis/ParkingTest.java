package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import org.junit.Test;

/** "my car is parked at gate 4" is remembered; "find my car" and "where is my car" answer with it. */
public class ParkingTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void saved() {
        assertEquals("REMEMBER||i parked at gate 4", said("my car is parked at gate 4"));
        assertEquals("REMEMBER||i parked on level 2", said("my car is parked on level 2"));
    }

    @Test public void asked() {
        for (String t : new String[]{"find my car", "where is my car parked", "where did i park"}) assertEquals(t, "RECALL|parked|", said(t));
        assertEquals("RECALL|car|", said("where is my car")); // the parking fact still answers it
        assertEquals("RECALL|wallet|", said("where is my wallet"));
    }

    @Test public void answered() {
        assertEquals("i parked at gate 4", Memory.recall(Arrays.asList("my wife's name is priya", "i parked at gate 4"), "car"));
        assertEquals("my car keys are in the drawer", Memory.recall(Arrays.asList("my car keys are in the drawer", "i parked at gate 4"), "car keys"));
    }
}
