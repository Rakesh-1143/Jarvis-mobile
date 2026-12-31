package com.growthos.jarvis;

import android.content.Context;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * The "Hey Jarvis" models, kept small inside the app: a table of numbers is a step and how many of them each number is
 * (16 bits instead of 32), and the sine and cosine tables of the sound analysis are left out, because the phone works
 * them out in a few milliseconds. This puts the complete model together again. The full models and the script that packs
 * them are in android/wakeword-models.
 */
final class WakeModels {
    private WakeModels() { }

    private static final int STEPS = 1, COS = 2;
    /** The sound analysis: 257 tones of 512 samples, seen through a 400 sample window. */
    private static final int TONES = 257, SAMPLES = 512, WINDOW = 400;

    /** The three models of {@link WakeWordEngine}, ready to listen. */
    static WakeWordEngine engine(Context c) throws Exception {
        return new WakeWordEngine(load(c, "melspectrogram"), load(c, "embedding_model"), load(c, "hey_jarvis_in_v2"));
    }

    private static byte[] load(Context c, String name) throws IOException {
        try (InputStream in = c.getAssets().open("wakeword/" + name + ".bin")) { return unpack(HearingWav.readAll(in)); }
    }

    /** The complete model file for a packed one: plain bytes and tables of numbers in turn. Plain Java (unit-tested). */
    static byte[] unpack(byte[] small) {
        ByteBuffer in = ByteBuffer.wrap(small);
        ByteBuffer out = ByteBuffer.allocate(in.getInt()).order(ByteOrder.LITTLE_ENDIAN);
        while (true) {
            int plain = in.getInt();
            out.put(small, in.position(), plain);
            ((java.nio.Buffer) in).position(in.position() + plain); // as Buffer: Android 8 has no ByteBuffer.position(int) of its own
            if (!in.hasRemaining()) return out.array();
            int kind = in.get(), n = in.getInt();
            if (kind != STEPS) { waves(out, kind == COS); continue; }
            float step = in.getFloat();
            int first = in.position(), second = first + n;
            for (int i = 0; i < n; i++) out.putFloat(step * (small[first + i] << 8 | small[second + i] & 255));
            ((java.nio.Buffer) in).position(second + n);
        }
    }

    private static void waves(ByteBuffer out, boolean cos) {
        double[] wave = new double[SAMPLES], window = new double[SAMPLES];
        int from = (SAMPLES - WINDOW) / 2;
        for (int n = 0; n < SAMPLES; n++) wave[n] = cos ? Math.cos(2 * Math.PI * n / SAMPLES) : -Math.sin(2 * Math.PI * n / SAMPLES);
        for (int n = 0; n < WINDOW; n++) window[from + n] = 0.5 - 0.5 * Math.cos(2 * Math.PI * n / WINDOW);
        for (int k = 0; k < TONES; k++) for (int n = 0; n < SAMPLES; n++) out.putFloat((float) (wave[k * n % SAMPLES] * window[n]));
    }
}
