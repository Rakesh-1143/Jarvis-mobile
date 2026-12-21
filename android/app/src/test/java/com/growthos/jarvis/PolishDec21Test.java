package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** Dec 21 fixes: no snapping to whole rows, screenshots only when they help, live mode ignores small talk. */
public class PolishDec21Test {
    @Test public void aSpotInsideARowIsTappedAsItIs() {
        long max = TapSnap.maxButtonArea(1080, 2400); // 129,600 px²
        List<int[]> rows = Arrays.asList(new int[] {0, 300, 1080, 500}); // a whole list row (216,000 px²)
        assertEquals(-1, TapSnap.nearest(1000, 400, rows, 70, max));
        List<int[]> withIcon = Arrays.asList(new int[] {0, 300, 1080, 500}, new int[] {980, 360, 1060, 440});
        assertEquals(1, TapSnap.nearest(1000, 400, withIcon, 70, max)); // the icon in the row, not the row
        assertEquals(1, TapSnap.nearest(960, 400, withIcon, 70, max));  // just beside the icon
    }

    @Test public void screenshotsGoOnlyWhenTheyHelp() {
        assertFalse(AgentVision.needsShot(0, 20, true, 0, "open settings and turn on wifi"));
        assertTrue(AgentVision.needsShot(2, 20, true, 0, "open settings and turn on wifi")); // icons without words
        assertTrue(AgentVision.needsShot(0, 2, true, 0, "scroll down"));                    // hardly any text
        assertTrue(AgentVision.needsShot(0, 20, false, 0, "open settings"));                // the last step missed
        assertTrue(AgentVision.needsShot(0, 20, true, 1, "open settings"));                 // the screen didn't change
        assertTrue(AgentVision.needsShot(0, 20, true, 0, "like the photo of the dog"));     // about how things look
        assertTrue(AgentVision.needsShot(0, 20, true, 0, "tap the red button"));
    }

    @Test public void liveModeIgnoresShortTalk() {
        assertFalse(LiveMode.asksScreen(true, true, "okay so"));
        assertTrue(LiveMode.asksScreen(true, true, "what is this app"));
    }
}
