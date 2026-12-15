package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

/** Commonly misheard command words are fixed, and a pause after "call" or "to" doesn't end the command. */
public class HeardTest {
    private static VoiceCommand.Type type(String said) { return VoiceCommand.parse(said).type; }

    /** Each was not understood as heard, and is understood once fixed. */
    @Test public void misheardCommandsBecomeCommands() {
        String[] heard = {
                "turn on the touch", "switch on blue tooth", "turn off why fi", "turn on hot spot",
                "remain me to drink water in 10 minutes", "set a time for 5 minutes", "col amma",
        };
        for (String h : heard) {
            // main already understands some of these as heard ("turn on the touch"); either way the fixed words must work
            assertNotEquals(h + " -> " + Heard.fix(h), VoiceCommand.Type.UNKNOWN, type(Heard.fix(h)));
        }
    }

    @Test public void fixesAreTheRightWords() {
        assertEquals("turn on the torch", Heard.fix("turn on the touch"));
        assertEquals("call amma", Heard.fix("col amma"));
        assertEquals("send a message to ravi", Heard.fix("send a massage to ravi"));
        assertEquals("open whatsapp", Heard.fix("open what's up"));
        assertEquals("remind me to call mom", Heard.fix("remain me to call mom"));
    }

    @Test public void ordinaryWordsAreLeftAlone() {
        assertEquals("touch the screen", Heard.fix("touch the screen"));
        assertEquals("what's the time", Heard.fix("What's the time"));
        assertEquals("play coldplay", Heard.fix("play coldplay"));
        assertEquals("i remain calm", Heard.fix("I remain calm"));
        assertEquals("open calculator", Heard.fix("open calculator"));
    }
}
