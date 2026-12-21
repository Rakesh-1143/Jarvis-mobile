package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

/** Wordings the parser got wrong, found by running everyday English and Hinglish commands through it. */
public class UnderstandTest {
    private static String p(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + (c.message == null ? "" : c.message); }

    @Test public void openThenAnotherStepStaysTwoSteps() { // handled by stepTexts, untouched
        assertEquals(java.util.Arrays.asList("open gmail", "turn on do not disturb"), VoiceCommand.stepTexts("open gmail and turn on do not disturb"));
    }

    @Test public void theAppNameIsNotPartOfTheMessage() {
        assertEquals("SEND_MESSAGE|ravi|hello", p("ravi ko whatsapp pe hello bolo"));
        assertEquals("SEND_MESSAGE|ravi|hi", p("ravi ko hi bhejo"));
    }

    @Test public void eachVolumeByName() {
        assertEquals("STREAM_VOLUME|ring:100|", p("set ring volume to max"));
        assertEquals("STREAM_VOLUME|ring:100|", p("ringtone full karo"));
        assertEquals("VOLUME|max|", p("media volume full"));
        assertEquals("VOLUME_SET|40|", p("music volume 40 percent"));
        assertEquals("STREAM_VOLUME|alarm:0|", p("alarm volume zero"));
    }

}
