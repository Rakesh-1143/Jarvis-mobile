package com.growthos.jarvis;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Locale;

/**
 * Android WebView does not support the Web Speech API (webkitSpeechRecognition),
 * so the in-app mic uses Android's own SpeechRecognizer and sends results to the page
 * as "jarvis-native-speech" events: {type:"start"|"partial"|"result"|"error"|"end", text, error}. "partial" has the words so far.
 */
final class SpeechBridge {
    interface Sink { void send(String json); }
    private final Activity activity;
    private final Sink sink;
    private SpeechRecognizer recognizer;
    private boolean active;
    private TextToSpeech tts;
    private boolean ttsReady;
    private volatile boolean ttsFailed;
    private String pendingText, pendingLang;
    /** The last partial words of the current listen. */
    private String partial;
    private SpeechRoute.Listen listen;
    private String listenLang;
    private boolean voice;

    SpeechBridge(Activity activity, Sink sink) { this.activity = activity; this.sink = sink; }

    boolean isAvailable() { return SpeechRecognizer.isRecognitionAvailable(activity); }

    /** Must run on the UI thread. */
    void start(String lang) {
        if (!isAvailable()) { emit("error", null, "service-not-allowed"); emit("end", null, null); return; }
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(activity);
            recognizer.setRecognitionListener(new Listener());
        }
        if (active) { try { recognizer.cancel(); } catch (Exception ex) { ErrorLog.ignored("SpeechBridge.start", ex); } }
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        String l = (lang == null || lang.trim().isEmpty()) ? "en-IN" : lang.trim();
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, l);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, l);
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, activity.getPackageName());
        // Partial words are kept: on a moto g31 the final result sometimes came back empty although words were heard.
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        listen = SpeechRoute.start(activity, i, null, SpeechRoute.For.PAGE);
        PhoneRecognizer.silence(i);
        partial = null; listenLang = lang; voice = false;
        try { active = true; recognizer.startListening(i); }
        catch (Exception e) { active = false; emit("error", null, "audio-capture"); emit("end", null, null); }
        warmVoice(); // after the mic is asked for, so listening isn't held up; the answer is then spoken the moment it comes
    }

    /** Must run on the UI thread. */
    void stop() { if (recognizer != null && active) { try { recognizer.stopListening(); } catch (Exception ex) { ErrorLog.ignored("SpeechBridge.start", ex); } } }

    /** The language tag the voice is set to now (null = not set yet, e.g. a new engine). */
    private String langNow;

    /** Plain Java (unit-tested): is the voice already set to this language? */
    static boolean sameLanguage(String now, String want) { return now != null && now.equalsIgnoreCase(want); }

    /** Id of the reply being spoken now; the end of an older, cut-off reply is not reported as this one's end. */
    private volatile String speakingId;
    private int replies;
    private android.media.AudioFocusRequest focus;

    /** Speaks text with Android TextToSpeech; sends {type:"tts-end"} when done. */
    void speak(String text, String lang) {
        if (text == null || text.trim().isEmpty()) { emit("tts-end", null, null); return; }
        if (ownVoice(text, lang)) return;
        if (ttsFailed) {
            // The engine failed to load last time: try a fresh one, instead of this reply waiting forever for a voice
            // that never becomes ready (the page would never get "tts-end").
            ttsFailed = false; ttsReady = false;
            TextToSpeech dead = tts; tts = null;
            if (dead != null) { try { dead.shutdown(); } catch (Exception ex) { ErrorLog.ignored("SpeechBridge.initFailed", ex); } }
        }
        if (tts == null) {
            pendingText = text; pendingLang = lang;
            loadVoice();
            return;
        }
        if (!ttsReady) { pendingText = text; pendingLang = lang; return; }
        say(text, lang);
    }

    /**
     * Starts loading the phone voice (half a second to two seconds on most phones). Done when the mic starts, so the
     * voice is ready by the time the answer comes, instead of the first answer waiting for it.
     */
    void warmVoice() {
        if (JarvisVoice.on(activity)) JarvisVoice.warmUp(activity);
        if (tts == null && !ttsFailed) loadVoice();
    }

    /** One of Jarvis's own voices is saying a reply of the page. */
    private boolean own;

    /** Says a reply in the voice the owner picked. False: the phone's own voice has to (it is the picked one, or the reply is in Telugu). */
    private boolean ownVoice(String text, String lang) {
        if (!JarvisVoice.on(activity) || ListenPolicy.inCall(PhoneSound.mode(activity))) return false;
        String said = SayClean.forScreenReply(text);
        if (said.isEmpty() || SayClean.voiceTag(said, lang).toLowerCase(Locale.ROOT).startsWith("te")) return false;
        pendingText = null;
        if (tts != null && ttsReady) tts.stop();
        duck();
        String id = "kalki-reply-" + (++replies);
        speakingId = id;
        own = true;
        JarvisVoice.speak(activity, said, WakeWordService.prefs(activity).getFloat(WakeWordService.KEY_RATE, 1.0f), new JarvisVoice.Said() {
            @Override public void all() { finished(); }
            @Override public void cut() { finished(); }
            private void finished() { if (id.equals(speakingId)) own = false; ended(id); }
            @Override public void rest(String words) {
                if (!id.equals(speakingId)) return;
                own = false;
                if (ttsReady && tts != null) { say(words, lang); return; }
                pendingText = words; pendingLang = lang;
                if (tts == null) loadVoice();
            }
            @Override public boolean shown() { return false; } // the page shows the whole reply
        });
        return true;
    }

    private void loadVoice() {
        langNow = null;
        tts = new TextToSpeech(activity, status -> {
            ttsReady = status == TextToSpeech.SUCCESS;
            // Only a reply that was waiting gets its "tts-end"; a voice loaded early (warmVoice) has none.
            if (!ttsReady) { ttsFailed = true; boolean waiting = pendingText != null; pendingText = null; if (waiting) emit("tts-end", null, null); return; }
            if (tts == null) { ttsReady = false; return; } // the screen was closed while the voice was still loading
            try {
                tts.setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build());
            } catch (Exception ex) { ErrorLog.ignored("SpeechBridge.attributes", ex); }
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { }
                @Override public void onDone(String id) { ended(id); }
                @Override public void onError(String id) { ended(id); }
                @Override public void onStop(String id, boolean interrupted) { ended(id); }
            });
            // The reply asked for while the voice was loading is spoken now, not dropped.
            if (pendingText != null) { String t = pendingText; pendingText = null; say(t, pendingLang); }
        });
    }

    void stopSpeaking() {
        pendingText = null;
        if (own) { own = false; JarvisVoice.stop(); }
        if (tts != null && ttsReady) tts.stop();
        unduck();
    }

    private void ended(String id) {
        if (id == null || !id.equals(speakingId)) return; // an older reply that a newer one replaced
        speakingId = null;
        unduck();
        emit("tts-end", null, null);
    }

    private void say(String text, String lang) {
        // Never talk over a phone or video call.
        if (ListenPolicy.inCall(PhoneSound.mode(activity))) { emit("tts-end", null, null); return; }
        // The chat shows the whole answer: speak a clean, short version (no markdown, emoji or links).
        String said = SayClean.forScreenReply(text);
        if (said.isEmpty()) { emit("tts-end", null, null); return; }
        String tag = SayClean.voiceTag(said, lang);
        // Switching the voice's language can take a moment; it is skipped when the last reply used the same one.
        if (!sameLanguage(langNow, tag)) {
            int r = tts.setLanguage(Locale.forLanguageTag(tag));
            langNow = tag;
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(new Locale("en", "IN"));
                langNow = "en-IN";
                // An English voice can't read Hindi or Telugu letters: say why instead of reading out nothing.
                String script = SayClean.scriptLanguage(said);
                if (script != null) said = SayClean.noVoiceNote(script, true);
            }
        }
        // The speed the owner chose by voice ("speak slower", "dheere bolo") is used in the app's chat too.
        try { tts.setSpeechRate(WakeWordService.prefs(activity).getFloat(WakeWordService.KEY_RATE, 1.0f)); } catch (Exception ex) { ErrorLog.ignored("SpeechBridge.say", ex); }
        duck();
        String id = "kalki-reply-" + (++replies);
        speakingId = id;
        if (tts.speak(said, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) ended(id);
    }

    /** Lowers music while Jarvis speaks; given back in unduck(). */
    private synchronized void duck() {
        try {
            android.media.AudioManager am = (android.media.AudioManager) activity.getSystemService(android.content.Context.AUDIO_SERVICE);
            if (am == null || focus != null) return;
            android.media.AudioFocusRequest f = new android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setOnAudioFocusChangeListener(change -> { }).build();
            if (am.requestAudioFocus(f) == android.media.AudioManager.AUDIOFOCUS_REQUEST_GRANTED) focus = f;
        } catch (Exception ex) { ErrorLog.ignored("SpeechBridge.duck", ex); }
    }

    private synchronized void unduck() {
        android.media.AudioFocusRequest f = focus;
        focus = null;
        if (f == null) return;
        try {
            android.media.AudioManager am = (android.media.AudioManager) activity.getSystemService(android.content.Context.AUDIO_SERVICE);
            if (am != null) am.abandonAudioFocusRequest(f);
        } catch (Exception ex) { ErrorLog.ignored("SpeechBridge.unduck", ex); }
    }

    void destroy() { if (own) JarvisVoice.stop(); unduck(); if (tts != null) { tts.stop(); tts.shutdown(); tts = null; } active = false; if (recognizer != null) { try { recognizer.destroy(); } catch (Exception ex) { ErrorLog.ignored("SpeechBridge.say", ex); } recognizer = null; } }

    private void emit(String type, String text, String error) {
        try {
            JSONObject o = new JSONObject(); o.put("type", type);
            if (text != null) o.put("text", text);
            if (error != null) o.put("error", error);
            sink.send(o.toString());
        } catch (Exception ex) { ErrorLog.ignored("SpeechBridge.emit", ex); }
    }

    private static String errorCode(int e) {
        switch (e) {
            case SpeechRecognizer.ERROR_NO_MATCH:
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: return "no-speech";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: return "not-allowed";
            case SpeechRecognizer.ERROR_AUDIO: return "audio-capture";
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
            case SpeechRecognizer.ERROR_SERVER: return "network";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: return "busy";
            default: return "unknown";
        }
    }

    private final class Listener implements RecognitionListener {
        @Override public void onReadyForSpeech(Bundle b) { emit("start", null, null); }
        @Override public void onResults(Bundle b) {
            active = false;
            ArrayList<String> list = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            String text = list == null || list.isEmpty() || list.get(0) == null ? "" : list.get(0).trim();
            if (text.isEmpty() && partial != null) text = partial;
            partial = null;
            if (text.isEmpty()) SpeechRoute.nothing(activity, listen, voice, "empty result"); else { SpeechRoute.words(activity, listen, text, b); emit("result", text, null); }
            emit("end", null, null);
        }
        @Override public void onError(int e) {
            boolean wasActive = active; active = false;
            if (e == SpeechRecognizer.ERROR_CLIENT && !wasActive) return; // our own cancel/stop
            String heard = partial; partial = null;
            // "No speech" although words came in as partial results: use them.
            if (heard != null && (e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) { SpeechRoute.words(activity, listen, heard, null); emit("result", heard, null); emit("end", null, null); return; }
            SpeechRoute.nothing(activity, listen, voice || e == SpeechRecognizer.ERROR_NO_MATCH, "error " + e);
            if (ListenRecovery.offline(e) && SpeechRoute.noNetwork(listen)) { start(listenLang); return; } // the engine on the phone needs no connection
            emit("error", null, errorCode(e)); emit("end", null, null);
        }
        @Override public void onBeginningOfSpeech() { voice = true; }
        @Override public void onEndOfSpeech() { }
        @Override public void onPartialResults(Bundle b) {
            ArrayList<String> p = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (p == null || p.isEmpty() || p.get(0) == null || p.get(0).trim().isEmpty() || p.get(0).trim().equals(partial)) return;
            partial = p.get(0).trim();
            if (active) emit("partial", partial, null); // the page shows them while the owner speaks
        }
        @Override public void onBufferReceived(byte[] b) { }
        @Override public void onEvent(int t, Bundle b) { }
        @Override public void onRmsChanged(float r) { }
    }
}
