package com.growthos.jarvis;

import android.content.Context;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;

/**
 * Keeps "Hey Jarvis" light on memory. The big speech models (fast listening, Jarvis's voice and voice ID, together
 * 100 to 300 MB of RAM) are only kept while Jarvis is likely to be used: they are let go when the screen has
 * been off for 2 minutes with no command, after 10 minutes with no command, or at once when the phone is short of
 * memory. They load again in the background when the phone is unlocked (not the ready voices, the biggest of them), or
 * on the next "Hey Jarvis" (about a second, with no words lost: the microphone keeps 3 seconds of sound meanwhile).
 *
 * Called on the listening thread for every 80 ms of sound, so the common path is two comparisons and no system call.
 */
final class RamSaver {
    static final long SCREEN_OFF_IDLE_MS = 2 * 60_000L, IDLE_MS = 10 * 60_000L, CHECK_EVERY_MS = 5_000L;
    private static final String TAG = "JarvisRamSaver";
    private static volatile long lastBusy, lastCheck, screenOffSince; // 0 = not seen yet
    /** How many times the models were let go (for the setup screen and tests). */
    static volatile int freed;

    private RamSaver() { }

    /** True when the models should be let go now. idle: no command is being heard or answered. */
    static boolean shouldFree(Context c, boolean lowMemory, boolean idle) {
        long now = SystemClock.elapsedRealtime();
        if (!idle || lastBusy == 0) { lastBusy = now; return false; }
        if (!anyLoaded()) return false;
        if (lowMemory) return true;
        if (now - lastCheck < CHECK_EVERY_MS) return false;
        lastCheck = now;
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        boolean screenOn = pm == null || pm.isInteractive();
        if (screenOn) screenOffSince = 0;
        else if (screenOffSince == 0) screenOffSince = now;
        return decide(now, lastBusy, screenOn ? 0 : screenOffSince);
    }

    /** The rule itself: screenOffSince 0 = the screen is on. */
    static boolean decide(long now, long lastBusy, long screenOffSince) {
        long quiet = now - lastBusy;
        if (quiet >= IDLE_MS) return true;
        return screenOffSince > 0 && now - screenOffSince >= SCREEN_OFF_IDLE_MS && quiet >= SCREEN_OFF_IDLE_MS;
    }

    /** Worth loading the models again after a memory squeeze: the screen is on and Jarvis was used lately. */
    static boolean usedLately(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        return (pm == null || pm.isInteractive()) && lately(SystemClock.elapsedRealtime(), lastBusy);
    }

    /** The rule itself: lastBusy 0 = not used yet. */
    static boolean lately(long now, long lastBusy) { return lastBusy > 0 && now - lastBusy < IDLE_MS; }

    static boolean anyLoaded() { return FastEars.loaded() || JarvisVoice.loaded() || OwnerVoice.loaded(); }

    /** Lets the models go. Only on the listening thread (the one that uses fast listening and voice ID), or once it has ended. */
    static void free() {
        FastEars.release();
        OwnerVoice.release();
        JarvisVoice.releaseIfIdle();
        freed++;
        Log.i(TAG, "speech models let go to save memory");
    }

    /** The phone was unlocked: Jarvis may be used soon, so load what the user switched on, in the background. */
    static void awake(Context c, boolean lowMemory) {
        lastBusy = SystemClock.elapsedRealtime();
        if (lowMemory) return;
        if (FastEars.on(c) && !FastEars.loaded()) FastEars.warmUp(c);
        // The ready voices take 200 MB: they wait for "Hey Jarvis", and are there by the time the answer is.
        if (JarvisVoice.on(c) && !JarvisVoice.engine(c) && !JarvisVoice.loaded()) JarvisVoice.warmUp(c);
    }
}
