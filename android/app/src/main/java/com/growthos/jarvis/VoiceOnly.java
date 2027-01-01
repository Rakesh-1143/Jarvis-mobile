package com.growthos.jarvis;

import java.io.ByteArrayOutputStream;
import java.util.ArrayDeque;
import java.util.Arrays;

/**
 * Finds the voice in the sound of Google's translation service. The service sends sound all the time, a quarter of a
 * second of it four times a second, for as long as the connection is open: mostly silence, now and then with a crackle in
 * it. It never says when a sentence is over. Taken for a voice, that silence made the translator believe that it was
 * speaking itself, for ever, and it listened to nobody. So only a voice comes out of here, with its short pauses.
 * https://github.com/kazunori279/live-translator ("they are just digital silence"). Plain Java, unit-tested.
 */
final class VoiceOnly {
    /** Looked at 20 ms at a time (24 kHz, 16 bits). */
    static final int PIECE = TalkLine.RATE / 50 * 2;
    /** Louder than this begins a voice, and keeps it going (16-bit units). The service's silence stays below 64. */
    private static final int BEGINS = 160, GOES_ON = 90;
    /** Four loud pieces among six: a crackle is shorter. */
    private static final int LOUD = 4, OF = 6;
    /** A pause is played for so long; once it is this long (0.7 s), the voice is over. */
    private static final int SHORT = 6, OVER = 35;
    /** What came just before a voice goes along, so its first letters aren't cut off. */
    private static final int KEPT = OF + 4;
    /** Noise that never pauses is no voice either: the quietest piece in each of the last six half seconds. */
    private static final int BLOCK = 25, BLOCKS = 6, MOST = 400;

    private final ArrayDeque<byte[]> held = new ArrayDeque<>();
    private final double[] quietest = new double[BLOCKS];
    private byte[] rest = {};
    private double inBlock;
    private int pieces, loud, quiet;
    private boolean talking;

    /** More of the service's sound comes in; what of it is a voice comes out (often nothing). */
    byte[] hear(byte[] pcm) {
        byte[] all = Arrays.copyOf(rest, rest.length + pcm.length);
        System.arraycopy(pcm, 0, all, rest.length, pcm.length);
        ByteArrayOutputStream voice = new ByteArrayOutputStream(all.length + KEPT * PIECE);
        int at = 0;
        for (; at + PIECE <= all.length; at += PIECE) piece(Arrays.copyOfRange(all, at, at + PIECE), voice);
        rest = Arrays.copyOfRange(all, at, all.length);
        return voice.toByteArray();
    }

    /** In the middle of a voice: more of it is coming, or it paused a moment ago. */
    boolean talking() { return talking; }

    /** The service said that this voice is complete. */
    void over() {
        talking = false;
        loud = 0;
        held.clear();
        rest = new byte[0];
    }

    private void piece(byte[] p, ByteArrayOutputStream voice) {
        double now = loudness(p);
        inBlock = pieces % BLOCK == 0 ? now : Math.min(inBlock, now);
        double noise = inBlock;
        for (double q : quietest) noise = Math.min(noise, q);
        if (++pieces % BLOCK == 0) quietest[pieces / BLOCK % BLOCKS] = inBlock;
        noise = Math.min(noise, MOST);
        boolean voiced = now >= (talking ? Math.max(GOES_ON, 1.5 * noise) : Math.max(BEGINS, 3 * noise));
        loud = (loud << 1 | (voiced ? 1 : 0)) & (1 << OF) - 1;
        quiet = voiced ? 0 : quiet + 1;
        held.add(p);
        if (Integer.bitCount(loud) >= LOUD) talking = true;
        else if (quiet >= OVER) talking = false;
        if (talking && quiet <= SHORT) while (!held.isEmpty()) { byte[] h = held.poll(); voice.write(h, 0, h.length); }
        while (held.size() > KEPT) held.poll();
    }

    /** The usual measure (root of the mean square). */
    static double loudness(byte[] p) {
        double sum = 0;
        for (int i = 0; i + 1 < p.length; i += 2) { int v = (short) (p[i] & 255 | p[i + 1] << 8); sum += (double) v * v; }
        return Math.sqrt(sum / Math.max(1, p.length / 2));
    }
}
