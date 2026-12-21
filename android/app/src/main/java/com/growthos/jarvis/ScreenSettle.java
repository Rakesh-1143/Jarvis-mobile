package com.growthos.jarvis;

import android.graphics.Rect;
import android.os.Handler;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

/**
 * Waits for the screen to stop changing after the agent acts, instead of a fixed pause.
 *
 * While a screen job runs, Jarvis control also hears "content changed" events (see WhatsAppSender.updateEvents).
 * After a tap, typing, scroll or app launch, the next look happens once no event has come for QUIET_MS and two
 * quick looks at the screen match. The old fixed pause stays as the longest wait, so a step is never slower than
 * before. Only a timestamp is kept from events, and money apps give no screen (controlRoot is null there).
 */
final class ScreenSettle {
    static final long MIN_MS = 200, QUIET_MS = 400, POLL_MS = 120; // two matching looks still confirm the screen stopped
    /** Below this, a pause is an error retry or "go on now", not a wait for the screen. */
    static final long SETTLE_FROM_MS = 500;
    static final int WAIT = 0, CHECK = 1, GO = 2;
    private static final int MAX_NODES = 300;

    private static volatile boolean watching;
    private static volatile long lastChange;

    private ScreenSettle() { }

    /** Called for every accessibility event; cheap on purpose. */
    static void changed() { if (watching) lastChange = SystemClock.elapsedRealtime(); }

    static boolean watching() { return watching; }

    /** Turns the extra "content changed" events on while a screen job runs, and off after. */
    static void watch(boolean on) {
        if (watching == on) return;
        watching = on;
        WhatsAppSender.updateEvents();
    }

    /**
     * What to do at time now, for a wait that started at start and may last maxMs: GO (the screen settled or time
     * is up), CHECK (events are quiet, so compare the screen), or WAIT (it is still changing).
     */
    static int decide(long now, long start, long lastChange, long maxMs) {
        long elapsed = now - start;
        if (maxMs <= 0 || elapsed >= maxMs) return GO;
        if (elapsed < MIN_MS) return WAIT;
        return now - Math.max(start, lastChange) >= QUIET_MS ? CHECK : WAIT;
    }

    /** True when a pause of this length should wait for the screen to settle rather than sleep. */
    static boolean settles(long ms) { return ms >= SETTLE_FROM_MS; }

    /** Runs go once the screen has settled, or after maxMs at the latest. Short pauses stay plain delays. */
    static void then(Handler h, long maxMs, Runnable go) {
        if (!settles(maxMs)) { h.postDelayed(go, Math.max(0, maxMs)); return; }
        long start = SystemClock.elapsedRealtime();
        h.postDelayed(new Runnable() {
            Integer before;
            @Override public void run() {
                long now = SystemClock.elapsedRealtime();
                int d = decide(now, start, lastChange, maxMs);
                if (d == CHECK) {
                    int fp = fingerprint(WhatsAppSender.controlRoot());
                    if (before != null && before == fp) d = GO;
                    else before = fp;
                } else before = null;
                if (d == GO) go.run();
                else h.postDelayed(this, Math.min(POLL_MS, Math.max(1, maxMs - (now - start))));
            }
        }, MIN_MS);
    }

    /** A cheap summary of what is on screen: kinds, words and places of up to MAX_NODES elements. */
    static int fingerprint(AccessibilityNodeInfo root) {
        if (root == null) return 0;
        int[] h = {1}, count = {0};
        walk(root, h, count, 0, new Rect());
        return h[0];
    }

    private static void walk(AccessibilityNodeInfo n, int[] h, int[] count, int depth, Rect r) {
        if (n == null || depth > 40 || count[0] >= MAX_NODES) return;
        count[0]++;
        n.getBoundsInScreen(r);
        h[0] = 31 * h[0] + mix(n.getClassName(), n.isPassword() ? null : n.getText(), n.getContentDescription(), r);
        for (int i = 0; i < n.getChildCount() && count[0] < MAX_NODES; i++) walk(n.getChild(i), h, count, depth + 1, r);
    }

    /** Password boxes count by place only, never by what is typed in them. */
    static int mix(CharSequence cls, CharSequence text, CharSequence desc, Rect r) {
        int x = cls == null ? 0 : cls.toString().hashCode();
        x = 31 * x + (text == null ? 0 : text.toString().hashCode());
        x = 31 * x + (desc == null ? 0 : desc.toString().hashCode());
        return 31 * x + (r == null ? 0 : r.left * 7 + r.top * 13 + r.right * 17 + r.bottom * 19);
    }
}
