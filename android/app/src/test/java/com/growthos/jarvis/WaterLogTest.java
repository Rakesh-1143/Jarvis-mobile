package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** "I drank a glass of water", "paani pi liya", "how much water did I drink today". */
public class WaterLogTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void logs() {
        assertEquals("INFO|moto14:water|add:1", said("i drank a glass of water"));
        assertEquals("INFO|moto14:water|add:1", said("log my water"));
        assertEquals("INFO|moto14:water|add:2", said("log two glasses of water"));
        assertEquals("INFO|moto14:water|add:1", said("paani pi liya"));
        assertEquals("INFO|moto14:water|add:2", said("do glass paani pi liya"));
        assertEquals("INFO|moto14:water|add:1", said("neellu taagaanu"));
    }

    @Test public void asks() {
        assertEquals("INFO|moto14:water|ask", said("how much water did i drink today"));
        assertEquals("INFO|moto14:water|ask", said("aaj kitna paani piya"));
        assertEquals("INFO|handy:every:1 hour|drink water", said("remind me to drink water every hour"));
        assertNull(WaterLog.parse("water the plants"));
    }

    @Test public void words() {
        assertEquals("Noted, Boss. That's 3 glasses of water today.", WaterLog.words(3, 1));
        assertEquals("You've had 1 glass of water today, Boss.", WaterLog.words(1, 0));
        assertEquals("Boss, you haven't told me about any water today. Say: I drank a glass of water.", WaterLog.words(0, 0));
    }
}
