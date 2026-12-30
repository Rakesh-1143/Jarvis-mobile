package com.growthos.jarvis;

import android.os.Bundle;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import java.util.List;
import java.util.Locale;

/**
 * Jarvis's voice for {@link WakeWordService}: speaking long replies in parts, stopping mid-sentence, and
 * remembering when its own sound may still be in the microphone (so it doesn't wake itself). Main thread only.
 */
final class Speech {
    private final WakeWordService s;

    Speech(WakeWordService s) { this.s = s; }

    /** Stops speech, listening and queued steps of the current command. Nothing pending is sent. */
    void stopTalking() {
        LiveTyping.cut("interrupted");
        generation++;
        s.afterSpeech = null;
        s.fastHandler = null;
        s.asrWanted = false;
        s.listenNo++;
        s.pending.clear();
        s.ears.releaseRecognizer();
        MyVoice.stop();
        sentences.clear();
        if (s.tts != null) try { s.tts.stop(); } catch (Exception ex) { ErrorLog.ignored("Speech.stopTalking", ex); }
        s.speakingId = null;
        restoreEnglish();
        endedAt = stoppedAt = SystemClock.elapsedRealtime();
        s.ownSoundUntil = SystemClock.elapsedRealtime() + WakeWordService.ECHO_TAIL_MS;
    }

    /** After a Hindi or Telugu reply ends or is cut off, the English voice comes back (notes and greetings are English). */
    private void restoreEnglish() {
        if (language == null || s.tts == null) return;
        try { english(); } catch (Exception ex) { ErrorLog.ignored("Speech.restoreEnglish", ex); }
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

    /** A bare "stop" / "bas" / "chup" heard over Jarvis's voice (no wake word): stop talking, take no command. */
    void stopWord() {
        if (s.mode != WakeWordService.Mode.RESPONDING || s.stopping || s.speakingId == null) return;
        s.remember("", "stopped talking: heard \"stop\"");
        stopTalking();
        s.turn++;
        s.endInteraction();
    }

    /** Bumped by every new reply and by stopTalking(), so a reply still waiting for the voice to load can't speak late. */
    private int generation;
    /** Language the phone voice is set to other than English ("hi", "te"), or null for English. */
    private String language;
    /**
     * How long a reply waits for the phone voice to finish loading (it takes a second or two after Jarvis starts): up
     * to 4 s in all, checked every 100 ms so the first reply starts at most a tenth of a second after the voice is ready.
     */
    static final int READY_TRIES = 40, READY_STEP_MS = 100;
    /** The phone voice finished loading with an error (no speech engine, or a broken one): no reply waits the 4 s for it. */
    volatile boolean voiceBroken;

    void phoneVoice(String text) { phoneVoice(text, ++generation, 0, s.afterSpeech); }

    private void phoneVoice(String text, int gen, int tries, Runnable then) {
        if (gen != generation || s.afterSpeech != then) return; // stopped, or something newer is being said
        if (text == null) { s.main.post(this::speechFinished); return; }
        if (!s.ttsReady || s.tts == null) {
            // The first reply can come before the phone voice is ready: wait for it instead of dropping the reply.
            if (tries < READY_TRIES && !s.stopping && !voiceBroken) { s.main.postDelayed(() -> phoneVoice(text, gen, tries + 1, then), READY_STEP_MS); return; }
            s.remember("", "couldn't speak: the phone's text-to-speech voice isn't working");
            s.main.post(this::speechFinished);
            return;
        }
        // Never talk over a phone or video call; the steps still run.
        if (ListenPolicy.inCall(PhoneSound.mode(s))) { s.main.post(this::speechFinished); return; }
        try { s.tts.setSpeechRate(WakeWordService.prefs(s).getFloat(WakeWordService.KEY_RATE, 1.0f)); } catch (Exception ex) { ErrorLog.ignored("Speech.phoneVoice", ex); }
        // No markdown, emoji or links read out; Hindi/Telugu script read by a Hindi/Telugu voice.
        String said = useLanguage(SayClean.forVoiceOnly(text));
        // Long answers are spoken sentence by sentence, so the first words start sooner.
        List<String> parts = SpeechText.parts(said);
        if (parts.isEmpty()) { s.main.post(this::speechFinished); return; }
        String base = "jarvis-" + SystemClock.elapsedRealtime() + "-";
        s.speakingId = base + (parts.size() - 1);
        for (int k = 0; k < parts.size(); k++) speak(parts.get(k), k == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, base + k);
    }

    /** The sentences given to the phone voice, by their id, for {@link LiveCaption}. */
    private final java.util.Map<String, String> sentences = new java.util.HashMap<>();
    /** This voice tells which word it is at (most do). */
    private boolean tellsWords;

    /** Hands one sentence to the phone voice. */
    void speak(String sentence, int queue, String id) {
        if (queue == TextToSpeech.QUEUE_FLUSH) sentences.clear();
        sentences.put(id, sentence);
        s.tts.speak(sentence, queue, new Bundle(), id);
    }

    /** The phone voice begins a sentence (to = 0), or got to a word that ends at to. */
    void saying(String id, int to) {
        String sentence = sentences.get(id);
        if (sentence == null) return; // cut off meanwhile
        tellsWords |= to > 0;
        VoiceBus.saying(sentence, tellsWords ? to : -1);
    }

    /**
     * Speaks a web answer that is still arriving ({@link LiveText}): each sentence is said as soon as it is complete, so
     * the first words start before the AI has finished writing. "My voice", quiet runs and a voice that isn't ready
     * yet wait for the whole answer and say it the usual way. Only the end of the whole answer continues the conversation.
     */
    void live(LiveText answer, Runnable then) {
        int turn = s.turn;
        if (s.quietRun || MyVoice.on(s) || !s.ttsReady || s.tts == null || ListenPolicy.inCall(PhoneSound.mode(s))) {
            Speed.AI.execute(() -> {
                while (answer.next(20000) != null) { /* wait for the whole answer */ }
                String all = answer.text();
                s.main.post(() -> {
                    if (s.mode != WakeWordService.Mode.RESPONDING || turn != s.turn) return; // interrupted meanwhile
                    s.say(all, then);
                });
            });
            return;
        }
        s.afterSpeech = then;
        ownSound(60_000); // until speechFinished()
        if (s.mode == WakeWordService.Mode.RESPONDING) { VoiceBus.state("Speaking"); s.ensureMic(); } // so "Hey Jarvis" can interrupt
        int gen = ++generation;
        String base = "jarvis-live-" + SystemClock.elapsedRealtime() + "-";
        s.speakingId = base + "end"; // only the short silence queued after the last sentence ends the turn
        String name = WakeWordService.prefs(s).getString(WakeWordService.KEY_NAME, "Boss");
        try { s.tts.setSpeechRate(WakeWordService.prefs(s).getFloat(WakeWordService.KEY_RATE, 1.0f)); } catch (Exception ex) { ErrorLog.ignored("Speech.live", ex); }
        Speed.AI.execute(() -> {
            int[] k = {0};
            boolean first = true;
            for (String piece; (piece = answer.next(20000)) != null; first = false) {
                if (first) piece = AiVoice.withNote(piece); // "Using your Gemini key." once, as say() does
                final String p = "Boss".equals(name) ? piece : piece.replace("Boss", name);
                TestHooks.heard(p);
                s.main.post(() -> {
                    if (gen != generation || s.afterSpeech != then || s.tts == null) { answer.cancel(); return; } // stopped, turned off, or something newer is being said
                    for (String part : SpeechText.parts(useLanguage(SayClean.forVoiceOnly(p))))
                        speak(part, k[0] == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, base + k[0]++);
                });
            }
            s.main.post(() -> {
                if (gen != generation || s.afterSpeech != then || s.tts == null) return;
                String all = answer.text();
                s.lastSpoken = all;
                GeminiClient.noteSpoken(all);
                s.tts.playSilentUtterance(1, k[0] == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, base + "end");
            });
        });
    }

    /** Sets the phone voice's language for the script the text is written in; returns what to say. */
    private String useLanguage(String said) {
        String want = SayClean.scriptLanguage(said);
        try {
            if (want == null) { if (language != null) english(); return said; }
            if (want.equals(language)) return said;
            int r = s.tts.setLanguage(new Locale(want, "IN"));
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                // The English voice can't read this script; say so instead of reading out nothing.
                english();
                return SayClean.noVoiceNote(want, false);
            }
            language = want;
        } catch (Exception ex) { ErrorLog.ignored("Speech.useLanguage", ex); }
        return said;
    }

    private void english() {
        language = null;
        int r = s.tts.setLanguage(new Locale("en", "IN"));
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) s.tts.setLanguage(Locale.US);
        s.voices.applySavedVoice();
    }

    void spokenPartDone(String id) {
        if (id == null || !id.equals(s.speakingId)) return; // a short note, or an older reply that was cut off
        s.speakingId = null;
        // After a Hindi or Telugu reply, the English voice comes back (notes and greetings are spoken in English).
        restoreEnglish();
        speechFinished();
    }

    void ownSound(long ms) { long t = SystemClock.elapsedRealtime() + ms; if (s.ownSoundUntil < t) s.ownSoundUntil = t; }

    /** When Jarvis last stopped speaking (elapsedRealtime), for telling its echo from the owner repeating it. */
    volatile long endedAt;
    /** When Jarvis was last told to stop talking ("stop", "chup", an interruption), for notes still waiting to be said. */
    volatile long stoppedAt;

    void speechFinished() {
        endedAt = SystemClock.elapsedRealtime();
        s.ownSoundUntil = SystemClock.elapsedRealtime() + WakeWordService.ECHO_TAIL_MS;
        Runnable r = s.afterSpeech; s.afterSpeech = null;
        if (r != null) r.run();
    }
}
