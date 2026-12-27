package com.growthos.jarvis;

/**
 * How loud sound is in each of twelve parts of the voice's range, from 190 Hz to 7 kHz. Two voices at once are rarely loud
 * in the same parts at the same moment, so this tells them apart where loudness alone can't. Plain Java, unit-tested.
 */
final class SoundBands {
    static final int COUNT = 12;
    /** One look takes 16 ms of 16 kHz sound. */
    static final int LOOK = 256;
    static final float NONE = -120f;
    /** Where the parts begin and end, in steps of 62.5 Hz. */
    private static final int[] EDGES = {3, 5, 8, 11, 15, 19, 25, 32, 41, 53, 68, 87, 112};

    private static final double[] COS = new double[LOOK / 2], SIN = new double[LOOK / 2], WINDOW = new double[LOOK];
    static {
        for (int i = 0; i < LOOK / 2; i++) { COS[i] = Math.cos(2 * Math.PI * i / LOOK); SIN[i] = Math.sin(2 * Math.PI * i / LOOK); }
        for (int i = 0; i < LOOK; i++) WINDOW[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * (i + 0.5) / LOOK);
    }

    private SoundBands() { }

    /** The loudness of each part in dB, over all whole looks in the sound. */
    static float[] of(short[] pcm) {
        double[] sum = new double[COUNT];
        int looks = pcm.length / LOOK;
        double[] re = new double[LOOK], im = new double[LOOK];
        for (int n = 0; n < looks; n++) {
            for (int i = 0; i < LOOK; i++) { re[i] = pcm[n * LOOK + i] * WINDOW[i]; im[i] = 0; }
            transform(re, im);
            for (int b = 0; b < COUNT; b++) for (int k = EDGES[b]; k < EDGES[b + 1]; k++) sum[b] += re[k] * re[k] + im[k] * im[k];
        }
        float[] db = new float[COUNT];
        double full = 32768.0 * LOOK / 4; // a full-scale tone is 0 dB
        for (int b = 0; b < COUNT; b++) db[b] = (float) Math.max(NONE, 10 * Math.log10(sum[b] / Math.max(1, looks) / (full * full) + 1e-12));
        return db;
    }

    /** The parts of 24 kHz, 16-bit little-endian sound (Jarvis's voice in real-time talk). */
    static float[] of24k(byte[] pcm, int from, int to) {
        short[] at16k = new short[(to - from) / 3];
        for (int i = 0; i < at16k.length; i++) {
            int half = i * 3, k = from + half / 2 * 2; // every sample and a half
            int a = (short) (pcm[k] & 255 | pcm[k + 1] << 8), b = k + 3 < to ? (short) (pcm[k + 2] & 255 | pcm[k + 3] << 8) : a;
            at16k[i] = (short) ((half & 1) == 0 ? a : (a + b) / 2);
        }
        return of(at16k);
    }

    /** The usual fast Fourier transform, in place. */
    private static void transform(double[] re, double[] im) {
        for (int i = 1, j = 0; i < LOOK; i++) {
            int bit = LOOK >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) { double t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t; }
        }
        for (int len = 2; len <= LOOK; len <<= 1) {
            int step = LOOK / len;
            for (int i = 0; i < LOOK; i += len) for (int k = 0; k < len / 2; k++) {
                double c = COS[k * step], s = -SIN[k * step];
                int a = i + k, b = a + len / 2;
                double x = re[b] * c - im[b] * s, y = re[b] * s + im[b] * c;
                re[b] = re[a] - x; im[b] = im[a] - y;
                re[a] += x; im[a] += y;
            }
        }
    }
}
