package com.growthos.jarvis;

/**
 * Tells from loudness alone whether someone is talking, so Jarvis knows within a tenth of a second when the owner starts
 * and stops, without waiting for any speech engine. It hears every 80 ms of microphone sound, so it always knows how
 * loud the room itself is:
 *
 * - Low rumble (a fan, traffic) is taken out first; what is left is mostly voice.
 * - The room is the quietest moment of the last 4 seconds. A voice is louder than that by {@link #START} dB. People
 *   leave short gaps between words, so even long talk never becomes "the room".
 * - During one command ({@link #begin}), sound much quieter than the owner ({@link #OTHERS} dB) is the TV or someone
 *   else in the room: it doesn't keep the command open.
 *
 * On the test clips mixed with noise at 10 dB the end of speech is found within two chunks. Plain Java, unit-tested.
 */
final class VoiceLevel {
    /** dB above the room that start a voice, and that keep it going. */
    static final float START = 6f, KEEP = 4f;
    /** Nothing below this is a voice (dBFS, rumble taken out). */
    static final float LEAST = -58f;
    /** Sound this much quieter than the owner's voice is not the owner. */
    static final float OTHERS = 15f;
    /** The first half second of sound in a command doesn't count as the owner's loudness: it may be Jarvis's own beep. */
    private static final int BEEP = 6;
    /** The owner's loudness is forgotten this fast (dB per chunk), so one loud moment doesn't make Jarvis deaf. */
    private static final float FORGET = 0.1f;
    private static final float RUMBLE = 0.95f;
    /** The room: the quietest chunk in each of the last 10 blocks of 5 chunks (4 s). */
    private static final int BLOCK = 5, BLOCKS = 10;
    /** Quiet chunks after which the voice counts as over (0.8 s). */
    private static final int OVER = 10;
    private static final float NONE = -120f;

    private final float[] quietest = new float[BLOCKS];
    private float inBlock = 0f, before = NONE, owner = NONE, last;
    private int blocks, chunks, loud, talked, quiet = OVER + 1;
    private boolean talking;

    /** Hears 80 ms of sound; true when it is part of a voice. */
    boolean hear(short[] pcm) {
        float db = level(pcm);
        inBlock = chunks % BLOCK == 0 ? db : Math.min(inBlock, db);
        float room = roomDb();
        if (++chunks % BLOCK == 0) quietest[blocks++ % BLOCKS] = inBlock;
        boolean now = db >= Math.max(Math.max(room + (talking ? KEEP : START), LEAST), owner - OTHERS);
        loud = (loud << 1 | (now ? 1 : 0)) & 7;
        quiet = now ? 0 : quiet + 1;
        if (Integer.bitCount(loud) >= 2) talking = true; // two of the last three: one click is no voice
        else if (quiet > OVER) talking = false;
        if (talking) talked++;
        owner = Math.max(owner - FORGET, talking && talked > BEEP ? Math.min(db, before) : NONE); // two loud chunks in a row: a slammed door is not the owner
        before = db;
        return now;
    }

    /** Whoever talked before doesn't matter for the command that starts now. */
    void begin() { owner = NONE; talking = false; loud = talked = 0; quiet = OVER + 1; }

    /** Someone is talking now, or stopped less than 0.8 s ago. */
    boolean talking() { return talking; }

    /** 80 ms chunks since the last one that was part of a voice. */
    int quietFor() { return quiet; }

    /** Loudness of the last chunk in dBFS. */
    float db() { return before; }

    /** The room without anyone talking, in dBFS. */
    float roomDb() {
        float r = inBlock;
        for (int i = 0; i < Math.min(blocks, BLOCKS); i++) r = Math.min(r, quietest[i]);
        return r;
    }

    /** Loudness of one chunk in dBFS after the low rumble is taken out. */
    private float level(short[] pcm) {
        float db = level(pcm, last);
        if (pcm.length > 0) last = pcm[pcm.length - 1];
        return db;
    }

    /** The same for any 16 kHz sound; before = the sample before it. */
    static float level(short[] pcm, float before) {
        double sum = 0;
        for (short v : pcm) {
            double y = v - RUMBLE * before;
            before = v;
            sum += y * y;
        }
        return (float) (10 * Math.log10(sum / Math.max(1, pcm.length) / (32768.0 * 32768.0) + 1e-12));
    }
}
