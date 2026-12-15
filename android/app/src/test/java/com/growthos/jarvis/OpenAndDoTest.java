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
}
