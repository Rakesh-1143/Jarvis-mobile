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

    private static long pssKb() {
        Runtime.getRuntime().gc();
        SystemClock.sleep(300);
        return Debug.getPss();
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
        long before = pssKb();
        long t0 = SystemClock.elapsedRealtime();
        boolean ok = FastEars.recognizer(ctx) != null;
        if (!ok) report("fast_ears_did_not_load_on_virtual_phone", 1);
        // Not an assumption: a wrong onnxruntime version breaks loading everywhere, and skipping here once hid that.
        assertTrue("the model didn't load: " + FastEars.lastError, ok);
        long loadMs = SystemClock.elapsedRealtime() - t0;
        long loaded = pssKb();
        assertTrue(RamSaver.anyLoaded());
        RamSaver.free();
        assertFalse(FastEars.loaded());
        long after = pssKb();
        report("fast_ears_load_ms", loadMs);
        report("fast_ears_ram_kb", loaded - before);
        report("fast_ears_ram_after_free_kb", after - before);
        assertTrue("the model took no memory? before " + before + " loaded " + loaded, loaded - before > 5_000);
        assertTrue("memory wasn't given back: before " + before + " kB, loaded " + loaded + " kB, after " + after + " kB",
                after - before < (loaded - before) / 2);
    }

    @Test public void idleRuleOnThePhone() {
        long now = 100 * 60_000L + SystemClock.elapsedRealtime(); // never "before the phone started"
        assertFalse(RamSaver.decide(now, now - 60_000, 0));
        assertTrue(RamSaver.decide(now, now - RamSaver.IDLE_MS, 0));
        assertTrue(RamSaver.decide(now, now - 3 * 60_000, now - 3 * 60_000));
    }
}
