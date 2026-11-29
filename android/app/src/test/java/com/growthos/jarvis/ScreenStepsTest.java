package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.List;
import org.junit.Test;

public class ScreenStepsTest {
    private static String steps(String said) {
        List<ScreenSteps.Step> s = ScreenSteps.parse(said);
        return s == null ? null : s.toString();
    }

    @Test public void multiStep() {
        assertEquals("[OPEN:youtube, SCROLL_DOWN, TAP:first video]", steps("open youtube then scroll down and tap the first video"));
        assertEquals("[OPEN:chrome, TAP:search, TYPE:weather today]", steps("Please open Chrome, tap search, type weather today"));
        assertEquals("[BACK, HOME]", steps("go back and then go home"));
        assertEquals("[OPEN:settings, SCROLL_UP, READ]", steps("open settings app then scroll up then read the screen"));
    }

    @Test public void speechVariantsOfThen() {
        assertEquals("[OPEN:youtube, SCROLL_DOWN]", steps("open youtube then scroll down"));
        assertEquals("[OPEN:youtube, SCROLL_DOWN]", steps("Open YouTube than scroll down"));
        assertEquals("[OPEN:youtube, SCROLL_DOWN]", steps("open youtube den scroll down"));
        assertEquals("[OPEN:youtube, SCROLL_DOWN]", steps("open youtube, and after that scroll down"));
        assertEquals("[OPEN:youtube, SCROLL_DOWN]", steps("open youtube scroll down"));
        assertEquals("[OPEN:you tube, SCROLL_DOWN, TAP:first video]", steps("open you tube scroll down and tap the first video"));
        assertEquals("[SEARCH:better than iphone]", steps("search better than iphone"));
        assertTrue(ScreenSteps.looksMulti("open youtube scroll down"));
    }

    @Test public void keepsAndInsideText() {
        assertEquals("[TYPE:salt and pepper]", steps("type salt and pepper"));
        assertEquals("[OPEN:notes, TYPE:milk and eggs, TAP:save]", steps("open notes then type milk and eggs then tap save"));
    }

    @Test public void unknownPartMeansNoPlan() {
        assertNull(steps("open amazon and add an iphone to my cart"));
        assertTrue(ScreenSteps.looksMulti("open amazon and add an iphone to my cart"));
        assertFalse(ScreenSteps.looksMulti("tap send"));
    }

    @Test public void goalAndStop() {
        assertEquals("add milk to my cart", ScreenSteps.goal("Jarvis, agent add milk to my cart"));
        assertEquals("find the cheapest phone", ScreenSteps.goal("screen agent: find the cheapest phone"));
        assertNull(ScreenSteps.goal("open youtube"));
        assertTrue(ScreenSteps.isStop("stop"));
        assertTrue(ScreenSteps.isStop("Stop it please"));
        assertFalse(ScreenSteps.isStop("stop the video"));
    }

    @Test public void riskyButtons() {
        assertTrue(ScreenSteps.risky("Send"));
        assertTrue(ScreenSteps.risky("Delete chat"));
        assertTrue(ScreenSteps.risky("Place order"));
        assertTrue(ScreenSteps.risky("Buy now"));
        assertFalse(ScreenSteps.risky("Search"));
        assertFalse(ScreenSteps.risky("Shorts"));
        assertFalse(ScreenSteps.risky("Settings"));
    }
}
