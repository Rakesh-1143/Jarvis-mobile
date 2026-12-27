package com.growthos.jarvis;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;
import android.os.SystemClock;
import java.util.ArrayDeque;

/**
 * Plays Jarvis's voice in real-time talk ({@link Talk}) while it is still arriving, and is silent at once when the owner
 * speaks. It knows what comes out of the speaker at any moment, which is how the owner's voice is told from Jarvis's own.
 */
final class TalkVoice implements Talk.Voice {
    /** Written 20 ms at a time, with about 0.15 s ahead of the speaker. */
    private static final int PIECE = TalkLine.RATE / 50 * 2, AHEAD = TalkLine.RATE * 2 * 3 / 20;
    /** Sound that left the app this long ago, or leaves it this soon, may be in the microphone now (ms). */
    private static final int OLD_MS = 320, SOON_MS = 60;
    private static final int BYTES_PER_MS = TalkLine.RATE * 2 / 1000;

    private final AudioManager sound;
    private final ArrayDeque<byte[]> next = new ArrayDeque<>();
    private final AudioTrack track;
    /** Silence behind the last word (bytes), so a short answer starts too (Android waits for a full buffer) and its end isn't cut off. */
    private final int rest;
    /** A piece of the last second: where it ends (bytes) and how loud it was in each part of its range; null for silence. */
    private static final class Piece { final long end; final float[] db; Piece(long end, float[] db) { this.end = end; this.db = db; } }
    private final ArrayDeque<Piece> loud = new ArrayDeque<>();
    /** Bytes given to the speaker since it was last silent: all, and the silence among them. */
    private long written, silence;
    private boolean writing, released;
    /** Which answer is spoken now ({@link #stop} ends one), and which one the sound being written belongs to. */
    private int run, mine;
    private float volume;
    private long volumeAt = -1000;

    TalkVoice(Context c) {
        sound = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        int least = AudioTrack.getMinBufferSize(TalkLine.RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(TalkLine.RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(Math.max(least, AHEAD)).setTransferMode(AudioTrack.MODE_STREAM).build();
        rest = track.getBufferSizeInFrames() * 2 + PIECE;
        Thread t = new Thread(this::speak, "jarvis-talk");
        t.setPriority(Thread.MAX_PRIORITY - 2);
        t.start();
    }

    @Override public synchronized void play(byte[] pcm) {
        if (released) return;
        next.add(pcm);
        notifyAll();
    }

    @Override public synchronized void stop() {
        next.clear();
        run++;
        writing = false;
        written = silence = 0;
        loud.clear();
        if (released) return;
        try { track.pause(); track.flush(); } catch (IllegalStateException e) { ErrorLog.ignored("TalkVoice.stop", e); }
    }

    @Override public synchronized void release() {
        stop();
        released = true;
        notifyAll();
    }

    /** Its own thread: hands the sound to the speaker piece by piece until it is released. */
    private void speak() {
        try {
            for (byte[] pcm; (pcm = take()) != null; ) {
                for (int at = 0; at < pcm.length && write(pcm, at, Math.min(PIECE, pcm.length - at), false); at += PIECE) { /* the next piece */ }
                for (int at = 0; at < rest && nothingNew() && write(new byte[PIECE], 0, PIECE, true); at += PIECE) { /* silence behind the last word */ }
                synchronized (this) { if (mine == run) writing = false; }
            }
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        catch (RuntimeException e) { ErrorLog.ignored("TalkVoice.speak", e); } // the speaker is gone
        finally {
            synchronized (this) { released = true; writing = false; next.clear(); }
            track.release();
        }
    }

    private synchronized boolean nothingNew() { return next.isEmpty(); }

    /** The next sound, or null when it is over. */
    private synchronized byte[] take() throws InterruptedException {
        while (next.isEmpty() && !released) wait();
        if (released) return null;
        writing = true;
        mine = run;
        return next.poll();
    }

    /** Waits until the speaker has room; false when it was told to be silent meanwhile. */
    private boolean write(byte[] pcm, int at, int n, boolean quiet) {
        synchronized (this) {
            if (mine != run || released) return false;
            if (track.getPlayState() != AudioTrack.PLAYSTATE_PLAYING) track.play();
            written += n;
            if (quiet) silence += n;
            loud.add(new Piece(written, quiet ? null : SoundBands.of24k(pcm, at, at + n)));
            while (loud.size() > 60) loud.poll();
        }
        int done = track.write(pcm, at, n, AudioTrack.WRITE_BLOCKING);
        if (done < 0) throw new IllegalStateException("the speaker stopped (" + done + ")");
        return true;
    }

    /** Bytes that have left the app. */
    private long out() { return Math.min(written, (track.getPlaybackHeadPosition() & 0xffffffffL) * 2); }

    /** The rest of the silence at the end doesn't count as speaking. */
    @Override public synchronized boolean playing() {
        if (released) return false;
        return !next.isEmpty() || writing && written == silence || out() < lastSound();
    }

    /** Where the last sound that isn't silence ends. */
    private long lastSound() {
        long end = 0;
        for (Piece p : loud) if (p.db != null) end = p.end;
        return end;
    }

    @Override public synchronized long played() { return released ? 0 : Math.min(out(), written - silence) / BYTES_PER_MS; }

    @Override public synchronized float[] loudness() {
        float[] most = new float[SoundBands.COUNT];
        java.util.Arrays.fill(most, SoundBands.NONE);
        if (released) return most;
        long at = out();
        for (Piece p : loud) if (p.db != null && p.end > at - OLD_MS * BYTES_PER_MS && p.end - PIECE < at + SOON_MS * BYTES_PER_MS)
            for (int b = 0; b < most.length; b++) most[b] = Math.max(most[b], p.db[b]);
        return most;
    }

    /** The phone's media volume, so turning it up isn't taken for the owner's voice. */
    @Override public float volume() {
        long now = SystemClock.elapsedRealtime();
        if (now - volumeAt < 200 || Build.VERSION.SDK_INT < 28 || sound == null) return volume;
        volumeAt = now;
        float db = sound.getStreamVolumeDb(AudioManager.STREAM_MUSIC, sound.getStreamVolume(AudioManager.STREAM_MUSIC), AudioDeviceInfo.TYPE_BUILTIN_SPEAKER);
        return volume = Math.max(-60f, db); // muted = minus infinity
    }
}
