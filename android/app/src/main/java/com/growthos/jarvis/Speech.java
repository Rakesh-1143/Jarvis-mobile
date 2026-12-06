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
