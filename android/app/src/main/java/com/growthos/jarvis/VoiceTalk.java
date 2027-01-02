package com.growthos.jarvis;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * One answer said with a voice engine. Its words can come bit by bit ({@link #add}), as an AI writes them. They are cut into
 * pieces; one thread makes the sound of the next piece while another plays the one before, so the first words are heard soon
 * and there is no gap between sentences. The owner's own voice is heard while its sentence is still being made, if the phone is
 * quick enough. A new answer, or {@link #stopAll}, ends the one before at once.
 */
final class VoiceTalk {
    /** A few words in one voice; sound or null; on = more sound of the same words as before; rest = from here on the phone's own voice has to speak; no words = the end. */
    private static final class Piece {
        final String words, language, voice;
        short[] sound;
        boolean rest, on;
        Piece(String words, String language, String voice) { this.words = words; this.language = language; this.voice = voice; }
    }

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static volatile int generation;
    private static AudioTrack track;
    /** How long a second of speech takes to make on this phone, in seconds: a ready voice, and the owner's own; 0 = not measured yet. */
    private static volatile float pace, ownPace;
    /** Below this the owner's voice can be heard while it is made. Its first word waits until there is so much sound as the next part takes to make: no gap after it. */
    private static final float QUICK = 0.8f, PART = 0.6f;
    /** Made ahead of what is heard: two pieces, or this many samples (six seconds). More would only be thrown away when he is stopped. */
    private static final int AHEAD = 6 * VoiceModel.RATE;

    private final Context c;
    private final float rate;
    private final String voice;
    private final JarvisVoice.Said said;
    private final int my;
    private final BlockingQueue<Piece> words = new LinkedBlockingQueue<>();
    private final BlockingQueue<Piece> sounds = new LinkedBlockingQueue<>();
    private final AtomicInteger ahead = new AtomicInteger();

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
            String who = p.who == null || !JarvisVoice.others(c) ? voice : p.who.equals(Quoted.OWNER) ? JarvisVoice.mineThere(c) ? JarvisVoice.MINE : voice : VoicePack.READY.installed(c) ? Quoted.voice(p.who, voice) : voice;
            for (String s : VoiceWords.pieces(clean)) {
                String language = VoiceWords.language(s, script);
                // Of Jarvis's voices only the owner's own knows Telugu, so it also says somebody else's Telugu words.
                words.add(new Piece(s, language, language.equals("te") && voice.equals(JarvisVoice.MINE) ? voice : who));
            }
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
                    if (p.voice.equals(JarvisVoice.MINE) && own(p, first)) { if (over()) break; continue; }
                    p.sound = p.voice.equals(JarvisVoice.MINE) ? null : sound(p, first);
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

    /** Hands it to the player, once there is not too much waiting for him. False when the answer was stopped. */
    private boolean pass(Piece p) throws InterruptedException {
        while (!over() && sounds.size() >= 2 && ahead.get() > AHEAD) Thread.sleep(25);
        if (over()) return false;
        if (p.sound != null) ahead.addAndGet(p.sound.length);
        return sounds.add(p);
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

    private String key(Piece p, boolean first) { return first && p.words.length() <= VoiceCache.LONGEST ? p.voice + (p.voice.equals(JarvisVoice.MINE) ? CopyVoice.taken(c) : "") + "|" + rate + "|" + p.words : null; }

    /** One piece in the owner's own voice, handed over part by part as it is made (on a slow phone: when it is all made). False when it can't be said. */
    private boolean own(Piece p, boolean first) throws InterruptedException {
        String key = key(p, first);
        p.sound = key == null ? null : VoiceCache.get(c, key);
        if (p.sound != null) return pass(p) || over();
        try {
            JarvisVoice.Copy v = JarvisVoice.copy(c);
            if (v == null) return false;
            if (ownPace == 0) ownPace = WakeWordService.prefs(c).getFloat(CopyVoice.KEY_PACE, 0.5f);
            Live live = ownPace < QUICK ? new Live(p, (int) (PART * ownPace * VoiceModel.RATE)) : null;
            String t = v.spell.ready(p.words, p.language);
            CopySound.Heard heard = new CopySound.Heard(v.level, rate, !v.own);
            List<short[]> all = new ArrayList<>();
            long from = System.nanoTime();
            CopyModel.Said s = v.model.say(t, CopySpell.longest(t), CopyVoice.chance(t), x -> { short[] h = heard.more(x); all.add(h); if (live != null) live.more(h, false); }, this::over);
            if (over()) return true;
            if (s != null && s.seconds > 1) ownPace = ownPace * 0.7f + 0.3f * (System.nanoTime() - from - (live == null ? 0 : live.waited)) / 1e9f / s.seconds;
            short[] end = heard.end();
            all.add(end);
            if (live != null) live.more(end, true);
            p.sound = joined(all); // no letters in it ("..."): a short silence
            if (key != null && s != null && s.whole) VoiceCache.put(c, key, p.sound);
            return live != null && live.begun || pass(p) || over();
        } catch (InterruptedException ex) { throw ex;
        } catch (Throwable ex) { ErrorLog.ignored("VoiceTalk.own", ex); return false; }
    }

    /** Hands a piece over while it is being made. */
    private final class Live {
        private final Piece p;
        private final int enough;
        private final List<short[]> held = new ArrayList<>();
        boolean begun;
        /** How long the maker had to wait for the player, in nanoseconds. */
        long waited;

        Live(Piece p, int enough) { this.p = p; this.enough = enough; }

        void more(short[] s, boolean last) {
            held.add(s);
            int n = 0;
            for (short[] h : held) n += h.length;
            if (n == 0 || !begun && !last && n < enough) return;
            Piece x = new Piece(p.words, p.language, p.voice);
            x.sound = joined(held);
            x.on = begun;
            held.clear();
            begun = true;
            long from = System.nanoTime();
            try { pass(x); } catch (InterruptedException ex) { ErrorLog.ignored("VoiceTalk.Live", ex); }
            waited += System.nanoTime() - from;
        }
    }

    private static short[] joined(List<short[]> parts) {
        int n = 0;
        for (short[] s : parts) n += s.length;
        short[] out = new short[n == 0 ? VoiceModel.RATE / 20 : n];
        n = 0;
        for (short[] s : parts) { System.arraycopy(s, 0, out, n, s.length); n += s.length; }
        return out;
    }

    /** The sound of one piece in a ready voice, or null when the engine can't say it. */
    private short[] sound(Piece p, boolean first) {
        if (p.language.equals("te")) return null; // the engine knows no Telugu
        String key = key(p, first);
        short[] kept = key == null ? null : VoiceCache.get(c, key);
        if (kept != null) return kept;
        try {
            VoiceModel m = JarvisVoice.model(c);
            if (m == null || !m.reads(p.words)) return null;
            long t = System.nanoTime();
            float[] s = m.say(p.language.equals("en") ? SayNumbers.words(p.words) : SayNumbers.hindi(p.words), p.language, JarvisVoice.style(m, p.voice), rate, VoiceModel.rounds(pace), this::over);
            if (s == null) return over() ? null : new short[VoiceModel.RATE / 20]; // no letters in it ("..."): a short silence
            if (s.length > VoiceModel.RATE) { float now = (System.nanoTime() - t) / 1e9f * VoiceModel.RATE / s.length; pace = pace == 0 ? now : pace * 0.7f + now * 0.3f; }
            short[] out = VoiceSound.finished(s);
            if (key != null) VoiceCache.put(c, key, out);
            return out;
        } catch (Throwable ex) { ErrorLog.ignored("VoiceTalk.sound", ex); return null; }
    }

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
                if (said.shown() && !p.on) main.post(() -> { if (!over()) VoiceBus.saying(now, -1); });
                if (before != null && !p.on) written += write(t, VoiceSound.pause(before));
                ahead.addAndGet(-p.sound.length);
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
