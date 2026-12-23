package com.growthos.jarvis;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.RemoteException;
import android.os.SystemClock;
import android.provider.Settings;
import android.speech.RecognitionService;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import java.util.ArrayList;
import java.util.Collections;

/**
 * Test app only: a speech recognizer with no microphone, for {@link SpeedOnPhoneTest}. It "hears" the words in the
 * {@link #KEY} setting ("moment the last word ends|words_with_underscores", elapsedRealtime) and times itself as Jarvis asks a real one
 * to: partial words {@link #LAG_MS} after they are said, the final result once the silence Jarvis asked for is over,
 * or soon after stopListening(). A real recognizer may be quicker or slower than this.
 */
public final class PretendRecognizer extends RecognitionService {
    static final String KEY = "jarvis_pretend_words";
    static final long LAG_MS = 300;

    private final Handler main = new Handler(Looper.getMainLooper());
    private String words = "";
    private Callback listener;

    private interface Call { void run() throws RemoteException; }

    private static void send(Call c) { try { c.run(); } catch (RemoteException e) { android.util.Log.w("PretendRecognizer", e); } }

    private static Bundle heard(String text) {
        Bundle b = new Bundle();
        b.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, new ArrayList<>(Collections.singletonList(text)));
        return b;
    }

    @Override protected void onStartListening(Intent intent, Callback callback) {
        main.removeCallbacksAndMessages(null);
        listener = callback;
        send(() -> callback.readyForSpeech(new Bundle()));
        String said = Settings.Global.getString(getContentResolver(), KEY);
        if (said == null || said.indexOf('|') < 0) return;
        long end = Long.parseLong(said.substring(0, said.indexOf('|')));
        words = said.substring(said.indexOf('|') + 1).replace('_', ' ');
        long now = SystemClock.elapsedRealtime();
        if (end < now) return; // already said once
        long silence = intent.getLongExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500);
        main.postDelayed(() -> send(callback::beginningOfSpeech), Math.max(0, end - 600 - now));
        main.postDelayed(() -> send(() -> callback.partialResults(heard(words))), end + LAG_MS - now);
        main.postDelayed(this::finish, end + silence + LAG_MS - now);
    }

    private void finish() {
        main.removeCallbacksAndMessages(null);
        Callback c = listener;
        listener = null;
        if (c != null) send(() -> c.results(heard(words)));
    }

    @Override protected void onStopListening(Callback callback) { main.removeCallbacksAndMessages(null); main.postDelayed(this::finish, LAG_MS); }

    @Override protected void onCancel(Callback callback) { main.removeCallbacksAndMessages(null); listener = null; }
}
