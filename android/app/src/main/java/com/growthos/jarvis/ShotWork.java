package com.growthos.jarvis;

import java.io.ByteArrayOutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Screenshot work off the main thread: one shared background thread turns the captured screen into a JPEG
 * (copy, scale, number marks, compress), so the phone doesn't stutter during agent steps. Created lazily.
 */
final class ShotWork {
    private ShotWork() { }

    /** A full-size picture (for sharing) is scaled down only when its long side is bigger than this. */
    static final int MAX_FULL_SIDE = 2560;

    private static ExecutorService exec;
    /** Reused JPEG buffer; only touched on the shot thread. */
    private static ByteArrayOutputStream buf;

    /** The one background thread for screenshot work (made on first use, never in a static initializer). */
    static synchronized ExecutorService executor() {
        if (exec == null) exec = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "jarvis-shot");
            t.setDaemon(true);
            return t;
        });
        return exec;
    }

    /**
     * The size to scale a srcW x srcH screenshot to before compressing: width wanted (0 = keep the screen's size),
     * never upscaled, aspect kept, and the long side capped at maxSide (0 = no cap). Always at least 1 x 1.
     */
    static int[] scaledSize(int srcW, int srcH, int width, int maxSide) {
        if (srcW <= 0 || srcH <= 0) return new int[] {Math.max(1, srcW), Math.max(1, srcH)};
        double f = 1.0;
        if (width > 0 && width < srcW) f = (double) width / srcW;
        int longSide = Math.max(srcW, srcH);
        if (maxSide > 0 && longSide * f > maxSide) f = (double) maxSide / longSide;
        if (f >= 1.0) return new int[] {srcW, srcH};
        return new int[] {Math.max(1, (int) Math.round(srcW * f)), Math.max(1, (int) Math.round(srcH * f))};
    }

    /**
     * The picture to hand over once it is made (on the main thread): null when there is none, or when the screen is no
     * longer safe to show (a money or password app or a password box came up while the picture was made). Pure.
     */
    static byte[] deliver(byte[] jpeg, java.util.function.BooleanSupplier stillAllowed) {
        return jpeg != null && stillAllowed.getAsBoolean() ? jpeg : null;
    }

    /** JPEG bytes of the bitmap, reusing one buffer. Call only on the shot thread. */
    static byte[] jpeg(android.graphics.Bitmap b, int quality) {
        if (buf == null) buf = new ByteArrayOutputStream(128 * 1024);
        buf.reset();
        b.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, buf);
        byte[] out = buf.toByteArray();
        if (buf.size() > 4 * 1024 * 1024) buf = null; // don't keep a huge buffer around after a full-size picture
        return out;
    }
}
