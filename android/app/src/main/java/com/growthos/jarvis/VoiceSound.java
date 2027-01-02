package com.growthos.jarvis;

/**
 * The last touch to what the voice engine makes. It begins and ends every sentence with about half a second of silence, and
 * some voices are quieter than others: here the silence goes, all voices get the same loudness (clear on a phone's small
 * speaker), and the numbers become 16-bit sound. Plain Java (VoicesTest).
 */
final class VoiceSound {
    private VoiceSound() { }

    private static final int RATE = VoiceModel.RATE, FRAME = RATE / 100;
    /** How loud speech is on average (0 to 1), and the most a quiet voice is raised. */
    static final float LOUD = 0.13f;
    private static final float MOST = 4f;
    /** Above this a peak is bent instead of cut off. */
    private static final float BEND = 0.75f;
    /** Kept around the speech, in hundredths of a second: soft sounds such as "h" and "s" are quieter than the rest. */
    private static final int BEFORE = 5, AFTER = 12;

    static short[] finished(float[] s) {
        int frames = s.length / FRAME;
        float[] e = new float[frames];
        float top = 0;
        for (int i = 0; i < frames; i++) {
            double sum = 0;
            for (int k = i * FRAME; k < (i + 1) * FRAME; k++) sum += s[k] * s[k];
            e[i] = (float) Math.sqrt(sum / FRAME);
            top = Math.max(top, e[i]);
        }
        if (top < 1e-4f) return new short[FRAME];
        float floor = Math.max(0.002f, top * 0.02f);
        int first = 0, last = frames - 1, spoken = 0;
        while (e[first] < floor) first++;
        while (e[last] < floor) last--;
        double sum = 0;
        for (int i = first; i <= last; i++) if (e[i] >= top * 0.1f) { sum += e[i] * e[i]; spoken++; }
        float gain = Math.min(MOST, LOUD / (float) Math.sqrt(sum / spoken));
        int from = Math.max(0, first - BEFORE) * FRAME, to = Math.min(s.length, (last + 1 + AFTER) * FRAME), fade = FRAME / 2;
        short[] out = new short[to - from];
        for (int i = 0; i < out.length; i++) {
            out[i] = sample(s[from + i] * gain * Math.min(1f, Math.min(i + 1, out.length - i) / (float) fade));
        }
        return out;
    }

    /** One sample as 16-bit sound; the top of a loud one is bent, not cut off. */
    static short sample(float x) {
        float a = Math.abs(x);
        if (a > BEND) x = Math.signum(x) * (BEND + (1 - BEND) * (float) Math.tanh((a - BEND) / (1 - BEND)));
        return (short) Math.round(x * 32767f);
    }

    /** The silence between these words and the next ones: a breath after a sentence, a moment after a comma. */
    static short[] pause(String words) {
        char end = words.isEmpty() ? ' ' : words.charAt(words.length() - 1);
        int ms = ".!?…।".indexOf(end) >= 0 ? 260 : ",;:".indexOf(end) >= 0 ? 90 : 40;
        return new short[RATE * ms / 1000];
    }
}
