package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.growthos.jarvis.WakeGate.Verdict;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class WakeGateTest {
    private static final long T = 100_000;

    @Test public void aClearHeyJarvisWakes() {
        WakeGate g = new WakeGate(0.5f, true);
        assertEquals(Verdict.WAKE, g.judge(0.62f, 0f, false, T, true));
    }

    @Test public void silenceAndLowScoresDoNothing() {
        WakeGate g = new WakeGate(0.5f, true);
        assertEquals(Verdict.NONE, g.judge(0.02f, 0f, false, T, true));
        assertEquals(Verdict.NONE, g.judge(0.24f, 0f, false, T + 80, true));
    }

    @Test public void noSecondWakeWithinTwoSeconds() {
        WakeGate g = new WakeGate(0.5f, true);
        assertEquals(Verdict.WAKE, g.judge(0.9f, 0f, false, T, true));
        assertEquals(Verdict.NONE, g.judge(0.9f, 0f, false, T + 1999, true));
        assertEquals(Verdict.WAKE, g.judge(0.9f, 0f, false, T + 2000, true));
    }

    @Test public void theEndOfACommandAlsoStartsTheQuietTime() {
        WakeGate g = new WakeGate(0.5f, true);
        g.quietFrom(T);
        assertEquals(Verdict.NONE, g.judge(0.9f, 0f, false, T + 500, true));
        assertEquals(Verdict.NONE, g.judge(0.3f, 0f, false, T + 600, true)); // no candidate check either
        assertEquals(Verdict.WAKE, g.judge(0.9f, 0f, false, T + 2500, true));
    }

    @Test public void jarvisDoesNotWakeItselfWhileItTalks() {
        WakeGate g = new WakeGate(0.5f, true);
        // Its own voice scored 0.39-0.41 on a Moto G31; a normal "Hey Jarvis" over it scores higher.
        assertEquals(Verdict.NONE, g.judge(0.6f, 0f, true, T, true));
        assertEquals(Verdict.NONE, g.judge(0.4f, 0f, true, T + 80, true)); // no soft check during echo
        assertEquals(Verdict.WAKE, g.judge(0.8f, 0f, true, T + 160, true));
    }

    @Test public void aStricterUserThresholdStillAppliesDuringEcho() {
        WakeGate g = new WakeGate(0.85f, true);
        assertEquals(Verdict.NONE, g.judge(0.8f, 0f, true, T, true));
        assertEquals(Verdict.WAKE, g.judge(0.86f, 0f, true, T + 80, true));
    }

    @Test public void aSoftScoreInsideASentenceIsCheckedNotTrusted() {
        WakeGate g = new WakeGate(0.5f, true);
        assertEquals(Verdict.CHECK, g.judge(0.3f, 0f, false, T, true));
        g.confirmed(T); // the speech engine heard "Jarvis"
        assertEquals(Verdict.NONE, g.judge(0.9f, 0f, false, T + 1000, true)); // that counted as the wake
    }

    @Test public void softChecksAreRateLimited() {
        WakeGate g = new WakeGate(0.5f, true);
        assertEquals(Verdict.CHECK, g.judge(0.3f, 0f, false, T, true));
        assertEquals(Verdict.NONE, g.judge(0.3f, 0f, false, T + 1500, true));
        assertEquals(Verdict.CHECK, g.judge(0.3f, 0f, false, T + 1501, true));
    }

    @Test public void noSoftCheckWhenItCannotRun() {
        WakeGate g = new WakeGate(0.5f, true);
        assertEquals(Verdict.NONE, g.judge(0.3f, 0f, false, T, false)); // fast listening off, or Jarvis is busy
    }

    @Test public void aTrainedVoiceWakesOnItsOwn() {
        WakeGate base = new WakeGate(0.5f, true);
        assertEquals(Verdict.WAKE, base.judge(0.1f, 1.2f, false, T, true));
        // Another trained phrase: the built-in "Hey Jarvis" model is ignored and never soft-checked.
        WakeGate custom = new WakeGate(0.5f, false);
        assertEquals(Verdict.NONE, custom.judge(0.95f, 0.5f, false, T, true));
        assertEquals(Verdict.NONE, custom.judge(0.3f, 0f, false, T + 2000, true));
        assertEquals(Verdict.WAKE, custom.judge(0.0f, 1.0f, false, T + 4000, true));
    }

    @Test public void sensitivityMovesTheVoiceCheck() {
        assertEquals(1.25f, WakeGate.personalLimit(1f, 0.3f), 1e-6);
        assertEquals(1f, WakeGate.personalLimit(1f, 0.5f), 1e-6);
        assertEquals(0.85f, WakeGate.personalLimit(1f, 0.7f), 1e-6);
        assertEquals(2f, WakeGate.match(0f, 1f), 1e-6);
        assertEquals(2f, WakeGate.match(0.1f, 1f), 1e-6); // capped
        assertEquals(0.5f, WakeGate.match(2f, 1f), 1e-6);
    }

    @Test public void aWakeRefusedByTheVoiceCheckCanBeSaidAgainAtOnce() {
        WakeGate g = new WakeGate(0.5f, true);
        assertEquals(Verdict.WAKE, g.judge(0.9f, 0f, false, T, true));
        g.turnedAway(T + 100);
        assertEquals(Verdict.NONE, g.judge(0.9f, 0f, false, T + 599, true));
        assertEquals(Verdict.WAKE, g.judge(0.9f, 0f, false, T + 600, true));
        assertEquals(Verdict.NONE, g.judge(0.9f, 0f, false, T + 1500, true)); // an accepted wake keeps the full quiet time
    }

    @Test public void aNewSensitivityCountsWhileListening() {
        WakeGate g = new WakeGate(0.5f, true);
        assertEquals(Verdict.NONE, g.judge(0.4f, 0f, false, T, false));
        g.setThreshold(0.35f);
        assertEquals(Verdict.WAKE, g.judge(0.4f, 0f, false, T + 80, false));
        g.setThreshold(0.65f);
        assertEquals(Verdict.NONE, g.judge(0.6f, 0f, false, T + 5000, false));
    }

    @Test public void prerollReplaysTheLastSecondsOldestFirst() {
        Preroll p = new Preroll(1);
        assertEquals(0, p.count());
        for (short i = 0; i < Preroll.CHUNKS + 5; i++) p.add(new short[] {i});
        assertEquals(Preroll.CHUNKS, p.count());
        List<Short> seen = new ArrayList<>();
        p.replay(c -> seen.add(c[0]));
        assertEquals(Preroll.CHUNKS, seen.size());
        assertEquals(5, (int) seen.get(0)); // the 5 oldest fell out
        assertEquals(Preroll.CHUNKS + 4, (int) seen.get(seen.size() - 1));
        p.clear();
        List<Short> none = new ArrayList<>();
        p.replay(c -> none.add(c[0]));
        assertTrue(none.isEmpty());
        p.add(new short[] {99});
        p.replay(c -> none.add(c[0]));
        assertEquals(List.of((short) 99), none);
    }

    @Test public void minuteStatsReportLoudness() {
        MinuteStats m = new MinuteStats();
        for (int i = 0; i < 80; i++) m.record(1_000_000, 0, true, -60f);
        for (int i = 0; i < 20; i++) m.record(1_000_000, 0, false, -30f);
        assertEquals(-60, m.dbPercentile(50));
        assertEquals(-30, m.dbPercentile(90));
        assertTrue(m.line(new long[] {0, 0, 0, 0}, -70f).contains("p50 -60"));
        m.reset();
        assertEquals(0, m.dbPercentile(50)); // no sound recorded yet
        m.record(0, 0, false, -200f); // out-of-range values land in the first and last steps
        m.record(0, 0, false, 50f);
        assertEquals(0, m.dbPercentile(100));
    }
}
