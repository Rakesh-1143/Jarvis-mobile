package com.growthos.jarvis;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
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
    public static final String ACTION_STOP = "com.growthos.jarvis.STOP_WAKE";
    public static final String ACTION_PAUSE = "com.growthos.jarvis.PAUSE_WAKE";
    public static final String ACTION_RESUME = "com.growthos.jarvis.RESUME_WAKE";
    /** Skip the wake word and listen now (assist gesture, tile, shortcut). */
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
        if (w != null) w.main.post(() -> WakeNote.speak(w, text, 0)); // there: w.tts.speak(SayClean.clean(text), ...) once the voice is ready and no command runs; never in a call
    }
    /** A voice is heard outside a conversation (tried on its screen, a note) for up to ms; 0 = it ended. His ears don't take it for the owner's. */
    static void ownSound(long ms) {
        WakeWordService w = instance;
        if (w != null) w.main.post(() -> { if (ms > 0) w.speech.ownSound(ms); else if (w.mode == Mode.WAITING) w.ownSoundUntil = SystemClock.elapsedRealtime() + ECHO_TAIL_MS; });
    }
    /**
     * True while the user is talking with Jarvis (a scheduled message waits for that to finish). Not while conversation
     * mode only waits for the next command (up to 10 minutes). Main thread.
     */
    static boolean talking() { WakeWordService w = instance; return w != null && running && w.mode == Mode.RESPONDING && !(w.sessionListen && (w.fastHandler != null || w.recognizer != null)); }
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
    /** Loads the big speech models, and lets them go when memory is low or Jarvis is paused. */
    final ModelKeeper models = new ModelKeeper(this);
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
    /** Goes up when the listening that runs now must end, also when the next one is wanted before the audio thread has looked. */
    volatile int listenNo;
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
    private final InterruptEars stopEars = new InterruptEars(); // a bare "stop" / "bas" / "chup" over Jarvis's voice (audio thread only)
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
            if (Intent.ACTION_USER_PRESENT.equals(i.getAction())) { VoiceUnlock.unlocked(c); Automations.onUnlock(c); if (MorningBrief.onUnlock(WakeWordService.this)) lastGreetAt = SystemClock.elapsedRealtime(); RamSaver.awake(c, models.low || mode == Mode.PAUSED); }
            if (!Intent.ACTION_USER_PRESENT.equals(i.getAction()) || !prefs(c).getBoolean(KEY_GREET, true)) return;
            long now = SystemClock.elapsedRealtime();
            if (now - lastGreetAt < 30_000L || mode == Mode.RESPONDING || !ttsReady || tts == null) return;
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am == null || am.getMode() != AudioManager.MODE_NORMAL || am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL || am.isMusicActive()) return;
            lastGreetAt = now;
            String hello = "Hello " + prefs(c).getString(KEY_NAME, "Boss") + "!";
            if (JarvisVoice.on(c)) speech.note(hello, false); else tts.speak(hello, TextToSpeech.QUEUE_ADD, new Bundle(), "jarvis-greet");
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        JarvisVoice.warmUp(this); HomeStore.load(this);
        FastEars.warmUp(this); LiveCaption.start(); WarmWords.start(); // the first command is understood as quickly as the later ones
        // A scheduled WhatsApp message interrupted when Android killed the app: carry on (Jarvis control may be off).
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
        notices.createChannel(); AiVoice.sessionStarted(this); // the first reply names the AI key in use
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
            speech.voiceBroken = !ttsReady; if (!ttsReady) return; if (tts == null) { ttsReady = false; return; } // a failed voice: replies stop waiting for it (Speech.READY_TRIES); null: turned off while it loaded
            int r = tts.setLanguage(new Locale("en", "IN"));
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) tts.setLanguage(Locale.US);
            voices.applySavedVoice();
            tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { main.post(() -> speech.saying(id, 0)); }
                @Override public void onRangeStart(String id, int start, int end, int frame) { main.post(() -> speech.saying(id, end)); }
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
            String sheet = intent.getStringExtra("sheet"); // the sheet reminder's notification was tapped
            if (sheet != null) { automations.runNow(new VoiceCommand(VoiceCommand.Type.INFO, SheetWords.TARGET, sheet), 0, false); return START_NOT_STICKY; }
            org.json.JSONObject a = intent.getStringExtra("id") == null ? null : Automations.find(this, intent.getStringExtra("id"));
            if (a != null) automations.runAutomationNow(a, 0); else if (commandOnly) stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_LISTEN_NOW.equals(action)) {
            commandOnly = !isEnabled(this);
            if (mode != Mode.RESPONDING && MicBusy.atStart(audioMode(), MicBusy.silencedNow(mode == Mode.WAITING, audioThread != null && audioThread.isAlive(), sound.silenced()), FastEars.on(this), WhatsAppSender.running())) { LiveMode.set(false); MicBusy.tell(this, () -> { if (commandOnly && !isEnabled(this)) stopSelf(); }); } else if (mode != Mode.RESPONDING) onWake(-1f); // another app has the mic: say so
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
        readVoiceSettings(); // the models are loaded below, only if Jarvis really goes on listening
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
            models.paused();
            return;
        }
        mode = Mode.WAITING;
        String why = power.powerReason();
        if (why != null) { mode = Mode.WAITING; power.checkPower(); return; }
        powerHold = false;
        models.warmUp();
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
            if (engine == null) engine = WakeModels.engine(this);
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
        Hearing asr = null; int asrNo = 0;
        SoftWakeCheck soft = new SoftWakeCheck();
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
                ears.level.hear(chunk);
                if (asr == null) preroll.add(chunk); // the last ~3 s, for words said just before "Hey Jarvis"
                if (stopEars.heard(this, chunk, asr == null && fastOn && bargeOn && mode == Mode.RESPONDING && speakingId != null, lastSpoken)) main.post(speech::stopWord);
                if (mode != Mode.WAITING) soft.close(); // a command started another way
                // Free the big model on this thread, the only one that uses it, and only while no command is being heard.
                if (RamSaver.shouldFree(this, models.low, asr == null && !soft.open() && !asrWanted && mode == Mode.WAITING && !musicOn)) RamSaver.free(); // screen off 2 min, idle 10 min or low memory: let the big models go
                if (++soundChecks % 12 == 0) { // about once a second: what else is making sound or using the mic
                    audioMode = am == null ? ListenPolicy.MODE_NORMAL : am.getMode();
                    musicOn = am != null && am.isMusicActive();
                    sound.noteSilenced(rec);
                    float chosen = prefs(this).getFloat(KEY_THRESHOLD, WakeGate.DEFAULT_THRESHOLD);
                    if (chosen != threshold) { // "Sensitivity" on the setup screen: use it now, the mic may stay open for days
                        threshold = chosen;
                        gate.setThreshold(threshold);
                        if (personal != null) personalLimit = WakeGate.personalLimit(personal.threshold, threshold);
                    }
                }
                filters.set(ListenPolicy.filters(mode == Mode.RESPONDING, musicOn, audioMode, noisyOn));
                // ----- live or fast listening: words appear while you speak; ends after a short pause -----
                if (asr == null && asrWanted && !stopping && mode == Mode.RESPONDING) {
                    asrNo = listenNo; asr = ears.open();
                    if (asr == null) { asrWanted = false; main.post(ears::fastFailed); continue; }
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
                    if (asr.speaking() && engine.process(chunk, 0f) >= threshold) asr.interrupt(); // live mode: "Hey Jarvis" over Jarvis's own voice
                    boolean end = asr.feed(chunk, ears.shortAnswer);
                    if (owner != null && cmdLen + chunk.length <= cmd.length) { System.arraycopy(chunk, 0, cmd, cmdLen, chunk.length); cmdLen += chunk.length; }
                    String words = asr.text();
                    if (!words.equals(lastPartial)) { lastPartial = words; final String w = words; main.post(() -> ears.fastPartial(w)); }
                    boolean old = asrNo != listenNo, cancelled = old || !asrWanted || stopping || mode != Mode.RESPONDING;
                    if (end || cancelled) {
                        asr.close();
                        if (!old) asrWanted = false;
                        preroll.clear(); // that sound was used; never prime a later command with it
                        engine.reset(); // forget the old "Hey Jarvis" so it doesn't fire again
                        gate.quietFrom(SystemClock.elapsedRealtime());
                        if (!cancelled) ears.ended(asr, cmd, cmdLen, engine.backgroundDb());
                        asr = null;
                        cmdLen = 0;
                    }
                    continue;
                }
                // In a call only Jarvis control (accessibility) still gets sound from the mic; without it, let go.
                if (mode == Mode.RESPONDING && ++callChecks % 12 == 0 && !ListenPolicy.micHears(audioMode, WhatsAppSender.running())) break;
                long t0 = SystemClock.elapsedRealtimeNanos();
                float score = engine.process(chunk, mode == Mode.WAITING && SystemClock.elapsedRealtime() >= ownSoundUntil ? threshold : 0f); // 0: a closer look can't wake him now, and would keep the microphone from the speech engine
                liveDb = engine.lastRms <= 1f ? -90f : (float) (20 * Math.log10(engine.lastRms / 32768.0));
                liveScore = score;
                long t1 = SystemClock.elapsedRealtimeNanos();
                float match = personal != null && !engine.lastSkipped ? WakeGate.match(personal.distance(engine.lastFrames(span)), personalLimit) : 0f;
                liveMatch = match;
                long t2 = SystemClock.elapsedRealtimeNanos();
                cpuNanos += t2 - t0;
                stats.record(t1 - t0, t2 - t1, engine.lastSkipped, liveDb);
                if (++chunks % MinuteStats.CHUNKS_PER_MINUTE == 0) { // about once a minute
                    prefs(this).edit().putFloat(KEY_CPU, cpuNanos / 1e6f / chunks).apply(); main.post(() -> retries = 0); // the mic works again: a later busy spell starts counting afresh
                    engineInfo = engine.backend + String.format(Locale.US, " · %.0f%% silence skipped", engine.skippedShare() * 100);
                    Log.i(TAG, stats.line(engine.takeTimes(), engine.backgroundDb()) + ", close looks " + engine.takeCloseLooks());
                    stats.reset();
                }
                long now = SystemClock.elapsedRealtime();
                if (now - bestScoreAt > 10000) { bestScore = 0; bestMatch = 0; bestScoreAt = now; }
                bestScore = Math.max(bestScore, score);
                bestMatch = Math.max(bestMatch, match);
                boolean echo = now < ownSoundUntil; // Jarvis's own voice may still be in the mic
                WakeGate.Verdict verdict = gate.judge(score, match, echo, now, !soft.open() && fastOn && mode == Mode.WAITING && FastEars.loaded());
                FastEars.Session confirmed = null;
                if (verdict == WakeGate.Verdict.WAKE) soft.close();
                else if (verdict == WakeGate.Verdict.CHECK || soft.open()) {
                    // Two-stage wake: a soft score is checked by the speech engine on the last ~3 s of sound and the next 0.6 s.
                    confirmed = soft.open() ? soft.hear(chunk) : soft.start(FastEars.recognizer(this), preroll, score);
                    if (confirmed == null) continue;
                    gate.confirmed(now);
                } else continue;
                // Voice ID and noisy place mode: others' or far-off "Hey Jarvis" is ignored; over Jarvis's voice it only hushes it.
                String turnedAway = owner == null && !noisyOn ? null : OwnerVoice.wakeGate(this, owner, noisyOn, preroll.tail(OwnerVoice.WAKE_CHECK_CHUNKS), engine.backgroundDb());
                ListenPolicy.WakeAction action = ListenPolicy.afterVoiceCheck(turnedAway == null, mode == Mode.RESPONDING && (speakingId != null || echo), bargeOn);
                if (action != ListenPolicy.WakeAction.WAKE) {
                    Log.i(TAG, (action == ListenPolicy.WakeAction.HUSH ? "unverified wake over my voice, only hushing: " : "wake ignored: ") + turnedAway);
                    gate.turnedAway(now);
                    engine.reset();
                    if (confirmed != null) confirmed.close();
                    if (action == ListenPolicy.WakeAction.HUSH) main.post(speech::hush);
                    continue;
                }
                Log.i(TAG, String.format(Locale.US, "wake: model score %.2f, voice match %.2f, loudness %.0f dBFS", score, match, liveDb));
                score = Math.max(score, Math.min(1f, match));
                if (ListenPolicy.mayWake(audioMode, WhatsAppSender.running())) {
                    final float s = score;
                    // Compare-and-set: the main thread may pause or stop Jarvis at this same moment, and that must win.
                    if (MODE.compareAndSet(this, Mode.WAITING, Mode.RESPONDING)) {
                        final boolean atOnce = ears.wake();
                        if (ears.keeps(confirmed)) { asr = confirmed; asrNo = listenNo; lastPartial = ""; preroll.clear(); asrWanted = true; } // already holds the sentence
                        else if (atOnce) { asrWanted = true; primeWithPreroll = true; } // hear the command at once, with the words just before
                        final boolean unsure = confirmed != null; // only half-confirmed: the speech engine heard something like the name
                        main.post(() -> { if (mode == Mode.RESPONDING && !stopping) onWake(s, unsure); });
                    } else if (mode == Mode.RESPONDING && bargeOn) {
                        asrWanted = false;
                        primeWithPreroll = ears.wake(); // "stop Jarvis" / "Hey Jarvis, stop" said over Jarvis's voice
                        main.post(() -> bargeIn(s));
                    }
                } else if (mode == Mode.WAITING) main.post(() -> MicBusy.toast(this)); // heard in a call that only fast listening with control can take
                if (confirmed != null && asr != confirmed) confirmed.close();
            }
        } catch (Throwable t) {
            Log.w(TAG, "audio loop", t);
            retryLater("Listening error. Trying again.");
        } finally {
            if (asr != null) { asr.close(); asrWanted = false; main.post(ears::fastFailed); } stopEars.close(); soft.close();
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
        if (mode == Mode.RESPONDING && !ListenPolicy.micHears(audioMode(), WhatsAppSender.running())) return; // left the mic for a call on purpose (waiting still restarts: it must be back when the call ends)
        if (old.isAlive() && tries < 40) { main.postDelayed(() -> restartAudioIfNeeded(old, tries + 1), 25); return; }
        if (mode == Mode.WAITING && power.powerReason() == null) {
            audioThread = new Thread(this::audioLoop, "jarvis-wake");
            audioThread.setPriority(Thread.NORM_PRIORITY - 1);
            audioThread.start();
        } else ensureMic();
    }

    /** Should the audio thread keep the microphone? */
    private boolean micWanted() {
        if (stopping) return false;
        if (mode == Mode.WAITING) return true;
        if (mode != Mode.RESPONDING || micForRecognizer) return false;
        // With fast listening the mic stays open for the whole conversation: no hand-over delay between turns.
        return asrWanted || bargeOn || fastOn || ears.usesLive();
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

    void refreshVoiceSettings() { readVoiceSettings(); models.warmUp(); }

    private void readVoiceSettings() {
        fastOn = FastEars.on(this);
        bargeOn = prefs(this).getBoolean(KEY_BARGE, true);
        noisyOn = OwnerVoice.noisy(this);
        owner = OwnerVoice.profile(this);
    }

    /** Battery and loudness numbers, logged once a minute. Audio thread only. */
    private final MinuteStats stats = new MinuteStats();

    private int retries;
    /** Only while still waiting: a command started meanwhile (assist gesture, a call) must not be cut off; its end starts waiting again. */
    private final Runnable retryWaiting = () -> { if (mode == Mode.WAITING) startWaiting(); };
    private void retryLater(String why) {
        audioRetryPending = true; // the audio thread is ending because of an error: don't restart it at once
        main.post(() -> {
            if (stopping) return;
            if (mode == Mode.RESPONDING) {
                // Mid-conversation: don't restart waiting now; the phone recognizer can still listen.
                if (asrWanted) { asrWanted = false; ears.fastFailed(); }
                return;
            }
            long wait = WakeMicRetry.delayMs(retries = WakeMicRetry.next(retries, why), why); // a busy mic (call, camera, voice note) is waited out, never given up on
            if (wait < 0) { fail(why + " Gave up after " + WakeMicRetry.MAX_ERRORS + " tries."); return; }
            updateNotification(why, false);
            main.removeCallbacks(retryWaiting);
            main.postDelayed(retryWaiting, wait);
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
        models.paused();
    }

    private final Runnable resumeAfterPause = () -> { prefs(this).edit().putLong(KEY_PAUSED_UNTIL, 0).apply(); if (mode != Mode.RESPONDING) startWaiting(); }; // a command, or the live translator, ends first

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
        softWakeHadName = false; JarvisVoice.warmUp(this); // ready by the time the answer is
        if (soft) session.end();
        else if (commandOnly && !isEnabled(this)) session.start(SystemClock.elapsedRealtime(), ActiveSession.BUTTON_WINDOW_MS);
        else session.start(SystemClock.elapsedRealtime()); // conversation mode: 10 minutes without the wake word
        pending.clear();
        if (score >= 0) prefs(this).edit().putLong(KEY_LAST_WAKE, System.currentTimeMillis()).putFloat(KEY_LAST_SCORE, score).apply();
        updateNotification("Listening to your command…", false);
        MediaKeys.noteWake(this); sound.duck(true); // which app was playing, before its sound is lowered
        turn++;
        main.removeCallbacks(watchdog);
        main.postDelayed(watchdog, RESPONSE_WATCHDOG_MS);
        refreshVoiceSettings();
        Speed.warmUp(this); // while the user speaks: app list, AI key and the AI's connection get ready on a background thread
        if (!soft && score < 0 && ears.talks()) { endInteraction(); return; } // The "Live mode" switch in Jarvis setup, the translator's screen: it begins at once
        if (fastOn || ears.live()) { ears.listenFast(talk::handleCommand, 0, false); return; } // a short beep instead of "Yes Boss?"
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
        if (fastOn || ears.live() || quiet && ears.talks()) { ears.listenFast(handler, attempt, quiet); return; }
        if (!ListenPolicy.phoneRecognizerHears(audioMode())) {
            // Android gives the phone's recognizer (another app) only silence during a call.
            remember("", "in a call without fast listening");
            say("Boss, during a call I can only hear you with fast listening. Turn it on in Jarvis setup under Hey Jarvis and your voice.", this::endInteraction);
            return;
        }
        ears.listenGoogle(handler, attempt, quiet);
    }

    /** Checks that the recognizer started listening; set for each recognizer started. */
    Runnable notReady = () -> { };
    static final long READY_TIMEOUT_MS = 4000L;

    final Runnable commandTimeout = () -> { if (recognizer != null) { remember("", "no answer from speech recognizer in 12 s"); phoneRecognizer.noAnswer(); ears.releaseRecognizer(); endInteraction(); } };

    /** The last thing Jarvis did, for "do it again", "undo that", "turn it off" (15 minutes). */
    VoiceCommand lastAction;
    String lastActionHeard = "";
    long lastActionAt;
    static final long LAST_ACTION_MS = 15 * 60 * 1000L;

    /** Who "reply" and "tell him" mean: the person Jarvis just read messages from or messaged (10 minutes). */
    private String lastPerson = null;
    private long lastPersonAt = 0;
    private static final long LAST_PERSON_MS = 10 * 60 * 1000L;
    private String openWhenNamed; // whose WhatsApp chat was open when lastPerson was named
    void notePerson(String name) { if (name != null && PeopleActions.noOneNamed(name)) return; lastPerson = name; lastPersonAt = SystemClock.elapsedRealtime(); openWhenNamed = WhatsAppChats.openPerson(); }
    /** Who "him", "her" and "reply" mean: whoever's WhatsApp chat was opened since the last name was said (or named over a minute ago), else that name. */
    String recentPerson() {
        String open = WhatsAppChats.openPerson();
        long ago = lastPerson == null ? LAST_PERSON_MS : SystemClock.elapsedRealtime() - lastPersonAt;
        return open != null && (ago > 60_000 || !open.equals(openWhenNamed)) ? open : ago < LAST_PERSON_MS ? lastPerson : null;
    }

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
            boolean buds = d.isSink() && PhoneSound.earphones(d.getType());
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

    /** Runs one job nobody just said (the sheet reminder asks what to write). Nothing when Hey Jarvis isn't running. */
    static void runNow(VoiceCommand job) {
        WakeWordService w = instance;
        if (w != null && running) w.main.post(() -> w.automations.runNow(job, 0, true));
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
            if (ListenRecovery.endsFollowUp(t)) { // "never mind", "that's all, thanks", "cancel"
                followUps = 0;
                if (t.startsWith("thank")) say("You're welcome, Boss.", this::endInteraction); else endInteraction();
                return;
            }
            talk.handleCommand(r);
        }, 2, true);
    }

    static final String KEY_CITY = "home_city";

    static final String CONTROL_OFF = "Boss, Jarvis control is off. Say open Jarvis setup and turn it on under Basics to get started.";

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
        return said.isEmpty() || said.split(" ").length > 3 || said.matches("(?:it|that|this|them|one|again|same|back|isko|usko|ise|use|wo|woh|vo|ye|yeh|idi|adi|dinni|daanni|danni|phir|fir|wapas|dobara|malli)(?: .*)?") ? null : said; // "open it again" is no name
    }

    /** What Jarvis last did, as written to its log ("opened Spotify", "understood as …"), for lessons. */
    String lastResult = "";

    void remember(String heard, String result) {
        if (result != null && heard != null && !heard.isEmpty() && !secretListen) lastResult = result; // diagnostics ("speech miss") aren't what Jarvis did
        if (heard != null && !heard.isEmpty() && !secretListen && Learning.isMiss(result)) Learning.miss(this, heard);
        CommandLog.add(this, heard == null ? "" : VoiceUnlockFlow.shown(this, heard), result);
    }

    // ---------- voice unlock ----------

    /** True while listening for the spoken password: it is heard on the phone when it can be, and never shown or logged. */
    boolean secretListen;

    boolean phoneLocked() {
        android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        return km != null && km.isKeyguardLocked() && km.isKeyguardSecure();
    }

    /** Apps with an icon in the app drawer (cached; see LauncherApps). */
    List<AppMatcher.App> launcherApps() { return LauncherApps.get(this); }
    static List<AppMatcher.App> launcherApps(Context c) { return LauncherApps.get(c); }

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
        // Started with the button while "Hey Jarvis" is off: a minute for the next command, then the microphone closes.
        boolean button = commandOnly && !isEnabled(this);
        if (!button) commandOnly = false;
        if (talk.continueConversation()) return;
        Interpreter.notNow(this);
        if (button) { session.end(); stopSelf(); return; }
        sessionListen = false;
        startWaiting();
    }

    // ---------- speaking ----------

    static final String KEY_NAME = "user_name", KEY_RATE = "speech_rate", KEY_VOICE = "tts_voice";

    /** Last thing Jarvis said, for "repeat that". */
    volatile String lastSpoken = "";
    /** The same with the marks, to say it again just as it was ({@link Quoted}). */
    private volatile String lastMarked = "";
    String lastAsSaid() { return Quoted.plain(lastMarked).equals(lastSpoken) ? lastMarked : lastSpoken; }

    void say(String text, Runnable then) {
        // An automation running while speaking would disturb (silent, in a call, music): do the steps without talking.
        if (quietRun) { afterSpeech = null; if (then != null) main.post(then); return; }
        afterSpeech = then;
        speech.ownSound(60_000); // until speechFinished() (a long answer is cut off by then anyway)
        if (mode == Mode.RESPONDING) { VoiceBus.state("Speaking"); ensureMic(); } // so "Hey Jarvis" can interrupt
        String plain = Quoted.plain(text); // without the marks around other people's words
        if (plain != null && !plain.isEmpty() && !plain.equals(lastSpoken) && !plain.startsWith("Boss, I haven't said")) { lastSpoken = plain; lastMarked = text; }
        TestHooks.heard(plain); GeminiClient.noteSpoken(plain); if (text != null && !text.isEmpty()) text = AiVoice.withNote(text); // "Using your Gemini key." once, or a key that failed
        String name = prefs(this).getString(KEY_NAME, "Boss");
        if (text != null && !"Boss".equals(name)) text = text.replace("Boss", name);
        speech.reply(text);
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

    int batteryPercent() {
        BatteryManager bm = (BatteryManager) getSystemService(BATTERY_SERVICE);
        return bm == null ? -1 : bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
    }

    @Override public void onTrimMemory(int level) { super.onTrimMemory(level); models.trim(level); }

    /** The listening thread is running (and may be using the speech models). */
    boolean audioAlive() { Thread t = audioThread; return t != null && t.isAlive(); }

    @Override public void onDestroy() {
        if (instance == this) instance = null;
        try { AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE); if (am != null) am.unregisterAudioDeviceCallback(headsetCallback); } catch (Exception ex) { ErrorLog.ignored("WakeWordService.onDestroy", ex); }
        JarvisVoice.release();
        try { unregisterReceiver(unlockReceiver); } catch (Exception ex) { ErrorLog.ignored("WakeWordService.onDestroy", ex); }
        try { unregisterReceiver(powerReceiver); } catch (Exception ex) { ErrorLog.ignored("WakeWordService.onDestroy", ex); }
        stopping = true; sound.duck(false); // music that was lowered for a command is loud again
        running = false; LiveCaption.stop(); LiveMode.set(false); LiveTyping.cut("Jarvis was turned off"); VoiceBus.state("Waiting"); // the eyes, the page and setup hear that nobody listens now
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
