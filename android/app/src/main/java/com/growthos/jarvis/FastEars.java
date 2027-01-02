package com.growthos.jarvis;

import android.content.Context;
import android.content.SharedPreferences;
import com.k2fsa.sherpa.onnx.EndpointConfig;
import com.k2fsa.sherpa.onnx.EndpointRule;
import com.k2fsa.sherpa.onnx.FeatureConfig;
import com.k2fsa.sherpa.onnx.OnlineModelConfig;
import com.k2fsa.sherpa.onnx.OnlineRecognizer;
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OnlineStream;
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * "Fast listening": real-time speech-to-text on the phone, with no internet and no Google app.
 *
 * Uses sherpa-onnx (Apache-2.0, already inside the app for "my voice") with the small streaming
 * Zipformer English model (Apache-2.0, about 44 MB, downloaded once on request and checked by SHA-256).
 * Words appear while you speak, and the end of a command is found after a short pause, so Jarvis
 * can act about half a second after you stop talking. Audio is never saved or sent.
 */
final class FastEars {
    static final String KEY_ON = "fast_ears_on";
    private static final String DIR = "fast_ears", OK_MARK = ".verified-v1";
    /** The model's own Hugging Face repo, then a public mirror. Files are checked by SHA-256, so a mirror can't change them. */
    private static final String[] BASES = {
            "https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-en-20M-2023-02-17/resolve/main/",
            "https://hf-mirror.com/csukuangfj/sherpa-onnx-streaming-zipformer-en-20M-2023-02-17/resolve/main/",
    };
    /** name, size in bytes, SHA-256 (same files as the k2-fsa "asr-models" GitHub release). */
    static final String[][] FILES = {
            {"encoder-epoch-99-avg-1.int8.onnx", "42845182", "3810755ce7c3ab26b42a8bcf39d191308fa27fb0f53358823ba46141d03b7eb3"},
            {"decoder-epoch-99-avg-1.int8.onnx", "539499", "21e2a2acd961b3ac72f55be2f10f1a285e1b0b0ba010d7c0b6eab141411b163c"},
            {"joiner-epoch-99-avg-1.int8.onnx", "259572", "e085d73b593cf9b0707f370dbd656d58327d3fe36d80d849202ef81df02cb01e"},
            {"tokens.txt", "5048", "49e3c2646595fd907228b3c6787069658f67b17377c60aeb8619c4551b2316fb"},
    };
    static final int SAMPLE_RATE = 16000;

    private static final Object lock = new Object();
    private static volatile OnlineRecognizer recognizer;
    /** Open sessions: the setup screen can remove the model while the audio thread is listening with it. */
    private static final NativeHold hold = new NativeHold();
    private static volatile boolean downloading;
    /** The model failed to load once; don't try again until it is downloaded again (avoids a 1 s stall per command). */
    private static volatile boolean loadFailed;
    /** Last download problem, for the setup screen. */
    static volatile String lastError;

    private FastEars() { }

    static File dir(Context c) { return new File(c.getFilesDir(), DIR); }

    static long totalBytes() { long n = 0; for (String[] f : FILES) n += Long.parseLong(f[1]); return n; }

    static boolean installed(Context c) {
        File d = dir(c);
        if (!new File(d, OK_MARK).exists()) return false;
        for (String[] f : FILES) if (new File(d, f[0]).length() != Long.parseLong(f[1])) return false;
        return true;
    }

    private static SharedPreferences prefs(Context c) { return WakeWordService.prefs(c); }

    /** True when fast listening should be used now. */
    static boolean on(Context c) { return installed(c) && prefs(c).getBoolean(KEY_ON, true); }

    static void setOn(Context c, boolean on) { prefs(c).edit().putBoolean(KEY_ON, on).apply(); }

    static boolean downloading() { return downloading; }

    /** Progress 0..100 while downloading. */
    static volatile int progress;

    /**
     * Downloads and checks the model in the background. done gets null when ready, or a short reason.
     * Runs on a background thread; done is called on that thread.
     */
    static void download(Context c, java.util.function.Consumer<String> done) {
        if (downloading) return;
        downloading = true;
        progress = 0;
        final Context app = c.getApplicationContext();
        new Thread(() -> {
            String err = null;
            try { err = downloadNow(app); }
            catch (Throwable t) { err = t.getClass().getSimpleName(); }
            finally { downloading = false; }
            lastError = err;
            if (done != null) done.accept(err);
        }, "jarvis-fast-ears-download").start();
    }

    private static String downloadNow(Context c) throws Exception {
        File d = dir(c);
        if (!d.isDirectory() && !d.mkdirs()) return "Could not make a folder on the phone";
        new File(d, OK_MARK).delete();
        long total = totalBytes(), before = 0;
        for (String[] f : FILES) {
            File out = new File(d, f[0]);
            long size = Long.parseLong(f[1]);
            if (out.length() == size && f[2].equals(sha256(out))) { before += size; continue; }
            String why = "no internet";
            boolean ok = false;
            for (String base : BASES) {
                final long done = before;
                why = fetch(base + f[0], out, got -> progress = (int) ((done + got) * 100 / total));
                if (why == null && out.length() == size && f[2].equals(sha256(out))) { ok = true; break; }
                if (why == null) why = "file check failed";
                out.delete();
            }
            if (!ok) return "Download failed (" + f[0] + ": " + why + ")";
            before += size;
            progress = (int) (before * 100 / total);
        }
        loadFailed = false;
        if (!new File(d, OK_MARK).createNewFile() && !new File(d, OK_MARK).exists()) return "Could not save";
        progress = 100;
        return null;
    }

    /** Downloads url into out (https only, also after redirects); got hears the bytes so far. Null when done, else why not. */
    static String fetch(String url, File out, java.util.function.LongConsumer got) {
        HttpURLConnection h = null;
        try {
            for (int hop = 0; hop < 5; hop++) {
                h = (HttpURLConnection) new URL(url).openConnection();
                h.setConnectTimeout(15000);
                h.setReadTimeout(30000);
                h.setInstanceFollowRedirects(false);
                h.setRequestProperty("User-Agent", "KALKI-Android");
                int code = h.getResponseCode();
                if (code >= 300 && code < 400 && h.getHeaderField("Location") != null) {
                    URL next = new URL(new URL(url), h.getHeaderField("Location"));
                    if (!"https".equals(next.getProtocol())) return "insecure redirect";
                    url = next.toString();
                    h.disconnect();
                    continue;
                }
                if (code != 200) return "HTTP " + code;
                try (InputStream in = h.getInputStream(); FileOutputStream o = new FileOutputStream(out)) {
                    byte[] b = new byte[65536];
                    long sofar = 0;
                    int n;
                    while ((n = in.read(b)) > 0) {
                        o.write(b, 0, n);
                        sofar += n;
                        got.accept(sofar);
                    }
                }
                return null;
            }
            return "too many redirects";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        } finally {
            if (h != null) h.disconnect();
        }
    }

    static String sha256(File f) {
        try (InputStream in = new FileInputStream(f)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] b = new byte[65536];
            int n;
            while ((n = in.read(b)) > 0) md.update(b, 0, n);
            StringBuilder s = new StringBuilder();
            for (byte x : md.digest()) s.append(String.format(Locale.US, "%02x", x));
            return s.toString();
        } catch (Exception e) {
            return "";
        }
    }

    static void remove(Context c) {
        release();
        VoicePack.deleteTree(dir(c));
    }

    /** Loads the model (about 1 s the first time). Blocking. Null if it can't load. */
    static OnlineRecognizer recognizer(Context c) {
        synchronized (lock) {
            if (recognizer != null) return recognizer;
            if (loadFailed || !installed(c)) return null;
            File d = dir(c);
            OnlineTransducerModelConfig t = new OnlineTransducerModelConfig();
            t.setEncoder(new File(d, FILES[0][0]).getAbsolutePath());
            t.setDecoder(new File(d, FILES[1][0]).getAbsolutePath());
            t.setJoiner(new File(d, FILES[2][0]).getAbsolutePath());
            OnlineModelConfig m = new OnlineModelConfig();
            m.setTransducer(t);
            m.setTokens(new File(d, FILES[3][0]).getAbsolutePath());
            m.setNumThreads(2);
            m.setProvider("cpu");
            FeatureConfig fc = new FeatureConfig();
            fc.setSampleRate(SAMPLE_RATE);
            fc.setFeatureDim(80);
            OnlineRecognizerConfig cfg = new OnlineRecognizerConfig();
            cfg.setFeatConfig(fc);
            cfg.setModelConfig(m);
            // Keeps the four best readings instead of one: about a tenth fewer wrong words on Indian-English voices, for ~15% more work.
            cfg.setDecodingMethod("modified_beam_search");
            cfg.setMaxActivePaths(4);
            cfg.setEnableEndpoint(true);
            // Rule 1: nothing said for 6 s. Rule 2: 0.8 s pause after words. Rule 3: 15 s max.
            cfg.setEndpointConfig(new EndpointConfig(new EndpointRule(false, 6.0f, 0f), new EndpointRule(true, 0.8f, 0f), new EndpointRule(false, 0f, 15f)));
            try { recognizer = new OnlineRecognizer(null, cfg); }
            catch (Throwable e) { recognizer = null; loadFailed = true; lastError = "Fast listening could not start: " + e.getClass().getSimpleName(); }
            return recognizer;
        }
    }

    static boolean loaded() { return recognizer != null; }

    /** Loads the model in the background so the first command is quick. */
    static void warmUp(Context c) {
        if (!on(c)) return;
        final Context app = c.getApplicationContext();
        new Thread(() -> recognizer(app), "jarvis-fast-ears-load").start();
    }

    static void release() {
        synchronized (lock) {
            OnlineRecognizer old = recognizer;
            recognizer = null;
            if (old != null) hold.free(old::release); // now, or when the open session closes
        }
    }

    /**
     * One spoken command. Used only by the audio thread.
     *
     * It can be primed with the seconds of sound before "Hey Jarvis" ({@link #prime}), so a sentence like
     * "open YouTube hey Jarvis" is heard whole. Hearing only the wake phrase and then a pause does not end
     * the command: Jarvis keeps listening for the words that follow.
     */
    static final class Session implements Hearing {
        private final OnlineRecognizer r;
        private final OnlineStream s;
        private boolean closed;
        private final float[] buf = new float[WakeWordEngine.CHUNK];
        private String text = "";
        /** Words of earlier parts that ended while priming (older talk, kept only for the wake check). */
        private String earlier = "";
        private long fed;
        /** However long the talk (the engine itself ends after 15 s of it): then what was heard is the command. */
        private static final long LONGEST_MS = 18000;
        /** 80 ms chunks of pause already allowed after a sentence that stops mid-way ("call ..."), and its words. */
        private int danglingChunks;
        private String danglingText = "";
        /** 80 ms chunks in which the words heard have not changed. */
        private int stableChunks;

        Session(OnlineRecognizer r) {
            this.r = r;
            this.s = r.createStream("");
            hold.begin();
            // Half a second of silence first: the model then catches the first word.
            s.acceptWaveform(new float[SAMPLE_RATE / 2], SAMPLE_RATE);
        }

        private boolean decode(short[] pcm) {
            for (int i = 0; i < pcm.length; i++) buf[i] = pcm[i] / 32768f;
            s.acceptWaveform(buf, SAMPLE_RATE);
            fed += pcm.length;
            while (r.isReady(s)) r.decode(s);
            text = WakePhrase.misheardNameAtStart(clean(r.getResult(s).getText())); // "hey travis ..." -> "hey jarvis ..."
            return r.isEndpoint(s);
        }

        private void restart() {
            r.reset(s);
            text = "";
        }

        /**
         * Feeds 80 ms of sound from before the wake word. A pause inside it starts a new part, so talk from
         * several seconds earlier ("...and then. Hey Jarvis") is not glued to the command.
         */
        @Override public void prime(short[] pcm) {
            if (decode(pcm)) { earlier = (earlier + " " + text).trim(); restart(); }
        }

        /** Feeds 80 ms of audio. Returns true when the command has ended (pause after words, or nothing said). */
        boolean feed(short[] pcm) { return feed(pcm, false, false); }

        /**
         * The same; shortAnswer = Jarvis just asked a yes/no question, so a clear "yes"/"haan"/"vaddu" followed by a short
         * pause ends the listen without waiting the full 0.8 s ({@link ShortAnswer}).
         */
        @Override public boolean feed(short[] pcm, boolean shortAnswer) { return feed(pcm, shortAnswer, true) || millis() > LONGEST_MS; }

        /** commandListen = Jarvis's own command listen (not interrupt listening), where a clear closed command ends early. */
        private boolean feed(short[] pcm, boolean shortAnswer, boolean commandListen) {
            String before = text;
            boolean end = decode(pcm);
            stableChunks = text.equals(before) ? stableChunks + 1 : 0;
            if (!end && ShortAnswer.endEarly(shortAnswer, text, stableChunks)) return true;
            if (!end && commandListen && !shortAnswer && ClearCommand.endEarly(text, stableChunks)) return true; // "turn on the torch": nothing more comes
            // "Hey Jarvis" ... (pause, waiting for the beep) ... "open camera": the pause after the wake phrase
            // alone is not the end of the command; nor is a misheard "hey travis" / "hey service" alone.
            if (end && "".equals(WakePhrase.afterSoftWake(text))) { restart(); return false; }
            // "call ... amma": people pause before a name or number. A sentence that stops on such a word gets a little
            // more time (about 1.2 s) before it counts as finished; it still ends then, so nothing hangs.
            if (end) {
                if (!text.equals(danglingText)) { danglingText = text; danglingChunks = 0; }
                if (ListenRecovery.dangling(text) && danglingChunks < ListenRecovery.DANGLING_EXTRA_CHUNKS) { danglingChunks++; return false; }
            }
            return end;
        }

        /** Words heard so far, lower case. */
        @Override public String text() { return text; }

        /** Everything heard, including parts that ended while priming (for confirming a soft wake). */
        String everything() { return (earlier + " " + text).trim(); }

        long millis() { return fed * 1000L / SAMPLE_RATE; }

        @Override public void close() {
            if (closed) return;
            closed = true;
            try { s.release(); } catch (Throwable t) { android.util.Log.w("JarvisFastEars", "stream release failed", t); }
            hold.end();
        }
    }

    /** "OPEN  WHATSAPP" -> "open whatsapp". */
    static String clean(String s) {
        if (s == null) return "";
        return s.replace('▁', ' ').replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
    }

    /** Download fast listening on Wi-Fi by itself (it is what makes conversation mode and mid-sentence wakes work well). */
    static final String KEY_AUTO = "fast_ears_auto";
    private static final String KEY_AUTO_TRIED = "fast_ears_auto_tried";
    private static final long AUTO_RETRY_MS = 6 * 60 * 60 * 1000L;

    /**
     * Fast listening (the on-phone speech engine, 44 MB, checked by SHA-256) is what lets Jarvis hear the words just
     * before "Hey Jarvis" and listen in conversation mode without beeps. Download it once on Wi-Fi, unless the owner
     * removed it or switched it off on the setup screen. Tried at most every 6 hours.
     */
    static void autoDownload(Context c, Runnable whenReady) {
        SharedPreferences p = WakeWordService.prefs(c);
        if (installed(c) || downloading() || !p.getBoolean(KEY_AUTO, true) || !p.getBoolean(KEY_ON, true)) return;
        long now = System.currentTimeMillis();
        if (now - p.getLong(KEY_AUTO_TRIED, 0) < AUTO_RETRY_MS) return;
        android.net.ConnectivityManager cm = (android.net.ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        android.net.NetworkCapabilities nc = cm == null ? null : cm.getNetworkCapabilities(cm.getActiveNetwork());
        if (nc == null || !nc.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                || !nc.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return;
        p.edit().putLong(KEY_AUTO_TRIED, now).apply();
        android.util.Log.i("JarvisWake", "downloading fast listening on Wi-Fi");
        download(c, err -> {
            if (err != null) { android.util.Log.w("JarvisWake", "fast listening download failed: " + err); return; }
            android.util.Log.i("JarvisWake", "fast listening ready");
            whenReady.run();
        });
    }
}
