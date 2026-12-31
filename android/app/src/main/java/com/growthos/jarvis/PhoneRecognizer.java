package com.growthos.jarvis;

import android.Manifest;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import java.util.ArrayList;
import java.util.List;

/**
 * The phone's own speech recognizer (Google app or another installed one) for {@link WakeWordService}, used when
 * fast listening is off. Tries the next recognizer when one never starts, uses partial words when the final result
 * comes back empty, and retries short misses. Main thread only.
 */
final class PhoneRecognizer {
    private final WakeWordService s;

    /** The listen that is running, or the last one. */
    private SpeechRoute.Listen listen;

    PhoneRecognizer(WakeWordService s) { this.s = s; }

    /** The recognizer listened, but gave no answer at all in the time it has. */
    void noAnswer() { if (listen != null) SpeechRoute.nothing(s, listen, true, "no answer"); }

    void startRecognizer(java.util.function.Consumer<List<String>> handler, int attempt, boolean quiet) { startRecognizer(handler, attempt, quiet, s.secretListen && offlineOnly(s) ? OFFLINE_ONLY : 0); }

    /** pick for Android's own engine that never goes online, tried first for the spoken unlock password. */
    private static final int OFFLINE_ONLY = -1;

    /** True when Android has a speech engine that never sends the voice over the internet (Android 12 and later, on some phones). */
    static boolean offlineOnly(Context c) { return Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(c); }

    /**
     * pick = which of the phone's recognizers to use (JarvisRecognitionService.delegates; past the end = Android's default).
     * If the chosen one doesn't start listening within READY_TIMEOUT_MS (seen on a moto g31: the Google app's recognizer
     * never connected, so the command after "Hey Jarvis" was lost), Jarvis tries the next one.
     */
    void startRecognizer(java.util.function.Consumer<List<String>> handler, int attempt, boolean quiet, int pick) {
        VoiceBus.state(quiet ? "Ready" : "Listening");
        s.micForRecognizer = true; // keep the audio thread off the mic, also when trying the next recognizer
        final List<ComponentName> choices = QuickRecognizers.get(s, SystemClock.elapsedRealtime()); // kept a minute: the mic opens sooner
        final boolean offline = pick == OFFLINE_ONLY;
        final ComponentName delegate = !offline && pick < choices.size() ? choices.get(pick) : null;
        try {
            s.recognizer = offline && Build.VERSION.SDK_INT >= 31 ? SpeechRecognizer.createOnDeviceSpeechRecognizer(s)
                    : delegate != null ? SpeechRecognizer.createSpeechRecognizer(s, delegate) : SpeechRecognizer.createSpeechRecognizer(s);
        } catch (Exception e) {
            ErrorLog.ignored("PhoneRecognizer.startRecognizer", e);
            if (quiet) { s.talk.quietMiss(); return; } // conversation mode never speaks about listening problems
            s.say("Sorry Boss, speech recognition is not available.", s::endInteraction);
            return;
        }
        final SpeechRecognizer mine = s.recognizer;
        final int myTurn = s.turn;
        final long startedAt = SystemClock.elapsedRealtime();
        final boolean[] began = {false};
        final boolean[] ready = {false};
        final int[] lastError = {-1}; // why the last recognizer failed, so the final words say what to fix
        // The last partial words. On a moto g31 Google's final result sometimes came back empty (NO_SPEECH) although the
        // phone had transcribed the command; then the partial words are the best we have.
        final String[] partial = {null};
        final boolean more = offline || delegate != null; // Android's default is the last thing to try
        // Right after "Send it, Boss?": a clear "yes"/"haan"/"vaddu" whose words stop changing for a moment is the whole
        // answer, so listening stops then instead of waiting the 1-1.5 s end-of-command silence (ShortAnswer).
        final boolean shortAnswer = s.ears.shortAnswer;
        final Runnable[] earlyEnd = {null};
        // Right after Jarvis's own open question ("What should the message say?") the answer is free words, not a command:
        // "go home" there is a message that may go on after a breath, so a clear command does not end that listen early.
        final boolean commandEnds = !LiveTyping.on() && clearCommandMayEnd(s.lastSpoken, SystemClock.elapsedRealtime() - s.speech.endedAt);
        final Runnable tryNext = () -> {
            s.remember("", "speech recognizer " + (offline ? "on this phone" : delegate == null ? "default" : delegate.getPackageName()) + " did not start" + (more ? ", trying the next one" : ""));
            s.ears.releaseRecognizer();
            if (more && s.mode == WakeWordService.Mode.RESPONDING && myTurn == s.turn && !s.stopping) startRecognizer(handler, attempt, quiet, pick + 1);
            else if (!MicBusy.busyError(lastError[0], s.audioMode()) && s.mode == WakeWordService.Mode.RESPONDING && myTurn == s.turn && !s.stopping
                    && s.ears.fastTakesOver(EarsChoice.Failure.DID_NOT_START, handler, attempt, quiet)) QuickRecognizers.forget();
            else if (quiet) { QuickRecognizers.forget(); s.talk.quietMiss(); }
            else if (MicBusy.busyError(lastError[0], s.audioMode())) { QuickRecognizers.forget(); MicBusy.tell(s, s::endInteraction); }
            else { QuickRecognizers.forget(); s.say(errorWords(lastError[0], FastEars.installed(s)), s::endInteraction); }
        };
        s.notReady = () -> { if (s.recognizer == mine && !ready[0]) tryNext.run(); };
        s.recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onResults(Bundle b) {
                cancelEarlyEnd(); // the listen is over: a pending early end has nothing left to stop
                // A late answer from a recognizer that was already given up on (timed out, or replaced by the next one)
                // must not run a command after Jarvis moved on, nor close the recognizer that is listening now.
                if (s.recognizer != mine) { s.remember("", "late result from an old speech recognizer ignored"); return; }
                // Blank and repeated guesses dropped; a guess that heard "hey jarvis" plus the command goes first.
                ArrayList<String> r = ListenRecovery.tidyGuesses(b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION));
                s.ears.releaseRecognizer();
                if (r.isEmpty() && partial[0] != null) {
                    s.remember("", "empty final result, using the partial words");
                    r = new ArrayList<>(); r.add(partial[0]);
                }
                if (r.isEmpty()) SpeechRoute.nothing(s, listen, began[0], "empty result"); else SpeechRoute.words(s, listen, r.get(0), b);
                if (r != null && !r.isEmpty() && r.get(0) != null) { VoiceBus.heard(VoiceUnlockFlow.shown(s, r.get(0))); VoiceBus.state("Thinking"); }
                handler.accept(r == null ? new ArrayList<>() : r);
            }
            @Override public void onError(int e) {
                cancelEarlyEnd();
                if (s.recognizer != mine) return; // an old recognizer's error (already released or replaced): not ours
                boolean miss = e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT;
                if (miss && partial[0] != null && s.recognizer == mine) { // "no speech" although words came in as partial results
                    String words = partial[0];
                    s.ears.releaseRecognizer();
                    s.remember("", "speech miss " + e + " but partial words heard, using them");
                    SpeechRoute.words(s, listen, words, null);
                    ArrayList<String> r = new ArrayList<>(); r.add(words);
                    VoiceBus.heard(VoiceUnlockFlow.shown(s, words)); VoiceBus.state("Thinking");
                    handler.accept(r);
                    return;
                }
                // Failed before it ever listened (not connected, busy, client error): another recognizer may work.
                if (!ready[0] && !miss && e != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS && !ListenRecovery.offline(e)) {
                    s.remember("", "speech error " + e + " (" + speechError(e) + ") before listening");
                    lastError[0] = e;
                    tryNext.run();
                    return;
                }
                s.ears.releaseRecognizer();
                SpeechRoute.nothing(s, listen, e == SpeechRecognizer.ERROR_NO_MATCH || miss && began[0] || noLanguage(e), "error " + e);
                // No connection to Google's online engine: the one on the phone hears this command (again, when it was already said).
                if (ListenRecovery.offline(e) && SpeechRoute.noNetwork(listen) && s.mode == WakeWordService.Mode.RESPONDING && myTurn == s.turn && !s.stopping) {
                    s.remember("", "online speech engine: " + speechError(e) + ", using the one on the phone");
                    if (began[0] && !quiet) s.say("Sorry Boss, please say that again.", () -> s.listen(handler, attempt, false));
                    else startRecognizer(handler, attempt, quiet);
                    return;
                }
                if (ListenRecovery.offline(e) && s.mode == WakeWordService.Mode.RESPONDING && myTurn == s.turn && !s.stopping
                        && s.ears.fastTakesOver(EarsChoice.Failure.NO_INTERNET, handler, attempt, quiet)) return;
                // A quiet (conversation-mode) listen never speaks: background noise or a dropped network must not make
                // Jarvis talk over the room again and again. No internet ends conversation mode instead of retrying.
                if (quiet) {
                    boolean offline = ListenRecovery.offline(e);
                    s.remember("", "quiet listen (" + listen.engine() + "): speech " + (miss ? "miss " : "error ") + e + " after " + (SystemClock.elapsedRealtime() - startedAt) + " ms" + (began[0] ? " (heard a voice)" : "")
                            + (s.sound.loud() ? ", sound playing" : "") + (offline ? ", conversation mode ended" : ""));
                    if (offline) s.session.end();
                    s.talk.quietMiss();
                    return;
                }
                if (miss && attempt < 2) {
                    long ms = SystemClock.elapsedRealtime() - startedAt;
                    s.remember("", "speech miss " + e + " (" + listen.engine() + ") after " + ms + " ms" + (began[0] ? " (heard voice)" : "") + ", listening again");
                    if (began[0]) s.say("Sorry Boss, please say that again.", () -> s.listen(handler, attempt + 1, quiet));
                    else { final int myTurn = s.turn; s.main.postDelayed(() -> { if (s.mode == WakeWordService.Mode.RESPONDING && myTurn == s.turn && s.recognizer == null && !s.stopping) startRecognizer(handler, attempt + 1, quiet); }, 400); }
                    return;
                }
                // Busy, client error or an audio glitch after it was listening: usually gone a moment later, so try
                // again quietly, waiting longer each time (never a tight loop), before saying anything.
                long wait = ListenRecovery.glitchRetryDelay(e, attempt);
                if (wait >= 0) {
                    s.remember("", "speech error " + e + " (" + speechError(e) + "), trying again in " + wait + " ms");
                    final int turnNow = s.turn;
                    s.main.postDelayed(() -> { if (s.mode == WakeWordService.Mode.RESPONDING && turnNow == s.turn && s.recognizer == null && !s.stopping) startRecognizer(handler, attempt + 1, quiet); }, wait);
                    return;
                }
                s.remember("", "speech error " + e + " (" + speechError(e) + ")");
                if (MicBusy.busyError(e, s.audioMode())) { MicBusy.tell(s, s::endInteraction); return; }
                boolean micAllowed = s.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
                s.say(errorWords(e, FastEars.installed(s), micAllowed), s::endInteraction);
            }
            @Override public void onReadyForSpeech(Bundle b) { started(); }
            @Override public void onBeginningOfSpeech() { began[0] = true; started(); }
            private void started() {
                if (ready[0]) return;
                ready[0] = true;
                s.main.removeCallbacks(s.notReady);
                JarvisRecognitionService.worked(delegate);
                QuickRecognizers.worked(delegate);
            }
            @Override public void onRmsChanged(float v) { }
            @Override public void onBufferReceived(byte[] b) { }
            @Override public void onEndOfSpeech() { }
            @Override public void onPartialResults(Bundle b) {
                ArrayList<String> p = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (p != null && !p.isEmpty() && p.get(0) != null && !p.get(0).trim().isEmpty()) { partial[0] = p.get(0).trim(); s.updateNotification("Heard: " + VoiceUnlockFlow.shown(s, p.get(0)), false); if (!s.secretListen) VoiceBus.partial(p.get(0)); }
                endSoon(partial[0]);
            }
            /**
             * A clear short yes/no (after Jarvis's question) that stays the same for ShortAnswer.PARTIAL_STABLE_MS, or a clear
             * closed command ("turn on the torch") that stays the same for ClearCommand.PARTIAL_STABLE_MS, ends the listen
             * without the full end silence; new words wait again.
             */
            private void endSoon(String words) {
                cancelEarlyEnd();
                boolean clear = (shortAnswer || commandEnds) && (shortAnswer ? ShortAnswer.complete(words) : ClearCommand.complete(words));
                if (!clear) return;
                earlyEnd[0] = () -> {
                    if (s.recognizer != mine || !words.equals(partial[0])) return;
                    s.remember("", (shortAnswer ? "short answer \"" : "clear command \"") + VoiceUnlockFlow.shown(s, words) + "\" heard, ending the listen early");
                    try { mine.stopListening(); } catch (Exception ex) { ErrorLog.ignored("PhoneRecognizer.endSoon", ex); }
                };
                s.main.postDelayed(earlyEnd[0], shortAnswer ? ShortAnswer.PARTIAL_STABLE_MS : ClearCommand.PARTIAL_STABLE_MS);
            }
            /** Drops a posted early end (new words came, or the listen already ended), so no old one fires later. */
            private void cancelEarlyEnd() {
                if (earlyEnd[0] != null) s.main.removeCallbacks(earlyEnd[0]);
                earlyEnd[0] = null;
            }
            @Override public void onEvent(int t, Bundle b) { }
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN");
        // More alternatives give the command, app and contact matching more chances when the top guess is a mishearing.
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, MAX_GUESSES);
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, s.getPackageName());
        silence(i);
        if (!s.secretListen && !quiet) NearCommand.bias(s, i); // API 33+: expect known commands, app and contact names
        listen = SpeechRoute.start(s, i, delegate, s.secretListen ? SpeechRoute.For.SECRET : quiet ? SpeechRoute.For.FOLLOW_UP : attempt > 0 ? SpeechRoute.For.AGAIN : SpeechRoute.For.COMMAND);
        try { s.recognizer.startListening(i); }
        catch (Exception e) { tryNext.run(); return; }
        s.main.postDelayed(s.notReady, WakeWordService.READY_TIMEOUT_MS);
        s.main.removeCallbacks(s.commandTimeout);
        s.main.postDelayed(s.commandTimeout, WakeWordService.COMMAND_TIMEOUT_MS);
    }

    /** How soon after Jarvis's question ends a listen counts as its answer. */
    static final long ANSWER_WINDOW_MS = 3000;

    /**
     * Whether a clear closed command ("turn on the torch") may end this listen early: not when it is the answer to a
     * question Jarvis has just asked (lastSpoken ending in "?", sinceSpokenMs ago), where any words are the answer.
     */
    static boolean clearCommandMayEnd(String lastSpoken, long sinceSpokenMs) {
        boolean asked = lastSpoken != null && lastSpoken.trim().endsWith("?");
        return !(asked && sinceSpokenMs >= 0 && sinceSpokenMs < ANSWER_WINDOW_MS);
    }

    /** Alternatives asked from the recognizer. */
    static final int MAX_GUESSES = 5;
    /** Silence that ends a command. People pause before a name or number ("call ... Ravi"), so not much shorter. */
    static final int END_SILENCE_MS = 1500;
    /** Silence after which the command may be complete. */
    static final int MAYBE_END_SILENCE_MS = 1000;

    /** End-of-speech timing hints, as whole numbers: Google's engine takes a long for 0. Recognizers that don't support them ignore them. */
    static void silence(Intent i) {
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, END_SILENCE_MS);
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, MAYBE_END_SILENCE_MS);
    }

    /** The engine has no language pack for our language: it can't hear anything. */
    private static boolean noLanguage(int e) { return e == ListenRecovery.ERROR_LANGUAGE_NOT_SUPPORTED || e == ListenRecovery.ERROR_LANGUAGE_UNAVAILABLE; }

    /**
     * What Jarvis says when the phone's recognizer fails (fast listening is off whenever this recognizer runs), so each
     * error says what to do. No internet points to the "Fast listening (on the phone, no internet)" part of Jarvis setup,
     * by its button: "Use fast listening" when the model is on the phone, else "Download fast listening".
     * fastDownloaded: the fast listening model is on the phone (then it only needs turning on).
     */
    static String errorWords(int e, boolean fastDownloaded) {
        switch (e) {
            case SpeechRecognizer.ERROR_NETWORK: case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: case SpeechRecognizer.ERROR_SERVER:
            case ListenRecovery.ERROR_SERVER_DISCONNECTED: case ListenRecovery.ERROR_TOO_MANY_REQUESTS:
                return fastDownloaded ? "Boss, there's no internet. To hear you offline, tap Use fast listening in Jarvis setup under Hey Jarvis and your voice."
                        : "Boss, there's no internet. To hear you offline, tap Download fast listening in Jarvis setup under Hey Jarvis and your voice when you're on Wi-Fi.";
            case SpeechRecognizer.ERROR_NO_MATCH: case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: return "Sorry Boss, I didn't catch that.";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: case SpeechRecognizer.ERROR_AUDIO: return "Boss, the microphone is busy with another app.";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: return "Boss, I need microphone permission. Open Jarvis setup and allow it under Basics to get started.";
            case ListenRecovery.ERROR_LANGUAGE_NOT_SUPPORTED: case ListenRecovery.ERROR_LANGUAGE_UNAVAILABLE:
                return "Boss, the phone's speech recognizer has no English language pack. Download it in the Google app's voice settings, or turn on fast listening in Jarvis setup under Hey Jarvis and your voice.";
            default: return "Sorry Boss, I couldn't listen just now.";
        }
    }

    /**
     * The same, for a listen that may have failed although Jarvis has the microphone permission (micAllowed). From Android 12 on the
     * recognizer's own app needs that permission too, and Android can keep the microphone from Jarvis until it was opened once. Jarvis
     * setup would only show the microphone as allowed then.
     */
    static String errorWords(int e, boolean fastDownloaded, boolean micAllowed) {
        if (e != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS || !micAllowed) return errorWords(e, fastDownloaded);
        return "Boss, Android isn't letting me use the microphone. Open Jarvis once and ask me again. If that doesn't help, allow the microphone for the Google app in the phone's settings.";
    }

    static String speechError(int e) {
        switch (e) {
            case SpeechRecognizer.ERROR_NO_MATCH: return "no words recognized";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: return "no speech heard";
            case SpeechRecognizer.ERROR_NETWORK: case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: case SpeechRecognizer.ERROR_SERVER:
            case ListenRecovery.ERROR_SERVER_DISCONNECTED: case ListenRecovery.ERROR_TOO_MANY_REQUESTS: return "network";
            case ListenRecovery.ERROR_LANGUAGE_NOT_SUPPORTED: case ListenRecovery.ERROR_LANGUAGE_UNAVAILABLE: return "language pack missing";
            case SpeechRecognizer.ERROR_AUDIO: return "microphone busy or audio error";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: return "recognizer busy";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: return "permission";
            case SpeechRecognizer.ERROR_CLIENT: return "client";
            default: return "other";
        }
    }
}
