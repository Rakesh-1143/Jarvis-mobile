package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.junit.Test;

/** A short spoken note is kept while a conversation waits for the next command, not dropped after ~20 s. */
public class RoundTenNotesTest {
    @Test
    public void noteIsKeptWhileConversationWaits() {
        // Long past the usual ~20 s, but the conversation is still open: keep waiting.
        assertEquals(WakeNote.Step.WAIT, WakeNote.decide(false, false, true, true, WakeNote.MAX_TRIES, false, true, 100));
        // Conversation over: said at once.
        assertEquals(WakeNote.Step.SPEAK, WakeNote.decide(false, false, true, false, WakeNote.MAX_TRIES, false, false, 500));
    }

    @Test
    public void busyWithARealCommandStillGivesUpAfterAWhile() {
        assertEquals(WakeNote.Step.DROP, WakeNote.decide(false, false, true, true, WakeNote.MAX_TRIES, false, false, 0));
        assertEquals(WakeNote.Step.WAIT, WakeNote.decide(false, false, true, true, 3, false, false, 0));
    }

    @Test
    public void heldNoteHasAnEnd() {
        assertEquals(WakeNote.Step.DROP, WakeNote.decide(false, false, true, true, WakeNote.MAX_TRIES, false, true, WakeNote.MAX_HELD));
        assertEquals(WakeNote.Step.WAIT, WakeNote.decide(false, false, true, true, 0, false, true, WakeNote.MAX_HELD));
    }

    @Test
    public void neverInACallAfterStopOrWhileShuttingDown() {
        assertEquals(WakeNote.Step.DROP, WakeNote.decide(false, true, true, true, 0, false, true, 0));
        assertEquals(WakeNote.Step.DROP, WakeNote.decide(false, false, true, true, 0, true, true, 0));
        assertEquals(WakeNote.Step.DROP, WakeNote.decide(true, false, true, true, 0, false, true, 0));
    }

    @Test
    public void oldDecideUnchanged() {
        assertEquals(WakeNote.Step.DROP, WakeNote.decide(false, false, true, true, WakeNote.MAX_TRIES));
        assertEquals(WakeNote.Step.SPEAK, WakeNote.decide(false, false, true, false, 0, false));
    }

    @Test
    public void sourceKeepsTriesWhileConversationIsOpenAndSpeaksOnce() throws Exception {
        Path p = Paths.get("src/main/java/com/growthos/jarvis/WakeNote.java");
        if (!Files.exists(p)) p = Paths.get("android/app/src/main/java/com/growthos/jarvis/WakeNote.java");
        String src = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
        assertTrue(src.contains("open ? 0 : tries + 1"));
        assertTrue(src.contains("w.sessionListen && (w.fastHandler != null || w.recognizer != null)"));
        assertEquals(1, src.split("w\\.speech\\.speak\\(", -1).length - 1);
    }
}
