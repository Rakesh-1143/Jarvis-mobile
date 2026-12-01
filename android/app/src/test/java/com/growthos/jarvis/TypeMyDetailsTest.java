package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class TypeMyDetailsTest {
    private static final List<String> FACTS = Arrays.asList(
            "My email is ravi.kumar@example.com",
            "My phone number is +91 98765 43210",
            "My address is 12 MG Road, Hyderabad 500001.",
            "My office is in Hitec City",
            "My keys are in the drawer");

    @Test public void typesWhatYouToldMe() {
        assertEquals("ravi.kumar@example.com", Memory.valueOf(FACTS, "my email"));
        assertEquals("ravi.kumar@example.com", Memory.valueOf(FACTS, "my email address"));
        assertEquals("+91 98765 43210", Memory.valueOf(FACTS, "my phone number"));
        assertEquals("12 MG Road, Hyderabad 500001", Memory.valueOf(FACTS, "my address"));
        assertEquals("Hitec City", Memory.valueOf(FACTS, "my office"));
        assertNull(Memory.valueOf(FACTS, "my website")); // never told
        assertNull(Memory.valueOf(FACTS, "my name is ravi")); // a sentence to type, not a detail
    }

    @Test public void onlyKnownDetailsAreReplaced() {
        assertTrue(Memory.isDetail("my email"));
        assertTrue(Memory.isDetail("My Address"));
        assertFalse(Memory.isDetail("my name is ravi"));
        assertFalse(Memory.isDetail("my keys"));
        assertFalse(Memory.isDetail("hello"));
        assertEquals("TYPE [] [my email]", said("type my email"));
        assertEquals("TYPE_IN [email] [my email]", said("type my email in the email field"));
    }

    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "]" + (c.message.isEmpty() ? "" : " [" + c.message + "]");
    }
}
