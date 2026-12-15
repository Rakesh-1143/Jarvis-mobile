package com.growthos.jarvis;

import android.content.ComponentName;
import android.content.Context;
import java.util.List;

/**
 * The phone's speech recognizers in the order to try them ({@link JarvisRecognitionService#delegates}), kept for a
 * minute. Working that list out asks the package manager and the phone's settings each time, on the main thread,
 * just before listening starts; a follow-up question or the next command within a minute reuses it, so the mic opens
 * sooner. A different recognizer working (which changes the order) or none starting reads the list again.
 */
final class QuickRecognizers {
    private QuickRecognizers() { }

    static final long KEEP_MS = 60_000;
    private static List<ComponentName> cached;
    private static long at;

    /** Plain Java (unit-tested): may the kept list be used? */
    static boolean fresh(boolean have, long age) { return have && age >= 0 && age < KEEP_MS; }

    static synchronized List<ComponentName> get(Context c, long now) {
        if (fresh(cached != null, now - at)) return cached;
        cached = JarvisRecognitionService.delegates(c);
        at = now;
        return cached;
    }

    /** A recognizer started listening: when it isn't first in the kept list the order changes, so read it again. */
    static synchronized void worked(ComponentName cn) {
        if (cn != null && cached != null && (cached.isEmpty() || !cn.equals(cached.get(0)))) cached = null;
    }

    /** None of the recognizers started: read the list again next time (one may have been installed or removed). */
    static synchronized void forget() { cached = null; }
}
