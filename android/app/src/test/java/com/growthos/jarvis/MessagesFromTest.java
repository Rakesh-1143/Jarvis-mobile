package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MessagesFromTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "]";
    }

    @Test public void understandsAskingAboutOnePerson() {
        assertEquals("MESSAGES_FROM [ravi]", said("any messages from ravi"));
        assertEquals("MESSAGES_FROM [amma]", said("read my messages from amma"));
        assertEquals("MESSAGES_FROM [kiran]", said("do i have any new messages from kiran"));
        assertEquals("MESSAGES_FROM [priya]", said("what did priya say"));
        assertEquals("MESSAGES_FROM [nanna]", said("did nanna message me"));
        assertEquals("MESSAGES_FROM [ravi]", said("ravi nundi messages emaina unnaya"));
        assertEquals("MESSAGES_FROM [amma]", said("amma em message pampindi"));
        // From an app: unchanged
        assertEquals("READ_NOTIFICATIONS [whatsapp]", said("read messages from whatsapp"));
        assertEquals(VoiceCommand.Type.READ_NOTIFICATIONS, VoiceCommand.parse("read my notifications").type);
        // Private on the lock screen
        assertTrue(VoiceCommand.isPrivate(VoiceCommand.Type.MESSAGES_FROM));
    }

    @Test public void matchesTheSender() {
        assertTrue(AppMatcher.sentBy("ravi", "Ravi Kumar", "on my way"));
        assertTrue(AppMatcher.sentBy("ravi", "Family Group", "Ravi: on my way"));
        assertTrue(AppMatcher.sentBy("amma", "Amma ❤️ (2 messages)", "call me"));
        assertTrue(AppMatcher.sentBy("mom", "Amma ❤️", "call me")); // family word
        assertFalse(AppMatcher.sentBy("ravi", "Kiran", "ravi said hi"));   // text mentions Ravi but Kiran sent it
        assertFalse(AppMatcher.sentBy("ravi teja", "Ravi Kumar", "hi"));   // a different Ravi
        assertFalse(AppMatcher.sentBy("raavi", "Ravi Kumar", "hi"));       // sound-alikes are not enough to read messages
    }
}
