package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.Test;

public class QuickTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "]";
    }

    @Test public void understandsQuickThings() {
        assertEquals("CHANCE [coin]", said("flip a coin"));
        assertEquals("CHANCE [coin]", said("heads or tails"));
        assertEquals("CHANCE [dice:1]", said("roll a dice"));
        assertEquals("CHANCE [dice:2]", said("roll two dice"));
        assertEquals("CHANCE [number:1-10]", said("pick a random number between 1 and 10"));
        assertEquals("CHANCE [number:1-100]", said("give me a random number"));
        assertEquals("SPELL [necessary]", said("spell necessary"));
        assertEquals("SPELL [restaurant]", said("how do you spell restaurant"));
        assertEquals("NOTE_FIND [wifi]", said("read my note about wifi"));
        assertEquals("NOTE_FIND [passport]", said("do i have a note about passport"));
        assertEquals("NOTE_FIND [bank]", said("search my notes for bank")); // was a web search before
        // Unchanged
        assertEquals("READ_NOTES []", said("read my notes"));
        assertEquals("SEARCH []", said("search for biryani near me"));
    }

    @Test public void answers() {
        Random r = new Random(42);
        String coin = Quick.play("coin", r);
        assertTrue(coin.equals("It's heads, Boss.") || coin.equals("It's tails, Boss."));
        for (int i = 0; i < 200; i++) {
            String one = Quick.play("dice:1", r);
            int v = Integer.parseInt(one.replaceAll("\\D", ""));
            assertTrue(one, v >= 1 && v <= 6);
            String n = Quick.play("number:1-10", r);
            int x = Integer.parseInt(n.replaceAll("\\D", ""));
            assertTrue(n, x >= 1 && x <= 10);
        }
        assertTrue(Quick.play("dice:2", r).matches("You rolled [1-6] and [1-6]\\. Total \\d+\\."));
        assertTrue(Quick.play("number:-5--1", r).matches("Your number is -[1-5]\\."));
        assertEquals("Necessary is spelled N, E, C, E, S, S, A, R, Y.", Quick.spell("necessary"));
        assertEquals("Ice is spelled I, C, E. Then Cream is spelled C, R, E, A, M.", Quick.spell("ice cream"));
    }

    @Test public void findsNotes() {
        List<String[]> notes = Arrays.asList(new String[]{"1 Dec, 9:00 AM", "Wifi password is on the router"}, new String[]{"30 Nov, 6:00 PM", "Passport renewal on Friday"},
                new String[]{"29 Nov, 8:00 AM", "Call bank about card"});
        assertEquals(1, Quick.findNotes(notes, "wifi").size());
        assertEquals("Passport renewal on Friday", Quick.findNotes(notes, "my passport").get(0)[1]);
        assertEquals(0, Quick.findNotes(notes, "insurance").size());
    }
}
