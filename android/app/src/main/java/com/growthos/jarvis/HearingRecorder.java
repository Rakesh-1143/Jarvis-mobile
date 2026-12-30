package com.growthos.jarvis;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Hearing test: the owner's own recordings of the test commands. They live only in the app's private files
 * (files/hearing, 16 kHz mono 16-bit WAV), are never uploaded or shared, and "Delete my recordings" removes them all.
 * Recording uses the same microphone setting as the always-on listener, so the test hears what Jarvis hears.
 */
final class HearingRecorder {
    private HearingRecorder() { }

    static final int MAX_MS = 6000;
    private static final int BLOCK = 1600; // 100 ms

    static File dir(Context c) { return new File(c.getFilesDir(), "hearing"); }

    static File file(Context c, int index) { return new File(dir(c), HearingScore.fileName(index)); }

    private static File listFile(Context c) { return new File(dir(c), "commands.txt"); }

    /** The owner's list of commands (the defaults until they edit it). */
    static List<String> commands(Context c) {
        File f = listFile(c);
        if (!f.isFile()) return HearingScore.lines(null);
        try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
            return HearingScore.lines(new String(HearingWav.readAll(in), StandardCharsets.UTF_8));
        } catch (IOException e) { ErrorLog.ignored("HearingRecorder.commands", e); return HearingScore.lines(null); }
    }

    /**
     * Saves an edited list. Recordings belong to lines by number, so when a line's words change its old recording
     * no longer matches and is removed.
     */
    static void saveCommands(Context c, List<String> lines) throws IOException {
        List<String> old = commands(c);
        File d = dir(c);
        if (!d.isDirectory() && !d.mkdirs()) throw new IOException("cannot make " + d);
        for (int i = 0; i < HearingScore.MAX_LINES; i++) {
            boolean same = i < old.size() && i < lines.size() && old.get(i).equals(lines.get(i));
            File f = file(c, i);
            if (!same && f.isFile() && !f.delete()) ErrorLog.ignored("HearingRecorder.saveCommands", new IOException("could not delete " + f.getName()));
        }
        try (FileOutputStream o = new FileOutputStream(listFile(c))) { o.write(String.join("\n", lines).getBytes(StandardCharsets.UTF_8)); }
    }

    static boolean has(Context c, int index) { return file(c, index).isFile(); }

    static int count(Context c) {
        int n = 0;
        for (int i = 0; i < HearingScore.MAX_LINES; i++) if (has(c, i)) n++;
        return n;
    }

    /** Deletes every recording (the edited list stays). Returns how many were deleted. */
    static int deleteAll(Context c) {
        int n = 0;
        File[] files = dir(c).listFiles();
        if (files != null) for (File f : files) if (f.getName().endsWith(".wav") && f.delete()) n++;
        return n;
    }

    /**
     * Records one command and saves it as line index. Stops about a second after the speech ends (at most
     * {@link #MAX_MS}). Returns the seconds kept, or 0 when nothing was said. Not on the main thread.
     */
    static double recordLine(Context c, int index, Runnable micOn, BooleanSupplier cancelled) throws IOException {
        short[] pcm = HearingNoise.trim(record(micOn, cancelled), HearingWav.RATE * 3 / 10);
        if (!HearingNoise.hasSpeech(pcm)) return 0;
        HearingWav.write(file(c, index), pcm);
        return pcm.length / (double) HearingWav.RATE;
    }

    private static short[] record(Runnable micOn, BooleanSupplier cancelled) {
        int rate = HearingWav.RATE;
        short[] out = new short[rate * MAX_MS / 1000];
        int min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, 8192));
        if (rec.getState() != AudioRecord.STATE_INITIALIZED) { rec.release(); throw new IllegalStateException("microphone busy"); }
        int got = 0;
        try {
            rec.startRecording();
            if (micOn != null) micOn.run();
            double background = -1;
            boolean spoke = false;
            int quietBlocks = 0, empty = 0;
            short[] block = new short[BLOCK];
            while (got + BLOCK <= out.length && !cancelled.getAsBoolean()) {
                int n = rec.read(block, 0, BLOCK, AudioRecord.READ_BLOCKING);
                if (n < 0) throw new IllegalStateException("microphone error " + n);
                if (n == 0) { if (++empty >= 20) throw new IllegalStateException("microphone busy"); continue; } // a mic that gives nothing would loop forever
                empty = 0;
                System.arraycopy(block, 0, out, got, n);
                got += n;
                double r = HearingNoise.rms(n == BLOCK ? block : java.util.Arrays.copyOf(block, n));
                if (background < 0) background = r;
                boolean loud = r > Math.max(500, background * 3);
                if (loud) { spoke = true; quietBlocks = 0; } else { quietBlocks++; if (!spoke) background = Math.min(background, r) * 0.7 + r * 0.3; }
                if (spoke && quietBlocks >= 10) break; // a second of quiet after the words
            }
        } finally { try { rec.stop(); } catch (Exception ex) { ErrorLog.ignored("HearingRecorder.record", ex); } rec.release(); }
        return java.util.Arrays.copyOf(out, got);
    }
}
