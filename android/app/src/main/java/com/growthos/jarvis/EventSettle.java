package com.growthos.jarvis;

/**
 * The event-driven part of ScreenSettle, as plain Java (unit-tested).
 *
 * While a screen job runs, Jarvis control hears "content changed" and "window changed" events. Android hands them
 * over at most once per notificationTimeout (150 ms in res/xml/whatsapp_sender.xml), so while a screen keeps
 * changing an event comes at least that often. Once no event has come for QUIET_MS (a little more than that gap),
 * the screen has stopped changing, and the wait can end right then instead of at the next poll.
 *
 * It decides only when events have come since the wait started and content events are on. Otherwise (no events,
 * or the screen looks as it did before the tap) ScreenSettle's polling decides, exactly as before. The caller's
 * longest wait stays the hard cap.
 */
final class EventSettle {
    /** No event for this long means the screen stopped changing (Android's event gap is 150 ms). */
    static final long QUIET_MS = 250;
    /** With no fingerprint from before the action: a second look this long after the first must match. */
    static final long CONFIRM_MS = 120;

    /** wait(): no event since the wait started (or content events are off), so polling decides. */
    static final long NO_EVENTS = -1;
    /** wait(): the longest wait is over; go on now. */
    static final long TIME_UP = -2;
    /** wait(): events have been quiet for QUIET_MS; look at the screen (verdict). */
    static final long SETTLED = 0;

    /** verdict(): the screen settled; go on. */
    static final int GO = 0;
    /** verdict(): look once more after CONFIRM_MS. */
    static final int CONFIRM = 1;
    /** verdict(): events can't tell; let polling decide the rest of this wait. */
    static final int POLL = 2;

    private EventSettle() { }

    /**
     * At time now, for a wait that started at start and may last maxMs, with the last screen event at lastEvent:
     * TIME_UP, NO_EVENTS, SETTLED, or how many ms to wait until events will have been quiet for QUIET_MS
     * (never past the end of the wait).
     */
    static long wait(long now, long start, long lastEvent, long maxMs, boolean eventsOn) {
        long elapsed = now - start;
        if (maxMs <= 0 || elapsed >= maxMs) return TIME_UP;
        if (!eventsOn || lastEvent < start) return NO_EVENTS;
        long quiet = now - lastEvent;
        if (quiet >= QUIET_MS) return SETTLED;
        return Math.max(1, Math.min(QUIET_MS - quiet, maxMs - elapsed));
    }

    /**
     * At a quiet moment, given the screen's fingerprint now (fp), before the action (fpBefore, 0 = not known) and at
     * the previous quiet look (quietFp, 0 = none): GO, CONFIRM or POLL.
     *  - After a tap (fpBefore known): GO once the screen differs from before the tap. If it still looks the same,
     *    the tap's effect hasn't shown yet (or it changed nothing): POLL, which waits as long as it always did.
     *  - Otherwise: two quiet looks must match, like the polling's two looks but sooner.
     */
    static int verdict(int fpBefore, int quietFp, int fp) {
        if (fp == 0) return POLL;
        if (fpBefore != 0) return fp != fpBefore ? GO : POLL;
        return quietFp == fp ? GO : CONFIRM;
    }
}
