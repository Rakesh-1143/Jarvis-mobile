package com.growthos.jarvis;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Hearing test: the owner's recordings as plain WAV files (16 kHz, mono, 16-bit PCM), kept only in the app's private
 * files. Writing and reading are plain Java (unit-tested). Reading also accepts other sample rates and stereo
 * (the first channel is kept), so a clip from elsewhere still loads; {@link Clip#rate} says what it was.
 */
final class HearingWav {
    private HearingWav() { }

    static final int RATE = 16000;

    /** Samples and their sample rate. */
    static final class Clip {
        final short[] pcm;
        final int rate;
        Clip(short[] pcm, int rate) { this.pcm = pcm; this.rate = rate; }
        double seconds() { return rate <= 0 ? 0 : (double) pcm.length / rate; }
    }

    /** A complete WAV file: 44-byte header and the samples, little-endian. */
    static byte[] encode(short[] pcm, int rate) {
        int data = pcm.length * 2;
        ByteBuffer b = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN);
        b.put(new byte[]{'R', 'I', 'F', 'F'}).putInt(36 + data).put(new byte[]{'W', 'A', 'V', 'E'});
        b.put(new byte[]{'f', 'm', 't', ' '}).putInt(16).putShort((short) 1).putShort((short) 1)
                .putInt(rate).putInt(rate * 2).putShort((short) 2).putShort((short) 16);
        b.put(new byte[]{'d', 'a', 't', 'a'}).putInt(data);
        for (short s : pcm) b.putShort(s);
        return b.array();
    }

    /** Reads a 16-bit PCM WAV. Unknown chunks (LIST, fact) are skipped. Throws IOException for anything else. */
    static Clip decode(byte[] wav) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);
        if (wav.length < 12 || !tag(b, 0, "RIFF") || !tag(b, 8, "WAVE")) throw new IOException("not a WAV file");
        int pos = 12, rate = 0, channels = 0, bits = 0, format = 0;
        while (pos + 8 <= wav.length) {
            int size = b.getInt(pos + 4);
            if (size < 0) throw new IOException("bad chunk size");
            int body = pos + 8;
            if (tag(b, pos, "fmt ")) {
                if (size < 16 || body + 16 > wav.length) throw new IOException("short fmt chunk");
                format = b.getShort(body) & 0xffff;
                channels = b.getShort(body + 2) & 0xffff;
                rate = b.getInt(body + 4);
                bits = b.getShort(body + 14) & 0xffff;
            } else if (tag(b, pos, "data")) {
                if (format != 1 && format != 0xfffe || bits != 16 || channels < 1 || rate <= 0) throw new IOException("only 16-bit PCM is supported");
                int len = Math.min(size, wav.length - body);
                int frames = len / (2 * channels);
                short[] pcm = new short[frames];
                for (int i = 0; i < frames; i++) pcm[i] = b.getShort(body + i * 2 * channels);
                return new Clip(pcm, rate);
            }
            long next = (long) body + size + (size & 1); // chunks are padded to an even length
            if (next > wav.length) break; // a chunk said to run past the end (a huge size must not wrap round to a negative position)
            pos = (int) next;
        }
        throw new IOException("no sound in the file");
    }

    private static boolean tag(ByteBuffer b, int at, String t) {
        for (int i = 0; i < 4; i++) if (b.get(at + i) != t.charAt(i)) return false;
        return true;
    }

    static void write(File f, short[] pcm) throws IOException {
        File dir = f.getParentFile();
        if (dir != null && !dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot make " + dir);
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(encode(pcm, RATE)); }
    }

    static Clip read(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) { return decode(readAll(in)); }
    }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n);
        return o.toByteArray();
    }

    /** Raw little-endian bytes of the samples (what a speech engine reads from a pipe). */
    static byte[] bytes(short[] pcm) {
        ByteBuffer b = ByteBuffer.allocate(pcm.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        for (short s : pcm) b.putShort(s);
        return b.array();
    }

    /** Simple linear resampling to 16 kHz (text-to-speech voices often make 22.05 or 24 kHz). */
    static short[] to16k(Clip c) {
        if (c.rate == RATE || c.pcm.length == 0) return c.pcm;
        int n = (int) ((long) c.pcm.length * RATE / c.rate);
        short[] out = new short[n];
        double step = (double) c.rate / RATE;
        for (int i = 0; i < n; i++) {
            double x = i * step;
            int j = (int) x;
            double f = x - j;
            int a = c.pcm[Math.min(j, c.pcm.length - 1)], b = c.pcm[Math.min(j + 1, c.pcm.length - 1)];
            out[i] = (short) Math.round(a + (b - a) * f);
        }
        return out;
    }
}
