package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Test;

/** The phone-test hooks do nothing in the app (both null), and hand over what Jarvis says when a test listens. */
public class TestHooksTest {
    @After public void clear() { TestHooks.said = null; TestHooks.answer = null; }

    @Test public void nothingHappensWithoutATest() {
        TestHooks.heard("Alarm set for 7:00 AM, Boss."); // no listener: no crash, nothing kept
        assertFalse(TestHooks.answered(null, words -> { }));
    }

    @Test public void aTestHearsWhatJarvisSays() {
        List<String> got = new ArrayList<>();
        TestHooks.said = got::add;
        TestHooks.heard("Tap Send, Boss?");
        TestHooks.heard(null);
        assertEquals(1, got.size());
        assertEquals("Tap Send, Boss?", got.get(0));
    }

    @Test public void noAnswerMeansTheMicrophoneListens() {
        TestHooks.answer = () -> null;
        assertFalse(TestHooks.answered(null, words -> { }));
    }
}
