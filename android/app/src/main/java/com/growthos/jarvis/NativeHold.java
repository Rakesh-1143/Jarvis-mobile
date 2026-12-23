package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;

/**
 * Counts who is using a native speech model right now, so its memory is never freed under a running call (that crashes
 * the whole app, "Hey Jarvis" included, with no Java exception to catch). A model let go while in use is freed by the
 * last user as it leaves. Plain Java (unit-tested).
 */
final class NativeHold {
    private int using;
    private final List<Runnable> waiting = new ArrayList<>();

    synchronized void begin() { using++; }

    /** One user is done; the last one out frees what was let go meanwhile. */
    synchronized void end() {
        if (using > 0) using--;
        if (using > 0) return;
        List<Runnable> now = new ArrayList<>(waiting);
        waiting.clear();
        for (Runnable free : now) run(free);
    }

    /** Frees it now when nobody uses the model, else as soon as the last user is done. */
    synchronized void free(Runnable free) { if (using == 0) run(free); else waiting.add(free); }

    synchronized boolean idle() { return using == 0; }

    private static void run(Runnable free) {
        try { free.run(); } catch (Throwable ex) { ErrorLog.ignored("NativeHold.run", ex); }
    }
}
