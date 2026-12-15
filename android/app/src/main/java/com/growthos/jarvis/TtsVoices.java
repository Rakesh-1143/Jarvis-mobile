package com.growthos.jarvis;

import android.speech.tts.TextToSpeech;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The phone's text-to-speech voices that suit Jarvis (English, installed, offline first) for {@link WakeWordService},
 * and applying the one the owner picked. Runs on the service's main thread only.
 */
final class TtsVoices {
    private final WakeWordService s;

    TtsVoices(WakeWordService s) { this.s = s; }

    /** Offline voices installed for Indian English (Google's voices on most phones), in a stable order. */
    List<android.speech.tts.Voice> jarvisVoices() {
        List<android.speech.tts.Voice> out = new ArrayList<>();
        try {
            for (android.speech.tts.Voice v : s.tts.getVoices()) {
                Locale l = v.getLocale();
                if (l == null || !"en".equals(l.getLanguage()) || !"IN".equals(l.getCountry())) continue;
                if (v.isNetworkConnectionRequired() || v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
                out.add(v);
            }
        } catch (Exception ex) { ErrorLog.ignored("WakeWordService.jarvisVoices", ex); }
        out.sort((a, b) -> a.getName().compareTo(b.getName()));
        return out;
    }

    /** The saved voice found last time, for this text-to-speech engine and name: listing every voice is slow. */
    private android.speech.tts.Voice savedVoice;
    private Object savedFor;
    private String savedName;

    /** May the voice found last time be used again (plain Java, unit-tested)? Same engine object and same saved name. */
    static boolean reuse(Object engineThen, Object engineNow, String nameThen, String nameNow) {
        return engineThen != null && engineThen == engineNow && nameThen != null && nameThen.equals(nameNow);
    }

    /**
     * Runs after every Hindi or Telugu reply (the English voice comes back), so the voice is looked up once per engine
     * and kept, instead of listing all the phone's voices each time before the next reply can start.
     */
    void applySavedVoice() {
        String name = WakeWordService.prefs(s).getString(WakeWordService.KEY_VOICE, "");
        if (name.isEmpty()) return;
        android.speech.tts.Voice v = reuse(savedFor, s.tts, savedName, name) ? savedVoice : null;
        if (v == null) {
            for (android.speech.tts.Voice x : jarvisVoices()) if (x.getName().equals(name)) { v = x; break; }
            if (v == null) return;
            savedVoice = v; savedFor = s.tts; savedName = name;
        }
        try { if (s.tts.setVoice(v) != TextToSpeech.SUCCESS) savedFor = null; } catch (Exception ex) { savedFor = null; ErrorLog.ignored("WakeWordService.applySavedVoice", ex); }
    }
}
