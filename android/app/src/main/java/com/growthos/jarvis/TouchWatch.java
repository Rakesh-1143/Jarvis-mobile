package com.growthos.jarvis;

import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

/**
 * Notices the owner's finger while Jarvis scrolls by itself (looking for a chat or an item, reading a page aloud), so Jarvis
 * lets go at once. A one-pixel window of Jarvis control is told that the screen was touched somewhere, never where or what.
 * It is there only while such a job runs. Main thread.
 */
final class TouchWatch {
    private TouchWatch() { }

    private static View eye;
    private static long touchedAt = -1, ownUntil;

    /** Starts looking; the touches before don't count. */
    static void start() {
        touchedAt = -1;
        WhatsAppSender s = WhatsAppSender.service();
        if (eye != null || s == null) return;
        try {
            View v = new View(s);
            v.setOnTouchListener((w, e) -> { if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) touch(SystemClock.elapsedRealtime()); return false; });
            ScreenAgent.wm(s).addView(v, ScreenAgent.overlayParams(1, 1, WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH));
            eye = v;
        } catch (Exception ex) { ErrorLog.ignored("TouchWatch.start", ex); }
    }

    static void stop() {
        View v = eye;
        eye = null;
        WhatsAppSender s = WhatsAppSender.service();
        if (v != null && s != null) try { ScreenAgent.wm(s).removeView(v); } catch (Exception ex) { ErrorLog.ignored("TouchWatch.stop", ex); }
    }

    /** Jarvis's own finger is on the screen for ms from now: that is no touch by the owner. */
    static void own(long ms) { ownUntil = SystemClock.elapsedRealtime() + ms + 150; }

    static void touch(long now) { if (now > ownUntil) touchedAt = now; }

    /** The owner touched the screen since {@link #start}. */
    static boolean touched() { return touchedAt >= 0; }
}
