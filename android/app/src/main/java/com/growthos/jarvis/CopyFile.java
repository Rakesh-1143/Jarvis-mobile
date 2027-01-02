package com.growthos.jarvis;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.function.BooleanSupplier;

/**
 * A voice file: the owner's voice as a computer taught it to the engine ({@link CopyModel}), closer than a phone gets by listening
 * for a few seconds. voice-copy/own.py makes it. Only the owner has it; it is never in the app or on GitHub. In it: the copy of the
 * voice ({@link CopyVoice.Take}), the network that makes the sound, now for this one voice, and what changes in the network that
 * speaks: two narrow tables for each of its large ones, whose product is added to the public file here. Everything is checked
 * before it is used, and stays in this app's private folder.
 */
final class CopyFile {
    private CopyFile() { }

    /** "JVF1" */
    static final int MARK = 0x4a564631;
    private static final int TAKES_MOST = 4_000_000, SOUND_MOST = 60_000_000, TABLES_MOST = 200, RANK_MOST = 64, WIDE_MOST = 8192;
    /** The private folder of the networks, and the file in it that says for which public ones they are. */
    private static final String FOLDER = "own_voice", FOR = "for";

    private static File folder(File home) { return new File(home, FOLDER); }

    /** The networks made for the owner's voice alone, and how much that voice varies from sentence to sentence. */
    static final class Networks {
        final File dir;
        final float alive;
        Networks(File dir, float alive) { this.dir = dir; this.alive = alive; }
    }

    /** They, when they are there and fit the engine on this phone (its SHA-256); else null. */
    static Networks networks(File home, String engine) {
        File d = folder(home), f = new File(d, FOR);
        if (!f.isFile() || !new File(d, CopyModel.SAY).isFile() || !new File(d, CopyModel.SOUND).isFile()) return null;
        try (DataInputStream in = new DataInputStream(new FileInputStream(f))) { return in.readUTF().equals(engine) ? new Networks(d, in.readFloat()) : null; }
        catch (IOException e) { ErrorLog.ignored("CopyFile.networks", e); return null; }
    }

    static void remove(File home) { VoicePack.deleteTree(folder(home)); }

    /** Tries the voice before it is kept: throws when it doesn't work here. */
    interface Trial { void speak(Networks n, CopyVoice.Take voice) throws Exception; }

    /**
     * Opens a voice file. file = its bytes; home = the app's private folder; say = the engine's public speaking network, and engine its
     * SHA-256; takes = where the copies of the voice go. Null when it worked, else why not; "" when it was stopped. Nothing that was
     * there before changes unless all of it is right and the voice has spoken.
     */
    static String open(InputStream file, File home, File say, String engine, File takes, Trial trial, CopyVoice.Progress progress, BooleanSupplier stopped) throws Exception {
        File next = new File(home, FOLDER + ".new"), voice = new File(next, "takes");
        VoicePack.deleteTree(next);
        if (!next.mkdirs()) throw new IOException("no folder");
        try {
            MessageDigest sum = sha();
            DataInputStream in = new DataInputStream(new DigestInputStream(new BufferedInputStream(file, 1 << 16), sum));
            try {
                if (in.readInt() != MARK) return "This isn't a voice file for Jarvis.";
                if (!in.readUTF().equals(engine)) return "This voice file is for another version of the voice engine.";
                String want = in.readUTF();
                float alive = in.readFloat();
                if (!(alive >= 0 && alive <= 1)) return "The voice file is damaged. Please get it once more.";
                copy(in, voice, in.readInt(), TAKES_MOST, stopped);
                copy(in, new File(next, CopyModel.SOUND), in.readInt(), SOUND_MOST, stopped);
                progress.at(1, 4);
                byte[] tables = bytes(in, in.readInt(), TAKES_MOST * 10);
                byte[] now = sum.digest(), then = new byte[now.length];
                in.readFully(then);
                if (!Arrays.equals(now, then)) return "The voice file is damaged. Please get it once more.";
                progress.at(2, 4);
                if (stopped.getAsBoolean()) return "";
                File out = new File(next, CopyModel.SAY);
                try (InputStream from = new FileInputStream(say)) { copy(from, out, say.length(), Integer.MAX_VALUE, stopped); }
                add(new DataInputStream(new java.io.ByteArrayInputStream(tables)), out, stopped);
                progress.at(3, 4);
                if (!want.equals(FastEars.sha256(out))) return "The voice file doesn't fit the voice engine on this phone.";
                trial.speak(new Networks(next, alive), CopyVoice.read(voice).get(0));
                if (stopped.getAsBoolean()) return "";
                try (java.io.DataOutputStream o = new java.io.DataOutputStream(new FileOutputStream(new File(next, FOR)))) { o.writeUTF(engine); o.writeFloat(alive); }
            } catch (EOFException e) { return "The voice file is not complete. Please get it once more.";
            } catch (Stopped e) { return ""; }
            remove(home);
            if (!voice.renameTo(takes) || !next.renameTo(folder(home))) throw new IOException("couldn't save the voice");
            progress.at(4, 4);
            return null;
        } finally { VoicePack.deleteTree(next); }
    }

    private static final class Stopped extends IOException { }

    private static MessageDigest sha() throws IOException {
        try { return MessageDigest.getInstance("SHA-256"); } catch (NoSuchAlgorithmException e) { throw new IOException(e); }
    }

    private static void copy(InputStream in, File to, long n, int most, BooleanSupplier stopped) throws IOException {
        if (n <= 0 || n > most) throw new IOException("a part of " + n + " bytes");
        byte[] b = new byte[1 << 16];
        try (OutputStream out = new FileOutputStream(to)) {
            while (n > 0) {
                if (stopped.getAsBoolean()) throw new Stopped();
                int k = in.read(b, 0, (int) Math.min(b.length, n));
                if (k < 0) throw new EOFException();
                out.write(b, 0, k);
                n -= k;
            }
        }
    }

    private static byte[] bytes(InputStream in, int n, int most) throws IOException {
        if (n < 0 || n > most) throw new IOException("a part of " + n + " bytes");
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(n, 1 << 23));
        byte[] b = new byte[1 << 16];
        for (int left = n; left > 0; ) {
            int k = in.read(b, 0, Math.min(b.length, left));
            if (k < 0) throw new EOFException();
            out.write(b, 0, k);
            left -= k;
        }
        return out.toByteArray();
    }

    /**
     * What the voice changes in the large tables of the network, which are whole numbers from -127 to 127 row by row: for each, where
     * it is in the file, its rows and columns, and two narrow tables whose product is added (already in the steps of those numbers).
     */
    private static void add(DataInputStream in, File network, BooleanSupplier stopped) throws IOException {
        int many = in.readInt();
        if (many < 0 || many > TABLES_MOST) throw new IOException(many + " tables");
        try (RandomAccessFile f = new RandomAccessFile(network, "rw")) {
            for (int k = 0; k < many; k++) {
                if (stopped.getAsBoolean()) throw new Stopped();
                int at = in.readInt(), rows = in.readInt(), wide = in.readInt(), rank = in.readInt();
                if (at < 0 || rows <= 0 || rows > WIDE_MOST || wide <= 0 || wide > WIDE_MOST || rank <= 0 || rank > RANK_MOST || at + (long) rows * wide > f.length()) throw new IOException("a table that doesn't fit");
                float[] a = table(in, rank, rows), b = table(in, rank, wide), d = new float[wide];
                byte[] q = new byte[rows * wide];
                f.seek(at);
                f.readFully(q);
                for (int i = 0, p = 0; i < rows; i++) {
                    Arrays.fill(d, 0);
                    for (int r = 0; r < rank; r++) { float x = a[r * rows + i]; for (int j = 0, o = r * wide; j < wide; j++) d[j] += x * b[o + j]; }
                    for (int j = 0; j < wide; j++, p++) q[p] = (byte) Math.max(-127, Math.min(127, (int) Math.floor(q[p] + d[j] + 0.5f)));
                }
                f.seek(at);
                f.write(q);
            }
        }
    }

    /** rank rows of n numbers, each row as a step size and whole numbers. */
    private static float[] table(DataInputStream in, int rank, int n) throws IOException {
        float[] out = new float[rank * n];
        byte[] b = new byte[2 * n];
        for (int r = 0; r < rank; r++) {
            float step = in.readFloat();
            in.readFully(b);
            for (int i = 0; i < n; i++) out[r * n + i] = step * (short) ((b[2 * i] & 0xff) << 8 | b[2 * i + 1] & 0xff);
        }
        return out;
    }
}
