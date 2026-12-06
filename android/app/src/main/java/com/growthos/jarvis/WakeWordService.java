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
 * The only part of Jarvis that uses the microphone.
 *
 * While waiting, audio is checked on the phone by {@link WakeWordEngine} in 80 ms pieces and
 * thrown away: never saved, never sent. After "Hey Jarvis" the mic is released, Jarvis says
 * "Yes Boss?", and the phone's speech recognizer hears one command. Then waiting starts again.
 * A visible notification (with Pause and Stop) is shown the whole time.
 */
public final class WakeWordService extends Service {
    private static final String TAG = "JarvisWake";
    // Kept for MainActivity's old receiver; no longer sent.
    public static final String ACTION_COMMAND = "com.growthos.jarvis.WAKE_COMMAND";
    public static final String EXTRA_COMMAND = "command";
    public static final String ACTION_STOP = "com.growthos.jarvis.STOP_WAKE";
    public static final String ACTION_PAUSE = "com.growthos.jarvis.PAUSE_WAKE";
    public static final String ACTION_RESUME = "com.growthos.jarvis.RESUME_WAKE";
    /** Skip the wake word and take one command now (assist gesture). */
    public static final String ACTION_LISTEN_NOW = "com.growthos.jarvis.LISTEN_NOW";
    /** Run one automation now (from its "tap to run" notification when Hey Jarvis was off). */
    public static final String ACTION_RUN_AUTOMATION = "com.growthos.jarvis.RUN_AUTOMATION";

    static final String PREFS = "jarvis_settings";
    static final String KEY_ENABLED = "wake_enabled", KEY_PAUSED_UNTIL = "paused_until", KEY_THRESHOLD = "wake_threshold";
    static final String KEY_LAST_WAKE = "last_wake_at", KEY_LAST_SCORE = "last_wake_score", KEY_LAST_COMMAND = "last_command", KEY_COMMAND_LOG = "command_log";
    static final String KEY_PHRASE = "wake_phrase", KEY_TRAINED_AT = "voice_trained_at";
    static final String KEY_STARTED_AT = "listening_started_at", KEY_START_BATTERY = "listening_start_battery", KEY_CPU = "wake_cpu_ms", KEY_ERROR = "last_error";
    private static final String CHANNEL = "jarvis_wake_word";
    private static final int NOTIFICATION_ID = 812;
    private static final long PAUSE_MS = 30 * 60 * 1000L, COMMAND_TIMEOUT_MS = 12000L, RESPONSE_WATCHDOG_MS = 30000L;
    private static final float DEFAULT_THRESHOLD = 0.5f;

    /** Read by the setup screen. */
    static volatile boolean running;
    private static volatile WakeWordService instance;

    /** Speaks a short note (for example "Message sent") if Jarvis is running. */
    static void announce(String text) {
        WakeWordService w = instance;
        if (w == null) return;
        w.main.post(() -> { if (w.ttsReady && w.tts != null && w.mode != Mode.RESPONDING) w.tts.speak(text, TextToSpeech.QUEUE_ADD, new Bundle(), "jarvis-note"); });
    }
    static volatile String state = "Off";
    /** Live values for the setup screen (same process; nothing is stored). */
    static volatile float liveDb = -120f, liveScore, bestScore, liveMatch, bestMatch;
    static volatile long bestScoreAt;
    static volatile String engineInfo = "";

    private enum Mode { WAITING, RESPONDING, PAUSED }

    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile Mode mode = Mode.WAITING;
    /** Android said memory is low: let go of the fast-listening model (~100 MB) while waiting; it loads again on the next "Hey Jarvis". */
    private volatile boolean lowMemory;
    private volatile boolean stopping;
    private Thread audioThread;
    private WakeWordEngine engine;
    private TextToSpeech tts;
    private boolean ttsReady;
    private SpeechRecognizer recognizer;
    private Runnable afterSpeech;
    private boolean commandOnly;

    // ---------- real-time voice (fast listening + interrupt) ----------
    static final String KEY_BARGE = "barge_in";
    /** Fast listening model is ready (refreshed when waiting starts). */
    private volatile boolean fastOn;
    /** Saying "Hey Jarvis" while Jarvis talks or thinks stops it and takes a new command. */
    private volatile boolean bargeOn = true;
    /** The audio thread should start a fast listening session now. */
    private volatile boolean asrWanted;
    /** The phone's (Google) recognizer needs the microphone: the audio thread lets go of it. */
    private volatile boolean micForRecognizer;
    private java.util.function.Consumer<List<String>> fastHandler;
    private int fastAttempt, fastTurn;
    private boolean fastQuiet;
    /** Goes up by one for each new command, so late results of an interrupted one are dropped. */
    private int turn;

    // ---------- conversation mode and "Hey Jarvis" inside a sentence ----------
    /** After "Hey Jarvis", commands without the wake word for 10 minutes; "Stop Jarvis" ends it. */
    private final ActiveSession session = new ActiveSession(ActiveSession.DEFAULT_WINDOW_MS);
    /** The current command was heard in conversation mode (no wake word was said for it). */
    private boolean sessionListen;
    /** Wait before the next conversation-mode listen (longer after many misses in a row). */
    private long nextSessionDelay = 150;
    /** The audio thread feeds its last seconds of sound into the next fast-listening session ("open YouTube hey Jarvis"). */
    private volatile boolean primeWithPreroll;
    /** About 3 s of sound kept in memory (never saved or sent) for words said just before "Hey Jarvis". */
    private static final int PREROLL_CHUNKS = 38;
    /**
     * Inside a fast sentence the wake model often scores only 0.3-0.45. A score from here up is checked by the
     * on-phone speech engine, and wakes Jarvis only if it really heard "Jarvis" (two-stage wake, like Siri).
     */
    private static final float CANDIDATE_THRESHOLD = 0.25f;
    private static final long CANDIDATE_GAP_MS = 1500;
    /** Download fast listening on Wi-Fi by itself (it is what makes conversation mode and mid-sentence wakes work well). */
    static final String KEY_AUTO_FAST = "fast_ears_auto";
    private static final String KEY_AUTO_FAST_TRIED = "fast_ears_auto_tried";
    private static final long AUTO_FAST_RETRY_MS = 6 * 60 * 60 * 1000L;
    private android.media.ToneGenerator beeper;

    public static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, MODE_PRIVATE); }

    public static boolean isEnabled(Context c) { return prefs(c).getBoolean(KEY_ENABLED, false); }

    /** Turns always-on listening on or off and starts or stops the service. */
    public static void setEnabled(Context c, boolean on) {
        prefs(c).edit().putBoolean(KEY_ENABLED, on).putLong(KEY_PAUSED_UNTIL, 0).putInt(KeepAlive.KEY_FAILS, 0).apply();
        if (on) { start(c, null); KeepAlive.schedule(c, KeepAlive.CHECK_MS, null); }
        else { KeepAlive.cancel(c); c.stopService(new Intent(c, WakeWordService.class)); }
    }

    /** Starts the service if allowed. Returns false when Android refuses. */
    public static boolean start(Context c, String action) {
        if (c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return false;
        Intent i = new Intent(c, WakeWordService.class);
        if (action != null) i.setAction(action);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "start refused", e);
            prefs(c).edit().putString(KEY_ERROR, "Android did not allow starting: " + e.getClass().getSimpleName()).apply();
            return false;
        }
    }

    static final String KEY_GREET = "greet_unlock", KEY_SAVE_BATTERY = "save_battery", KEY_SCREEN_OFF = "listen_screen_off";
    static final int LOW_BATTERY = 20;
    private boolean powerHold;

    /** Why listening should sleep now to save battery, or null. The assist gesture still works while sleeping. */
    String powerReason() {
        SharedPreferences p = prefs(this);
        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
        if (!p.getBoolean(KEY_SCREEN_OFF, true) && pm != null && !pm.isInteractive()) return "screen is off";
        if (!p.getBoolean(KEY_SAVE_BATTERY, true)) return null;
        if (pm != null && pm.isPowerSaveMode()) return "Battery Saver is on";
        BatteryManager bm = (BatteryManager) getSystemService(BATTERY_SERVICE);
        if (bm != null && !bm.isCharging() && bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) <= LOW_BATTERY) return "battery is " + LOW_BATTERY + "% or less";
        return null;
    }

    private final android.content.BroadcastReceiver powerReceiver = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(i.getAction())) {
                int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                boolean plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
                if (level >= 0 && scale > 0) {
                    BatteryAlert.onBattery(c, Math.round(level * 100f / scale), plugged);
                    Automations.onBattery(c, Math.round(level * 100f / scale), plugged);
                }
            }
            if (Intent.ACTION_POWER_CONNECTED.equals(i.getAction())) Automations.onEvent(c, "charger_on");
            if (Intent.ACTION_POWER_DISCONNECTED.equals(i.getAction())) Automations.onEvent(c, "charger_off");
            main.post(WakeWordService.this::checkPower);
        }
    };

    private void checkPower() {
        if (stopping) return;
        String why = powerReason();
        if (why != null && mode == Mode.WAITING) {
            powerHold = true;
            mode = Mode.PAUSED; // the audio loop stops and releases the microphone
            state = "Sleeping: " + why;
            updateNotification("Sleeping to save battery (" + why + "). Long-press Home to talk.", false);
        } else if (why == null && powerHold && mode == Mode.PAUSED) {
            powerHold = false;
            startWaiting();
        }
    }
    private long lastGreetAt;

    /** "Hello Boss!" once per unlock, only when it won't disturb: not in a call, not silent/vibrate, no music playing. */
    private final android.content.BroadcastReceiver unlockReceiver = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_USER_PRESENT.equals(i.getAction())) { VoiceUnlock.unlocked(c); Automations.onUnlock(c); }
            if (!Intent.ACTION_USER_PRESENT.equals(i.getAction()) || !prefs(c).getBoolean(KEY_GREET, true)) return;
            long now = SystemClock.elapsedRealtime();
            if (now - lastGreetAt < 30_000L || mode == Mode.RESPONDING || !ttsReady || tts == null) return;
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am == null || am.getMode() != AudioManager.MODE_NORMAL || am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL || am.isMusicActive()) return;
            lastGreetAt = now;
            String hello = "Hello " + prefs(c).getString(KEY_NAME, "Boss") + "!";
            if (MyVoice.on(c)) MyVoice.speak(c, hello, prefs(c).getFloat(KEY_RATE, 1.0f), ok -> { if (!ok && tts != null) tts.speak(hello, TextToSpeech.QUEUE_ADD, new Bundle(), "jarvis-greet"); });
            else tts.speak(hello, TextToSpeech.QUEUE_ADD, new Bundle(), "jarvis-greet");
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        MyVoice.warmUp(this);
        FastEars.warmUp(this);
        try { registerReceiver(unlockReceiver, new android.content.IntentFilter(Intent.ACTION_USER_PRESENT)); } catch (Exception ignored) { }
        try {
            android.content.IntentFilter f = new android.content.IntentFilter();
            for (String a : new String[]{android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED, Intent.ACTION_BATTERY_CHANGED, Intent.ACTION_POWER_CONNECTED,
                    Intent.ACTION_POWER_DISCONNECTED, Intent.ACTION_SCREEN_ON, Intent.ACTION_SCREEN_OFF}) f.addAction(a);
            registerReceiver(powerReceiver, f);
        } catch (Exception ignored) { }
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null) { headsetSince = SystemClock.elapsedRealtime(); am.registerAudioDeviceCallback(headsetCallback, main); }
        } catch (Exception ignored) { }
        createChannel();
        if (!goForeground(notification("Starting…", false))) {
            // Usually Android refusing the microphone in the background: ask for one tap instead of failing silently.
            if (isEnabled(this)) { KeepAlive.showResume(this, "Android did not let it start in the background"); KeepAlive.failed(this, null); }
            stopSelf();
            return;
        }
        running = true;
        KeepAlive.started(this);
        stopping = false;
        prefs(this).edit().putLong(KEY_STARTED_AT, System.currentTimeMillis()).putInt(KEY_START_BATTERY, batteryPercent()).remove(KEY_ERROR).apply();
        tts = new TextToSpeech(this, status -> {
            ttsReady = status == TextToSpeech.SUCCESS;
            if (!ttsReady) return;
            int r = tts.setLanguage(new Locale("en", "IN"));
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) tts.setLanguage(Locale.US);
            applySavedVoice();
            tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { }
                @Override public void onDone(String id) { main.post(() -> spokenPartDone(id)); }
                @Override public void onError(String id) { main.post(() -> spokenPartDone(id)); }
                @Override public void onStop(String id, boolean interrupted) { }
            });
        });
    }

    private boolean goForeground(Notification n) {
        try {
            if (Build.VERSION.SDK_INT >= 30) startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            else startForeground(NOTIFICATION_ID, n);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "startForeground refused", e);
            prefs(this).edit().putString(KEY_ERROR, "Android did not allow the microphone service: " + e.getClass().getSimpleName()).apply();
            return false;
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (!running) return START_NOT_STICKY;
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) { prefs(this).edit().putBoolean(KEY_ENABLED, false).apply(); KeepAlive.cancel(this); stopSelf(); return START_NOT_STICKY; }
        if (ACTION_PAUSE.equals(action)) { pause(); return START_STICKY; }
        if (ACTION_RESUME.equals(action)) { main.removeCallbacks(resumeAfterPause); prefs(this).edit().putLong(KEY_PAUSED_UNTIL, 0).apply(); mode = Mode.WAITING; }
        if (ACTION_RUN_AUTOMATION.equals(action)) {
            commandOnly = !isEnabled(this);
            org.json.JSONObject a = intent.getStringExtra("id") == null ? null : Automations.find(this, intent.getStringExtra("id"));
            if (a != null) runAutomationNow(a, 0); else if (commandOnly) stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_LISTEN_NOW.equals(action)) {
            commandOnly = !isEnabled(this);
            if (mode != Mode.RESPONDING) onWake(-1f);
            return START_NOT_STICKY;
        }
        if (!isEnabled(this)) { stopSelf(); return START_NOT_STICKY; }
        long pausedUntil = prefs(this).getLong(KEY_PAUSED_UNTIL, 0);
        if (pausedUntil > System.currentTimeMillis()) { pause(); return START_STICKY; }
        if (mode != Mode.RESPONDING) startWaiting();
        return START_STICKY;
    }

    // ---------- waiting for "Hey Jarvis" ----------

    private void startWaiting() {
        pending.clear();
        asrWanted = false;
        primeWithPreroll = false;
        fastHandler = null;
        micForRecognizer = false;
        refreshVoiceSettings();
        maybeDownloadFastEars();
        VoiceBus.state("Waiting");
        if (stopping) return;
        if (!isEnabled(this)) { stopSelf(); return; }
        // Paused from the notification: a command by the assist gesture (or the battery saver ending) must not
        // switch the microphone back on before the pause ends.
        long pausedFor = prefs(this).getLong(KEY_PAUSED_UNTIL, 0) - System.currentTimeMillis();
        if (pausedFor > 0) {
            mode = Mode.PAUSED;
            powerHold = false;
            state = "Paused until " + DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(System.currentTimeMillis() + pausedFor));
            updateNotification(state + ". The microphone is off.", true);
            main.removeCallbacks(resumeAfterPause);
            main.postDelayed(resumeAfterPause, pausedFor);
            return;
        }
        mode = Mode.WAITING;
        String why = powerReason();
        if (why != null) { mode = Mode.WAITING; checkPower(); return; }
        powerHold = false;
        state = "Listening for \"" + prefs(this).getString(KEY_PHRASE, "Hey Jarvis") + "\"";
        updateNotification("Say \"" + prefs(this).getString(KEY_PHRASE, "Hey Jarvis") + "\". Audio stays on this phone.", false);
        if (audioThread != null && audioThread.isAlive()) return;
        audioThread = new Thread(this::audioLoop, "jarvis-wake");
        audioThread.setPriority(Thread.NORM_PRIORITY - 1);
        audioThread.start();
    }

    private void audioLoop() {
        try {
            if (engine == null) engine = new WakeWordEngine(asset("wakeword/melspectrogram.onnx"), asset("wakeword/embedding_model.onnx"), asset("wakeword/hey_jarvis_v0.1.onnx"));
            else engine.reset();
            engineInfo = engine.backend;
        } catch (Throwable t) {
            fail("Wake word engine could not start: " + t.getClass().getSimpleName());
            return;
        }
        int min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord rec;
        try {
            rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, WakeWordEngine.CHUNK * 2 * 40)); // 3.2 s: room to catch up after quiet stretches
        } catch (SecurityException e) { fail("Microphone permission is missing"); return; }
        if (rec.getState() != AudioRecord.STATE_INITIALIZED) { rec.release(); retryLater("Microphone is busy. Trying again."); return; }
        // Removes Jarvis's own voice from the mic where the phone supports it, so "Hey Jarvis" is heard while it talks.
        // The filters are only switched on during a conversation: on the Moto G31 they bend the sound enough that the
        // "Hey Jarvis" model stops firing, so while waiting for the wake word the mic stays unfiltered.
        android.media.audiofx.AcousticEchoCanceler aec = null;
        android.media.audiofx.NoiseSuppressor ns = null;
        try { if (android.media.audiofx.AcousticEchoCanceler.isAvailable()) { aec = android.media.audiofx.AcousticEchoCanceler.create(rec.getAudioSessionId()); if (aec != null) aec.setEnabled(false); } } catch (Throwable ignored) { }
        try { if (android.media.audiofx.NoiseSuppressor.isAvailable()) { ns = android.media.audiofx.NoiseSuppressor.create(rec.getAudioSessionId()); if (ns != null) ns.setEnabled(false); } } catch (Throwable ignored) { }
        boolean filtersOn = false;
        FastEars.Session asr = null;
        String lastPartial = "";
        long lastTriggerAt = 0, callChecks = 0, lastCandidateAt = 0;
        short[][] preroll = new short[PREROLL_CHUNKS][WakeWordEngine.CHUNK];
        int prerollNext = 0, prerollCount = 0;
        float threshold = prefs(this).getFloat(KEY_THRESHOLD, DEFAULT_THRESHOLD);
        // Personal check from "Train my voice" (if done). Sensitivity loosens or tightens it.
        TemplateMatcher personal = TemplateMatcher.load(TemplateMatcher.file(this));
        float personalLimit = personal == null ? 0f : personal.threshold * (threshold <= 0.36f ? 1.25f : threshold >= 0.64f ? 0.85f : 1f);
        int span = personal == null ? 0 : personal.span();
        // The built-in model only knows "Hey Jarvis"; for another trained phrase only the personal check is used.
        boolean useBase = AppMatcher.norm(prefs(this).getString(KEY_PHRASE, "Hey Jarvis")).replace(" ", "").equals("heyjarvis");
        short[] chunk = new short[WakeWordEngine.CHUNK];
        long cpuNanos = 0, chunks = 0;
        minuteModelNanos = minuteMatchNanos = 0; minuteSkipped = 0; java.util.Arrays.fill(minuteDb, 0); engine.takeTimes();
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        try {
            rec.startRecording();
            while (micWanted() || asr != null) {
                int n = rec.read(chunk, 0, chunk.length, AudioRecord.READ_BLOCKING);
                if (n < 0) { retryLater("Microphone stopped (" + n + "). Trying again."); return; }
                if (n != chunk.length) continue;
                if (asr == null) { // remember the last ~3 s for words said just before "Hey Jarvis"
                    System.arraycopy(chunk, 0, preroll[prerollNext], 0, chunk.length);
                    prerollNext = (prerollNext + 1) % PREROLL_CHUNKS;
                    if (prerollCount < PREROLL_CHUNKS) prerollCount++;
                }
                // Free the big model on this thread, the only one that uses it, and only while no command is being heard.
                if (lowMemory && asr == null && !asrWanted && mode == Mode.WAITING && FastEars.loaded()) { FastEars.release(); Log.i(TAG, "low memory: fast listening model released"); }
                boolean wantFilters = mode == Mode.RESPONDING;
                if (wantFilters != filtersOn) {
                    filtersOn = wantFilters;
                    if (aec != null) try { aec.setEnabled(wantFilters); } catch (Throwable ignored) { }
                    if (ns != null) try { ns.setEnabled(wantFilters); } catch (Throwable ignored) { }
                }
                // ----- fast listening: words appear while you speak; ends after a short pause -----
                if (asr == null && asrWanted && !stopping && mode == Mode.RESPONDING) {
                    com.k2fsa.sherpa.onnx.OnlineRecognizer r = FastEars.recognizer(this);
                    if (r == null) { asrWanted = false; main.post(this::fastFailed); continue; }
                    asr = new FastEars.Session(r);
                    lastPartial = "";
                    if (primeWithPreroll) {
                        // The newest chunk is already part of the pre-roll, so it is not fed twice.
                        prime(asr, preroll, prerollNext, prerollCount);
                        primeWithPreroll = false;
                        prerollCount = 0;
                        continue;
                    }
                }
                if (asr != null) {
                    boolean end = asr.feed(chunk);
                    String words = asr.text();
                    if (!words.equals(lastPartial)) { lastPartial = words; final String w = words; main.post(() -> fastPartial(w)); }
                    boolean cancelled = !asrWanted || stopping || mode != Mode.RESPONDING;
                    if (end || cancelled || asr.millis() > 18000) {
                        asr.close();
                        asr = null;
                        asrWanted = false;
                        prerollCount = 0; // that sound was used; never prime a later command with it
                        engine.reset(); // forget the old "Hey Jarvis" so it doesn't fire again
                        lastTriggerAt = SystemClock.elapsedRealtime();
                        if (!cancelled) { final String w = words; main.post(() -> fastResult(w)); }
                    }
                    continue;
                }
                if (mode == Mode.RESPONDING && ++callChecks % 12 == 0 && inCall(am)) break; // a call needs the mic
                long t0 = SystemClock.elapsedRealtimeNanos();
                float score = engine.process(chunk);
                liveDb = engine.lastRms <= 1f ? -90f : (float) (20 * Math.log10(engine.lastRms / 32768.0));
                liveScore = score;
                long t1 = SystemClock.elapsedRealtimeNanos();
                float match = 0f;
                if (personal != null && !engine.lastSkipped) {
                    float d = personal.distance(engine.lastFrames(span));
                    match = d <= 0 ? 2f : Math.min(2f, personalLimit / d);
                }
                liveMatch = match;
                long t2 = SystemClock.elapsedRealtimeNanos();
                cpuNanos += t2 - t0;
                minuteModelNanos += t1 - t0;
                minuteMatchNanos += t2 - t1;
                if (engine.lastSkipped) minuteSkipped++;
                minuteDb[Math.max(0, Math.min(minuteDb.length - 1, (int) ((liveDb + 90f) / 3f)))]++;
                if (++chunks % 750 == 0) { // about once a minute
                    prefs(this).edit().putFloat(KEY_CPU, cpuNanos / 1e6f / chunks).apply();
                    engineInfo = engine.backend + String.format(Locale.US, " · %.0f%% silence skipped", engine.skippedShare() * 100);
                    // One line a minute so battery use can be checked with "adb logcat -s JarvisWake" (no audio, just numbers).
                    long[] mt = engine.takeTimes();
                    Log.i(TAG, String.format(Locale.US, "last minute: models %.1f ms (mel %.1f, embedding %.1f, wake %.1f) + voice check %.1f ms per 80 ms chunk, %d%% quiet chunks skipped, %d late embeddings, loudness p20 %d / p50 %d / p90 %d dBFS, background %.0f dBFS",
                            minuteModelNanos / 1e6 / 750, mt[0] / 1e6 / 750, mt[1] / 1e6 / 750, mt[2] / 1e6 / 750, minuteMatchNanos / 1e6 / 750, minuteSkipped * 100 / 750, mt[3],
                            dbPercentile(20), dbPercentile(50), dbPercentile(90), engine.backgroundDb()));
                    minuteModelNanos = minuteMatchNanos = 0; minuteSkipped = 0; java.util.Arrays.fill(minuteDb, 0);
                }
                long now = SystemClock.elapsedRealtime();
                if (now - bestScoreAt > 10000) { bestScore = 0; bestMatch = 0; bestScoreAt = now; }
                bestScore = Math.max(bestScore, score);
                bestMatch = Math.max(bestMatch, match);
                // While Jarvis talks (and just after) its own voice can reach the wake model: on a moto g31 it woke itself at
                // scores 0.39-0.41 after every reply and looped. Then only a clear "Hey Jarvis" or the trained voice counts.
                boolean echo = now < ownSoundUntil;
                boolean woke = (useBase && score >= (echo ? Math.max(threshold, ECHO_THRESHOLD) : threshold)) || match >= 1f;
                FastEars.Session confirmed = null;
                if (!woke && useBase && !echo && fastOn && mode == Mode.WAITING && score >= CANDIDATE_THRESHOLD && FastEars.loaded()
                        && now - lastCandidateAt > CANDIDATE_GAP_MS && now - lastTriggerAt > 2000) {
                    // Two-stage wake: a soft score is checked by the speech engine on the last ~3 s of sound.
                    lastCandidateAt = now;
                    confirmed = confirmWake(preroll, prerollNext, prerollCount, score);
                    woke = confirmed != null;
                }
                if (!woke || now - lastTriggerAt < 2000) { if (confirmed != null) confirmed.close(); continue; }
                lastTriggerAt = now;
                Log.i(TAG, String.format(Locale.US, "wake: model score %.2f, voice match %.2f, loudness %.0f dBFS", score, match, liveDb));
                score = Math.max(score, Math.min(1f, match));
                if (!inCall(am)) {
                    final float s = score;
                    if (mode == Mode.WAITING) {
                        mode = Mode.RESPONDING;
                        if (confirmed != null) { asr = confirmed; lastPartial = ""; prerollCount = 0; asrWanted = true; } // already holds the sentence
                        else if (fastOn) { asrWanted = true; primeWithPreroll = true; } // hear the command at once, with the words just before
                        main.post(() -> onWake(s));
                    } else if (mode == Mode.RESPONDING && bargeOn) {
                        asrWanted = false;
                        primeWithPreroll = fastOn; // "stop Jarvis" / "Hey Jarvis, stop" said over Jarvis's voice
                        main.post(() -> bargeIn(s));
                    }
                }
                if (confirmed != null && asr != confirmed) confirmed.close();
            }
        } catch (Throwable t) {
            Log.w(TAG, "audio loop", t);
            retryLater("Listening error. Trying again.");
        } finally {
            if (asr != null) { asr.close(); asrWanted = false; main.post(this::fastFailed); }
            try { rec.stop(); } catch (Exception ignored) { }
            if (aec != null) try { aec.release(); } catch (Throwable ignored) { }
            if (ns != null) try { ns.release(); } catch (Throwable ignored) { }
            rec.release();
        }
    }

    /** Feeds the remembered sound (oldest first) into a fast-listening session. Audio thread only. */
    private static void prime(FastEars.Session asr, short[][] preroll, int next, int count) {
        int first = (next - count + PREROLL_CHUNKS) % PREROLL_CHUNKS;
        for (int k = 0; k < count; k++) asr.prime(preroll[(first + k) % PREROLL_CHUNKS]);
    }

    /**
     * Second stage of the wake: runs the speech engine over the last ~3 s and keeps the session only if it heard
     * something like "Jarvis". Takes about 0.2-0.5 s on a mid-range phone; the mic buffer holds 3.2 s, so no sound
     * is lost meanwhile. Audio thread only.
     */
    private FastEars.Session confirmWake(short[][] preroll, int next, int count, float score) {
        com.k2fsa.sherpa.onnx.OnlineRecognizer r = FastEars.recognizer(this);
        if (r == null || count == 0) return null;
        FastEars.Session v = new FastEars.Session(r);
        prime(v, preroll, next, count);
        String heard = v.everything();
        boolean yes = WakePhrase.soundsLike(heard);
        Log.i(TAG, String.format(Locale.US, "soft wake %.2f checked by speech engine: %s", score, yes ? "confirmed" : "not Jarvis"));
        if (yes) return v;
        v.close();
        return null;
    }

    /** Should the audio thread keep the microphone? */
    private boolean micWanted() {
        if (stopping) return false;
        if (mode == Mode.WAITING) return true;
        if (mode != Mode.RESPONDING || micForRecognizer) return false;
        // With fast listening the mic stays open for the whole conversation: no hand-over delay between turns.
        return asrWanted || bargeOn || fastOn;
    }

    /** Starts the audio thread if it should run and isn't running (for listening or for interrupts). */
    private void ensureMic() {
        if (stopping || !micWanted()) return;
        if (audioThread != null && audioThread.isAlive()) return;
        audioThread = new Thread(this::audioLoop, "jarvis-wake");
        audioThread.setPriority(Thread.NORM_PRIORITY);
        audioThread.start();
    }

    /** Runs r once the audio thread has let go of the microphone (at most about 1 s). */
    private void whenMicFree(Runnable r, int tries) {
        Thread t = audioThread;
        if (t == null || !t.isAlive() || tries > 40) { r.run(); return; }
        main.postDelayed(() -> whenMicFree(r, tries + 1), 25);
    }

    /**
     * Fast listening (the on-phone speech engine, 44 MB, checked by SHA-256) is what lets Jarvis hear the words just
     * before "Hey Jarvis" and listen in conversation mode without beeps. Download it once on Wi-Fi, unless the owner
     * removed it or switched it off on the setup screen. Tried at most every 6 hours.
     */
    private void maybeDownloadFastEars() {
        SharedPreferences p = prefs(this);
        if (FastEars.installed(this) || FastEars.downloading() || !p.getBoolean(KEY_AUTO_FAST, true) || !p.getBoolean(FastEars.KEY_ON, true)) return;
        long now = System.currentTimeMillis();
        if (now - p.getLong(KEY_AUTO_FAST_TRIED, 0) < AUTO_FAST_RETRY_MS) return;
        android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        android.net.NetworkCapabilities nc = cm == null ? null : cm.getNetworkCapabilities(cm.getActiveNetwork());
        if (nc == null || !nc.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                || !nc.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return;
        p.edit().putLong(KEY_AUTO_FAST_TRIED, now).apply();
        Log.i(TAG, "downloading fast listening on Wi-Fi");
        FastEars.download(this, err -> main.post(() -> {
            if (err != null) { Log.w(TAG, "fast listening download failed: " + err); return; }
            Log.i(TAG, "fast listening ready");
            if (!stopping) refreshVoiceSettings();
        }));
    }

    private void refreshVoiceSettings() {
        fastOn = FastEars.on(this);
        if (fastOn && !FastEars.loaded() && !lowMemory) FastEars.warmUp(this);
        bargeOn = prefs(this).getBoolean(KEY_BARGE, true);
    }

    private long minuteModelNanos, minuteMatchNanos;
    private int minuteSkipped;
    /** Loudness of the last minute's chunks in 3 dB steps from -90 dBFS. */
    private final int[] minuteDb = new int[31];
    private int dbPercentile(int pct) {
        int total = 0; for (int c : minuteDb) total += c;
        int need = Math.max(1, total * pct / 100), seen = 0;
        for (int i = 0; i < minuteDb.length; i++) { seen += minuteDb[i]; if (seen >= need) return -90 + i * 3; }
        return 0;
    }

    private int retries;
    private void retryLater(String why) {
        main.post(() -> {
            if (stopping) return;
            if (mode == Mode.RESPONDING) {
                // Mid-conversation: don't restart waiting now; the phone recognizer can still listen.
                if (asrWanted) { asrWanted = false; fastFailed(); }
                return;
            }
            if (++retries > 5) { fail(why + " Gave up after 5 tries."); return; }
            updateNotification(why, false);
            main.postDelayed(this::startWaiting, 5000L * retries);
        });
    }

    private void fail(String why) {
        prefs(this).edit().putString(KEY_ERROR, why).apply();
        KeepAlive.failed(this, "Listening stopped after a problem"); // the watchdog tries again in a few minutes
        main.post(() -> { state = "Stopped: " + why; stopSelf(); });
    }

    private static boolean inCall(AudioManager am) {
        if (am == null) return false;
        int m = am.getMode();
        return m == AudioManager.MODE_IN_CALL || m == AudioManager.MODE_IN_COMMUNICATION || m == AudioManager.MODE_RINGTONE;
    }

    private void pause() {
        session.end();
        long until = System.currentTimeMillis() + PAUSE_MS;
        prefs(this).edit().putLong(KEY_PAUSED_UNTIL, until).apply();
        mode = Mode.PAUSED;
        state = "Paused until " + DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(until));
        updateNotification(state + ". The microphone is off.", true);
        main.removeCallbacks(resumeAfterPause);
        main.postDelayed(resumeAfterPause, PAUSE_MS);
    }

    private final Runnable resumeAfterPause = () -> { prefs(this).edit().putLong(KEY_PAUSED_UNTIL, 0).apply(); startWaiting(); };

    // ---------- after "Hey Jarvis" ----------

    private final Runnable watchdog = () -> { Log.w(TAG, "response watchdog"); remember("", "stopped waiting after 30 s"); endInteraction(); };

    /** score < 0 means started by the assist gesture, not the wake word. */
    private void onWake(float score) {
        mode = Mode.RESPONDING;
        state = "Listening to your command";
        retries = 0;
        followUps = 0;
        sessionListen = false;
        session.start(SystemClock.elapsedRealtime()); // conversation mode: 10 minutes without the wake word
        pending.clear();
        if (score >= 0) prefs(this).edit().putLong(KEY_LAST_WAKE, System.currentTimeMillis()).putFloat(KEY_LAST_SCORE, score).apply();
        updateNotification("Listening to your command…", false);
        turn++;
        main.removeCallbacks(watchdog);
        main.postDelayed(watchdog, RESPONSE_WATCHDOG_MS);
        refreshVoiceSettings();
        if (fastOn) { listenFast(this::handleCommand, 0, false); return; } // a short beep instead of "Yes Boss?"
        // A short beep, then listen at once. Saying "Yes Boss?" first kept the mic closed for ~3.6 s on a moto g31
        // (cold text-to-speech), so "Hey Jarvis, what time is it" said in one breath was lost.
        beep();
        listenForCommand();
    }

    /** "Hey Jarvis" while Jarvis is talking or thinking: stop at once and take the new command. */
    private void bargeIn(float score) {
        if (mode != Mode.RESPONDING || stopping) return;
        remember("", "interrupted by \"Hey Jarvis\"");
        stopTalking();
        onWake(score);
    }

    /** Stops speech, listening and queued steps of the current command. Nothing pending is sent. */
    private void stopTalking() {
        afterSpeech = null;
        fastHandler = null;
        asrWanted = false;
        pending.clear();
        releaseRecognizer();
        MyVoice.stop();
        if (tts != null) try { tts.stop(); } catch (Exception ignored) { }
        speakingId = null;
        ownSoundUntil = SystemClock.elapsedRealtime() + ECHO_TAIL_MS;
    }

    /** The Turn given to VoiceBus handlers. Everything runs on the main thread and only while this command is current. */
    private final class BusTurn implements VoiceBus.Turn {
        private final int id;
        private boolean finished;

        BusTurn(int id) { this.id = id; }

        @Override public boolean active() { return !finished && id == turn && mode == Mode.RESPONDING && !stopping; }

        private void keepAlive() { main.removeCallbacks(watchdog); main.postDelayed(watchdog, RESPONSE_WATCHDOG_MS); }

        @Override public void say(String text) {
            main.post(() -> { if (!active()) return; finished = true; keepAlive(); WakeWordService.this.say(text, WakeWordService.this::endInteraction); });
        }

        @Override public void ask(String text, java.util.function.Consumer<String> answer) {
            main.post(() -> {
                if (!active()) return;
                keepAlive();
                WakeWordService.this.say(text, () -> listen(r -> {
                    if (!active()) return;
                    keepAlive();
                    answer.accept(r.isEmpty() || r.get(0) == null ? "" : r.get(0).toLowerCase(Locale.ROOT));
                }));
            });
        }

        @Override public void done() { main.post(() -> { if (!active()) return; finished = true; endInteraction(); }); }

        @Override public void sayThen(String text, Runnable next) {
            main.post(() -> { if (!active()) return; keepAlive(); WakeWordService.this.say(text, () -> { if (active()) { keepAlive(); next.run(); } }); });
        }

        @Override public void working() {
            main.post(() -> {
                if (!active()) return;
                main.removeCallbacks(watchdog);
                main.postDelayed(watchdog, RESPONSE_WATCHDOG_MS + 30000); // a Gemini step can take up to ~45 s on slow internet
                ensureMic(); // "Hey Jarvis" stops the job
            });
        }
    }

    /** Used by VoiceBus.interrupt(). */
    static void interruptNow() {
        WakeWordService w = instance;
        if (w == null) return;
        w.main.post(() -> { if (w.mode == Mode.RESPONDING) { w.remember("", "interrupted"); w.stopTalking(); w.turn++; w.endInteraction(); } });
    }

    // ---------- fast listening (on-phone, real-time) ----------

    private void listenFast(java.util.function.Consumer<List<String>> handler, int attempt, boolean quiet) {
        main.removeCallbacks(watchdog);
        main.postDelayed(watchdog, RESPONSE_WATCHDOG_MS);
        fastHandler = handler; fastAttempt = attempt; fastQuiet = quiet; fastTurn = turn;
        state = "Listening to your command";
        updateNotification("Listening…", false);
        VoiceBus.state("Listening");
        if (!quiet) beep(); // conversation mode listens again and again: a beep every few seconds would annoy
        asrWanted = true;
        micForRecognizer = false;
        ensureMic();
    }

    private void fastPartial(String words) {
        if (fastHandler == null || words.isEmpty()) return;
        updateNotification("Heard: " + words, false);
        VoiceBus.partial(words);
    }

    private void fastResult(String words) {
        java.util.function.Consumer<List<String>> h = fastHandler;
        fastHandler = null;
        if (h == null || mode != Mode.RESPONDING || stopping || fastTurn != turn) return;
        final int attempt = fastAttempt;
        final boolean quiet = fastQuiet;
        if (words.isEmpty()) {
            if (quiet) { quietMiss(); return; }
            remember("", "fast listening heard nothing" + (attempt < 1 ? ", listening again" : ""));
            if (attempt < 1) say("Sorry Boss, please say that again.", () -> listenFast(h, attempt + 1, false));
            else say("Sorry Boss, I didn't catch that.", this::endInteraction);
            return;
        }
        VoiceBus.heard(words);
        VoiceBus.state("Thinking");
        List<String> r = new ArrayList<>();
        r.add(words);
        h.accept(r);
    }

    /** Fast listening could not run: use the phone's recognizer for this and later commands. */
    private void fastFailed() {
        java.util.function.Consumer<List<String>> h = fastHandler;
        fastHandler = null;
        fastOn = false;
        if (h == null || mode != Mode.RESPONDING || stopping || fastTurn != turn) return;
        remember("", "fast listening unavailable, using the phone recognizer");
        listenGoogle(h, fastAttempt, fastQuiet);
    }

    private void beep() {
        ownSound(600);
        try {
            if (beeper == null) beeper = new android.media.ToneGenerator(AudioManager.STREAM_MUSIC, 45);
            beeper.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 90);
        } catch (Throwable ignored) { }
    }

    private void listenForCommand() { listen(this::handleCommand); }

    /** Listens once and passes the recognizer's guesses to the handler. */
    private void listen(java.util.function.Consumer<List<String>> handler) { listen(handler, 0, false); }

    private void listen(java.util.function.Consumer<List<String>> handler, int attempt) { listen(handler, attempt, false); }

    /**
     * Google's recognizer sometimes ends a new session at once with "no match" when it starts right
     * after Jarvis spoke, or misses a short answer like "yes". Such misses are retried twice.
     */
    /** quiet = a miss ends the conversation silently (used for follow-ups). */
    private void listen(java.util.function.Consumer<List<String>> handler, int attempt, boolean quiet) {
        if (fastOn) { listenFast(handler, attempt, quiet); return; }
        listenGoogle(handler, attempt, quiet);
    }

    /** The phone's recognizer (Google app). It needs the microphone, so the audio thread lets go first. */
    private void listenGoogle(java.util.function.Consumer<List<String>> handler, int attempt, boolean quiet) {
        main.removeCallbacks(watchdog);
        main.postDelayed(watchdog, RESPONSE_WATCHDOG_MS);
        micForRecognizer = true;
        final int myTurn = turn;
        whenMicFree(() -> { if (myTurn == turn && mode == Mode.RESPONDING && !stopping) startRecognizer(handler, attempt, quiet); }, 0);
    }

    private void startRecognizer(java.util.function.Consumer<List<String>> handler, int attempt, boolean quiet) { startRecognizer(handler, attempt, quiet, 0); }

    /**
     * pick = which of the phone's recognizers to use (JarvisRecognitionService.delegates; past the end = Android's default).
     * If the chosen one doesn't start listening within READY_TIMEOUT_MS (seen on a moto g31: the Google app's recognizer
     * never connected, so the command after "Hey Jarvis" was lost), Jarvis tries the next one.
     */
    private void startRecognizer(java.util.function.Consumer<List<String>> handler, int attempt, boolean quiet, int pick) {
        VoiceBus.state("Listening");
        micForRecognizer = true; // keep the audio thread off the mic, also when trying the next recognizer
        final List<ComponentName> choices = JarvisRecognitionService.delegates(this);
        final ComponentName delegate = pick < choices.size() ? choices.get(pick) : null;
        try {
            recognizer = delegate != null ? SpeechRecognizer.createSpeechRecognizer(this, delegate) : SpeechRecognizer.createSpeechRecognizer(this);
        } catch (Exception e) { say("Sorry Boss, speech recognition is not available.", this::endInteraction); return; }
        final SpeechRecognizer mine = recognizer;
        final int myTurn = turn;
        final long startedAt = SystemClock.elapsedRealtime();
        final boolean[] began = {false};
        final boolean[] ready = {false};
        // The last partial words. On a moto g31 Google's final result sometimes came back empty (NO_SPEECH) although the
        // phone had transcribed the command; then the partial words are the best we have.
        final String[] partial = {null};
        final boolean more = delegate != null; // Android's default is the last thing to try
        final Runnable tryNext = () -> {
            remember("", "speech recognizer " + (delegate == null ? "default" : delegate.getPackageName()) + " did not start" + (more ? ", trying the next one" : ""));
            releaseRecognizer();
            if (more && mode == Mode.RESPONDING && myTurn == turn && !stopping) startRecognizer(handler, attempt, quiet, pick + 1);
            else say("Sorry Boss, I couldn't listen just now.", this::endInteraction);
        };
        notReady = () -> { if (recognizer == mine && !ready[0]) tryNext.run(); };
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onResults(Bundle b) {
                ArrayList<String> r = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                releaseRecognizer();
                if ((r == null || r.isEmpty() || r.get(0) == null || r.get(0).trim().isEmpty()) && partial[0] != null) {
                    remember("", "empty final result, using the partial words");
                    r = new ArrayList<>(); r.add(partial[0]);
                }
                if (r != null && !r.isEmpty() && r.get(0) != null) { VoiceBus.heard(r.get(0)); VoiceBus.state("Thinking"); }
                handler.accept(r == null ? new ArrayList<>() : r);
            }
            @Override public void onError(int e) {
                boolean miss = e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT;
                if (miss && partial[0] != null && recognizer == mine) { // "no speech" although words came in as partial results
                    String words = partial[0];
                    releaseRecognizer();
                    remember("", "speech miss " + e + " but partial words heard, using them");
                    ArrayList<String> r = new ArrayList<>(); r.add(words);
                    VoiceBus.heard(words); VoiceBus.state("Thinking");
                    handler.accept(r);
                    return;
                }
                // Failed before it ever listened (not connected, busy, client error): another recognizer may work.
                if (!ready[0] && !miss && e != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS && e != SpeechRecognizer.ERROR_NETWORK
                        && e != SpeechRecognizer.ERROR_NETWORK_TIMEOUT && e != SpeechRecognizer.ERROR_SERVER && recognizer == mine) {
                    remember("", "speech error " + e + " (" + speechError(e) + ") before listening");
                    tryNext.run();
                    return;
                }
                releaseRecognizer();
                if (miss && attempt < 2) {
                    long ms = SystemClock.elapsedRealtime() - startedAt;
                    remember("", "speech miss " + e + " after " + ms + " ms" + (began[0] ? " (heard voice)" : "") + ", listening again");
                    if (began[0]) say("Sorry Boss, please say that again.", () -> listen(handler, attempt + 1, quiet));
                    else { final int myTurn = turn; main.postDelayed(() -> { if (mode == Mode.RESPONDING && myTurn == turn && recognizer == null && !stopping) startRecognizer(handler, attempt + 1, quiet); }, 400); }
                    return;
                }
                String msg = e == SpeechRecognizer.ERROR_NETWORK || e == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || e == SpeechRecognizer.ERROR_SERVER
                        ? "Boss, internet is unavailable. I can still perform offline actions once speech works offline."
                        : e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ? "Sorry Boss, I didn't catch that." : "Sorry Boss, I couldn't listen just now.";
                if (quiet && miss) { quietMiss(); return; }
                remember("", "speech error " + e + " (" + speechError(e) + ")");
                say(msg, WakeWordService.this::endInteraction);
            }
            @Override public void onReadyForSpeech(Bundle b) { started(); }
            @Override public void onBeginningOfSpeech() { began[0] = true; started(); }
            private void started() {
                if (ready[0]) return;
                ready[0] = true;
                main.removeCallbacks(notReady);
                JarvisRecognitionService.worked(delegate);
            }
            @Override public void onRmsChanged(float v) { }
            @Override public void onBufferReceived(byte[] b) { }
            @Override public void onEndOfSpeech() { }
            @Override public void onPartialResults(Bundle b) {
                ArrayList<String> p = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (p != null && !p.isEmpty() && p.get(0) != null && !p.get(0).trim().isEmpty()) { partial[0] = p.get(0).trim(); updateNotification("Heard: " + p.get(0), false); VoiceBus.partial(p.get(0)); }
            }
            @Override public void onEvent(int t, Bundle b) { }
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN");
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
        // Prefer the phone's own (offline) engine. On a moto g31 Google's online result came back empty ("0 hypothesis")
        // for most commands while the offline engine had heard them ("1 hyp"), so the command was lost. It is also
        // faster, and keeps the spoken password on the phone. Without an offline language pack Google still goes online.
        i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        try { recognizer.startListening(i); }
        catch (Exception e) { tryNext.run(); return; }
        main.postDelayed(notReady, READY_TIMEOUT_MS);
        main.removeCallbacks(commandTimeout);
        main.postDelayed(commandTimeout, COMMAND_TIMEOUT_MS);
    }

    /** Checks that the recognizer started listening; set for each recognizer started. */
    private Runnable notReady = () -> { };
    private static final long READY_TIMEOUT_MS = 4000L;

    private final Runnable commandTimeout = () -> { if (recognizer != null) { remember("", "no answer from speech recognizer in 12 s"); releaseRecognizer(); endInteraction(); } };

    private static String speechError(int e) {
        switch (e) {
            case SpeechRecognizer.ERROR_NO_MATCH: return "no words recognized";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: return "no speech heard";
            case SpeechRecognizer.ERROR_NETWORK: case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: case SpeechRecognizer.ERROR_SERVER: return "network";
            case SpeechRecognizer.ERROR_AUDIO: return "microphone busy or audio error";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: return "recognizer busy";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: return "permission";
            case SpeechRecognizer.ERROR_CLIENT: return "client";
            default: return "other";
        }
    }

    private void releaseRecognizer() {
        main.removeCallbacks(commandTimeout);
        main.removeCallbacks(notReady);
        micForRecognizer = false;
        SpeechRecognizer r = recognizer; recognizer = null;
        if (r != null) { try { r.cancel(); } catch (Exception ignored) { } try { r.destroy(); } catch (Exception ignored) { } }
    }

    /** The recognizer gives up to 3 guesses of what was said; use the first one that makes sense. */
    private void handleCommand(List<String> heard) {
        // "open YouTube hey Jarvis", "so hey Jarvis turn on the torch": the wake phrase can be anywhere.
        List<String> guesses = new ArrayList<>();
        boolean onlyWake = false;
        for (int k = 0; k < heard.size(); k++) {
            String g = heard.get(k);
            // "Stop Jarvis" and "turn off Jarvis" need the name; "... stop jarvis" after other talk still means stop.
            if (VoiceCommand.isTurnOff(g)) { guesses.add(g); continue; }
            if (VoiceCommand.endsWithStop(g)) { guesses.add("stop jarvis"); continue; }
            String cmd = WakePhrase.command(g);
            if (cmd == null) { if (g != null) guesses.add(g); }
            else if (!cmd.isEmpty()) guesses.add(cmd);
            else if (k == 0) onlyWake = true;
        }
        if (onlyWake) {
            // Only "Hey Jarvis" was heard: listen for the command instead of saying "sorry".
            remember("", "heard only the wake phrase, listening for the command");
            session.start(SystemClock.elapsedRealtime());
            sessionListen = false;
            listen(this::handleCommand, 0, false);
            return;
        }
        String text = guesses.isEmpty() || guesses.get(0) == null ? "" : guesses.get(0);
        // A command restarts the 10 minutes; in conversation mode only once it is known not to be background talk.
        if (!text.isEmpty() && !sessionListen) session.touch(SystemClock.elapsedRealtime());
        if (!text.isEmpty() && !phoneLocked() && VoiceBus.dispatch(text.toLowerCase(Locale.ROOT), guesses, new BusTurn(turn))) {
            remember(text, "handled by a plug-in (screen agent)");
            session.touch(SystemClock.elapsedRealtime());
            ensureMic(); // "Hey Jarvis" can still interrupt
            return;
        }
        // A routine the owner made ("good night") wins over everything else: they chose that name.
        for (String g : guesses) {
            List<String> routine = g == null ? null : Routines.find(this, g);
            if (routine != null && !routine.isEmpty()) { session.touch(SystemClock.elapsedRealtime()); runRoutine(g, routine, guesses); return; }
        }
        VoiceCommand c = VoiceCommand.parse(text);
        List<AppMatcher.App> apps = null;
        if (c.type == VoiceCommand.Type.OPEN_APP || c.type == VoiceCommand.Type.SEARCH || c.type == VoiceCommand.Type.UNKNOWN) {
            apps = launcherApps();
            final String top = text;
            for (String g : guesses) {
                if (g == null || !g.equals(top) && !VoiceCommand.closeGuess(top, g)) continue; // a far-off guess ("skip") must not win
                VoiceCommand gc = VoiceCommand.parse(g);
                if (gc.type == VoiceCommand.Type.OPEN_APP && AppMatcher.match(gc.target, apps) != null) { c = gc; text = g; break; }
                if (c.type == VoiceCommand.Type.UNKNOWN && gc.type != VoiceCommand.Type.UNKNOWN) { c = gc; text = g; }
            }
        }
        // "message Amma I'm coming", "tell Ravi I'll be late": the contacts say where the name ends.
        if (c.type == VoiceCommand.Type.UNKNOWN && Contacts.allowed(this)) {
            List<String[]> splits = Everyday.messageSplits(text.toLowerCase(Locale.ROOT));
            String[] pick = null;
            if (!splits.isEmpty()) {
                List<AppMatcher.App> people = Contacts.withNumbers(this);
                // A contact's full name said exactly wins ("ravi kumar"); otherwise the shortest name that matches,
                // so no word of the message is lost ("ravi" + "i'm coming", not "ravi i'm" + "coming").
                outer:
                for (String[] sp : splits) for (AppMatcher.App p : people) if (AppMatcher.norm(p.label).equals(AppMatcher.norm(sp[0]))) { pick = sp; break outer; }
                for (int i = splits.size() - 1; pick == null && i >= 0; i--) if (AppMatcher.matchName(splits.get(i)[0], people) != null) pick = splits.get(i);
            }
            if (pick != null) c = VoiceCommand.message(pick[0], pick[1]);
        }
        // "turn on the torch and set a timer for 5 minutes", "open gmail and turn on dnd": several known commands,
        // done on the phone (no Gemini wait).
        if (c.type == VoiceCommand.Type.UNKNOWN || c.type == VoiceCommand.Type.OPEN_APP && AppMatcher.match(c.target, apps) == null || VoiceCommand.runsAsSteps(text)) {
            List<VoiceCommand> steps = VoiceCommand.steps(text);
            if (steps.size() >= 2) {
                remember(text, "understood as " + steps.size() + " steps on the phone");
                pending.clear();
                for (int i = 1; i < steps.size(); i++) pending.add(steps.get(i));
                pendingHeard = text; pendingGuesses = guesses;
                c = steps.get(0);
            }
        }
        // Conversation mode also hears the TV and other people: a short sentence that is no command is ignored.
        if (sessionListen && c.type == VoiceCommand.Type.UNKNOWN && !ActiveSession.worthAnswering(text, false)) {
            remember(text, "ignored in conversation mode (not a command)");
            pending.clear();
            endInteraction();
            return;
        }
        session.touch(SystemClock.elapsedRealtime());
        execute(text, c, guesses, apps, false);
    }

    /** A quiet listen heard nothing: end silently (conversation mode then listens again, slower after many misses). */
    private void quietMiss() {
        followUps = 0;
        if (sessionListen) nextSessionDelay = session.missed();
        endInteraction();
    }

    /**
     * Conversation mode: instead of going back to waiting for "Hey Jarvis", listen for the next command.
     * Returns false when the 10 minutes are over, Jarvis was stopped, or a call needs the microphone.
     */
    private boolean continueConversation() {
        long now = SystemClock.elapsedRealtime();
        if (stopping || mode != Mode.RESPONDING || !session.active(now)) return false;
        if (inCall((AudioManager) getSystemService(AUDIO_SERVICE))) { session.end(); return false; }
        long pausedFor = prefs(this).getLong(KEY_PAUSED_UNTIL, 0) - System.currentTimeMillis();
        if (pausedFor > 0) { session.end(); return false; }
        sessionListen = true;
        primeWithPreroll = false;
        followUps = 0;
        pending.clear();
        turn++;
        final int myTurn = turn;
        state = "Active: say \"Stop Jarvis\" to end";
        updateNotification("Active for " + session.minutesLeft(now) + " more min. Just talk, or say \"Stop Jarvis\".", false);
        VoiceBus.state("Listening");
        long delay = nextSessionDelay;
        nextSessionDelay = 150;
        main.removeCallbacks(watchdog);
        main.postDelayed(watchdog, RESPONSE_WATCHDOG_MS + delay);
        main.postDelayed(() -> {
            if (myTurn != turn || mode != Mode.RESPONDING || stopping) return;
            if (!session.active(SystemClock.elapsedRealtime())) { endInteraction(); return; }
            listen(r -> {
                if (r.isEmpty() || r.get(0) == null || r.get(0).trim().isEmpty()) { quietMiss(); return; }
                handleCommand(r);
            }, 0, true);
        }, delay);
        return true;
    }

    /** The last thing Jarvis did, for "do it again", "undo that", "turn it off" (15 minutes). */
    private VoiceCommand lastAction;
    private String lastActionHeard = "";
    private long lastActionAt;
    private static final long LAST_ACTION_MS = 15 * 60 * 1000L;

    /** Who "reply" and "tell him" mean: the person Jarvis just read messages from or messaged (10 minutes). */
    private String lastPerson = null;
    private long lastPersonAt = 0;
    private static final long LAST_PERSON_MS = 10 * 60 * 1000L;
    private void notePerson(String name) { lastPerson = name; lastPersonAt = SystemClock.elapsedRealtime(); }
    private String recentPerson() { return lastPerson != null && SystemClock.elapsedRealtime() - lastPersonAt < LAST_PERSON_MS ? lastPerson : null; }

    private static String cap(String w) { return w == null || w.isEmpty() ? "" : Character.toUpperCase(w.charAt(0)) + w.substring(1); }

    // ---------- automations ----------
    private boolean quietRun;
    private long headsetSince;
    private long lastHeadsetEvent;
    private final android.media.AudioDeviceCallback headsetCallback = new android.media.AudioDeviceCallback() {
        @Override public void onAudioDevicesAdded(android.media.AudioDeviceInfo[] added) { headset(added, "headset_on"); }
        @Override public void onAudioDevicesRemoved(android.media.AudioDeviceInfo[] removed) { headset(removed, "headset_off"); }
    };
    private void headset(android.media.AudioDeviceInfo[] devices, String trigger) {
        long now = SystemClock.elapsedRealtime();
        if (now - headsetSince < 3000) return; // the first callback lists devices already connected
        for (android.media.AudioDeviceInfo d : devices) {
            int t = d.getType();
            boolean buds = d.isSink() && (t == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET || t == android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                    || t == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || t == android.media.AudioDeviceInfo.TYPE_USB_HEADSET || t == 26 /* BLE headset */);
            if (buds && now - lastHeadsetEvent > 5000) { lastHeadsetEvent = now; Automations.onEvent(this, trigger); return; }
        }
    }

    /** Runs an automation if Hey Jarvis is running; false means it isn't (the caller shows "tap to run"). */
    static boolean runAutomation(Context c, org.json.JSONObject a) {
        WakeWordService w = instance;
        if (w == null || !running) return false;
        w.main.post(() -> w.runAutomationNow(a, 0));
        return true;
    }

    private void runAutomationNow(org.json.JSONObject a, int attempt) {
        if (stopping) return;
        if (mode == Mode.RESPONDING) { // the user is talking to Jarvis: try again shortly
            if (attempt < 6) main.postDelayed(() -> runAutomationNow(a, attempt + 1), 20_000L);
            return;
        }
        List<String> texts = new ArrayList<>();
        java.util.Map<String, List<String>> routines = Routines.all(this);
        for (String st : Automations.stepsOf(a)) {
            if (st.startsWith("routine:")) { List<String> r = routines.get(AppMatcher.norm(st.substring(8))); if (r != null) texts.addAll(r); }
            else texts.add(st);
        }
        List<VoiceCommand> steps = new ArrayList<>();
        List<String> said = new ArrayList<>();
        for (String st : texts) { VoiceCommand v = VoiceCommand.parse(st); if (VoiceCommand.automationSafe(v.type)) { steps.add(v); said.add(st); } }
        if (steps.isEmpty()) { remember("automation", "nothing to do"); if (commandOnly && !isEnabled(this)) stopSelf(); return; }
        mode = Mode.RESPONDING;
        turn++;
        quietRun = !DailyBriefing.quietToSpeak(this);
        pending.clear();
        for (int i = 1; i < steps.size(); i++) pending.add(steps.get(i));
        pendingHeard = "automation"; pendingGuesses = said;
        main.removeCallbacks(watchdog);
        main.postDelayed(watchdog, RESPONSE_WATCHDOG_MS);
        remember("automation " + Automations.describe(a.optString("trigger")), steps.size() + (steps.size() == 1 ? " step" : " steps") + (quietRun ? " (quietly)" : ""));
        execute(said.get(0), steps.get(0), java.util.Collections.singletonList(said.get(0)), null, true);
    }

    /** Screen commands said in one sentence: type in a named box, press enter, scroll to an edge, zoom, copy, look. */
    private void screenJob(VoiceCommand c, java.util.function.Consumer<String> tapIt) {
        final int myTurn = turn;
        switch (c.type) {
            case TYPE_IN: {
                final boolean enter = c.target.endsWith("!");
                final String field = c.target.replace("!", "");
                final String text = mine(c.message);
                if (text == null) { sayNotRemembered(c.message); return; }
                String r = WhatsAppSender.typeIn(field, text);
                if (r.equals("tapped")) { // the search icon opened the real box: type now
                    main.postDelayed(() -> { if (mode == Mode.RESPONDING && myTurn == turn) typed(WhatsAppSender.typeIn(field, text), enter); }, 900);
                    return;
                }
                typed(r, enter);
                return;
            }
            case SCREEN_CMD: {
                String op = c.target;
                if (op.startsWith("enter:")) {
                    boolean ok = WhatsAppSender.pressEnterKey() || WhatsAppSender.tap(op.substring(6)) != null;
                    if (ok) endInteraction(); else say("Boss, I couldn't find " + op.substring(6) + " on the screen.", this::endInteraction);
                    return;
                }
                if (op.startsWith("paste:")) {
                    String r = WhatsAppSender.pasteIn(op.substring(6));
                    if (r.equals("ok")) endInteraction();
                    else say(r.equals("password") ? "Boss, I don't touch password boxes." : r.equals("none") ? "Boss, I don't see that box on the screen." : "Boss, pasting didn't work here. Is something copied?", this::endInteraction);
                    return;
                }
                if (op.equals("read_all")) { readOn(new java.util.HashSet<>(), 0, myTurn); return; }
                if (op.startsWith("save_number") || op.equals("wa_number") || op.equals("open_link")) {
                    List<String> shown = WhatsAppSender.shownText();
                    if (op.equals("open_link")) {
                        String link = ScreenControl.linkOn(shown);
                        if (link == null) { say("Boss, I don't see a link on the screen.", this::endInteraction); return; }
                        AppOpener.open(this, new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        endInteraction();
                        return;
                    }
                    String n = ScreenControl.numberOn(shown);
                    if (n == null) { say("Boss, I don't see a phone number on the screen.", this::endInteraction); return; }
                    if (op.equals("wa_number")) {
                        String wa = Contacts.whatsappPackage(this);
                        String num = Contacts.normalizePhone(n);
                        if (wa == null || num == null) { say(wa == null ? "Boss, WhatsApp is not installed." : "Boss, that number doesn't look right.", this::endInteraction); return; }
                        AppOpener.open(this, Contacts.whatsappChat(wa, num, ""));
                        endInteraction();
                        return;
                    }
                    // Save: Android's own "new contact" form, filled in; you tap Save.
                    Intent add = new Intent(android.provider.ContactsContract.Intents.Insert.ACTION).setType(android.provider.ContactsContract.RawContacts.CONTENT_TYPE)
                            .putExtra(android.provider.ContactsContract.Intents.Insert.PHONE, n).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    if (op.startsWith("save_number:")) add.putExtra(android.provider.ContactsContract.Intents.Insert.NAME, op.substring(12));
                    AppOpener.open(this, add);
                    say("Here's a new contact with " + n + ". Tap save, Boss.", this::endInteraction);
                    return;
                }
                if (op.equals("which_app") || op.equals("app_info") || op.equals("uninstall")) {
                    String pkg = WhatsAppSender.foregroundApp();
                    String name = null;
                    try { if (pkg != null) name = getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)).toString(); } catch (Exception ignored) { }
                    boolean home = pkg == null || name == null || pkg.equals(getPackageName()) || pkg.contains("launcher") || pkg.equals("com.android.systemui");
                    if (op.equals("which_app")) { say(home ? "Boss, you're on the home screen." : "This is " + name + ", Boss.", this::endInteraction); return; }
                    if (home) { say("Boss, open the app first.", this::endInteraction); return; }
                    android.net.Uri u = android.net.Uri.parse("package:" + pkg);
                    if (op.equals("uninstall")) { // Android shows its own "Uninstall?" box: nothing is removed without your tap
                        AppOpener.open(this, new Intent(Intent.ACTION_DELETE, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        say("Android will ask you to confirm uninstalling " + name + ", Boss.", this::endInteraction);
                    } else {
                        AppOpener.open(this, new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        say("Here's " + name + "'s app info. Storage has clear cache, Boss.", this::endInteraction);
                    }
                    return;
                }
                if (op.equals("dismiss")) {
                    String r = WhatsAppSender.dismissPopup();
                    if (r == null) say("Boss, I couldn't close it.", this::endInteraction); else endInteraction();
                    return;
                }
                if (op.startsWith("find:") || op.startsWith("findtap:")) {
                    updateNotification("Looking for it…", false);
                    findOnScreen(op.substring(op.indexOf(':') + 1), op.startsWith("findtap:"), true, 0, myTurn, tapIt);
                    return;
                }
                if (op.startsWith("long:") || op.startsWith("double:")) {
                    boolean hold = op.startsWith("long:");
                    String what = op.substring(op.indexOf(':') + 1);
                    String hit = hold ? WhatsAppSender.longPress(what) : WhatsAppSender.doubleTap(what);
                    if (hit != null) endInteraction();
                    else say(what.isEmpty() ? "Boss, I can't touch this screen." : "Boss, I couldn't find " + what + " on the screen.", this::endInteraction);
                    return;
                }
                switch (op) {
                    case "scroll_top": case "scroll_bottom": scrollToEdge(op.equals("scroll_top") ? "up" : "down", 0, myTurn); return;
                    case "scroll_left": case "scroll_right": { boolean ok = WhatsAppSender.scrollNode(null, op.substring(7)); if (ok) endInteraction(); else say("Boss, I can't scroll that way here.", this::endInteraction); return; }
                    case "refresh": { boolean ok = WhatsAppSender.pullToRefresh(); if (ok) endInteraction(); else say("Boss, I can't refresh this screen.", this::endInteraction); return; }
                    case "zoom_in": case "zoom_out": { boolean ok = WhatsAppSender.zoom(op.equals("zoom_in")); if (ok) endInteraction(); else say("Boss, I can't zoom here.", this::endInteraction); return; }
                    default: say(WhatsAppSender.hideKeyboard() ? "Keyboard closed, Boss." : "Boss, the keyboard isn't open.", this::endInteraction); return;
                }
            }
            case COPY_TEXT: {
                String hit = WhatsAppSender.copyShown(c.target);
                if (hit == null) { say("Boss, I couldn't find " + c.target + " on the screen.", this::endInteraction); return; }
                boolean secretish = hit.matches(".*\\d{4,}.*") || hit.contains("@");
                say("Copied" + (secretish || hit.length() > 60 ? " the " + c.target : ": " + hit) + ", Boss.", this::endInteraction);
                return;
            }
            default: { // SCREEN_LOOK
                if (!GeminiClient.hasKey(this) || !GeminiClient.online(this)) { // no Gemini: read the text instead
                    String seen = WhatsAppSender.readScreen();
                    say(seen == null || seen.isEmpty() ? "Boss, I need internet and your Gemini key to look at the screen." : seen, this::endInteraction);
                    return;
                }
                updateNotification("Looking at your screen…", false);
                main.removeCallbacks(watchdog);
                main.postDelayed(watchdog, RESPONSE_WATCHDOG_MS + 30000);
                VoiceBus.state("Thinking");
                ensureMic();
                final String question = c.target;
                final String text = ScreenControl.maskForAi(WhatsAppSender.readScreen());
                java.util.function.Consumer<byte[]> withShot = jpeg -> new Thread(() -> {
                    String ans = GeminiClient.look(this, question, jpeg, text);
                    main.post(() -> {
                        if (mode != Mode.RESPONDING || myTurn != turn) return;
                        say(ans == null ? GeminiClient.problemText() : ans, () -> followUp(launcherApps()));
                    });
                }, "jarvis-look").start();
                if (ScreenAgent.seeing(this)) WhatsAppSender.screenshot(withShot); else withShot.accept(null);
            }
        }
    }

    private void typed(String r, boolean enter) {
        switch (r) {
            case "ok": if (enter) main.postDelayed(WhatsAppSender::pressEnterKey, 300); endInteraction(); return;
            case "password": say("Boss, I don't type into password boxes.", this::endInteraction); return;
            case "none": case "tapped": say("Boss, I don't see that box on the screen.", this::endInteraction); return;
            default: say("Boss, I couldn't type there.", this::endInteraction);
        }
    }

    private VoiceCommand aboutScreen(VoiceCommand c) {
        if (c.type != VoiceCommand.Type.REMINDER && c.type != VoiceCommand.Type.REMINDER_PLAN && c.type != VoiceCommand.Type.NOTE && c.type != VoiceCommand.Type.LIST_ADD) return c;
        if (!ScreenControl.meansScreen(c.message, c.type == VoiceCommand.Type.NOTE) || !WhatsAppSender.running() || phoneLocked()) return c;
        String pkg = WhatsAppSender.foregroundApp();
        if (pkg == null || pkg.equals(getPackageName()) || pkg.contains("launcher")) return c;
        String app;
        try { app = getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)).toString(); } catch (Exception e) { return c; }
        String filled = ScreenControl.aboutThis(c.type.name(), c.message, app, WhatsAppSender.shownText());
        return filled == null ? c : VoiceCommand.withMessage(c, filled);
    }

    /** Everyday jobs: storage, e-mail, places, how far, news, calendar, cabs, recorder/wallpaper/QR screens, Wi-Fi/Bluetooth. */
    private void everyday(String heard, VoiceCommand c) {
        final int myTurn = turn;
        Runnable done = this::endInteraction;
        switch (c.type) {
            case INFO: {
                android.os.StatFs st = new android.os.StatFs(android.os.Environment.getDataDirectory().getPath());
                remember(heard, "storage");
                say(Everyday.storageWords(st.getAvailableBytes(), st.getTotalBytes()), done);
                return;
            }
            case EMAIL: {
                String to = "", name = "";
                if (!c.target.isEmpty()) {
                    if (c.target.contains("@")) to = c.target.replace(" ", "");
                    else {
                        if (!Contacts.allowed(this)) { say("Boss, please allow contacts in Jarvis setup so I can find e-mail addresses.", done); return; }
                        AppMatcher.App p = AppMatcher.matchName(c.target, Contacts.withEmails(this));
                        if (p == null) { remember(heard, "no e-mail for " + c.target); say("Boss, I couldn't find an e-mail address for " + c.target + " in your contacts.", done); return; }
                        to = p.packageName; name = p.label;
                    }
                }
                Intent mail = new Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:" + to)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (!to.isEmpty()) mail.putExtra(Intent.EXTRA_EMAIL, new String[]{to});
                if (!c.message.isEmpty()) mail.putExtra(Intent.EXTRA_SUBJECT, Everyday.subject(c.message)).putExtra(Intent.EXTRA_TEXT, c.message.substring(0, 1).toUpperCase(Locale.ROOT) + c.message.substring(1));
                remember(heard, "e-mail draft" + (name.isEmpty() ? "" : " to " + name));
                AppOpener.open(this, mail);
                say("Here's the e-mail" + (name.isEmpty() ? "" : " to " + name) + ". Check it and tap send, Boss.", done);
                return;
            }
            case MAP_SEARCH: {
                boolean route = c.target.startsWith("dir:");
                String place = route ? c.target.substring(4) : c.target;
                android.net.Uri u = route ? android.net.Uri.parse("https://www.google.com/maps/dir/?api=1&destination=" + android.net.Uri.encode(place))
                        : android.net.Uri.parse("geo:0,0?q=" + android.net.Uri.encode(place));
                remember(heard, (route ? "route to " : "nearby ") + place);
                AppOpener.open(this, new Intent(Intent.ACTION_VIEW, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                say(route ? "Here's the way to " + place + " and how long it takes, Boss." : "Here are " + place + " near you, Boss.", done);
                return;
            }
            case NEWS: {
                if (!GeminiClient.online(this)) { say("Boss, I need internet for the news.", done); return; }
                updateNotification("Getting the news…", false);
                main.removeCallbacks(watchdog);
                main.postDelayed(watchdog, RESPONSE_WATCHDOG_MS + 20000);
                final String topic = c.target;
                new Thread(() -> {
                    List<String> heads = Everyday.headlines(Everyday.fetch(Everyday.newsUrl(topic)), 5);
                    main.post(() -> {
                        if (mode != Mode.RESPONDING || myTurn != turn) return;
                        remember(heard, "news " + topic + ": " + heads.size());
                        say(Everyday.newsWords(topic, heads), done);
                    });
                }, "jarvis-news").start();
                return;
            }
            case CAL_ADD: {
                Intent ev = new Intent(Intent.ACTION_INSERT).setData(android.provider.CalendarContract.Events.CONTENT_URI).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (!c.message.isEmpty()) ev.putExtra(android.provider.CalendarContract.Events.TITLE, c.message);
                String when = "";
                if (!c.target.isEmpty()) {
                    long now = System.currentTimeMillis(), at = Reminders.next(c.target, now)[0];
                    ev.putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, at).putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, at + 60 * 60 * 1000L);
                    when = " for " + Reminders.when(at, "none", now);
                }
                remember(heard, "calendar event " + c.message + when);
                AppOpener.open(this, ev);
                say("Here's the event" + when + ". Tap save, Boss.", done);
                return;
            }
            case RIDE: {
                String[][] apps = {{"uber", "com.ubercab"}, {"ola", "com.olacabs.customer"}, {"rapido", "com.rapido.passenger"}};
                String pick = null, pkg = null;
                for (String[] a : apps) if ((c.target.isEmpty() || c.target.equals(a[0])) && installed(a[1])) { pick = a[0]; pkg = a[1]; break; }
                String dest = c.message;
                Intent go;
                if ("uber".equals(pick)) {
                    go = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://m.uber.com/ul/?action=setPickup&pickup=my_location"
                            + (dest.isEmpty() ? "" : "&dropoff[formatted_address]=" + android.net.Uri.encode(dest)))).setPackage(pkg);
                } else if (pkg != null) {
                    go = getPackageManager().getLaunchIntentForPackage(pkg);
                } else if (!dest.isEmpty()) { // no cab app: the route in Maps
                    go = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/maps/dir/?api=1&travelmode=driving&destination=" + android.net.Uri.encode(dest)));
                } else go = null;
                if (go == null) { say("Boss, " + (c.target.isEmpty() ? "no cab app" : c.target) + " isn't installed.", done); return; }
                remember(heard, "ride " + (pick == null ? "maps" : pick) + " to " + dest);
                AppOpener.open(this, go.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                String app = pick == null ? "Maps" : pick.substring(0, 1).toUpperCase(Locale.ROOT) + pick.substring(1);
                say(pick == null ? "Boss, " + (c.target.isEmpty() ? "no cab app is" : c.target + " isn't") + " installed. Here's the route in Maps."
                        : "Opening " + app + (dest.isEmpty() ? "" : " to " + dest) + ". " + ("uber".equals(pick) || dest.isEmpty() ? "" : "Say: type " + dest + " in the search bar. ") + "Check the fare and book it yourself, Boss.", done);
                return;
            }
            case OPEN_SCREEN: {
                String k = c.target;
                if (k.equals("screen_record")) { screenRecord(heard, myTurn); return; }
                Intent i;
                String words;
                switch (k) {
                    case "recorder": i = new Intent(android.provider.MediaStore.Audio.Media.RECORD_SOUND_ACTION); words = "Here's the recorder. Tap record, Boss."; break;
                    case "wallpaper": i = Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), "Set wallpaper"); words = "Pick a wallpaper, Boss."; break;
                    case "sound": i = new Intent(android.provider.Settings.ACTION_SOUND_SETTINGS); words = "Ringtones are here, Boss."; break;
                    case "font": i = new Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS); words = "Font size is on this Display page, Boss."; break;
                    case "qr": {
                        AppMatcher.App lens = AppMatcher.match("google lens", launcherApps());
                        i = lens != null ? getPackageManager().getLaunchIntentForPackage(lens.packageName) : new Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
                        words = "Point the camera at the code, Boss.";
                        break;
                    }
                    default: i = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY); words = "Here are your photos, Boss."; // gallery
                }
                if (i == null) { say("Boss, I couldn't open that.", done); return; }
                remember(heard, "opened " + k);
                AppOpener.open(this, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                say(words, done);
                return;
            }
            default: { // CONNECT
                final boolean bt = c.target.equals("bluetooth");
                final String name = c.message;
                AppOpener.open(this, new Intent(bt ? android.provider.Settings.ACTION_BLUETOOTH_SETTINGS : android.provider.Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                if (!WhatsAppSender.running()) { say("Tap " + name + " in the list, Boss.", done); return; }
                main.postDelayed(() -> {
                    if (mode != Mode.RESPONDING || myTurn != turn) return;
                    String row = Everyday.pickRow(WhatsAppSender.shownText(), name, bt);
                    if (row == null) { remember(heard, "connect: " + name + " not listed"); say("Boss, I don't see " + name + " in the list. " + (bt ? "Is it switched on and paired?" : "Is Wi-Fi on?"), done); return; }
                    String hit = WhatsAppSender.tap(row);
                    remember(heard, hit == null ? "connect: could not tap " + row : "connect: tapped " + row);
                    say(hit == null ? "Boss, I couldn't tap " + row + "." : bt ? "Connecting to " + row + ", Boss." : "Joining " + row + ". If it asks for the password, type it yourself, Boss.", done);
                }, 1800);
            }
        }
    }

    private boolean installed(String pkg) {
        try { getPackageManager().getPackageInfo(pkg, 0); return true; } catch (Exception e) { return false; }
    }

    /** "record my screen": quick settings, then its Screen record tile (Android then asks you to start). */
    private void screenRecord(String heard, int myTurn) {
        if (!WhatsAppSender.running()) { say(CONTROL_OFF, this::endInteraction); return; }
        WhatsAppSender.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS);
        main.postDelayed(() -> {
            if (mode != Mode.RESPONDING || myTurn != turn) return;
            String hit = WhatsAppSender.tap("screen record");
            if (hit == null) hit = WhatsAppSender.tap("screen recorder");
            if (hit == null) { WhatsAppSender.scrollNode(null, "right"); }
            final String first = hit;
            main.postDelayed(() -> {
                if (mode != Mode.RESPONDING || myTurn != turn) return;
                String h = first != null ? first : WhatsAppSender.tap("screen record");
                remember(heard, h == null ? "screen record tile not found" : "tapped " + h);
                say(h == null ? "Boss, I opened quick settings. Tap Screen record." : "Tap start when Android asks, Boss.", this::endInteraction);
            }, first != null ? 100 : 700);
        }, 900);
    }

    /** "my email", "my address": what you told me to remember (null if not told); any other words as they are. */
    private String mine(String words) {
        if (!Memory.isDetail(words)) return words;
        String v = Memory.valueOf(Memory.all(this), words);
        if (v == null && words.trim().toLowerCase(Locale.ROOT).matches("my (?:full )?name")) {
            String n = prefs(this).getString(KEY_NAME, "");
            if (!n.isEmpty() && !n.equalsIgnoreCase("boss")) v = n;
        }
        return v;
    }

    private void sayNotRemembered(String what) {
        String thing = what.trim().replaceFirst("(?i)^(?:my|our)\\s+", "");
        say("Boss, you haven't told me your " + thing + " yet. Say: remember my " + thing + " is, and then it.", this::endInteraction);
    }

    /** Reads what's on screen, scrolls, and reads the new lines, until the end (or 25 pages). "Hey Jarvis" stops it. */
    private void readOn(java.util.Set<String> done, int page, int myTurn) {
        if (mode != Mode.RESPONDING || myTurn != turn) return;
        main.removeCallbacks(watchdog); // reading a long page takes a while
        main.postDelayed(watchdog, RESPONSE_WATCHDOG_MS + 60000);
        String part = ScreenControl.unread(WhatsAppSender.shownText(), done);
        if (part.isEmpty()) {
            boolean moved = page < 25 && WhatsAppSender.scrollMain(true);
            if (!moved) { say(page == 0 ? "Boss, I see nothing to read here." : "That's the end, Boss.", this::endInteraction); return; }
            main.postDelayed(() -> readOn(done, page + 1, myTurn), 600);
            return;
        }
        say(part, () -> {
            if (mode != Mode.RESPONDING || myTurn != turn) return;
            boolean moved = page < 25 && WhatsAppSender.scrollMain(true);
            if (!moved) { readOn(done, 25, myTurn); return; } // read what's left on this screen, then stop
            main.postDelayed(() -> readOn(done, page + 1, myTurn), 600);
        });
    }

    /** Scrolls down (then back up) until the words are on screen, like a thumb looking through a list. */
    private void findOnScreen(String what, boolean tap, boolean down, int n, int myTurn, java.util.function.Consumer<String> tapIt) {
        if (mode != Mode.RESPONDING || myTurn != turn) return;
        main.removeCallbacks(watchdog); // still working: a long list can take ~20 s
        main.postDelayed(watchdog, RESPONSE_WATCHDOG_MS);
        String seen = WhatsAppSender.peek(what);
        if (seen != null) {
            if (tap) tapIt.accept(what); // the usual tap, which asks first for Send, Delete, Pay...
            else say("Here it is, Boss: " + (seen.isEmpty() || seen.length() > 50 ? what : seen) + ".", this::endInteraction);
            return;
        }
        boolean moved = n < 25 && WhatsAppSender.scrollMain(down);
        if (!moved && down) { main.postDelayed(() -> findOnScreen(what, tap, false, 0, myTurn, tapIt), 300); return; } // not below: look above
        if (!moved) { say("Boss, I couldn't find " + what + " on this screen.", this::endInteraction); return; }
        main.postDelayed(() -> findOnScreen(what, tap, down, n + 1, myTurn, tapIt), 450);
    }

    /** Scrolls until the list stops moving (or 15 times). */
    private void scrollToEdge(String dir, int n, int myTurn) {
        if (mode != Mode.RESPONDING || myTurn != turn) return;
        boolean moved = dir.equals("up") || dir.equals("down") ? WhatsAppSender.scrollMain(dir.equals("down")) : WhatsAppSender.scrollNode(null, dir);
        if (!moved || n >= 14) { endInteraction(); return; }
        main.postDelayed(() -> scrollToEdge(dir, n + 1, myTurn), 350);
    }

    /** "Close all apps": tap "Clear all" on the recent apps screen; scroll to find it (Pixel keeps it at the end). */
    private void clearAllStep(int attempt, int myTurn) {
        main.postDelayed(() -> {
            if (mode != Mode.RESPONDING || myTurn != turn) return;
            String hit = WhatsAppSender.tap("clear all");
            if (hit == null) hit = WhatsAppSender.tap("close all");
            if (hit != null && hit.toLowerCase(Locale.ROOT).matches(".*\\b(clear|close)\\s+all\\b.*")) { say("Closed all apps, Boss.", this::endInteraction); return; }
            if (attempt < 6) { WhatsAppSender.scroll(true); clearAllStep(attempt + 1, myTurn); return; }
            say("Boss, I opened recent apps. Tap Clear all.", this::endInteraction);
        }, attempt == 0 ? 1000 : 450);
    }

    /** Runs a saved routine's steps one after another (the same queue as multi-step commands). */
    private void runRoutine(String heard, List<String> stepTexts, List<String> guesses) {
        List<VoiceCommand> steps = new ArrayList<>();
        for (String st : stepTexts) {
            VoiceCommand v = VoiceCommand.parse(st);
            if (v.type != VoiceCommand.Type.UNKNOWN && v.type != VoiceCommand.Type.ROUTINE_SAVE && v.type != VoiceCommand.Type.ROUTINE_DELETE) steps.add(v);
        }
        if (steps.isEmpty()) { remember(heard, "routine has no usable steps"); say("Boss, I can't do that routine's steps any more. Please make it again.", this::endInteraction); return; }
        remember(heard, "routine with " + steps.size() + (steps.size() == 1 ? " step" : " steps"));
        pending.clear();
        for (int i = 1; i < steps.size(); i++) pending.add(steps.get(i));
        pendingHeard = heard; pendingGuesses = guesses;
        execute(stepTexts.get(0), steps.get(0), java.util.Collections.singletonList(stepTexts.get(0)), null, true);
    }

    /** Runs one allowed command. fromBrain = the command came from Gemini's reading of the words. */
    private void execute(final String heard, VoiceCommand asHeard, List<String> guesses, List<AppMatcher.App> apps, boolean fromBrain) {
        // "remind me about this", "note this down", "add this to my list": "this" is what's on screen.
        final VoiceCommand c = aboutScreen(asHeard);
        if (apps == null) apps = launcherApps();
        lastStep = c.type;
        if (VoiceCommand.isPrivate(c.type) && phoneLocked()) {
            remember(heard, "refused on lock screen: " + c.type);
            say(VoiceUnlock.MODE_OFF.equals(VoiceUnlock.mode(this)) ? "Boss, please unlock your phone first. I don't do that on the lock screen."
                    : "Boss, please unlock your phone first. Say: unlock my phone.", this::endInteraction);
            return;
        }
        // Remember what was done, for "do it again", "undo that" and "turn it off" (not during automations).
        if (VoiceCommand.remembered(c.type) && !quietRun && !"automation".equals(pendingHeard)) { lastAction = c; lastActionHeard = heard; lastActionAt = SystemClock.elapsedRealtime(); }
        switch (c.type) {
            case AGAIN: case UNDO: case IT_SWITCH: {
                VoiceCommand last = SystemClock.elapsedRealtime() - lastActionAt < LAST_ACTION_MS ? lastAction : null;
                VoiceCommand next = last == null ? null : c.type == VoiceCommand.Type.AGAIN ? last
                        : c.type == VoiceCommand.Type.UNDO ? VoiceCommand.inverse(last) : VoiceCommand.withState(last, "on".equals(c.target));
                remember(heard, c.type + (next == null ? ": nothing" : " -> " + next.type + " " + next.target));
                if (next == null) {
                    say(last == null ? "Boss, I haven't done anything just now." : c.type == VoiceCommand.Type.UNDO ? "Boss, I can't undo that one."
                            : c.type == VoiceCommand.Type.AGAIN ? "Boss, I can't repeat that." : "Boss, what should I turn " + c.target + "? Say it with the name, like: turn off the torch.", this::endInteraction);
                    return;
                }
                execute(c.type == VoiceCommand.Type.AGAIN ? lastActionHeard : heard, next, guesses, apps, true);
                return;
            }
            case BRIEFING: {
                remember(heard, "briefing");
                final String base = Extras.briefing(this, prefs(this).getString(KEY_NAME, "Boss"));
                if (!GeminiClient.online(this)) { say(base, this::endInteraction); return; }
                updateNotification("Preparing your briefing…", false);
                final String city = prefs(this).getString(KEY_CITY, "Hyderabad");
                final int myTurn = turn;
                new Thread(() -> {
                    String w = Weather.now(city);
                    main.post(() -> { if (mode == Mode.RESPONDING && myTurn == turn) say(base + " " + w, this::endInteraction); });
                }, "jarvis-briefing").start();
                return;
            }
            case DAILY_BRIEFING: {
                if ("off".equals(c.target)) {
                    boolean had = DailyBriefing.cancel(this);
                    remember(heard, "daily briefing off");
                    say(had ? "Okay Boss, no more daily briefings." : "Boss, there was no daily briefing set.", this::endInteraction);
                    return;
                }
                String[] hm = c.target.split(":");
                int h = Integer.parseInt(hm[0]), mi = Integer.parseInt(hm[1]);
                String when = DailyBriefing.spokenTime(h, mi);
                boolean exact;
                try { exact = DailyBriefing.set(this, h, mi); }
                catch (Exception e) { remember(heard, "daily briefing failed: " + e); say("Boss, I couldn't set the daily briefing.", this::endInteraction); return; }
                remember(heard, "daily briefing " + when);
                say("Okay Boss, I'll brief you every day at " + when + "."
                        + (exact ? "" : " It may be a few minutes late until you allow alarms and reminders in Jarvis setup."), this::endInteraction);
                return;
            }
            case NEXT_ALARM: { String r = Extras.nextAlarm(this); remember(heard, "next alarm"); say(r, this::endInteraction); return; }
            case CALENDAR: {
                String r = Extras.calendar(this, "tomorrow".equals(c.target) ? 1 : 0);
                remember(heard, "calendar " + c.target);
                say(r, this::endInteraction);
                return;
            }
            case BRIGHTNESS: case ROTATE: case SCREEN_TIMEOUT: {
                String r = c.type == VoiceCommand.Type.BRIGHTNESS ? DeviceControl.brightness(this, c.target)
                        : c.type == VoiceCommand.Type.ROTATE ? DeviceControl.rotate(this, "on".equals(c.target))
                        : DeviceControl.timeout(this, Integer.parseInt(c.target));
                remember(heard, c.type + " " + c.target + (r == null ? " (needs permission)" : ""));
                if (r != null) { say(r, this::endInteraction); return; }
                say("Boss, allow KALKI to modify system settings once, then ask me again. Opening the page.",
                        () -> { AppOpener.open(this, DeviceControl.writeSettingsPage(this)); endInteraction(); });
                return;
            }
            case VOLUME_SET: { remember(heard, "volume " + c.target + "%"); say(DeviceControl.volume(this, Integer.parseInt(c.target)), this::endInteraction); return; }
            case TOGGLE: {
                final boolean on = "on".equals(c.message);
                final String name = Toggles.spoken(c.target);
                remember(heard, "switch " + c.target + " " + c.message);
                if (phoneLocked()) { say("Boss, please unlock your phone first, then ask me again.", this::endInteraction); return; }
                if (!WhatsAppSender.running()) {
                    say("Boss, Android doesn't let apps switch " + name + " by themselves. Opening it now. Turn on Jarvis control in setup and I'll flip it for you next time.",
                            () -> { AppOpener.open(this, Toggles.page(c.target)); endInteraction(); });
                    return;
                }
                final int myTurn = turn;
                main.removeCallbacks(watchdog);
                main.postDelayed(watchdog, RESPONSE_WATCHDOG_MS);
                Toggles.flip(this, c.target, on, r -> { if (mode == Mode.RESPONDING && myTurn == turn) say(r, this::endInteraction); });
                return;
            }
            case READINESS: {
                List<Readiness.Item> items = Readiness.check(this);
                Readiness.Item next = Readiness.next(items);
                if (next != null && next.key.equals("wake")) { // asked by voice: switching listening on is what they want
                    setEnabled(this, true);
                    items = Readiness.check(this);
                    next = Readiness.next(items);
                }
                remember(heard, "setup check: " + (next == null ? "all ready" : "next " + next.key));
                final Readiness.Item fixNext = next;
                say(Readiness.speak(items) + (fixNext == null ? "" : " Opening it now."), () -> {
                    if (fixNext != null) {
                        Intent i = Readiness.fix(this, fixNext.key);
                        AppOpener.open(this, i != null ? i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) : new Intent(this, AssistantSetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    }
                    endInteraction();
                });
                return;
            }
            case OPEN_NOTIF: {
                if (phoneLocked()) { say("Boss, please unlock your phone first.", this::endInteraction); return; }
                String opened = JarvisNotifications.open(this, c.target);
                remember(heard, opened == null ? "open notification: reading is off" : opened.isEmpty() ? "no notification for " + c.target : "opened notification " + opened);
                if (opened == null) say("Boss, turn on notification reading in Jarvis setup first.", this::endInteraction);
                else if (opened.isEmpty()) say(c.target.isEmpty() ? "Boss, there's no notification to open." : "Boss, I don't see a notification from " + c.target + ".", this::endInteraction);
                else endInteraction();
                return;
            }
            case SHARE_SCREEN: {
                if (!WhatsAppSender.running()) { remember(heard, "share screen: Jarvis control is off"); say(CONTROL_OFF, this::endInteraction); return; }
                if (phoneLocked()) { say("Boss, please unlock your phone first.", this::endInteraction); return; }
                if (Build.VERSION.SDK_INT < 30) { say("Boss, sending the screen needs Android 11 or newer.", this::endInteraction); return; }
                shareScreen(heard, c.target);
                return;
            }
            case OPEN_CHAT: {
                if (phoneLocked()) { say("Boss, please unlock your phone first.", this::endInteraction); return; }
                openChat(heard, c.target, Everyday.attachHint(c.message));
                return;
            }
            case MONEY: {
                remember(heard, "refused to send money");
                say("Boss, I never send money. Open Google Pay, PhonePe or Paytm and pay " + (c.target.isEmpty() ? "" : c.target + " ") + "yourself.", this::endInteraction);
                return;
            }
            case SHARE_LINK: {
                String link = WhatsAppSender.running() && !phoneLocked() ? ScreenControl.linkOn(WhatsAppSender.shownText()) : null;
                if (link == null) { remember(heard, "share link: none on screen"); say("Boss, I don't see a link on the screen.", this::endInteraction); return; }
                execute(heard, VoiceCommand.message(c.target, link), guesses, apps, true); // the usual "Send it?" first
                return;
            }
            case TYPE_IN: case SCREEN_CMD: case COPY_TEXT: case SCREEN_LOOK: {
                if (!WhatsAppSender.running()) { remember(heard, c.type + ": Jarvis control is off"); say(CONTROL_OFF, this::endInteraction); return; }
                if (phoneLocked()) { say("Boss, please unlock your phone first.", this::endInteraction); return; }
                if (WhatsAppSender.controlRoot() == null) { remember(heard, c.type + ": app not allowed"); say("Boss, I don't touch this app.", this::endInteraction); return; }
                remember(heard, c.type + " " + c.target);
                final List<AppMatcher.App> appsNow = apps;
                screenJob(c, what -> execute(heard, VoiceCommand.tap(what), guesses, appsNow, false));
                return;
            }
            case FIND_PHONE: {
                remember(heard, "find my phone");
                say("I'm here, Boss!", () -> { SystemControl.ringPhone(this); endInteraction(); });
                return;
            }
            case ALARM_CONTROL: {
                remember(heard, "alarm " + c.target);
                AppOpener.open(this, SystemControl.alarmIntent(c.target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); // first: a ringing alarm stops at once
                say(SystemControl.alarmWords(c.target), this::endInteraction);
                return;
            }
            case NOTIF_CLEAR: {
                int n = JarvisNotifications.clearAll();
                remember(heard, "cleared notifications " + n);
                say(n < 0 ? "Boss, turn on notification reading in Jarvis setup first." : n == 0 ? "Boss, there are no notifications to clear."
                        : "Cleared " + n + (n == 1 ? " notification" : " notifications") + ", Boss.", this::endInteraction);
                return;
            }
            case STREAM_VOLUME: { remember(heard, "volume " + c.target); say(SystemControl.volume(this, c.target), this::endInteraction); return; }
            case TEXT_EDIT: {
                if (!WhatsAppSender.running()) { remember(heard, "text edit: Jarvis control is off"); say(CONTROL_OFF, this::endInteraction); return; }
                if (phoneLocked()) { say("Boss, please unlock your phone first.", this::endInteraction); return; }
                String r = WhatsAppSender.edit(c.target);
                remember(heard, "text " + c.target + ": " + r);
                if (r.equals("ok") && (c.target.equals("backspace") || c.target.equals("delete_word"))) { endInteraction(); return; } // you see it go
                String done = c.target.equals("select_all") ? "Selected all the text" : c.target.equals("copy") ? "Copied" : c.target.equals("cut") ? "Cut"
                        : c.target.equals("paste") ? "Pasted" : "Cleared the text";
                say(r.equals("empty") ? "Boss, the box is already empty." : r.equals("ok") ? done + ", Boss." : r.equals("none") ? "Boss, there's no text box on the screen." : r.equals("password") ? "Boss, I don't touch password boxes."
                        : "Boss, that didn't work in this app.", this::endInteraction);
                return;
            }
            case PHONE_ACTION: {
                if (!WhatsAppSender.running()) { remember(heard, "phone action: Jarvis control is off"); say(CONTROL_OFF, this::endInteraction); return; }
                if (phoneLocked() && !c.target.equals("power_menu")) { say("Boss, please unlock your phone first.", this::endInteraction); return; }
                remember(heard, "phone " + c.target);
                int A_QUICK = android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS, A_POWER = android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_POWER_DIALOG,
                        A_SPLIT = android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN, A_RECENTS = android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS;
                switch (c.target) {
                    case "quick_settings": say(WhatsAppSender.global(A_QUICK) ? "Here are your quick settings, Boss." : "Boss, Android didn't let me open them.", this::endInteraction); return;
                    case "power_menu": say(WhatsAppSender.global(A_POWER) ? "Power menu, Boss." : "Boss, Android didn't let me open it.", this::endInteraction); return;
                    case "split_screen": say(WhatsAppSender.global(A_SPLIT) ? "Split screen, Boss. Pick the second app." : "Boss, this app or phone doesn't allow split screen.", this::endInteraction); return;
                    case "last_app":
                        WhatsAppSender.global(A_RECENTS);
                        main.postDelayed(() -> { WhatsAppSender.global(A_RECENTS); say("Switched, Boss.", this::endInteraction); }, 400);
                        return;
                    default: { // close_all: recent apps, then its "Clear all" button (scrolling to it if needed)
                        WhatsAppSender.global(A_RECENTS);
                        final int myTurn = turn;
                        clearAllStep(0, myTurn);
                        return;
                    }
                }
            }
            case CLOSE_APP: {
                String pkg; String label;
                if (c.target.isEmpty()) { pkg = WhatsAppSender.foregroundApp(); label = pkg == null ? null : appLabel(pkg); }
                else { AppMatcher.App a = AppMatcher.match(c.target, launcherApps()); pkg = a == null ? null : a.packageName; label = a == null ? null : a.label; }
                remember(heard, "close " + (pkg == null ? c.target : pkg));
                if (pkg == null) { say(c.target.isEmpty() ? "Boss, turn on Jarvis control so I can see which app is open." : "Boss, I couldn't find an app called " + c.target + ".", this::endInteraction); return; }
                if (pkg.equals(getPackageName())) { say("Boss, I can't close myself. Say: stop listening.", this::endInteraction); return; }
                final String p = pkg, l = label;
                if (WhatsAppSender.running() && Build.VERSION.SDK_INT >= 34) {
                    // Android 14+ only lets apps end their own processes, so remove the app's card from recent apps instead.
                    WhatsAppSender.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS);
                    final int myTurn = turn;
                    main.postDelayed(() -> {
                        if (mode != Mode.RESPONDING || myTurn != turn) return;
                        boolean ok = WhatsAppSender.dismissRecent(l);
                        WhatsAppSender.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME);
                        say(ok ? "Closed " + l + ", Boss." : "Boss, I sent " + l + " to the background. Your phone didn't let me close it fully.", this::endInteraction);
                    }, 1200);
                    return;
                }
                if (WhatsAppSender.running()) WhatsAppSender.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME);
                else AppOpener.open(this, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                main.postDelayed(() -> say(SystemControl.close(this, p) ? "Closed " + l + ", Boss." : "Boss, I sent " + l + " to the background.", this::endInteraction), 800);
                return;
            }
            case CHANCE: remember(heard, "chance " + c.target); say(Quick.play(c.target, new java.util.Random()), this::endInteraction); return;
            case SPELL: remember(heard, "spelled " + c.target); say(Quick.spell(c.target), this::endInteraction); return;
            case NOTE_FIND: {
                List<String[]> found = Quick.findNotes(Notes.all(this), c.target);
                remember(heard, "found " + found.size() + " notes");
                if (found.isEmpty()) { say("Boss, I didn't find a note about " + c.target + ".", this::endInteraction); return; }
                StringBuilder b = new StringBuilder("Boss, ");
                for (String[] n : found) b.append(n[1]).append(". Saved ").append(n[0]).append(". ");
                say(b.toString().trim(), this::endInteraction);
                return;
            }
            case BATTERY_ALERT: {
                if ("off".equals(c.target)) {
                    boolean had = prefs(this).contains(BatteryAlert.KEY);
                    prefs(this).edit().remove(BatteryAlert.KEY).apply();
                    remember(heard, "battery alert off");
                    say(had ? "Okay Boss, battery alert cancelled." : "Boss, there was no battery alert set.", this::endInteraction);
                    return;
                }
                int now = batteryPercent();
                if (BatteryAlert.reached(c.target, now)) { remember(heard, "battery alert already reached"); say("Boss, the battery is already at " + now + " percent.", this::endInteraction); return; }
                prefs(this).edit().putString(BatteryAlert.KEY, c.target).apply();
                remember(heard, "battery alert " + c.target);
                say(BatteryAlert.confirm(c.target) + (isEnabled(this) ? "" : " Keep Hey Jarvis on so I can watch the battery."), this::endInteraction);
                return;
            }
            case QUIET_FOR: {
                String r = "dnd".equals(c.target) ? Extras.dnd(this, true) : Extras.ringer(this, c.target);
                if (r == null) {
                    remember(heard, "quiet time needs access");
                    say("Boss, turn on notification reading in Jarvis setup so I can switch Do Not Disturb. Opening the setting now.",
                            () -> { AppOpener.open(this, new Intent("android.settings.ZEN_MODE_SETTINGS")); endInteraction(); });
                    return;
                }
                long now = System.currentTimeMillis(), end = Quiet.endAt(c.message, now);
                try {
                    AutomationStore.put(this, new org.json.JSONObject().put("id", Quiet.ID).put("text", "Quiet time ends").put("at", end)
                            .put("repeat", "none").put("kind", Quiet.KIND).put("mode", c.target).put("createdAt", now));
                } catch (Exception e) { remember(heard, "quiet end not saved: " + e); say(r + " But I couldn't set the end time, so please turn it off yourself.", this::endInteraction); return; }
                remember(heard, "quiet " + c.target + " " + c.message);
                say(Quiet.modeWords(c.target) + " " + Quiet.describe(c.message, end) + ", Boss. I'll turn the sound back on then.", this::endInteraction);
                return;
            }
            case DND: {
                boolean on = "on".equals(c.target);
                if (!on) AutomationStore.remove(this, Quiet.ID); // ended by hand: no restore later
                String r = Extras.dnd(this, on);
                remember(heard, "do not disturb " + c.target + (r == null ? " (needs access)" : ""));
                if (r != null) { say(r, this::endInteraction); return; }
                say("Boss, turn on notification reading in Jarvis setup so I can switch Do Not Disturb. Opening the setting now.",
                        () -> { AppOpener.open(this, new Intent("android.settings.ZEN_MODE_SETTINGS")); endInteraction(); });
                return;
            }
            case RINGER: {
                if ("normal".equals(c.target)) AutomationStore.remove(this, Quiet.ID);
                String r = Extras.ringer(this, c.target);
                remember(heard, "ringer " + c.target + (r == null ? " (needs access)" : ""));
                say(r != null ? r : "Boss, Android needs Do Not Disturb access for that. Turn on notification reading in Jarvis setup.", this::endInteraction);
                return;
            }
            case CALCULATE: {
                String r = Calc.answer(c.message);
                remember(heard, "calculated " + c.message);
                say(r == null ? "Boss, I couldn't work that out." : r, this::endInteraction);
                return;
            }
            case MISSED_CALLS: { String r = Extras.speakMissed(this); remember(heard, "missed calls"); say(r, this::endInteraction); return; }
            case CALL_BACK: {
                if (!Extras.has(this, Manifest.permission.READ_CALL_LOG)) { remember(heard, "call history permission needed"); say("Boss, please allow call history in Jarvis setup first.", this::endInteraction); return; }
                String[] last = Extras.lastCaller(this);
                if (last == null) { remember(heard, "no recent caller"); say("Boss, I don't see any recent calls.", this::endInteraction); return; }
                callNumber(heard, last[0], last[1]);
                return;
            }
            case REMEMBER: {
                try {
                    boolean ok = Memory.add(this, c.message);
                    remember(heard, ok ? "remembered a fact" : "refused to store a secret");
                    say(ok ? "Okay Boss, I'll remember that." : "Boss, I don't store passwords, PINs, codes or bank details.", this::endInteraction);
                } catch (Exception e) { remember(heard, "memory failed: " + e); say("Boss, I couldn't save that.", this::endInteraction); }
                return;
            }
            case FORGET: {
                if ("everything".equals(c.target)) {
                    say("Forget everything you told me to remember, Boss?", () -> listen(r -> {
                        boolean yes = false; for (String g : r) if (g != null && VoiceCommand.isYes(g)) { yes = true; break; }
                        if (yes) { Memory.clear(this); GeminiClient.forgetConversation(); remember(heard, "memory cleared"); say("Done, Boss. I've forgotten everything.", this::endInteraction); }
                        else { remember(heard, "memory kept"); say("Okay Boss, I'll keep it.", this::endInteraction); }
                    }));
                    return;
                }
                int n;
                try { n = Memory.forget(this, c.target); } catch (Exception e) { n = 0; }
                remember(heard, "forgot " + n + " fact(s)");
                say(n == 0 ? "Boss, I don't have anything saved about " + c.target + "." : "Okay Boss, forgotten.", this::endInteraction);
                return;
            }
            case READ_MEMORY: { remember(heard, "read memory"); say(Memory.speak(this), this::endInteraction); return; }
            case REPEAT:
                remember(heard, "repeat");
                say(lastSpoken.isEmpty() ? "Boss, I haven't said anything yet." : lastSpoken, this::endInteraction);
                return;
            case UNLOCK: { remember(heard, "unlock asked"); unlockByVoice(); return; }
            case SCREENSHOT: case LOCK: {
                if (!WhatsAppSender.running()) { remember(heard, "Jarvis control is off"); say(CONTROL_OFF, this::endInteraction); return; }
                final boolean shot = c.type == VoiceCommand.Type.SCREENSHOT;
                remember(heard, shot ? "screenshot" : "lock");
                // Speak first so the screenshot doesn't catch Jarvis's own notification change.
                say(shot ? "Taking a screenshot, Boss." : "Locking the phone, Boss.", () -> main.postDelayed(() -> {
                    boolean ok = WhatsAppSender.global(shot ? android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT
                            : android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN);
                    if (!ok) remember(heard, "failed: " + (shot ? "screenshot" : "lock"));
                    endInteraction();
                }, 400));
                return;
            }
            case OPEN_APP: {
                AppMatcher.App app = AppMatcher.match(c.target, apps);
                if (app == null && !fromBrain && GeminiClient.hasKey(this) && GeminiClient.online(this)) { brain(heard, guesses, apps); return; }
                if (app == null) { remember(heard, "app not found: " + c.target); say("Boss, I could not find " + c.target + ". That application is not installed.", this::endInteraction); return; }
                Intent launch = getPackageManager().getLaunchIntentForPackage(app.packageName);
                if (launch == null) { remember(heard, app.label + " cannot be opened"); say("Boss, " + app.label + " cannot be opened.", this::endInteraction); return; }
                String said = spokenAppName(heard, c);
                boolean learned = fromBrain && pending.isEmpty() && said != null && AppMatcher.match(said, apps) == null && Learning.learnApp(this, said, app);
                noteOpened(said);
                remember(heard, "opened " + app.label + (learned ? "; learned: " + said + " = " + app.label : ""));
                say("Opening " + app.label + "." + (learned ? " I'll remember that " + said + " means " + app.label + "." : ""), () -> { AppOpener.open(this, launch); endInteraction(); });
                return;
            }
            case REMINDER_PLAN: {
                try {
                    long now = System.currentTimeMillis();
                    long[] next = Reminders.next(c.target, now);
                    org.json.JSONObject r = new org.json.JSONObject().put("id", "voice-" + now).put("text", c.message).put("at", next[0])
                            .put("repeat", Reminders.repeatName(next[1])).put("createdAt", now);
                    boolean exact = AutomationStore.put(this, r);
                    remember(heard, "reminder " + c.target + ": " + c.message);
                    say("Okay Boss, I'll remind you to " + c.message + " " + Reminders.describe(c.target) + "."
                            + (exact ? "" : " It may be a few minutes late until you allow alarms and reminders in Jarvis setup."), this::endInteraction);
                } catch (Exception e) { remember(heard, "reminder not saved: " + e); say("Boss, I couldn't set that reminder.", this::endInteraction); }
                return;
            }
            case REMINDER_LIST: {
                org.json.JSONArray a = AutomationStore.all(this);
                List<org.json.JSONObject> rs = new ArrayList<>();
                for (int i = 0; i < a.length(); i++) { org.json.JSONObject o = a.optJSONObject(i); if (o != null) rs.add(o); }
                rs.sort((x, y) -> Long.compare(x.optLong("at"), y.optLong("at")));
                remember(heard, "listed " + rs.size() + " reminders");
                if (rs.isEmpty()) { say("Boss, you have no reminders. Say: remind me tomorrow at 9 to call Ravi.", this::endInteraction); return; }
                long now = System.currentTimeMillis();
                StringBuilder b = new StringBuilder("Boss, you have ").append(rs.size()).append(rs.size() == 1 ? " reminder. " : " reminders. ");
                for (int i = 0; i < Math.min(5, rs.size()); i++) {
                    org.json.JSONObject o = rs.get(i);
                    String what = DailyBriefing.KIND.equals(o.optString("kind")) ? "Your daily briefing" : cap(o.optString("text"));
                    b.append(what).append(", ").append(Reminders.when(o.optLong("at"), o.optString("repeat"), now)).append(". ");
                }
                if (rs.size() > 5) b.append("And ").append(rs.size() - 5).append(" more.");
                say(b.toString().trim(), this::endInteraction);
                return;
            }
            case REMINDER_DELETE: {
                org.json.JSONArray a = AutomationStore.all(this);
                org.json.JSONObject hit = null;
                for (int i = 0; i < a.length(); i++) { org.json.JSONObject o = a.optJSONObject(i); if (o != null && Reminders.matches(o.optString("text"), c.target)) { hit = o; break; } }
                if (hit == null) { remember(heard, "no reminder " + c.target); say("Boss, I didn't find a reminder about " + c.target + ".", this::endInteraction); return; }
                AutomationStore.remove(this, hit.optString("id"));
                remember(heard, "reminder deleted");
                say("Deleted the reminder to " + hit.optString("text") + ", Boss.", this::endInteraction);
                return;
            }
            case CONVERT: {
                remember(heard, "converted");
                say(Convert.answer(c.target.split("\\|")), this::endInteraction);
                return;
            }
            case DAY_OF: { remember(heard, "day of " + c.message); say(Dates.dayOf(c.target, c.message, System.currentTimeMillis()), this::endInteraction); return; }
            case DAYS_UNTIL: {
                String mmdd = c.target, name = c.message;
                if (mmdd.isEmpty()) { // "amma's birthday": from what Jarvis was told
                    if (phoneLocked()) { say("Boss, please unlock your phone first. I don't do that on the lock screen.", this::endInteraction); return; }
                    String fact = Memory.recall(Memory.all(this), name);
                    mmdd = fact == null ? null : Dates.find(fact);
                    if (mmdd == null) {
                        remember(heard, "no date for " + name);
                        say("Boss, you haven't told me when " + Memory.toYou(name) + " is. Say: remember that, and the date.", this::endInteraction);
                        return;
                    }
                    name = cap(Memory.toYou(name));
                }
                remember(heard, "days until " + name);
                say(Dates.untilSentence(mmdd, name, System.currentTimeMillis()), this::endInteraction);
                return;
            }
            case LIST_ADD: {
                try {
                    java.util.Map<String, List<String>> all = Lists.load(this);
                    List<String> added = Lists.add(all, c.target, Lists.items(c.message));
                    if (added == null) { say("Boss, you already have " + Lists.MAX_LISTS + " lists. Clear one first.", this::endInteraction); return; }
                    Lists.save(this, all);
                    remember(heard, "list " + c.target + " +" + added.size());
                    String name = Lists.spoken(c.target);
                    say(added.isEmpty() ? "Boss, that's already on your " + name + " list."
                            : "Added " + Lists.join(added) + " to your " + name + " list." + (all.get(c.target).size() > added.size() ? " It has " + all.get(c.target).size() + " items now." : ""), this::endInteraction);
                } catch (Exception e) { remember(heard, "list not saved: " + e); say("Boss, I couldn't save that.", this::endInteraction); }
                return;
            }
            case LIST_READ: {
                remember(heard, "read list " + c.target);
                say(Lists.speak(Lists.load(this), c.target), this::endInteraction);
                return;
            }
            case LIST_REMOVE: {
                try {
                    java.util.Map<String, List<String>> all = Lists.load(this);
                    List<String> gone = Lists.remove(all, c.target, Lists.items(c.message));
                    Lists.save(this, all);
                    remember(heard, "list removed " + gone.size());
                    if (gone.isEmpty()) { say("Boss, " + Lists.join(Lists.items(c.message)) + (c.target.isEmpty() ? " isn't on any list." : " isn't on your " + Lists.spoken(c.target) + " list."), this::endInteraction); return; }
                    List<String> names = new ArrayList<>(); String where = "";
                    for (String g : gone) { String[] p = g.split("\\|", 2); names.add(p[1]); where = p[0]; }
                    say("Done, Boss. Removed " + Lists.join(names) + " from your " + Lists.spoken(where) + " list.", this::endInteraction);
                } catch (Exception e) { say("Boss, I couldn't change the list.", this::endInteraction); }
                return;
            }
            case LIST_CLEAR: {
                final java.util.Map<String, List<String>> all = Lists.load(this);
                final String name = Lists.spoken(c.target);
                if (!all.containsKey(c.target)) { remember(heard, "no list " + c.target); say("Boss, your " + name + " list is already empty.", this::endInteraction); return; }
                say("Clear all " + all.get(c.target).size() + " items from your " + name + " list, Boss?", () -> listen(r -> {
                    boolean yes = false; for (String g : r) if (g != null && VoiceCommand.isYes(g)) { yes = true; break; }
                    if (!yes) { remember(heard, "list kept"); say("Okay Boss, I kept it.", this::endInteraction); return; }
                    try { all.remove(c.target); Lists.save(this, all); remember(heard, "list cleared"); say("Cleared your " + name + " list.", this::endInteraction); }
                    catch (Exception e) { say("Boss, I couldn't clear it.", this::endInteraction); }
                }));
                return;
            }
            case RECALL: {
                if (c.target.matches("(?:name|full name)")) { remember(heard, "said user's name"); say("You're " + prefs(this).getString(KEY_NAME, "Boss") + ", Boss.", this::endInteraction); return; }
                String fact = Memory.recall(Memory.all(this), c.target);
                if (fact != null) { remember(heard, "recalled a fact"); say("Boss, you told me: " + Memory.toYou(fact) + ".", this::endInteraction); return; }
                // Not something I was told: Gemini may still know (it also sees the saved facts).
                if (!fromBrain && GeminiClient.hasKey(this) && GeminiClient.online(this)) { brain(heard, guesses, apps); return; }
                remember(heard, "nothing remembered about " + c.target);
                say("Boss, you haven't told me about your " + c.target + " yet. Say: remember that, and the fact.", this::endInteraction);
                return;
            }
            case EXPENSE_ADD: {
                try {
                    Expenses.Entry e = Expenses.add(this, Double.parseDouble(c.target), c.message);
                    remember(heard, "expense " + c.target + " " + e.category);
                    double today = Expenses.total(Expenses.all(this), "today", "", System.currentTimeMillis());
                    say("Noted, Boss: " + Expenses.money(e.amount) + " rupees for " + c.message + "."
                            + (today > e.amount ? " Today's total: " + Expenses.money(today) + " rupees." : ""), this::endInteraction);
                } catch (Exception ex) { remember(heard, "expense not saved: " + ex); say("Boss, I couldn't save that expense.", this::endInteraction); }
                return;
            }
            case EXPENSE_TOTAL: {
                remember(heard, "spending " + c.target + (c.message.isEmpty() ? "" : " " + c.message));
                say(Expenses.summary(Expenses.all(this), c.target, c.message, System.currentTimeMillis()), this::endInteraction);
                return;
            }
            case EXPENSE_UNDO: {
                try {
                    Expenses.Entry gone = Expenses.undo(this);
                    remember(heard, gone == null ? "no expense to delete" : "expense deleted");
                    say(gone == null ? "Boss, there are no expenses to delete." : "Deleted " + Expenses.money(gone.amount) + " rupees for " + gone.note + ".", this::endInteraction);
                } catch (Exception ex) { say("Boss, I couldn't delete it.", this::endInteraction); }
                return;
            }
            case AUTOMATION_SAVE: {
                List<String> steps = java.util.Arrays.asList(c.message.split(" \\| "));
                java.util.Map<String, List<String>> routines = Routines.all(this);
                for (String st : steps)
                    if (st.startsWith("routine:") && !routines.containsKey(AppMatcher.norm(st.substring(8)))) {
                        remember(heard, "automation: no routine " + st.substring(8));
                        say("Boss, you don't have a routine called " + st.substring(8) + ". Make it first: when I say " + st.substring(8) + ", and the steps.", this::endInteraction);
                        return;
                    }
                try {
                    org.json.JSONObject a = Automations.add(this, c.target, steps);
                    if (a == null) { say("Boss, you already have " + Automations.MAX + " automations. Delete one first.", this::endInteraction); return; }
                    remember(heard, "automation saved: " + c.target);
                    String when = Automations.describe(c.target);
                    boolean needsListening = !c.target.startsWith("time:");
                    say("Done, Boss. " + Character.toUpperCase(when.charAt(0)) + when.substring(1) + ", I'll " + Automations.describeSteps(steps) + "."
                            + (needsListening && !isEnabled(this) ? " Keep Hey Jarvis on so I can notice that." : ""), this::endInteraction);
                } catch (Exception e) { remember(heard, "automation not saved: " + e); say("Boss, I couldn't save that automation.", this::endInteraction); }
                return;
            }
            case AUTOMATION_LIST: {
                List<org.json.JSONObject> all = Automations.all(this);
                remember(heard, "listed " + all.size() + " automations");
                if (all.isEmpty()) { say("Boss, you have no automations. Say: every day at 10 PM, turn on do not disturb.", this::endInteraction); return; }
                StringBuilder b = new StringBuilder("Boss, you have ").append(all.size()).append(all.size() == 1 ? " automation. " : " automations. ");
                for (int i = 0; i < Math.min(5, all.size()); i++) {
                    org.json.JSONObject a = all.get(i);
                    String when = Automations.describe(a.optString("trigger"));
                    b.append(Character.toUpperCase(when.charAt(0))).append(when.substring(1)).append(", ").append(Automations.describeSteps(Automations.stepsOf(a))).append(". ");
                }
                say(b.toString().trim(), this::endInteraction);
                return;
            }
            case AUTOMATION_DELETE: {
                List<org.json.JSONObject> all = Automations.all(this);
                int gone = 0;
                for (org.json.JSONObject a : all)
                    if ("all".equals(c.target) || Automations.matches(a.optString("trigger"), Automations.stepsOf(a), c.target)) { Automations.remove(this, a.optString("id")); gone++; if (!"all".equals(c.target)) break; }
                remember(heard, "deleted " + gone + " automations");
                say(gone == 0 ? "Boss, I didn't find an automation about " + c.target + "." : gone == 1 ? "Deleted that automation, Boss." : "Deleted all " + gone + " automations, Boss.", this::endInteraction);
                return;
            }
            case ROUTINE_SAVE: {
                List<String> steps = java.util.Arrays.asList(c.message.split(" \\| "));
                if (!Routines.save(this, c.target, steps)) {
                    remember(heard, "routine not saved: limit");
                    say("Boss, you already have " + Routines.MAX_ROUTINES + " routines. Delete one first.", this::endInteraction);
                    return;
                }
                remember(heard, "routine saved: " + c.target);
                say("Done, Boss. When you say " + c.target + ", I'll " + Routines.describe(steps) + ".", this::endInteraction);
                return;
            }
            case ROUTINE_LIST: {
                String names = Routines.names(this);
                remember(heard, "listed routines");
                say(names.isEmpty() ? "Boss, you have no routines yet. Say: when I say good night, turn on do not disturb and set an alarm for 6 AM."
                        : "Boss, your routines are: " + names + ".", this::endInteraction);
                return;
            }
            case ROUTINE_DELETE: {
                boolean gone = Routines.delete(this, c.target);
                remember(heard, gone ? "routine deleted: " + c.target : "no routine " + c.target);
                say(gone ? "Deleted the " + c.target + " routine, Boss." : "Boss, there's no routine called " + c.target + ".", this::endInteraction);
                return;
            }
            case LEARNED: { remember(heard, "read what was learned"); say(Learning.speak(this), this::endInteraction); return; }
            case RESET_LEARNING: {
                say("Forget everything you taught me, like app names and screen jobs, Boss?", () -> listen(r -> {
                    boolean yes = false; for (String g : r) if (g != null && VoiceCommand.isYes(g)) { yes = true; break; }
                    if (yes) { Learning.clear(this); lastOpenSpoken = ""; remember(heard, "learning cleared"); say("Done, Boss. I've reset what I learned.", this::endInteraction); }
                    else { remember(heard, "learning kept"); say("Okay Boss, I'll keep it.", this::endInteraction); }
                }));
                return;
            }
            case TEACH: { learnAppName(heard, c.target, c.message, apps, false); return; }
            case CORRECT: {
                boolean recent = !lastOpenSpoken.isEmpty() && SystemClock.elapsedRealtime() - lastOpenAt < CORRECTION_MS;
                boolean shortName = c.target.isEmpty() || c.target.split(" ").length <= 3;
                if (!recent || !shortName) {
                    // Not a correction of an app just opened: "I meant ..." is then just the command.
                    VoiceCommand again = c.target.isEmpty() ? null : VoiceCommand.parse(c.target);
                    if (again == null || again.type == VoiceCommand.Type.CORRECT) { remember(heard, "nothing to correct"); say("Boss, I haven't opened an app just now. Say: when I say, a word, open, an app, to teach me.", this::endInteraction); return; }
                    execute(c.target, again, java.util.Collections.singletonList(c.target), apps, fromBrain);
                    return;
                }
                final String said = lastOpenSpoken;
                Learning.forgetApp(this, said);
                if (!c.target.isEmpty()) { learnAppName(heard, said, c.target, apps, true); return; }
                final List<AppMatcher.App> a0 = apps;
                say("Sorry Boss. Which app did you mean?", () -> listen(r -> {
                    String w = r.isEmpty() || r.get(0) == null ? "" : r.get(0).trim();
                    if (w.isEmpty() || VoiceCommand.parse(w).type == VoiceCommand.Type.CANCEL) { remember(heard, "correction cancelled; forgot " + said); say("Okay Boss. I won't guess that one again.", this::endInteraction); return; }
                    learnAppName(heard + " -> " + w, said, w.replaceFirst("(?i)^(?:open|i meant|i mean)\\s+", ""), a0, true);
                }));
                return;
            }
            case SCROLL: {
                boolean down = !"up".equals(c.target);
                if (!WhatsAppSender.running()) { remember(heard, "scroll: Jarvis control is off"); say("Boss, turn on Jarvis control in Jarvis setup so I can scroll.", this::endInteraction); return; }
                boolean ok = WhatsAppSender.scroll(down);
                remember(heard, ok ? "scrolled " + c.target : "could not scroll; screen: " + WhatsAppSender.describeScreen());
                if (ok) endInteraction(); else say("Boss, I can't scroll here.", this::endInteraction);
                return;
            }
            case PLAY_ITEM: {
                if (!WhatsAppSender.running()) { remember(heard, "play: Jarvis control is off"); say("Boss, turn on Jarvis control in Jarvis setup so I can play videos.", this::endInteraction); return; }
                int n = Integer.parseInt(c.target);
                String noun = c.message.isEmpty() ? "one" : c.message;
                String title = noun.matches("one|video|result") ? WhatsAppSender.playVideo(n) : null; // YouTube only
                if (title != null) {
                    remember(heard, "played video " + n + ": " + title);
                    say("Playing " + (title.isEmpty() ? "the video" : title) + ".", this::endInteraction);
                    return;
                }
                if (noun.equals("link")) { // a web link written on screen (in a chat, a page): open it in the browser
                    String link = ScreenControl.linkOn(WhatsAppSender.shownText(), n);
                    if (link != null) {
                        remember(heard, "opened link " + n);
                        AppOpener.open(this, new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        endInteraction();
                        return;
                    }
                }
                // Any other list: the n-th chat, result, product, song, setting...
                String row = WhatsAppSender.nthLabel(n);
                if (row == null) {
                    remember(heard, "no item " + n + "; screen: " + WhatsAppSender.describeScreen());
                    say(n == 1 ? "Boss, I can't see a list on the screen." : "Boss, I can't see " + n + " " + (noun.equals("one") ? "items" : noun + "s") + " here.", this::endInteraction);
                    return;
                }
                Runnable tapIt = () -> {
                    String hit = WhatsAppSender.tapNth(n);
                    remember(heard, hit == null ? "could not tap item " + n : "tapped item " + n + ": " + hit);
                    if (hit == null) say("Boss, I couldn't open it.", this::endInteraction); else endInteraction();
                };
                if (row.length() <= 30 && (ScreenSteps.risky(row) || AgentRules.sensitive(row))) { // a button like Delete or Pay: ask first
                    say("Tap " + row + ", Boss?", () -> listen(r -> {
                        for (String g : r) if (g != null && VoiceCommand.isYes(g)) { tapIt.run(); return; }
                        remember(heard, "not tapped " + row + " (no yes)");
                        say("Okay Boss, not tapped.", this::endInteraction);
                    }));
                    return;
                }
                tapIt.run();
                return;
            }
            case MEDIA: {
                int key = "pause".equals(c.target) ? android.view.KeyEvent.KEYCODE_MEDIA_PAUSE : "next".equals(c.target) ? android.view.KeyEvent.KEYCODE_MEDIA_NEXT
                        : "previous".equals(c.target) ? android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS : "forward".equals(c.target) ? android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD
                        : "rewind".equals(c.target) ? android.view.KeyEvent.KEYCODE_MEDIA_REWIND : android.view.KeyEvent.KEYCODE_MEDIA_PLAY;
                remember(heard, "media " + c.target);
                // After Jarvis finishes speaking, so the video's sound focus is back.
                main.postDelayed(() -> {
                    AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
                    if (am != null) {
                        am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, key));
                        am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, key));
                    }
                }, 300);
                endInteraction();
                return;
            }
            case BACK: case HOME: case RECENTS: case NOTIFICATIONS: {
                if (!WhatsAppSender.running()) { remember(heard, "Jarvis control is off"); say(CONTROL_OFF, this::endInteraction); return; }
                int g = c.type == VoiceCommand.Type.BACK ? android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK
                        : c.type == VoiceCommand.Type.HOME ? android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME
                        : c.type == VoiceCommand.Type.RECENTS ? android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS
                        : android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS;
                boolean ok = WhatsAppSender.global(g);
                remember(heard, ok ? "done: " + c.type : "failed: " + c.type);
                endInteraction();
                return;
            }
            case TAP: {
                if (!WhatsAppSender.running()) { remember(heard, "Jarvis control is off"); say(CONTROL_OFF, this::endInteraction); return; }
                // Send, delete, pay, buy...: ask first and tap only after a spoken yes.
                String seen = WhatsAppSender.peek(c.target);
                if (ScreenSteps.risky(c.target) || AgentRules.sensitive(c.target) || (seen != null && (ScreenSteps.risky(seen) || AgentRules.sensitive(seen)))) {
                    String name = seen != null && !seen.isEmpty() && seen.length() <= 40 ? seen : c.target;
                    say("Tap " + name + ", Boss?", () -> listen(r -> {
                        boolean yes = false;
                        for (String g : r) if (g != null && VoiceCommand.isYes(g)) { yes = true; break; }
                        if (!yes) { remember(heard, "not tapped " + name + " (no yes)"); say("Okay Boss, not tapped.", this::endInteraction); return; }
                        String done = WhatsAppSender.tap(c.target);
                        remember(heard, done == null ? "could not tap " + name : "tapped " + done + " after yes");
                        if (done == null) say("Boss, I can't find " + c.target + " on the screen.", this::endInteraction); else endInteraction();
                    }));
                    return;
                }
                String label = WhatsAppSender.tap(c.target);
                remember(heard, label == null ? "nothing called '" + c.target + "' on screen; screen: " + WhatsAppSender.describeScreen() : "tapped " + label);
                if (label != null) { endInteraction(); return; }
                // Not visible: the screen agent can scroll and look for it.
                if (ScreenAgent.ready(this) && WhatsAppSender.controlRoot() != null) { ScreenAgent.start("find and tap " + c.target, new BusTurn(turn)); ensureMic(); return; }
                say("Boss, I can't find " + c.target + " on the screen.", this::endInteraction);
                return;
            }
            case TYPE: {
                if (!WhatsAppSender.running()) { remember(heard, "Jarvis control is off"); say(CONTROL_OFF, this::endInteraction); return; }
                String words = mine(c.message);
                if (words == null) { sayNotRemembered(c.message); return; }
                String r = WhatsAppSender.type(words);
                remember(heard, "type: " + r);
                switch (r) {
                    case "ok": endInteraction(); break;
                    case "password": say("Boss, I don't type into password boxes.", this::endInteraction); break;
                    case "none": say("Boss, there is no text box on the screen. Say tap search first.", this::endInteraction); break;
                    case "blocked": say("Boss, I don't control this app.", this::endInteraction); break;
                    default: say("Boss, I couldn't type there.", this::endInteraction);
                }
                return;
            }
            case SCREEN_TASK: {
                if (!WhatsAppSender.running()) { remember(heard, "screen job: Jarvis control is off"); say(CONTROL_OFF, this::endInteraction); return; }
                remember(heard, "screen job: " + c.message);
                ScreenAgent.start(c.message, new BusTurn(turn));
                ensureMic(); // "Hey Jarvis" can stop the job
                return;
            }
            case READ_SCREEN: {
                if (!WhatsAppSender.running()) { remember(heard, "Jarvis control is off"); say(CONTROL_OFF, this::endInteraction); return; }
                String seen = WhatsAppSender.readScreen();
                remember(heard, seen == null ? "read: app not allowed" : "read screen");
                say(seen == null ? "Boss, I don't read this app." : seen.isEmpty() ? "Boss, I see no text on the screen." : seen, this::endInteraction);
                return;
            }
            case HELP:
                remember(heard, "help");
                say("Boss, I can open apps, search YouTube or Google, send WhatsApp messages, make phone or WhatsApp calls, set alarms, timers and reminders, "
                        + "take notes, tell the time, battery and weather, navigate, take a photo or screenshot, lock the phone, read notifications and missed calls, give your daily briefing, or brief you every morning by itself if you say brief me every morning at 7, read your calendar, "
                        + "switch Do Not Disturb or silent mode, do maths, and tap, type or scroll on the screen. Tell me to remember things about you. I also learn from my mistakes: if I open the wrong app, say wrong app, or I meant, and the app. "
                        + "You can talk in Telugu and English mixed, like amma ki call cheyyi or time entha. "
                        + "Make your own routines: say, when I say good night, turn on do not disturb and set an alarm for 6 AM. "
                        + "Track spending: say, I spent 200 on lunch, or, how much did I spend this week. "
                        + "Keep lists: say, add milk and eggs to my shopping list. "
                        + "Reminders for any day: say, remind me every day at 8 AM to take medicine. "
                        + "Convert units, like 10 km in miles, and count days, like how many days until Christmas. "
                        + "Control the phone: brightness 50 percent, volume to 30 percent, turn on Bluetooth, auto rotate off. "
                        + "Automate it: every day at 10 PM, turn on do not disturb. Or: when I plug in the charger, set volume to 30 percent. "
                        + "And: stop the alarm, snooze, clear all notifications, close all apps, ring volume 50 percent, select all, copy, paste, or where is my phone. "
                        + "Say do it again, undo that, or turn it off, and I'll know what you mean. "
                        + "On any screen: type hello in the search bar, press enter, scroll to the top, scroll down to Ravi, open the second chat, swipe left, go back twice, read the whole page, type hello and send it, long press a message, double tap, refresh, share this, close this popup, paste it in the search bar, delete the last word, open Ravi's chat, send this screen to Ravi, open the message from Amma, which app is this, skip 10 seconds, what time is it in London, what's the news, find a petrol pump near me, book an Uber to the airport, connect my earbuds, copy the link, summarize this page, or ask what am I looking at. "
                        + "For bigger jobs just say them, like: open Amazon, search shoes and add the first one to cart. "
                        + "To finish setting me up, say: what do you still need. "
                        + "Ask, any messages from Ravi, then say, reply saying I'm coming. Say, silent for 2 hours, and I'll turn the sound back on by myself. "
                        + "Or just ask me anything, and ask follow-up questions without saying Hey Jarvis again.", this::endInteraction);
                return;
            case SET_NAME: {
                if ("city".equals(c.message)) {
                    prefs(this).edit().putString(KEY_CITY, c.target).apply();
                    remember(heard, "city set to " + c.target);
                    say("Okay Boss, I'll use " + c.target + " for the weather.", this::endInteraction);
                    return;
                }
                String nm = c.target.length() > 30 ? c.target.substring(0, 30) : c.target;
                nm = nm.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + nm.substring(1);
                prefs(this).edit().putString(KEY_NAME, nm).apply();
                remember(heard, "name set to " + nm);
                say("Okay, I'll call you " + nm + ".", this::endInteraction);
                return;
            }
            case CHANGE_VOICE: {
                if (!ttsReady || tts == null) { remember(heard, "voice: speech not ready"); endInteraction(); return; }
                List<android.speech.tts.Voice> vs = jarvisVoices();
                if ("default".equals(c.target) || vs.isEmpty()) {
                    prefs(this).edit().remove(KEY_VOICE).apply();
                    tts.setLanguage(new Locale("en", "IN"));
                    remember(heard, "voice reset");
                    say(vs.isEmpty() ? "Boss, this phone has only one voice for Indian English." : "Okay Boss, back to my normal voice.", this::endInteraction);
                    return;
                }
                String cur = prefs(this).getString(KEY_VOICE, "");
                int i = 0;
                for (int k = 0; k < vs.size(); k++) if (vs.get(k).getName().equals(cur)) { i = k + 1; break; }
                android.speech.tts.Voice v = vs.get(i % vs.size());
                tts.setVoice(v);
                prefs(this).edit().putString(KEY_VOICE, v.getName()).apply();
                remember(heard, "voice " + (i % vs.size() + 1) + " of " + vs.size() + ": " + v.getName());
                say("This is voice " + (i % vs.size() + 1) + " of " + vs.size() + ", Boss. Say change your voice again to hear the next one.", this::endInteraction);
                return;
            }
            case SPEECH_SPEED: {
                float r = prefs(this).getFloat(KEY_RATE, 1.0f);
                r = "faster".equals(c.target) ? Math.min(2.0f, r + 0.2f) : "slower".equals(c.target) ? Math.max(0.6f, r - 0.2f) : 1.0f;
                prefs(this).edit().putFloat(KEY_RATE, r).apply();
                remember(heard, "speech rate " + r);
                say("Okay Boss, is this better?", this::endInteraction);
                return;
            }
            case WHATSAPP_CALL:
                if (!fromBrain && unknownPerson(c, guesses)) { brain(heard, guesses, apps); return; }
                whatsappCall(heard, c);
                return;
            case REMINDER: {
                String task = c.message;
                if (c.target.startsWith("+")) {
                    int secs = Integer.parseInt(c.target.substring(1));
                    String len = secs % 3600 == 0 ? secs / 3600 + " hour" + (secs == 3600 ? "" : "s") : secs % 60 == 0 ? secs / 60 + " minute" + (secs == 60 ? "" : "s") : secs + " seconds";
                    remember(heard, "reminder in " + len + ": " + task);
                    say("Okay Boss, I'll remind you to " + task + " in " + len + ".", () -> { AppOpener.open(this, PhoneActions.timer(secs).putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, task)); endInteraction(); });
                } else {
                    String[] hm = c.target.split(":");
                    int h = Integer.parseInt(hm[0]), mi = Integer.parseInt(hm[1]);
                    String when = String.format(java.util.Locale.ENGLISH, "%d:%02d %s", h % 12 == 0 ? 12 : h % 12, mi, h < 12 ? "AM" : "PM");
                    remember(heard, "reminder " + when + ": " + task);
                    say("Okay Boss, I'll remind you to " + task + " at " + when + ".", () -> { AppOpener.open(this, PhoneActions.alarm(h, mi).putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, task)); endInteraction(); });
                }
                return;
            }
            case NOTE:
                try { Notes.add(this, c.message); remember(heard, "note saved"); say("Noted, Boss.", this::endInteraction); }
                catch (Exception e) { remember(heard, "note failed: " + e); say("Boss, I couldn't save the note.", this::endInteraction); }
                return;
            case READ_NOTES: remember(heard, "read notes"); say(Notes.speak(this, 5), this::endInteraction); return;
            case CLEAR_NOTES:
                say("Delete all your notes, Boss?", () -> listen(r -> {
                    boolean yes = false; for (String g : r) if (g != null && VoiceCommand.isYes(g)) { yes = true; break; }
                    if (yes) { Notes.clear(this); remember(heard, "notes deleted"); say("All notes deleted, Boss.", this::endInteraction); }
                    else { remember(heard, "notes kept"); say("Okay Boss, I kept them.", this::endInteraction); }
                }));
                return;
            case NAVIGATE: {
                final String place = c.target;
                remember(heard, "navigate to " + place);
                say("Starting directions to " + place + ".", () -> { AppOpener.open(this, PhoneActions.navigate(place)); endInteraction(); });
                return;
            }
            case WEATHER: {
                if (!GeminiClient.online(this)) { remember(heard, "weather offline"); say("Boss, internet is unavailable. I can still perform offline actions.", this::endInteraction); return; }
                String city = c.target.isEmpty() ? prefs(this).getString(KEY_CITY, "Hyderabad") : c.target;
                remember(heard, "weather " + city);
                updateNotification("Checking the weather…", false);
                final int myTurn = turn;
                new Thread(() -> { String w = Weather.now(city); main.post(() -> { if (mode == Mode.RESPONDING && myTurn == turn) say(w, this::endInteraction); }); }, "jarvis-weather").start();
                return;
            }
            case PHOTO: {
                boolean selfie = "selfie".equals(c.target);
                remember(heard, "photo" + (selfie ? " (selfie)" : ""));
                say(WhatsAppSender.running() ? "Smile, Boss. Three, two, one." : "Opening the camera, Boss.", () -> {
                    AppOpener.open(this, PhoneActions.camera(selfie));
                    // With Jarvis control on, press the shutter once the camera is ready.
                    if (WhatsAppSender.running()) main.postDelayed(() -> {
                        String t = WhatsAppSender.tap("shutter");
                        if (t == null) t = WhatsAppSender.tap("take photo");
                        if (t == null) t = WhatsAppSender.tap("capture");
                        remember(heard, t == null ? "camera opened; shutter not found: " + WhatsAppSender.describeScreen() : "photo taken (" + t + ")");
                    }, 3500);
                    endInteraction();
                });
                return;
            }
            case MESSAGES_FROM: {
                if (!JarvisNotifications.connected()) { remember(heard, "notification access off"); say("Boss, turn on notification reading in Jarvis setup first.", this::endInteraction); return; }
                String r = JarvisNotifications.readFrom(this, c.target, 4);
                remember(heard, "read messages from " + c.target);
                if (r != null && !r.startsWith("Boss, no new messages")) notePerson(c.target);
                say(r == null ? "Boss, I couldn't read notifications." : r, this::endInteraction);
                return;
            }
            case READ_NOTIFICATIONS: {
                if (!JarvisNotifications.connected()) { remember(heard, "notification access off"); say("Boss, turn on notification reading in Jarvis setup first.", this::endInteraction); return; }
                String r = JarvisNotifications.readRecent(this, c.target, 5);
                remember(heard, "read notifications" + (c.target.isEmpty() ? "" : " from " + c.target));
                say(r == null ? "Boss, I couldn't read notifications." : r, this::endInteraction);
                return;
            }
            case TIME: remember(heard, "time"); say(PhoneActions.time(), this::endInteraction); return;
            case INFO: case EMAIL: case MAP_SEARCH: case NEWS: case CAL_ADD: case RIDE: case OPEN_SCREEN: case CONNECT:
                everyday(heard, c);
                return;
            case WORLD_TIME: remember(heard, "time in " + c.target); say(WorldClock.say(c.target, java.time.Instant.now(), java.time.ZoneId.systemDefault()), this::endInteraction); return;
            case DATE: remember(heard, "date"); say(PhoneActions.date(), this::endInteraction); return;
            case BATTERY: remember(heard, "battery"); say(PhoneActions.battery(this), this::endInteraction); return;
            case VOLUME: { String r = PhoneActions.volume(this, c.target); remember(heard, "volume " + c.target); say(r, this::endInteraction); return; }
            case TORCH: { String r = PhoneActions.torch(this, "on".equals(c.target)); remember(heard, r); say(r, this::endInteraction); return; }
            case ALARM: {
                String[] hm = c.target.split(":");
                int h = Integer.parseInt(hm[0]), mi = Integer.parseInt(hm[1]);
                String when = String.format(java.util.Locale.ENGLISH, "%d:%02d %s", h % 12 == 0 ? 12 : h % 12, mi, h < 12 ? "AM" : "PM");
                remember(heard, "alarm " + when);
                say("Alarm set for " + when + ", Boss.", () -> { AppOpener.open(this, PhoneActions.alarm(h, mi)); endInteraction(); });
                return;
            }
            case TIMER: {
                int secs = Integer.parseInt(c.target);
                String len = secs % 3600 == 0 ? secs / 3600 + " hour" + (secs == 3600 ? "" : "s") : secs % 60 == 0 ? secs / 60 + " minute" + (secs == 60 ? "" : "s") : secs + " seconds";
                remember(heard, "timer " + len);
                say("Timer for " + len + ", Boss.", () -> { AppOpener.open(this, PhoneActions.timer(secs)); endInteraction(); });
                return;
            }
            case SETTINGS: {
                final String page = c.target;
                remember(heard, "settings " + page);
                boolean toggle = heard.toLowerCase(java.util.Locale.ROOT).matches(".*\\b(turn|switch)\\b.*");
                say(toggle ? "Boss, Android doesn't let apps switch " + c.target + " by themselves. Opening its settings." : "Opening " + c.target + " settings.",
                        () -> { AppOpener.open(this, PhoneActions.settings(page)); endInteraction(); });
                return;
            }
            case ASK_APP: {
                AppMatcher.App ai = AppMatcher.match(c.target, apps == null ? launcherApps() : apps);
                if (ai == null) { remember(heard, c.target + " not installed"); say("Boss, " + c.target + " is not installed.", this::endInteraction); return; }
                Intent share = PhoneActions.shareText(ai.packageName, c.message);
                if (getPackageManager().resolveActivity(share, 0) == null) { remember(heard, ai.label + " can't take text"); say("Boss, " + ai.label + " doesn't accept questions from other apps.", this::endInteraction); return; }
                remember(heard, "asked " + ai.label + ": " + c.message);
                say("Asking " + ai.label + ".", () -> { AppOpener.open(this, share); endInteraction(); });
                return;
            }
            case CALL_CONTROL: {
                String r = PhoneActions.callControl(this, c.target);
                remember(heard, "call " + c.target + (r == null ? "" : ": " + r));
                if (r == null) endInteraction(); else say(r, this::endInteraction);
                return;
            }
            case CALL:
                if (ScreenControl.shownNumber(c.target)) { // "call this number": the one on screen
                    String n = WhatsAppSender.running() ? ScreenControl.numberOn(WhatsAppSender.shownText()) : null;
                    if (n == null) { remember(heard, "call: no number on screen"); say("Boss, I don't see a phone number on the screen.", this::endInteraction); return; }
                    callNumber(heard, n, n);
                    return;
                }
                if (!fromBrain && unknownPerson(c, guesses)) { brain(heard, guesses, apps); return; }
                callSomeone(heard, c.target);
                return;
            case SEARCH: {
                // "search X" alone searches inside the app on screen (WhatsApp, Instagram, Claude, YouTube, Google...).
                String onScreen = WhatsAppSender.foregroundApp();
                final String fg = getPackageName().equals(onScreen) ? null : onScreen;
                final List<String> g0 = guesses;
                final List<AppMatcher.App> a0 = apps;
                if (c.message.isEmpty()) {
                    final VoiceCommand ask = c;
                    say("What should I search, Boss?", () -> listen(r -> {
                        String q = r.isEmpty() || r.get(0) == null ? "" : r.get(0).trim();
                        if (q.isEmpty() || VoiceCommand.parse(q).type == VoiceCommand.Type.CANCEL) { remember(heard, "search cancelled"); say("Okay Boss.", this::endInteraction); return; }
                        execute(heard + " " + q, VoiceCommand.search(ask.target, q), g0, a0, true);
                    }));
                    return;
                }
                AppMatcher.App app = c.target.isEmpty() ? null : AppMatcher.match(c.target, apps);
                if (!c.target.isEmpty() && app == null && !c.target.matches("(?:google|web|internet)")) {
                    remember(heard, "app not found: " + c.target);
                    say("Boss, I could not find " + c.target + ". That application is not installed.", this::endInteraction);
                    return;
                }
                final String query = c.message;
                // Which app: the one named ("... on WhatsApp"), else the one on screen, else the web.
                String pkg = app != null ? app.packageName : c.target.isEmpty() ? fg : null;
                String where = app != null ? app.label : pkg != null ? appLabel(pkg) : "Google";
                Intent search = Searches.knownApp(pkg) || pkg == null ? Searches.intent(this, pkg, query) : null;
                if (search != null) {
                    remember(heard, "searched " + where + " for: " + query);
                    say("Searching " + query + " on " + where + ".", () -> { AppOpener.open(this, search); endInteraction(); });
                    return;
                }
                if (!WhatsAppSender.running()) {
                    // Without Jarvis control: the app's own Android search, else open the app.
                    Intent std = Searches.intent(this, pkg, query);
                    Intent launch = std != null ? std : getPackageManager().getLaunchIntentForPackage(pkg);
                    remember(heard, std != null ? "searched " + where + " for: " + query : "search in " + where + ": Jarvis control is off");
                    say(std != null ? "Searching " + query + " on " + where + "." : "Boss, turn on Jarvis control in Jarvis setup so I can search inside " + where + ".",
                            () -> { if (launch != null && (std != null || !pkg.equals(fg))) AppOpener.open(this, launch); endInteraction(); });
                    return;
                }
                final String target = pkg;
                Runnable inApp = () -> WhatsAppSender.searchInApp(query, result -> {
                    remember(heard, "search in " + where + " for: " + query + " -> " + result + ("searched".equals(result) || "asked".equals(result) ? "" : "; screen: " + WhatsAppSender.describeScreen()));
                    if ("searched".equals(result) || "asked".equals(result)) { endInteraction(); return; }
                    Intent std = Searches.intent(this, target, query);
                    if (std != null) { AppOpener.open(this, std); endInteraction(); return; }
                    say("Boss, I couldn't find the search in " + where + ".", this::endInteraction);
                });
                if (pkg.equals(fg)) { say("Searching " + query + " in " + where + ".", inApp); return; }
                // Named app that is not on screen: open it, give it time to load, then search inside.
                Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
                if (launch == null) { remember(heard, where + " cannot be opened"); say("Boss, " + where + " cannot be opened.", this::endInteraction); return; }
                say("Opening " + where + " and searching " + query + ".", () -> { AppOpener.open(this, launch); main.postDelayed(inApp, 2500); });
                return;
            }
            case REPLY: {
                String who = recentPerson();
                if (who == null) { remember(heard, "reply: nobody recent"); say("Boss, who should I reply to? Say: reply to Ravi saying, and your message.", this::endInteraction); return; }
                execute(heard, VoiceCommand.message(who, c.message), guesses, apps, true);
                return;
            }
            case SEND_MESSAGE:
                // "tell him I'm coming" right after reading or messaging someone means that person.
                if (c.target.matches("(?:him|her|them)") && recentPerson() != null) { execute(heard, VoiceCommand.message(recentPerson(), c.message), guesses, apps, true); return; }
                if (!fromBrain && unknownPerson(c, guesses)) { brain(heard, guesses, apps); return; }
                notePerson(c.target);
                sendMessage(heard, c, guesses);
                return;
            case END_SESSION:
                remember(heard, "conversation ended");
                session.end();
                pending.clear();
                say("Okay Boss.", this::endInteraction);
                return;
            case STOP_LISTENING:
                remember(heard, "stopped listening");
                session.end();
                prefs(this).edit().putBoolean(KEY_ENABLED, false).apply();
                KeepAlive.cancel(this);
                say("Okay Boss. I have stopped listening.", this::stopSelf);
                return;
            case CANCEL:
                remember(heard, "thanks".equals(c.target) ? "thanked" : "cancelled");
                say("thanks".equals(c.target) ? (turn % 2 == 0 ? "Anytime, Boss." : "You're welcome, Boss.") : "Okay Boss.", this::endInteraction);
                return;
            default: {
                // Just an app name, like "Hotstar".
                for (String g : guesses) {
                    if (g == null || g.trim().isEmpty() || g.trim().split("\\s+").length > 3) continue;
                    AppMatcher.App app = AppMatcher.match(g, apps);
                    Intent launch = app == null ? null : getPackageManager().getLaunchIntentForPackage(app.packageName);
                    if (launch != null) {
                        noteOpened(g);
                        remember(g, "opened " + app.label);
                        say("Opening " + app.label + ".", () -> { AppOpener.open(this, launch); endInteraction(); });
                        return;
                    }
                }
                if (heard.isEmpty()) { remember(heard, "nothing understood"); say("Sorry Boss, I didn't catch that.", this::endInteraction); return; }
                if (fromBrain) { remember(heard, "not understood"); say("Sorry Boss, I didn't understand that.", this::endInteraction); return; }
                brain(heard, guesses, apps);
            }
        }
    }

    /**
     * The "brain": Gemini reads what was said (all recognizer guesses) and picks one of Jarvis's
     * allowed actions, or answers the question. Its choice is checked by VoiceCommand.fromBrain, and
     * risky actions still ask first (calls, messages). Only words and app names are sent, never audio.
     */
    private void brain(String heard, List<String> guesses, List<AppMatcher.App> apps) {
        if (!GeminiClient.hasKey(this)) {
            // No Gemini: a question is still looked up, like a person would.
            if (Everyday.isQuestion(heard) && GeminiClient.online(this) && !phoneLocked()) {
                remember(heard, "looked up on Google (no Gemini key)");
                AppOpener.open(this, new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/search?q=" + android.net.Uri.encode(heard))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                say("Here's what Google says, Boss. Save your Gemini key and I'll answer myself.", this::endInteraction);
                return;
            }
            remember(heard, "not a known command (no Gemini key)"); say("Boss, I didn't understand that. Save your Gemini key in KALKI so I can understand more.", this::endInteraction); return;
        }
        if (!GeminiClient.online(this)) { remember(heard, "not a known command (offline)"); say("Boss, internet is unavailable. I can still perform offline actions.", this::endInteraction); return; }
        updateNotification("Thinking…", false);
        main.removeCallbacks(watchdog);
        main.postDelayed(watchdog, RESPONSE_WATCHDOG_MS + 20000);
        List<String> names = new ArrayList<>();
        String fg = WhatsAppSender.foregroundApp(), onScreen = "";
        for (AppMatcher.App a : apps) {
            if (WhatsAppSender.blocked(a.packageName)) continue; // never tell Gemini which bank or payment apps you use
            names.add(a.label);
            if (a.packageName.equals(fg)) onScreen = a.label;
        }
        final String screenApp = onScreen;
        final List<AppMatcher.App> appList = apps;
        final String name = prefs(this).getString(KEY_NAME, "Boss"), city = prefs(this).getString(KEY_CITY, "Hyderabad");
        final String facts = phoneLocked() ? "" : Memory.forPrompt(this); // personal facts stay out while locked
        final int myTurn = turn;
        VoiceBus.state("Thinking");
        ensureMic(); // "Hey Jarvis" can interrupt while waiting for Gemini
        new Thread(() -> {
            GeminiClient.Brain r = GeminiClient.understand(this, guesses, names, screenApp, name, city, facts);
            String live = null;
            if (r != null && r.actions.isEmpty() && r.live) {
                main.post(() -> updateNotification("Searching the web…", false));
                live = GeminiClient.askLive(this, heard, name, city);
            }
            final String liveAnswer = live;
            main.post(() -> {
                if (mode != Mode.RESPONDING || myTurn != turn) return; // interrupted by a new command
                if (r == null) { remember(heard, "brain unavailable: " + GeminiClient.lastProblem); say(GeminiClient.problemText(), this::endInteraction); return; }
                List<VoiceCommand> steps = new ArrayList<>();
                for (String[] x : r.actions) {
                    VoiceCommand bc = VoiceCommand.fromBrain(x[0], x[1], x[2]);
                    if (bc == null) { remember(heard, "brain gave invalid step " + x[0] + " " + x[1]); continue; }
                    steps.add(bc);
                }
                if (steps.isEmpty()) {
                    String ans = liveAnswer != null ? liveAnswer : r.answer;
                    remember(heard, liveAnswer != null ? "answered (live)" : "answered");
                    GeminiClient.noteSpoken(ans);
                    if (ans.isEmpty()) { say("Sorry Boss, I didn't understand that.", this::endInteraction); return; }
                    say(ans, () -> followUp(appList));
                    return;
                }
                StringBuilder what = new StringBuilder();
                for (VoiceCommand bc : steps) what.append(what.length() > 0 ? ", then " : "").append(bc.type).append(bc.target.isEmpty() ? "" : " " + bc.target);
                remember(heard, "understood as " + what);
                pending.clear();
                for (int i = 1; i < steps.size(); i++) pending.add(steps.get(i));
                pendingHeard = heard; pendingGuesses = guesses;
                execute(heard, steps.get(0), guesses, appList, true);
            });
        }, "jarvis-brain").start();
    }

    /** Steps still to run from a multi-step request ("set an alarm at 6 and turn on the torch"). */
    private final java.util.ArrayDeque<VoiceCommand> pending = new java.util.ArrayDeque<>();
    private String pendingHeard = "";
    private List<String> pendingGuesses = new ArrayList<>();
    private int followUps = 0;

    /** Runs the next queued step, if any. Returns true if one was started. */
    private boolean runPending() {
        if (pending.isEmpty() || mode != Mode.RESPONDING || stopping) { pending.clear(); return false; }
        final VoiceCommand next = pending.poll();
        main.removeCallbacks(watchdog);
        main.postDelayed(watchdog, RESPONSE_WATCHDOG_MS);
        final int myTurn = turn;
        // "open YouTube then scroll down": a step that works on the screen must wait for the opened app,
        // or it scrolls (or taps) the home screen while YouTube is still starting.
        long delay = lastStep == VoiceCommand.Type.OPEN_APP && needsScreen(next.type) ? 3000 : 1200;
        main.postDelayed(() -> { if (mode == Mode.RESPONDING && myTurn == turn) execute(pendingHeard, next, pendingGuesses, null, true); }, delay);
        return true;
    }

    /** The command that ran last (for the wait between steps of a multi-step request). */
    private VoiceCommand.Type lastStep;

    private static boolean needsScreen(VoiceCommand.Type t) {
        switch (t) {
            case SCROLL: case TAP: case TYPE: case PLAY_ITEM: case READ_SCREEN: case SEARCH: case SCREEN_TASK: return true;
            default: return false;
        }
    }

    /**
     * After the brain answers, listen a few seconds more without "Hey Jarvis", so a follow-up question or
     * "and tomorrow?" works like a conversation. Silence ends it quietly. At most 3 follow-ups in a row.
     */
    private void followUp(List<AppMatcher.App> apps) {
        // Conversation mode already listens for the next question without "Hey Jarvis".
        if (session.active(SystemClock.elapsedRealtime())) { followUps = 0; endInteraction(); return; }
        if (followUps >= 3 || stopping || mode != Mode.RESPONDING || !GeminiClient.online(this)) { followUps = 0; endInteraction(); return; }
        followUps++;
        updateNotification("Listening for a follow-up…", false);
        listen(r -> {
            String t = r.isEmpty() || r.get(0) == null ? "" : r.get(0).trim().toLowerCase(Locale.ROOT);
            // "Hey Jarvis" during the follow-up window is a new request, not a question for the brain
            // (on a moto g31 the next "Hey Jarvis" was answered as if it were the follow-up).
            String rest = VoiceCommand.afterWake(t);
            if (rest != null) {
                followUps = 0;
                if (rest.isEmpty()) { beep(); listenForCommand(); return; }
                List<String> again = new ArrayList<>();
                again.add(rest);
                handleCommand(again);
                return;
            }
            if (t.isEmpty() || t.matches("(?:no|nothing|no thanks|no thank you|thanks|thank you|ok|okay|that's all|thats all|done|bye|stop|cancel)(?: jarvis| boss)?")) {
                followUps = 0;
                if (t.startsWith("thank")) say("You're welcome, Boss.", this::endInteraction); else endInteraction();
                return;
            }
            handleCommand(r);
        }, 2, true);
    }

    /**
     * WhatsApp message by voice: finds the contact, asks for the words if missing, reads the
     * message back and asks "Send it, Boss?". Only a spoken yes lets WhatsAppSender tap Send.
     * Without the accessibility switch on, the chat opens with the message typed and the user taps Send.
     */
    private void sendMessage(String heard, VoiceCommand c, List<String> guesses) {
        String pkg = Contacts.whatsappPackage(this);
        if (pkg == null) { remember(heard, "WhatsApp not installed"); say("Boss, WhatsApp is not installed.", this::endInteraction); return; }
        if (!Contacts.allowed(this)) {
            remember(heard, "contacts permission needed");
            say("Boss, please allow contacts in Jarvis setup, then ask me again.", this::endInteraction);
            return;
        }
        List<AppMatcher.App> people = Contacts.withNumbers(this);
        AppMatcher.App who = AppMatcher.matchName(c.target, people);
        VoiceCommand used = c;
        // Another guess of the recognizer may have the name right.
        for (int i = 0; who == null && i < guesses.size(); i++) {
            VoiceCommand gc = VoiceCommand.parse(guesses.get(i));
            if (gc.type == VoiceCommand.Type.SEND_MESSAGE) { who = AppMatcher.matchName(gc.target, people); if (who != null) used = gc; }
        }
        if (who == null) { remember(heard, "contact not found: " + c.target); say("Boss, I couldn't find " + c.target + " in your contacts.", this::endInteraction); return; }
        AppMatcher.App person = who;
        String text = used.message.isEmpty() ? c.message : used.message;
        if (text.isEmpty()) {
            say("What should I say to " + person.label + "?", () -> listen(r -> {
                String words = r.isEmpty() || r.get(0) == null ? "" : r.get(0).trim();
                if (words.isEmpty() || VoiceCommand.isNo(words)) { remember(heard, "cancelled"); say("Okay Boss, not sent.", this::endInteraction); return; }
                confirmAndSend(heard, pkg, person, words);
            }));
            return;
        }
        confirmAndSend(heard, pkg, person, text);
    }

    private void confirmAndSend(String heard, String pkg, AppMatcher.App person, String text) {
        if (!WhatsAppSender.isOn(this)) {
            remember(heard, "WhatsApp chat with " + person.label + ", typed (send switch off)");
            say("Opening WhatsApp chat with " + person.label + ". Please tap send, Boss. To send by voice, turn on Jarvis send in Jarvis setup.",
                    () -> { AppOpener.open(this, Contacts.whatsappChat(pkg, person.packageName, text)); endInteraction(); });
            return;
        }
        say("Message to " + person.label + ": " + text + ". Send it, Boss?", () -> listen(r -> {
            boolean yes = false, no = false;
            for (String g : r) { if (g == null) continue; if (VoiceCommand.isYes(g)) { yes = true; break; } if (VoiceCommand.isNo(g)) no = true; }
            if (!yes) {
                remember(heard, "not sent to " + person.label + (no ? " (you said no)" : " (no yes heard)"));
                say("Okay Boss, not sent.", this::endInteraction);
                return;
            }
            remember(heard, "sending to " + person.label + ": " + text);
            WhatsAppSender.arm(pkg, text);
            AppOpener.open(this, Contacts.whatsappChat(pkg, person.packageName, text));
            endInteraction();
        }));
    }

    static final String KEY_CITY = "home_city";

    /** "send this screen to Ravi": picture first (what you see now), then "yes?", then into Ravi's WhatsApp chat and Send. */
    private void shareScreen(String heard, String who) {
        final int myTurn = turn;
        String pkg = Contacts.whatsappPackage(this);
        AppMatcher.App p = who.isEmpty() || pkg == null || !Contacts.allowed(this) ? null : AppMatcher.matchName(who, Contacts.withNumbers(this));
        if (!who.isEmpty() && p == null) {
            remember(heard, "share screen: no contact " + who);
            say(pkg == null ? "Boss, WhatsApp is not installed." : !Contacts.allowed(this) ? "Boss, please allow contacts in Jarvis setup, then ask me again." : "Boss, I couldn't find " + who + " in your contacts.", this::endInteraction);
            return;
        }
        WhatsAppSender.screenshotFull(jpeg -> {
            if (jpeg == null) { remember(heard, "share screen: no picture (blocked app or password box)"); say("Boss, I can't take a picture of this screen.", this::endInteraction); return; }
            new Thread(() -> {
                android.net.Uri uri = ScreenShare.save(this, jpeg);
                main.post(() -> {
                    if (mode != Mode.RESPONDING || myTurn != turn) return;
                    if (uri == null) { say("Boss, I couldn't save the picture.", this::endInteraction); return; }
                    if (p == null) {
                        remember(heard, "share screen: share sheet");
                        AppOpener.open(this, ScreenShare.chooser(uri));
                        say("Pick where to send it, Boss.", this::endInteraction);
                        return;
                    }
                    say("Send this screen to " + p.label + " on WhatsApp, Boss?", () -> listen(r -> {
                        boolean yes = false;
                        for (String g : r) if (g != null && VoiceCommand.isYes(g)) { yes = true; break; }
                        if (!yes) { remember(heard, "screen not sent to " + p.label); say("Okay Boss, not sent. The picture is in Pictures, KALKI.", this::endInteraction); return; }
                        remember(heard, "sending screen to " + p.label);
                        AppOpener.open(this, ScreenShare.toWhatsApp(pkg, p.packageName, uri));
                        main.postDelayed(() -> {
                            String hit = pkg.equals(WhatsAppSender.foregroundApp()) ? WhatsAppSender.tap("send") : null;
                            remember(heard, hit == null ? "screen: send not tapped" : "screen sent to " + p.label);
                            if (hit == null) say("Tap send, Boss.", this::endInteraction); else endInteraction();
                        }, 3000);
                    }));
                });
            }, "jarvis-share").start();
        });
    }

    /**
     * "open Ravi's chat": a chat app on screen → find Ravi in its list (scrolling) and open it; otherwise the WhatsApp chat
     * with that contact. Groups and people not in contacts work when WhatsApp's chat list is on screen.
     */
    /** hint: what to tap next, said after the chat opens ("Tap the clip, then Location"). */
    private void openChat(String heard, String who, String hint) {
        String fg = WhatsAppSender.foregroundApp();
        boolean otherChatApp = fg != null && fg.matches("org\\.telegram\\.messenger|com\\.google\\.android\\.apps\\.messaging|com\\.instagram\\.android|com\\.facebook\\.orca|com\\.samsung\\.android\\.messaging|com\\.discord|com\\.Slack|com\\.microsoft\\.teams");
        final int myTurn = turn;
        java.util.function.Consumer<String> open = what -> {
            String hit = WhatsAppSender.tap(what);
            remember(heard, hit == null ? "could not open chat " + who : "opened chat " + hit);
            if (hit == null) say("Boss, I couldn't open " + who + "'s chat.", this::endInteraction);
            else if (hint.isEmpty()) endInteraction(); else say(hint, this::endInteraction);
        };
        boolean canLook = WhatsAppSender.running() && WhatsAppSender.controlRoot() != null;
        if (otherChatApp && canLook) { // Telegram, Messages, Instagram...: find the name in the list on screen
            updateNotification("Looking for " + who + "…", false);
            findOnScreen(who, true, true, 0, myTurn, open);
            return;
        }
        String pkg = Contacts.whatsappPackage(this);
        AppMatcher.App p = pkg != null && Contacts.allowed(this) ? AppMatcher.matchName(who, Contacts.withNumbers(this)) : null;
        if (p != null) { // straight into the WhatsApp chat
            remember(heard, "opened WhatsApp chat with " + p.label);
            AppOpener.open(this, Contacts.whatsappChat(pkg, p.packageName, ""));
            if (hint.isEmpty()) endInteraction(); else say(hint, this::endInteraction);
            return;
        }
        if (pkg != null && WhatsAppSender.running()) { // a group, or someone not in contacts: look in WhatsApp's chat list
            remember(heard, "open WhatsApp and look for " + who);
            boolean onList = pkg.equals(fg);
            if (!onList) {
                Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
                if (launch != null) AppOpener.open(this, launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
            updateNotification("Looking for " + who + "…", false);
            main.postDelayed(() -> findOnScreen(who, true, true, 0, myTurn, open), onList ? 0 : 2500);
            return;
        }
        remember(heard, "chat not found: " + who);
        say(pkg == null ? "Boss, WhatsApp is not installed." : !Contacts.allowed(this) ? "Boss, please allow contacts in Jarvis setup, then ask me again." : "Boss, I couldn't find " + who + " in your contacts.", this::endInteraction);
    }

    /** "WhatsApp video call Ravi": confirm by voice, open the chat, Jarvis control taps the call button. */
    private void whatsappCall(String heard, VoiceCommand c) {
        String pkg = Contacts.whatsappPackage(this);
        if (pkg == null) { remember(heard, "WhatsApp not installed"); say("Boss, WhatsApp is not installed.", this::endInteraction); return; }
        if (!Contacts.allowed(this)) { remember(heard, "contacts permission needed"); say("Boss, please allow contacts in Jarvis setup.", this::endInteraction); return; }
        AppMatcher.App p = AppMatcher.matchName(c.target, Contacts.withNumbers(this));
        if (p == null) { remember(heard, "contact not found: " + c.target); say("Boss, I couldn't find " + c.target + " in your contacts.", this::endInteraction); return; }
        boolean video = "video".equals(c.message);
        String kind = video ? "video call" : "voice call";
        say("WhatsApp " + kind + " to " + p.label + ", Boss?", () -> listen(r -> {
            boolean yes = false;
            for (String g : r) if (g != null && (VoiceCommand.isYes(g) || g.trim().toLowerCase(java.util.Locale.ROOT).matches("(?:yes\\s+)?call(?:\\s+(?:him|her|them|now))?"))) { yes = true; break; }
            if (!yes) { remember(heard, "WhatsApp call to " + p.label + " cancelled"); say("Okay Boss, not calling.", this::endInteraction); return; }
            if (!WhatsAppSender.running()) {
                remember(heard, "opened chat with " + p.label + " (Jarvis control off)");
                say("Opening " + p.label + "'s chat. Tap the " + kind + " button, Boss.", () -> { AppOpener.open(this, Contacts.whatsappChat(pkg, p.packageName, "")); endInteraction(); });
                return;
            }
            remember(heard, "WhatsApp " + kind + " to " + p.label);
            WhatsAppSender.armCall(pkg, video);
            AppOpener.open(this, Contacts.whatsappChat(pkg, p.packageName, ""));
            endInteraction();
        }));
    }

    private static final String CONTROL_OFF = "Boss, turn on Jarvis control in Jarvis setup first.";

    /** "call Ravi" or "call 98765 43210": confirms by voice, then calls (or opens the dialer without the permission). */
    private void callSomeone(String heard, String who) {
        String digits = who.replaceAll("[^0-9+]", "");
        String name;
        String number;
        if (digits.replace("+", "").length() >= 3 && who.replaceAll("[0-9+\\s-]", "").isEmpty()) { number = digits; name = who; }
        else {
            if (!Contacts.allowed(this)) { remember(heard, "contacts permission needed"); say("Boss, please allow contacts in Jarvis setup.", this::endInteraction); return; }
            AppMatcher.App p = AppMatcher.matchName(who, Contacts.withNumbers(this));
            if (p == null) { remember(heard, "contact not found: " + who); say("Boss, I couldn't find " + who + " in your contacts.", this::endInteraction); return; }
            name = p.label; number = p.packageName;
        }
        callNumber(heard, name, number);
    }

    /**
     * True when the name isn't a contact or number but the brain could work it out ("my wife", "amma's
     * brother", a misheard name). Only when the brain is available, so offline behaviour is unchanged.
     */
    private boolean unknownPerson(VoiceCommand c, List<String> guesses) {
        String who = c.target;
        if (who == null || who.trim().isEmpty() || !Contacts.allowed(this)) return false;
        if (who.replaceAll("[0-9+\\s-]", "").isEmpty()) return false;
        if (!GeminiClient.hasKey(this) || !GeminiClient.online(this)) return false;
        List<AppMatcher.App> people = Contacts.withNumbers(this);
        if (AppMatcher.matchName(who, people) != null) return false;
        if (guesses != null) for (String g : guesses) {
            VoiceCommand gc = VoiceCommand.parse(g);
            if (gc.type == c.type && !gc.target.isEmpty() && AppMatcher.matchName(gc.target, people) != null) return false;
        }
        return true;
    }

    /** Asks "Call X, Boss?" and calls only after a spoken yes. */
    private void callNumber(String heard, final String label, final String n) {
        say("Call " + label + ", Boss?", () -> listen(r -> {
            boolean yes = false;
            for (String g : r) if (g != null && (VoiceCommand.isYes(g) || g.trim().toLowerCase(java.util.Locale.ROOT).matches("(?:yes\\s+)?call(?:\\s+(?:him|her|them|it|now))?"))) { yes = true; break; }
            if (!yes) { remember(heard, "call to " + label + " cancelled"); say("Okay Boss, not calling.", this::endInteraction); return; }
            boolean direct = PhoneActions.canCall(this);
            remember(heard, (direct ? "calling " : "dialer opened for ") + label);
            AppOpener.open(this, PhoneActions.call(this, n));
            endInteraction();
        }));
    }

    /** Keeps the last 5 commands and what Jarvis did, for the setup report. Words only, never audio. */
    // ---------- learning (see Learning) ----------

    /** How long after opening an app "wrong app" / "I meant X" still corrects it. */
    private static final long CORRECTION_MS = 2 * 60 * 1000L;
    private String lastOpenSpoken = "";
    private long lastOpenAt;

    private void noteOpened(String said) {
        lastOpenSpoken = said == null ? "" : said;
        lastOpenAt = SystemClock.elapsedRealtime();
    }

    /** The app name as the owner said it ("open cloud" -> "cloud", "cloud" -> "cloud"), or null if it was a longer sentence. */
    private static String spokenAppName(String heard, VoiceCommand c) {
        VoiceCommand p = VoiceCommand.parse(heard);
        String said = p.type == VoiceCommand.Type.OPEN_APP ? p.target : p.type == VoiceCommand.Type.UNKNOWN ? p.target : null;
        if (said == null) said = c.target;
        said = Learning.spokenKey(said);
        return said.isEmpty() || said.split(" ").length > 3 ? null : said;
    }

    /** Teaches "said" -> the app named by "appWords", then opens it. */
    private void learnAppName(String heard, String said, String appWords, List<AppMatcher.App> apps, boolean open) {
        String key = Learning.spokenKey(said);
        AppMatcher.App app = AppMatcher.match(appWords, apps);
        if (key.isEmpty() || app == null) { remember(heard, "could not learn: no app " + appWords); say("Boss, I couldn't find " + appWords + ". Please say the app's name as it shows on the phone.", this::endInteraction); return; }
        if (!Learning.learnApp(this, key, app)) { remember(heard, "refused to learn " + app.label); say("Boss, I don't learn shortcuts for money or password apps.", this::endInteraction); return; }
        noteOpened(key);
        remember(heard, "learned: " + key + " = " + app.label);
        Intent launch = open ? getPackageManager().getLaunchIntentForPackage(app.packageName) : null;
        say("Got it, Boss. When you say " + key + ", I'll open " + app.label + ".", () -> { if (launch != null) AppOpener.open(this, launch); endInteraction(); });
    }

    private void remember(String heard, String result) {
        if (heard != null && !heard.isEmpty() && Learning.isMiss(result)) Learning.miss(this, heard);
        SharedPreferences p = prefs(this);
        String line = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT).format(new java.util.Date())
                + " \"" + (heard.isEmpty() ? "(nothing)" : heard) + "\" -> " + result;
        String old = p.getString(KEY_COMMAND_LOG, "");
        String[] lines = old.isEmpty() ? new String[0] : old.split("\n");
        StringBuilder b = new StringBuilder(line);
        for (int i = 0; i < Math.min(4, lines.length); i++) b.append('\n').append(lines[i]);
        p.edit().putString(KEY_LAST_COMMAND, heard).putString(KEY_COMMAND_LOG, b.toString()).apply();
    }

    // ---------- voice unlock ----------

    /** True while listening for the spoken password: the recognizer prefers offline, and the words are never logged. */
    private boolean secretListen;

    /** "Unlock my phone": asks for the password, then types the PIN on the lock screen. See VoiceUnlock. */
    private void unlockByVoice() {
        String m = VoiceUnlock.mode(this);
        if (!PinTyper.locked(this)) { say("Boss, your phone is already unlocked.", this::endInteraction); return; }
        if (VoiceUnlock.MODE_OFF.equals(m)) { say("Boss, voice unlock is off. You can turn it on in Jarvis setup.", this::endInteraction); return; }
        if (!WhatsAppSender.running()) { remember("", "voice unlock: Jarvis control is off"); say(CONTROL_OFF, this::endInteraction); return; }
        if (VoiceUnlock.lockedOut(this)) {
            remember("", "voice unlock: stopped after " + VoiceUnlock.MAX_WRONG + " wrong tries");
            say("Boss, there were too many wrong passwords. Please unlock with your fingerprint or PIN.", this::endInteraction);
            return;
        }
        final boolean sayPin = VoiceUnlock.MODE_SAY_PIN.equals(m);
        say(sayPin ? "Tell me your PIN, Boss." : "What's the password, Boss?", () -> { secretListen = true; listen(r -> onUnlockAnswer(r, sayPin)); });
    }

    private void onUnlockAnswer(List<String> guesses, boolean sayPin) {
        secretListen = false;
        String pin = null;
        if (sayPin) { for (String g : guesses) { pin = VoiceUnlock.digitsFromSpeech(g); if (pin != null) break; } }
        else if (VoiceUnlock.checkSecret(this, guesses)) {
            pin = VoiceUnlock.storedPin(this);
            if (pin == null) { remember("", "voice unlock: saved PIN could not be read"); say("Boss, I couldn't read the saved PIN. Please set voice unlock again in Jarvis setup.", this::endInteraction); return; }
        }
        if (pin == null) { wrongUnlock(sayPin ? "Sorry Boss, I didn't hear a PIN." : "Sorry Boss, that's not the password."); return; }
        remember("", "voice unlock: typing PIN (hidden)");
        main.removeCallbacks(watchdog);
        main.postDelayed(watchdog, RESPONSE_WATCHDOG_MS);
        WhatsAppSender.typeLockScreenPin(pin, r -> main.post(() -> {
            remember("", "voice unlock: " + r);
            switch (r) {
                case PinTyper.OK: say("Unlocked, Boss.", this::endInteraction); break;
                case PinTyper.WRONG: wrongUnlock(sayPin ? "Boss, that PIN didn't work." : "Boss, the saved PIN didn't work. Please set it again in Jarvis setup."); break;
                case PinTyper.NO_PAD: say("Boss, I couldn't find the PIN pad. Voice unlock works only with a number PIN lock.", this::endInteraction); break;
                default: say("Boss, I couldn't type the PIN.", this::endInteraction);
            }
        }));
    }

    private void wrongUnlock(String msg) {
        int left = VoiceUnlock.wrong(this);
        remember("", "voice unlock: wrong (" + left + " tries left)");
        say(left > 0 ? msg : msg + " Voice unlock is paused until you unlock the phone yourself.", this::endInteraction);
    }

    /** Apps with an icon in the app drawer. */
    private boolean phoneLocked() {
        android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        return km != null && km.isKeyguardLocked() && km.isKeyguardSecure();
    }

    private List<AppMatcher.App> launcherApps() { return launcherApps(this); }

    private static List<AppMatcher.App> appCache;
    private static long appCacheAt;
    private static final long APP_CACHE_MS = 2 * 60 * 1000;

    /** Installed apps with a launcher icon. Cached for 2 minutes: reading every label is slow on a busy phone. */
    static synchronized List<AppMatcher.App> launcherApps(Context c) {
        Learning.load(c); // learned app names, before anyone matches a name
        long now = SystemClock.elapsedRealtime();
        if (appCache != null && now - appCacheAt < APP_CACHE_MS) return appCache;
        appCache = java.util.Collections.unmodifiableList(loadLauncherApps(c));
        appCacheAt = now;
        return appCache;
    }

    private static List<AppMatcher.App> loadLauncherApps(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<AppMatcher.App> apps = new ArrayList<>();
        for (ResolveInfo r : pm.queryIntentActivities(i, 0)) {
            if (r.activityInfo == null || !r.activityInfo.enabled) continue;
            CharSequence label = r.loadLabel(pm);
            if (label != null) apps.add(new AppMatcher.App(label.toString(), r.activityInfo.packageName));
        }
        return apps;
    }

    private String appLabel(String pkg) {
        try { return getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)).toString(); }
        catch (Exception e) { return "this app"; }
    }

    private void endInteraction() {
        secretListen = false;
        quietRun = false;
        main.removeCallbacks(watchdog);
        releaseRecognizer();
        afterSpeech = null;
        if (runPending()) return;
        if (commandOnly && !isEnabled(this)) { session.end(); stopSelf(); return; }
        commandOnly = false;
        if (continueConversation()) return;
        sessionListen = false;
        startWaiting();
    }

    // ---------- speaking ----------

    static final String KEY_NAME = "user_name", KEY_RATE = "speech_rate", KEY_VOICE = "tts_voice";

    /** Offline voices installed for Indian English (Google's voices on most phones), in a stable order. */
    private List<android.speech.tts.Voice> jarvisVoices() {
        List<android.speech.tts.Voice> out = new ArrayList<>();
        try {
            for (android.speech.tts.Voice v : tts.getVoices()) {
                Locale l = v.getLocale();
                if (l == null || !"en".equals(l.getLanguage()) || !"IN".equals(l.getCountry())) continue;
                if (v.isNetworkConnectionRequired() || v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
                out.add(v);
            }
        } catch (Exception ignored) { }
        out.sort((a, b) -> a.getName().compareTo(b.getName()));
        return out;
    }

    private void applySavedVoice() {
        String name = prefs(this).getString(KEY_VOICE, "");
        if (name.isEmpty()) return;
        for (android.speech.tts.Voice v : jarvisVoices()) if (v.getName().equals(name)) { try { tts.setVoice(v); } catch (Exception ignored) { } return; }
    }

    /** Last thing Jarvis said, for "repeat that". */
    private String lastSpoken = "";

    private void say(String text, Runnable then) {
        // An automation running while speaking would disturb (silent, in a call, music): do the steps without talking.
        if (quietRun) { afterSpeech = null; if (then != null) main.post(then); return; }
        afterSpeech = then;
        ownSound(60_000); // until speechFinished() (a long answer is cut off by then anyway)
        if (mode == Mode.RESPONDING) { VoiceBus.state("Speaking"); ensureMic(); } // so "Hey Jarvis" can interrupt
        if (text != null && !text.isEmpty() && !text.equals(lastSpoken) && !text.startsWith("Boss, I haven't said")) lastSpoken = text;
        GeminiClient.noteSpoken(text);
        String name = prefs(this).getString(KEY_NAME, "Boss");
        if (text != null && !"Boss".equals(name)) text = text.replace("Boss", name);
        if (text != null && MyVoice.on(this)) {
            // The user's own voice (offline). If it fails, fall back to the phone voice.
            if (tts != null) try { tts.stop(); } catch (Exception ignored) { }
            final String said = text;
            final Runnable then2 = then;
            MyVoice.speak(this, said, prefs(this).getFloat(KEY_RATE, 1.0f), ok -> {
                if (afterSpeech != then2) return; // something newer is being said
                if (ok) speechFinished(); else phoneVoice(said);
            });
            return;
        }
        phoneVoice(text);
    }

    private void phoneVoice(String text) {
        if (!ttsReady || tts == null || text == null) { main.post(this::speechFinished); return; }
        try { tts.setSpeechRate(prefs(this).getFloat(KEY_RATE, 1.0f)); } catch (Exception ignored) { }
        // Long answers are spoken sentence by sentence, so the first words start sooner.
        List<String> parts = SpeechText.parts(text);
        if (parts.isEmpty()) { main.post(this::speechFinished); return; }
        String base = "jarvis-" + SystemClock.elapsedRealtime() + "-";
        speakingId = base + (parts.size() - 1);
        for (int k = 0; k < parts.size(); k++) tts.speak(parts.get(k), k == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, new Bundle(), base + k);
    }

    /** Id of the last part of what Jarvis is saying now; only its end continues the conversation. */
    private volatile String speakingId;

    private void spokenPartDone(String id) {
        if (id == null || !id.equals(speakingId)) return; // a short note, or an older reply that was cut off
        speakingId = null;
        speechFinished();
    }

    /** Until when Jarvis's own sound (speech or beep) may still be in the mic; elapsedRealtime. */
    private volatile long ownSoundUntil;
    private static final float ECHO_THRESHOLD = 0.75f;
    private static final long ECHO_TAIL_MS = 1500;

    private void ownSound(long ms) { long t = SystemClock.elapsedRealtime() + ms; if (ownSoundUntil < t) ownSoundUntil = t; }

    private void speechFinished() {
        ownSoundUntil = SystemClock.elapsedRealtime() + ECHO_TAIL_MS;
        Runnable r = afterSpeech; afterSpeech = null;
        if (r != null) r.run();
    }

    // ---------- notification ----------

    private Notification notification(String text, boolean paused) {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, AssistantSetupActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, WakeWordService.class).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent toggle = PendingIntent.getService(this, 2, new Intent(this, WakeWordService.class).setAction(paused ? ACTION_RESUME : ACTION_PAUSE), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.kalki_logo)
                .setContentTitle(paused ? "Jarvis is paused" : "Jarvis is on")
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true).setCategory(Notification.CATEGORY_SERVICE).setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(null, paused ? "Resume" : "Pause 30 min", toggle).build())
                .addAction(new Notification.Action.Builder(null, "Stop", stop).build()).build();
    }

    private void updateNotification(String text, boolean paused) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null && running) nm.notify(NOTIFICATION_ID, notification(text, paused));
    }

    private void createChannel() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Jarvis microphone", NotificationManager.IMPORTANCE_LOW));
    }

    // ---------- helpers ----------

    private byte[] asset(String name) throws java.io.IOException {
        try (InputStream in = getAssets().open(name); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] b = new byte[65536]; int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
            return out.toByteArray();
        }
    }

    int batteryPercent() {
        BatteryManager bm = (BatteryManager) getSystemService(BATTERY_SERVICE);
        return bm == null ? -1 : bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        // RUNNING_LOW / RUNNING_CRITICAL: the phone is short of memory and other apps get slow.
        if (level == TRIM_MEMORY_RUNNING_LOW || level == TRIM_MEMORY_RUNNING_CRITICAL || level >= TRIM_MEMORY_MODERATE) lowMemory = true;
    }

    @Override public void onDestroy() {
        if (instance == this) instance = null;
        try { AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE); if (am != null) am.unregisterAudioDeviceCallback(headsetCallback); } catch (Exception ignored) { }
        MyVoice.release();
        try { unregisterReceiver(unlockReceiver); } catch (Exception ignored) { }
        try { unregisterReceiver(powerReceiver); } catch (Exception ignored) { }
        stopping = true;
        running = false;
        state = "Off";
        mode = Mode.WAITING;
        main.removeCallbacksAndMessages(null);
        releaseRecognizer();
        Thread t = audioThread; audioThread = null;
        if (t != null) { try { t.join(1500); } catch (InterruptedException ignored) { } }
        if (engine != null) { engine.close(); engine = null; }
        if (tts != null) { tts.stop(); tts.shutdown(); tts = null; }
        if (beeper != null) { try { beeper.release(); } catch (Throwable ignored) { } beeper = null; }
        FastEars.release();
        super.onDestroy();
    }

    /** Some phones kill the service when KALKI is swiped away from recent apps: check again shortly. */
    @Override public void onTaskRemoved(Intent rootIntent) {
        if (isEnabled(this)) KeepAlive.schedule(this, 5000L, "App was closed");
        super.onTaskRemoved(rootIntent);
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
