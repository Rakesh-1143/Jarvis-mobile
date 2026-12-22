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

    private static boolean agree(String label, String query) { return AgentFind.numbersAgree(AppMatcher.norm(label), AppMatcher.norm(query)); }

    /** The number check threw out the right row when the same number was written another way, and let "6a" pass for "6". */
    @Test public void sameNumberWrittenAnotherWay() {
        assertTrue("a leading zero", agree("Train 09:05", "train 9:05"));
        assertTrue(agree("Train 9:05", "train 09:05"));
        assertTrue("a price with separators", agree("\u20B91,299", "1299"));
        assertTrue(agree("\u20B91299", "\u20B91,299"));
        assertTrue("Indian grouping", agree("\u20B91,29,999", "129999"));
        assertTrue("a number word on screen", agree("Item one", "item 1"));
        assertFalse(agree("Item twelve", "item 1"));
        assertFalse("row 6 is not row 6a", agree("Row 6A", "row 6"));
        assertFalse(agree("Row 6", "row 6a"));
        assertTrue(agree("Row 6A", "row 6a"));
        assertTrue("times and ordinals still count", agree("Alarm 6am", "alarm 6"));
        assertTrue(agree("1st floor", "floor 1"));
        assertTrue(agree("10:30 AM", "10:30"));
        assertFalse(agree("10:35 AM", "10:30"));
        assertFalse("a time is not a price", agree("1030", "10:30"));
        assertTrue(agree("$5.99", "5.99"));
        assertFalse(agree("$5.49", "5.99"));
    }
}
