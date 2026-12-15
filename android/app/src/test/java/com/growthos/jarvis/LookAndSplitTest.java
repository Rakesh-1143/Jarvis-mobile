package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "describe this picture" looks at the screen; "split screen with youtube" starts split screen. */
public class LookAndSplitTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target; }

    @Test public void look() {
        assertEquals("SCREEN_LOOK|", said("describe this picture"));
        assertEquals("SCREEN_LOOK|", said("what's in this photo"));
    }

    @Test public void split() {
        assertEquals("PHONE_ACTION|split_screen", said("split screen with youtube"));
    }
}
