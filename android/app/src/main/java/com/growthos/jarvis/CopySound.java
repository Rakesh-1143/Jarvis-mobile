package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Sound for the copied voice ({@link CopyModel}): a recording becomes the few seconds the engine learns a voice from, and what the
 * engine says becomes what is heard. Samples are floats from -1 to 1. Plain Java (CopyVoiceTest).
 */
final class CopySound {
    private CopySound() { }

    private static final int RATE = CopyModel.RATE, FRAME = RATE / 50;

    // ---- A recording ----

    /** Lengths of a part to learn from, in seconds. Longer ones sound less like their owner and make the engine drop words. */
    private static final float SHORTEST = 3.2f, BEST = 4.2f, LONGEST = 5.4f;
    /** With fewer parts than this the best of them is often not a good one. */
    private static final int ENOUGH = 5;
    /** The engine hears voices best at this loudness. */
    private static final float LEVEL = 0.05f;

    /** How loud each 20 ms are, in decibels. */
    private static float[] loudness(float[] s) {
        float[] out = new float[s.length / FRAME];
        for (int i = 0; i < out.length; i++) out[i] = loud(s, i * FRAME, FRAME);
        return out;
    }

    private static float loud(float[] s, int from, int n) {
        double sum = 1e-10;
        for (int k = from; k < from + n; k++) sum += s[k] * s[k];
        return (float) (10 * Math.log10(sum / n));
    }

    /**
     * Parts of a recording (24 kHz) that are worth trying as the example of a voice: 3 to 5 seconds of speech each, from one pause to
     * another, so that no word is cut, or from one quiet moment to another when there are few pauses. At most this many, spread over
     * the recording; none when there is too little speech in it.
     */
    static List<float[]> parts(float[] s, int most) {
        float[] loud = loudness(s), sorted = loud.clone();
        Arrays.sort(sorted);
        if (sorted.length < SHORTEST * 50) return new ArrayList<>();
        float top = sorted[sorted.length * 95 / 100], quiet = top - 26;
        boolean[] speech = new boolean[loud.length];
        for (int i = 0; i < loud.length; i++) speech[i] = loud[i] > quiet;
        // Where a part may begin or end: in the middle of each pause of at least 0.1 s, and at both ends of the recording.
        List<Integer> cuts = new ArrayList<>();
        for (int i = 0; i < loud.length; ) {
            int from = i;
            while (i < loud.length && !speech[i]) i++;
            if (i - from >= 5 || from == 0 || i == loud.length) cuts.add(from == 0 ? Math.max(0, i - 4) : i == loud.length ? Math.min(from + 4, loud.length) : (from + i) / 2);
            while (i < loud.length && speech[i]) i++;
            if (i == loud.length) cuts.add(i);
        }
        List<float[]> out = parts(s, loud, speech, cuts, most);
        return out.size() < ENOUGH ? parts(s, loud, speech, more(loud, cuts), most) : out;
    }

    /** For somebody who hardly pauses: between two pauses also the quietest moments, about one in a second. */
    private static List<Integer> more(float[] loud, List<Integer> cuts) {
        List<Integer> out = new ArrayList<>();
        for (int k = 0; k < cuts.size(); k++) {
            int at = cuts.get(k), end = k + 1 < cuts.size() ? cuts.get(k + 1) : at;
            out.add(at);
            while (end - at > 75) { // 1.5 s without one
                int low = at + 35;
                for (int i = low; i < at + 60; i++) if (loud[i] < loud[low]) low = i;
                out.add(at = low);
            }
        }
        return out;
    }

    private static List<float[]> parts(float[] s, float[] loud, boolean[] speech, List<Integer> cuts, int most) {
        List<float[]> found = new ArrayList<>(); // begin, end, how good
        for (int a = 0; a < cuts.size(); a++) {
            float[] best = null;
            for (int b = a + 1; b < cuts.size(); b++) {
                int from = cuts.get(a), to = cuts.get(b);
                float seconds = (to - from) / 50f;
                if (seconds < SHORTEST || seconds > LONGEST) continue;
                float[] p = {from, to, worth(s, loud, speech, from, to) - Math.abs(seconds - BEST) * 0.1f};
                if (best == null || p[2] > best[2]) best = p;
            }
            if (best == null && cuts.get(a) + SHORTEST * 50 < loud.length) { // no pause in time: it ends at the quietest moment
                int from = cuts.get(a), to = from + (int) (SHORTEST * 50);
                for (int i = to; i < Math.min(loud.length, from + (int) (LONGEST * 50)); i++) if (loud[i] < loud[Math.min(to, loud.length - 1)]) to = i;
                best = new float[]{from, to, worth(s, loud, speech, from, to) - 0.3f};
            }
            if (best != null && best[2] > 0) found.add(best);
        }
        found.sort(Comparator.comparingDouble(p -> -p[2]));
        List<float[]> out = new ArrayList<>(), taken = new ArrayList<>();
        for (int pass = 0; pass < 2; pass++) for (float[] p : found) { // first those that hardly overlap, then the others
            if (out.size() == most || taken.contains(p)) continue;
            boolean free = true;
            for (float[] q : taken) if (Math.min(p[1], q[1]) - Math.max(p[0], q[0]) > (pass == 0 ? 0.3f : 0.75f) * (p[1] - p[0])) free = false;
            if (!free) continue;
            taken.add(p);
            out.add(Arrays.copyOfRange(s, (int) p[0] * FRAME, Math.min(s.length, (int) p[1] * FRAME)));
        }
        return out;
    }

    /** How good a part is: much speech in it, clearly above the noise, and not so loud that it was cut off. 0 or less = no good. */
    private static float worth(float[] s, float[] loud, boolean[] speech, int from, int to) {
        int said = 0, cut = 0;
        for (int i = from; i < to; i++) if (speech[i]) said++;
        for (int i = from * FRAME; i < Math.min(s.length, to * FRAME); i++) if (Math.abs(s[i]) > 0.985f) cut++;
        float share = said / (float) (to - from);
        return share < 0.55f ? 0 : share - 200f * cut / ((to - from) * FRAME);
    }

    /** Hears when somebody who reads a sentence aloud is done: after enough speech it is quiet for a moment. */
    static final class Turn {
        private static final int QUIET = 60; // 1.2 s
        private final int rate, frame;
        private float[] all = new float[0], loud = new float[0];
        private int n;

        /** rate = samples in a second of what comes. */
        Turn(int rate) { this.rate = rate; frame = rate / 50; }

        /** More of what the microphone hears. True when the sentence is over. */
        boolean more(short[] s, int count) {
            if (n + count > all.length) all = Arrays.copyOf(all, Math.max(2 * all.length, n + count + 5 * rate));
            for (int i = 0; i < count; i++) all[n++] = s[i] / 32768f;
            int known = loud.length;
            loud = Arrays.copyOf(loud, n / frame);
            for (int i = known; i < loud.length; i++) loud[i] = loud(all, i * frame, frame);
            float limit = limit();
            int late = 0;
            for (int i = Math.max(0, loud.length - QUIET); i < loud.length; i++) if (loud[i] > limit) late++;
            return late <= 3 && speech() > 1.5f;
        }

        private float at(int percent) { float[] x = loud.clone(); Arrays.sort(x); return x.length == 0 ? -100 : x[Math.min(x.length - 1, x.length * percent / 100)]; }

        /** What is louder than this is speech: above the noise of the room, and not far below the loudest. */
        private float limit() { return Math.max(at(10) + 10, at(98) - 26); }

        /** Seconds of speech in it. */
        float speech() { float limit = limit(); int k = 0; for (float l : loud) if (l > limit) k++; return k / 50f; }

        /** How much louder the speech is than the room, in decibels. */
        float clear() { return at(95) - at(10); }

        /** It was too loud for the microphone. */
        boolean harsh() { int k = 0; for (int i = 0; i < n; i++) if (Math.abs(all[i]) > 0.985f) k++; return k > n / 500; }

        /** The sentence at 24 kHz, with a short silence before and after it. */
        float[] sound() {
            float limit = limit();
            int from = 0, to = loud.length;
            while (from < to && loud[from] <= limit) from++;
            while (to > from && loud[to - 1] <= limit) to--;
            return resampled(Arrays.copyOfRange(all, Math.max(0, from - 8) * frame, Math.min(n, (to + 10) * frame)), rate, RATE);
        }
    }

    /** A part as the engine wants it: its loudness, no silence behind it but a tenth of a second, and a whole number of steps. */
    static float[] example(float[] s) {
        double sum = 1e-12;
        for (float x : s) sum += x * x;
        float gain = LEVEL / (float) Math.sqrt(sum / s.length), top = -200;
        float[] loud = loudness(s);
        for (float l : loud) top = Math.max(top, l);
        int end = loud.length;
        while (end > 1 && loud[end - 1] <= top - 35) end--;
        int n = end * FRAME, steps = (n + CopyModel.STEP + CopyModel.STEP - 1) / CopyModel.STEP;
        float[] out = new float[steps * CopyModel.STEP];
        for (int i = 0; i < n; i++) out[i] = s[i] * gain * Math.min(1f, (n - 1 - i) / (FRAME - 1f));
        return out;
    }

    /** How loud the speech in it is on average; silence does not count. */
    static float level(float[] s) {
        float[] loud = loudness(s);
        float top = -200;
        for (float l : loud) top = Math.max(top, l);
        double sum = 0;
        int n = 0;
        for (float l : loud) if (l > top - 20) { sum += Math.pow(10, l / 10); n++; }
        return n == 0 ? 0 : (float) Math.sqrt(sum / n);
    }

    static short[] pcm(float[] s) { short[] out = new short[s.length]; for (int i = 0; i < s.length; i++) out[i] = (short) Math.round(Math.max(-1f, Math.min(1f, s[i])) * 32767f); return out; }

    static float[] join(List<float[]> parts) {
        int n = 0;
        for (float[] p : parts) n += p.length;
        float[] out = new float[n];
        n = 0;
        for (float[] p : parts) { System.arraycopy(p, 0, out, n, p.length); n += p.length; }
        return out;
    }

    static float[] resampled(float[] s, int from, int to) { return from == to ? s : new Rate(from, to).more(s, true); }

    /** Sound of one rate as sound of another, piece by piece (a windowed sinc filter; nothing above half of the lower rate stays). */
    static final class Rate {
        private final int up, down, half;
        private final float[] filter;
        private float[] held;
        private long next; // the next sample to make, in steps of 1/up of a sample, from the first one held

        Rate(int from, int to) {
            int a = from, b = to;
            while (b != 0) { int r = a % b; a = b; b = r; }
            up = to / a;
            down = from / a;
            double band = Math.min(1, to / (double) from);
            half = (int) Math.ceil(16 / band);
            filter = new float[up * 2 * half];
            for (int p = 0; p < up; p++) for (int k = 0; k < 2 * half; k++) {
                double x = k - half + 1 - p / (double) up, y = Math.PI * x * band * 0.96, w = Math.abs(x) >= half ? 0 : 0.5 + 0.5 * Math.cos(Math.PI * x / half);
                filter[p * 2 * half + k] = (float) ((Math.abs(y) < 1e-9 ? 1 : Math.sin(y) / y) * w * band * 0.96);
            }
            held = new float[half];
            next = (long) half * up;
        }

        float[] more(float[] in, boolean last) {
            float[] s = Arrays.copyOf(held, held.length + in.length + (last ? half : 0));
            System.arraycopy(in, 0, s, held.length, in.length);
            int n = Math.max(0, (int) Math.ceil(((long) (s.length - half) * up - next) / (double) down));
            float[] out = new float[n];
            for (int i = 0; i < n; i++, next += down) {
                int at = (int) (next / up) - half + 1, p = (int) (next % up) * 2 * half;
                float sum = 0;
                for (int k = 0; k < 2 * half; k++) sum += s[at + k] * filter[p + k];
                out[i] = sum;
            }
            int drop = Math.max(0, Math.min(s.length, (int) (next / up) - half + 1));
            held = Arrays.copyOfRange(s, drop, s.length);
            next -= (long) drop * up;
            return out;
        }
    }

    // ---- What is heard ----

    /**
     * What the engine says, piece by piece, as the sound that is played: no silence before the first word, a third of a second at most
     * in a pause (the voice takes its time at a comma) and after the last one, as clear as the recording and as loud as Jarvis's
     * other voices, as fast as the owner wants it, at the rate of {@link VoiceModel}.
     */
    static final class Heard {
        private static final int TEN = RATE / 100, BEFORE = 5, AFTER = 12, PAUSE = 20;
        private final float gain;
        private final boolean dull;
        private final Tempo tempo;
        private final Rate rate = new Rate(RATE, VoiceModel.RATE);
        private final List<float[]> waiting = new ArrayList<>(); // quiet moments: only heard if more is said
        private float[] rest = new float[0];
        private boolean begun;
        private int quiet; // moments of this pause that are heard already
        private float one, two;

        /** level = how loud the voice speaks by itself ({@link #level}); speed 1 = as it does; dull = it comes from the public sound network ({@link #clear}). */
        Heard(float level, float speed, boolean dull) {
            this.dull = dull;
            gain = level <= 0 ? 1 : Math.min(8f, VoiceSound.LOUD / level);
            tempo = Math.abs(speed - 1) < 0.02f ? null : new Tempo(speed);
        }

        /**
         * The engine makes every voice a little dull: sounds above 2,500 Hz come out of its sound network 3 to 7 dB softer than they went in
         * (measured with six voices). This gives 6 dB of it back (a "high shelf" at 2,800 Hz), which brings its colour closest to the recording.
         * A sound network made for the owner's voice ({@link CopyFile}) has learned that colour itself.
         */
        private float clear(float x) {
            if (!dull) return x;
            float y = 1.645343f * x + one;
            one = 0.742059f * y - 1.674727f * x + two;
            two = 0.419482f * x - 0.132157f * y;
            return y;
        }

        short[] more(float[] said) { return out(said, false); }

        short[] end() { return out(new float[0], true); }

        private short[] out(float[] said, boolean last) {
            float[] s = Arrays.copyOf(rest, rest.length + said.length);
            for (int i = 0; i < said.length; i++) s[rest.length + i] = clear(said[i]);
            List<float[]> go = new ArrayList<>();
            int at = 0;
            for (; at + TEN <= s.length; at += TEN) {
                float[] f = Arrays.copyOfRange(s, at, at + TEN);
                double sum = 0;
                for (int i = 0; i < TEN; i++) { f[i] *= gain; sum += f[i] * f[i]; }
                waiting.add(f);
                if (Math.sqrt(sum / TEN) > 0.006) { go.addAll(waiting); waiting.clear(); begun = true; quiet = 0; }
                else while (waiting.size() > (begun ? AFTER : BEFORE)) { float[] old = waiting.remove(0); if (begun && quiet++ < PAUSE) go.add(old); }
            }
            rest = Arrays.copyOfRange(s, at, s.length);
            if (last) {
                if (begun) go.addAll(waiting);
                if (!go.isEmpty()) { float[] f = go.get(go.size() - 1); for (int i = 0; i < f.length; i++) f[i] *= 1 - i / (float) f.length; }
            }
            float[] x = join(go);
            if (tempo != null) x = tempo.more(x, last);
            x = rate.more(x, last);
            short[] out = new short[x.length];
            for (int i = 0; i < x.length; i++) out[i] = VoiceSound.sample(x[i]);
            return out;
        }
    }

    /** Faster or slower speech at the same pitch: overlapping pieces of 30 ms, each taken where it fits best to the one before ("WSOLA"). */
    static final class Tempo {
        private static final int WIDE = RATE * 3 / 100, STEP = WIDE / 2, SEEK = RATE / 125;
        private final float speed;
        private float[] held = new float[0];
        private double next; // where the next piece should come from
        private int before = -1; // where the last one came from

        Tempo(float speed) { this.speed = speed; }

        float[] more(float[] in, boolean last) {
            float[] s = Arrays.copyOf(held, held.length + in.length + (last && held.length + in.length > 0 ? WIDE + SEEK : 0));
            System.arraycopy(in, 0, s, held.length, in.length);
            int real = held.length + in.length;
            List<float[]> out = new ArrayList<>();
            while ((int) next + SEEK + WIDE <= s.length && (!last || next < real)) {
                int at = (int) next;
                if (before >= 0) {
                    int like = before + STEP; // what would come by itself
                    double best = -1e9;
                    int found = at;
                    for (int d = Math.max(-SEEK, -at); d <= SEEK; d += 2) {
                        double sum = 0, size = 1e-6;
                        for (int i = 0; i < STEP; i += 3) { float a = s[at + d + i]; sum += a * s[like + i]; size += a * a; }
                        double fit = sum / Math.sqrt(size);
                        if (fit > best) { best = fit; found = at + d; }
                    }
                    at = found;
                }
                float[] o = new float[STEP];
                for (int i = 0; i < STEP; i++) { float w = before < 0 ? 1 : (float) (0.5 - 0.5 * Math.cos(Math.PI * (i + 0.5) / STEP)); o[i] = s[at + i] * w + (before < 0 ? 0 : s[before + STEP + i] * (1 - w)); }
                out.add(o);
                before = at;
                next += STEP * (double) speed;
            }
            int drop = Math.max(0, Math.min(before < 0 ? 0 : before, (int) next - SEEK));
            held = Arrays.copyOfRange(s, Math.min(drop, real), real);
            next -= drop;
            before -= drop;
            return join(out);
        }
    }
}
