package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "send ravi a thumbs up" sends the emoji, without having to say "emoji". */
public class EmojiWordsTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void emojiByName() {
        assertEquals("SEND_MESSAGE|ravi|👍", said("send ravi a thumbs up"));
        assertEquals("SEND_MESSAGE|amma|❤️", said("send amma a heart"));
        assertEquals("SEND_MESSAGE|ravi kumar|🌹", said("send ravi kumar a rose"));
    }

    @Test public void othersStay() {
        assertEquals("SEND_MESSAGE|ravi|", said("send ravi a message"));
        assertEquals("OPEN_CHAT|ravi|photo", said("send ravi a photo"));
    }
}
