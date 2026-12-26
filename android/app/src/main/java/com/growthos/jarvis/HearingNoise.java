package com.growthos.jarvis;

import java.util.Random;

/**
 * Hearing test: loudness, noise and trimming for test clips. Plain Java (unit-tested).
 *
 * The signal-to-noise ratio is measured on the speech itself, not on the quiet before and after it: the speech level
 * is the RMS of the 10 ms frames within 30 dB of the loudest frame, so padding a clip with silence doesn't change it.
 */
final class HearingNoise {
    private HearingNoise() { }

    private static final int FRAME = 160; // 10 ms at 16 kHz

    static double rms(short[] x) {
        if (x.length == 0) return 0;
        double s = 0;
        for (short v : x) s += (double) v * v;
        return Math.sqrt(s / x.length);
    }

    /** RMS of the speech part: frames no more than 30 dB below the loudest one. */
    static double speechRms(short[] x) {
        int n = x.length / FRAME;
        if (n == 0) return rms(x);
        double[] e = new double[n];
        double max = 0;
        for (int f = 0; f < n; f++) {
            double s = 0;
            for (int i = f * FRAME; i < (f + 1) * FRAME; i++) s += (double) x[i] * x[i];
            e[f] = s / FRAME;
            max = Math.max(max, e[f]);
        }
        if (max == 0) return 0;
        double sum = 0;
        int kept = 0;
        for (double v : e) if (v >= max * 1e-3) { sum += v; kept++; }
        return Math.sqrt(sum / kept);
    }

    /** Speech with noise added (looped when shorter) so that speech is snrDb louder than the noise. */
    static short[] mix(short[] speech, short[] noise, double snrDb) {
        short[] out = new short[speech.length];
        double pn = rms(noise), ps = speechRms(speech);
        if (pn == 0 || noise.length == 0) { System.arraycopy(speech, 0, out, 0, speech.length); return out; }
        double gain = ps / (pn * Math.pow(10, snrDb / 20));
        for (int i = 0; i < speech.length; i++) out[i] = clip(speech[i] + gain * noise[i % noise.length]);
        return out;
    }

    /** Measured SNR in dB of a mix, given the clean speech (for tests and the log). */
    static double snr(short[] clean, short[] mixed) {
        short[] diff = new short[Math.min(clean.length, mixed.length)];
        for (int i = 0; i < diff.length; i++) diff[i] = clip(mixed[i] - clean[i]);
        double n = rms(diff);
        return n == 0 ? Double.POSITIVE_INFINITY : 20 * Math.log10(speechRms(clean) / n);
    }

    /** Pink-ish noise (white noise through a gentle low-pass, like a fan or a room), the same for the same seed. */
    static short[] roomNoise(int samples, long seed) {
        Random r = new Random(seed);
        short[] out = new short[samples];
        double lp = 0;
        for (int i = 0; i < samples; i++) {
            lp = 0.9 * lp + 0.1 * r.nextGaussian();
            out[i] = clip(lp * 8000 + r.nextGaussian() * 300);
        }
        return out;
    }

    /** The clip without the quiet before and after the speech, keeping pad samples of margin on each side. */
    static short[] trim(short[] x, int pad) {
        int n = x.length / FRAME;
        if (n == 0) return x;
        double loud = 0;
        double[] e = new double[n];
        for (int f = 0; f < n; f++) {
            double s = 0;
            for (int i = f * FRAME; i < (f + 1) * FRAME; i++) s += (double) x[i] * x[i];
            e[f] = Math.sqrt(s / FRAME);
            loud = Math.max(loud, e[f]);
        }
        double gate = Math.max(loud * 0.05, 200); // about -26 dB under the loudest frame, never below room hum
        int first = -1, last = -1;
        for (int f = 0; f < n; f++) if (e[f] >= gate) { if (first < 0) first = f; last = f; }
        if (first < 0) return x;
        int from = Math.max(0, first * FRAME - pad), to = Math.min(x.length, (last + 1) * FRAME + pad);
        short[] out = new short[to - from];
        System.arraycopy(x, from, out, 0, out.length);
        return out;
    }

    /** True when the clip has something louder than room hum (a recording where nothing was said is skipped). */
    static boolean hasSpeech(short[] x) { return speechRms(x) > 300; }

    static short clip(double v) { return (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(v))); }
}
