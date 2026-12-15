package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ScoreSearchTest {
    private static String p(String s) {
        VoiceCommand v = VoiceCommand.parse(s);
        return v.type + "|" + v.message;
    }

    @Test public void scoresAndResultsGoToSearch() {
        assertEquals("SEARCH|cricket score today", p("cricket score"));
        assertEquals("SEARCH|ipl score today", p("ipl score"));
        assertEquals("SEARCH|cricket score today", p("match ka score kya hai"));
        assertEquals("SEARCH|who won the match yesterday", p("who won the match yesterday"));
        assertEquals(VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("score").type);
    }
}
