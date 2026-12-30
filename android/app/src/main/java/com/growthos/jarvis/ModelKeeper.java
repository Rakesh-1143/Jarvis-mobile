package com.growthos.jarvis;

import static android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE;
import static android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL;
import static android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW;

/**
 * When {@link WakeWordService} loads the big speech models, and when it lets them go outside the listening thread:
 * while Jarvis is paused or sleeping (battery saver, low battery, screen off) that thread, which normally frees idle
 * models ({@link RamSaver}), has ended. Main thread only, except {@link #low}.
 */
final class ModelKeeper {
    /** After a pause starts, the models stay this long, so a quick look at the phone doesn't load them again. */
    static final long PAUSED_FREE_MS = 30_000L;
    private static final long LOW_MEMORY_MS = 5 * 60 * 1000L;
    private final WakeWordService s;
    /** Android said memory is low: the fast-listening model (~100 MB) is let go while waiting; it loads again on the next "Hey Jarvis". */
    volatile boolean low;

    ModelKeeper(WakeWordService s) { this.s = s; }

    /** Loads the models that are switched on, in the background. */
    void warmUp() {
        LiveEars.warmUp(s);
        if (low) return;
        if (s.fastOn && !FastEars.loaded()) FastEars.warmUp(s);
        if (s.owner != null && !OwnerVoice.loaded()) OwnerVoice.warmUp(s);
    }

    private final Runnable recovered = this::recovered;
    private void recovered() {
        low = false;
        // Only when it is likely to be used soon; otherwise it loads on the next unlock or "Hey Jarvis".
        if (!s.stopping && s.mode != WakeWordService.Mode.PAUSED && RamSaver.usedLately(s) && FastEars.on(s) && !FastEars.loaded()) FastEars.warmUp(s);
    }

    private final Runnable freeIfPaused = this::freeIfPaused;
    private void freeIfPaused() {
        s.whenMicFree(() -> {
            // Never while the listening thread runs: it may be using them (and then frees them itself).
            if (s.mode == WakeWordService.Mode.PAUSED && !s.audioAlive() && RamSaver.anyLoaded()) RamSaver.free();
        }, 0);
    }

    /** Jarvis was paused or put to sleep: let the models go soon, unless it is listening again by then. */
    void paused() { freeSoon(PAUSED_FREE_MS); }

    private void freeSoon(long ms) { s.main.removeCallbacks(freeIfPaused); s.main.postDelayed(freeIfPaused, ms); }

    void trim(int level) {
        // RUNNING_LOW / RUNNING_CRITICAL: the phone is short of memory and other apps get slow.
        if (level != TRIM_MEMORY_RUNNING_LOW && level != TRIM_MEMORY_RUNNING_CRITICAL && level < TRIM_MEMORY_MODERATE) return;
        low = true;
        // Memory pressure passes: allow fast listening (and the two-stage wake that needs it) again in 5 minutes.
        s.main.removeCallbacks(recovered);
        s.main.postDelayed(recovered, LOW_MEMORY_MS);
        if (s.mode == WakeWordService.Mode.PAUSED) freeSoon(0); // while listening, the listening thread does it
    }
}
