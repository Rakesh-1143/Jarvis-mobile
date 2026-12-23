package com.growthos.jarvis;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.os.Bundle;
import android.os.Debug;
import android.os.SystemClock;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * On a (virtual) phone: how much memory the fast-listening model really takes, how long it takes to load, and that
 * letting it go (RamSaver) gives that memory back. The numbers go to the test log as "jarvis-perf" lines.
 */
@RunWith(AndroidJUnit4.class)
public class MemoryOnPhoneTest {
    private final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();

    /** This app's memory now, in kB. */
    private static final class Mem {
        /** code = pages of the app's and libraries' files: Android can drop them at any time and read them again. */
        final long total, code, nativeHeap;
        /** Native memory in use, without what the allocator keeps for reuse. */
        final long live;
        Mem() {
            Runtime.getRuntime().gc();
            SystemClock.sleep(3000); // the system allocator hands freed memory back after about a second
            Debug.MemoryInfo m = new Debug.MemoryInfo();
            Debug.getMemoryInfo(m);
            total = m.getTotalPss();
            code = Long.parseLong(m.getMemoryStat("summary.code"));
            live = Debug.getNativeHeapAllocatedSize() / 1024;
            nativeHeap = Long.parseLong(m.getMemoryStat("summary.native-heap"));
        }
        /** Memory only Jarvis can give back: everything but code. */
        long held() { return total - code; }
    }

    private static void report(String key, long value) {
        Bundle b = new Bundle();
        b.putString("jarvis-perf", key + "=" + value);
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
    }

    @Test public void fastListeningModelIsFreedWhenIdle() throws Exception {
        if (!FastEars.installed(ctx)) {
            CountDownLatch done = new CountDownLatch(1);
            String[] err = {null};
            FastEars.download(ctx, e -> { err[0] = e; done.countDown(); });
            done.await(6, TimeUnit.MINUTES);
            Assume.assumeTrue("model download failed: " + err[0], FastEars.installed(ctx));
        }
        FastEars.release();
        Mem before = new Mem();
        long t0 = SystemClock.elapsedRealtime();
        boolean ok = FastEars.recognizer(ctx) != null;
        if (!ok) report("fast_ears_did_not_load_on_virtual_phone", 1);
        // Not an assumption: a wrong onnxruntime version breaks loading everywhere, and skipping here once hid that.
        assertTrue("the model didn't load: " + FastEars.lastError, ok);
        long loadMs = SystemClock.elapsedRealtime() - t0;
        Mem loaded = new Mem();
        assertTrue(RamSaver.anyLoaded());
        RamSaver.free();
        assertFalse(FastEars.loaded());
        Mem after = new Mem();
        report("fast_ears_load_ms", loadMs);
        report("fast_ears_ram_kb", loaded.total - before.total);
        report("fast_ears_ram_after_free_kb", after.held() - before.held());
        // Where the rest is, so a failure explains itself.
        report("fast_ears_total_after_free_kb", after.total - before.total);
        report("fast_ears_code_after_free_kb", after.code - before.code);
        report("fast_ears_heap_loaded_kb", loaded.nativeHeap - before.nativeHeap);
        report("fast_ears_heap_after_free_kb", after.nativeHeap - before.nativeHeap);
        report("fast_ears_live_loaded_kb", loaded.live - before.live);
        report("fast_ears_live_after_free_kb", after.live - before.live);
        // Loaded and let go again and again (every unlock, every idle spell): what is held must not grow each time.
        for (int i = 2; i <= 4; i++) {
            assertTrue("load " + i + " failed: " + FastEars.lastError, FastEars.recognizer(ctx) != null);
            RamSaver.free();
            Mem again = new Mem();
            report("fast_ears_heap_after_free_" + i + "_kb", again.nativeHeap - before.nativeHeap);
            report("fast_ears_live_after_free_" + i + "_kb", again.live - before.live);
            assertTrue("a leak: load " + i + " left " + (again.live - after.live) + " kB more in use than load 1", again.live - after.live < 2_000);
            assertTrue("held memory grows: load " + i + " kept " + (again.nativeHeap - after.nativeHeap) + " kB more than load 1", again.nativeHeap - after.nativeHeap < 5_000);
        }
        long took = loaded.held() - before.held(), left = after.held() - before.held();
        assertTrue("the model took no memory? " + took + " kB", took > 5_000);
        assertTrue("memory wasn't given back: took " + took + " kB, still held " + left + " kB", left < took / 2);
    }

    @Test public void idleRuleOnThePhone() {
        long now = 100 * 60_000L + SystemClock.elapsedRealtime(); // never "before the phone started"
        assertFalse(RamSaver.decide(now, now - 60_000, 0));
        assertTrue(RamSaver.decide(now, now - RamSaver.IDLE_MS, 0));
        assertTrue(RamSaver.decide(now, now - 3 * 60_000, now - 3 * 60_000));
    }
}
