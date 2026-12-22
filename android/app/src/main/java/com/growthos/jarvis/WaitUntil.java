package com.growthos.jarvis;

import android.os.Handler;
import android.os.SystemClock;
import java.util.function.BooleanSupplier;

/**
 * Speed: instead of a fixed pause before the next step ("give the app 2.5 s, then tap its tab"), the step goes as soon
 * as what it needs is there (the tab is on screen, the list row showed up, the app left the front), looking every
 * STEP_MS. The old pause stays as the longest wait, so a step is never later than before. The timing rule is plain
 * Java and unit-tested (WaitUntilTest).
 */
final class WaitUntil {
    private WaitUntil() { }

    /** How often the condition is looked at. */
    static final long STEP_MS = 150;

    /** Go now. */
    static final long GO = -1;

    /**
     * What to do elapsed ms into a wait of at most maxMs: GO when ready held or the time is up, otherwise how long
     * until the next look (never past maxMs).
     */
    static long next(long elapsed, long maxMs, boolean ready) {
        if (ready || elapsed >= maxMs) return GO;
        return Math.max(1, Math.min(STEP_MS, maxMs - elapsed));
    }

    /**
     * Runs go once on h: as soon as ready holds (first look after STEP_MS), or after maxMs at the latest. A ready that
     * throws counts as not ready.
     */
    static void then(Handler h, long maxMs, BooleanSupplier ready, Runnable go) {
        final long start = SystemClock.elapsedRealtime();
        h.postDelayed(new Runnable() {
            @Override public void run() {
                boolean ok;
                try { ok = ready.getAsBoolean(); } catch (RuntimeException e) { ok = false; ErrorLog.ignored("WaitUntil.then", e); }
                long d = next(SystemClock.elapsedRealtime() - start, maxMs, ok);
                if (d == GO) go.run(); else h.postDelayed(this, d);
            }
        }, Math.min(STEP_MS, Math.max(0, maxMs)));
    }
}
