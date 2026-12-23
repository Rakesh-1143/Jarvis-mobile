package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class IndianUnitsTest {
    private static String say(String t) { return Convert.answer(Convert.parse(t)); }

    @Test public void kitchenAndGold() {
        assertEquals("1 paav is 250 grams.", say("ek paav kitna gram hota hai"));
        assertEquals("5 tolas is 58.32 grams.", say("5 tola in grams"));
        assertEquals("2 tablespoons is 30 millilitres.", say("2 tablespoons in ml"));
        assertEquals("3 quintals is 300 kilograms.", say("3 quintals in kg"));
    }

    @Test public void land() {
        assertEquals("1 acre is 100 cents.", say("how many cents in an acre"));
        assertEquals("1 acre is 100 cents.", say("oka acre ki enni cents"));
        assertEquals("1 acre is 40 guntas.", say("1 acre how many guntas"));
        assertEquals("200 square yards is 1,800 square feet.", say("200 gajalu in square feet"));
        assertEquals("2 hectares is 4.94 acres.", say("2 hectares in acres"));
    }

    @Test public void moneyAndMixedKindsAreNotConverted() {
        assertNull(Convert.parse("50 cents in rupees"));
        assertNull(Convert.parse("2 cents in grams"));
        assertNull(Convert.parse("1 bigha in acres")); // its size changes from state to state
    }
}
