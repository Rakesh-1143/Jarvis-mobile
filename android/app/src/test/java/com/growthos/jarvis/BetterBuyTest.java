package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** "which is cheaper, 500 grams for 60 or 1 kg for 110". */
public class BetterBuyTest {
    private static String answer(String said) {
        VoiceCommand c = VoiceCommand.parse(said);
        assertEquals(said, "moto14:cheaper", c.target);
        return BetterBuy.answer(c.message);
    }

    @Test public void byWeightVolumeAndPiece() {
        String kilo = "Boss, 1 kg for 110 is cheaper: 11 rupees for 100 grams. 500 grams for 60 comes to 12.";
        assertEquals(kilo, answer("which is cheaper 500 grams for 60 or 1 kg for 110"));
        assertEquals(kilo, answer("which is cheaper 60 rupees for 500 grams or 110 for 1 kg"));
        assertEquals(kilo, answer("500 gram 60 rupaye ya 1 kilo 110 rupaye kaun sa sasta hai"));
        assertEquals(kilo, answer("500 grams 60 leda 1 kg 110 edi cheap"));
        assertEquals("Boss, 2 litres for 130 is cheaper: 6.50 rupees for 100 ml. 1 litre for 70 comes to 7.", answer("which is cheaper 1 litre for 70 or 2 litres for 130"));
        assertEquals("Boss, 10 for 70 is cheaper: 7 rupees each. 6 for 45 comes to 7.50.", answer("which is cheaper 6 eggs for 45 or 10 eggs for 70"));
        assertEquals("Boss, they cost the same: 45 rupees each.", answer("which is cheaper 2 for 90 or 3 for 135"));
        assertEquals("Boss, 1 kg for 400 is the cheapest: 40 rupees for 100 grams. 200 grams for 90 comes to 45, and 500 grams for 210 comes to 42.",
                answer("which is better value 200 grams of tea for 90 500 grams for 210 or 1 kg for 400"));
    }

    @Test public void leavesOtherQuestions() {
        for (String s : new String[]{"which is cheaper uber or ola", "which is better iphone 15 or samsung s24", "which is cheaper 1 kg for 90 or 1 litre for 80", "which is cheaper 0 grams for 60 or 1 kg for 110",
                "what is the best deal on iphone 15", "500 grams for 60"}) assertNull(s, BetterBuy.parse(s));
    }
}
