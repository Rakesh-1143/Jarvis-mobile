package com.growthos.jarvis;

import java.util.Locale;

/**
 * Battery and loudness numbers for one minute of listening, logged once a minute (numbers only, no audio) so they
 * can be checked with "adb logcat -s JarvisWake". Audio thread only.
 */
final class MinuteStats {
    /** Chunks of 80 ms in a minute. */
    static final int CHUNKS_PER_MINUTE = 750;

    private long modelNanos, matchNanos;
    private int skipped;
    /** Loudness of the minute's chunks in 3 dB steps from -90 dBFS. */
    private final int[] db = new int[31];

    void reset() { modelNanos = matchNanos = 0; skipped = 0; java.util.Arrays.fill(db, 0); }

    void record(long modelNs, long matchNs, boolean skippedChunk, float dbfs) {
        modelNanos += modelNs;
        matchNanos += matchNs;
        if (skippedChunk) skipped++;
        db[Math.max(0, Math.min(db.length - 1, (int) ((dbfs + 90f) / 3f)))]++;
    }

    /** The loudness (dBFS, 3 dB steps) that {@code pct} percent of this minute's chunks were at or below. */
    int dbPercentile(int pct) {
        int total = 0;
        for (int c : db) total += c;
        int need = Math.max(1, total * pct / 100), seen = 0;
        for (int i = 0; i < db.length; i++) { seen += db[i]; if (seen >= need) return -90 + i * 3; }
        return 0;
    }

    /** The log line; {@code mt} holds the engine's mel, embedding and wake times and its late-embedding count. */
    String line(long[] mt, float backgroundDb) {
        double n = CHUNKS_PER_MINUTE;
        return String.format(Locale.US, "last minute: models %.1f ms (mel %.1f, embedding %.1f, wake %.1f) + voice check %.1f ms per 80 ms chunk, %d%% quiet chunks skipped, %d late embeddings, loudness p20 %d / p50 %d / p90 %d dBFS, background %.0f dBFS",
                modelNanos / 1e6 / n, mt[0] / 1e6 / n, mt[1] / 1e6 / n, mt[2] / 1e6 / n, matchNanos / 1e6 / n, skipped * 100 / CHUNKS_PER_MINUTE, mt[3],
                dbPercentile(20), dbPercentile(50), dbPercentile(90), backgroundDb);
    }
}
