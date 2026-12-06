package com.growthos.jarvis;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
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
    static final long PAUSE_MS = 30 * 60 * 1000L, COMMAND_TIMEOUT_MS = 12000L, RESPONSE_WATCHDOG_MS = 30000L;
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

    enum Mode { WAITING, RESPONDING, PAUSED }

    final Handler main = new Handler(Looper.getMainLooper());
    volatile Mode mode = Mode.WAITING;
    private static final java.util.concurrent.atomic.AtomicReferenceFieldUpdater<WakeWordService, Mode> MODE =
            java.util.concurrent.atomic.AtomicReferenceFieldUpdater.newUpdater(WakeWordService.class, Mode.class, "mode");
    /** Android said memory is low: let go of the fast-listening model (~100 MB) while waiting; it loads again on the next "Hey Jarvis". */
    private volatile boolean lowMemory;
    volatile boolean stopping;
    private Thread audioThread;
    private WakeWordEngine engine;
    TextToSpeech tts;
    boolean ttsReady;
    SpeechRecognizer recognizer;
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
    volatile boolean micForRecognizer;
    private java.util.function.Consumer<List<String>> fastHandler;
    private int fastAttempt, fastTurn;
    private boolean fastQuiet;
    /** Goes up by one for each new command, so late results of an interrupted one are dropped. */
    int turn;

    // ---------- conversation mode and "Hey Jarvis" inside a sentence ----------
    /** After "Hey Jarvis", commands without the wake word for 10 minutes; "Stop Jarvis" ends it. */
    final ActiveSession session = new ActiveSession(ActiveSession.DEFAULT_WINDOW_MS);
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
    final CommandRunner commands = new CommandRunner(this);
    final OrganizerCommands organizer = new OrganizerCommands(this);
    final PhoneRecognizer phoneRecognizer = new PhoneRecognizer(this);

    final ScreenJobs screens = new ScreenJobs(this);
    final EverydayJobs everydayJobs = new EverydayJobs(this);
    final PeopleActions people = new PeopleActions(this);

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
            // Screen off: conversation mode ends, so a locked phone needs "Hey Jarvis" again for every command.
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) main.post(session::end);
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
        try { registerReceiver(unlockReceiver, new android.content.IntentFilter(Intent.ACTION_USER_PRESENT)); } catch (Exception ex) { ErrorLog.ignored("WakeWordService.onCreate", ex); }
        try {
            android.content.IntentFilter f = new android.content.IntentFilter();
            for (String a : new String[]{android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED, Intent.ACTION_BATTERY_CHANGED, Intent.ACTION_POWER_CONNECTED,
                    Intent.ACTION_POWER_DISCONNECTED, Intent.ACTION_SCREEN_ON, Intent.ACTION_SCREEN_OFF}) f.addAction(a);
            registerReceiver(powerReceiver, f);
        } catch (Exception ex) { ErrorLog.ignored("WakeWordService.onCreate", ex); }
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null) { headsetSince = SystemClock.elapsedRealtime(); am.registerAudioDeviceCallback(headsetCallback, main); }
        } catch (Exception ex) { ErrorLog.ignored("WakeWordService.onCreate", ex); }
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
        try { if (android.media.audiofx.AcousticEchoCanceler.isAvailable()) { aec = android.media.audiofx.AcousticEchoCanceler.create(rec.getAudioSessionId()); if (aec != null) aec.setEnabled(false); } } catch (Throwable ex) { ErrorLog.ignored("WakeWordService.audioLoop", ex); }
        try { if (android.media.audiofx.NoiseSuppressor.isAvailable()) { ns = android.media.audiofx.NoiseSuppressor.create(rec.getAudioSessionId()); if (ns != null) ns.setEnabled(false); } } catch (Throwable ex) { ErrorLog.ignored("WakeWordService.audioLoop", ex); }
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
                    if (aec != null) try { aec.setEnabled(wantFilters); } catch (Throwable ex) { ErrorLog.ignored("WakeWordService.audioLoop", ex); }
                    if (ns != null) try { ns.setEnabled(wantFilters); } catch (Throwable ex) { ErrorLog.ignored("WakeWordService.audioLoop", ex); }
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
                    // Compare-and-set: the main thread may pause or stop Jarvis at this same moment, and that must win.
                    if (MODE.compareAndSet(this, Mode.WAITING, Mode.RESPONDING)) {
                        if (confirmed != null) { asr = confirmed; lastPartial = ""; prerollCount = 0; asrWanted = true; } // already holds the sentence
                        else if (fastOn) { asrWanted = true; primeWithPreroll = true; } // hear the command at once, with the words just before
                        main.post(() -> { if (mode == Mode.RESPONDING && !stopping) onWake(s); });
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
            try { rec.stop(); } catch (Exception ex) { ErrorLog.ignored("WakeWordService.audioLoop", ex); }
            if (aec != null) try { aec.release(); } catch (Throwable ex) { ErrorLog.ignored("WakeWordService.audioLoop", ex); }
            if (ns != null) try { ns.release(); } catch (Throwable ex) { ErrorLog.ignored("WakeWordService.audioLoop", ex); }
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
    void ensureMic() {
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

    final Runnable watchdog = () -> { Log.w(TAG, "response watchdog"); remember("", "stopped waiting after 30 s"); endInteraction(); };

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
        if (tts != null) try { tts.stop(); } catch (Exception ex) { ErrorLog.ignored("WakeWordService.stopTalking", ex); }
        speakingId = null;
        ownSoundUntil = SystemClock.elapsedRealtime() + ECHO_TAIL_MS;
    }

    /** The Turn given to VoiceBus handlers. Everything runs on the main thread and only while this command is current. */
    final class BusTurn implements VoiceBus.Turn {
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
        } catch (Throwable ex) { ErrorLog.ignored("WakeWordService.beep", ex); }
    }

    private void listenForCommand() { listen(this::handleCommand); }

    /** Listens once and passes the recognizer's guesses to the handler. */
    void listen(java.util.function.Consumer<List<String>> handler) { listen(handler, 0, false); }

    void listen(java.util.function.Consumer<List<String>> handler, int attempt) { listen(handler, attempt, false); }

    /**
     * Google's recognizer sometimes ends a new session at once with "no match" when it starts right
     * after Jarvis spoke, or misses a short answer like "yes". Such misses are retried twice.
     */
    /** quiet = a miss ends the conversation silently (used for follow-ups). */
    void listen(java.util.function.Consumer<List<String>> handler, int attempt, boolean quiet) {
        if (fastOn) { listenFast(handler, attempt, quiet); return; }
        listenGoogle(handler, attempt, quiet);
    }

    /** The phone's recognizer (Google app). It needs the microphone, so the audio thread lets go first. */
    private void listenGoogle(java.util.function.Consumer<List<String>> handler, int attempt, boolean quiet) {
        main.removeCallbacks(watchdog);
        main.postDelayed(watchdog, RESPONSE_WATCHDOG_MS);
        micForRecognizer = true;
        final int myTurn = turn;
        whenMicFree(() -> { if (myTurn == turn && mode == Mode.RESPONDING && !stopping) phoneRecognizer.startRecognizer(handler, attempt, quiet); }, 0);
    }



    /** Checks that the recognizer started listening; set for each recognizer started. */
    Runnable notReady = () -> { };
    static final long READY_TIMEOUT_MS = 4000L;

    final Runnable commandTimeout = () -> { if (recognizer != null) { remember("", "no answer from speech recognizer in 12 s"); releaseRecognizer(); endInteraction(); } };


    void releaseRecognizer() {
        main.removeCallbacks(commandTimeout);
        main.removeCallbacks(notReady);
        micForRecognizer = false;
        SpeechRecognizer r = recognizer; recognizer = null;
        if (r != null) { try { r.cancel(); } catch (Exception ex) { ErrorLog.ignored("WakeWordService.releaseRecognizer", ex); } try { r.destroy(); } catch (Exception ex) { ErrorLog.ignored("WakeWordService.releaseRecognizer", ex); } }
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
            if (routine != null && !routine.isEmpty()) { session.touch(SystemClock.elapsedRealtime()); commands.runRoutine(g, routine, guesses); return; }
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
        commands.execute(text, c, guesses, apps, false);
    }

    /** A quiet listen heard nothing: end silently (conversation mode then listens again, slower after many misses). */
    void quietMiss() {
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
        if (inCall((AudioManager) getSystemService(AUDIO_SERVICE)) || phoneLocked()) { session.end(); return false; }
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
    VoiceCommand lastAction;
    String lastActionHeard = "";
    long lastActionAt;
    static final long LAST_ACTION_MS = 15 * 60 * 1000L;

    /** Who "reply" and "tell him" mean: the person Jarvis just read messages from or messaged (10 minutes). */
    private String lastPerson = null;
    private long lastPersonAt = 0;
    private static final long LAST_PERSON_MS = 10 * 60 * 1000L;
    void notePerson(String name) { lastPerson = name; lastPersonAt = SystemClock.elapsedRealtime(); }
    String recentPerson() { return lastPerson != null && SystemClock.elapsedRealtime() - lastPersonAt < LAST_PERSON_MS ? lastPerson : null; }

    static String cap(String w) { return w == null || w.isEmpty() ? "" : Character.toUpperCase(w.charAt(0)) + w.substring(1); }

    // ---------- automations ----------
    boolean quietRun;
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
        commands.execute(said.get(0), steps.get(0), java.util.Collections.singletonList(said.get(0)), null, true);
    }

    /** Steps still to run from a multi-step request ("set an alarm at 6 and turn on the torch"). */
    final java.util.ArrayDeque<VoiceCommand> pending = new java.util.ArrayDeque<>();
    String pendingHeard = "";
    List<String> pendingGuesses = new ArrayList<>();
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
        main.postDelayed(() -> { if (mode == Mode.RESPONDING && myTurn == turn) commands.execute(pendingHeard, next, pendingGuesses, null, true); }, delay);
        return true;
    }

    /** The command that ran last (for the wait between steps of a multi-step request). */
    VoiceCommand.Type lastStep;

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
    void followUp(List<AppMatcher.App> apps) {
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

    static final String KEY_CITY = "home_city";

    static final String CONTROL_OFF = "Boss, turn on Jarvis control in Jarvis setup first.";

    /** Keeps the last 5 commands and what Jarvis did, for the setup report. Words only, never audio. */
    // ---------- learning (see Learning) ----------

    /** How long after opening an app "wrong app" / "I meant X" still corrects it. */
    static final long CORRECTION_MS = 2 * 60 * 1000L;
    String lastOpenSpoken = "";
    long lastOpenAt;

    void noteOpened(String said) {
        lastOpenSpoken = said == null ? "" : said;
        lastOpenAt = SystemClock.elapsedRealtime();
    }

    /** The app name as the owner said it ("open cloud" -> "cloud", "cloud" -> "cloud"), or null if it was a longer sentence. */
    static String spokenAppName(String heard, VoiceCommand c) {
        VoiceCommand p = VoiceCommand.parse(heard);
        String said = p.type == VoiceCommand.Type.OPEN_APP ? p.target : p.type == VoiceCommand.Type.UNKNOWN ? p.target : null;
        if (said == null) said = c.target;
        said = Learning.spokenKey(said);
        return said.isEmpty() || said.split(" ").length > 3 ? null : said;
    }

    /** Teaches "said" -> the app named by "appWords", then opens it. */
    void learnAppName(String heard, String said, String appWords, List<AppMatcher.App> apps, boolean open) {
        String key = Learning.spokenKey(said);
        AppMatcher.App app = AppMatcher.match(appWords, apps);
        if (key.isEmpty() || app == null) { remember(heard, "could not learn: no app " + appWords); say("Boss, I couldn't find " + appWords + ". Please say the app's name as it shows on the phone.", this::endInteraction); return; }
        if (!Learning.learnApp(this, key, app)) { remember(heard, "refused to learn " + app.label); say("Boss, I don't learn shortcuts for money or password apps.", this::endInteraction); return; }
        noteOpened(key);
        remember(heard, "learned: " + key + " = " + app.label);
        Intent launch = open ? getPackageManager().getLaunchIntentForPackage(app.packageName) : null;
        say("Got it, Boss. When you say " + key + ", I'll open " + app.label + ".", () -> { if (launch != null) AppOpener.open(this, launch); endInteraction(); });
    }

    void remember(String heard, String result) {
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
    void unlockByVoice() {
        String m = VoiceUnlock.mode(this);
        if (!PinTyper.locked(this)) { say("Boss, your phone is already unlocked.", this::endInteraction); return; }
        if (VoiceUnlock.MODE_OFF.equals(m)) { say("Boss, voice unlock is off. You can turn it on in Jarvis setup.", this::endInteraction); return; }
        if (!WhatsAppSender.running()) { remember("", "voice unlock: Jarvis control is off"); say(CONTROL_OFF, this::endInteraction); return; }
        if (VoiceUnlock.lockedOut(this)) {
            remember("", "voice unlock: stopped after " + VoiceUnlock.MAX_WRONG + " wrong tries");
            say("Boss, there were too many wrong passwords. Please unlock with your fingerprint or PIN.", this::endInteraction);
            return;
        }
        say("What's the password, Boss?", () -> { secretListen = true; listen(this::onUnlockAnswer); });
    }

    private void onUnlockAnswer(List<String> guesses) {
        secretListen = false;
        String pin = null;
        if (VoiceUnlock.checkSecret(this, guesses)) {
            pin = VoiceUnlock.storedPin(this);
            if (pin == null) { remember("", "voice unlock: saved PIN could not be read"); say("Boss, I couldn't read the saved PIN. Please set voice unlock again in Jarvis setup.", this::endInteraction); return; }
        }
        if (pin == null) { wrongUnlock("Sorry Boss, that's not the password."); return; }
        remember("", "voice unlock: typing PIN (hidden)");
        main.removeCallbacks(watchdog);
        main.postDelayed(watchdog, RESPONSE_WATCHDOG_MS);
        WhatsAppSender.typeLockScreenPin(pin, r -> main.post(() -> {
            remember("", "voice unlock: " + r);
            switch (r) {
                case PinTyper.OK: say("Unlocked, Boss.", this::endInteraction); break;
                case PinTyper.WRONG: wrongUnlock("Boss, the saved PIN didn't work. Please set it again in Jarvis setup."); break;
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
    boolean phoneLocked() {
        android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        return km != null && km.isKeyguardLocked() && km.isKeyguardSecure();
    }

    List<AppMatcher.App> launcherApps() { return launcherApps(this); }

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

    String appLabel(String pkg) {
        try { return getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)).toString(); }
        catch (Exception e) { return "this app"; }
    }

    void endInteraction() {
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
    List<android.speech.tts.Voice> jarvisVoices() {
        List<android.speech.tts.Voice> out = new ArrayList<>();
        try {
            for (android.speech.tts.Voice v : tts.getVoices()) {
                Locale l = v.getLocale();
                if (l == null || !"en".equals(l.getLanguage()) || !"IN".equals(l.getCountry())) continue;
                if (v.isNetworkConnectionRequired() || v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
                out.add(v);
            }
        } catch (Exception ex) { ErrorLog.ignored("WakeWordService.jarvisVoices", ex); }
        out.sort((a, b) -> a.getName().compareTo(b.getName()));
        return out;
    }

    private void applySavedVoice() {
        String name = prefs(this).getString(KEY_VOICE, "");
        if (name.isEmpty()) return;
        for (android.speech.tts.Voice v : jarvisVoices()) if (v.getName().equals(name)) { try { tts.setVoice(v); } catch (Exception ex) { ErrorLog.ignored("WakeWordService.applySavedVoice", ex); } return; }
    }

    /** Last thing Jarvis said, for "repeat that". */
    String lastSpoken = "";

    void say(String text, Runnable then) {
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
            if (tts != null) try { tts.stop(); } catch (Exception ex) { ErrorLog.ignored("WakeWordService.say", ex); }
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
        try { tts.setSpeechRate(prefs(this).getFloat(KEY_RATE, 1.0f)); } catch (Exception ex) { ErrorLog.ignored("WakeWordService.phoneVoice", ex); }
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

    void updateNotification(String text, boolean paused) {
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
        try { AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE); if (am != null) am.unregisterAudioDeviceCallback(headsetCallback); } catch (Exception ex) { ErrorLog.ignored("WakeWordService.onDestroy", ex); }
        MyVoice.release();
        try { unregisterReceiver(unlockReceiver); } catch (Exception ex) { ErrorLog.ignored("WakeWordService.onDestroy", ex); }
        try { unregisterReceiver(powerReceiver); } catch (Exception ex) { ErrorLog.ignored("WakeWordService.onDestroy", ex); }
        stopping = true;
        running = false;
        state = "Off";
        mode = Mode.WAITING;
        main.removeCallbacksAndMessages(null);
        releaseRecognizer();
        Thread t = audioThread; audioThread = null;
        if (t != null) { try { t.join(1500); } catch (InterruptedException ex) { Thread.currentThread().interrupt(); } }
        // Free the native wake and speech engines only once the audio thread has left them; if it is still
        // inside a decode, leave them for the process to reclaim rather than freeing memory in use.
        boolean audioStopped = t == null || !t.isAlive();
        if (!audioStopped) Log.w(TAG, "audio thread still running at shutdown; native engines left for the process to free");
        if (engine != null && audioStopped) { engine.close(); engine = null; }
        if (tts != null) { tts.stop(); tts.shutdown(); tts = null; }
        if (beeper != null) { try { beeper.release(); } catch (Throwable ex) { ErrorLog.ignored("WakeWordService.onDestroy", ex); } beeper = null; }
        if (audioStopped) FastEars.release();
        super.onDestroy();
    }

    /** Some phones kill the service when KALKI is swiped away from recent apps: check again shortly. */
    @Override public void onTaskRemoved(Intent rootIntent) {
        if (isEnabled(this)) KeepAlive.schedule(this, 5000L, "App was closed");
        super.onTaskRemoved(rootIntent);
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
