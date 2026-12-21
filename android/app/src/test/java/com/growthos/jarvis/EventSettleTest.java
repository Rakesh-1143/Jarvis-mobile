package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

public class EventSettleTest {
    private static final long T = 10_000; // when the wait started
    private static final long CAP = 1500; // the longest wait after a tap
    private static final int A = 111, B = 222; // the screen before and after the tap

    @Test public void noEventsSinceTheActionLeavesItToPolling() {
        assertEquals(EventSettle.NO_EVENTS, EventSettle.wait(T + 300, T, 0, CAP, true));
        assertEquals(EventSettle.NO_EVENTS, EventSettle.wait(T + 300, T, T - 50, CAP, true)); // an event from before the tap
    }

    @Test public void contentEventsOffLeavesItToPolling() {
        // Only window changes come in (content events couldn't be switched on): events don't decide.
        assertEquals(EventSettle.NO_EVENTS, EventSettle.wait(T + 600, T, T + 100, CAP, false));
    }

    @Test public void wakesExactlyWhenEventsHaveBeenQuietLongEnough() {
        long last = T + 180;
        assertEquals(EventSettle.QUIET_MS - 20, EventSettle.wait(T + 200, T, last, CAP, true));
        assertEquals(1, EventSettle.wait(last + EventSettle.QUIET_MS - 1, T, last, CAP, true));
        assertEquals(EventSettle.SETTLED, EventSettle.wait(last + EventSettle.QUIET_MS, T, last, CAP, true));
    }

    @Test public void aNewEventPushesTheWakeBack() {
        assertEquals(EventSettle.QUIET_MS, EventSettle.wait(T + 400, T, T + 400, CAP, true));
    }

    @Test public void neverWaitsPastTheCap() {
        assertEquals(EventSettle.TIME_UP, EventSettle.wait(T + CAP, T, T + CAP - 1, CAP, true));
        assertEquals(EventSettle.TIME_UP, EventSettle.wait(T, T, T, 0, true));
        assertEquals(50, EventSettle.wait(T + CAP - 50, T, T + CAP - 60, CAP, true)); // the wake never lands past the cap
    }

    @Test public void quietIsLongerThanAndroidsEventGap() {
        // res/xml/whatsapp_sender.xml: notificationTimeout 150 ms; a changing screen sends an event at least that often.
        assertTrue(EventSettle.QUIET_MS > 150);
        assertTrue(EventSettle.QUIET_MS < ScreenSettle.QUIET_MS);
    }

    @Test public void afterATapGoesOnceTheScreenDiffersFromBefore() {
        assertEquals(EventSettle.GO, EventSettle.verdict(A, 0, B));
        // Still the same screen: the tap's effect hasn't shown (or it changed nothing). Polling waits as before.
        assertEquals(EventSettle.POLL, EventSettle.verdict(A, 0, A));
        assertEquals(EventSettle.POLL, EventSettle.verdict(A, 0, 0)); // no screen now
    }

    @Test public void withoutAFingerprintFromBeforeTwoQuietLooksMustMatch() {
        assertEquals(EventSettle.CONFIRM, EventSettle.verdict(0, 0, B));
        assertEquals(EventSettle.CONFIRM, EventSettle.verdict(0, A, B)); // changed between the looks
        assertEquals(EventSettle.GO, EventSettle.verdict(0, B, B));
        assertEquals(EventSettle.POLL, EventSettle.verdict(0, B, 0));
    }

    @Test public void fallbackKeepsThePollingsBeat() {
        assertEquals(ScreenSettle.MIN_MS, ScreenSettle.onBeat(0));
        assertEquals(0, ScreenSettle.onBeat(ScreenSettle.MIN_MS));
        assertEquals(ScreenSettle.POLL_MS - 10, ScreenSettle.onBeat(ScreenSettle.MIN_MS + 10));
        assertEquals(0, ScreenSettle.onBeat(ScreenSettle.MIN_MS + 3 * ScreenSettle.POLL_MS));
    }

    // ---------- the whole wait, simulated as ScreenSettle runs it: events never make it slower ----------

    @Test public void tapThatChangesTheScreenGoesOnSooner() {
        for (long last : new long[] {160, 300, 450, 700, 1000}) {
            long[] events = burst(150, last);
            long oldGo = run(events, 150, A, false), newGo = run(events, 150, A, true);
            assertTrue("events ending at " + last + ": " + newGo + " vs " + oldGo, newGo < oldGo);
            assertTrue(newGo >= T + last + EventSettle.QUIET_MS); // never before the screen went quiet
        }
    }

    @Test public void waitWithoutFingerprintAlsoGoesOnSooner() {
        for (long last : new long[] {160, 450, 900}) {
            long[] events = burst(150, last);
            assertTrue(run(events, 150, 0, true) < run(events, 150, 0, false));
        }
    }

    @Test public void tapThatChangedNothingWaitsAsBefore() {
        long never = Long.MAX_VALUE;
        for (long[] events : new long[][] {{T + 150}, {T + 300}, {T + 150, T + 300, T + 450}, {}}) {
            assertEquals(run(events, never, A, false), run(events, never, A, true));
        }
    }

    @Test public void lateChangeIsNeverMissed() {
        // An unrelated event early, the tap's new screen only at 600 ms (with its own events): wait for it.
        long[] events = {T + 150, T + 600, T + 750};
        long go = run(events, 600, A, true);
        assertTrue(go >= T + 750 + EventSettle.QUIET_MS);
        assertTrue(go <= run(events, 600, A, false));
    }

    @Test public void endlessEventsStopAtTheCap() {
        long[] events = burst(150, CAP + 500);
        assertEquals(T + CAP, run(events, 150, 0, true));
        assertEquals(T + CAP, run(events, 150, 0, false));
    }

    /** Events every 150 ms (Android's gap) from first to last ms after the tap. */
    private static long[] burst(long first, long last) {
        int n = (int) ((last - first) / 150) + 1;
        long[] e = new long[n + 1];
        for (int i = 0; i < n; i++) e[i] = T + first + 150L * i;
        e[n] = T + last;
        return e;
    }

    private static long lastBefore(long[] events, long now) {
        long l = 0;
        for (long e : events) if (e <= now) l = e;
        return l;
    }

    /** The screen: A before changeAt ms after the tap, B from then on. */
    private static int screen(long now, long changeAt) { return changeAt != Long.MAX_VALUE && now >= T + changeAt ? B : A; }

    /** When ScreenSettle's wait goes on; eventsOn false is the old polling alone. Mirrors ScreenSettle.settle. */
    private static long run(long[] events, long changeAt, int fpBefore, boolean eventsOn) {
        long now = T + ScreenSettle.MIN_MS;
        Integer before = null;
        boolean polling = false;
        int quietFp = 0;
        for (int guard = 0; guard < 1000; guard++) {
            long last = lastBefore(events, now), left = Math.max(1, CAP - (now - T));
            if (!polling) {
                long w = EventSettle.wait(now, T, last, CAP, eventsOn);
                if (w == EventSettle.TIME_UP) return now;
                if (w > 0) { now += w; continue; }
                if (w == EventSettle.SETTLED) {
                    int fp = screen(now, changeAt);
                    int v = EventSettle.verdict(fpBefore, quietFp, fp);
                    if (v == EventSettle.GO) return now;
                    if (v == EventSettle.CONFIRM) { quietFp = fp; now += Math.min(EventSettle.CONFIRM_MS, left); continue; }
                    polling = true;
                    long beat = ScreenSettle.onBeat(now - T);
                    if (beat > 0) { now += beat; continue; }
                }
            }
            int d = ScreenSettle.decide(now, T, last, CAP);
            if (d == ScreenSettle.CHECK) {
                int fp = screen(now, changeAt);
                if (before != null && before == fp) return now;
                before = fp;
            } else before = null;
            if (d == ScreenSettle.GO) return now;
            now += Math.min(ScreenSettle.POLL_MS, left);
        }
        throw new AssertionError("never went on");
    }
}
