package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.Test;

public class RoundElevenContactsSpeedTest {
    private final AtomicLong now = new AtomicLong(1_000);
    private final QuickContactsCache<String> cache = new QuickContactsCache<>(now::get);
    private final List<String> phone = new ArrayList<>(Arrays.asList("Amma", "Ravi"));

    private List<String> get() { return cache.get(120_000, () -> new ArrayList<>(phone)); }

    @Test public void secondCommandUsesTheCachedList() {
        List<String> first = get();
        now.addAndGet(60_000);
        assertSame(first, get());
        assertEquals(1, cache.loads());
    }

    @Test public void listIsReadAgainAfterItExpires() {
        get();
        now.addAndGet(120_000);
        get();
        assertEquals(2, cache.loads());
    }

    @Test public void newContactIsFoundOnTheNextCommandAfterAChange() {
        assertEquals(2, get().size());
        phone.add("Priya");
        cache.invalidate();
        assertTrue(get().contains("Priya"));
        assertEquals(2, cache.loads());
    }

    @Test public void changeDuringARead_nextCommandReadsAgain() {
        cache.get(120_000, () -> { cache.invalidate(); return new ArrayList<>(phone); });
        phone.add("Priya");
        assertTrue(get().contains("Priya"));
    }

    @Test public void returnedListCannotBeChangedAndIsACopy() {
        List<String> l = get();
        try { l.add("x"); fail("should be read-only"); } catch (UnsupportedOperationException expected) { assertEquals(2, l.size()); }
        phone.add("later");
        assertEquals(2, get().size());
    }

    @Test public void emptyResultIsNotKept() {
        List<String> none = new ArrayList<>();
        assertTrue(cache.get(120_000, () -> none).isEmpty());
        assertEquals(2, get().size());
        assertEquals(2, cache.loads());
    }

    @Test public void clearForgetsTheList() {
        get();
        cache.clear();
        get();
        assertEquals(2, cache.loads());
    }

    @Test public void clockGoingBackwardsReadsAgain() {
        get();
        now.addAndGet(-5_000);
        get();
        assertEquals(2, cache.loads());
    }

    @Test public void manyCommandsAtOnceReadContactsOnlyOnce() throws Exception {
        AtomicInteger reads = new AtomicInteger();
        CountDownLatch go = new CountDownLatch(1);
        List<Thread> ts = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            Thread t = new Thread(() -> {
                try { go.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                cache.get(120_000, () -> { reads.incrementAndGet(); sleep(); return new ArrayList<>(phone); });
            });
            ts.add(t);
            t.start();
        }
        go.countDown();
        for (Thread t : ts) t.join(5_000);
        assertEquals(1, reads.get());
    }

    private static void sleep() {
        try { Thread.sleep(50); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    @Test public void contactsWatchesForChangesAndUsesTheCache() throws Exception {
        Path p = Paths.get("src/main/java/com/growthos/jarvis/Contacts.java");
        if (!Files.exists(p)) p = Paths.get("android/app").resolve(p);
        String src = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
        assertTrue(src.contains("registerContentObserver(ContactsContract.AUTHORITY_URI, true"));
        assertTrue(src.contains("CACHE.invalidate()"));
        assertTrue(src.contains("CACHE.get("));
        assertTrue(src.contains("CACHE.clear()"));
    }
}
