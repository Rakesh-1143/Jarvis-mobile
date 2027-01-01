package com.growthos.jarvis;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Random;

/**
 * The voice Jarvis speaks with: the phone's own (nothing to download), one of ten ready voices ({@link VoiceList}), a copy of
 * the owner's voice made from a short recording, or the voice they trained in Colab ({@link MyVoice}). The ready voices and
 * the copy run on the phone ({@link VoiceModel}, files in {@link VoicePack}); {@link VoiceTalk} says an answer with them.
 */
final class JarvisVoice {
    private JarvisVoice() { }

    static final String KEY = "jarvis_voice", KEY_EACH = "jarvis_voice_each", KEY_OTHERS = "jarvis_voice_others";
    static final String PHONE = "phone", MINE = "mine", TRAINED = "trained";
    private static final String MINE_FILE = "own_voice.json", KEY_MINE_NAME = "own_voice_name";

    private static SharedPreferences prefs(Context c) { return WakeWordService.prefs(c); }

    // ---- Which voice ----

    /** What Jarvis speaks with now: PHONE, MINE, TRAINED or the id of a ready voice. A voice whose files are gone counts as PHONE. */
    static String picked(Context c) {
        String v = prefs(c).getString(KEY, "");
        if (v.isEmpty()) return MyVoice.on(c) ? TRAINED : PHONE; // chosen before there were more voices
        if (v.equals(TRAINED)) return MyVoice.installed(c) ? TRAINED : PHONE;
        if (v.equals(PHONE) || !VoicePack.installed(c)) return PHONE;
        if (v.equals(MINE)) return mineThere(c) ? MINE : PHONE;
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
        if (!each(c) || v.equals(PHONE) || v.equals(TRAINED)) return v;
        return lastEach = another(lastEach == null ? v : lastEach, any.nextInt(Integer.MAX_VALUE));
    }

    /** The voice of the last answer becomes the one and only ("keep this voice"). */
    static synchronized void keepThis(Context c) {
        if (each(c) && lastEach != null && engine(c)) pick(c, lastEach);
        prefs(c).edit().putBoolean(KEY_EACH, false).apply();
    }

    /** One of the ready voices that is not this one. Plain Java (unit-tested). */
    static String another(String than, int number) {
        int n = VoiceList.ALL.size(), i = Math.floorMod(number, n);
        String id = VoiceList.ALL.get(i).id;
        return id.equals(than) ? VoiceList.ALL.get((i + 1) % n).id : id;
    }

    /** Google's voice for live talk that is most like the picked one. The owner's own voice stays on the phone, so it has none. */
    static String live(Context c) {
        VoiceList.Voice v = VoiceList.byId(forAnswer(c));
        return v == null ? TalkLine.VOICE : v.live;
    }

    // ---- The owner's own voice, from a voice file ----

    private static File mine(Context c) { return new File(c.getFilesDir(), MINE_FILE); }
    static boolean mineThere(Context c) { return mine(c).isFile(); }
    static String mineName(Context c) { return prefs(c).getString(KEY_MINE_NAME, "your voice"); }

    /** Keeps a voice file the owner chose. Null when it is good, else why not. */
    static String addMine(Context c, InputStream in, String name) {
        try {
            byte[] all = MyVoice.read(in, 4_000_000);
            if (all == null) return "this file is too big for a voice file";
            String json = new String(all, StandardCharsets.UTF_8);
            VoiceStyle.read(json);
            File tmp = new File(c.getFilesDir(), MINE_FILE + ".tmp");
            try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(all); }
            if (!tmp.renameTo(mine(c))) return "couldn't save the voice";
            VoiceCache.clear(c);
            prefs(c).edit().putString(KEY_MINE_NAME, name == null || name.isEmpty() ? "your voice" : name).apply();
            return null;
        } catch (IllegalArgumentException e) { return e.getMessage();
        } catch (IOException | RuntimeException e) { return "couldn't read the file"; }
    }

    static void removeMine(Context c) {
        if (picked(c).equals(MINE)) pick(c, PHONE);
        if (!mine(c).delete()) ErrorLog.ignored("JarvisVoice.removeMine", new IOException("file not there"));
        VoiceCache.clear(c);
    }

    // ---- The engine ----

    private static final Object lock = new Object();
    private static volatile VoiceModel model;
    /** The engine failed to start once: not tried again until the files are downloaded again. */
    private static volatile boolean broken;
    /** Answers being made right now; the engine is never freed while one is. */
    static final NativeHold hold = new NativeHold();
    private static final Handler main = new Handler(Looper.getMainLooper());

    /** Loads the engine (one to three seconds on a phone). Blocking. Null when it can't. */
    static VoiceModel model(Context c) {
        synchronized (lock) {
            if (model != null) return model;
            if (broken || !VoicePack.installed(c)) return null;
            try { model = new VoiceModel(VoicePack.dir(c), 2); }
            catch (Throwable t) { broken = true; ErrorLog.ignored("JarvisVoice.model", t); }
            return model;
        }
    }

    /** How a voice sounds, for the engine. */
    static VoiceStyle style(Context c, VoiceModel m, String voice) throws IOException {
        if (voice.equals(MINE)) return VoiceStyle.read(new String(Files.readAllBytes(mine(c).toPath()), StandardCharsets.UTF_8));
        VoiceList.Voice v = VoiceList.byId(voice);
        return m.ready(v == null ? 0 : v.row);
    }

    /** Loads the picked voice in the background, so that the first answer comes sooner. */
    static void warmUp(Context c) {
        String v = picked(c);
        if (v.equals(PHONE)) return;
        if (v.equals(TRAINED)) { MyVoice.warmUp(c); return; }
        if (model != null) return;
        Context app = c.getApplicationContext();
        new Thread(() -> model(app), "jarvis-voice-load").start();
    }

    static boolean loaded() { return model != null || MyVoice.loaded(); }

    /** Lets the voice go when nothing is being said ({@link RamSaver}); the next answer loads it again. */
    static void releaseIfIdle() {
        MyVoice.releaseIfIdle();
        synchronized (lock) { if (model != null && hold.idle()) { model.close(); model = null; } }
    }

    /** Stops talking and lets the voice go; a sentence still being made frees it as it ends. */
    static void release() {
        stop();
        MyVoice.release();
        synchronized (lock) { VoiceModel old = model; model = null; if (old != null) hold.free(old::close); }
    }

    /** Takes the downloaded voices off the phone; the owner's own voice file stays, for the next time. */
    static void remove(Context c) {
        if (engine(c)) pick(c, PHONE);
        release();
        VoicePack.delete(c);
        VoiceCache.clear(c);
    }

    /** Gets the voices; done (main thread) gets null when they can be used, else why not. */
    static void download(Context c, java.util.function.Consumer<String> done) {
        VoicePack.download(c, err -> { if (err == null) broken = false; main.post(() -> done.accept(err)); });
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
        if (voice.equals(TRAINED)) { VoiceTalk.stopAll(); MyVoice.speak(c, text, rate, ok -> { if (ok) said.all(); else said.rest(text); }); return; }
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
