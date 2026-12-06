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

    void applySavedVoice() {
        String name = WakeWordService.prefs(s).getString(WakeWordService.KEY_VOICE, "");
        if (name.isEmpty()) return;
        for (android.speech.tts.Voice v : jarvisVoices()) if (v.getName().equals(name)) { try { s.tts.setVoice(v); } catch (Exception ex) { ErrorLog.ignored("WakeWordService.applySavedVoice", ex); } return; }
    }
}
