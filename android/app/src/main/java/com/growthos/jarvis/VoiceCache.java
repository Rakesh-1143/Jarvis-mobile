package com.growthos.jarvis;

import android.content.Context;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Arrays;

/**
 * The sound of short beginnings Jarvis says again and again ("Okay Boss,", "Hello Boss!"), so they are heard at once instead
 * of being made anew. At most 40 of them, about 4 MB, in the app's own cache, which Android may empty at any time.
 */
final class VoiceCache {
    private VoiceCache() { }

    /** Longer ones are hardly ever said twice. */
    static final int LONGEST = 24, MOST = 40;

    private static File dir(Context c) { return new File(c.getCacheDir(), "voice_words"); }

    private static File file(Context c, String key) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 12; i++) b.append(Character.forDigit(h[i] >> 4 & 15, 16)).append(Character.forDigit(h[i] & 15, 16));
            return new File(dir(c), b.toString());
        } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); } // every phone has it
    }

    /** Null when it is not there. */
    static synchronized short[] get(Context c, String key) {
        try {
            File f = file(c, key);
            if (!f.isFile()) return null;
            short[] out = new short[(int) f.length() / 2];
            ByteBuffer.wrap(Files.readAllBytes(f.toPath())).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(out);
            if (!f.setLastModified(System.currentTimeMillis())) ErrorLog.ignored("VoiceCache.get", new java.io.IOException("time not set"));
            return out.length == 0 ? null : out;
        } catch (Exception ex) { ErrorLog.ignored("VoiceCache.get", ex); return null; }
    }

    static synchronized void put(Context c, String key, short[] sound) {
        File d = dir(c), tmp = new File(d, "new");
        if (!d.isDirectory() && !d.mkdirs()) return;
        ByteBuffer b = ByteBuffer.allocate(sound.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        b.asShortBuffer().put(sound);
        try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(b.array()); } catch (java.io.IOException ex) { ErrorLog.ignored("VoiceCache.put", ex); return; }
        if (!tmp.renameTo(file(c, key))) return;
        File[] all = d.listFiles();
        if (all == null || all.length <= MOST) return;
        Arrays.sort(all, java.util.Comparator.comparingLong(File::lastModified));
        for (int i = 0; i < all.length - MOST; i++) all[i].delete();
    }

    static synchronized void clear(Context c) { VoicePack.deleteTree(dir(c)); }
}
