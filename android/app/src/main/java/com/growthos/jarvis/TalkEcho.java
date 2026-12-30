package com.growthos.jarvis;

import java.util.Arrays;

/**
 * Tells the owner talking over Jarvis from Jarvis's own voice, which comes out of the phone's speaker straight into its
 * microphone. The phone knows what it plays, so in each part of the voice's range ({@link SoundBands}) it learns how loud
 * that arrives and expects that much. Sound clearly above it in several parts at once is the owner. When that was wrong
 * (nobody had said anything), more is asked for from then on, so Jarvis doesn't keep interrupting itself.
 * Loudness is in dB everywhere. Plain Java, unit-tested.
 */
final class TalkEcho {
    /** The owner is at least this much louder than Jarvis's voice explains; each mistake asks for more, up to a limit. */
    static final float ABOVE = 7f, MISTAKE = 3f, MOST = 18f;
    /** In so many of the twelve parts, in three of the last four chunks. A cup put down is over sooner. */
    static final int PARTS = 4;
    /** Someone who interrupts is about as loud as they were before: at most this much quieter. */
    static final float AS_LOUD = 18f;
    /** The first half second of Jarvis's voice is only listened to; softer sounds than this teach nothing. */
    static final int LEARN = 6;
    private static final float LOUD = -60f;
    /** What was learned fades this fast (dB per 80 ms), so a phone that was moved is learned again. */
    private static final float FADE = 0.1f;
    /** The microphone hears more than the room when it is this much louder; the room itself is the quietest of late. */
    private static final float HEARD = 3f, ROOM_RISES = 0.05f;

    private final float[] room = new float[SoundBands.COUNT], arrives = new float[SoundBands.COUNT];
    private float above = ABOVE, owner = SoundBands.NONE, sum;
    private int learned, over, count;
    private float[] mic = new float[SoundBands.COUNT];

    TalkEcho() { Arrays.fill(arrives, SoundBands.NONE); }

    /** Every 80 ms of the microphone, whoever speaks. */
    void hear(short[] pcm) {
        mic = SoundBands.of(pcm);
        for (int b = 0; b < mic.length; b++) room[b] = Math.min(room[b] + ROOM_RISES, mic[b]);
    }

    /** The owner talks now and Jarvis doesn't: how loud they are. */
    void hearOwner(float db) {
        sum += db;
        count++;
    }

    /** The owner finished a sentence. */
    void ownerDone() {
        if (count > 0) owner = owner == SoundBands.NONE ? sum / count : (owner + sum / count) / 2;
        sum = count = 0;
    }

    /** Jarvis starts to speak. */
    void begin() { over = 0; }

    /**
     * After {@link #hear}, while Jarvis speaks. played = the loudest each part of its voice was about now, volume = how far
     * the phone turns that down, db = how loud the microphone is in all. True when the owner is talking over Jarvis.
     */
    boolean owner(float[] played, float volume, float db) {
        int more = 0;
        boolean loud = false;
        for (int b = 0; b < mic.length; b++) {
            if (mic[b] > Math.max(played[b] + volume + arrives[b], room[b] + HEARD) + above) more++;
            loud |= played[b] > LOUD;
        }
        boolean someone = learned >= LEARN && more >= PARTS && db > owner - AS_LOUD;
        over = (over << 1 | (someone ? 1 : 0)) & 15;
        if (!someone && loud) {
            for (int b = 0; b < mic.length; b++) if (played[b] > LOUD) arrives[b] = Math.max(arrives[b] - FADE, mic[b] > room[b] + HEARD ? mic[b] - played[b] - volume : SoundBands.NONE);
            learned++;
        }
        return Integer.bitCount(over) >= 3;
    }

    /** That was not the owner after all. */
    void mistaken() { above = Math.min(above + MISTAKE, MOST); }
}
