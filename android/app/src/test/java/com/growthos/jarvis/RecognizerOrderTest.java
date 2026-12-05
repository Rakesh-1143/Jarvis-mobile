package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/** Which speech recognizer Jarvis tries first, and what it falls back to when one doesn't start. */
public class RecognizerOrderTest {
    private static final String GOOGLE = "com.google.android.googlequicksearchbox/com.google.android.voicesearch.serviceapi.GoogleRecognitionService";
    private static final String TTS = "com.google.android.tts/com.google.android.apps.speech.tts.googletts.service.GoogleTTSRecognitionService";
    private static final String OTHER = "com.example.asr/com.example.asr.Service";

    @Test public void googleAppFirstThenThePhoneDefault() {
        assertEquals(Arrays.asList(GOOGLE, TTS, OTHER), JarvisRecognitionService.order(Arrays.asList(OTHER, TTS, GOOGLE), null, TTS));
    }

    @Test public void theOneThatWorkedLastTimeGoesFirst() {
        assertEquals(Arrays.asList(TTS, GOOGLE, OTHER), JarvisRecognitionService.order(Arrays.asList(OTHER, TTS, GOOGLE), TTS, TTS));
    }

    @Test public void onlyInstalledOnesAndNoRepeats() {
        List<String> installed = Collections.singletonList(TTS);
        assertEquals(installed, JarvisRecognitionService.order(installed, GOOGLE, OTHER));
        assertEquals(Collections.<String>emptyList(), JarvisRecognitionService.order(Collections.<String>emptyList(), GOOGLE, TTS));
    }
}
