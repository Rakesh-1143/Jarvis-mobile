package com.growthos.jarvis;

import android.util.Log;
import com.k2fsa.sherpa.onnx.OnlineRecognizer;
import java.util.Locale;

/**
 * Second stage of the wake: when the wake model is unsure, the speech engine listens to the last ~3 s of sound and
 * looks for something like "Jarvis".
 *
 * The model's score often peaks while the name is still being said, and the speech engine writes words a few tenths of
 * a second late, so at that moment it may have only "hey" or "hey jar". The check therefore stays open for the next
 * {@link #LISTEN_ON_CHUNKS} pieces of sound. Feeding those to the same session costs far less than starting a new check,
 * which has to hear all 3 s again. Audio thread only.
 */
final class SoftWakeCheck {
    /** 8 pieces of 80 ms (0.64 s): the rest of the name plus the speech engine's delay. */
    static final int LISTEN_ON_CHUNKS = 8;

    private FastEars.Session session;
    private float score;
    private int left;

    boolean open() { return session != null; }

    /** Starts a check. Returns the session (now the caller's to close) if the name was heard at once, else null. */
    FastEars.Session start(OnlineRecognizer r, Preroll preroll, float softScore) {
        close();
        if (r == null || preroll.count() == 0) return null;
        session = new FastEars.Session(r);
        score = softScore;
        left = LISTEN_ON_CHUNKS;
        preroll.replay(session::prime);
        return result();
    }

    /** The next 80 ms of sound for an open check. Returns the session (now the caller's to close) once the name is heard. */
    FastEars.Session hear(short[] chunk) {
        if (session == null) return null;
        session.prime(chunk);
        left--;
        return result();
    }

    private FastEars.Session result() {
        boolean yes = WakePhrase.soundsLike(session.everything());
        if (!yes && left > 0) return null;
        Log.i("JarvisWake", String.format(Locale.US, "soft wake %.2f checked by speech engine: %s", score,
                yes ? "confirmed after " + (LISTEN_ON_CHUNKS - left) * 80 + " ms" : "not Jarvis"));
        if (!yes) { close(); return null; }
        FastEars.Session heard = session;
        session = null;
        return heard;
    }

    void close() {
        if (session != null) session.close();
        session = null;
    }
}
