package com.growthos.jarvis;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Which sentences may reply through a notification's Reply box (the phone side is checked on the virtual phone). */
public class NotificationReplyTest {
    private static boolean asks(String said) { return NotificationReply.asksReply(said, VoiceCommand.parse(said)); }

    @Test public void replyWithWordsSaid() {
        assertTrue(asks("reply to rahul saying yes"));
        assertTrue(asks("reply to Rahul saying I'm coming"));
    }

    @Test public void notWithoutReplyOrWords() {
        assertFalse(asks("message rahul saying yes")); // a plain message keeps the usual path
        assertFalse(asks("send a message to rahul"));
        assertFalse(asks("read my notifications"));
        assertFalse(NotificationReply.asksReply("reply to rahul", new VoiceCommand(VoiceCommand.Type.SEND_MESSAGE, "rahul", "")));
        assertFalse(NotificationReply.asksReply("reply to rahul saying yes", new VoiceCommand(VoiceCommand.Type.CALL, "rahul")));
    }
}
