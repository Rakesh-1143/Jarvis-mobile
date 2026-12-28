package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class FoodOrderTest {
    @Test public void hearsFoodAsksWithNoAppNamed() {
        assertArrayEquals(new String[]{"INFO", "moto14:food", "food"}, FoodOrder.parse("order food"));
        assertEquals("biryani", FoodOrder.parse("order biryani")[2]);
        assertEquals("pizza", FoodOrder.parse("order pizza for dinner")[2]);
        assertEquals("food", FoodOrder.parse("i am hungry order something")[2]);
        assertEquals("food", FoodOrder.parse("khana order karo")[2]);
        assertEquals("biryani", FoodOrder.parse("biryani mangao")[2]);
    }

    @Test public void leavesOtherOrdersAlone() {
        assertNull(FoodOrder.parse("order status"));
        assertNull(FoodOrder.parse("track my order"));
        assertNull(FoodOrder.parse("order total"));
        assertNull(FoodOrder.parse("order milk"));
        assertNull(FoodOrder.parse("order food on swiggy"));
        assertNull(FoodOrder.parse("i am hungry"));
        assertNull("a question, not a dish", FoodOrder.parse("order of planets"));
        assertEquals(VoiceCommand.Type.SEARCH, VoiceCommand.parse("order biryani on zomato").type);
        assertEquals(VoiceCommand.Type.RIDE, VoiceCommand.parse("book a cab home").type);
    }

    @Test public void picksTheAppOnThePhone() {
        assertEquals("both", FoodOrder.pick(true, true));
        assertEquals("swiggy", FoodOrder.pick(true, false));
        assertEquals("zomato", FoodOrder.pick(false, true));
        assertEquals("none", FoodOrder.pick(false, false));
    }
}
