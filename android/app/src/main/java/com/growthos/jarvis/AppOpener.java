package com.growthos.jarvis;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.AlarmClock;

/**
 * Opens another app from the background. Android blocks background apps from starting
 * activities, so when KALKI is the default assistant this goes through the assistant session
 * (an Android-approved path); otherwise it tries directly, which Android may block.
 */
final class AppOpener {
    static final String EXTRA_TARGET = "jarvis_target";

    /** The Clock app takes one request at a time: a second alarm that came within a moment of the first was never set. */
    static final long CLOCK_GAP_MS = 900;
    private static long clockFree;

    static void open(Context c, Intent target) {
        long wait = 0;
        if (asksClock(target.getAction())) synchronized (AppOpener.class) {
            long now = SystemClock.elapsedRealtime();
            wait = pause(now, clockFree);
            clockFree = now + wait + CLOCK_GAP_MS;
        }
        if (wait > 0) new Handler(Looper.getMainLooper()).postDelayed(() -> start(c, target), wait); else start(c, target);
    }

    /** An alarm or timer that is set, ended or snoozed; not a page of the Clock app. Plain Java (unit-tested). */
    static boolean asksClock(String action) {
        return AlarmClock.ACTION_SET_ALARM.equals(action) || AlarmClock.ACTION_SET_TIMER.equals(action) || AlarmClock.ACTION_DISMISS_ALARM.equals(action)
                || AlarmClock.ACTION_DISMISS_TIMER.equals(action) || AlarmClock.ACTION_SNOOZE_ALARM.equals(action);
    }

    /** How long a request waits when the Clock app is free at that time. */
    static long pause(long now, long free) { return Math.max(0, Math.min(free - now, 10 * CLOCK_GAP_MS)); }

    private static void start(Context c, Intent target) {
        // RESET_TASK_IF_NEEDED only for "open app": for a search or link it would just bring the app's
        // old screen to the front and drop the search.
        target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | (Intent.ACTION_MAIN.equals(target.getAction()) ? Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED : 0));
        JarvisVoiceInteractionService vis = JarvisVoiceInteractionService.instance;
        if (vis != null) {
            Bundle b = new Bundle();
            b.putParcelable(EXTRA_TARGET, target);
            try { vis.showSession(b, 0); return; } catch (Exception ex) { ErrorLog.ignored("AppOpener.open", ex); }
        }
        try { c.startActivity(new Intent(c, LaunchActivity.class).putExtra(EXTRA_TARGET, target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK)); } // each its own: Android dropped a second one that came while the first was still opening
        catch (Exception ex) { ErrorLog.ignored("AppOpener.open", ex); }
    }
}
