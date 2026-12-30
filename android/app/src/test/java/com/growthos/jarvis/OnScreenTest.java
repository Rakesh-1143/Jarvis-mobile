package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

/** Which words can be the name of a button on the screen, and which are a message for the open chat. */
public class OnScreenTest {
    private static String names(String heard) { return String.join("|", OnScreen.names(heard)); }

    @Test public void theButtonsName() {
        assertEquals("calls tab|calls", names("go to the calls tab"));
        assertEquals("calls tab|calls", names("Hey Jarvis, can you open the calls tab please?"));
        assertEquals("communities", names("switch to communities"));
        assertEquals("profile", names("open my profile"));
        assertEquals("new chat", names("new chat"));
        assertEquals("new tab", names("open a new tab"));
        assertEquals("archived", names("archived"));
        assertEquals("status|updates", names("open status")); // WhatsApp's status updates are in its "Updates" tab now
        assertEquals("", names("tell me what my mother wrote this morning"));
        assertEquals("", names("1234"));
        assertEquals("", names(""));
        assertEquals("", names(null));
    }

    @Test public void askedForOrOnlyNamed() {
        assertTrue(OnScreen.asked("go to communities"));
        assertTrue(OnScreen.asked("the calls tab"));
        assertFalse(OnScreen.asked("communities"));
        assertTrue(OnScreen.thing("the calls tab"));
        assertFalse(OnScreen.thing("calls"));
        assertFalse(OnScreen.thing(null));
    }

    @Test public void onlyExactlyThatButton() {
        assertTrue(OnScreen.same("Calls", "calls"));
        assertTrue(OnScreen.same("Calls, 2 new notifications", "calls"));
        assertTrue(OnScreen.same("Home, tab, 1 of 5", "home"));
        assertTrue(OnScreen.same("Message", "messages"));
        assertTrue(OnScreen.same("New chat", "new chat"));
        assertFalse(OnScreen.same("Calls with Ravi", "calls"));
        assertFalse(OnScreen.same("New chat", "chat"));
        assertFalse(OnScreen.same("Delete chat", "chat"));
        assertFalse(OnScreen.same("", "chat"));
    }

    @Test public void theWordsToSend() {
        assertEquals("hi", OnScreen.message("send hi"));
        assertEquals("ok i am coming", OnScreen.message("Reply with ok I am coming"));
        assertEquals("hello how are you", OnScreen.message("please send hello how are you"));
        for (String s : new String[] {"send it", "send a photo", "send this", "send my location", "send him a photo", "send 500 rupees", "send money", "send hi to ravi", "send photos", "send", "hello", null})
            assertNull(s, OnScreen.message(s));
    }

    /** Without Jarvis control there is no screen to look at. */
    @Test public void nothingWithoutTheScreen() {
        assertNull(OnScreen.tap("new chat", false));
        assertNull(OnScreen.send("send hi"));
        assertFalse(ActiveSession.forTheAi("communities"));
    }
}
