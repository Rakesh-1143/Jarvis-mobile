package com.growthos.jarvis;

import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

/**
 * Notices the owner's finger while Jarvis scrolls by itself (looking for a chat or an item, going to the end of a list), so
 * Jarvis lets go at once. A one-pixel window of Jarvis control is told that the screen was touched somewhere, never where or
 * what. It is there only while such a job runs. Main thread. Times are {@link SystemClock#uptimeMillis()}, like a touch's own.
 */
final class TouchWatch {
    private TouchWatch() { }

    /** Jarvis's own swipe may reach the screen this much later than it was sent. */
    static final long LATE_MS = 300;

    private static View eye;
    private static int ticket;
    private static long touchedAt = -1, ownUntil;

    /** Starts looking; the touches before don't count. Returns the number to {@link #stop} it with. */
    static int start() {
        int mine = ++ticket;
        touchedAt = -1;
        WhatsAppSender s = WhatsAppSender.service();
        if (eye != null || s == null) return mine;
        try {
            View v = new View(s);
            v.setOnTouchListener((w, e) -> { if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) touch(e.getEventTime()); return false; });
            ScreenAgent.wm(s).addView(v, ScreenAgent.overlayParams(1, 1, WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH));
            eye = v;
        } catch (Exception ex) { ErrorLog.ignored("TouchWatch.start", ex); }
        return mine;
    }

    /** Ends the watch that start() gave this number, unless a newer job is watching by now. */
    static void stop(int mine) {
        if (mine != ticket) return;
        View v = eye;
        eye = null;
        WhatsAppSender s = WhatsAppSender.service();
        if (v != null && s != null) try { ScreenAgent.wm(s).removeView(v); } catch (Exception ex) { ErrorLog.ignored("TouchWatch.stop", ex); }
    }

    /** Jarvis's own finger is on the screen for ms from now: that is no touch by the owner. */
    static void own(long ms) { ownUntil = SystemClock.uptimeMillis() + ms + LATE_MS; }

    static void touch(long at) { if (at > ownUntil) touchedAt = at; }

    /** The owner touched the screen since {@link #start}. */
    static boolean touched() { return touchedAt >= 0; }
}
