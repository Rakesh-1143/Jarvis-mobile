package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** "Remind me about this in an hour" names what was on the screen. */
public class ScreenReminderTest {
    @Test public void onlyVagueRemindersUseTheScreen() {
        for (String x : new String[]{"this", "that", "it", "check this", "look at this page", "reply to this message", "watch this video"})
            assertTrue(x, ScreenReminder.vague(x));
        for (String x : new String[]{"call ravi", "check the oven", "take medicine", "this evening"}) assertFalse(x, ScreenReminder.vague(x));
        assertEquals("this", VoiceCommand.parse("remind me about this in an hour").message);
    }

    @Test public void namesTheAppAndTheFirstLine() {
        assertEquals("look at the Amazon screen: boAt Rockerz 450 Bluetooth Headphones",
                ScreenReminder.named("Amazon", "12. boAt Rockerz 450 Bluetooth Headphones. 1,299. Add to cart."));
        assertEquals("look at the YouTube screen", ScreenReminder.named("YouTube", ""));
        String longOne = ScreenReminder.named("Chrome", "How to make the perfect masala chai at home with ginger cardamom and fresh mint leaves every morning. More");
        assertTrue(longOne, longOne.length() <= "look at the Chrome screen: ".length() + 60);
        assertNull(ScreenReminder.named("", "anything"));
    }
}
