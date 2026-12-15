package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "send a good morning message to the family group" sends "good morning", not the words "a good morning message". */
public class GreetingMessageTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void greetingIsTheMessage() {
        assertEquals("SEND_MESSAGE|the family group|good morning", said("send a good morning message to the family group"));
        assertEquals("SEND_MESSAGE|ravi|happy birthday", said("wish ravi happy birthday on whatsapp"));
        assertEquals("SEND_MESSAGE|ravi|happy birthday", said("send a happy birthday message to ravi"));
        assertEquals("SEND_MESSAGE|ravi|good morning", said("send ravi a good morning message"));
        assertEquals("SEND_MESSAGE|amma|happy diwali", said("wish amma a happy diwali"));
        assertEquals("SEND_MESSAGE|ravi kumar|happy birthday", said("wish ravi kumar happy birthday"));
        assertEquals("SEND_MESSAGE|priya|congratulations", said("send congratulations message to priya on whatsapp"));
    }

    @Test public void plainSendStays() {
        assertEquals("SEND_MESSAGE|ravi|", said("send ravi a message"));
        assertEquals("SEND_MESSAGE|ravi|good night", said("send good night to ravi"));
    }
}
