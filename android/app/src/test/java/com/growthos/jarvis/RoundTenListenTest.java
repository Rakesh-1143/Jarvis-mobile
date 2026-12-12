package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.junit.Test;

/** Round 10: the microphone side (getting the mic back after other apps, and spoken notes). */
public class RoundTenListenTest {
    private static String src(String name) throws Exception {
        Path p = Paths.get("android/app/src/main/java/com/growthos/jarvis", name);
        if (!Files.exists(p)) p = Paths.get("src/main/java/com/growthos/jarvis", name);
        return new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
    }

    // ---------- the mic taken by another app (camera video, voice note, a call on older phones) ----------

    @Test public void busyMicIsWaitedOutForever() {
        String busy = "Microphone is busy. Trying again.";
        assertEquals(5000L, WakeMicRetry.delayMs(1, busy));
        assertEquals(10000L, WakeMicRetry.delayMs(2, busy));
        for (int a = 1; a < 500; a++) assertTrue("never gives up on a busy mic", WakeMicRetry.delayMs(a, busy) > 0);
        assertEquals(WakeMicRetry.MAX_BUSY_WAIT_MS, WakeMicRetry.delayMs(100, busy));
        assertTrue(WakeMicRetry.delayMs(7, "Microphone stopped (-6). Trying again.") > 0);
    }

    @Test public void otherErrorsStillGiveUpAfterFiveTries() {
        String err = "Listening error. Trying again.";
        assertEquals(5000L, WakeMicRetry.delayMs(1, err));
        assertEquals(25000L, WakeMicRetry.delayMs(5, err));
        assertEquals(-1L, WakeMicRetry.delayMs(6, err));
        assertFalse(WakeMicRetry.micTaken(null));
        assertTrue(WakeMicRetry.delayMs(0, err) > 0);
    }

    @Test public void serviceUsesTheRetryRulesAndForgetsOldBusySpells() throws Exception {
        String s = src("WakeWordService.java");
        assertTrue(s.contains("WakeMicRetry.delayMs(retries = WakeMicRetry.next(retries, why), why)"));
        assertFalse(s.contains("retries > 5"));
        assertTrue("retries reset once the mic works again", s.contains("main.post(() -> retries = 0)"));
        assertTrue("the service must not grow", s.split("\n", -1).length <= 975);
    }

    @Test public void waitingMicComesBackAfterACallEvenIfTheThreadEndedDuringIt() throws Exception {
        String s = src("WakeWordService.java");
        assertTrue(s.contains("if (mode == Mode.RESPONDING && !ListenPolicy.micHears(audioMode(), WhatsAppSender.running())) return;"));
    }

    // ---------- spoken notes ("Message sent, Boss.", reminders) ----------

    @Test public void noteWaitsForTheVoiceAndForACommandToFinish() {
        assertEquals(WakeNote.Step.SPEAK, WakeNote.decide(false, false, true, false, 0));
        assertEquals(WakeNote.Step.WAIT, WakeNote.decide(false, false, false, false, 0)); // voice still loading
        assertEquals(WakeNote.Step.WAIT, WakeNote.decide(false, false, true, true, 3)); // Jarvis is busy with a command
        assertEquals(WakeNote.Step.DROP, WakeNote.decide(false, false, false, false, WakeNote.MAX_TRIES));
    }

    @Test public void noteNeverTalksOverACall() {
        assertEquals(WakeNote.Step.DROP, WakeNote.decide(false, true, true, false, 0));
        assertEquals(WakeNote.Step.DROP, WakeNote.decide(true, false, true, false, 0));
    }

    @Test public void noteMarksItsOwnVoiceForTheWakeWord() throws Exception {
        assertTrue(WakeNote.speakingMs("Message sent, Boss.") > 1000L);
        assertEquals(15_000L, WakeNote.speakingMs(new String(new char[2000]).replace('\0', 'a')));
        assertEquals(1000L, WakeNote.speakingMs(null));
        assertTrue(src("WakeWordService.java").contains("WakeNote.speak(w, text, 0)"));
        assertTrue(src("WakeNote.java").contains("ListenPolicy.inCall("));
    }
    @Test public void aNoteWaitingWhenTheOwnerSaysStopIsNotSaidLater() throws Exception {
        assertEquals(WakeNote.Step.DROP, WakeNote.decide(false, false, true, false, 3, true));
        assertEquals(WakeNote.Step.SPEAK, WakeNote.decide(false, false, true, false, 3, false));
        assertTrue(src("WakeNote.java").contains("w.speech.stoppedAt >= since"));
        assertTrue(src("Speech.java").contains("endedAt = stoppedAt = SystemClock.elapsedRealtime();"));
    }
    @Test public void aListeningErrorAfterALongBusySpellStillGetsItsTries() {
        String busy = "Microphone is busy. Trying again.", err = "Listening error. Trying again.";
        int r = 0;
        for (int i = 0; i < 12; i++) r = WakeMicRetry.next(r, busy); // a long camera video
        assertEquals(12, r);
        r = WakeMicRetry.next(r, err);
        assertEquals(1, r);
        assertTrue("not given up at once", WakeMicRetry.delayMs(r, err) > 0);
        for (int i = 0; i < 4; i++) r = WakeMicRetry.next(r, err);
        assertTrue(WakeMicRetry.delayMs(r, err) > 0);
        assertEquals(-1L, WakeMicRetry.delayMs(WakeMicRetry.next(r, err), err)); // still gives up after MAX_ERRORS errors
        assertEquals(1, WakeMicRetry.next(0, busy));
    }
}
