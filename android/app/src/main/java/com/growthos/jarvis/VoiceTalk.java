package com.growthos.jarvis;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * One answer said with the voice engine. Its words can come bit by bit ({@link #add}), as an AI writes them. They are cut into
 * pieces; one thread makes the sound of the next piece while another plays the one before, so the first words are heard soon
 * and there is no gap between sentences. A new answer, or {@link #stopAll}, ends the one before at once.
 */
final class VoiceTalk {
    /** A few words in one voice; sound or null; rest = from here on the phone's own voice has to speak; neither = the end. */
    private static final class Piece {
        final String words, language, voice;
        short[] sound;
        boolean rest;
        Piece(String words, String language, String voice) { this.words = words; this.language = language; this.voice = voice; }
    }

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static volatile int generation;
    private static AudioTrack track;
    /** How long a second of speech takes to make on this phone, in seconds; 0 = not measured yet. */
    private static volatile float pace;

    private final Context c;
    private final float rate;
    private final String voice;
    private final JarvisVoice.Said said;
    private final int my;
    private final BlockingQueue<Piece> words = new LinkedBlockingQueue<>();
    /** Made ahead of what is heard: two pieces are enough, and keep little in memory. */
    private final BlockingQueue<Piece> sounds = new ArrayBlockingQueue<>(2);

    /** Ends what is being said now, and says what comes in this voice: the id of a ready voice, or {@link JarvisVoice#MINE}. */
    VoiceTalk(Context context, float rate, String voice, JarvisVoice.Said said) {
        c = context.getApplicationContext();
        this.rate = Math.max(0.6f, Math.min(2f, rate));
        this.voice = voice;
        this.said = said;
        MyVoice.stop();
        synchronized (VoiceTalk.class) { my = now = ++generation; quiet(); }
        new Thread(this::make, "jarvis-voice-make").start();
        new Thread(this::play, "jarvis-voice-play").start();
    }

    static void stopAll() { synchronized (VoiceTalk.class) { generation++; quiet(); } }

    private static void quiet() {
        AudioTrack t = track;
        if (t != null) try { t.pause(); t.flush(); } catch (Exception ex) { ErrorLog.ignored("VoiceTalk.quiet", ex); }
    }

    private boolean over() { return generation != my; }

    /** The answer being said now: its generation, or 0. */
    private static volatile int now;
    static boolean talking() { return now != 0 && now == generation; }

    /** More words of this answer. */
    void add(String text) {
        for (Quoted.Part p : Quoted.parts(text)) {
            String clean = SayClean.forVoiceOnly(p.words), script = SayClean.scriptLanguage(clean);
            String who = p.who == null || !JarvisVoice.others(c) ? voice : Quoted.voice(p.who, voice);
            for (String s : VoiceWords.pieces(clean)) words.add(new Piece(s, script == null ? "en" : script, who));
        }
    }

    /** No more words come. */
    void end() { words.add(new Piece(null, null, null)); }

    // ---- Making ----

    private void make() {
        JarvisVoice.hold.begin(); // before the engine is asked for, so it is not let go meanwhile
        try {
            boolean first = true;
            for (Piece p; (p = next(words)) != null; first = false) {
                if (p.words != null && !p.rest) {
                    p.sound = sound(p, first);
                    if (p.sound == null && !over()) rest(p);
                }
                if (over() || !pass(p) || p.words == null || p.rest) break;
            }
        } catch (InterruptedException ex) { ErrorLog.ignored("VoiceTalk.make", ex);
        } finally { JarvisVoice.hold.end(); }
    }

    /** The next one, waited for; null when the answer was stopped. */
    private Piece next(BlockingQueue<Piece> q) throws InterruptedException {
        Piece p = null;
        while (!over() && p == null) p = q.poll(100, TimeUnit.MILLISECONDS);
        return over() ? null : p;
    }

    private boolean pass(Piece p) throws InterruptedException {
        while (!over()) if (sounds.offer(p, 100, TimeUnit.MILLISECONDS)) return true;
        return false;
    }

    /** From this piece on the phone's own voice speaks: all that is still to come goes into it. */
    private void rest(Piece p) throws InterruptedException {
        StringBuilder all = new StringBuilder(p.words);
        for (Piece n; (n = next(words)) != null && n.words != null; ) all.append(' ').append(n.words);
        Piece r = new Piece(all.toString(), null, null);
        r.rest = true;
        pass(r);
        p.rest = true;
    }

    /** The sound of one piece, or null when the engine can't say it. */
    private short[] sound(Piece p, boolean first) {
        if (p.language.equals("te")) return null; // the engine knows no Telugu
        String key = first && p.words.length() <= VoiceCache.LONGEST ? p.voice + "|" + rate + "|" + p.words : null;
        short[] kept = key == null ? null : VoiceCache.get(c, key);
        if (kept != null) return kept;
        try {
            VoiceModel m = JarvisVoice.model(c);
            if (m == null) return null;
            long t = System.nanoTime();
            float[] s = m.say(p.language.equals("en") ? SayNumbers.words(p.words) : p.words, p.language, JarvisVoice.style(c, m, p.voice), rate, rounds(pace), this::over);
            if (s == null) return over() ? null : new short[VoiceModel.RATE / 20]; // no letters in it ("..."): a short silence
            if (s.length > VoiceModel.RATE) { float now = (System.nanoTime() - t) / 1e9f * VoiceModel.RATE / s.length; pace = pace == 0 ? now : pace * 0.7f + now * 0.3f; }
            short[] out = VoiceSound.finished(s);
            if (key != null) VoiceCache.put(c, key, out);
            return out;
        } catch (Throwable ex) { ErrorLog.ignored("VoiceTalk.sound", ex); return null; }
    }

    /** On a slow phone fewer rounds, so that a sentence is ready before the one before it ends. */
    static int rounds(float pace) { return pace > 0.95f ? VoiceModel.FEWEST : pace > 0.75f ? VoiceModel.ROUNDS - 1 : VoiceModel.ROUNDS; }

    // ---- Playing ----

    private void play() {
        String rest = null;
        try {
            AudioTrack t = null;
            long written = 0;
            String before = null;
            for (Piece p; (p = next(sounds)) != null && p.words != null; before = p.words) {
                if (p.rest) { rest = p.words; break; }
                if (t == null && (t = open()) == null) { rest = p.words; break; }
                final String now = p.words;
                if (said.shown()) main.post(() -> { if (!over()) VoiceBus.saying(now, -1); });
                if (before != null) written += write(t, VoiceSound.pause(before));
                written += write(t, p.sound);
            }
            if (t != null && !over()) {
                // Android starts to play only when the track's buffer is full, so a short answer is filled up with silence.
                int fill = t.getBufferSizeInFrames() + 441;
                if (written < fill) write(t, new short[(int) (fill - written)]);
                long until = System.currentTimeMillis() + 3000 + written * 1000L / VoiceModel.RATE;
                while (!over() && (t.getPlaybackHeadPosition() & 0xffffffffL) < written && System.currentTimeMillis() < until) Thread.sleep(25);
            }
        } catch (Throwable ex) { ErrorLog.ignored("VoiceTalk.play", ex); }
        final String left = rest;
        main.post(() -> {
            boolean cut = over();
            if (now == my) now = 0;
            if (cut) said.cut(); else if (left == null) said.all(); else said.rest(left);
        });
    }

    /** All of it, or what was heard until it was stopped. */
    private int write(AudioTrack t, short[] pcm) {
        int at = 0;
        while (at < pcm.length && !over()) { int n = t.write(pcm, at, Math.min(4410, pcm.length - at)); if (n <= 0) break; at += n; }
        return at;
    }

    /** The track, empty and playing; null when stopped meanwhile. */
    private AudioTrack open() {
        synchronized (VoiceTalk.class) {
            if (over()) return null;
            if (track == null) {
                int least = AudioTrack.getMinBufferSize(VoiceModel.RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
                track = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                        .setAudioFormat(new AudioFormat.Builder().setSampleRate(VoiceModel.RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                        .setBufferSizeInBytes(Math.max(least, VoiceModel.RATE / 2)) // a quarter of a second
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build();
            }
            track.pause();
            track.flush();
            track.play();
            return track;
        }
    }
}
