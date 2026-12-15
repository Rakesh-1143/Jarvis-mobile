package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "thanks" at the end of a message is the message, not a polite ending to drop; replies to "this message". */
public class ThanksInMessageTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void thanksIsTheMessage() {
        assertEquals("REPLY||thanks", said("reply saying thanks"));
        assertEquals("SEND_MESSAGE|ravi|thanks", said("reply to ravi saying thanks"));
        assertEquals("SEND_MESSAGE|ravi|thanks", said("send ravi thanks"));
        assertEquals("SEND_MESSAGE|amma|thank you so much", said("text amma thank you so much"));
        assertEquals("SEND_MESSAGE|ravi|i am coming now", said("send ravi a message saying i am coming now"));
    }

    @Test public void nowInAMessageStays() {
        assertEquals("SEND_MESSAGE|ravi|i'm coming now", said("tell ravi i'm coming now"));
        assertEquals("SEND_MESSAGE|ravi|i will call you now", said("send a message to ravi i will call you now"));
        assertEquals("SEND_MESSAGE|ravi|", said("send message to ravi now"));
        assertEquals("SEND_MESSAGE|ravi|i'm coming", said("tell ravi i'm coming jarvis"));
    }

    @Test public void politeEndingsStillGo() {
        assertEquals("VOLUME|up|", said("louder please"));
        assertEquals("TOGGLE|wifi|on", said("turn on wifi thanks"));
        assertEquals("CALL|ravi|", said("call ravi now"));
    }

    @Test public void replyToThisMessage() {
        assertEquals("REPLY||ok", said("reply to this message saying ok"));
        assertEquals("REPLY||on my way", said("reply to that message with on my way"));
        assertEquals("TEXT_EDIT|copy|", said("copy this text"));
        assertEquals("COPY_TEXT|link|", said("copy the link"));
    }
}
