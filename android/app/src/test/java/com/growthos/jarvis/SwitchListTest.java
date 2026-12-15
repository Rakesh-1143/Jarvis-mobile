package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

/** "turn off wifi bluetooth and data", said with no comma: three switches. */
public class SwitchListTest {
    @Test public void listedSwitches() {
        assertEquals(Arrays.asList("turn off wifi", "turn off bluetooth", "turn off data"), MultiTask.parts("turn off wifi bluetooth and data"));
        assertEquals(Arrays.asList("turn on wifi", "turn on bluetooth", "turn on location"), MultiTask.parts("turn on wifi bluetooth and location"));
        assertEquals(Arrays.asList("turn off wifi", "turn off bluetooth", "turn off data"), MultiTask.parts("wifi bluetooth aur data off karo"));
    }

    @Test public void othersStay() {
        assertEquals("turn on torch", MultiTask.listedSwitches("turn on torch"));
        assertEquals("open wifi bluetooth and data settings", MultiTask.listedSwitches("open wifi bluetooth and data settings"));
        assertEquals(Collections.emptyList(), MultiTask.parts("turn on torch"));
    }
}
