package com.growthos.jarvis;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * How one ready voice sounds, as the voice engine ({@link VoiceModel}) takes it: 50 rows of 256 numbers for its sound and 8
 * rows of 16 for its pace. All the ready voices come in one file. Plain Java (VoicesTest).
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
}
