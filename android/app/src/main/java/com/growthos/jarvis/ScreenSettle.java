package com.growthos.jarvis;

import android.graphics.Rect;
import android.os.Handler;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.function.IntConsumer;

/**
 * Waits for the screen to stop changing after the agent acts, instead of a fixed pause.
 *
 * While a screen job runs, Jarvis control also hears "content changed" events (see WhatsAppSender.updateEvents).
 * After a tap, typing, scroll or app launch, the next look happens once no event has come for QUIET_MS and two
 * quick looks at the screen match. The old fixed pause stays as the longest wait, so a step is never slower than
 * before. Only a timestamp is kept from events, and money apps give no screen (controlRoot is null there).
 *
 * Events first (EventSettle): once events have come since the action, the wait wakes exactly when they have been
 * quiet for EventSettle.QUIET_MS and goes on if the screen changed from before the tap (or two quiet looks match),
 * instead of polling until QUIET_MS. With no events, or when the screen still looks as before the tap, the polling
 * below decides, exactly as before.
 *
 * Speed-ups on top:
 *  - Jarvis's own overlays (the Stop button's caption, the green tap outline) send events too; they don't count,
 *    or every tap would wait until the outline is gone.
 *  - A busy screen (a playing video, pictures still loading, a moving banner) sends events all the time. After a
 *    tap that clearly changed the screen, the wait ends once the screen's words and places have held still for
 *    BUSY_STABLE_MS, even though events still come.
 *  - After opening an app, the wait starts only once that app is in front and past its splash screen, so the AI
 *    doesn't spend a step looking at the launcher or a logo.
 *  - The AI's "wait" goes on as soon as the screen changes and settles, instead of after a fixed pause.
 */
final class ScreenSettle {
    static final long MIN_MS = 200, QUIET_MS = 400, POLL_MS = 120; // two matching looks still confirm the screen stopped
    /** Below this, a pause is an error retry or "go on now", not a wait for the screen. */
    static final long SETTLE_FROM_MS = 500;
    /** After a tap that changed the screen: this long with the same words and places counts as settled, events or not. */
    static final long BUSY_STABLE_MS = 480;
    /** A screen with fewer elements than this, right after an app opens, is its splash screen (or still blank). */
    static final int SPLASH_NODES = 5;
    static final long LAUNCH_POLL_MS = 100;
    /** decide(): wait, compare the screen, go on. launch(): wait, start settling, go on. */
    static final int WAIT = 0, CHECK = 1, GO = 2;
    private static final int MAX_NODES = 300;

    private static volatile boolean watching;
    private static volatile long lastChange;
    private static volatile String ownPkg = "";

    private ScreenSettle() { }

    /** Called for every accessibility event; cheap on purpose. Events from Jarvis's own windows don't count. */
    static void changed(CharSequence pkg) { if (watching && counts(pkg, ownPkg)) lastChange = SystemClock.elapsedRealtime(); }

    /** True when an event from this package says the app's screen changed (Jarvis's own overlays don't). */
    static boolean counts(CharSequence pkg, String own) {
        return pkg == null || own == null || own.isEmpty() || !own.contentEquals(pkg);
    }

    static boolean watching() { return watching; }

    /** Turns the extra "content changed" events on while a screen job runs, and off after. */
    static void watch(boolean on) {
        if (watching == on) return;
        if (on) {
            WhatsAppSender s = WhatsAppSender.service();
            if (s != null) ownPkg = s.getPackageName();
        }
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

    /** How long from elapsed until the polling's next look (they come at MIN_MS, then every POLL_MS); 0 = now. */
    static long onBeat(long elapsed) {
        if (elapsed <= MIN_MS) return MIN_MS - elapsed;
        return (POLL_MS - (elapsed - MIN_MS) % POLL_MS) % POLL_MS;
    }

    /**
     * Busy screens: true when, after a tap, the screen is no longer what it was before the tap (fpBefore, 0 = not
     * known) and has looked exactly the same for BUSY_STABLE_MS. A tap that changed nothing never ends early this way.
     */
    static boolean busySettled(int fpBefore, int fp, long sameForMs) {
        return fpBefore != 0 && fp != 0 && fp != fpBefore && sameForMs >= BUSY_STABLE_MS;
    }

    /** True when a pause of this length should wait for the screen to settle rather than sleep. */
    static boolean settles(long ms) { return ms >= SETTLE_FROM_MS; }

    /** Runs go once the screen has settled, or after maxMs at the latest. Short pauses stay plain delays. */
    static void then(Handler h, long maxMs, Runnable go) { settle(h, maxMs, 0, false, fp -> go.run()); }

    /**
     * The same after a tap: fpBefore is the screen's fingerprint just before it (0 = not known), which lets a busy
     * screen go on early. go gets the fingerprint of the settled screen, so the caller needn't walk it again.
     */
    static void then(Handler h, long maxMs, int fpBefore, IntConsumer go) { settle(h, maxMs, fpBefore, true, go); }

    private static void settle(Handler h, long maxMs, int fpBefore, boolean wantFp, IntConsumer go) {
        if (!settles(maxMs)) {
            h.postDelayed(() -> go.accept(wantFp ? fingerprint(WhatsAppSender.controlRoot()) : 0), Math.max(0, maxMs));
            return;
        }
        long start = SystemClock.elapsedRealtime();
        h.postDelayed(new Runnable() {
            Integer before; // the last quiet look
            int seen; // busy screens: the last look, and since when the screen has looked like that
            long seenSince;
            boolean polling; // events couldn't tell (EventSettle.POLL): polling decides the rest of this wait
            int quietFp; // events: the screen at the last quiet moment
            @Override public void run() {
                long now = SystemClock.elapsedRealtime();
                if (!polling) {
                    long w = EventSettle.wait(now, start, lastChange, maxMs, WhatsAppSender.contentEvents());
                    if (w == EventSettle.TIME_UP) { go.accept(wantFp ? fingerprint(WhatsAppSender.controlRoot()) : 0); return; }
                    if (w != EventSettle.NO_EVENTS) { byEvents(now, w); return; }
                }
                byPolling(now);
            }

            /** Events came since the action: wake exactly when they will have been quiet long enough. */
            private void byEvents(long now, long w) {
                before = null; // the screen changed since any earlier quiet look, as in polling's WAIT
                if (w == EventSettle.SETTLED) {
                    int fp = fingerprint(WhatsAppSender.controlRoot());
                    int v = EventSettle.verdict(fpBefore, quietFp, fp);
                    if (v == EventSettle.GO) { go.accept(fp); return; }
                    if (v == EventSettle.CONFIRM) { quietFp = fp; h.postDelayed(this, Math.min(EventSettle.CONFIRM_MS, left(now))); return; }
                    polling = true; // on the polling's own beat, so this wait ends no later than polling alone would
                    long beat = onBeat(now - start);
                    if (beat == 0) byPolling(now);
                    else h.postDelayed(this, beat);
                    return;
                }
                long d = w;
                if (fpBefore != 0) { // a busy screen may still go on early: keep looking at the polling pace
                    int fp = fingerprint(WhatsAppSender.controlRoot());
                    if (fp == seen && busySettled(fpBefore, fp, now - seenSince)) { go.accept(fp); return; }
                    if (fp != seen) { seen = fp; seenSince = now; }
                    d = Math.min(d, POLL_MS);
                }
                h.postDelayed(this, d);
            }

            /** No events (or they couldn't tell): the polling rules, as before. */
            private void byPolling(long now) {
                int d = decide(now, start, lastChange, maxMs);
                int fp = 0;
                boolean fresh = false;
                if (d == CHECK) {
                    fp = fingerprint(WhatsAppSender.controlRoot());
                    fresh = true;
                    if (before != null && before == fp) d = GO;
                    else before = fp;
                } else if (d == WAIT && fpBefore != 0) {
                    fp = fingerprint(WhatsAppSender.controlRoot());
                    fresh = true;
                    before = null;
                    if (fp == seen && busySettled(fpBefore, fp, now - seenSince)) d = GO;
                } else before = null;
                if (d == GO) {
                    go.accept(fresh || !wantFp ? fp : fingerprint(WhatsAppSender.controlRoot()));
                    return;
                }
                if (fresh && fp != seen) { seen = fp; seenSince = now; }
                h.postDelayed(this, Math.min(POLL_MS, left(now)));
            }

            private long left(long now) { return Math.max(1, maxMs - (now - start)); }
        }, MIN_MS);
    }

    /**
     * Where an app launch stands: WAIT while another app (the launcher) or the app's splash screen is in front,
     * CHECK (start settling) once the app shows a real screen, GO when appWaitMs has passed (the next look sorts it out).
     */
    static int launch(CharSequence nowPkg, String wantPkg, int nodes, long elapsed, long appWaitMs) {
        if (elapsed >= appWaitMs) return GO;
        if (nowPkg == null || wantPkg == null || !wantPkg.contentEquals(nowPkg)) return WAIT;
        return nodes >= SPLASH_NODES ? CHECK : WAIT;
    }

    /**
     * After opening wantPkg: waits (up to appWaitMs) until it is in front and past its splash screen, then for its
     * screen to settle (up to settleMs more). go runs once.
     */
    static void afterLaunch(Handler h, String wantPkg, long appWaitMs, long settleMs, Runnable go) {
        long start = SystemClock.elapsedRealtime();
        h.postDelayed(new Runnable() {
            @Override public void run() {
                AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
                CharSequence now = root == null ? null : root.getPackageName();
                boolean front = wantPkg != null && now != null && wantPkg.contentEquals(now);
                int d = launch(now, wantPkg, front ? count(root, SPLASH_NODES) : 0, SystemClock.elapsedRealtime() - start, appWaitMs);
                if (d == GO) go.run();
                else if (d == CHECK) then(h, settleMs, go);
                else h.postDelayed(this, LAUNCH_POLL_MS);
            }
        }, LAUNCH_POLL_MS);
    }

    /**
     * The AI said "wait" (the screen is loading): goes on once the screen differs from seenFp (what the AI saw) and
     * has settled, or after maxMs. A screen that already changed while the AI was thinking goes on almost at once.
     */
    static void afterChange(Handler h, int seenFp, long maxMs, Runnable go) {
        long start = SystemClock.elapsedRealtime();
        h.postDelayed(new Runnable() {
            @Override public void run() {
                long elapsed = SystemClock.elapsedRealtime() - start;
                if (elapsed >= maxMs) { go.run(); return; }
                int fp = fingerprint(WhatsAppSender.controlRoot());
                if (changedSince(seenFp, fp)) { then(h, settleLeft(elapsed, maxMs), go); return; }
                h.postDelayed(this, Math.min(POLL_MS, maxMs - elapsed));
            }
        }, POLL_MS);
    }

    /**
     * afterChange: how long the settling may take once the change showed, elapsed into a wait of maxMs. Never past maxMs
     * (it used to be at least SETTLE_FROM_MS, so a change seen late ran up to half a second past the longest wait); a
     * short rest is a plain pause to the end.
     */
    static long settleLeft(long elapsed, long maxMs) { return Math.max(0, maxMs - elapsed); }

    /** True when the screen now (fp) is not the one the AI saw (seenFp); unknown screens (0) never count as changed. */
    static boolean changedSince(int seenFp, int fp) { return seenFp != 0 && fp != 0 && fp != seenFp; }

    /** How many elements the screen has, counting no further than max (cheap). */
    static int count(AccessibilityNodeInfo root, int max) {
        int[] c = {0};
        countWalk(root, c, max, 0);
        return c[0];
    }

    private static void countWalk(AccessibilityNodeInfo n, int[] c, int max, int depth) {
        if (n == null || depth > 40 || c[0] >= max) return;
        c[0]++;
        for (int i = 0; i < n.getChildCount() && c[0] < max; i++) countWalk(n.getChild(i), c, max, depth + 1);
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
        h[0] = 31 * h[0] + mix(n.getClassName(), n.isPassword() ? null : n.getText(), n.getContentDescription(), r) + state(n.isCheckable(), n.isChecked(), n.isSelected());
        for (int i = 0; i < n.getChildCount() && count[0] < MAX_NODES; i++) walk(n.getChild(i), h, count, depth + 1, r);
    }

    /**
     * A switch flipped or a tab selected changes no words or places, but it is a change: without it a tap on "Dark theme"
     * or "Wi-Fi" read as "changed nothing", so the AI tried again and flipped it back (and the wait ran to its longest).
     */
    static int state(boolean checkable, boolean checked, boolean selected) { return (checkable ? (checked ? 2 : 1) : 0) * 7 + (selected ? 3 : 0); }

    /** Password boxes count by place only, never by what is typed in them. */
    static int mix(CharSequence cls, CharSequence text, CharSequence desc, Rect r) {
        int x = cls == null ? 0 : cls.toString().hashCode();
        x = 31 * x + (text == null ? 0 : text.toString().hashCode());
        x = 31 * x + (desc == null ? 0 : desc.toString().hashCode());
        return 31 * x + (r == null ? 0 : r.left * 7 + r.top * 13 + r.right * 17 + r.bottom * 19);
    }
}
