package com.growthos.jarvis;

import android.content.Context;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.function.Consumer;
import java.util.function.LongConsumer;

/**
 * The files of one of Jarvis's voice engines, downloaded once when the owner asks for it, and checked by SHA-256. A download that
 * breaks off goes on from where it was. Nothing is sent. There are two: the ready voices ({@link VoiceModel}, Supertonic 3 in its
 * small form) and the copy of the owner's own voice ({@link CopyModel}).
 */
final class VoicePack {
    /** One fixed state of the model's Hugging Face copy, then a public mirror of it. The SHA-256 means no copy can change them. */
    private static final String REPO = "/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/resolve/cca5a0e6c96e1d2c720986bf7e75fcc81dee3ae4/";
    /** name, size in bytes, SHA-256 (the same as in the k2-fsa "tts-models" release on GitHub). */
    static final VoicePack READY = new VoicePack("jarvis_voices", new String[]{"https://huggingface.co" + REPO, "https://hf-mirror.com" + REPO}, new String[][]{
            {VoiceModel.VOICES, "517168", "67d5209b0ee8ce6c74105ffbe12fe6a7628aea3b4ba2fcb308a4a67938a93ce8"},
            {VoiceModel.LETTERS, "262144", "8402ca48e5189a8950138580b0fff64db6f072f24ac07cd54ba8b2fbb9883b30"},
            {VoiceModel.TIME, "3700147", "c3eb91414d5ff8a7a239b7fe9e34e7e2bf8a8140d8375ffb14718b1c639325db"},
            {VoiceModel.WAVE, "25991073", "e923d60f53f95eb1ce235f1dc33ec56d9c057823c96fa6f8acf98f32b0da6152"},
            {VoiceModel.TEXT, "36416150", "c7befd5ea8c3119769e8a6c1486c4edc6a3bc8365c67621c881bbb774b9902ff"},
            {VoiceModel.FLOW, "78400833", "20cd86fa5c6effedfda0e7cffe5b0569ca401c440a0c3a1d72bf39286c0db3fd"},
    });
    /** Made from the public model by voice-copy/build.py on GitHub, and kept in this app's own releases there. */
    static final VoicePack COPY = new VoicePack("jarvis_copy", new String[]{"https://github.com/Rakesh-1143/Jarvis-mobile/releases/download/voice-copy-v1/"}, new String[][]{
            {CopyModel.WORDS, "4285472", "6f3aa723f51de2a97a8cdebef16a73f8cc74a2a5aa597f5edf2d33fdcca998f3"},
            {CopyModel.ENGLISH, "4038575", "91b0e3f93f4193f6367586f6e4aca9ae0241bbc388fd36ed5d46af9064c3d0b5"},
            {CopyModel.VOICE, "20291619", "e4973f192a10dad225dc2f3479d33c4b496bd031bada3024d75cf12a0d9b2197"},
            {CopyModel.SOUND, "22483614", "827cf7c9913640624d9b8bb1c4927610c34dce755ba7f6097f3adb069accd4a2"},
            {CopyModel.SAY, "85247080", "ac7a43b74ee909f92289da92039dc0420db5efc50bbb94a18a0546ca8fb839c9"},
    });

    private static final String OK_MARK = ".verified-v1", PART = ".part";
    /** What the download needs on top of its own size, so that the phone is not filled to the brim. */
    private static final long SPARE = 100_000_000L;

    private final String folder;
    private final String[] bases;
    final String[][] files;
    private volatile boolean downloading, cancelled;
    /** 0 to 100 while downloading. */
    volatile int progress;
    /** Why the last download did not work, for the screen; null = it did. */
    volatile String lastError;

    private VoicePack(String folder, String[] bases, String[][] files) { this.folder = folder; this.bases = bases; this.files = files; }

    File dir(Context c) { return new File(c.getFilesDir(), folder); }

    long bytes() { long n = 0; for (String[] f : files) n += Long.parseLong(f[1]); return n; }

    /** "145 MB". */
    String size() { return Math.round(bytes() / 1e6) + "\u00a0MB"; }

    /** What a file of it must be, as SHA-256. */
    String sha(String file) { for (String[] f : files) if (f[0].equals(file)) return f[2]; throw new IllegalArgumentException(file); }

    boolean installed(Context c) {
        File d = dir(c);
        if (!new File(d, OK_MARK).exists()) return false;
        for (String[] f : files) if (new File(d, f[0]).length() != Long.parseLong(f[1])) return false;
        return true;
    }

    boolean downloading() { return downloading; }

    /** Gets and checks the files in the background. done gets null when they are all there, else a short reason; on that thread. */
    void download(Context c, Consumer<String> done) {
        synchronized (this) {
            if (downloading) return;
            downloading = true;
        }
        cancelled = false;
        progress = 0;
        lastError = null;
        final Context app = c.getApplicationContext();
        new Thread(() -> {
            String err;
            try { err = now(app); } catch (Throwable t) { err = "Download failed (" + t.getClass().getSimpleName() + ")"; }
            lastError = err;
            downloading = false;
            if (done != null) done.accept(err);
        }, folder + "-download").start();
    }

    /** Stops the download; what has come so far is kept, so the next one goes on from there. */
    void cancel() { cancelled = true; }

    private String now(Context c) throws java.io.IOException {
        File d = dir(c);
        if (!d.isDirectory() && !d.mkdirs()) return "Could not make a folder on the phone";
        new File(d, OK_MARK).delete();
        long total = bytes(), before = 0, have = 0;
        for (String[] f : files) have += Math.max(new File(d, f[0]).length(), new File(d, f[0] + PART).length());
        if (d.getUsableSpace() < total - have + SPARE) return "Not enough space on the phone: free about " + (total - have + SPARE) / 1_000_000 + " MB first";
        for (String[] f : files) {
            File out = new File(d, f[0]), part = new File(d, f[0] + PART);
            long size = Long.parseLong(f[1]);
            final long done = before;
            if (!(out.length() == size && f[2].equals(FastEars.sha256(out)))) {
                String why = "no internet";
                for (int i = 0; i < 2 * bases.length && why != null; i++) {
                    why = fetch(bases[i % bases.length] + f[0], part, size, got -> progress = (int) ((done + got) * 100 / total));
                    if (cancelled) return "Stopped";
                    if (why == null && !f[2].equals(FastEars.sha256(part))) { part.delete(); why = "file check failed"; }
                }
                if (why != null) return "Download failed (" + why + "). Tap to go on from " + progress + "%.";
                out.delete();
                if (!part.renameTo(out)) return "Could not save";
            }
            before += size;
            progress = (int) (before * 100 / total);
        }
        if (!new File(d, OK_MARK).createNewFile() && !new File(d, OK_MARK).exists()) return "Could not save";
        return null;
    }

    /** Gets the rest of a file (https only, also after a redirect). Null when all its bytes are there, else why not. */
    private String fetch(String url, File part, long size, LongConsumer got) {
        HttpURLConnection h = null;
        try {
            if (part.length() > size) part.delete();
            long have = part.length();
            for (int hop = 0; hop < 6 && have < size; hop++) {
                h = (HttpURLConnection) new URL(url).openConnection();
                h.setConnectTimeout(15_000);
                h.setReadTimeout(30_000);
                h.setInstanceFollowRedirects(false);
                h.setRequestProperty("User-Agent", "KALKI-Android");
                h.setRequestProperty("Accept-Encoding", "identity");
                if (have > 0) h.setRequestProperty("Range", "bytes=" + have + "-");
                int code = h.getResponseCode();
                if (code >= 300 && code < 400 && h.getHeaderField("Location") != null) {
                    URL next = new URL(new URL(url), h.getHeaderField("Location"));
                    if (!"https".equals(next.getProtocol())) return "insecure redirect";
                    url = next.toString();
                    h.disconnect();
                    continue;
                }
                if (code != 200 && code != 206) return "HTTP " + code;
                if (code == 200) have = 0; // the server sends all of it again
                try (InputStream in = h.getInputStream(); FileOutputStream o = new FileOutputStream(part, have > 0)) {
                    byte[] b = new byte[65536];
                    int n;
                    while (!cancelled && (n = in.read(b)) > 0) {
                        o.write(b, 0, n);
                        have += n;
                        got.accept(have);
                    }
                }
                break;
            }
            return have == size ? null : have > size ? "wrong size" : "the connection broke off";
        } catch (Exception e) {
            return e instanceof java.net.UnknownHostException ? "no internet" : e.getClass().getSimpleName();
        } finally {
            if (h != null) h.disconnect();
        }
    }

    /** Takes the files off the phone. The engine must have let go of them ({@link JarvisVoice}). */
    void delete(Context c) { deleteTree(dir(c)); }

    /** A file, or a folder with all that is in it. */
    static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteTree(k);
        f.delete();
    }
}
