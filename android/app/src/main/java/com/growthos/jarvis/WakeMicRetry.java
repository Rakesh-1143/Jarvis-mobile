package com.growthos.jarvis;

/**
 * How long {@link WakeWordService} waits before it opens the microphone again after losing it. Plain Java (unit-tested).
 *
 * When another app holds the microphone (a camera video, a WhatsApp voice note, another assistant, a call on older
 * phones) Android refuses Jarvis the mic or stops its recording. That can last many minutes, so it is waited out for as
 * long as it takes, looking again at most every {@link #MAX_BUSY_WAIT_MS}: giving up would stop the listening service,
 * and on Android 11 and later it can't start again from the background, so "Hey Jarvis" would stay off until the owner
 * opened the app. Any other listening error is tried {@link #MAX_ERRORS} times, then given up on as before.
 */
final class WakeMicRetry {
    private WakeMicRetry() { }

    static final int MAX_ERRORS = 5;
    static final long STEP_MS = 5000L, MAX_BUSY_WAIT_MS = 60_000L;

    /** The microphone was taken or refused (as opposed to a fault in Jarvis's own listening code). */
    static boolean micTaken(String why) { return why != null && why.startsWith("Microphone"); }

    /** The kind of the last failure (busy mic or not), so each kind counts its own tries. Main thread only. */
    private static boolean lastBusy;

    /**
     * The try number after one more failure. A failure of the other kind starts counting afresh: a listening error
     * right after a long busy spell (try 12) still gets its {@link #MAX_ERRORS} tries instead of giving up at once.
     */
    static int next(int retries, String why) {
        boolean busy = micTaken(why);
        int n = busy == lastBusy ? Math.max(0, retries) + 1 : 1;
        lastBusy = busy;
        return n;
    }

    /** Wait in ms before try number {@code attempt} (1 = first retry), or -1 to give up. */
    static long delayMs(int attempt, String why) {
        int a = Math.max(1, attempt);
        if (micTaken(why)) return Math.min(MAX_BUSY_WAIT_MS, STEP_MS * a);
        return a > MAX_ERRORS ? -1 : STEP_MS * a;
    }
}
