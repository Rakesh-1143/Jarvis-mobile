package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "open spotify play my playlist" and "open amazon search phone cover": said without "and", still one job in that app. */
public class OpenAndPlayNoAndTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void withoutAnd() {
        assertEquals("SEARCH|spotify|my playlist", said("open spotify play my playlist"));
        assertEquals("SEARCH|youtube|arijit songs", said("open youtube play arijit songs"));
        assertEquals("SEARCH|amazon|phone cover", said("open amazon search phone cover"));
        assertEquals("SEARCH|zomato|biryani", said("open zomato find biryani"));
    }
}
