package com.growthos.jarvis;

import android.os.SystemClock;
import android.widget.Toast;

/**
 * When another app holds the microphone (a phone call, a Claude voice call, a video call, a recorder), "Talk to Jarvis",
 * the assist gesture or "Hey Jarvis" used to fail without a word. Now Jarvis says why: a toast always, and the spoken
 * line only when no call is on (in a call it would talk into the call). Decisions are plain Java (unit-tested).
 */
final class MicBusy {
    private MicBusy() { }

    static final String SAY = "Boss, the microphone is busy with another app. Please end the call and try again.";
    static final long TOAST_GAP_MS = 20_000L;
    private static long lastToast = -TOAST_GAP_MS;

    /**
     * Before listening: is the mic out of Jarvis's reach? silenced = Android gives Jarvis's own recording only silence
     * (another app took the mic). In a call only fast listening with Jarvis control on can hear (see ListenPolicy).
     */
    static boolean atStart(int audioMode, boolean silenced, boolean fastOn, boolean controlOn) {
        return silenced || ListenPolicy.inCall(audioMode) && !(fastOn && controlOn);
    }

    /**
     * The "Jarvis hears only silence" flag counts only while Jarvis is waiting and its own recording runs: it is checked
     * by that recording, so after a pause or a stop it still holds whatever it was then (a call long over).
     */
    static boolean silencedNow(boolean waiting, boolean recording, boolean silenced) { return waiting && recording && silenced; }

    /** A recognizer error that means another app has the mic (a client error counts only while a call is on). */
    static boolean busyError(int e, int audioMode) {
        return e == ListenRecovery.ERROR_RECOGNIZER_BUSY || e == ListenRecovery.ERROR_AUDIO
                || e == ListenRecovery.ERROR_CLIENT && ListenPolicy.inCall(audioMode);
    }

    /** Say it aloud too? Not in a call: the words would go into the call. */
    static boolean speak(int audioMode) { return !ListenPolicy.inCall(audioMode); }

    /** At most one toast per {@link #TOAST_GAP_MS} (a clock that went back allows it). */
    static boolean toastDue(long last, long now) { return now - last >= TOAST_GAP_MS || now < last; }

    /** Main thread: the toast, then the spoken line when no call is on; then runs next (may be null). */
    static void tell(WakeWordService s, Runnable next) {
        toast(s);
        Interpreter.taken(); // its screen may be waiting for the microphone
        s.remember("", "microphone busy with another app");
        if (speak(s.audioMode())) s.say(SAY, next);
        else if (next != null) next.run();
    }

    /** Main thread: only the toast (rate-limited). */
    static void toast(WakeWordService s) {
        long now = SystemClock.elapsedRealtime();
        synchronized (MicBusy.class) {
            if (!toastDue(lastToast, now)) return;
            lastToast = now;
        }
        try { Toast.makeText(s, SAY, Toast.LENGTH_LONG).show(); } catch (RuntimeException e) { ErrorLog.ignored("MicBusy.toast", e); }
    }
}
