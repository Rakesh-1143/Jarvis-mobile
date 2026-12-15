package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

/** "order groceries", "order milk", "sabzi mangao": the grocery app on the phone, or a question when there are several. */
public class GroceriesTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void heardAnyWay() {
        assertEquals("INFO|moto14:grocery|groceries", said("order groceries"));
        assertEquals("INFO|moto14:grocery|milk", said("order milk"));
        assertEquals("INFO|moto14:grocery|vegetables", said("order some vegetables"));
        assertEquals("INFO|moto14:grocery|vegetables", said("sabzi mangao"));
        assertEquals("INFO|moto14:grocery|milk", said("doodh mangao"));
        assertEquals("INFO|moto14:grocery|vegetables", said("kuragayalu order cheyyi"));
    }

    @Test public void otherOrdersStay() {
        assertEquals("SEARCH|blinkit|milk", said("order milk on blinkit"));
        assertEquals("INFO|moto14:food|biryani", said("order biryani"));
        assertEquals("LIST_ADD|shopping|milk", said("add milk to my shopping list"));
        assertNull(Groceries.parse("buy milk"));
    }

    @Test public void whichApp() {
        assertEquals("none", Groceries.pick(Collections.<String>emptyList()));
        assertEquals("one:zepto", Groceries.pick(Collections.singletonList("zepto")));
        assertEquals("ask:Blinkit or Zepto", Groceries.pick(Arrays.asList("blinkit", "zepto")));
        assertEquals("ask:Blinkit, Zepto or BigBasket", Groceries.pick(Arrays.asList("blinkit", "zepto", "bigbasket")));
    }
}
