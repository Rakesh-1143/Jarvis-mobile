package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

/** The list of recent commands, and why one of them failed. */
public class CommandLogTest {
    @Test public void whyItFailed() {
        for (String[] s : new String[][] {
                {"app not found: sandeep", "app not found"}, {"brain unavailable: RATE_LIMIT", "the AI didn't answer"}, {"not a known command (offline)", "no internet"}, {"not a known command (no AI key)", "not a known command, and no AI key is saved"},
                {"contact not found: ravi", "person or chat not found"}, {"no WhatsApp chat matches ravi", "person or chat not found"}, {"not on screen: ravi (looked through 8 pages)", "not found on the screen"}, {"chat didn't open: Ravi", "the step didn't work"},
                {"could not scroll; screen: active=x", "the step didn't work"}, {"play: Jarvis control is off", "Jarvis control is off"}, {"ignored in conversation mode (not a command)", "ignored"}, {"not understood: blah", "not understood"},
                {"clear history: phone locked", "the phone is locked"}}) assertEquals(s[0], s[1], CommandLog.why(s[0]));
    }

    @Test public void whatWorkedIsNoFailure() {
        for (String s : new String[] {"scrolled down", "scroll down: already at the end", "opened chat Ravi", "opened YouTube", "said the time", "clear history: not confirmed", "stopped scrolling: you touched the screen", "sent to Ravi", "", null}) assertNull(s, CommandLog.why(s));
        assertNull("the owner's words in the plan aren't a result", CommandLog.why("understood as SEND_MESSAGE ravi / the app is not installed"));
    }

    @Test public void oneLineForEachCommand() {
        assertEquals("10:05 \"open x\" -> app not found: x [FAILED: app not found; on com.whatsapp]", CommandLog.line("10:05", "open x", "app not found: x", " [FAILED: app not found; on com.whatsapp]"));
        assertEquals("10:05 \"a b\" -> c d", CommandLog.line("10:05", "a\nb", "c\r\nd", ""));
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 100; i++) longText.append("many words ");
        String l = CommandLog.line("10:05", "say", longText.toString(), " [FAILED: x]");
        assertTrue("the reason is never cut off", l.length() <= CommandLog.MAX_LINE && l.endsWith("… [FAILED: x]"));
    }

    @Test public void theNewestIsFirstAndTheOldestGoes() {
        String log = "";
        for (int i = 1; i <= 60; i++) log = CommandLog.push(log, "line " + i + (i % 10 == 0 ? " [FAILED: x]" : ""), CommandLog.MAX);
        assertEquals(CommandLog.MAX, log.split("\n").length);
        assertEquals("line 60 [FAILED: x]\nline 59", CommandLog.newest(log, 2));
        assertEquals("line 60 [FAILED: x]", CommandLog.failed(log).get(0));
        assertEquals("60, 50, 40, 30 and 20", 5, CommandLog.failed(log).size());
        assertTrue(CommandLog.failed(null).isEmpty());
        assertEquals("one", CommandLog.push(null, "one", 5));
    }

    /** Listens that heard nothing have a list and a count of their own, so they don't push the commands out. */
    @Test public void quietListensAreCounted() {
        assertTrue(CommandLog.unheard("speech miss (no match) online"));
        assertTrue(CommandLog.unheard("online: heard nothing in 5.0 s"));
        assertFalse(CommandLog.unheard("opened YouTube"));
        assertEquals("2026-12-26 1", CommandLog.count("", "2026-12-26"));
        assertEquals("2026-12-26 15", CommandLog.count("2026-12-26 14", "2026-12-26"));
        assertEquals("2026-12-27 1", CommandLog.count("2026-12-26 14", "2026-12-27"));
        assertEquals("2026-12-26 1", CommandLog.count("2026-12-26 x", "2026-12-26"));
        assertEquals(0, CommandLog.countToday("2001-01-01 7"));
        assertEquals(0, CommandLog.countToday(null));
    }
}
