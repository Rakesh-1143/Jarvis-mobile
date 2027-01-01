package com.growthos.jarvis;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * How one voice sounds, as the voice engine ({@link VoiceModel}) takes it: 50 rows of 256 numbers for its sound and 8 rows of
 * 16 for its pace. The ready voices come in one file; the owner's own voice is a small .json file with the same numbers, in
 * the layout Supertonic itself uses ("style_ttl" and "style_dp"). Plain Java (VoiceStyleTest).
 */
final class VoiceStyle {
    static final int ROWS = 50, WIDE = 256, PACE_ROWS = 8, PACE_WIDE = 16;
    static final int TONE = ROWS * WIDE, PACE = PACE_ROWS * PACE_WIDE;
    final float[] tone, pace;

    VoiceStyle(float[] tone, float[] pace) { this.tone = tone; this.pace = pace; }

    /** One of the voices in the engine's voice file: six sizes, then every voice's sound, then every voice's pace. */
    static VoiceStyle ready(byte[] file, int row) {
        ByteBuffer b = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
        int voices = (int) b.getLong(0);
        if (b.getLong(8) != ROWS || b.getLong(16) != WIDE || b.getLong(32) != PACE_ROWS || b.getLong(40) != PACE_WIDE || row < 0 || row >= voices || file.length != 48 + 4L * voices * (TONE + PACE))
            throw new IllegalArgumentException("not the voice file this engine reads");
        float[] tone = new float[TONE], pace = new float[PACE];
        b.position(48 + 4 * row * TONE);
        b.asFloatBuffer().get(tone);
        b.position(48 + 4 * (voices * TONE + row * PACE));
        b.asFloatBuffer().get(pace);
        return new VoiceStyle(tone, pace);
    }

    /** A voice file the owner added. Throws with a short reason when it is none. */
    static VoiceStyle read(String json) {
        try {
            JSONObject o = new JSONObject(json);
            if (!o.has("style_ttl") || !o.has("style_dp")) throw new IllegalArgumentException("this is not a voice file for Jarvis");
            VoiceStyle v = new VoiceStyle(numbers(o.getJSONObject("style_ttl"), TONE), numbers(o.getJSONObject("style_dp"), PACE));
            for (int r = 0; r < ROWS; r++) {
                double sum = 0;
                for (int i = 0; i < WIDE; i++) sum += (double) v.tone[r * WIDE + i] * v.tone[r * WIDE + i];
                if (sum < 0.25 || sum > 4) throw new IllegalArgumentException("the numbers in this voice file are damaged");
            }
            return v;
        } catch (JSONException e) { throw new IllegalArgumentException("this is not a voice file for Jarvis"); }
    }

    private static float[] numbers(JSONObject o, int want) throws JSONException {
        float[] out = new float[want];
        int n = fill(o.getJSONArray("data"), out, 0);
        if (n != want) throw new IllegalArgumentException("this voice file is for another version of the voice engine");
        return out;
    }

    /** Lists in lists, read in order. Returns how many numbers there were in all, also past the end of out. */
    private static int fill(JSONArray a, float[] out, int at) throws JSONException {
        for (int i = 0; i < a.length(); i++) {
            Object x = a.get(i);
            if (x instanceof JSONArray) { at = fill((JSONArray) x, out, at); continue; }
            double d = a.getDouble(i);
            if (Double.isNaN(d) || Math.abs(d) > 20) throw new IllegalArgumentException("the numbers in this voice file are damaged");
            if (at < out.length) out[at] = (float) d;
            at++;
        }
        return at;
    }
}
