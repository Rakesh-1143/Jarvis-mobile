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

    /** Started with the button, tile or assist gesture while "Hey Jarvis" is off: this long after each command, so "scroll down" can be said again. */
    static final long BUTTON_WINDOW_MS = 60_000L;
    /** A listen that lasted this long really listened (a quiet room, or a video talking); a shorter one failed at once. */
    static final long REAL_LISTEN_MS = 1500;
    /** With a video or music out loud: words are taken without "Hey Jarvis" this long after a command, with that sound lowered. */
    static final long LOUD_MS = 30_000L;

    private final long usualMs;
    private long windowMs;
    private volatile long until; // Written on the main thread, read by the audio thread too.
    /** Quiet listens in a row that heard nothing (to back off when the recognizer keeps failing at once). */
    private int misses;

    ActiveSession(long windowMs) { usualMs = windowMs; this.windowMs = windowMs; }

    /** "Hey Jarvis": open (or reopen) the window. */
    void start(long now) { start(now, usualMs); }

    /** The same with another window: {@link #BUTTON_WINDOW_MS}. */
    void start(long now, long window) { windowMs = window; until = now + windowMs; misses = 0; }

    /** A command was heard: the window starts again from now. */
    void touch(long now) { if (active(now)) { until = now + windowMs; misses = 0; } }

    /** "Stop Jarvis", turning Jarvis off, or a phone call. */
    void end() { until = 0; misses = 0; }

    boolean active(long now) { return until > now; }

    /** How long ago Jarvis was woken or got its last command. */
    long quietFor(long now) { return active(now) ? windowMs - (until - now) : 0; }

    long remainingMs(long now) { return Math.max(0, until - now); }

    /** Whole minutes left, rounded up (for "Active for 9 more minutes"). */
    int minutesLeft(long now) { return (int) ((remainingMs(now) + 59_999) / 60_000); }

    /**
     * The same for a listen that lasted this long. After a real one Jarvis listens again at once: the pauses below grew to
     * five seconds, and a "scroll down" said in one of them was never heard.
     */
    long missed(long listenedMs) {
        if (listenedMs < REAL_LISTEN_MS) return missed();
        misses = 0;
        return 150;
    }

    /** Records a quiet listen that heard nothing; returns how long to wait before listening again. */
    long missed() {
        misses++;
        // The first few misses are just silence (the recognizer timed out): listen again at once.
        // Many in a row usually means the recognizer fails instantly, so slow down to save battery.
        if (misses <= 3) return 150;
        return Math.min(5000, 500L * (misses - 3));
    }

    /** Words no rule knows go to the online AI: a sentence, or a shorter phrase that sounds like a request ("go previous") or names a button on the screen ("new chat"). */
    static boolean forTheAi(String heard) { return worthAnswering(heard, false) || RequestWords.action(heard) || OnScreen.tap(heard, true) != null; }

    /**
     * In conversation mode the mic also hears TV and other people. A short sentence that is not a known command
     * ("yeah", "okay so") is ignored instead of being answered.
     */
    static boolean worthAnswering(String heard, boolean knownCommand) {
        if (knownCommand) return true;
        if (heard == null) return false;
        String t = heard.trim();
        return !t.isEmpty() && Pattern.of("\\s+").split(t).length >= MIN_WORDS_FOR_BRAIN;
    }
}
