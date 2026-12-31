package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** "Stop navigation", in the three languages, and the button that does it. */
public class StopWayTest {
    @Test public void asksToStop() {
        for (String t : new String[]{"stop navigation", "exit navigation", "end the navigation", "stop the directions", "cancel navigation", "stop navigating", "navigation band karo", "navigation rok do", "navigation aapeyi", "navigation aapu", "navigation off chey"})
            assertEquals(t, StopWay.ID, VoiceCommand.parse(t).target);
        for (String t : new String[]{"stop the music", "close maps", "start navigation to charminar", "navigate to charminar", "stop", "stop the timer"}) assertFalse(t, StopWay.ID.equals(VoiceCommand.parse(t).target));
    }

    @Test public void theButton() {
        for (String b : new String[]{"Exit navigation", "EXIT", "Stop", "End navigation", "Exit"}) assertTrue(b, StopWay.exits(b));
        for (String b : new String[]{"Mute", "Reply", "Pause", ""}) assertFalse(b, StopWay.exits(b));
        assertFalse(StopWay.exits(null));
    }
}
