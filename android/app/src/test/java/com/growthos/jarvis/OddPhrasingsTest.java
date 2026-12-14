package com.growthos.jarvis;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Everyday ways of saying a command, understood on the phone (offline, no AI key): slang ("crank up the volume"),
 * feelings ("it's too dark"), and roundabout wordings ("get ravi on the phone"). Each must reach the right command.
 */
public class OddPhrasingsTest {
    private static final String[][] CASES = {
                {"could you please turn on the torch", "TORCH"},
                {"switch the flashlight on", "TORCH"},
                {"torch off please", "TORCH"},
                {"kill the flashlight", "TORCH"},
                {"i can't hear anything turn it up", "VOLUME"},
                {"crank up the volume", "VOLUME"},
                {"turn the volume all the way up", "VOLUME"},
                {"it's too loud", "VOLUME"},
                {"it's too dark", "BRIGHTNESS"},
                {"screen is too bright", "BRIGHTNESS"},
                {"wake me up at 6", "ALARM"},
                {"get me up at 6 am tomorrow", "ALARM"},
                {"set an alarm for six thirty", "ALARM"},
                {"i need to wake up at 5", "ALARM"},
                {"start a 10 minute timer", "TIMER"},
                {"countdown 5 minutes", "TIMER"},
                {"remind me to drink water in 20 minutes", "REMINDER"},
                {"don't let me forget to call amma at 7", "REMINDER"},
                {"ring amma", "CALL"},
                {"can you call mom for me", "CALL"},
                {"dial ravi", "CALL"},
                {"phone nanna", "CALL"},
                {"get ravi on the phone", "CALL"},
                {"text ravi i'm late", "SEND_MESSAGE"},
                {"whatsapp ravi that i'm coming", "SEND_MESSAGE"},
                {"drop a message to ravi saying hi", "SEND_MESSAGE"},
                {"tell ravi i'll be late", "SEND_MESSAGE"},
                {"fire up youtube", "OPEN_APP"},
                {"launch whatsapp", "OPEN_APP"},
                {"take me to instagram", "NAVIGATE"},
                {"pull up the camera", "OPEN_APP"},
                {"bring up settings", "OPEN_APP"},
                {"show me whatsapp", "OPEN_APP"},
                {"what's the battery at", "BATTERY"},
                {"how much battery do i have left", "BATTERY"},
                {"what time is it right now", "TIME"},
                {"got the time", "TIME"},
                {"skip this song", "MEDIA"},
                {"stop the music", "MEDIA"},
                {"pause it", "MEDIA"},
                {"resume the song", "MEDIA"},
                {"go back", "BACK"},
                {"scroll down a bit", "SCROLL"},
                {"turn on wifi", "TOGGLE"},
                {"switch off bluetooth", "TOGGLE"},
                {"put my phone on silent", "RINGER"},
                {"mute my phone", "RINGER"},
                {"take a selfie", "PHOTO"},
                {"look up biryani recipes", "SEARCH"},
                {"google the weather in hyderabad", "SEARCH"},
                {"find me pizza places nearby", "MAP_SEARCH [pizza places]"},
                {"take me to the instagram app", "OPEN_APP [instagram]"},
                {"it's too quiet", "VOLUME [up]"},
                {"that's too loud", "VOLUME [down]"},
                {"turn it up a bit", "VOLUME [up]"},
                {"the screen is too dim", "BRIGHTNESS [up]"},
                {"tell me a joke", "INFO [moto14:joke]"},
                {"tell me the time", "TIME"},
                {"get me a coffee", "UNKNOWN"},
                {"pull up my calendar", "OPEN_APP"},
    };

    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + (c.target.isEmpty() ? "" : " [" + c.target + "]") + (c.message.isEmpty() ? "" : " [" + c.message + "]");
    }

    @Test public void understandsOddPhrasings() {
        StringBuilder wrong = new StringBuilder();
        for (String[] c : CASES) {
            String got = said(c[0]);
            if (!got.startsWith(c[1])) wrong.append("\n  \"").append(c[0]).append("\" -> ").append(got).append(" (want ").append(c[1]).append(")");
        }
        assertTrue("misunderstood:" + wrong, wrong.length() == 0);
    }

    @Test public void keepsDetailsRight() {
        assertTrue(said("tell ravi i'll be late"), said("tell ravi i'll be late").equals("SEND_MESSAGE [ravi] [i'll be late]"));
        assertTrue(said("get ravi on the phone"), said("get ravi on the phone").equals("CALL [ravi]"));
        assertTrue(said("don't let me forget to call amma at 7"), said("don't let me forget to call amma at 7").startsWith("REMINDER [07:00] [call amma]"));
        assertTrue(said("kill the flashlight"), said("kill the flashlight").startsWith("TORCH"));
        assertTrue(said("turn the volume all the way up"), said("turn the volume all the way up").equals("VOLUME [max]"));
    }
}
