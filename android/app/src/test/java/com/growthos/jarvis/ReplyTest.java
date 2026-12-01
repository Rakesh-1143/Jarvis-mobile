package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ReplyTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "] [" + c.message + "]";
    }

    @Test public void understandsReplies() {
        assertEquals("REPLY [] [i'm coming]", said("reply saying I'm coming"));
        assertEquals("REPLY [] [ok see you at 6]", said("reply ok see you at 6"));
        assertEquals("REPLY [] [i'll call you later]", said("reply to him saying I'll call you later"));
        assertEquals("REPLY [] [i'll be late]", said("tell him I'll be late"));
        assertEquals("REPLY [] [on my way]", said("text her that on my way"));
        assertEquals("REPLY [] []", said("reply"));
        assertEquals("REPLY [] [vastunna]", said("vastunna ani reply ivvu"));
        // A named person is a normal message
        assertEquals("SEND_MESSAGE [ravi] [ok]", said("reply to ravi saying ok"));
        assertEquals("SEND_MESSAGE [amma] [i reached]", said("send message to amma saying i reached"));
        assertEquals("SEND_MESSAGE [ravi] [hi]", said("tell ravi that hi"));
    }
}
