package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class NewFeaturesTest {
    @Test public void saysWhatIsNew() {
        assertEquals("moto14:newfeatures", VoiceCommand.parse("what's new in jarvis").target);
        assertEquals("moto14:newfeatures", VoiceCommand.parse("what are your new features").target);
        assertEquals("moto14:newfeatures", VoiceCommand.parse("kotha features enti").target);
        assertEquals("moto14:catchup", VoiceCommand.parse("what's new").target);
        assertNull(NewFeatures.parse("what's new with you"));
        // every example in the answer is something Jarvis understands
        for (String ex : new String[]{"take a selfie in 3 seconds", "maggi timer", "when is sunset", "air quality", "weather this weekend",
                "how many days until diwali", "order biryani", "wifi is not working", "help me focus", "silence unknown callers", "turn on power touch",
                "text dad at midnight happy birthday", "holi kab hai", "remind me to drink water every hour", "order groceries",
                "how much data is left", "sabzi mangao", "i drank a glass of water", "move my 5 pm reminder to 6", "where is my swiggy order"}) {
            assertTrue(ex, VoiceCommand.parse(ex).type != VoiceCommand.Type.UNKNOWN);
        }
    }
}
