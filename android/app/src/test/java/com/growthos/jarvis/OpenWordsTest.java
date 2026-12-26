package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** "open youtube.com" opens the site, "start a new message" the compose screen (OpenWords), never "app not found". */
public class OpenWordsTest {
    @Test public void webAddresses() {
        assertEquals("https://youtube.com", OpenWords.url("youtube.com"));
        assertEquals("https://youtube.com", OpenWords.url("youtube dot com"));
        assertEquals("https://www.google.co.in/maps", OpenWords.url("www.google.co.in/maps"));
        assertEquals("https://en.wikipedia.org", OpenWords.url("https://en.wikipedia.org"));
        assertEquals("https://amazon.in", OpenWords.url("Amazon.in"));
    }

    @Test public void appNamesAreNoAddress() {
        assertNull(OpenWords.url("youtube"));
        assertNull(OpenWords.url("chrome"));
        assertNull(OpenWords.url("google maps"));
        assertNull(OpenWords.url("1.5"));
        assertNull(OpenWords.url(null));
    }

    @Test public void newMessage() {
        assertTrue(OpenWords.newMessage("a new message"));
        assertTrue(OpenWords.newMessage("new text message"));
        assertTrue(OpenWords.newMessage("a new chat"));
        assertFalse(OpenWords.newMessage("messages"));
        assertFalse(OpenWords.newMessage("new york times"));
        assertFalse(OpenWords.newMessage(null));
    }

    /** "Open facebook.com in Chrome" searched the web for "open facebook.com". */
    @Test public void visiting() {
        for (String t : new String[] {"go to facebook.com", "open facebook.com in chrome", "visit facebook.com", "open facebook dot com", "open the website facebook.com", "Hey Jarvis, please go to facebook.com"}) {
            VoiceCommand c = VoiceCommand.parse(t);
            assertEquals(t, VoiceCommand.Type.OPEN_APP, c.type);
            assertEquals(t, "https://facebook.com", OpenWords.url(c.target));
        }
        assertNull(OpenWords.command("open chrome"));
        assertNull(OpenWords.command("search facebook.com"));
        assertNull(OpenWords.command(null));
    }

    @Test public void theCommandsReachIt() {
        VoiceCommand c = VoiceCommand.parse("open youtube.com");
        assertEquals(VoiceCommand.Type.OPEN_APP, c.type);
        assertEquals("https://youtube.com", OpenWords.url(c.target));
        c = VoiceCommand.parse("start a new message");
        assertEquals(VoiceCommand.Type.OPEN_APP, c.type);
        assertTrue(OpenWords.newMessage(c.target));
    }

    @Test public void aPartOfAnAppIsOneThing() {
        String[][] said = {{"open whatsapp and go to calls", "whatsapp calls"}, {"Open WhatsApp then open the status tab", "whatsapp status"}, {"open instagram and go to reels", "instagram reels"},
                {"open insta and show my messages", "instagram messages"}, {"open youtube and go to shorts", "youtube shorts"}, {"open youtube, go to subscriptions", "youtube subscriptions"}};
        for (String[] s : said) {
            assertEquals(s[0], s[1], OpenWords.part(s[0]));
            assertEquals(s[0], VoiceCommand.Type.OPEN_APP, VoiceCommand.parse(s[0]).type);
            assertEquals(s[0], s[1], VoiceCommand.parse(s[0]).target);
            assertTrue(s[0] + " is one job", MultiTask.parts(s[0]).size() < 2);
        }
        for (String t : new String[] {"open whatsapp and check my messages", "open instagram and go to my profile", "open whatsapp and message ravi", "open chrome and go to google.com", "open settings and turn on dark mode", "open youtube"})
            assertNull(t, OpenWords.part(t));
    }
}
