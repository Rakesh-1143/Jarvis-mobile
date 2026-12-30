package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** "tell me a fun fact", "quote of the day", "ek quote sunao": answered offline from a short built-in list. */
public class FactsAndQuotesTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target; }

    @Test public void facts() {
        for (String s : new String[]{"tell me a fun fact", "give me a random fact", "another fact", "fun fact", "did you know",
                "ek fact sunao", "oka fact cheppu", "tell me an interesting fact"}) {
            assertEquals(s, "INFO|moto14:fact", said(s));
        }
    }

    @Test public void somethingNew() {
        for (String t : new String[]{"tell me something new", "tell me something interesting", "teach me something new today", "kuch naya batao", "surprise me with something fun"}) assertEquals(t, "moto14:fact", FactsAndQuotes.parse(t)[1]);
        for (String t : new String[]{"tell me something about space", "tell me something", "kuch gaana bajao", "something is wrong"}) assertNull(t, FactsAndQuotes.parse(t));
    }

    @Test public void quotes() {
        for (String s : new String[]{"tell me a quote", "give me a motivational quote", "quote of the day", "thought of the day",
                "motivate me", "ek quote sunao", "oka quote cheppu", "read me the thought for today"}) {
            assertEquals(s, "INFO|moto14:quote", said(s));
        }
    }

    @Test public void leavesOthersAlone() {
        assertNull(FactsAndQuotes.parse("send the quote to ravi"));
        assertNull(FactsAndQuotes.parse("what is a fact sheet"));
        assertNull(FactsAndQuotes.parse("i thought so"));
        assertEquals("INFO|moto14:joke", said("tell me a joke"));
    }

    @Test public void takesTurns() {
        String a = FactsAndQuotes.fact(), b = FactsAndQuotes.fact();
        assertNotEquals(a, b);
        String q = FactsAndQuotes.quote(), r = FactsAndQuotes.quote();
        assertNotEquals(q, r);
        assertEquals(12, FactsAndQuotes.facts());
        assertEquals(10, FactsAndQuotes.quotes());
    }
}
