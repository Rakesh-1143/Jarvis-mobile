package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** The AI's first reply waits for "On it, Boss" to end, then runs in order, once. */
public class SpeechHoldTest {
    @Test public void runsAtOnceWhenNothingIsBeingSaid() {
        SpeechHold h = new SpeechHold();
        List<String> ran = new ArrayList<>();
        h.run(() -> ran.add("tap"));
        assertEquals(List.of("tap"), ran);
        assertFalse(h.holding());
    }

    @Test public void holdsWhileTheOpeningWordsAreSaidThenRunsInOrderOnce() {
        SpeechHold h = new SpeechHold();
        List<String> ran = new ArrayList<>();
        h.hold();
        h.run(() -> ran.add("first step"));
        h.run(() -> ran.add("planned steps"));
        assertTrue(ran.isEmpty());
        h.release();
        assertEquals(List.of("first step", "planned steps"), ran);
        h.release(); // the safety timer firing after the speech ended: nothing runs twice
        assertEquals(2, ran.size());
        h.run(() -> ran.add("later"));
        assertEquals("later", ran.get(2));
    }

    @Test public void aReleaseBeforeAnyReplyLetsTheReplyRunAtOnce() {
        SpeechHold h = new SpeechHold();
        List<String> ran = new ArrayList<>();
        h.hold();
        h.release();
        h.run(() -> ran.add("tap"));
        assertEquals(List.of("tap"), ran);
    }
}
