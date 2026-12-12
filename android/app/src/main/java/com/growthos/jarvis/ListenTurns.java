package com.growthos.jarvis;

import android.media.AudioManager;
import android.speech.SpeechRecognizer;
import java.util.ArrayList;
import java.util.List;

/**
 * Hearing one command for {@link WakeWordService}: fast on-phone listening (words appear while you speak) with the
 * phone's own recognizer as the fallback, and the short beep that says "I'm listening". Main thread only.
 */
final class ListenTurns {
    private final WakeWordService s;

    ListenTurns(WakeWordService s) { this.s = s; }

    void listenFast(java.util.function.Consumer<List<String>> handler, int attempt, boolean quiet) {
        s.main.removeCallbacks(s.watchdog);
        s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
        s.fastHandler = handler; s.fastAttempt = attempt; s.fastQuiet = quiet; s.fastTurn = s.turn;
        WakeWordService.state = "Listening to your command";
        s.updateNotification("Listening…", false);
        VoiceBus.state("Listening");
        if (!quiet) beep(); // conversation mode listens again and again: a beep every few seconds would annoy
        s.asrWanted = true;
        s.micForRecognizer = false;
        s.ensureMic();
    }

    void fastPartial(String words) {
        if (s.fastHandler == null || words.isEmpty()) return;
        s.updateNotification("Heard: " + words, false);
        VoiceBus.partial(words);
    }

    /**
     * The command fast listening heard. voice = how much it sounded like the owner (voice ID), NaN when not checked;
     * need = the score voice ID asks for.
     */
    void fastResult(String words, float voice, float need) {
        java.util.function.Consumer<List<String>> h = s.fastHandler;
        s.fastHandler = null;
        if (h == null || s.mode != WakeWordService.Mode.RESPONDING || s.stopping || s.fastTurn != s.turn) return;
        final int attempt = s.fastAttempt;
        final boolean quiet = s.fastQuiet;
        // Jarvis's own reply coming back through the mic is not a command: treat it as nothing heard.
        if (ListenRecovery.echoOfReply(words, s.lastSpoken)) { s.remember(words, "ignored: my own reply heard back"); words = ""; voice = Float.NaN; }
        // Voice ID: someone else talking. In conversation mode (no "Hey Jarvis" this turn) Jarvis just keeps waiting
        // for the owner; after the owner's own "Hey Jarvis" only a clearly different voice is turned away.
        // Too short to judge: fine right after the owner's checked "Hey Jarvis", never in conversation mode (no wake word),
        // except "Stop Jarvis": ending the conversation is always safe, and the owner must be able to say it.
        boolean shortAfterWake = voice == SpeakerCheck.TOO_SHORT && (!quiet || VoiceCommand.endsWithStop(words));
        if (!words.isEmpty() && !Float.isNaN(voice) && !shortAfterWake && !SpeakerCheck.commandOk(voice, need, !quiet)) {
            s.remember(words, String.format(java.util.Locale.US, "ignored: not the owner's voice (match %.2f, needs %.2f)", voice, quiet ? need : need - SpeakerCheck.AFTER_WAKE_SLACK));
            if (quiet) { s.talk.quietMiss(); return; }
            s.say("Sorry Boss, that didn't sound like you, so I ignored it.", s::endInteraction);
            return;
        }
        if (words.isEmpty()) {
            if (quiet) { s.talk.quietMiss(); return; }
            s.remember("", "fast listening heard nothing" + (attempt < 1 ? ", listening again" : ""));
            if (attempt < 1) s.say("Sorry Boss, please say that again.", () -> listenFast(h, attempt + 1, false));
            else s.say("Sorry Boss, I didn't catch that.", s::endInteraction);
            return;
        }
        VoiceBus.heard(words);
        VoiceBus.state("Thinking");
        List<String> r = new ArrayList<>();
        r.add(words);
        h.accept(r);
    }

    /** Fast listening could not run: use the phone's recognizer for this and later commands. */
    void fastFailed() {
        java.util.function.Consumer<List<String>> h = s.fastHandler;
        s.fastHandler = null;
        s.fastOn = false;
        if (h == null || s.mode != WakeWordService.Mode.RESPONDING || s.stopping || s.fastTurn != s.turn) return;
        s.remember("", "fast listening unavailable, using the phone recognizer");
        listenGoogle(h, s.fastAttempt, s.fastQuiet);
    }

    void beep() {
        s.speech.ownSound(600);
        try {
            if (s.beeper == null) s.beeper = new android.media.ToneGenerator(AudioManager.STREAM_MUSIC, 45);
            s.beeper.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 90);
        } catch (Throwable ex) { ErrorLog.ignored("ListenTurns.beep", ex); }
    }

    /** The phone's recognizer (Google app). It needs the microphone, so the audio thread lets go first. */
    void listenGoogle(java.util.function.Consumer<List<String>> handler, int attempt, boolean quiet) {
        s.main.removeCallbacks(s.watchdog);
        s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
        s.micForRecognizer = true;
        final int myTurn = s.turn;
        s.whenMicFree(() -> { if (myTurn == s.turn && s.mode == WakeWordService.Mode.RESPONDING && !s.stopping) s.phoneRecognizer.startRecognizer(handler, attempt, quiet); }, 0);
    }

    void releaseRecognizer() {
        s.main.removeCallbacks(s.commandTimeout);
        s.main.removeCallbacks(s.notReady);
        s.micForRecognizer = false;
        SpeechRecognizer r = s.recognizer; s.recognizer = null;
        if (r != null) { try { r.cancel(); } catch (Exception ex) { ErrorLog.ignored("ListenTurns.releaseRecognizer", ex); } try { r.destroy(); } catch (Exception ex) { ErrorLog.ignored("ListenTurns.releaseRecognizer", ex); } }
    }
}
