package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Keeps the phone's contact list in memory between voice commands, so "call amma" or "WhatsApp ravi" does not
 * read thousands of contacts from Android every time. Pure Java (clock and loader are passed in) so it can be
 * unit tested. Thread-safe: only one caller reads the contacts at a time, the others wait and share that result.
 * {@link #invalidate()} (called when Android says the contacts changed) makes the next command read again,
 * so a contact saved a moment ago is found straight away.
 */
final class QuickContactsCache<T> {
    private final LongSupplier clock;
    private final Object lock = new Object();
    private volatile List<T> list;
    private volatile long readAt;
    private volatile long readGen = -1;
    private final AtomicLong gen = new AtomicLong();
    private volatile int loads;

    QuickContactsCache(LongSupplier clock) { this.clock = clock; }

    /** The cached list while it is younger than maxAgeMs and nothing changed since; otherwise loads it again. */
    List<T> get(long maxAgeMs, Supplier<List<T>> loader) {
        List<T> hit = fresh(maxAgeMs);
        if (hit != null) return hit;
        synchronized (lock) {
            hit = fresh(maxAgeMs); // another thread may have just read it while we waited
            if (hit != null) return hit;
            long startGen = gen.get();
            List<T> loaded = loader.get();
            List<T> out = Collections.unmodifiableList(new ArrayList<>(loaded == null ? Collections.<T>emptyList() : loaded));
            loads++;
            // An empty list is cheap to read again and may only mean the read failed: don't keep it.
            if (!out.isEmpty()) { list = out; readAt = clock.getAsLong(); readGen = startGen; }
            else list = null;
            return out;
        }
    }

    private List<T> fresh(long maxAgeMs) {
        List<T> l = list;
        if (l == null || readGen != gen.get()) return null;
        long age = clock.getAsLong() - readAt;
        return age >= 0 && age < maxAgeMs ? l : null;
    }

    /** Contacts changed (added, edited, deleted): the next command reads them again. */
    void invalidate() { gen.incrementAndGet(); }

    /** Forget everything, e.g. when the contacts permission was taken away. */
    void clear() { synchronized (lock) { list = null; gen.incrementAndGet(); } }

    /** How many times the loader actually ran (for tests and the self-test screen). */
    int loads() { return loads; }
}
