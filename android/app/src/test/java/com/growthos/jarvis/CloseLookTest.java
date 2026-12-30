package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import org.junit.Test;

/** The closer look at a near-miss "Hey Jarvis" (CloseLook): when it runs and what it adds. */
public class CloseLookTest {
    private static final float E = 1e-6f;

    private static float[] steps(float... s) { return s; }

    @Test public void looksOnlyNearAWakeWord() {
        assertFalse("speech without the name scores about 0: no extra work", CloseLook.wanted(0.02f, 0.01f));
        assertTrue(CloseLook.wanted(0.1f, 0f));
        assertTrue("the peak may come just after a rising chunk", CloseLook.wanted(0f, 0.3f));
        assertFalse("a score this high needs no help", CloseLook.wanted(0.8f, 0.3f));
    }

    @Test public void aClearHeyJarvisIsAnsweredAtOnce() {
        // 0.05, 0.3, 0.9: the 0.3 alone asks for no look, and the 0.9 wakes him before any look is made.
        assertFalse(CloseLook.wanted(0.3f, 0.5f, 0.05f, 0f));
        assertFalse(CloseLook.wanted(0.9f, 0.5f, 0.3f, 0.05f));
        // 0.05, 0.3, 0.2: a near miss, so the steps before the 0.3 get their look now, and those after it next.
        assertTrue(CloseLook.wanted(0.2f, 0.5f, 0.3f, 0.05f));
        assertTrue(CloseLook.wanted(0.05f, 0.5f, 0.2f, 0.3f));
        assertFalse("the near miss is over", CloseLook.wanted(0.02f, 0.5f, 0.05f, 0.02f));
        assertTrue("a less sensitive setting: 0.6 does not wake him yet", CloseLook.wanted(0.6f, 0.65f, 0.3f, 0.05f));
        assertFalse("a more sensitive one: 0.4 does", CloseLook.wanted(0.4f, 0.35f, 0.3f, 0.05f));
        assertFalse("during a command there is no look: the speech engine waits for the microphone", CloseLook.wanted(0.1f, 0f, 0.6f, 0.9f));
    }

    @Test public void peakBetweenTwoLooksCounts() {
        // 0.3 and 0.35 at the 80 ms looks, but 0.9 / 0.85 at two neighbouring 10 ms steps between them.
        float s = CloseLook.score(0.3f, steps(0.4f, 0.6f, 0.9f, 0.85f, 0.5f, 0.4f, 0.35f), 0.35f);
        assertEquals(0.85f - CloseLook.MARGIN, s, E);
        assertTrue("wakes at the default sensitivity", s >= WakeGate.DEFAULT_THRESHOLD);
    }

    @Test public void loneSpikeDoesNotWake() {
        // One 10 ms step at 0.99 with low neighbours: never a wake on its own.
        float s = CloseLook.score(0.2f, steps(0.1f, 0.2f, 0.99f, 0.2f, 0.1f, 0.1f, 0.1f), 0.2f);
        assertTrue(s < WakeGate.DEFAULT_THRESHOLD);
        assertEquals(0.2f, s, E);
    }

    @Test public void needsTheMarginAboveTheThreshold() {
        // Two steps at 0.7: above 0.5, but not 0.5 + MARGIN (0.8), so not a wake at the default sensitivity.
        float s = CloseLook.score(0.1f, steps(0.1f, 0.7f, 0.7f, 0.1f, 0.1f, 0.1f, 0.1f), 0.1f);
        assertTrue(s < WakeGate.DEFAULT_THRESHOLD);
        assertTrue(CloseLook.score(0.1f, steps(0.1f, 0.79f, 0.79f, 0.1f, 0.1f, 0.1f, 0.1f), 0.1f) < WakeGate.DEFAULT_THRESHOLD);
        assertTrue(CloseLook.score(0.1f, steps(0.1f, 0.8f, 0.8f, 0.1f, 0.1f, 0.1f, 0.1f), 0.1f) >= WakeGate.DEFAULT_THRESHOLD - E);
        // Low sensitivity (0.65) needs both steps at 0.95 or more.
        assertTrue(CloseLook.score(0.1f, steps(0.1f, 0.94f, 0.94f, 0.1f, 0.1f, 0.1f, 0.1f), 0.1f) < 0.65f);
        assertTrue(CloseLook.score(0.1f, steps(0.1f, 0.95f, 0.95f, 0.1f, 0.1f, 0.1f, 0.1f), 0.1f) >= 0.65f - E);
    }

    @Test public void pairsIncludeTheChunkLooksThemselves() {
        // The previous chunk's own score and the first step, and the last step and this chunk's own score, are neighbours.
        assertEquals(0.8f - CloseLook.MARGIN, CloseLook.score(0.8f, steps(0.8f, 0, 0, 0, 0, 0, 0), 0f), E);
        assertEquals(0.4f, CloseLook.score(0f, steps(0, 0, 0, 0, 0, 0, 0.9f), 0.4f), E);
    }

    @Test public void neverLowersTheChunkScore() {
        assertEquals(0.6f, CloseLook.score(0f, steps(0, 0, 0, 0, 0, 0, 0), 0.6f), E);
        assertEquals(0.45f, CloseLook.score(0.45f, steps(0.6f, 0.6f, 0.6f, 0.6f, 0.6f, 0.6f, 0.6f), 0.45f), E);
    }

    @Test public void engineUsesItOnlyWhileListening() throws Exception {
        String engine = new String(Files.readAllBytes(Paths.get("src/main/java/com/growthos/jarvis/WakeWordEngine.java")), StandardCharsets.UTF_8);
        assertTrue(engine.contains("if (skipSilence && CloseLook.wanted(score, wakeAt, previous, before))"));
        assertTrue("warm-up chunks still return 0", engine.contains("if (predictions++ < WARMUP_PREDICTIONS) { lastScore = earlierScore = 0f; return 0f; }"));
        assertTrue("reset forgets the cached in-between features", engine.contains("between.clear();"));
        String service = new String(Files.readAllBytes(Paths.get("src/main/java/com/growthos/jarvis/WakeWordService.java")), StandardCharsets.UTF_8);
        assertTrue("the engine knows the sensitivity in use, and makes no look during a command or over Jarvis's own voice",
                service.contains("engine.process(chunk, mode == Mode.WAITING && SystemClock.elapsedRealtime() >= ownSoundUntil ? threshold : 0f)"));
    }
}
