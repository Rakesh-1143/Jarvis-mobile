package com.growthos.jarvis;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Bugs the screen agent showed on a real (virtual) phone, in AgentOnPhoneTest, kept fixed here as plain logic. */
public class AgentRealScreenTest {
    /** find "Chat row 60" stopped at "Chat row 6" (close spelling) as if it were on screen; "item 1" took "item 12". */
    @Test public void aNumberInTheWordsMustBeTheSameNumberOnScreen() {
        assertFalse(AgentFind.numbersAgree("chat row 6", "chat row 60"));
        assertFalse(AgentFind.numbersAgree("chat row 60", "chat row 6"));
        assertFalse(AgentFind.numbersAgree("item 12", "item 1"));
        assertTrue(AgentFind.numbersAgree("chat row 60", "chat row 60"));
        assertTrue(AgentFind.numbersAgree("chat row 60 unread 2", "row 60"));
        assertTrue(AgentFind.numbersAgree("8 15 am", "8 15"));
        assertTrue(AgentFind.numbersAgree("battery 85", "battery")); // no number asked: any label
        assertFalse(AgentFind.numbersAgree("battery", "85"));
        assertTrue(AgentFind.numbersAgree("chat row 6", null));
    }
}
