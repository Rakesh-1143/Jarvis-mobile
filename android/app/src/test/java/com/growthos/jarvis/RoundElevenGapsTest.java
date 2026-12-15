package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class RoundElevenGapsTest {
    @Test public void halfMinuteTimer() {
        assertEquals("set a timer for 30 seconds", HeardGaps.fix("set a timer for half a minute"));
        assertEquals("timer for 30 seconds", HeardGaps.fix("timer for half a minute"));
    }

    @Test public void timeThenAlarm() {
        assertEquals("set an alarm for half past six", HeardGaps.fix("half past six alarm"));
        assertEquals("set an alarm for 6:30", HeardGaps.fix("6:30 alarm"));
        assertEquals("snooze alarm", HeardGaps.fix("snooze alarm"));
    }

    @Test public void buzzMeIsATimer() {
        assertEquals("set a timer for 10 minutes", HeardGaps.fix("buzz me in 10 minutes"));
        assertEquals("buzz me", HeardGaps.fix("buzz me"));
    }

    @Test public void callTooDropsTheExtraWord() {
        assertEquals("call priya", HeardGaps.fix("call priya too"));
        assertEquals("hey call priya", HeardGaps.fix("hey call priya also"));
        assertEquals("call me too", HeardGaps.fix("call me too"));
    }

    @Test public void playItAgainRepeatsTheSong() {
        assertEquals("repeat this song", HeardGaps.fix("play that again"));
        assertEquals("play it again", HeardGaps.fix("play it again"));
        assertEquals("repeat this song", HeardGaps.fix("repeat one"));
        assertEquals("play it again sam", HeardGaps.fix("play it again sam"));
    }

    @Test public void cleanupUsesTheGaps() {
        assertEquals("call priya", HeardCleanup.tidy("Call Priya too."));
    }
}
