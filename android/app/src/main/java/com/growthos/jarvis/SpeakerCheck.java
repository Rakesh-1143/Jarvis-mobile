package com.growthos.jarvis;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * "Only my voice": the rules for deciding whether a piece of sound was the owner talking. Plain Java, unit-tested;
 * {@link OwnerVoice} turns sound into a voiceprint (a list of numbers from an on-phone speaker model) and asks this
 * class what to do with it.
 *
 * A voiceprint is compared with the owner's saved ones by cosine similarity: 1 = the same, 0 = unrelated. Same-speaker
 * scores are usually 0.5 to 0.8 for 1 to 3 s of clear speech, other people usually under 0.3 (see {@link #NORMAL}), but
 * noise, a cold, a whisper or a very short clip all pull the owner's score down. That is why there is a sensitivity setting, and why the
 * threshold is never set above what the owner's own enrollment samples reach.
 */
final class SpeakerCheck {
    private SpeakerCheck() { }

    enum Level { RELAXED, NORMAL, STRICT }

    /**
     * Measured with this model on the sherpa-onnx speaker test recordings (6 people), 1.6 s clips like "Hey Jarvis":
     * same person median 0.62 (lowest 0.37) in a quiet room, median 0.43 with loud noise (10 dB SNR); other people
     * median 0.19, highest 0.37. So Normal turns away most other voices and still accepts the owner in moderate noise.
     */
    static final float RELAXED = 0.28f, NORMAL = 0.35f, STRICT = 0.45f;
    /** The owner's own samples must pass with this much room to spare. */
    static final float SELF_MARGIN = 0.05f;
    /** Never below this: under it almost anyone would pass and the check means nothing. */
    static final float FLOOR = 0.20f;
    /** For a turn the owner started with a checked "Hey Jarvis", only a clearly different voice is turned away. */
    static final float AFTER_WAKE_SLACK = 0.10f;
    /** Less voiced sound than this (0.5 s at 16 kHz) is too little to judge. */
    static final int MIN_VOICED_SAMPLES = 8000;
    /**
     * The "score" for sound with voice but too little of it to judge (see {@link #MIN_VOICED_SAMPLES}). Unlike NaN
     * (the check couldn't run at all, e.g. the model failed, which lets the sound through so Jarvis is never deaf),
     * this fails every check, except a command right after the owner's own checked "Hey Jarvis".
     */
    static final float TOO_SHORT = -2f;

    /** True when there is voice in the sound but too little to tell whose it is. */
    static boolean tooShortToJudge(short[] pcm, int len, int chunk) {
        int v = voiced(pcm, len, chunk).length;
        return v > 0 && v < MIN_VOICED_SAMPLES;
    }
    /** Enrollment needs at least this many good samples. */
    static final int MIN_SAMPLES = 3;

    static float base(Level l) { return l == Level.RELAXED ? RELAXED : l == Level.STRICT ? STRICT : NORMAL; }

    static Level level(String name) {
        try { return name == null ? Level.NORMAL : Level.valueOf(name); } catch (IllegalArgumentException e) { return Level.NORMAL; }
    }

    static Level next(Level l) { return l == Level.NORMAL ? Level.STRICT : l == Level.STRICT ? Level.RELAXED : Level.NORMAL; }

    static String label(Level l) {
        return l == Level.RELAXED ? "Relaxed (accepts you more easily, also in noise; others may get through)"
                : l == Level.STRICT ? "Strict (others are turned away more often; you may need to repeat in noise)"
                : "Normal";
    }

    // ---------- vectors ----------

    static float[] unit(float[] v) {
        double n = 0;
        for (float x : v) n += x * x;
        n = Math.sqrt(n);
        float[] out = new float[v.length];
        if (n < 1e-9) return out;
        for (int i = 0; i < v.length; i++) out[i] = (float) (v[i] / n);
        return out;
    }

    static float cosine(float[] a, float[] b) {
        if (a == null || b == null || a.length != b.length || a.length == 0) return 0f;
        double d = 0, na = 0, nb = 0;
        for (int i = 0; i < a.length; i++) { d += a[i] * b[i]; na += a[i] * a[i]; nb += b[i] * b[i]; }
        if (na < 1e-12 || nb < 1e-12) return 0f;
        return (float) (d / Math.sqrt(na * nb));
    }

    /** Average direction of several voiceprints (each counted equally, whatever its length). */
    static float[] centroid(List<float[]> samples) {
        if (samples.isEmpty()) return new float[0];
        float[] sum = new float[samples.get(0).length];
        for (float[] s : samples) { float[] u = unit(s); for (int i = 0; i < sum.length; i++) sum[i] += u[i]; }
        return unit(sum);
    }

    /**
     * How well each sample matches the others (leave one out). Tells how steady the owner's voice was during enrollment
     * and keeps the threshold reachable.
     */
    static float[] selfScores(List<float[]> samples) {
        float[] out = new float[samples.size()];
        for (int k = 0; k < samples.size(); k++) {
            List<float[]> rest = new ArrayList<>(samples);
            float[] me = rest.remove(k);
            out[k] = cosine(centroid(rest), me);
        }
        return out;
    }

    /**
     * The score a voice needs: the sensitivity level's value, but never above what the owner's own enrollment samples
     * reached (minus a margin), so the owner is not locked out. With 4 or more samples the single worst one is ignored
     * (one cough or bad take should not loosen the check for good).
     */
    static float threshold(List<float[]> samples, Level level) {
        float want = base(level);
        if (samples.size() < 2) return want;
        float[] self = selfScores(samples);
        Arrays.sort(self);
        float low = self[samples.size() >= 4 ? 1 : 0];
        return Math.max(FLOOR, Math.min(want, low - SELF_MARGIN));
    }

    /** Below this voice-to-room ratio the room counts as loud (people raise their voice to about 15-25 dB above it). */
    static final float LOUD_ROOM_SNR_DB = 15f;
    /**
     * How much lower the bar is in a loud room. Noise pulls everyone's score down: on the test recordings at 10 dB SNR
     * the owner's median fell from 0.62 to 0.43 while the highest stranger fell from 0.37 to 0.31. Lowering Normal
     * (0.35) by 0.04 keeps it above that stranger and lets far more of the owner's noisy wakes through.
     */
    static final float LOUD_ROOM_SLACK = 0.04f;

    /** From this much voiced sound (2.5 s) the voiceprint is steadier, so the bar is higher. */
    static final int LONG_CLIP_SAMPLES = 40000;
    /**
     * Longer clips: on the test recordings 3 s clips of other people passed Normal 8% of the time (1.6 s: 0%), while the
     * owner still passed 0.40 every time, even in loud noise. So long commands need 0.05 more.
     */
    static final float LONG_CLIP_EXTRA = 0.05f;

    /**
     * The score needed now: the profile's threshold, 0.05 higher for a long clip, and 0.04 lower when the voice is not far
     * above the room's noise.
     */
    static float needed(float threshold, float voiceDb, float roomDb, int voicedSamples) {
        float t = voicedSamples >= LONG_CLIP_SAMPLES ? threshold + LONG_CLIP_EXTRA : threshold;
        boolean known = voiceDb > -89f && roomDb > -89f;
        return known && voiceDb - roomDb < LOUD_ROOM_SNR_DB ? Math.max(FLOOR, t - LOUD_ROOM_SLACK) : t;
    }

    /** May this sound wake Jarvis (or start a conversation-mode command)? */
    static boolean isOwner(float score, float threshold) { return score >= threshold; }

    /**
     * Is the command the owner's? In a turn the owner opened with a checked "Hey Jarvis" the bar is a little lower
     * (noise, talking fast), so only a clearly different voice is turned away. Conversation-mode turns had no wake
     * word, so they need the full score.
     */
    static boolean commandOk(float score, float threshold, boolean afterCheckedWake) {
        return score >= (afterCheckedWake ? threshold - AFTER_WAKE_SLACK : threshold);
    }

    // ---------- sound ----------

    /** Loudness of 16-bit sound in dBFS (-90 for silence). */
    static float db(short[] pcm, int from, int to) {
        if (to <= from) return -90f;
        double sum = 0;
        for (int i = from; i < to; i++) sum += (double) pcm[i] * pcm[i];
        double rms = Math.sqrt(sum / (to - from));
        return rms <= 1 ? -90f : (float) (20 * Math.log10(rms / 32768.0));
    }

    /**
     * Keeps only the chunks with voice in them (louder than the quietest tenth of the clip by 10 dB and not near
     * silence), so pauses and room hum don't water down the voiceprint. Empty when nothing stands out.
     */
    static short[] voiced(short[] pcm, int len, int chunk) {
        int n = len / chunk;
        if (n == 0) return new short[0];
        float[] d = new float[n];
        for (int i = 0; i < n; i++) d[i] = db(pcm, i * chunk, (i + 1) * chunk);
        float[] sorted = d.clone();
        Arrays.sort(sorted);
        float floor = Math.max(sorted[n / 10] + 10f, -55f);
        int keep = 0;
        for (float x : d) if (x >= floor) keep++;
        short[] out = new short[keep * chunk];
        int at = 0;
        for (int i = 0; i < n; i++) if (d[i] >= floor) { System.arraycopy(pcm, i * chunk, out, at, chunk); at += chunk; }
        return out;
    }

    /** Average loudness of the voiced part, for the near-voice check. */
    static float voiceDb(short[] voiced) { return db(voiced, 0, voiced.length); }

    /**
     * Noisy place mode: the owner holds or sits near the phone, so their voice is clearly louder than the room. Voices
     * from across the room, a TV, or chatter around you usually are not. Off when the background level is unknown.
     */
    static boolean nearVoice(float voiceDb, float backgroundDb, float marginDb) {
        if (backgroundDb <= -89f) return true;
        return voiceDb >= backgroundDb + marginDb;
    }

    static final float NEAR_MARGIN_DB = 12f;

    // ---------- saving ----------

    static final int FORMAT = 1;

    static void write(DataOutputStream out, List<float[]> samples) throws IOException {
        out.writeInt(FORMAT);
        out.writeInt(samples.size());
        out.writeInt(samples.isEmpty() ? 0 : samples.get(0).length);
        for (float[] s : samples) for (float v : s) out.writeFloat(v);
    }

    /** Null when the file is from another version or broken. */
    static List<float[]> read(DataInputStream in) throws IOException {
        if (in.readInt() != FORMAT) return null;
        int n = in.readInt(), dim = in.readInt();
        if (n < 0 || n > 64 || dim <= 0 || dim > 4096) return null;
        List<float[]> out = new ArrayList<>();
        for (int k = 0; k < n; k++) { float[] s = new float[dim]; for (int i = 0; i < dim; i++) s[i] = in.readFloat(); out.add(s); }
        return out;
    }

    /** The owner's saved voiceprints, ready to compare with. */
    static final class Profile {
        final List<float[]> samples;
        final float[] centroid;
        final float threshold;
        final Level level;

        Profile(List<float[]> samples, Level level) {
            this.samples = samples;
            this.level = level;
            this.centroid = centroid(samples);
            this.threshold = threshold(samples, level);
        }

        /**
         * How much a voiceprint sounds like the owner's average voice. (Also taking the closest single sample let more
         * strangers through on the test recordings without helping the owner.)
         */
        float score(float[] e) { return cosine(centroid, e); }
    }
}
