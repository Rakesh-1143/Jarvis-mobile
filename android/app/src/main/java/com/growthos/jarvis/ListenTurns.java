package com.growthos.jarvis;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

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

    void fastResult(String words) {
        java.util.function.Consumer<List<String>> h = s.fastHandler;
        s.fastHandler = null;
        if (h == null || s.mode != WakeWordService.Mode.RESPONDING || s.stopping || s.fastTurn != s.turn) return;
        final int attempt = s.fastAttempt;
        final boolean quiet = s.fastQuiet;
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
