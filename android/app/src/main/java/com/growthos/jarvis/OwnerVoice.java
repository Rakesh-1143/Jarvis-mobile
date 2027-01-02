package com.growthos.jarvis;

import android.content.Context;
import android.content.SharedPreferences;
import com.k2fsa.sherpa.onnx.OnlineStream;
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractor;
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.List;
import java.util.Locale;

/**
 * Voice ID: Jarvis answers only its owner. The owner says a few phrases once ({@link OwnerVoiceActivity}); each is
 * turned into a voiceprint by a small speaker model running on the phone (3D-Speaker CAM++, Apache-2.0, about 30 MB,
 * downloaded once on request and checked by SHA-256). After that, every "Hey Jarvis", and every command in conversation
 * mode, is compared with those voiceprints and ignored when it isn't the owner.
 *
 * Only the voiceprints (numbers, not sound) are saved, in this app's private folder. No audio is saved or sent.
 * The rules live in {@link SpeakerCheck}.
 */
final class OwnerVoice {
    static final String KEY_ON = "owner_voice_on", KEY_LEVEL = "owner_voice_level", KEY_AT = "owner_voice_at", KEY_NOISY = "noisy_place";
    private static final String DIR = "owner_voice", PROFILE = "owner_voice.bin";
    /** Sound checked for "is it the owner?" when Jarvis wakes: the last 1.6 s, which holds "Hey Jarvis". */
    static final int WAKE_CHECK_CHUNKS = 20;
    static final String MODEL = "3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx";
    static final long MODEL_BYTES = 29596979L;
    static final String MODEL_SHA256 = "98daf9bcf1c8abf3db374fec4c27a5eda7c58705bb3f180d057b085a72a88bb5";
    /** The model's GitHub release, then its Hugging Face copy. The SHA-256 check means a copy can't change it. */
    private static final String[] URLS = {
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/speaker-recongition-models/" + MODEL,
            "https://huggingface.co/csukuangfj/speaker-embedding-models/resolve/main/" + MODEL,
    };

    private static final Object lock = new Object();
    private static volatile SpeakerEmbeddingExtractor extractor;
    private static volatile boolean loadFailed, downloading;
    static volatile int progress;
    static volatile String lastError;
    /** The last check, for the live view on the setup screen. NaN = nothing checked yet. */
    static volatile float lastScore = Float.NaN;
    static volatile boolean lastAccepted = true;
    static volatile long lastCheckAt;

    private OwnerVoice() { }

    private static SharedPreferences prefs(Context c) { return WakeWordService.prefs(c); }

    static File modelFile(Context c) { return new File(new File(c.getFilesDir(), DIR), MODEL); }

    static File profileFile(Context c) { return new File(c.getFilesDir(), PROFILE); }

    static boolean installed(Context c) { return modelFile(c).length() == MODEL_BYTES && new File(modelFile(c).getParentFile(), ".verified-v1").exists(); }

    static boolean enrolled(Context c) { return profileFile(c).isFile(); }

    /** Voice ID is set up and switched on. */
    static boolean on(Context c) { return installed(c) && enrolled(c) && prefs(c).getBoolean(KEY_ON, true); }

    static void setOn(Context c, boolean on) { prefs(c).edit().putBoolean(KEY_ON, on).apply(); }

    static SpeakerCheck.Level level(Context c) { return SpeakerCheck.level(prefs(c).getString(KEY_LEVEL, null)); }

    static void setLevel(Context c, SpeakerCheck.Level l) { prefs(c).edit().putString(KEY_LEVEL, l.name()).apply(); }

    /** Noisy place mode: noise filter always on, and Jarvis wakes only for a voice clearly louder than the room. */
    static boolean noisy(Context c) { return prefs(c).getBoolean(KEY_NOISY, false); }

    static void setNoisy(Context c, boolean on) { prefs(c).edit().putBoolean(KEY_NOISY, on).apply(); }

    static boolean downloading() { return downloading; }

    // ---------- model ----------

    /** Downloads and checks the speaker model in the background; done gets null when ready, or a short reason. */
    static void download(Context c, java.util.function.Consumer<String> done) {
        if (downloading) return;
        downloading = true;
        progress = 0;
        final Context app = c.getApplicationContext();
        new Thread(() -> {
            String err;
            try { err = downloadNow(app); } catch (Throwable t) { err = t.getClass().getSimpleName(); }
            finally { downloading = false; }
            lastError = err;
            if (done != null) done.accept(err);
        }, "jarvis-owner-voice-download").start();
    }

    private static String downloadNow(Context c) {
        File out = modelFile(c), dir = out.getParentFile(), ok = new File(dir, ".verified-v1");
        if (!dir.isDirectory() && !dir.mkdirs()) return "Could not make a folder on the phone";
        ok.delete();
        if (!(out.length() == MODEL_BYTES && MODEL_SHA256.equals(FastEars.sha256(out)))) {
            String why = "no internet";
            boolean good = false;
            for (String url : URLS) {
                why = FastEars.fetch(url, out, got -> progress = (int) (got * 100 / MODEL_BYTES));
                if (why == null && out.length() == MODEL_BYTES && MODEL_SHA256.equals(FastEars.sha256(out))) { good = true; break; }
                if (why == null) why = "file check failed";
                out.delete();
            }
            if (!good) return "Download failed (" + why + ")";
        }
        try { if (!ok.createNewFile() && !ok.exists()) return "Could not save"; } catch (java.io.IOException e) { return "Could not save"; }
        loadFailed = false;
        progress = 100;
        return null;
    }

    /** Loads the speaker model (well under a second). Blocking. Null if it can't load. */
    private static SpeakerEmbeddingExtractor extractor(Context c) {
        synchronized (lock) {
            if (extractor != null) return extractor;
            if (loadFailed || !installed(c)) return null;
            SpeakerEmbeddingExtractorConfig cfg = new SpeakerEmbeddingExtractorConfig(modelFile(c).getAbsolutePath(), 1, false, "cpu");
            try { extractor = new SpeakerEmbeddingExtractor(null, cfg); }
            catch (Throwable t) { extractor = null; loadFailed = true; lastError = "Voice ID could not start: " + t.getClass().getSimpleName(); }
            return extractor;
        }
    }

    static void warmUp(Context c) {
        final Context app = c.getApplicationContext();
        new Thread(() -> extractor(app), "jarvis-owner-voice-load").start();
    }

    static boolean loaded() { return extractor != null; }

    static void release() {
        synchronized (lock) {
            if (extractor != null) { try { extractor.release(); } catch (Throwable ex) { ErrorLog.ignored("OwnerVoice.release", ex); } extractor = null; }
        }
    }

    /**
     * The voiceprint of 16 kHz sound (only its voiced part is used). Null when there is too little voice to judge or
     * the model can't run. Blocking: about 50-200 ms for 2 s of sound on a mid-range phone.
     */
    static float[] voiceprint(Context c, short[] pcm, int len) {
        short[] v = SpeakerCheck.voiced(pcm, len, WakeWordEngine.CHUNK);
        if (v.length < SpeakerCheck.MIN_VOICED_SAMPLES) return null;
        float[] f = new float[v.length];
        for (int i = 0; i < v.length; i++) f[i] = v[i] / 32768f;
        // Fetch and use the model under one lock, so "Delete my voice ID" (release) can't free it mid-check.
        synchronized (lock) {
            SpeakerEmbeddingExtractor ex = extractor(c);
            if (ex == null) return null;
            OnlineStream s = null;
            try {
                s = ex.createStream();
                s.acceptWaveform(f, FastEars.SAMPLE_RATE);
                s.inputFinished();
                if (!ex.isReady(s)) return null;
                return SpeakerCheck.unit(ex.compute(s));
            } catch (Throwable t) {
                ErrorLog.ignored("OwnerVoice.voiceprint", t);
                return null;
            } finally {
                if (s != null) try { s.release(); } catch (Throwable t) { ErrorLog.ignored("OwnerVoice.voiceprint", t); }
            }
        }
    }

    /**
     * How much this sound is like the owner, or NaN when it couldn't be judged (too short, or the model can't run).
     * NaN lets the sound through: a broken check must not make Jarvis deaf. Also kept for the setup screen.
     */
    static float score(Context c, SpeakerCheck.Profile p, short[] pcm, int len, float need) {
        float[] e = voiceprint(c, pcm, len);
        float s = e == null ? Float.NaN : p.score(e);
        lastScore = s;
        lastAccepted = Float.isNaN(s) || SpeakerCheck.isOwner(s, need);
        lastCheckAt = System.currentTimeMillis();
        return s;
    }

    /** Like {@link #score}, but {@link SpeakerCheck#TOO_SHORT} for a command with too little voice to judge. */
    static float commandScore(Context c, SpeakerCheck.Profile p, short[] pcm, int len, float need) {
        return SpeakerCheck.tooShortToJudge(pcm, len, WakeWordEngine.CHUNK) ? SpeakerCheck.TOO_SHORT : score(c, p, pcm, len, need);
    }

    /** The score needed for this sound: lower in a loud room (see {@link SpeakerCheck#needed}). */
    static float needed(SpeakerCheck.Profile p, short[] pcm, int len, float roomDb) {
        short[] v = SpeakerCheck.voiced(pcm, len, WakeWordEngine.CHUNK);
        return SpeakerCheck.needed(p.threshold, SpeakerCheck.voiceDb(v), roomDb, v.length);
    }

    /**
     * Null when this "Hey Jarvis" (clip = the last 1.6 s) may wake Jarvis, else why not (for the log). With voice ID on
     * (p not null) it must sound like the owner; in noisy place mode it must also be clearly louder than the room
     * (roomDb). A check that can't run lets it through, so a problem with the voice model never makes Jarvis deaf.
     */
    static String wakeGate(Context c, SpeakerCheck.Profile p, boolean noisy, short[] clip, float roomDb) {
        if (noisy) {
            float voice = SpeakerCheck.voiceDb(SpeakerCheck.voiced(clip, clip.length, WakeWordEngine.CHUNK));
            if (!SpeakerCheck.nearVoice(voice, roomDb, SpeakerCheck.NEAR_MARGIN_DB))
                return String.format(Locale.US, "voice %.0f dBFS is not clearly louder than the room (%.0f dBFS)", voice, roomDb);
        }
        if (p == null) return null;
        // A clipped or very quick "Hey Jarvis" can't be judged: with voice ID on it doesn't wake Jarvis (say it again).
        if (SpeakerCheck.tooShortToJudge(clip, clip.length, WakeWordEngine.CHUNK)) { lastScore = SpeakerCheck.TOO_SHORT; lastAccepted = false; return "too little voice to check it's you"; }
        float need = needed(p, clip, clip.length, roomDb);
        float score = score(c, p, clip, clip.length, need);
        android.util.Log.i("JarvisWake", String.format(Locale.US, "voice ID: match %.2f, needs %.2f", score, need));
        return Float.isNaN(score) || SpeakerCheck.isOwner(score, need) ? null
                : String.format(Locale.US, "not the owner's voice (match %.2f, needs %.2f)", score, need);
    }

    // ---------- the owner's voiceprints ----------

    /** The owner's profile when voice ID is on, else null. */
    static SpeakerCheck.Profile profile(Context c) {
        if (!on(c)) return null;
        try (DataInputStream in = new DataInputStream(new FileInputStream(profileFile(c)))) {
            List<float[]> s = SpeakerCheck.read(in);
            return s == null || s.size() < SpeakerCheck.MIN_SAMPLES ? null : new SpeakerCheck.Profile(s, level(c));
        } catch (Exception e) {
            ErrorLog.ignored("OwnerVoice.profile", e);
            return null;
        }
    }

    static void save(Context c, List<float[]> samples) throws java.io.IOException {
        File tmp = new File(c.getFilesDir(), PROFILE + ".tmp");
        try (DataOutputStream out = new DataOutputStream(new FileOutputStream(tmp))) { SpeakerCheck.write(out, samples); }
        if (!tmp.renameTo(profileFile(c))) { tmp.delete(); throw new java.io.IOException("could not save"); }
        prefs(c).edit().putLong(KEY_AT, System.currentTimeMillis()).putBoolean(KEY_ON, true).apply();
    }

    /** Deletes the voiceprints (the model stays, so setting up again needs no download). */
    static void forget(Context c) {
        profileFile(c).delete();
        prefs(c).edit().remove(KEY_AT).apply();
        lastScore = Float.NaN;
    }

    static void removeModel(Context c) {
        release();
        VoicePack.deleteTree(modelFile(c).getParentFile());
    }
}
