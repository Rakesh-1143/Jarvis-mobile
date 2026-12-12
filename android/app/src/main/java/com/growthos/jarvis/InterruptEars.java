package com.growthos.jarvis;

import android.content.Context;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * A bare "stop" (or "bas", "chup", "ruko", "enough", "shut up", "be quiet", "aapu") said while Jarvis is speaking
 * stops the speech without "Hey Jarvis". Only while a reply is being spoken, only when fast listening's speech
 * model is already loaded (it is never loaded just for this), and only on the audio thread.
 *
 * Jarvis's own voice can reach the mic, so a word counts only when it is the whole utterance and does not appear
 * in the reply being spoken. The speech model is English, so Hindi/Telugu words are matched as it tends to spell them.
 */
final class InterruptEars {
    private FastEars.Session session;
    /** One utterance is never listened to for longer than this; Jarvis's own long sentences are cut off and dropped. */
    static final long MAX_MS = 6000;

    private static final Pattern STOP = Pattern.compile("^(?:(?:hey|ok|okay|please)\\s+)?(?:jarvis\\s+)?(?:"
            + "stop(?:\\s+(?:it|now|talking|speaking))?|stop\\s+stop|bas|bus|bas\\s+bas|bus\\s+bus|chup|chop|ruko|ruk\\s+jao|rukko"
            + "|enough|that's\\s+enough|shut\\s+up|be\\s+quiet|quiet|aapu|apu|aapandi"
            + ")(?:\\s+(?:jarvis|please|now|boss))*$");

    /** True when the words are only a request to stop, and that request isn't part of what Jarvis is saying. */
    static boolean isStop(String heard, String reply) {
        String h = words(heard);
        if (h.isEmpty() || !(STOP.matcher(h).matches() || ReplyHush.isHush(h))) return false;
        String r = " " + words(reply) + " ";
        for (String w : h.split(" ")) {
            if (w.equals("jarvis") || w.equals("hey") || w.equals("ok") || w.equals("okay") || w.equals("please")) continue;
            if (r.contains(" " + w + " ")) return false; // Jarvis's reply has this word: it may be its own voice
        }
        return true;
    }

    static String words(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z' ]+", " ").replaceAll("\\s+", " ").trim();
    }

    /**
     * Feeds 80 ms of sound. Returns true once a bare stop word was heard over Jarvis's voice.
     * When {@code speaking} is false the listening stream is let go.
     */
    boolean heard(Context c, short[] chunk, boolean speaking, String reply) {
        if (!speaking || (session == null && !FastEars.loaded())) { close(); return false; }
        try {
            if (session == null) {
                com.k2fsa.sherpa.onnx.OnlineRecognizer r = FastEars.recognizer(c);
                if (r == null) return false;
                session = new FastEars.Session(r);
            }
            boolean end = session.feed(chunk);
            if (!end && session.millis() < MAX_MS) return false;
            String said = end ? session.text() : "";
            close(); // a fresh stream for the next utterance
            return isStop(said, reply);
        } catch (Throwable t) {
            ErrorLog.ignored("InterruptEars.heard", t);
            close();
            return false;
        }
    }

    void close() {
        if (session != null) { session.close(); session = null; }
    }
}
