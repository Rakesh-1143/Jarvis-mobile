package com.growthos.jarvis;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationManager;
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
    static final String CHANNEL = "jarvis_wake_word";
    private static final int NOTIFICATION_ID = 812;
    static final long PAUSE_MS = 30 * 60 * 1000L, COMMAND_TIMEOUT_MS = 12000L, RESPONSE_WATCHDOG_MS = 30000L;

    /** Read by the setup screen. */
    static volatile boolean running;
    private static volatile WakeWordService instance;

    /** Speaks a short note (for example "Message sent") if Jarvis is running. */
    static void announce(String text) {
        WakeWordService w = instance;
        if (w == null) return;
        w.main.post(() -> { if (w.ttsReady && w.tts != null && w.mode != Mode.RESPONDING) w.tts.speak(text, TextToSpeech.QUEUE_ADD, new Bundle(), "jarvis-note"); });
    }
    /** True while the user is talking with Jarvis (a scheduled message waits for that to finish). */
    static boolean talking() { WakeWordService w = instance; return w != null && running && w.mode == Mode.RESPONDING; }
    static volatile String state = "Off";
    /** Live values for the setup screen (same process; nothing is stored). */
    static volatile float liveDb = -120f, liveScore, bestScore, liveMatch, bestMatch;
    static volatile long bestScoreAt;
    static volatile String engineInfo = "";

    enum Mode { WAITING, RESPONDING, PAUSED }

    final Handler main = new Handler(Looper.getMainLooper());
    volatile Mode mode = Mode.WAITING;
    static final java.util.concurrent.atomic.AtomicReferenceFieldUpdater<WakeWordService, Mode> MODE =
            java.util.concurrent.atomic.AtomicReferenceFieldUpdater.newUpdater(WakeWordService.class, Mode.class, "mode");
    /** Android said memory is low: let go of the fast-listening model (~100 MB) while waiting; it loads again on the next "Hey Jarvis". */
    private volatile boolean lowMemory;
    private static final long LOW_MEMORY_MS = 5 * 60 * 1000L;
    private final Runnable memoryRecovered = () -> {
        lowMemory = false;
        if (!this.stopping && FastEars.on(this) && !FastEars.loaded()) FastEars.warmUp(this);
    };
    volatile boolean stopping;
    private Thread audioThread;
    private WakeWordEngine engine;
    TextToSpeech tts;
    boolean ttsReady;
    SpeechRecognizer recognizer;
    Runnable afterSpeech;
    boolean commandOnly;

    // ---------- real-time voice (fast listening + interrupt) ----------
    static final String KEY_BARGE = "barge_in";
    /** Fast listening model is ready (refreshed when waiting starts). */
    volatile boolean fastOn;
    /** Saying "Hey Jarvis" while Jarvis talks or thinks stops it and takes a new command. */
    private volatile boolean bargeOn = true;
    /** Voice ID: the owner's voiceprints when it is set up and on, else null (then every voice counts). */
    volatile SpeakerCheck.Profile owner;
    /** Noisy place mode: noise filter always on, and only a voice clearly louder than the room wakes Jarvis. */
    volatile boolean noisyOn;
    /** The audio thread should start a fast listening session now. */
    volatile boolean asrWanted;
    /** The phone's (Google) recognizer needs the microphone: the audio thread lets go of it. */
    volatile boolean micForRecognizer;
    java.util.function.Consumer<List<String>> fastHandler;
    int fastAttempt, fastTurn;
    boolean fastQuiet;
    /** Goes up by one for each new command, so late results of an interrupted one are dropped. */
    int turn;

    // ---------- conversation mode and "Hey Jarvis" inside a sentence ----------
    /** After "Hey Jarvis", commands without the wake word for 10 minutes; "Stop Jarvis" ends it. */
    final ActiveSession session = new ActiveSession(ActiveSession.DEFAULT_WINDOW_MS);
    /** The current command was heard in conversation mode (no wake word was said for it). */
    boolean sessionListen;
    /** The current command follows a half-confirmed wake (see onWake). */
    boolean softWake;
    /** After a soft wake: whether the first guess had the (possibly misheard) name to remove. */
    boolean softWakeHadName;
    /** Wait before the next conversation-mode listen (longer after many misses in a row). */
    long nextSessionDelay = 150;
    /** The audio thread feeds its last seconds of sound into the next fast-listening session ("open YouTube hey Jarvis"). */
    volatile boolean primeWithPreroll;
    static final String KEY_AUTO_FAST = FastEars.KEY_AUTO;
    android.media.ToneGenerator beeper;
    final TtsVoices voices = new TtsVoices(this);

    final VoiceUnlockFlow unlock = new VoiceUnlockFlow(this);
    final AutomationRunner automations = new AutomationRunner(this);

    final CommandRunner commands = new CommandRunner(this);
    final OrganizerCommands organizer = new OrganizerCommands(this);
    final PhoneRecognizer phoneRecognizer = new PhoneRecognizer(this);

    final ScreenJobs screens = new ScreenJobs(this);
    final EverydayJobs everydayJobs = new EverydayJobs(this);
    final PhoneJobActions phoneJobs = new PhoneJobActions(this);
    final PeopleActions people = new PeopleActions(this);
    final ScheduledMessageCommands later = new ScheduledMessageCommands(this);
    final MailJobs mail = new MailJobs(this);
    final ListenTurns ears = new ListenTurns(this);
    final Conversation talk = new Conversation(this);
    final LessonCommands lessons = new LessonCommands(this);
    final PowerWatch power = new PowerWatch(this);
    final ServiceNotice notices = new ServiceNotice(this);
    final Speech speech = new Speech(this);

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
    boolean powerHold;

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
            main.post(power::checkPower);
        }
    };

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
        // A scheduled WhatsApp message Android interrupted (the app was killed mid-countdown): carry on with it now,
        // not only after a reboot or when Jarvis control reconnects (it may be off).
        try { ScheduledSender.resume(this); } catch (Exception ex) { ErrorLog.ignored("WakeWordService.resume", ex); }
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
        notices.createChannel();
        if (!goForeground(notices.notification("Starting…", false))) {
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
            voices.applySavedVoice();
            tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { }
                @Override public void onDone(String id) { main.post(() -> speech.spokenPartDone(id)); }
                @Override public void onError(String id) { main.post(() -> speech.spokenPartDone(id)); }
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
            if (a != null) automations.runAutomationNow(a, 0); else if (commandOnly) stopSelf();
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

    void startWaiting() {
        sound.duck(false);
        pending.clear();
        asrWanted = false;
        primeWithPreroll = false;
        fastHandler = null;
        micForRecognizer = false;
        refreshVoiceSettings();
        FastEars.autoDownload(this, () -> main.post(() -> { if (!stopping) refreshVoiceSettings(); }));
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
        String why = power.powerReason();
        if (why != null) { mode = Mode.WAITING; power.checkPower(); return; }
        powerHold = false;
        state = "Listening for \"" + prefs(this).getString(KEY_PHRASE, "Hey Jarvis") + "\"";
        updateNotification("Say \"" + prefs(this).getString(KEY_PHRASE, "Hey Jarvis") + "\". Audio stays on this phone.", false);
        audioRetryPending = false;
        if (audioThread != null && audioThread.isAlive()) return; // if it is on its way out, restartAudioIfNeeded starts a new one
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
        AudioFilters filters = new AudioFilters(rec.getAudioSessionId());
        FastEars.Session asr = null;
        String lastPartial = "";
        // The command's own sound, for the voice ID check (only while voice ID is on). At most 10 s.
        short[] cmd = new short[FastEars.SAMPLE_RATE * 10];
        int cmdLen = 0;
        long callChecks = 0, soundChecks = 0;
        boolean musicOn = false;
        int audioMode = ListenPolicy.MODE_NORMAL;
        sound.resetSilenced();
        Preroll preroll = new Preroll(WakeWordEngine.CHUNK);
        float threshold = prefs(this).getFloat(KEY_THRESHOLD, WakeGate.DEFAULT_THRESHOLD);
        // Personal check from "Train my voice" (if done). Sensitivity loosens or tightens it.
        TemplateMatcher personal = TemplateMatcher.load(TemplateMatcher.file(this));
        float personalLimit = personal == null ? 0f : WakeGate.personalLimit(personal.threshold, threshold);
        int span = personal == null ? 0 : personal.span();
        // The built-in model only knows "Hey Jarvis"; for another trained phrase only the personal check is used.
        WakeGate gate = new WakeGate(threshold, AppMatcher.norm(prefs(this).getString(KEY_PHRASE, "Hey Jarvis")).replace(" ", "").equals("heyjarvis"));
        short[] chunk = new short[WakeWordEngine.CHUNK];
        long cpuNanos = 0, chunks = 0;
        stats.reset(); engine.takeTimes();
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        try {
            rec.startRecording();
            while (micWanted() || asr != null) {
                int n = rec.read(chunk, 0, chunk.length, AudioRecord.READ_BLOCKING);
                if (n < 0) { retryLater("Microphone stopped (" + n + "). Trying again."); return; }
                if (n != chunk.length) continue;
                if (asr == null) preroll.add(chunk); // the last ~3 s, for words said just before "Hey Jarvis"
                // Free the big model on this thread, the only one that uses it, and only while no command is being heard.
                if (lowMemory && asr == null && !asrWanted && mode == Mode.WAITING && FastEars.loaded()) { FastEars.release(); Log.i(TAG, "low memory: fast listening model released"); }
                if (++soundChecks % 12 == 0) { // about once a second: what else is making sound or using the mic
                    audioMode = am == null ? ListenPolicy.MODE_NORMAL : am.getMode();
                    musicOn = am != null && am.isMusicActive();
                    sound.noteSilenced(rec);
                }
                filters.set(ListenPolicy.filters(mode == Mode.RESPONDING, musicOn, audioMode, noisyOn));
                // ----- fast listening: words appear while you speak; ends after a short pause -----
                if (asr == null && asrWanted && !stopping && mode == Mode.RESPONDING) {
                    com.k2fsa.sherpa.onnx.OnlineRecognizer r = FastEars.recognizer(this);
                    if (r == null) { asrWanted = false; main.post(ears::fastFailed); continue; }
                    asr = new FastEars.Session(r);
                    lastPartial = "";
                    cmdLen = 0;
                    if (primeWithPreroll) {
                        // The newest chunk is already part of the pre-roll, so it is not fed twice.
                        preroll.replay(asr::prime);
                        primeWithPreroll = false;
                        preroll.clear();
                        continue;
                    }
                }
                if (asr != null) {
                    boolean end = asr.feed(chunk);
                    if (owner != null && cmdLen + chunk.length <= cmd.length) { System.arraycopy(chunk, 0, cmd, cmdLen, chunk.length); cmdLen += chunk.length; }
                    String words = asr.text();
                    if (!words.equals(lastPartial)) { lastPartial = words; final String w = words; main.post(() -> ears.fastPartial(w)); }
                    boolean cancelled = !asrWanted || stopping || mode != Mode.RESPONDING;
                    if (end || cancelled || asr.millis() > 18000) {
                        asr.close();
                        asr = null;
                        asrWanted = false;
                        preroll.clear(); // that sound was used; never prime a later command with it
                        engine.reset(); // forget the old "Hey Jarvis" so it doesn't fire again
                        gate.quietFrom(SystemClock.elapsedRealtime());
                        if (!cancelled) {
                            // Voice ID: was this command the owner's? (NaN = not checked: voice ID off, or too little sound.)
                            SpeakerCheck.Profile p = owner;
                            final float need = p == null ? 0f : OwnerVoice.needed(p, cmd, cmdLen, engine.backgroundDb());
                            final float voice = p != null && !words.isEmpty() ? OwnerVoice.score(this, p, cmd, cmdLen, need) : Float.NaN;
                            final String w = words;
                            main.post(() -> ears.fastResult(w, voice, need));
                        }
                        cmdLen = 0;
                    }
                    continue;
                }
                // In a call only Jarvis control (accessibility) still gets sound from the mic; without it, let go.
                if (mode == Mode.RESPONDING && ++callChecks % 12 == 0 && !ListenPolicy.micHears(audioMode, WhatsAppSender.running())) break;
                long t0 = SystemClock.elapsedRealtimeNanos();
                float score = engine.process(chunk);
                liveDb = engine.lastRms <= 1f ? -90f : (float) (20 * Math.log10(engine.lastRms / 32768.0));
                liveScore = score;
                long t1 = SystemClock.elapsedRealtimeNanos();
                float match = personal != null && !engine.lastSkipped ? WakeGate.match(personal.distance(engine.lastFrames(span)), personalLimit) : 0f;
                liveMatch = match;
                long t2 = SystemClock.elapsedRealtimeNanos();
                cpuNanos += t2 - t0;
                stats.record(t1 - t0, t2 - t1, engine.lastSkipped, liveDb);
                if (++chunks % MinuteStats.CHUNKS_PER_MINUTE == 0) { // about once a minute
                    prefs(this).edit().putFloat(KEY_CPU, cpuNanos / 1e6f / chunks).apply();
                    engineInfo = engine.backend + String.format(Locale.US, " · %.0f%% silence skipped", engine.skippedShare() * 100);
                    Log.i(TAG, stats.line(engine.takeTimes(), engine.backgroundDb()));
                    stats.reset();
                }
                long now = SystemClock.elapsedRealtime();
                if (now - bestScoreAt > 10000) { bestScore = 0; bestMatch = 0; bestScoreAt = now; }
                bestScore = Math.max(bestScore, score);
                bestMatch = Math.max(bestMatch, match);
                boolean echo = now < ownSoundUntil; // Jarvis's own voice may still be in the mic
                WakeGate.Verdict verdict = gate.judge(score, match, echo, now, fastOn && mode == Mode.WAITING && FastEars.loaded());
                FastEars.Session confirmed = null;
                if (verdict == WakeGate.Verdict.CHECK) {
                    // Two-stage wake: a soft score is checked by the speech engine on the last ~3 s of sound.
                    confirmed = confirmWake(preroll, score);
                    if (confirmed == null) continue;
                    gate.confirmed(now);
                } else if (verdict != WakeGate.Verdict.WAKE) continue;
                // Voice ID and noisy place mode: "Hey Jarvis" from someone else, or from across a loud room, is ignored.
                // Voice ID and noisy place mode: "Hey Jarvis" from someone else, or from across a loud room, is ignored.
                String turnedAway = owner == null && !noisyOn ? null : OwnerVoice.wakeGate(this, owner, noisyOn, preroll.tail(OwnerVoice.WAKE_CHECK_CHUNKS), engine.backgroundDb());
                ListenPolicy.WakeAction action = ListenPolicy.afterVoiceCheck(turnedAway == null, mode == Mode.RESPONDING && (speakingId != null || echo), bargeOn);
                if (action != ListenPolicy.WakeAction.WAKE) {
                    Log.i(TAG, (action == ListenPolicy.WakeAction.HUSH ? "wake over Jarvis's voice, unverified: only stopping the talk: " : "wake ignored: ") + turnedAway);
                    gate.quietFrom(now);
                    engine.reset();
                    if (confirmed != null) confirmed.close();
                    if (action == ListenPolicy.WakeAction.HUSH) main.post(this::hush);
                    continue;
                }
                Log.i(TAG, String.format(Locale.US, "wake: model score %.2f, voice match %.2f, loudness %.0f dBFS", score, match, liveDb));
                score = Math.max(score, Math.min(1f, match));
                if (ListenPolicy.mayWake(audioMode, WhatsAppSender.running())) {
                    final float s = score;
                    // Compare-and-set: the main thread may pause or stop Jarvis at this same moment, and that must win.
                    if (MODE.compareAndSet(this, Mode.WAITING, Mode.RESPONDING)) {
                        if (confirmed != null) { asr = confirmed; lastPartial = ""; preroll.clear(); asrWanted = true; } // already holds the sentence
                        else if (fastOn) { asrWanted = true; primeWithPreroll = true; } // hear the command at once, with the words just before
                        final boolean soft = confirmed != null; // only half-confirmed: the speech engine heard something like the name
                        main.post(() -> { if (mode == Mode.RESPONDING && !stopping) onWake(s, soft); });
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
            if (asr != null) { asr.close(); asrWanted = false; main.post(ears::fastFailed); }
            try { rec.stop(); } catch (Exception ex) { ErrorLog.ignored("WakeWordService.audioLoop", ex); }
            filters.release();
            rec.release();
            // Someone may have asked for the microphone while this thread was on its way out (and seen it still alive).
            final Thread me = Thread.currentThread();
            main.post(() -> restartAudioIfNeeded(me, 0));
        }
    }

    /** Set when the audio thread ended because of an error; startWaiting clears it. */
    private volatile boolean audioRetryPending;

    /** Once the old audio thread has really ended, starts a new one if Jarvis should still be listening. */
    private void restartAudioIfNeeded(Thread old, int tries) {
        if (stopping || audioThread != old || audioRetryPending) return; // stopped, a newer thread runs, or a timed retry is set
        if (!ListenPolicy.micHears(audioMode(), WhatsAppSender.running())) return; // the thread left the mic for a call on purpose
        if (old.isAlive() && tries < 40) { main.postDelayed(() -> restartAudioIfNeeded(old, tries + 1), 25); return; }
        if (mode == Mode.WAITING && power.powerReason() == null) {
            audioThread = new Thread(this::audioLoop, "jarvis-wake");
            audioThread.setPriority(Thread.NORM_PRIORITY - 1);
            audioThread.start();
        } else ensureMic();
    }

    /**
     * Second stage of the wake: runs the speech engine over the last ~3 s and keeps the session only if it heard
     * something like "Jarvis". Takes about 0.2-0.5 s on a mid-range phone; the mic buffer holds 3.2 s, so no sound
     * is lost meanwhile. Audio thread only.
     */
    private FastEars.Session confirmWake(Preroll preroll, float score) {
        com.k2fsa.sherpa.onnx.OnlineRecognizer r = FastEars.recognizer(this);
        if (r == null || preroll.count() == 0) return null;
        FastEars.Session v = new FastEars.Session(r);
        preroll.replay(v::prime);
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
    void whenMicFree(Runnable r, int tries) {
        Thread t = audioThread;
        if (t == null || !t.isAlive() || tries > 40) { r.run(); return; }
        main.postDelayed(() -> whenMicFree(r, tries + 1), 25);
    }

    private void refreshVoiceSettings() {
        fastOn = FastEars.on(this);
        if (fastOn && !FastEars.loaded() && !lowMemory) FastEars.warmUp(this);
        bargeOn = prefs(this).getBoolean(KEY_BARGE, true);
        noisyOn = OwnerVoice.noisy(this);
        owner = OwnerVoice.profile(this);
        if (owner != null && !lowMemory) OwnerVoice.warmUp(this);
    }

    /** Battery and loudness numbers, logged once a minute. Audio thread only. */
    private final MinuteStats stats = new MinuteStats();

    private int retries;
    private void retryLater(String why) {
        audioRetryPending = true; // the audio thread is ending because of an error: don't restart it at once
        main.post(() -> {
            if (stopping) return;
            if (mode == Mode.RESPONDING) {
                // Mid-conversation: don't restart waiting now; the phone recognizer can still listen.
                if (asrWanted) { asrWanted = false; ears.fastFailed(); }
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

    int audioMode() { return PhoneSound.mode(this); }
    final PhoneSound sound = new PhoneSound(this);

    static WakeWordService running() { return instance; }
    /** Starts a turn that Jarvis begins itself (an incoming call), like "Hey Jarvis" does. False when busy. */
    boolean startOwnTurn(String what) {
        if (stopping || mode != Mode.WAITING) return false;
        mode = Mode.RESPONDING; state = what; retries = 0; followUps = 0; sessionListen = false;
        pending.clear(); turn++;
        main.removeCallbacks(watchdog); main.postDelayed(watchdog, RESPONSE_WATCHDOG_MS);
        refreshVoiceSettings();
        return true;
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
    private void onWake(float score) { onWake(score, false); }

    /**
     * soft: the wake model was unsure and the speech engine confirmed it. Then conversation mode starts only once a
     * real command is heard, so a name on the TV ("Travis ...") can't open 10 minutes of listening.
     */
    private void onWake(float score, boolean soft) {
        mode = Mode.RESPONDING;
        state = "Listening to your command";
        retries = 0;
        followUps = 0;
        sessionListen = false;
        softWake = soft;
        softWakeHadName = false;
        if (soft) session.end();
        else session.start(SystemClock.elapsedRealtime()); // conversation mode: 10 minutes without the wake word
        pending.clear();
        if (score >= 0) prefs(this).edit().putLong(KEY_LAST_WAKE, System.currentTimeMillis()).putFloat(KEY_LAST_SCORE, score).apply();
        updateNotification("Listening to your command…", false);
        sound.duck(true);
        turn++;
        main.removeCallbacks(watchdog);
        main.postDelayed(watchdog, RESPONSE_WATCHDOG_MS);
        refreshVoiceSettings();
        Speed.warmUp(this); // while the user speaks: app list, AI key and the AI's connection get ready on a background thread
        if (fastOn) { ears.listenFast(talk::handleCommand, 0, false); return; } // a short beep instead of "Yes Boss?"
        // A short beep, then listen at once. Saying "Yes Boss?" first kept the mic closed for ~3.6 s on a moto g31
        // (cold text-to-speech), so "Hey Jarvis, what time is it" said in one breath was lost.
        ears.beep();
        listenForCommand();
    }

    /** "Hey Jarvis" while Jarvis is talking or thinking: stop at once and take the new command. */
    private void bargeIn(float score) {
        if (mode != Mode.RESPONDING || stopping) return;
        remember("", "interrupted by \"Hey Jarvis\"");
        speech.stopTalking();
        onWake(score);
    }

    /**
     * "Hey Jarvis" over Jarvis's own voice that voice ID couldn't confirm: stop talking, take no command.
     * The owner says "Hey Jarvis" again (now checked properly) to give one.
     */
    private void hush() {
        if (mode != Mode.RESPONDING || stopping) return;
        remember("", "stopped talking: \"Hey Jarvis\" over my voice couldn't be checked as yours; say it again for a command");
        speech.stopTalking();
        turn++;
        endInteraction();
    }

    /** Used by VoiceBus.interrupt(). */
    static void interruptNow() {
        WakeWordService w = instance;
        if (w == null) return;
        w.main.post(() -> { if (w.mode == Mode.RESPONDING) { w.remember("", "interrupted"); w.speech.stopTalking(); w.turn++; w.endInteraction(); } });
    }

    // ---------- fast listening (on-phone, real-time) ----------

    private void listenForCommand() { listen(talk::handleCommand); }

    /** Listens once and passes the recognizer's guesses to the handler. */
    void listen(java.util.function.Consumer<List<String>> handler) { listen(handler, 0, false); }

    void listen(java.util.function.Consumer<List<String>> handler, int attempt) { listen(handler, attempt, false); }

    /**
     * Google's recognizer sometimes ends a new session at once with "no match" when it starts right
     * after Jarvis spoke, or misses a short answer like "yes". Such misses are retried twice.
     */
    /** quiet = a miss ends the conversation silently (used for follow-ups). */
    void listen(java.util.function.Consumer<List<String>> handler, int attempt, boolean quiet) {
        if (fastOn) { ears.listenFast(handler, attempt, quiet); return; }
        if (!ListenPolicy.phoneRecognizerHears(audioMode())) {
            // Android gives the phone's recognizer (another app) only silence during a call.
            remember("", "in a call without fast listening");
            say("Boss, during a call I can only hear you with fast listening. Turn it on in Jarvis setup.", this::endInteraction);
            return;
        }
        ears.listenGoogle(handler, attempt, quiet);
    }

    /** Checks that the recognizer started listening; set for each recognizer started. */
    Runnable notReady = () -> { };
    static final long READY_TIMEOUT_MS = 4000L;

    final Runnable commandTimeout = () -> { if (recognizer != null) { remember("", "no answer from speech recognizer in 12 s"); ears.releaseRecognizer(); endInteraction(); } };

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
        w.main.post(() -> w.automations.runAutomationNow(a, 0));
        return true;
    }

    /** Steps still to run from a multi-step request ("set an alarm at 6 and turn on the torch"). */
    final java.util.ArrayDeque<VoiceCommand> pending = new java.util.ArrayDeque<>();
    String pendingHeard = "";
    List<String> pendingGuesses = new ArrayList<>();
    int followUps = 0;

    /** The command that ran last (for the wait between steps of a multi-step request). */
    VoiceCommand.Type lastStep;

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
                if (rest.isEmpty()) { ears.beep(); listenForCommand(); return; }
                List<String> again = new ArrayList<>();
                again.add(rest);
                talk.handleCommand(again);
                return;
            }
            if (t.isEmpty() || t.matches("(?:no|nothing|no thanks|no thank you|thanks|thank you|ok|okay|that's all|thats all|done|bye|stop|cancel)(?: jarvis| boss)?")) {
                followUps = 0;
                if (t.startsWith("thank")) say("You're welcome, Boss.", this::endInteraction); else endInteraction();
                return;
            }
            talk.handleCommand(r);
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

    /** The app name as the owner said it ("open cloud" -> "cloud", "cloud" -> "cloud"), or null if it was a longer sentence. */
    static String spokenAppName(String heard, VoiceCommand c) {
        VoiceCommand p = VoiceCommand.parse(heard);
        String said = p.type == VoiceCommand.Type.OPEN_APP ? p.target : p.type == VoiceCommand.Type.UNKNOWN ? p.target : null;
        if (said == null) said = c.target;
        said = Learning.spokenKey(said);
        return said.isEmpty() || said.split(" ").length > 3 ? null : said;
    }

    /** What Jarvis last did, as written to its log ("opened Spotify", "understood as …"), for lessons. */
    String lastResult = "";

    void remember(String heard, String result) {
        if (result != null && !secretListen) lastResult = result;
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
    boolean secretListen;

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
        softWake = false;
        quietRun = false;
        main.removeCallbacks(watchdog);
        ears.releaseRecognizer();
        afterSpeech = null;
        if (talk.runPending()) return;
        if (commandOnly && !isEnabled(this)) { session.end(); stopSelf(); return; }
        commandOnly = false;
        if (talk.continueConversation()) return;
        sessionListen = false;
        startWaiting();
    }

    // ---------- speaking ----------

    static final String KEY_NAME = "user_name", KEY_RATE = "speech_rate", KEY_VOICE = "tts_voice";

    /** Last thing Jarvis said, for "repeat that". */
    String lastSpoken = "";

    void say(String text, Runnable then) {
        // An automation running while speaking would disturb (silent, in a call, music): do the steps without talking.
        if (quietRun) { afterSpeech = null; if (then != null) main.post(then); return; }
        afterSpeech = then;
        speech.ownSound(60_000); // until speechFinished() (a long answer is cut off by then anyway)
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
                if (ok) speech.speechFinished(); else speech.phoneVoice(said);
            });
            return;
        }
        speech.phoneVoice(text);
    }

    /** Id of the last part of what Jarvis is saying now; only its end continues the conversation. */
    volatile String speakingId;

    /** Until when Jarvis's own sound (speech or beep) may still be in the mic; elapsedRealtime. */
    volatile long ownSoundUntil;
    static final long ECHO_TAIL_MS = 1500;

    // ---------- notification ----------

    void updateNotification(String text, boolean paused) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null && running) nm.notify(NOTIFICATION_ID, notices.notification(text, paused));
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
        if (level == TRIM_MEMORY_RUNNING_LOW || level == TRIM_MEMORY_RUNNING_CRITICAL || level >= TRIM_MEMORY_MODERATE) {
            lowMemory = true;
            // Memory pressure passes: allow fast listening (and the two-stage wake that needs it) again in 5 minutes.
            main.removeCallbacks(memoryRecovered);
            main.postDelayed(memoryRecovered, LOW_MEMORY_MS);
        }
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
        ears.releaseRecognizer();
        Thread t = audioThread; audioThread = null;
        if (t != null) { try { t.join(1500); } catch (InterruptedException ex) { Thread.currentThread().interrupt(); } }
        // Free the native wake and speech engines only once the audio thread has left them; if it is still
        // inside a decode, leave them for the process to reclaim rather than freeing memory in use.
        boolean audioStopped = t == null || !t.isAlive();
        if (!audioStopped) Log.w(TAG, "audio thread still running at shutdown; native engines left for the process to free");
        if (engine != null && audioStopped) { engine.close(); engine = null; }
        if (tts != null) { tts.stop(); tts.shutdown(); tts = null; }
        if (beeper != null) { try { beeper.release(); } catch (Throwable ex) { ErrorLog.ignored("WakeWordService.onDestroy", ex); } beeper = null; }
        if (audioStopped) { FastEars.release(); OwnerVoice.release(); }
        super.onDestroy();
    }

    /** Some phones kill the service when KALKI is swiped away from recent apps: check again shortly. */
    @Override public void onTaskRemoved(Intent rootIntent) {
        if (isEnabled(this)) KeepAlive.schedule(this, 5000L, "App was closed");
        super.onTaskRemoved(rootIntent);
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
