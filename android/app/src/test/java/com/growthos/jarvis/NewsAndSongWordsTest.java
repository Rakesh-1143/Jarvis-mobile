package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "headlines in telugu", "tell me tech news", "what's trending", "what's this song". */
public class NewsAndSongWordsTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target; }

    @Test public void news() {
        assertEquals("NEWS|telugu", said("headlines in telugu"));
        assertEquals("NEWS|hindi", said("hindi headlines"));
        assertEquals("NEWS|tech", said("tell me tech news"));
        assertEquals("NEWS|sports", said("give me the latest sports news"));
        assertEquals("NEWS|trending", said("what's trending"));
        assertEquals("NEWS|", said("today's headlines"));
        assertEquals("NEWS|", said("latest headlines"));
    }

    @Test public void song() {
        assertEquals("INFO|now_playing", said("what's this song"));
        assertEquals("INFO|now_playing", said("which song is playing"));
    }
}
