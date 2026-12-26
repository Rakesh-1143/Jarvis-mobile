package com.growthos.jarvis;

/**
 * A closer look at a near-miss "Hey Jarvis". Plain Java so the rule is unit-tested; {@link WakeWordEngine} does the sums.
 *
 * The wake model is asked once every 80 ms, but its score peaks for only about 20-40 ms. In noise the peak often falls
 * between two looks, so a clear "Hey Jarvis" scored 0.2-0.4 at both and was missed. When a chunk's score (or the one
 * before it) is at least {@link #LOOK_FROM}, the model is also asked at the seven 10 ms steps in between. Such an
 * in-between peak counts only when two neighbouring steps both reach {@link #MARGIN} above the wake threshold (0.8 at
 * the default 0.5), so a lone spike never wakes Jarvis.
 *
 * Measured with a copy of the engine on synthetic espeak-ng clips (78 saying "hey Jarvis", 10 kinds of noise): woke at
 * 5 dB signal-to-noise 270 of 780 times instead of 255, at 10 dB 409 instead of 392, clean 54 of 78 instead of 53. No
 * new false wake on 113 clips of speech without the name (clean and in every noise at 20, 10, 5 and 0 dB), 30 s of
 * each noise, or 100 minutes of that speech back to back in noise. A margin of 0.25 let one "hey darling" through.
 *
 * The look comes one chunk late, and not at all when that next chunk wakes Jarvis by itself. A first look takes 112 model
 * runs, and a clear "Hey Jarvis" often scores 0.1-0.7 one chunk before it wakes him. Looking at once, 14 of 77 clean and
 * 103 of 348 noisy (10 dB) wakes were answered 0.2-0.5 s later on a phone 3.5 times slower than the test computer. One
 * chunk late, the same clips wake him, no clean one waits, and only those that need the look itself take longer.
 *
 * There is no look right after a wake either (wakeAt 0). The falling score asked for one after 64 of 77 clean wakes, and
 * the speech engine that hears the command had to wait for the microphone until it was done.
 */
final class CloseLook {
    private CloseLook() { }

    /** Look closer when this chunk's or the previous chunk's score is at least this (speech without the name stays near 0). */
    static final float LOOK_FROM = 0.1f;
    /** An in-between peak must reach the wake threshold plus this, at two neighbouring 10 ms steps. */
    static final float MARGIN = 0.3f;
    /** In-between steps per 80 ms chunk (the model's features come every 8 mel frames of 10 ms). */
    static final int STEPS = 7;

    /** True when the steps between the previous chunk and this one are worth a look. */
    static boolean wanted(float score, float previous) {
        // A score this high already wakes Jarvis at any sensitivity a closer look could add to.
        return score < 1f - MARGIN && (score >= LOOK_FROM || previous >= LOOK_FROM);
    }

    /**
     * True when the steps between the chunk before the previous one and the previous one are worth a look now. Not when
     * this chunk reaches wakeAt (the score that wakes Jarvis; 0 when nothing more can wake him): then he answers at once.
     */
    static boolean wanted(float score, float wakeAt, float previous, float before) { return score < wakeAt && wanted(previous, before); }

    /**
     * The score to use for this chunk: the higher of its own score and the best in-between peak, lowered by
     * {@link #MARGIN} so it is compared with the usual threshold.
     *
     * @param previous the previous chunk's own score (10 ms steps: 80 ms before this chunk's)
     * @param between  the {@link #STEPS} scores between them, oldest first
     * @param score    this chunk's own score
     */
    static float score(float previous, float[] between, float score) {
        float before = previous, best = 0f;
        for (int i = 0; i <= between.length; i++) {
            float now = i < between.length ? between[i] : score;
            best = Math.max(best, Math.min(before, now));
            before = now;
        }
        return Math.max(score, best - MARGIN);
    }
}
