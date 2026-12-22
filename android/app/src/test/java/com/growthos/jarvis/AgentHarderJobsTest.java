package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The fixes the harder phone jobs (AgentOnPhoneTest h_ to o_) brought: an unasked Save, and find turning round. */
public class AgentHarderJobsTest {
    @Test public void saveAsksUnlessTheJobSaysSave() {
        assertTrue(SaveGuard.asks("open contacts and start adding a contact named Test Person", "Save"));
        assertTrue(SaveGuard.asks("add a contact named Ravi", "SAVE"));
        assertTrue(SaveGuard.asks("fill in the note", "Save changes"));
        assertFalse(SaveGuard.asks("add a contact named Ravi and save it", "Save"));
        assertFalse(SaveGuard.asks("contact save karo", "Save"));
        assertFalse(SaveGuard.asks("start adding a contact", "Saved items")); // a list, not a save button
        assertFalse(SaveGuard.asks("start adding a contact", "Cancel"));
        assertFalse(SaveGuard.asks("start adding a contact", "Save the date: Friday party at 8 pm"));
        assertFalse(SaveGuard.asks("start adding a contact", null));
        assertTrue(SaveGuard.asks(null, "Save"));
    }

    @Test public void findTurnsRoundOnceAtTheEnd() {
        assertTrue(AgentFind.turnRound(AgentFind.END, false, 1)); // already at the bottom: look up instead
        assertTrue(AgentFind.turnRound(AgentFind.END, false, 3));
        assertFalse(AgentFind.turnRound(AgentFind.END, true, 1)); // only once
        assertFalse(AgentFind.turnRound(AgentFind.END, false, 5)); // a long trip down isn't undone for a miss
        assertFalse(AgentFind.turnRound(AgentFind.GIVE_UP, false, 1));
        assertEquals("up", AgentFind.other("down"));
        assertEquals("down", AgentFind.other("up"));
        assertTrue(AgentFind.stuck("down", false, true)); // at the bottom: only up is possible
        assertTrue(AgentFind.stuck("up", true, false)); // at the top
        assertFalse(AgentFind.stuck("down", true, true));
        assertFalse(AgentFind.stuck("down", false, false)); // not a list Android can scroll: the swipe decides
        assertTrue(AgentFind.BACK_SCROLLS > AgentFind.MAX_SCROLLS);
        // the way back may pass over what was already seen
        assertEquals(AgentFind.SCROLL, AgentFind.decide(false, AgentFind.MAX_SCROLLS, 4, 5, AgentFind.MAX_SCROLLS + 2));
        assertEquals(AgentFind.GIVE_UP, AgentFind.decide(false, AgentFind.MAX_SCROLLS + 2, 4, 5, AgentFind.MAX_SCROLLS + 2));
    }
}
