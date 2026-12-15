package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "are you there" gets a quick yes; "what are your features" lists the commands. */
public class HereAndHelpTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target; }

    @Test public void areYouThere() {
        for (String t : new String[]{"are you there", "are you listening", "can you hear me", "can you hear me now", "jarvis are you there",
                "sun rahe ho kya", "vintunnava", "are you awake"}) {
            assertEquals(t, "INFO|daily12:here", said(t));
        }
    }

    @Test public void notEveryHearIsAQuestion() {
        assertEquals("END_SESSION|", said("stop listening"));
        assertEquals(false, said("hear me out").equals("INFO|daily12:here"));
    }

    @Test public void featuresSaidAnyWay() {
        for (String t : new String[]{"what are your features", "what features do you have", "how do i use you", "show me what you can do"}) {
            assertEquals(t, "HELP|", said(t));
        }
        assertEquals("INFO|daily12:examples", said("what all can you do"));
    }
}
