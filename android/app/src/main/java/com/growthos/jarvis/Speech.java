package com.growthos.jarvis;

import android.os.Bundle;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import java.util.List;

/**
 * Jarvis's voice for {@link WakeWordService}: speaking long replies in parts, stopping mid-sentence, and
 * remembering when its own sound may still be in the microphone (so it doesn't wake itself). Main thread only.
 */
final class Speech {
    private final WakeWordService s;

    Speech(WakeWordService s) { this.s = s; }

    /** Stops speech, listening and queued steps of the current command. Nothing pending is sent. */
    void stopTalking() {
        s.afterSpeech = null;
        s.fastHandler = null;
        s.asrWanted = false;
        s.pending.clear();
        s.ears.releaseRecognizer();
        MyVoice.stop();
        if (s.tts != null) try { s.tts.stop(); } catch (Exception ex) { ErrorLog.ignored("Speech.stopTalking", ex); }
        s.speakingId = null;
        s.ownSoundUntil = SystemClock.elapsedRealtime() + WakeWordService.ECHO_TAIL_MS;
    }

    /**
     * "Hey Jarvis" over Jarvis's own voice that voice ID couldn't confirm: stop talking, take no command.
     * The owner says "Hey Jarvis" again (now checked properly) to give one.
     */
    void hush() {
        if (s.mode != WakeWordService.Mode.RESPONDING || s.stopping) return;
        s.remember("", "stopped talking: \"Hey Jarvis\" over my voice couldn't be checked as yours; say it again for a command");
        stopTalking();
        s.turn++;
        s.endInteraction();
    }

    void phoneVoice(String text) {
        if (!s.ttsReady || s.tts == null || text == null) { s.main.post(this::speechFinished); return; }
        try { s.tts.setSpeechRate(WakeWordService.prefs(s).getFloat(WakeWordService.KEY_RATE, 1.0f)); } catch (Exception ex) { ErrorLog.ignored("Speech.phoneVoice", ex); }
        // Long answers are spoken sentence by sentence, so the first words start sooner.
        List<String> parts = SpeechText.parts(text);
        if (parts.isEmpty()) { s.main.post(this::speechFinished); return; }
        String base = "jarvis-" + SystemClock.elapsedRealtime() + "-";
        s.speakingId = base + (parts.size() - 1);
        for (int k = 0; k < parts.size(); k++) s.tts.speak(parts.get(k), k == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, new Bundle(), base + k);
    }

    void spokenPartDone(String id) {
        if (id == null || !id.equals(s.speakingId)) return; // a short note, or an older reply that was cut off
        s.speakingId = null;
        speechFinished();
    }

    void ownSound(long ms) { long t = SystemClock.elapsedRealtime() + ms; if (s.ownSoundUntil < t) s.ownSoundUntil = t; }

    void speechFinished() {
        s.ownSoundUntil = SystemClock.elapsedRealtime() + WakeWordService.ECHO_TAIL_MS;
        Runnable r = s.afterSpeech; s.afterSpeech = null;
        if (r != null) r.run();
    }
}
