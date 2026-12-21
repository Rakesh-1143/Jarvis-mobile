package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;

/**
 * Speed: a screen job's first look and AI request start while its opening words ("On it, Boss") are still being
 * said. What the AI replies waits here until the words have ended, then runs in the order it arrived, so nothing
 * is tapped or said over the opening words. Used on the main thread only.
 */
final class SpeechHold {
    private boolean holding;
    private final List<Runnable> held = new ArrayList<>();

    /** The opening words have started: hold what comes. */
    void hold() { holding = true; }

    boolean holding() { return holding; }

    /** Runs r now, or after the opening words while they are still being said. */
    void run(Runnable r) { if (holding) held.add(r); else r.run(); }

    /** The opening words have ended: runs what was held, once, in order. Calling it again does nothing. */
    void release() {
        if (!holding) return;
        holding = false;
        List<Runnable> now = new ArrayList<>(held);
        held.clear();
        for (Runnable r : now) r.run();
    }
}
