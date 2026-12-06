package com.growthos.jarvis;

/**
 * Conversation mode: after "Hey Jarvis", Jarvis keeps taking commands without the wake word until the window
 * runs out or the user says "Stop Jarvis". Every command restarts the window.
 *
 * Times are SystemClock.elapsedRealtime() values passed in by the caller, so this is plain Java and unit-tested.
 * Not thread-safe: used on the service's main thread only.
 */
final class ActiveSession {
    /** How long Jarvis stays active after the last wake or command. */
    static final long DEFAULT_WINDOW_MS = 10 * 60 * 1000L;
    /** A short utterance heard in conversation mode that matches no command is ignored, not sent to the brain. */
    static final int MIN_WORDS_FOR_BRAIN = 3;

    private final long windowMs;
    private volatile long until; // Written on the main thread, read by the audio thread too.
    /** Quiet listens in a row that heard nothing (to back off when the recognizer keeps failing at once). */
    private int misses;

    ActiveSession(long windowMs) { this.windowMs = windowMs; }

    /** "Hey Jarvis": open (or reopen) the window. */
    void start(long now) { until = now + windowMs; misses = 0; }

    /** A command was heard: the window starts again from now. */
    void touch(long now) { if (active(now)) { until = now + windowMs; misses = 0; } }

    /** "Stop Jarvis", turning Jarvis off, or a phone call. */
    void end() { until = 0; misses = 0; }

    boolean active(long now) { return until > now; }

    long remainingMs(long now) { return Math.max(0, until - now); }

    /** Whole minutes left, rounded up (for "Active for 9 more minutes"). */
    int minutesLeft(long now) { return (int) ((remainingMs(now) + 59_999) / 60_000); }

    /** Records a quiet listen that heard nothing; returns how long to wait before listening again. */
    long missed() {
        misses++;
        // The first few misses are just silence (the recognizer timed out): listen again at once.
        // Many in a row usually means the recognizer fails instantly, so slow down to save battery.
        if (misses <= 3) return 150;
        return Math.min(5000, 500L * (misses - 3));
    }

    /**
     * In conversation mode the mic also hears TV and other people. A short sentence that is not a known command
     * ("yeah", "okay so") is ignored instead of being answered.
     */
    static boolean worthAnswering(String heard, boolean knownCommand) {
        if (knownCommand) return true;
        if (heard == null) return false;
        String t = heard.trim();
        return !t.isEmpty() && t.split("\\s+").length >= MIN_WORDS_FOR_BRAIN;
    }
}
