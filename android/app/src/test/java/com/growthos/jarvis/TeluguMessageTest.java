package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "nannaku message pampu" (the "ku" joined to the word) and "ravi ki whatsapp pampu" (no words yet: Jarvis asks). */
public class TeluguMessageTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void joinedKu() {
        assertEquals("SEND_MESSAGE|nanna|", said("nannaku message pampu"));
        assertEquals("SEND_MESSAGE|nanna|nenu vastunna", said("nannaku message pampu nenu vastunna ani"));
        assertEquals("CALL|akka|", said("akkaku call cheyyi"));
        assertEquals("CALL|amma|", said("ammaki call cheyyi"));
    }

    @Test public void appNameIsNotTheMessage() {
        assertEquals("SEND_MESSAGE|ravi|", said("ravi ki whatsapp pampu"));
        assertEquals("SEND_MESSAGE|ravi|", said("ravi ki whatsapp cheyyi"));
        assertEquals("SEND_MESSAGE|amma|", said("amma ki text pampu"));
        assertEquals("SEND_MESSAGE|ravi|hi", said("ravi ki hi pampu"));
    }
}
