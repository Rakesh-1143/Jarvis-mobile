package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** RamSaver: when the big speech models are let go to keep the phone fast. */
public class RoundThirteenPerfTest {
    private static final long MIN = 60_000L, NOW = 100 * MIN;

    @Test public void keptWhileInUse() {
        assertFalse("screen on, used a minute ago", RamSaver.decide(NOW, NOW - MIN, 0));
        assertFalse("screen on, 9 minutes quiet", RamSaver.decide(NOW, NOW - 9 * MIN, 0));
        assertFalse("screen just went off", RamSaver.decide(NOW, NOW - 5 * MIN, NOW - 30_000));
        assertFalse("screen off 3 min, but a command 1 min ago", RamSaver.decide(NOW, NOW - MIN, NOW - 3 * MIN));
    }

    @Test public void letGoWhenIdle() {
        assertTrue("10 minutes with no command", RamSaver.decide(NOW, NOW - 10 * MIN, 0));
        assertTrue("screen off 2 minutes, no command", RamSaver.decide(NOW, NOW - 2 * MIN, NOW - 2 * MIN));
        assertTrue("screen off long ago", RamSaver.decide(NOW, NOW - 30 * MIN, NOW - 20 * MIN));
    }

    @Test public void routineCheckIsGentle() {
        assertEquals(15 * MIN, KeepAlive.retryDelay(0));
        assertEquals(2 * MIN, KeepAlive.retryDelay(1));
    }

    @Test public void afterAMemorySqueezeModelsLoadAgainOnlyIfUsedLately() {
        assertFalse("not used since the start", RamSaver.lately(NOW, 0));
        assertTrue("a command 2 minutes ago", RamSaver.lately(NOW, NOW - 2 * MIN));
        assertFalse("quiet for 10 minutes: they would only be let go again", RamSaver.lately(NOW, NOW - 10 * MIN));
    }
}
