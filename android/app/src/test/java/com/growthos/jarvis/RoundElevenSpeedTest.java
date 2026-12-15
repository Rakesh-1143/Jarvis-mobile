package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.Test;

/** Round 11: speed. Less waiting between the end of a spoken command and Jarvis acting and answering. */
public class RoundElevenSpeedTest {
    private static String src(String name) throws Exception {
        Path p = Paths.get("android/app/src/main/java/com/growthos/jarvis", name);
        if (!Files.exists(p)) p = Paths.get("src/main/java/com/growthos/jarvis", name);
        return new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
    }

    // ---------- app list: kept while nothing was installed, removed or updated ----------

    @Test public void appListKeptWhileNoPackageChanged() {
        Set<String> none = Collections.emptySet();
        long min = 60_000;
        assertEquals(LauncherApps.Refresh.FULL, LauncherApps.refresh(false, 0, 0, null));
        assertEquals(LauncherApps.Refresh.KEEP, LauncherApps.refresh(true, 30_000, 30_000, null));
        // The 2 minute cache ran out but Android says nothing changed: no slow label reading.
        assertEquals(LauncherApps.Refresh.KEEP, LauncherApps.refresh(true, 5 * min, 5 * min, none));
        // An app was installed: read the list again, keeping the labels of apps that didn't change.
        assertEquals(LauncherApps.Refresh.LABELS_KEPT, LauncherApps.refresh(true, 5 * min, 5 * min, new HashSet<>(Arrays.asList("com.new.app"))));
        // Android can't tell: read again (as before).
        assertEquals(LauncherApps.Refresh.LABELS_KEPT, LauncherApps.refresh(true, 5 * min, 5 * min, null));
        // Every 30 minutes every label is read again (a language change renames apps).
        assertEquals(LauncherApps.Refresh.FULL, LauncherApps.refresh(true, 5 * min, LauncherApps.FULL_RELOAD_MS, none));
    }

    @Test public void onlyChangedAppsGetTheirLabelReadAgain() {
        Set<String> changed = new HashSet<>(Arrays.asList("com.whatsapp"));
        assertTrue(LauncherApps.reuseLabel("YouTube", "com.google.android.youtube", changed));
        assertFalse(LauncherApps.reuseLabel("WhatsApp", "com.whatsapp", changed));
        assertFalse("a new app has no label yet", LauncherApps.reuseLabel(null, "com.new", changed));
        assertFalse("unknown changes: read every label", LauncherApps.reuseLabel("YouTube", "com.google.android.youtube", null));
    }

    @Test public void appListStillWarmedAndSequenceReadBeforeTheList() throws Exception {
        String s = src("LauncherApps.java");
        assertTrue(s.contains("getChangedPackages"));
        assertTrue(s.indexOf("int seqNow = currentSequence(pm)") < s.indexOf("cache = Collections.unmodifiableList(load(pm, changed))"));
        assertTrue(s.contains("Learning.load(c);"));
    }

    // ---------- recognizer list kept a minute ----------

    @Test public void recognizerListKeptForAMinute() throws Exception {
        assertFalse(QuickRecognizers.fresh(false, 0));
        assertTrue(QuickRecognizers.fresh(true, 0));
        assertTrue(QuickRecognizers.fresh(true, QuickRecognizers.KEEP_MS - 1));
        assertFalse(QuickRecognizers.fresh(true, QuickRecognizers.KEEP_MS));
        assertFalse("clock went back", QuickRecognizers.fresh(true, -5));
        String p = src("PhoneRecognizer.java");
        assertTrue(p.contains("QuickRecognizers.get(s, SystemClock.elapsedRealtime())"));
        assertFalse(p.contains("JarvisRecognitionService.delegates(s)"));
        assertTrue("a different recognizer working changes the order", p.contains("QuickRecognizers.worked(delegate)"));
        assertTrue("none started: read the list again", p.contains("QuickRecognizers.forget()"));
    }

    // ---------- first reply starts sooner once the voice is ready ----------

    @Test public void firstReplyPollsTheVoiceOftenButWaitsAsLong() {
        assertEquals(100, Speech.READY_STEP_MS);
        assertEquals("still waits up to 4 s for the phone voice", 4000, Speech.READY_TRIES * Speech.READY_STEP_MS);
    }

    @Test public void savedVoiceLookedUpOncePerEngine() throws Exception {
        Object engine = new Object();
        assertTrue(TtsVoices.reuse(engine, engine, "en-in-x-ene-local", "en-in-x-ene-local"));
        assertFalse("new engine", TtsVoices.reuse(engine, new Object(), "a", "a"));
        assertFalse("owner picked another voice", TtsVoices.reuse(engine, engine, "a", "b"));
        assertFalse(TtsVoices.reuse(null, null, "a", "a"));
        assertTrue(src("TtsVoices.java").contains("setVoice(v) != TextToSpeech.SUCCESS) savedFor = null"));
    }

    // ---------- name matching: same answers, much less work ----------

    private static String oldNorm(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return n.toLowerCase(Locale.ROOT).replace("'", "").replaceAll("[^a-z0-9]+", " ").trim();
    }

    @Test public void normGivesTheSameAnswersAsBefore() {
        List<String> words = Arrays.asList("YouTube", "  Amma ❤️ ", "Café Coffee Day", "Ravi's Phone", "ZEE5", "JioHotstar",
                "Žofie Nováková", "", "!!!", "G-Pay", "MyJio", "Señor", "రవి", "राम", "Ⅻ", "ŒUVRE", "İstanbul");
        for (int round = 0; round < 2; round++) // second round comes from the remembered answers
            for (String w : words) assertEquals(w, oldNorm(w), AppMatcher.norm(w));
        assertEquals("", AppMatcher.norm(null));
    }

    @Test public void matchingStillWorksWithManyLabels() {
        List<AppMatcher.App> apps = new java.util.ArrayList<>();
        for (int i = 0; i < 3000; i++) apps.add(new AppMatcher.App("Contact Number " + i, "p" + i));
        apps.add(new AppMatcher.App("YouTube", "com.google.android.youtube"));
        apps.add(new AppMatcher.App("WhatsApp", "com.whatsapp"));
        long t = System.nanoTime();
        for (int k = 0; k < 5; k++) {
            AppMatcher.App a = AppMatcher.match("open whatsapp".substring(5), apps);
            assertNotNull(a);
            assertEquals("com.whatsapp", a.packageName);
        }
        assertSame(AppMatcher.match("YouTube", apps).packageName, "com.google.android.youtube");
        assertTrue("matching 3000 labels stays quick", (System.nanoTime() - t) / 1_000_000 < 5000);
    }

    // ---------- in-app mic: the voice loads while you speak ----------

    @Test public void inAppVoiceLoadsWhileListening() throws Exception {
        String s = src("SpeechBridge.java");
        int start = s.indexOf("void start(String lang)");
        int listen = s.indexOf("recognizer.startListening(i)", start);
        int warm = s.indexOf("warmVoice();", start);
        assertTrue("voice warmed after the mic is asked for", listen > start && warm > listen);
        // A voice loaded early that fails sends no stray "tts-end" while the owner is talking.
        assertTrue(s.contains("if (waiting) emit(\"tts-end\", null, null)"));
        // The failed-engine recovery still comes first in speak().
        assertTrue(s.indexOf("if (ttsFailed)") < s.indexOf("if (tts == null) {"));
    }

    @Test public void voiceLanguageSetOnlyWhenItChanges() {
        assertTrue(SpeechBridge.sameLanguage("en-IN", "en-IN"));
        assertTrue(SpeechBridge.sameLanguage("hi-in", "hi-IN"));
        assertFalse(SpeechBridge.sameLanguage(null, "en-IN"));
        assertFalse(SpeechBridge.sameLanguage("en-IN", "hi-IN"));
    }
}
