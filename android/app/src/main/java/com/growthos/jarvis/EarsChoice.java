package com.growthos.jarvis;

/**
 * Which ears hear a command when fast listening (the small on-phone engine) is installed: the phone's own recognizer
 * (Google, Indian English, five guesses) or fast listening (one guess, trained on American read-aloud books).
 *
 * Measured on 50 Jarvis commands in synthetic Indian-English voices, fast listening got none fully right, and it can't
 * hear Hindi or Telugu words at all. So the phone's recognizer hears commands, and fast listening only takes over where
 * the phone's recognizer can't work: in a call (Android gives it silence), with voice ID on (it doesn't share its sound,
 * so the voice couldn't be checked), and for a while after it failed. The owner can still choose fast listening for
 * every command in Jarvis setup. Plain Java, unit-tested.
 */
final class EarsChoice {
    private EarsChoice() { }

    /** Setting: fast listening hears every command (off by default). */
    static final String KEY_ALWAYS_FAST = "fast_ears_always";
    /** After the phone's recognizer failed, fast listening is used this long before the phone's one is tried again. */
    static final long FAILED_MS = 10 * 60_000L;

    /** What went wrong with the phone's recognizer last. */
    enum Failure { NONE, NO_INTERNET, DID_NOT_START }

    /** failedAgoMs = how long ago the failure was; online = the phone has internet now. */
    static boolean fast(boolean alwaysFast, boolean inCall, boolean voiceId, Failure failure, long failedAgoMs, boolean online) {
        if (alwaysFast || inCall || voiceId) return true;
        if (failure == Failure.NONE || failedAgoMs < 0 || failedAgoMs >= FAILED_MS) return false;
        return failure == Failure.DID_NOT_START || !online; // the internet is back: use the phone's recognizer again
    }
}
