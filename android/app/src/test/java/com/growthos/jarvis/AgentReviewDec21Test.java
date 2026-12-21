package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** Fixes from the screen-agent review (Dec 21): early steps, raw spot taps, step review. */
public class AgentReviewDec21Test {

    @Test public void earlyStepNeedsItsSensitiveFlag() {
        assertTrue(AgentQueue.earlyOk("{\"action\":\"tap\",\"id\":3,\"sensitive\":false}"));
        assertTrue(AgentQueue.earlyOk("{\"action\":\"tap\",\"id\":3,\"sensitive\":true}"));
        // "sensitive" may still come after "then": wait for the whole reply.
        assertFalse(AgentQueue.earlyOk("{\"action\":\"tap\",\"id\":3}"));
        assertFalse(AgentQueue.earlyOk("{\"id\":3,\"sensitive\":false}"));
        assertFalse(AgentQueue.earlyOk("not json"));
        assertFalse(AgentQueue.earlyOk(null));
    }

    @Test public void rawSpotOnASendButtonIsRisky() {
        List<int[]> rects = Arrays.asList(new int[] {0, 0, 1000, 2000}, new int[] {100, 1800, 900, 1900}, new int[] {10, 10, 50, 50});
        List<String> labels = Arrays.asList("Chat with Ravi", "Send", "Back");
        assertTrue(TapSnap.riskyAt(500, 1850, rects, labels)); // inside the big Send bar
        assertFalse(TapSnap.riskyAt(500, 900, rects, labels)); // the chat itself
        assertFalse(TapSnap.riskyAt(20, 20, rects, labels));
        assertFalse(TapSnap.riskyAt(5000, 5000, rects, labels)); // nothing there
        assertFalse(TapSnap.riskyAt(500, 1850, rects, null));
    }

    @Test public void rawSpotPicksTheSmallestElementUnderIt() {
        List<int[]> rects = Arrays.asList(new int[] {0, 0, 1000, 1000}, new int[] {400, 400, 600, 600});
        assertTrue(TapSnap.riskyAt(500, 500, rects, Arrays.asList("Photos", "Delete")));
        assertFalse(TapSnap.riskyAt(500, 500, rects, Arrays.asList("Delete all", "Open photo")));
    }

    @Test public void stepReviewSkipsOnlyTapsThatAskAnyway() {
        assertTrue(AgentModes.askedAnyway("tap", "Send"));
        assertTrue(AgentModes.askedAnyway("long_press", "Delete"));
        assertFalse(AgentModes.askedAnyway("tap", "Search"));
        // A type or paste into a box with such words gets no "Shall I?" of its own, so review still asks.
        assertFalse(AgentModes.askedAnyway("type", "Send a message"));
        assertFalse(AgentModes.askedAnyway("paste", "Reply"));
        assertFalse(AgentModes.askedAnyway("scroll", "Order history"));
    }

    @Test public void slideToPayIsRiskyWhereverTheKnobIs() {
        List<int[]> rects = Arrays.asList(new int[] {0, 1700, 1000, 1900}, new int[] {20, 1720, 160, 1880});
        List<String> labels = Arrays.asList("Swipe to pay 499", "");
        assertTrue(TapSnap.anyRiskyAt(80, 1800, rects, labels)); // the knob has no words; its bar does
        assertFalse(TapSnap.riskyAt(80, 1800, rects, labels)); // (the smallest element alone would miss it)
        assertFalse(TapSnap.anyRiskyAt(500, 500, rects, labels));
        assertFalse(TapSnap.anyRiskyAt(80, 1800, null, labels));
    }
}
