package com.growthos.jarvis;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** "search for wifi" in Settings: its search icon opens another app's search screen, and Jarvis types there. */
public class SearchHopTest {
    private static final String SETTINGS = "com.android.settings", SETTINGS_SEARCH = "com.android.settings.intelligence";

    @Test public void searchingStartsAndStaysInTheSameApp() {
        assertTrue(SearchHop.keepGoing(null, SETTINGS, false, false));
        assertTrue(SearchHop.keepGoing(SETTINGS, SETTINGS, true, false));
    }

    @Test public void settingsSearchOpensInItsOwnAppAfterTheTap() {
        assertTrue(SearchHop.keepGoing(SETTINGS, SETTINGS_SEARCH, true, false)); // the phone test failed here: "I couldn't find the search"
    }

    @Test public void withoutATapAChangedAppMeansStop() {
        assertFalse(SearchHop.keepGoing("com.whatsapp", "com.google.android.apps.nexuslauncher", false, false)); // went back out of the app
    }

    /** The phone test failed here once: Contacts opened slowly, and "john" was typed into the home screen's web search. */
    @Test public void aSlowAppIsNotSearchedBeforeItIsThere() {
        String home = "com.google.android.apps.nexuslauncher", contacts = "com.google.android.contacts";
        assertTrue(SearchHop.opened(contacts, home, contacts));
        assertFalse("still the home screen", SearchHop.opened(contacts, home, home));
        assertFalse("still the chat", SearchHop.opened(contacts, "com.whatsapp", "com.whatsapp"));
        assertFalse("nothing Jarvis may use is on screen", SearchHop.opened(contacts, null, null));
        assertTrue("opens under another name", SearchHop.opened(contacts, home, "com.android.contacts"));
        assertTrue("came from a bank app", SearchHop.opened(contacts, null, contacts));
    }

    @Test public void neverAsksAnAiChatAppThatOpenedByTheTap() {
        assertFalse(SearchHop.keepGoing(SETTINGS, "com.openai.chatgpt", true, true)); // asking there presses Send
        assertFalse(SearchHop.keepGoing(SETTINGS, null, true, false));
    }
}
