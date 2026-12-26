package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

/** Whose chat is meant, and what must not be taken for a chat. */
public class ChatWordsTest {
    private static String chat(String said) {
        VoiceCommand c = VoiceCommand.parse(said);
        return c.type == VoiceCommand.Type.OPEN_CHAT ? c.target : c.type + " " + c.target + (c.message.isEmpty() ? "" : " " + c.message);
    }

    @Test public void aChatWithWhatsAppNamed() {
        for (String s : new String[] {"open sandeep chat in whatsapp", "open Sandeep's chat on WhatsApp please", "open sandeep in whatsapp", "whatsapp lo sandeep chat open chey", "whatsapp me sandeep ka chat kholo", "open chat with sandeep on whatsapp", "in whatsapp open sandeep chat", "whatsapp lo sandeep open chey"}) assertEquals(s, "sandeep", chat(s));
        for (String s : new String[] {"open the family group in whatsapp", "whatsapp mein family group kholo", "whatsapp lo family group open cheyyi", "family group whatsapp lo open chey"}) assertEquals(s, "family group", chat(s));
        assertEquals("ravi kumar", chat("open ravi kumar's chat on whatsapp"));
    }

    /** "Open WhatsApp and open Ravi's chat" asked what to say to Ravi. The parser still reads a message without words; now the chat opens. */
    @Test public void whatsAppFirstThenTheChat() {
        for (String s : new String[] {"open whatsapp and open sandeep chat", "open whatsapp and go to sandeep's chat", "Open WhatsApp then show me Sandeep's chat", "open whatsapp and open sandeep", "open whatsapp and find the name sandeep", "go to whatsapp and open chat with sandeep"}) {
            assertEquals(s, "SEND_MESSAGE sandeep", chat(s));
            assertTrue(s, ChatWords.onlyOpens("hey jarvis please " + s));
        }
        assertEquals("SEND_MESSAGE family group", chat("open whatsapp and open the family group"));
        for (String s : new String[] {"open whatsapp and send a message to sandeep", "open whatsapp and find sandeep and tell him hi", "message sandeep", "send a whatsapp message to sandeep", "open whatsapp", "", null}) assertFalse(s, ChatWords.onlyOpens(s));
    }

    /** "Open WhatsApp and search Ravi" asked what to write to Ravi. */
    @Test public void searchingInWhatsApp() {
        assertEquals("SEARCH whatsapp sandeep", chat("open whatsapp and search sandeep"));
        assertEquals("SEARCH whatsapp hotel", chat("find hotel in whatsapp"));
        assertEquals("SEARCH whatsapp hotel", chat("find the word hotel in whatsapp chat"));
    }

    @Test public void everythingElseKeepsItsRule() {
        for (String[] s : new String[][] {{"open whatsapp", "OPEN_APP whatsapp"}, {"whatsapp open karo", "OPEN_APP whatsapp"}, {"whatsapp kholo", "OPEN_APP whatsapp"}, {"open the whatsapp app", "OPEN_APP the whatsapp"}, {"open whatsapp settings", "OPEN_APP whatsapp settings"},
                {"open whatsapp status", "OPEN_APP whatsapp status"}, {"open whatsapp and send hi to ravi", "SEND_MESSAGE ravi hi"}, {"message ravi on whatsapp", "SEND_MESSAGE ravi"}, {"call ravi on whatsapp", "WHATSAPP_CALL ravi voice"}, {"close whatsapp", "CLOSE_APP whatsapp"}})
            assertEquals(s[0], s[1], chat(s[0]));
        for (String s : new String[] {"open the link in whatsapp", "open the photo in whatsapp", "open the pdf from ravi in whatsapp", "open ravi's status in whatsapp", "open whatsapp and message ravi hi", "open whatsapp and call ravi", "open calls in whatsapp", "open archived chats in whatsapp",
                "open a new group in whatsapp", "what is whatsapp", "open instagram in whatsapp", "whatsapp terichi pettu", "whatsapp pani cheyyatledu", "whatsapp notifications mute karo", "whatsapp lo sandeep chat open cheyyaku", "whatsapp band karo"}) assertNotEquals(s, VoiceCommand.Type.OPEN_CHAT, VoiceCommand.parse(s).type);
        assertNull(ChatWords.command(null));
        assertNull(ChatWords.command("open sandeep chat")); // WhatsApp isn't named: the usual rules
    }

    /** No app has the name that was said: is it somebody's chat? */
    @Test public void aNameThatIsNoApp() {
        assertEquals("family group", ChatWords.named("the family group chat"));
        assertEquals("cricket friends group", ChatWords.named("cricket friends group"));
        assertEquals("sandeep", ChatWords.named("me sandeep's chat"));
        assertEquals("sandeep", ChatWords.named("Sandeep ka chat"));
        assertEquals("office team group", ChatWords.named("my office team group"));
        for (String s : new String[] {"new chat", "the chat", "my chats", "group chat", "live chat", "google chat", "facebook group", "the last chat", "unread messages", "whatsapp group", "chat gpt", "calculator", "", "the group of people who live near the station group"}) assertNull(s, ChatWords.named(s));
        assertNull(ChatWords.named(null));
    }

    /** The online AI and older rules give the name in any form; "new" is nobody's name, so Jarvis asks instead of looking for it. */
    @Test public void theNameToLookFor() {
        assertEquals("sandeep", ChatWords.who("whatsapp lo sandeep"));
        assertEquals("sandeep", ChatWords.who("Sandeep"));
        assertEquals("sandeep", ChatWords.who("Sandeep's chat"));
        assertEquals("family group", ChatWords.who("the family group"));
        for (String s : new String[] {"new", "the last", "status", "", null}) assertNull(s, ChatWords.who(s));
    }

    // ---------- the app's name between the person and the words ----------

    private static void writes(String said, String who, String words) {
        VoiceCommand c = VoiceCommand.parse(said);
        assertEquals(said, VoiceCommand.Type.SEND_MESSAGE, c.type);
        assertEquals(said, who, c.target);
        assertEquals(said, words, c.message);
    }

    @Test public void onWhatsappIsNoPartOfTheWords() {
        writes("message ravi on whatsapp are you coming", "ravi", "are you coming");
        writes("send a message to ravi on whatsapp are you coming", "ravi", "are you coming");
        writes("send ravi a message on whatsapp are you coming", "ravi", "are you coming");
        writes("tell ravi kumar on WhatsApp I am late", "ravi kumar", "i am late");
        writes("message ravi on whatsapp and tell him i am late", "ravi", "i am late");
        writes("tell amma on whatsapp to call me", "amma", "please call me");
        writes("message the family group on whatsapp hello everyone", "family group", "hello everyone");
        writes("message my wife on whatsapp i am on the way", "my wife", "i am on the way");
        writes("message him on whatsapp i am late", "him", "i am late");
    }

    @Test public void notEverythingAfterWhatsappIsAMessage() {
        for (String t : new String[] {"tell me on whatsapp when ravi comes", "message ravi on whatsapp", "message ravi on whatsapp and call him", "message ravi on whatsapp tomorrow at 9", "open whatsapp and message ravi"})
            assertNull(t, ChatWords.command(t));
    }

    @Test public void theContactsSplitDropsTheAppToo() {
        for (String[] s : Everyday.messageSplits("text amma on whatsapp call me")) if (s[0].equals("amma")) assertEquals("call me", s[1]);
        assertTrue("another chat app is not WhatsApp", Everyday.messageSplits("message ravi on telegram are you coming").isEmpty());
        assertFalse(Everyday.messageSplits("message ravi on monday we meet").isEmpty());
    }
}
