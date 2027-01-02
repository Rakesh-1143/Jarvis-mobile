package com.growthos.jarvis;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import java.util.Random;

/**
 * The voice Jarvis speaks with: the phone's own (nothing to download), one of ten ready voices ({@link VoiceList}), a copy of
 * the owner's voice made from a short recording ({@link CopyVoice}), or the voice they trained in Colab ({@link MyVoice}). The
 * ready voices and the copy run on the phone, each with an engine of its own ({@link VoiceModel}, {@link CopyModel}; files in
 * {@link VoicePack}); {@link VoiceTalk} says an answer with them.
 */
final class JarvisVoice {
    private JarvisVoice() { }

    static final String KEY = "jarvis_voice", KEY_EACH = "jarvis_voice_each", KEY_OTHERS = "jarvis_voice_others";
    static final String PHONE = "phone", MINE = "mine", TRAINED = "trained";

    private static SharedPreferences prefs(Context c) { return WakeWordService.prefs(c); }

    // ---- Which voice ----

    /** What Jarvis speaks with now: PHONE, MINE, TRAINED or the id of a ready voice. A voice whose files are gone counts as PHONE. */
    static String picked(Context c) {
        String v = prefs(c).getString(KEY, "");
        if (v.isEmpty()) return MyVoice.on(c) ? TRAINED : PHONE; // chosen before there were more voices
        if (v.equals(TRAINED)) return MyVoice.installed(c) ? TRAINED : PHONE;
        if (v.equals(MINE)) return mineThere(c) ? MINE : PHONE;
        if (v.equals(PHONE) || !VoicePack.READY.installed(c)) return PHONE;
        return VoiceList.byId(v) == null ? PHONE : v;
    }

    static void pick(Context c, String voice) {
        prefs(c).edit().putString(KEY, voice).apply();
        if (!voice.equals(PHONE)) warmUp(c);
    }

    /** False: the phone's own voice speaks. */
    static boolean on(Context c) { return !PHONE.equals(picked(c)); }

    /** The engine here makes the sound (not the phone, and not the voice trained in Colab). */
    static boolean engine(Context c) { String v = picked(c); return !v.equals(PHONE) && !v.equals(TRAINED); }

    /** The picked voice can say this itself. Only the copy of the owner's voice speaks Telugu; else the phone's own voice says it. */
    static boolean speaks(Context c, String language) { return !"te".equals(language) || picked(c).equals(MINE); }

    /** "Lily · Bright and cheerful", "Your own voice", "The phone's voice". */
    static String about(String voice) {
        VoiceList.Voice v = VoiceList.byId(voice);
        return v != null ? v.name + " · " + v.about : voice.equals(PHONE) ? "The phone's voice" : "Your own voice";
    }

    static boolean each(Context c) { return prefs(c).getBoolean(KEY_EACH, false); }
    static boolean others(Context c) { return prefs(c).getBoolean(KEY_OTHERS, true); }

    private static String lastEach;
    private static final Random any = new Random();

    /** The voice for one answer: the picked one, or with "a new voice for each answer" another one than last time. */
    static synchronized String forAnswer(Context c) {
        String v = picked(c);
        if (!each(c) || v.equals(PHONE) || v.equals(TRAINED) || !VoicePack.READY.installed(c)) return v;
        return lastEach = VoiceList.another(lastEach == null ? v : lastEach, any.nextInt(Integer.MAX_VALUE));
    }

    /** The voice of the last answer becomes the one and only ("keep this voice"). */
    static synchronized void keepThis(Context c) {
        if (each(c) && lastEach != null && engine(c)) pick(c, lastEach);
        prefs(c).edit().putBoolean(KEY_EACH, false).apply();
    }

    /** Google's voice for live talk that is most like the picked one. The owner's own voice stays on the phone, so it has none. */
    static String live(Context c) {
        VoiceList.Voice v = VoiceList.byId(forAnswer(c));
        return v == null ? TalkLine.VOICE : v.live;
    }

    /** A copy of the owner's voice is there, with its engine. */
    static boolean mineThere(Context c) { return CopyVoice.there(c) && VoicePack.COPY.installed(c); }

    /** Takes the copy of the owner's voice and its engine off the phone. */
    static void removeMine(Context c) {
        if (picked(c).equals(MINE)) pick(c, PHONE);
        release();
        CopyVoice.remove(c);
        VoicePack.COPY.delete(c);
        VoiceCache.clear(c);
    }

    // ---- The engines ----

    private static final Object lock = new Object();
    private static volatile VoiceModel model;
    private static volatile Copy copy;
    /** An engine failed to start once: not tried again until its files are downloaded again. */
    private static volatile boolean broken, copyBroken;
    /** Answers being made right now; an engine is never freed while one is. */
    static final NativeHold hold = new NativeHold();
    private static final Handler main = new Handler(Looper.getMainLooper());

    /** Loads the engine of the ready voices (one to three seconds on a phone). Blocking. Null when it can't. */
    static VoiceModel model(Context c) {
        synchronized (lock) {
            if (model != null) return model;
            if (broken || !VoicePack.READY.installed(c)) return null;
            try { model = new VoiceModel(VoicePack.READY.dir(c), 2); }
            catch (Throwable t) { broken = true; ErrorLog.ignored("JarvisVoice.model", t); }
            return model;
        }
    }

    /** The engine of the owner's own voice, ready to speak in one of the copies of it, and what it needs to write the words. */
    static final class Copy implements AutoCloseable {
        final CopyModel model;
        final CopySpell spell;
        final int take;
        final float level;
        /** It speaks with networks that were made for the owner's voice ({@link CopyFile}). */
        final boolean own;
        Copy(CopyModel model, CopySpell spell, int take, float level, boolean own) { this.model = model; this.spell = spell; this.take = take; this.level = level; this.own = own; }
        @Override public void close() { model.close(); }
    }

    /** As {@link #model}, for the owner's own voice. */
    static Copy copy(Context c) {
        synchronized (lock) {
            int take = CopyVoice.taken(c);
            Copy old = copy;
            if (old != null && old.take == take) return old;
            if (copyBroken || !mineThere(c)) return null;
            CopyModel m = old == null ? null : old.model;
            try {
                java.util.List<CopyVoice.Take> all = CopyVoice.read(c);
                CopyVoice.Take v = all.get(Math.min(take, all.size() - 1));
                CopySpell s = old != null ? old.spell : new CopySpell(new java.io.File(VoicePack.COPY.dir(c), CopyModel.ENGLISH));
                CopyFile.Networks own = CopyVoice.networks(c);
                if (m == null) m = new CopyModel(VoicePack.COPY.dir(c), own, prefs(c).getInt(CopyVoice.KEY_THREADS, 2));
                m.take(v.rows);
                copy = new Copy(m, s, take, v.level, own != null);
            } catch (Throwable t) { copyBroken = true; copy = null; if (m != null) m.close(); ErrorLog.ignored("JarvisVoice.copy", t); }
            return copy;
        }
    }

    /** The owner's voice was learned anew: the next answer is in it. */
    static void renewed() {
        synchronized (lock) {
            Copy old = copy;
            copy = null;
            copyBroken = false;
            if (old != null) hold.free(old::close);
        }
    }

    /** How a ready voice sounds, for its engine. */
    static VoiceStyle style(VoiceModel m, String voice) {
        VoiceList.Voice v = VoiceList.byId(voice);
        return m.ready(v == null ? 0 : v.row);
    }

    /** Loads the picked voice in the background, so that the first answer comes sooner. */
    static void warmUp(Context c) {
        String v = picked(c);
        if (v.equals(PHONE)) return;
        if (v.equals(TRAINED)) { MyVoice.warmUp(c); return; }
        boolean mine = v.equals(MINE);
        if (mine ? copy != null : model != null) return;
        Context app = c.getApplicationContext();
        new Thread(() -> { if (mine) copy(app); else model(app); }, "jarvis-voice-load").start();
    }

    static boolean loaded() { return model != null || copy != null || MyVoice.loaded(); }

    /** Lets the voice go when nothing is being said ({@link RamSaver}); the next answer loads it again. */
    static void releaseIfIdle() {
        MyVoice.releaseIfIdle();
        synchronized (lock) {
            if (!hold.idle()) return;
            if (model != null) { model.close(); model = null; }
            if (copy != null) { copy.close(); copy = null; }
        }
    }

    /** Stops talking and lets the voice go; a sentence still being made frees it as it ends. */
    static void release() {
        stop();
        MyVoice.release();
        synchronized (lock) {
            VoiceModel old = model;
            Copy mine = copy;
            model = null;
            copy = null;
            if (old != null) hold.free(old::close);
            if (mine != null) hold.free(mine::close);
        }
    }

    /** Takes the downloaded voices off the phone; the owner's own voice stays. */
    static void remove(Context c) {
        if (engine(c) && !picked(c).equals(MINE)) pick(c, PHONE);
        release();
        VoicePack.READY.delete(c);
        VoiceCache.clear(c);
    }

    /** Gets the ready voices; done (main thread) gets null when they can be used, else why not. */
    static void download(Context c, java.util.function.Consumer<String> done) {
        VoicePack.READY.download(c, err -> { if (err == null) broken = false; main.post(() -> done.accept(err)); });
    }

    // ---- The download for the owner's own voice: its engine, and the model that judges how alike two voices are ----

    static boolean copyReady(Context c) { return VoicePack.COPY.installed(c) && OwnerVoice.installed(c); }

    static boolean copyComing() { return VoicePack.COPY.downloading() || OwnerVoice.downloading(); }

    /** What is still to come, for the button: "166 MB". */
    static String copySize(Context c) { return Math.round(((VoicePack.COPY.installed(c) ? 0 : VoicePack.COPY.bytes()) + (OwnerVoice.installed(c) ? 0 : OwnerVoice.MODEL_BYTES)) / 1e6) + "\u00a0MB"; }

    /** 0 to 100, over both. */
    static int copyProgress(Context c) {
        long first = VoicePack.COPY.bytes(), second = OwnerVoice.MODEL_BYTES;
        if (VoicePack.COPY.downloading()) return (int) (VoicePack.COPY.progress * first / (OwnerVoice.installed(c) ? first : first + second));
        return (int) ((first * 100 + OwnerVoice.progress * second) / (first + second));
    }

    static void copyDownload(Context c, java.util.function.Consumer<String> done) {
        Context app = c.getApplicationContext();
        java.util.function.Consumer<String> then = err -> main.post(() -> done.accept(err));
        java.util.function.Consumer<String> judge = err -> { if (err == null) copyBroken = false; if (err != null || OwnerVoice.installed(app)) then.accept(err); else OwnerVoice.download(app, then); };
        if (VoicePack.COPY.installed(app)) judge.accept(null); else VoicePack.COPY.download(app, judge);
    }

    // ---- Talking ----

    /** What happens to words given to a voice. Main thread; exactly one of the three. */
    interface Said {
        void all();
        /** The voice could not say these (Telugu letters, or the engine failed): the phone's own voice has to. */
        void rest(String words);
        /** Stopped, or something newer is being said. */
        default void cut() { }
        /** Show the words while they are heard (the caption, the eyes). */
        default boolean shown() { return true; }
    }

    /** One of these voices is speaking, or about to. */
    static boolean talking() { return VoiceTalk.talking() || MyVoice.talking(); }

    /** Says it in the picked voice, which is not the phone's. */
    static void speak(Context c, String text, float rate, Said said) { speak(c, text, rate, forAnswer(c), said); }

    static void speak(Context c, String text, float rate, String voice, Said said) {
        if (voice.equals(TRAINED)) { VoiceTalk.stopAll(); MyVoice.speak(c, Quoted.plain(text), rate, ok -> { if (ok) said.all(); else said.rest(text); }); return; }
        VoiceTalk t = new VoiceTalk(c, rate, voice, said);
        t.add(text);
        t.end();
    }

    /** Stops what is being said now. */
    static void stop() {
        VoiceTalk.stopAll();
        MyVoice.stop();
    }
}
