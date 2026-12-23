package com.growthos.jarvis;

/**
 * Decides, for each 80 ms of sound, whether "Hey Jarvis" was said. Plain Java so the rules are unit-tested.
 *
 * <ul>
 *   <li>A model score at or above the user's threshold wakes Jarvis (or a trained-voice match of 1 or more).</li>
 *   <li>While Jarvis's own voice may still be in the mic ("echo"), only a clear score of {@link #ECHO_THRESHOLD} counts,
 *       so Jarvis doesn't wake itself after every reply.</li>
 *   <li>Two-stage wake: a softer score from {@link #CANDIDATE_THRESHOLD} up is only a candidate; the caller checks it
 *       with the speech engine and reports a match through {@link #confirmed(long)}. A clearly rising score is
 *       checked again sooner, so a check made halfway through the word doesn't hide its peak.</li>
 *   <li>After a wake, nothing fires again for {@link #COOLDOWN_MS}.</li>
 * </ul>
 * Used by the audio thread only (not thread-safe).
 */
final class WakeGate {
    enum Verdict { NONE, WAKE, CHECK }

    /** Default sensitivity of the built-in "Hey Jarvis" model. */
    static final float DEFAULT_THRESHOLD = 0.5f;
    /** While Jarvis's own sound may still be in the mic: on a Moto G31 it woke itself at 0.39-0.41 after every reply. */
    static final float ECHO_THRESHOLD = 0.75f;
    /** Inside a fast sentence the model often scores only 0.3-0.45; from here up the speech engine double-checks. */
    static final float CANDIDATE_THRESHOLD = 0.25f;
    /** At most one speech-engine check per this many ms (each takes 0.2-0.5 s of CPU). */
    static final long CANDIDATE_GAP_MS = 1500;
    /**
     * The score climbs over several chunks while "Jarvis" is said, so the first check (at 0.25) often runs before the
     * word is finished and the speech engine hears only "hey jar". A score this much higher than the one checked may
     * be checked again after {@link #RECHECK_MS}, so the peak of the same "Hey Jarvis" is not ignored. Each recheck
     * needs a further rise, so there are at most two or three before the score wakes Jarvis by itself.
     */
    static final float RECHECK_RISE = 0.1f;
    static final long RECHECK_MS = 240;
    /** No second wake within this time of the last one (or of the end of a command). */
    static final long COOLDOWN_MS = 2000;
    /**
     * After a "Hey Jarvis" that the voice ID or noisy place check turned away: people say it again at once, so the second
     * try must count. The caller also clears the engine's sound history, so the same words can't fire twice.
     */
    static final long TURNED_AWAY_MS = 500;

    private float threshold;
    /** False when the user trained another phrase: then only the personal voice match counts. */
    private final boolean useBase;
    private long lastTriggerAt = Long.MIN_VALUE / 2, lastCandidateAt = Long.MIN_VALUE / 2;
    private float lastCandidateScore;

    WakeGate(float threshold, boolean useBase) {
        this.threshold = threshold;
        this.useBase = useBase;
    }

    /** The owner changed the sensitivity while Jarvis listens. */
    void setThreshold(float t) { threshold = t; }

    /**
     * @param score    the wake model's score for this chunk (0-1)
     * @param match    trained-voice match (1 or more means "it's the owner saying the phrase"); 0 when not trained
     * @param echo     Jarvis's own voice may still be in the mic
     * @param canCheck a candidate may be checked now (fast listening is on and loaded, and Jarvis is waiting)
     */
    Verdict judge(float score, float match, boolean echo, long now, boolean canCheck) {
        boolean woke = (useBase && score >= (echo ? Math.max(threshold, ECHO_THRESHOLD) : threshold)) || match >= 1f;
        if (woke) {
            if (coolingDown(now)) return Verdict.NONE;
            lastTriggerAt = now;
            return Verdict.WAKE;
        }
        if (useBase && !echo && canCheck && score >= CANDIDATE_THRESHOLD
                && mayCheck(score, now) && !coolingDown(now)) {
            lastCandidateAt = now;
            lastCandidateScore = score;
            return Verdict.CHECK;
        }
        return Verdict.NONE;
    }

    private boolean mayCheck(float score, long now) {
        long since = now - lastCandidateAt;
        return since > CANDIDATE_GAP_MS || since >= RECHECK_MS && score >= lastCandidateScore + RECHECK_RISE;
    }

    /** The speech engine heard the name after a {@link Verdict#CHECK} made at {@code checkedAt}: that is the wake. */
    void confirmed(long checkedAt) { lastTriggerAt = checkedAt; }

    /** A command just ended: its own "Hey Jarvis" must not fire again straight away. */
    void quietFrom(long now) { lastTriggerAt = now; }

    /** The voice check refused this wake: nothing happened, so be ready for the next try soon. */
    void turnedAway(long now) { lastTriggerAt = now - COOLDOWN_MS + TURNED_AWAY_MS; }

    private boolean coolingDown(long now) { return now - lastTriggerAt < COOLDOWN_MS; }

    /** Sensitivity also loosens or tightens the trained-voice check. */
    static float personalLimit(float templateThreshold, float threshold) {
        return templateThreshold * (threshold <= 0.36f ? 1.25f : threshold >= 0.64f ? 0.85f : 1f);
    }

    /** Turns a template distance into a match value: 1 or more means a match; capped at 2. */
    static float match(float distance, float limit) {
        return distance <= 0 ? 2f : Math.min(2f, limit / distance);
    }
}
