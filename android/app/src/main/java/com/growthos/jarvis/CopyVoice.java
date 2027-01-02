package com.growthos.jarvis;

import android.content.Context;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;

/**
 * The owner's own voice for Jarvis, copied on the phone itself from a short recording. The engine ({@link CopyModel}) needs only 3
 * to 5 seconds of a voice, but not every 5 seconds give a good copy: so several parts are tried, a few sentences are said with
 * each, and the three that sound most like the owner stay. The judge is the model that also does voice ID ({@link OwnerVoice});
 * which of the three it is in the end, the owner decides by ear. Only what the engine learned is kept (numbers, not sound), in
 * this app's private folder. Nothing is sent.
 */
final class CopyVoice {
    private CopyVoice() { }

    private static final String FILE = "own_voice.bin", OLD = "own_voice.json";
    private static final int MARK = 0x4a435632; // "JCV2"
    static final String KEY_THREADS = "jarvis_copy_threads", KEY_PACE = "jarvis_copy_pace", KEY_TAKE = "jarvis_copy_take", KEY_LANGUAGE = "jarvis_copy_language";
    /** Parts of a recording that are tried, and how many of the copies are kept. */
    static final int TRIES = 8, KEPT = 3;
    /** What the parts are tried with: Telugu, and English as the engine gets it ({@link CopySpell}). */
    private static final String[] LINES = {"నమస్తే, నేను జార్విస్. ఈ రోజు మీకు ఎలా సహాయం చేయగలను?", "యువర్ మీటింగ్ స్టార్ట్స్ ఎట్ టెన్, అండ్ ఇట్ మే రెయిన్ లేటర్ టుడే.", "సాయంత్రం వర్షం పడేలా ఉంది, గొడుగు తీసుకెళ్ళండి."};

    private static File file(Context c) { return new File(c.getFilesDir(), FILE); }

    static boolean there(Context c) { return file(c).isFile(); }

    /** One copy of the voice: what the engine heard in a part of the recording, how loud it speaks by itself, and how alike the two are. */
    static final class Take {
        final float[] rows;
        final float level, like;
        Take(float[] rows, float level, float like) { this.rows = rows; this.level = level; this.like = like; }
    }

    /** All copies that are kept, the most alike first. */
    static List<Take> read(Context c) throws IOException { return read(file(c)); }

    static List<Take> read(File f) throws IOException {
        List<Take> out = new ArrayList<>();
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f), 1 << 16))) {
            int mark = in.readInt(), many = in.readInt();
            if (mark != MARK || many <= 0 || many > KEPT) throw new IOException("not a kept voice");
            for (int k = 0; k < many; k++) {
                int n = in.readInt();
                float level = in.readFloat(), like = in.readFloat();
                if (n <= 0 || n > 200 || !(level > 0)) throw new IOException("not a kept voice");
                float[] rows = new float[n * CopyWords.WIDE];
                for (int i = 0; i < rows.length; i++) rows[i] = in.readFloat();
                out.add(new Take(rows, level, like));
            }
        }
        return out;
    }

    static void write(File f, List<Take> takes) throws IOException {
        File tmp = new File(f.getPath() + ".tmp");
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp), 1 << 16))) {
            out.writeInt(MARK);
            out.writeInt(takes.size());
            for (Take t : takes) {
                out.writeInt(t.rows.length / CopyWords.WIDE);
                out.writeFloat(t.level);
                out.writeFloat(t.like);
                for (float x : t.rows) out.writeFloat(x);
            }
        }
        if (!tmp.renameTo(f)) throw new IOException("couldn't save the voice");
    }

    /** Which of the copies speaks: 0 = the one the phone found best, until the owner chose another one. */
    static int taken(Context c) { return WakeWordService.prefs(c).getInt(KEY_TAKE, 0); }

    static void take(Context c, int which) { WakeWordService.prefs(c).edit().putInt(KEY_TAKE, which).apply(); }

    static void remove(Context c) { delete(c, FILE); delete(c, OLD); CopyFile.remove(c.getFilesDir()); }

    /** The networks that came with a voice file; null when the copy was made by this phone. */
    static CopyFile.Networks networks(Context c) { return CopyFile.networks(c.getFilesDir(), VoicePack.COPY.sha(CopyModel.SAY)); }

    private static void delete(Context c, String name) {
        File x = new File(c.getFilesDir(), name);
        if (x.exists() && !x.delete()) ErrorLog.ignored("CopyVoice.delete", new IOException("file not deleted"));
    }

    /** What the voice says to be judged by ear, in the language the owner spoke for it. */
    static String hello(Context c) {
        String boss = WakeWordService.prefs(c).getString(WakeWordService.KEY_NAME, "Boss");
        switch (WakeWordService.prefs(c).getString(KEY_LANGUAGE, "en")) {
            case "te": return "నమస్తే " + boss + ", ఇక నుంచి నేను మీ గొంతులో మాట్లాడతాను. How can I help you today?";
            case "hi": return "नमस्ते " + boss + ", यह आपकी अपनी आवाज़ है। How can I help you today?";
            default: return "Hello " + boss + ", from now on I speak in your own voice. How can I help you today?";
        }
    }

    /** How many parts of how many are done. */
    interface Progress { void at(int done, int of); }

    /** Learns a voice from a recording (24 kHz). Takes about a minute on a phone; not on the main thread. Null when it worked, else why not; "" when it was stopped. */
    static String learn(Context c, float[] recording, Progress progress, BooleanSupplier stopped) {
        List<float[]> parts = CopySound.parts(recording, TRIES);
        if (parts.isEmpty()) return "There is too little clear speech in it. It takes at least five seconds of one voice, without music.";
        JarvisVoice.release(); // two engines at once are too much for a small phone
        CopyModel m = null;
        try {
            int threads = 2;
            m = new CopyModel(VoicePack.COPY.dir(c), null, threads);
            float[] owner = print(c, CopySound.join(parts));
            List<Take> takes = new ArrayList<>();
            float pace = 0;
            for (int i = 0; i < parts.size(); i++) {
                progress.at(i, parts.size());
                float[] rows = m.learn(CopySound.example(parts.get(i)), stopped);
                if (rows == null) return "";
                m.take(rows);
                long t = System.nanoTime();
                float[] s = lines(m, stopped);
                if (stopped.getAsBoolean()) return "";
                if (s == null) continue; // it lost its way with this one
                pace = (System.nanoTime() - t) / 1e9f * CopyModel.RATE / s.length;
                float[] made = owner == null ? null : print(c, s);
                takes.add(new Take(rows, CopySound.level(s), made == null ? -i : SpeakerCheck.cosine(owner, made)));
            }
            progress.at(parts.size(), parts.size());
            if (takes.isEmpty()) return "Jarvis couldn't copy this voice. Please try again in a quiet room, a little closer to the phone.";
            takes.sort((a, b) -> Float.compare(b.like, a.like));
            // On a slow phone more threads may help, or not: that depends on the phone, so it is tried once.
            if (pace > 0.4f && Runtime.getRuntime().availableProcessors() >= 6) {
                m.close();
                m = new CopyModel(VoicePack.COPY.dir(c), null, 4);
                m.take(takes.get(0).rows);
                lines(m, stopped); // the first ones are always slower
                long t = System.nanoTime();
                float[] s = lines(m, stopped);
                float now = s == null ? 9 : (System.nanoTime() - t) / 1e9f * CopyModel.RATE / s.length;
                if (now < pace * 0.85f) { threads = 4; pace = now; }
            }
            if (stopped.getAsBoolean()) return "";
            write(file(c), takes.subList(0, Math.min(KEPT, takes.size())));
            CopyFile.remove(c.getFilesDir()); // what a voice file brought was for the voice before
            delete(c, OLD); // the copy of an earlier version, which no engine reads any more
            WakeWordService.prefs(c).edit().putInt(KEY_THREADS, threads).putFloat(KEY_PACE, pace).putInt(KEY_TAKE, 0).apply();
            JarvisVoice.renewed();
            android.util.Log.i("JarvisVoice", String.format(java.util.Locale.US, "own voice: likeness %.2f, %d parts, %.2f s of work for a second of speech with %d threads", takes.get(0).like, parts.size(), pace, threads));
            return null;
        } catch (IOException e) { ErrorLog.ignored("CopyVoice.learn", e); return "Your voice couldn't be saved. Is there room on the phone?";
        } catch (Throwable e) { ErrorLog.ignored("CopyVoice.learn", e); return "The voice engine couldn't start (" + e.getClass().getSimpleName() + ").";
        } finally {
            if (m != null) m.close();
            VoiceCache.clear(c);
        }
    }

    /**
     * Opens a voice file that the owner chose ({@link CopyFile}): a closer copy than this phone can make. Says a few words with it to
     * see that it works and how quick it is. Not on the main thread. Null when it worked, else why not; "" when it was stopped.
     */
    static String open(Context c, InputStream file, Progress progress, BooleanSupplier stopped) {
        JarvisVoice.release(); // two engines at once are too much for a small phone
        File dir = VoicePack.COPY.dir(c);
        float[] pace = {0};
        try {
            String err = CopyFile.open(file, c.getFilesDir(), new File(dir, CopyModel.SAY), VoicePack.COPY.sha(CopyModel.SAY), file(c), (networks, voice) -> {
                try (CopyModel m = new CopyModel(dir, networks, 2)) {
                    m.take(voice.rows);
                    lines(m, stopped); // the first ones are always slower
                    long t = System.nanoTime();
                    float[] s = lines(m, stopped);
                    if (s != null) pace[0] = (System.nanoTime() - t) / 1e9f * CopyModel.RATE / s.length;
                }
            }, progress, stopped);
            if (err != null) return err;
            delete(c, OLD);
            WakeWordService.prefs(c).edit().putInt(KEY_THREADS, 2).putFloat(KEY_PACE, pace[0] > 0 ? pace[0] : 0.5f).putInt(KEY_TAKE, 0).apply();
            return null;
        } catch (IOException e) { ErrorLog.ignored("CopyVoice.open", e); return "The voice file couldn't be read or saved. Is there room on the phone?";
        } catch (Throwable e) { ErrorLog.ignored("CopyVoice.open", e); return "The voice in this file doesn't work here (" + e.getClass().getSimpleName() + ").";
        } finally {
            JarvisVoice.renewed();
            VoiceCache.clear(c);
        }
    }

    /** The lines said with the voice the engine has now; null when one of them found no end. */
    private static float[] lines(CopyModel m, BooleanSupplier stopped) throws ai.onnxruntime.OrtException {
        List<float[]> out = new ArrayList<>();
        for (String l : LINES) {
            CopyModel.Said s = m.say(l, CopySpell.longest(l), chance(l), out::add, stopped);
            if (s == null || !s.whole) return null;
        }
        return CopySound.join(out);
    }

    /** The same words always sound the same. */
    static Random chance(String words) { return new Random(words.hashCode()); }

    private static float[] print(Context c, float[] s) {
        short[] pcm = CopySound.pcm(CopySound.resampled(s, CopyModel.RATE, FastEars.SAMPLE_RATE));
        return OwnerVoice.voiceprint(c, pcm, pcm.length);
    }
}
