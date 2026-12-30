package com.growthos.jarvis;

/**
 * The last ~3 s of microphone sound, kept in memory only and thrown away while Jarvis waits, so words said just before
 * "Hey Jarvis" ("open YouTube, hey Jarvis") can still be heard. Never saved. After "Hey Jarvis" its last 1.6 s go to
 * the engine that hears the command: with {@link LiveEars}, that is Google's. Audio thread only.
 */
final class Preroll {
    /** 38 chunks of 80 ms. */
    static final int CHUNKS = 38;

    private final short[][] ring;
    private int next, count;

    Preroll(int chunkSize) { ring = new short[CHUNKS][chunkSize]; }

    void add(short[] chunk) {
        System.arraycopy(chunk, 0, ring[next], 0, Math.min(chunk.length, ring[next].length));
        next = (next + 1) % CHUNKS;
        if (count < CHUNKS) count++;
    }

    int count() { return count; }

    /** That sound was used (or is stale): never feed it to a later command. */
    void clear() { count = 0; }

    /** The newest {@code chunks} chunks (or fewer, if fewer are kept) as one piece of sound, oldest first. */
    short[] tail(int chunks) {
        int k = Math.min(chunks, count), size = ring[0].length;
        short[] out = new short[k * size];
        int first = (next - k + CHUNKS) % CHUNKS;
        for (int i = 0; i < k; i++) System.arraycopy(ring[(first + i) % CHUNKS], 0, out, i * size, size);
        return out;
    }

    /** Hands the kept chunks to {@code sink}, oldest first. */
    void replay(java.util.function.Consumer<short[]> sink) {
        int first = (next - count + CHUNKS) % CHUNKS;
        for (int k = 0; k < count; k++) sink.accept(ring[(first + k) % CHUNKS]);
    }
}
