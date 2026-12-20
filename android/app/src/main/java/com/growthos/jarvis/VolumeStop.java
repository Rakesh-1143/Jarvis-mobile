package com.growthos.jarvis;

/**
 * Hardware stop, like Skyfall's kill switch: pressing Volume Down twice within DOUBLE_MS stops a running screen job.
 * Only presses during a job are counted, and only their time is kept.
 */
final class VolumeStop {
    static final long DOUBLE_MS = 600;
    private static long last;

    private VolumeStop() { }

    /** True when a press at now, after one at last (0 = none), makes a double press. */
    static boolean doublePress(long now, long last) { return last > 0 && now - last <= DOUBLE_MS; }

    /** Counts a Volume Down press; true when it completes a double press (the next press starts fresh). */
    static synchronized boolean press(long now) {
        boolean d = doublePress(now, last);
        last = d ? 0 : now;
        return d;
    }
}
