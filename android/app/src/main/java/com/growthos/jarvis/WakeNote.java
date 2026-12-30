package com.growthos.jarvis;

import android.speech.tts.TextToSpeech;

/**
 * Short spoken notes ("Message sent, Boss.", a reminder) for {@link WakeWordService#announce}. A note that arrives
 * while the phone voice is still loading, or while Jarvis is busy with a command, waits a little instead of being
 * dropped; a note never talks over a phone or video call. Main thread only.
 */
final class WakeNote {
    private WakeNote() { }

    enum Step { SPEAK, WAIT, DROP }

    /** How often, and how many times, a waiting note looks again (about 20 s in all). */
    static final int MAX_TRIES = 40;
    static final long STEP_MS = 500L;
    /** How many times a note kept for an open conversation looks again (about 10 minutes in all). */
    static final int MAX_HELD = 1200;

    /**
     * What to do with a note now. inCall: a phone or internet call is going on (Jarvis must not talk over it);
     * voiceReady: the phone's text-to-speech voice has loaded; busy: Jarvis is hearing or answering a command.
     */
    static Step decide(boolean stopping, boolean inCall, boolean voiceReady, boolean busy, int tries) {
        return decide(stopping, inCall, voiceReady, busy, tries, false);
    }

    /** The same; hushed = the owner told Jarvis to stop talking ("stop", "chup") after the note came: it is not said later. */
    static Step decide(boolean stopping, boolean inCall, boolean voiceReady, boolean busy, int tries, boolean hushed) {
        return decide(stopping, inCall, voiceReady, busy, tries, hushed, false, 0);
    }

    /**
     * The same; conversationOpen = Jarvis is only waiting for the next command of a conversation (it may wait a long
     * time): the note is kept, not dropped, and said once the conversation ends (up to {@link #MAX_HELD} looks).
     * It is not said during the conversation, so its words cannot be heard as the owner's next command.
     */
    static Step decide(boolean stopping, boolean inCall, boolean voiceReady, boolean busy, int tries, boolean hushed,
                       boolean conversationOpen, int held) {
        if (stopping || inCall || hushed) return Step.DROP;
        if (voiceReady && !busy) return Step.SPEAK;
        if (busy && conversationOpen && held < MAX_HELD) return Step.WAIT;
        return tries < MAX_TRIES ? Step.WAIT : Step.DROP;
    }

    /** Jarvis is in conversation mode, only listening for the next command (same test as WakeWordService.talking). */
    static boolean conversationOpen(WakeWordService w) {
        return w.mode == WakeWordService.Mode.RESPONDING && w.sessionListen && (w.fastHandler != null || w.recognizer != null);
    }

    /** Rough time a note takes to say, so the wake word ignores Jarvis's own voice meanwhile (capped at 15 s). */
    static long speakingMs(String text) {
        int n = text == null ? 0 : text.length();
        return Math.min(15_000L, 1_000L + n * 80L);
    }

    static void speak(WakeWordService w, String text, int tries) { speak(w, text, tries, 0, android.os.SystemClock.elapsedRealtime()); }

    /** since = when the note came (elapsedRealtime); held = looks spent waiting for an open conversation to end. */
    private static void speak(WakeWordService w, String text, int tries, int held, long since) {
        if (text == null || text.trim().isEmpty()) return;
        boolean open = conversationOpen(w);
        Step step = decide(w.stopping || WakeWordService.running() != w, ListenPolicy.inCall(PhoneSound.mode(w)),
                w.ttsReady && w.tts != null, w.mode == WakeWordService.Mode.RESPONDING, tries, w.speech.stoppedAt >= since,
                open, held);
        if (step == Step.WAIT) {
            int nextTries = open ? 0 : tries + 1, nextHeld = open ? held + 1 : held; // only one busy stretch over ~20 s drops it
            w.main.postDelayed(() -> speak(w, text, nextTries, nextHeld, since), STEP_MS);
            return;
        }
        if (step == Step.DROP) { android.util.Log.i("JarvisWake", "note not spoken (in a call, stopped, busy too long or no voice)"); return; }
        w.speech.ownSound(speakingMs(text)); // its words must not wake Jarvis
        w.speech.speak(SayClean.clean(text), TextToSpeech.QUEUE_ADD, "jarvis-note-" + android.os.SystemClock.elapsedRealtime());
    }
}
