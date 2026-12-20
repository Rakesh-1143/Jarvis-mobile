package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** Tap snapping, two matches, streamed first steps, agent settings and live mode. */
public class AgentBatchTwoTest {
    @Test public void tapSnapsToTheButtonUnderOrNearTheSpot() {
        List<int[]> r = Arrays.asList(new int[] {0, 0, 1080, 2400}, new int[] {100, 100, 200, 200}, null, new int[] {500, 500, 560, 560});
        assertEquals(1, TapSnap.nearest(150, 150, r, 60)); // the small button inside the big one
        assertEquals(3, TapSnap.nearest(580, 530, Arrays.asList(null, null, null, new int[] {500, 500, 560, 560}), 60)); // 20 px away
        assertEquals(-1, TapSnap.nearest(900, 900, Arrays.asList(null, new int[] {100, 100, 200, 200}), 60)); // too far
        assertEquals(540, TapSnap.toPixel(50, 0, 1080));
    }

    @Test public void twoEqualMatchesAsk() {
        assertTrue(TwoMatches.question("Like").contains("\"Like\""));
        assertEquals(0, TwoMatches.choice("the first one"));
        assertEquals(0, TwoMatches.choice("top"));
        assertEquals(1, TwoMatches.choice("second"));
        assertEquals(1, TwoMatches.choice("neeche wala"));
        assertEquals(-1, TwoMatches.choice("hmm"));
    }

    @Test public void firstStepStartsBeforeThePlanArrives() {
        assertEquals("{\"action\":\"tap\",\"id\":3}", AgentStream.firstStep("{\"action\":\"tap\",\"id\":3,\"then\":[{\"act"));
        assertNull(AgentStream.firstStep("{\"action\":\"tap\",\"id\":3")); // not done yet
        assertNull(AgentStream.firstStep("{\"action\":\"type\",\"text\":\"say \\\"then\\\" here\""));  // "then" inside words
        assertNull(AgentStream.firstStep("{\"say\":\"x\",\"then\":[")); // no action
        assertNull(AgentStream.firstStep(null));
    }

    @Test public void agentSettings() {
        assertEquals(25, AgentSettings.nextSteps(15));
        assertEquals(10, AgentSettings.nextSteps(40));
        assertEquals(40, AgentSettings.clampSteps(500));
        assertEquals(10, AgentSettings.clampSteps(1));
        assertEquals("use dark mode", AgentSettings.cleanRules("  use \n dark   mode "));
        assertEquals(AgentSettings.MAX_RULES, AgentSettings.cleanRules(new String(new char[400]).replace('\0', 'a')).length());
        assertEquals("", AgentSettings.promptLine(""));
        assertTrue(AgentSettings.promptLine("use dark mode").contains("never against the rules"));
    }

    @Test public void liveModeWords() {
        assertEquals(Boolean.TRUE, LiveMode.command("start live mode"));
        assertEquals(Boolean.TRUE, LiveMode.command("Live mode on."));
        assertEquals(Boolean.FALSE, LiveMode.command("stop live mode"));
        assertEquals(Boolean.FALSE, LiveMode.command("live mode band karo"));
        assertNull(LiveMode.command("is this live"));
        assertNull(LiveMode.command("open youtube live"));
    }

    @Test public void liveModeAnswersAboutTheScreenAndTimesOut() {
        assertTrue(LiveMode.asksScreen(true, true, "what does this button do"));
        assertFalse(LiveMode.asksScreen(true, false, "turn on the torch")); // commands stay commands
        assertFalse(LiveMode.asksScreen(false, true, "what does this button do"));
        assertFalse(LiveMode.asksScreen(true, true, "hmm"));
        assertTrue(LiveMode.active(10_000, true, 1_000));
        assertFalse(LiveMode.active(1_000 + LiveMode.IDLE_MS, true, 1_000));
    }
}
