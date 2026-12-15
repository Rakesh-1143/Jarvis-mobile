package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

public class AgentRulesTest {
    @Test public void explicitWordsStartTheAgent() {
        assertEquals("open amazon and search shoes", AgentRules.goal("agent open amazon and search shoes"));
        assertEquals("turn on dark mode in settings", AgentRules.goal("do this on screen: turn on dark mode in settings"));
        assertEquals("open settings and turn on wifi", AgentRules.goal("hey jarvis do it for me open settings and turn on wifi"));
    }

    @Test public void manyScreenStepsStartTheAgent() {
        assertNotNull(AgentRules.goal("open amazon search iphone 15 and add the first one to cart"));
        assertNotNull(AgentRules.goal("open youtube search leo songs and play the first one"));
        assertNotNull(AgentRules.goal("open instagram then like the first post"));
    }

    @Test public void normalCommandsStayNormal() {
        assertNull(AgentRules.goal("open youtube and search songs"));
        assertNull(AgentRules.goal("set alarm at 6 and turn on torch"));
        assertNull(AgentRules.goal("check weather and set alarm then turn on torch"));
        assertNull(AgentRules.goal("send message to ravi saying hi"));
        assertNull(AgentRules.goal(""));
    }

    @Test public void numbers() {
        assertTrue(AgentRules.showNumbers("show numbers"));
        assertTrue(AgentRules.showNumbers("hey jarvis show the numbers on screen"));
        assertTrue(AgentRules.hideNumbers("hide numbers"));
        assertEquals(5, AgentRules.tapNumber("tap 5"));
        assertEquals(5, AgentRules.tapNumber("5"));
        assertEquals(12, AgentRules.tapNumber("number twelve"));
        assertEquals(7, AgentRules.tapNumber("click seven"));
        assertEquals(3, AgentRules.tapNumber("tap on number 3"));
        assertEquals(0, AgentRules.tapNumber("open whatsapp"));
    }

    @Test public void gestures() {
        assertEquals("left", AgentRules.swipe("swipe left"));
        assertEquals("right", AgentRules.swipe("swipe to the right"));
        assertEquals("left", AgentRules.swipe("next photo"));
        assertEquals("right", AgentRules.swipe("previous photo"));
        assertNull(AgentRules.swipe("scroll down"));
        assertEquals("ravi", AgentRules.longPress("long press ravi"));
        assertNull(AgentRules.longPress("press ravi"));
    }

    @Test public void riskyTapsNeedAYes() {
        assertTrue(AgentRules.sensitive("Send"));
        assertTrue(AgentRules.sensitive("Place order"));
        assertTrue(AgentRules.sensitive("Delete for everyone"));
        assertTrue(AgentRules.sensitive("Pay ₹499"));
        assertTrue(AgentRules.sensitive("Video call"));
        assertFalse(AgentRules.sensitive("Search"));
        assertFalse(AgentRules.sensitive("Sending tips"));
        assertFalse(AgentRules.sensitive(null));
    }

    @Test public void neverTypesCodes() {
        assertTrue(AgentRules.looksSecret("1234"));
        assertTrue(AgentRules.looksSecret("4321 5678 9999 0000"));
        assertFalse(AgentRules.looksSecret("iphone 15"));
        assertFalse(AgentRules.looksSecret("12"));
    }

    @Test public void hidesNumbersAndEmailsFromGemini() {
        assertEquals("OTP [number] sent to [email], call [number], price 999",
                AgentRules.redact("OTP 482913 sent to ravi@gmail.com, call 98765 43210, price 999"));
        assertEquals("", AgentRules.redact(null));
    }

    @Test public void stopWords() {
        assertTrue(AgentRules.isStop("stop"));
        assertTrue(AgentRules.isStop("hey jarvis stop now"));
        assertFalse(AgentRules.isStop("stop listening"));
    }

    @Test public void stopButtonShowsEachStep() {
        assertEquals("Step 3: tapping Search", AgentRules.caption(3, "tap", "Search", ""));
        assertEquals("Step 1: opening Amazon", AgentRules.caption(1, "open_app", "Amazon", ""));
        assertEquals("Step 2: scrolling down", AgentRules.caption(2, "scroll", "", "sideways"));
        assertEquals("Step 4: typing", AgentRules.caption(4, "type", "my secret words", ""));
        assertEquals("Looking at the screen", AgentRules.caption(0, "", "", ""));
        assertEquals("Step 5: tapping Call [number]", AgentRules.caption(5, "tap", "Call 98765 43210", ""));
        assertTrue(AgentRules.caption(6, "tap", "A very long button label that goes on and on", "").length() <= 40);
        assertEquals("Step 7: asking you", AgentRules.caption(7, "ask", "", ""));
    }

    @Test public void changeDirectionMidJob() {
        assertEquals("", AgentRules.redirect("carry on"));
        assertEquals("", AgentRules.redirect("hey jarvis continue"));
        assertEquals("", AgentRules.redirect("aage badho"));
        assertEquals("actually search for red shoes", AgentRules.redirect("Actually, search for red shoes."));
        assertEquals("no the second one", AgentRules.redirect("no, the second one"));
        assertEquals("instead open flipkart", AgentRules.redirect("instead open flipkart"));
        assertNull(AgentRules.redirect("stop"));
        assertNull(AgentRules.redirect("no"));
        assertNull(AgentRules.redirect("what time is it"));
        assertNull(AgentRules.redirect("open youtube"));
    }

    @Test public void pointAtAButtonWithoutTapping() {
        assertEquals("search", AgentRules.pointAt("where is the search button"));
        assertEquals("settings", AgentRules.pointAt("show me the settings icon"));
        assertEquals("dark mode", AgentRules.pointAt("where is dark mode on this screen"));
        assertEquals("share", AgentRules.pointAt("share button kahan hai"));
        assertNull(AgentRules.pointAt("where is my phone"));
        assertNull(AgentRules.pointAt("show me the weather"));
    }

    @Test public void typedJobsGoToTheAgent() {
        assertEquals("order milk on blinkit", AgentRules.typedGoal("order milk on blinkit"));
        assertEquals("open amazon and add shoes to cart", AgentRules.typedGoal("agent: open amazon and add shoes to cart"));
        assertNull(AgentRules.typedGoal("call amma"));
        assertNull(AgentRules.typedGoal("set an alarm for 6"));
    }
}
