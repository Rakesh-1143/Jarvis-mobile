package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Test;

public class OpenAndDoTest {
    private static String parse(String x) { VoiceCommand v = VoiceCommand.parse(x); return v.type + "|" + v.target + "|" + v.message; }

    @Test public void openAnAppAndDoOneThingThereIsOneJob() {
        assertEquals("SEARCH|swiggy|biryani", parse("open swiggy and order biryani"));
        assertEquals("SEARCH|amazon|phone cover", parse("open amazon and buy a phone cover"));
        assertEquals("CALCULATE||add 25 and 30", parse("open the calculator and add 25 and 30"));
        assertTrue(MultiTask.parts("open swiggy and order biryani").isEmpty());
        assertTrue(MultiTask.parts("open the calculator and add 25 and 30").isEmpty());
    }

    @Test public void realChainsStillSplit() {
        assertEquals(Arrays.asList("open settings", "tap wifi"), MultiTask.parts("open settings and tap wifi"));
        assertEquals(Arrays.asList("open whatsapp", "message ravi hi"), MultiTask.parts("open whatsapp and message ravi hi"));
    }

    @Test public void everydayLookupsHaveAPlace() {
        assertEquals("SEARCH||gold rate today", parse("gold rate today"));
        assertEquals("SEARCH||live train running status", parse("where is my train"));
        assertEquals("TIMER|300|", parse("meditate for 5 minutes"));
        assertEquals("RECALL|car|", parse("where is my car"));
    }

    @Test public void reelsAndShortsOpenTheFeed() {
        assertEquals("OPEN_APP|instagram reels|", parse("show me reels"));
        assertEquals("OPEN_APP|instagram reels|", parse("instagram kholo aur reels dikhao"));
        assertEquals("OPEN_APP|youtube shorts|", parse("play shorts"));
        assertEquals("OPEN_APP|instagram|", parse("open instagram"));
    }
}
