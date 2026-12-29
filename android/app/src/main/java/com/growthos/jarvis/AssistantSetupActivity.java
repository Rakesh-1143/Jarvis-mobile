package com.growthos.jarvis;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.role.RoleManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.service.voice.VoiceInteractionService;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Native setup and diagnostic screen. Works without internet and without the website.
 * It only reads status through public Android APIs and opens Android settings pages;
 * it never changes a system setting by itself.
 */
public final class AssistantSetupActivity extends Activity {
    private static final int MIC_REQUEST = 71, CONTACTS_REQUEST = 72;
    private static final String SETUP_PREFS = "jarvis_setup";
    /** A section key (SetupHealth.SEC_*) to open and scroll to, from "open Jarvis setup AI key" or the setup check. */
    static final String EXTRA_SECTION = "section";

    private LinearLayout list;
    /** What the list shows, and the report behind "Copy report". */
    private SetupList rows;
    private TextView liveView;
    private WaveView liveWave;
    private String liveText;
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable liveTick = this::updateLive, refresh = this::render;
    /** The rows follow Jarvis while this screen is open: after each command, and when live mode begins or ends. */
    private final VoiceBus.Listener turns = new VoiceBus.Listener() {
        @Override public void onState(String state) { if ("Ready".equals(state) || "Waiting".equals(state)) onLive(false); }
        @Override public void onLive(boolean on) { ui.removeCallbacks(refresh); ui.postDelayed(refresh, 400); }
    };
    private TextToSpeech tts;
    private String ttsStatus = "Checking…";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        list = Look.column(this);
        list.setPadding(dp(16), dp(4), dp(16), dp(24));
        scroll.addView(list);
        rows = new SetupList(this, scroll, list, getSharedPreferences(SETUP_PREFS, MODE_PRIVATE));
        rows.focus = getIntent().getStringExtra(EXTRA_SECTION);
        LinearLayout page = Look.page(this, "Jarvis setup");
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
        try { tts = new TextToSpeech(this, status -> runOnUiThread(() -> { ttsStatus = describeTts(status); render(); })); }
        catch (Exception e) { ttsStatus = "Not available"; }
        HearingTest.fromIntent(this, getIntent()); // --es hearing_test run|synthetic (scripts/hearing-test.sh)
    }

    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); setIntent(intent); rows.focus = intent.getStringExtra(EXTRA_SECTION); HearingTest.fromIntent(this, intent); }

    @Override protected void onResume() { super.onResume(); ExactAlarms.recheck(this); touched = false; render(); VoiceBus.addListener(turns); } // back from the alarms page: on time now

    @Override protected void onDestroy() { if (tts != null) tts.shutdown(); super.onDestroy(); }

    /**
     * The list draws itself anew at any time: while a model downloads, when the phone's voice is ready, after each command.
     * Under a finger that would lose its tap or its push on a switch, so it waits until the finger lifts.
     */
    private boolean touched, late;

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        touched = e.getActionMasked() != MotionEvent.ACTION_UP && e.getActionMasked() != MotionEvent.ACTION_CANCEL;
        boolean used = super.dispatchTouchEvent(e);
        if (!touched && late) { late = false; ui.post(refresh); } // after what the finger did
        return used;
    }

    /** Never close the screen on an error: show it instead, so it can be copied and reported. */
    void render() {
        if (touched) { late = true; return; }
        try { renderChecks(); }
        catch (Throwable t) {
            rows.outside();
            note("Error while checking: " + t);
            rows.report.append("\nERROR: ").append(t).append('\n');
            button("Copy report", v -> copyReport());
        }
    }

    /**
     * One place to see what is missing: AI key, permissions, battery, accessibility and listening,
     * then the steps left, the first with what to tap on the Android page and a button that opens it.
     */
    private void healthCheck() {
        java.util.List<Readiness.Item> ready = Readiness.check(this);
        rows.health(ready);
        rows.steps(SetupHealth.steps(ready), this::fixStep);
    }

    /** Like fixItem, but when Android has stopped showing a permission dialog, opens the app's settings page instead of doing nothing. */
    private void fixStep(String key) {
        String p = "mic".equals(key) ? Manifest.permission.RECORD_AUDIO : "contacts".equals(key) ? Manifest.permission.READ_CONTACTS
                : "phone".equals(key) ? (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED ? Manifest.permission.CALL_PHONE : Manifest.permission.ANSWER_PHONE_CALLS) : "post".equals(key) && Build.VERSION.SDK_INT >= 33 ? Manifest.permission.POST_NOTIFICATIONS : null;
        if (p != null && SetupHealth.isDialogPermission(key)) {
            SharedPreferences asked = getSharedPreferences(SETUP_PREFS, MODE_PRIVATE);
            boolean granted = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
            if (SetupHealth.needsAppSettings(granted, asked.getBoolean("asked_" + key, false), shouldShowRequestPermissionRationale(p))) {
                Toast.makeText(this, SetupHealth.blockedHowTo(key), Toast.LENGTH_LONG).show();
                openAppDetails();
                return;
            }
            asked.edit().putBoolean("asked_" + key, true).apply();
        }
        fixItem(key);
    }

    private void renderChecks() {
        rows.begin("Jarvis setup");
        healthCheck();

        boolean isDefault = JarvisVoiceInteractionService.isDefaultAssistant(this);
        boolean roleHeld = false;
        if (Build.VERSION.SDK_INT >= 29) {
            RoleManager rm = getSystemService(RoleManager.class);
            try { roleHeld = rm != null && rm.isRoleHeld(RoleManager.ROLE_ASSISTANT); } catch (Exception ex) { ErrorLog.ignored("AssistantSetupActivity.renderChecks", ex); }
        }
        SharedPreferences diag = getSharedPreferences(JarvisVoiceInteractionService.PREFS, MODE_PRIVATE);
        long readyAt = diag.getLong(JarvisVoiceInteractionService.KEY_READY_AT, 0L);
        SharedPreferences sp = WakeWordService.prefs(this);
        boolean on = WakeWordService.isEnabled(this);
        boolean sender = WhatsAppSender.isOn(this);

        // ---------- 1. AI service and key ----------
        rows.icon = R.drawable.ic_key;
        group("ai", "AI service and key", true);
        aiSection();

        // ---------- 2. Basics to get started ----------
        rows.icon = R.drawable.ic_basics;
        group("basics", "Basics to get started", true);
        section("Must have");
        boolean mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        row("Microphone permission", mic ? "Allowed" : "Not allowed", mic);
        if (!mic) button("Allow microphone", v -> requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_REQUEST));
        boolean contacts = Contacts.allowed(this);
        row("Contacts permission (for \"send message to …\")", contacts ? "Allowed · names are read on the phone only" : "Not allowed", contacts);
        if (!contacts) button("Allow contacts", v -> requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, CONTACTS_REQUEST));
        toggle("Jarvis control", sender ? "On · tap, type, scroll in apps; never money apps or password boxes; turns itself off when you open a UPI or bank app; WhatsApp sends only after you say yes" : "Off · no tapping, typing or scrolling by voice", sender, sender, v -> {
            Toast.makeText(this, "Tap \"Jarvis control\" (it may be under Installed apps or Downloaded apps)", Toast.LENGTH_LONG).show();
            try { startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)); } catch (Exception ex) { ErrorLog.ignored("AssistantSetupActivity.button", ex); }
        });
        row("Assistant service", assistantServiceDeclared() ? (readyAt > 0 ? "Registered · last started " + time(readyAt) : "Registered · not started yet") : "Missing", assistantServiceDeclared());
        row("Default digital assistant", (isDefault || roleHeld) ? "Yes, KALKI is selected" : "No", isDefault || roleHeld);
        button("Choose KALKI as default assistant", v -> openAssistantSettings());
        note("Android shows its own page. Tap \"Digital assistant app\" (or \"Default digital assistant app\") and pick KALKI. You can change it back any time.");
        section("Nice to have");
        boolean calls = checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED;
        row("Phone calls (for \"call …\", \"answer\", \"end call\")", calls ? "Allowed · Jarvis asks before every call" : "Not allowed · Jarvis opens the dialer instead", calls);
        if (!calls) button("Allow phone calls", v -> requestPermissions(new String[]{Manifest.permission.CALL_PHONE, Manifest.permission.ANSWER_PHONE_CALLS}, CONTACTS_REQUEST + 1));
        boolean cal = checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED;
        row("Calendar (for \"what's on my calendar\", briefing)", cal ? "Allowed · read on the phone only" : "Not allowed", cal);
        if (!cal) button("Allow calendar", v -> requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, CONTACTS_REQUEST + 2));
        boolean callLog = checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED;
        row("Call history (for \"missed calls\", \"call back\")", callLog ? "Allowed · read on the phone only" : "Not allowed", callLog);
        if (!callLog) button("Allow call history", v -> requestPermissions(new String[]{Manifest.permission.READ_CALL_LOG}, CONTACTS_REQUEST + 3));
        boolean notif = JarvisNotifications.isOn(this);
        toggle("Read notifications aloud", notif ? "On · never reads OTPs, codes or bank messages" : "Off · Jarvis can't read new messages to you", notif, notif, v -> {
            Toast.makeText(this, "Tap KALKI and allow notification access", Toast.LENGTH_LONG).show();
            try { startActivity(new Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); } catch (Exception ex) { ErrorLog.ignored("AssistantSetupActivity.button", ex); }
        });
        boolean write = DeviceControl.canWrite(this);
        row("Brightness, rotation, screen timeout", write ? "Allowed · say \"brightness 50 percent\", \"auto rotate off\"" : "Not allowed · Android asks you once", write);
        if (!write) button("Allow modify system settings", v -> { try { startActivity(DeviceControl.writeSettingsPage(this)); } catch (Exception e) { openAppDetails(); } });
        row("Wi-Fi, Bluetooth, hotspot, airplane mode by voice", sender ? "Jarvis taps the switch for you (only inside Settings)" : "Needs Jarvis control (above); until then Jarvis opens the page", sender);
        section("How Jarvis talks to you");
        row("Jarvis calls you", sp.getString(WakeWordService.KEY_NAME, "Boss") + " · say \"call me …\" to change", null);
        row("Voice speed", String.format(Locale.US, "%.1fx · say \"speak faster\" or \"speak slower\"", sp.getFloat(WakeWordService.KEY_RATE, 1.0f)), null);
        row("Weather city", sp.getString(WakeWordService.KEY_CITY, "Hyderabad") + " · say \"my city is …\" to change", null);
        boolean greet = sp.getBoolean(WakeWordService.KEY_GREET, true);
        toggle("\"Hello Boss!\" when you unlock", greet ? "On · skipped during calls, silent mode and music" : "Off", greet, null, v -> { sp.edit().putBoolean(WakeWordService.KEY_GREET, !greet).apply(); render(); });

        // ---------- 3. Hey Jarvis and your voice ----------
        rows.icon = R.drawable.ic_voice;
        group("voice", "Hey Jarvis and your voice", false);
        section("Hey Jarvis");
        toggle("Listen for \"Hey Jarvis\"", on ? (WakeWordService.running ? WakeWordService.state : "On, but not running") : "Off", on, on ? (Boolean) WakeWordService.running : null, v -> toggleWake());
        note("When on, the phone checks for \"Hey Jarvis\" on the phone itself. That audio is never saved or sent. After you say it, your command goes to Google's live speech service (with your Gemini key; see Real-time voice) or to the phone's own speech recognizer (Google app).");
        note("After a command Jarvis goes on listening, so the next one needs no \"Hey Jarvis\". That ends when you say \"stop Jarvis\", after 10 quiet minutes, and always when the screen goes dark: a locked phone needs \"Hey Jarvis\" first.");

        section("Only my voice");
        boolean idModel = OwnerVoice.installed(this), idSet = OwnerVoice.enrolled(this), idOn = OwnerVoice.on(this);
        SpeakerCheck.Level idLevel = OwnerVoice.level(this);
        String idSaid = !idSet ? (OwnerVoice.downloading() ? "Downloading model… " + OwnerVoice.progress + "%" : "Not set up · Jarvis answers anyone who says \"Hey Jarvis\"")
                : !idModel ? "Model missing · set up again to download it"
                : idOn ? "On · set up " + time(sp.getLong(OwnerVoice.KEY_AT, 0)) + " · Jarvis ignores other people's voices" : "Off · Jarvis answers anyone";
        if (idSet && idModel) toggle("Voice ID", idSaid, idOn, idOn ? Boolean.TRUE : null, v -> { OwnerVoice.setOn(this, !idOn); restartWake(); render(); });
        else row("Voice ID", idSaid, null);
        button(idSet ? "Set up voice ID again" : "Set up voice ID (say 6 phrases)", v -> startActivity(new Intent(this, OwnerVoiceActivity.class)));
        if (idSet && idModel) {
            rows.change("How strict", SpeakerCheck.label(idLevel), v -> { OwnerVoice.setLevel(this, SpeakerCheck.next(OwnerVoice.level(this))); restartWake(); render(); });
            button("Delete my voice ID", v -> { OwnerVoice.forget(this); OwnerVoice.removeModel(this); restartWake(); render(); });
        }
        if (idOn && !FastEars.on(this)) {
            row("Voice ID with the Google recognizer", "Only \"Hey Jarvis\" is checked, and conversation mode is off (say \"Hey Jarvis\" before each command). Turn on fast listening below so every command is checked too.", Boolean.FALSE);
        }
        if (OwnerVoice.lastError != null && !idModel && !OwnerVoice.downloading()) row("Last voice ID problem", OwnerVoice.lastError, Boolean.FALSE);
        note("Voice ID checks every \"Hey Jarvis\" on the phone (a 30 MB model, no internet needed after the download). With fast listening on, "
                + "it also checks each command, so in conversation mode other people talking are ignored. With the Google recognizer the command "
                + "itself can't be checked (Android doesn't give its sound to apps), only the \"Hey Jarvis\" before it. "
                + "It is good, not perfect: a close family member, a recording of your voice, or a very noisy room can fool it or make it miss you.");
        boolean noisy = OwnerVoice.noisy(this);
        toggle("Noisy place mode", noisy ? "On · noise filter always on; Jarvis wakes only for a voice clearly louder than the room (speak close to the phone)"
                : "Off · noise filter only while Jarvis talks, listens, or music plays", noisy, noisy ? Boolean.TRUE : null, v -> { OwnerVoice.setNoisy(this, !noisy); restartWake(); render(); });
        note("Use it in a loud room, a bus or a shop. On some phones the noise filter makes \"Hey Jarvis\" harder to catch in a quiet room, so turn it off at home if Jarvis starts missing you.");

        section("Train and tune the wake word");
        long trainedAt = sp.getLong(WakeWordService.KEY_TRAINED_AT, 0);
        boolean trained = trainedAt > 0 && TemplateMatcher.file(this).exists();
        row("Your voice", trained ? "Trained for \"" + sp.getString(WakeWordService.KEY_PHRASE, "Hey Jarvis") + "\" on " + time(trainedAt) : "Not trained yet (recommended: Jarvis then wakes for your voice and accent)", trained);
        button(trained ? "Train my voice again" : "Train my voice", v -> startActivity(new Intent(this, VoiceTrainingActivity.class)));
        if (trained) button("Delete my voice training", v -> {
            TemplateMatcher.file(this).delete();
            sp.edit().remove(WakeWordService.KEY_TRAINED_AT).remove(WakeWordService.KEY_PHRASE).apply();
            if (WakeWordService.running) { stopService(new Intent(this, WakeWordService.class)); WakeWordService.start(this, null); }
            render();
        });
        float threshold = sp.getFloat(WakeWordService.KEY_THRESHOLD, 0.5f);
        rows.change("Sensitivity", threshold <= 0.36f ? "High (wakes more easily)" : threshold >= 0.64f ? "Low (fewer false wakes)" : "Normal", v -> {
            float t = sp.getFloat(WakeWordService.KEY_THRESHOLD, 0.5f);
            float next = t <= 0.36f ? 0.65f : t >= 0.64f ? 0.5f : 0.35f;
            sp.edit().putFloat(WakeWordService.KEY_THRESHOLD, next).apply();
            if (WakeWordService.running) WakeWordService.start(this, WakeWordService.ACTION_RESUME);
            render();
        });
        if (WakeWordService.running) {
            LinearLayout.LayoutParams wave = new LinearLayout.LayoutParams(-1, dp(64));
            wave.setMargins(dp(16), dp(16), dp(16), 0);
            liveWave = new WaveView(this);
            liveWave.setLayoutParams(wave);
            liveWave.alive(true);
            rows.add(liveWave);
            liveView = Look.text(this, "", 14, Look.TEXT);
            liveView.setPadding(dp(16), dp(10), dp(16), dp(6));
            rows.add(liveView);
            note("Live check: say your wake phrase now. The blades should jump when you talk. Built-in model above " + String.format(Locale.US, "%.2f", threshold) + ", or your voice match at 1.00, wakes Jarvis.");
            updateLive();
        } else liveView = null;
        long lastWake = sp.getLong(WakeWordService.KEY_LAST_WAKE, 0);
        row("Last \"Hey Jarvis\" heard", lastWake == 0 ? "Not yet" : time(lastWake) + String.format(Locale.US, " · score %.2f", sp.getFloat(WakeWordService.KEY_LAST_SCORE, 0)), null);
        String lastCmd = sp.getString(WakeWordService.KEY_LAST_COMMAND, null);
        row("Last command heard", lastCmd == null ? "None yet" : lastCmd.isEmpty() ? "(nothing understood)" : lastCmd, null);
        String log = sp.getString(WakeWordService.KEY_COMMAND_LOG, null);
        java.util.List<String> failed = CommandLog.failed(log);
        if (!failed.isEmpty()) row("Commands that didn't work", String.join("\n", failed.subList(0, Math.min(SHOWN, failed.size()))), false);
        if (log != null && !log.isEmpty()) row("Recent commands", CommandLog.newest(log, SHOWN), log, null);
        String events = sp.getString(CommandLog.KEY_EVENTS, "");
        if (!events.isEmpty()) row("Microphone (listens without words today: " + CommandLog.countToday(sp.getString(CommandLog.KEY_UNHEARD, "")) + ")", CommandLog.newest(events, 4), events, null);
        String listens = sp.getString(SpeechRoute.KEY_LISTENS, ""), hearing = SpeechRoute.summary(listens);
        if (hearing != null) row("Commands heard by each speech engine", hearing + " · live listening is asked first, then the phone's own", listens, null);
        float cpu = sp.getFloat(WakeWordService.KEY_CPU, 0);
        if (cpu > 0) row("Wake word work per 80 ms of audio", String.format(Locale.US, "%.1f ms (%.0f%% of one CPU core)", cpu, cpu / 80f * 100f), null);
        long started = sp.getLong(WakeWordService.KEY_STARTED_AT, 0);
        int startBattery = sp.getInt(WakeWordService.KEY_START_BATTERY, -1);
        if (WakeWordService.running && started > 0 && startBattery >= 0) {
            double hours = (System.currentTimeMillis() - started) / 3600000.0;
            row("Battery since listening started", String.format(Locale.US, "%d%% → %d%% in %.1f h (all phone use, not only Jarvis)", startBattery, batteryNow(), hours), null);
        }
        String err = sp.getString(WakeWordService.KEY_ERROR, null);
        if (err != null) row("Last problem", err, Boolean.FALSE);
        boolean barge = sp.getBoolean(WakeWordService.KEY_BARGE, true);
        toggle("Interrupt Jarvis", barge ? "On · say \"Hey Jarvis\" while it talks or thinks to stop it and give a new command" : "Off · wait until Jarvis finishes", barge, null, v -> { sp.edit().putBoolean(WakeWordService.KEY_BARGE, !barge).apply(); restartWake(); render(); });

        section("Real-time voice");
        boolean liveUse = LiveEars.on(this), liveKey = !LiveEars.key(this).isEmpty();
        toggle("Live listening (online)", LiveEars.status(this), liveUse, liveUse ? (Boolean) LiveEars.usable(this) : null, v -> { LiveEars.setOn(this, !liveUse); restartWake(); render(); });
        if (!liveKey) rows.mainButton("Add a free Gemini key", v -> KeyPaste.askGemini(this, this::render));
        note("Google's real-time speech service hears English, Hindi and Telugu and writes your words while you speak, with your own Gemini key. It gets your voice only from \"Hey Jarvis\" (and the second before it) until you stop talking, never while Jarvis waits. With a free key, Google may use what it hears to improve its products.");
        boolean talks = LiveTalk.on(this), talk = LiveTalk.usable(this);
        toggle("Real-time talk (live mode)", LiveTalk.status(this), talks, talks ? (Boolean) talk : null, v -> { LiveTalk.setOn(this, !talks); render(); });
        note("Say \"start live mode\", then just talk, as on a phone call. Jarvis still asks before it sends or calls. While live mode is on, Google hears whoever talks near the phone and gets what you asked Jarvis to remember, and a picture of the screen when you ask about it, with your Gemini key. \"Stop live mode\" or 90 quiet seconds end it.");
        String blind = Eyes.problem(this);
        row("Jarvis's eyes (camera)", blind == null ? "Ready · point the camera at anything and talk with Jarvis about it" : blind, blind == null);
        button("Open Jarvis's eyes", v -> startActivity(new Intent(this, EyesActivity.class)));
        note("Say \"open your eyes\" or \"look at this\", then ask: \"What is this?\", \"Read this for me\", \"How do I use it?\" While its screen is open, the AI gets a picture about once a second while you speak. No picture is saved. Say \"close your eyes\" or close it to end.");
        String noTranslation = Interpreter.problem(this);
        row("Live translator", noTranslation == null ? "Ready · you and someone else talk, each in your own language, and each reads and hears the other" : noTranslation, noTranslation == null);
        button("Open the live translator", v -> startActivity(new Intent(this, InterpreterActivity.class)));
        note("Say \"translate live between Telugu and Hindi\", \"be my interpreter\" or \"help me talk to him in Tamil\". While its screen is open, Google hears whoever talks near the phone, with your Gemini key. Say \"stop translating\" or close it to end.");
        row("Live typing", sender ? "Ready · your words appear in the text box of any app while you speak" : "Needs Jarvis control (under \"Basics to get started\")", sender);
        note("Tap a message box and say \"start typing\", then just speak. \"New line\", \"delete that\", \"undo\" and \"clear everything\" are done, not typed. \"Send it\" asks you first, \"stop typing\" ends it. It never types into password or card boxes or bank apps, and never a code or a password.");
        boolean caption = LiveCaption.on(this);
        toggle("Live words on the screen", !caption ? "Off" : sender ? "On · your words, \"Thinking…\" and what Jarvis says, at the bottom of any app while you talk; never on the lock screen or over money apps" : "Needs Jarvis control (under \"Basics to get started\")", caption, caption ? (Boolean) sender : null, v -> { LiveCaption.setOn(this, !caption); render(); });
        boolean fastReady = FastEars.installed(this);
        boolean fastUse = FastEars.on(this);
        boolean fastAlways = WakeWordService.prefs(this).getBoolean(EarsChoice.KEY_ALWAYS_FAST, false);
        String fastErr = FastEars.lastError;
        String fastSaid = FastEars.downloading() ? "Downloading… " + FastEars.progress + "%"
                : !fastReady ? "Not downloaded · one-time download of " + (FastEars.totalBytes() / 1_000_000) + " MB (use Wi-Fi). Until then Jarvis uses the Google speech recognizer."
                : !fastUse ? "Off · downloaded; Google hears your commands"
                : fastAlways ? "On for every command · Jarvis acts about half a second after you stop" : "On · used in calls, without internet and with voice ID; Google hears the rest, as it understands Indian accents better";
        if (!fastReady) row("Fast listening (on the phone, no internet)", fastSaid, null);
        else toggle("Use fast listening", fastSaid, fastUse, fastUse ? Boolean.TRUE : null, v -> { FastEars.setOn(this, !fastUse); restartWake(); render(); });
        if (fastErr != null && !fastReady && !FastEars.downloading()) row("Last download problem", fastErr, Boolean.FALSE);
        if (!fastReady && !FastEars.downloading()) button("Download fast listening (" + (FastEars.totalBytes() / 1_000_000) + " MB)", v -> {
            WakeWordService.prefs(this).edit().putBoolean(WakeWordService.KEY_AUTO_FAST, true).apply();
            FastEars.download(this, e -> ui.post(() -> { restartWake(); render(); }));
            pollDownload();
            render();
        });
        if (fastReady) {
            if (fastUse) toggle("Use fast listening for every command", fastAlways ? "On · quickest, and your voice stays on the phone" : "Off · Google hears your commands (more accurate)", fastAlways, null, v -> {
                WakeWordService.prefs(this).edit().putBoolean(EarsChoice.KEY_ALWAYS_FAST, !fastAlways).apply();
                render();
            });
            button("Remove fast listening model", v -> {
                FastEars.remove(this);
                WakeWordService.prefs(this).edit().putBoolean(WakeWordService.KEY_AUTO_FAST, false).apply(); // don't download it again by itself
                restartWake();
                render();
            });
        }
        note("Fast listening is English only and best for short commands. Google understands names and Indian accents better; switch any time.");

        // ---------- 4. Screen jobs ----------
        rows.icon = R.drawable.ic_screen;
        group("screen", "Screen jobs", false);
        boolean sees = ScreenAgent.seeing(this);
        if (!sender) {
            row("Jarvis sees the screen", "Needs Jarvis control", null);
            note("Turn on Jarvis control under \"Basics to get started\" first; then the screen job settings show here.");
        } else toggle("Jarvis sees the screen", sees ? "On · during screen jobs and \"what am I looking at\", a screenshot goes to Gemini (never in money or password apps, never with a password box on screen)"
                : "Off · Jarvis reads only the text on the screen", sees, sees ? Boolean.TRUE : null, v -> { sp.edit().putBoolean(ScreenAgent.KEY_VISION, !sees).apply(); render(); });
        if (sender) {
            int steps = AgentSettings.maxSteps(this);
            String rules = AgentSettings.rules(this);
            boolean keys = WhatsAppSender.keysAllowed();
            row("Screen jobs", "Up to " + steps + " steps per job · " + (rules.isEmpty() ? "no instructions of your own" : "your instructions: " + rules)
                    + (keys ? " · press Volume Down twice to stop a job" : " · to stop jobs with Volume Down twice, turn Jarvis control off and on once (Android asks after an update)"), keys);
            rows.change("Steps per job", String.valueOf(steps), v -> { sp.edit().putInt(AgentSettings.KEY_STEPS, AgentSettings.nextSteps(steps)).apply(); render(); });
            button(rules.isEmpty() ? "Add instructions for screen jobs" : "Change instructions for screen jobs", v -> askAgentRules(rules));
            boolean live = LiveMode.isOn();
            toggle("Live mode", live ? "On · " + (talk ? "just talk, Jarvis answers by voice" : "Jarvis listens without the wake word and answers about your screen") + "; ends after 90 seconds of quiet"
                    : "Off · say \"start live mode\" or switch it on here; " + (talk ? "then just talk: Google hears you in real time" : "your voice goes to speech recognition and each question, with the screen, to your AI"), live, live ? Boolean.TRUE : null, v -> {
                LiveMode.set(!live);
                // Starting: Jarvis begins listening at once (as after "Hey Jarvis") and keeps listening while live mode is on.
                if (!live) try { startActivity(new Intent(this, TalkActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ex) { ErrorLog.ignored("AssistantSetupActivity.live", ex); }
                render();
            });
        }

        // ---------- 5. Always on ----------
        rows.icon = R.drawable.ic_always;
        group("always", "Always on", false);
        section("Battery and background");
        row("Background listening service", WakeWordService.running ? "Running" : "Not running", null);
        row("Open apps from background", JarvisVoiceInteractionService.instance != null ? "Ready (through the assistant)" : "Needs KALKI as default assistant", JarvisVoiceInteractionService.instance != null);
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        boolean unrestricted = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        boolean restricted = false;
        if (Build.VERSION.SDK_INT >= 28) {
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            restricted = am != null && am.isBackgroundRestricted();
        }
        row("Battery setting", restricted ? "Restricted (Jarvis will be stopped)" : unrestricted ? "Unrestricted" : "Optimized (Android may stop Jarvis)", restricted ? Boolean.FALSE : unrestricted);
        button("Open KALKI battery settings", v -> openAppDetails());
        note("Tap Battery, then choose Unrestricted. Motorola may otherwise stop Jarvis in the background.");
        boolean save = sp.getBoolean(WakeWordService.KEY_SAVE_BATTERY, true);
        toggle("Sleep on low battery", save ? "On · stops listening at " + WakeWordService.LOW_BATTERY + "% or with Battery Saver (long-press Home still works)" : "Off · listens even when battery is low", save, null, v -> { sp.edit().putBoolean(WakeWordService.KEY_SAVE_BATTERY, !save).apply(); restartWake(); render(); });
        boolean screenOff = sp.getBoolean(WakeWordService.KEY_SCREEN_OFF, true);
        toggle("Listen while screen is off", screenOff ? "On · works when locked; uses more battery" : "Off · listens only while the screen is on (saves battery)", screenOff, null, v -> { sp.edit().putBoolean(WakeWordService.KEY_SCREEN_OFF, !screenOff).apply(); restartWake(); render(); });

        section("Always on (24/7)");
        long lastCheck = sp.getLong(KeepAlive.KEY_LAST_CHECK, 0L);
        int restarts = sp.getInt(KeepAlive.KEY_RESTARTS, 0);
        row("Watchdog", on ? "On · checks every 15 minutes that Jarvis is listening" + (lastCheck > 0 ? " · last check " + time(lastCheck) : "")
                + (restarts > 0 ? " · restarted it " + restarts + (restarts == 1 ? " time" : " times") : "") : "Off · turns on with Hey Jarvis", on ? Boolean.TRUE : null);
        boolean selfStart = KeepAlive.canStartInBackground(this);
        row("Restarts by itself", selfStart ? "Yes" : "Needs KALKI as default assistant (Android rule). Until then you get a notification: one tap turns listening back on.", selfStart);
        if (!selfStart) button("Choose KALKI as default assistant", v -> openAssistantSettings());
        boolean exact = AutomationStore.canExact(this);
        row("On-time checks and reminders", exact ? "Allowed" : "Not allowed · checks and reminders may be a few minutes late", exact);
        if (!exact && Build.VERSION.SDK_INT >= 31) button("Allow alarms & reminders", v -> {
            try { startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName()))); }
            catch (Exception e) { openAppDetails(); }
        });
        if (!unrestricted) button("Let KALKI run in the background", v -> askBatteryExemption());
        boolean saver = Readiness.powerSave(this);
        row("Battery Saver", saver ? "On · Android pauses background apps, so Hey Jarvis may stop until you turn it off" : "Off", !saver);
        if (saver) button("Open Battery Saver", v -> fixItem("saver"));
        boolean pause = Readiness.mayPauseUnused(this);
        if (Build.VERSION.SDK_INT >= 30) row("Keep permissions if unused", pause ? "Not yet · Android may remove the microphone permission if KALKI looks unused. Turn off \"Pause app activity if unused\"." : "Kept", !pause);
        if (pause) button("Keep KALKI's permissions", v -> {
            Toast.makeText(this, "Turn off \"Pause app activity if unused\" (or \"Remove permissions if app isn't used\")", Toast.LENGTH_LONG).show();
            fixItem("unused");
        });
        boolean dataBlocked = Readiness.dataSaverBlocks(this);
        row("Background data", dataBlocked ? "Blocked by Data Saver · AI answers fail while the screen is off" : "Allowed", !dataBlocked);
        if (dataBlocked) button("Allow background data", v -> {
            Toast.makeText(this, "Turn on \"Unrestricted data\" for KALKI", Toast.LENGTH_LONG).show();
            fixItem("data");
        });
        note("For 24/7 listening: KALKI as default assistant, Battery set to Unrestricted, Battery Saver off, and alarms allowed. Listening still sleeps on low battery if you chose that above.");
        if (PhoneTips.isMoto(Build.MANUFACTURER)) note(PhoneTips.MOTO);

        // ---------- 6. Jarvis speaking in your voice ----------
        rows.icon = R.drawable.ic_person;
        group("myvoice", "Jarvis speaking in your voice", false);
        java.io.File[] recs = VoiceRecordActivity.dir(this).listFiles();
        int recCount = recs == null ? 0 : recs.length;
        row("Jarvis speaking in your voice (step 1: record)", recCount == 0 ? "Not started · read about 140 sentences (30 min); recorded only on that screen" : recCount + " sentences recorded · stored on this phone until you export", recCount >= 100 ? Boolean.TRUE : null);
        button(recCount == 0 ? "Record my voice for Jarvis" : "Continue recording my voice", v -> startActivity(new Intent(this, VoiceRecordActivity.class)));
        boolean mine = MyVoice.installed(this);
        String myVoiceSaid = !mine ? "No voice file yet · after the Colab training, tap Use my voice and pick jarvis-my-voice.zip"
                : (MyVoice.on(this) ? "On · " : "Off · ") + MyVoice.label(this) + " · runs offline on this phone";
        if (mine) toggle("Jarvis speaking in your voice (step 3: use it)", myVoiceSaid, MyVoice.on(this), MyVoice.on(this) ? Boolean.TRUE : null, v -> { MyVoice.setOn(this, !MyVoice.on(this)); render(); });
        else row("Jarvis speaking in your voice (step 3: use it)", myVoiceSaid, null);
        button(mine ? "Load a different voice file" : "Use my voice (pick the voice zip)", v -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                    .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"});
            startActivityForResult(pick, VOICE_PICK);
        });
        if (mine) {
            button("Say hello in my voice", v -> MyVoice.speak(this, "Hello " + WakeWordService.prefs(this).getString(WakeWordService.KEY_NAME, "Boss") + ", this is your voice. How do I sound?", 1.0f,
                    ok -> { if (!ok) Toast.makeText(this, "Your voice file couldn't be loaded. Please load it again.", Toast.LENGTH_LONG).show(); }));
            button("Remove my voice file", v -> { MyVoice.remove(this); render(); });
        }

        // ---------- 7. Memory and lessons ----------
        rows.icon = R.drawable.ic_memory;
        group("memory", "Memory and lessons", false);
        int factCount = Memory.all(this).size();
        row("Things Jarvis remembers about you", factCount == 0 ? "Nothing yet · say \"remember that …\"" : factCount + " · say \"what do you remember\" or \"forget …\"; kept on the phone, shared with your AI service only to understand you", null);
        int[] learned = Learning.counts(this);
        row("What Jarvis learned by itself", learned[0] + learned[1] + learned[2] == 0 ? "Nothing yet · it learns app names you correct (\"wrong app\", \"I meant …\") and screen jobs that worked"
                : learned[0] + " app names · " + learned[1] + " screen jobs · " + learned[2] + " commands it couldn't do · say \"what have you learned\"; kept on the phone", null);
        if (learned[0] + learned[1] + learned[2] > 0) button("Reset what Jarvis learned", v -> new android.app.AlertDialog.Builder(this)
                .setMessage("Forget the app names, screen jobs and missed commands Jarvis learned? Things you asked it to remember stay.")
                .setPositiveButton("Reset", (d, w) -> { Learning.clear(this); FixLast.forgetNames(this); Toast.makeText(this, "Reset", Toast.LENGTH_SHORT).show(); recreate(); })
                .setNegativeButton("Cancel", null).show());
        int lessonCount = Lessons.all(this).size();
        row("Lessons you taught Jarvis", lessonCount == 0 ? "None yet · when Jarvis gets something wrong, say \"that was wrong, do it like this …\" or \"remember, when I say …, do …\""
                : lessonCount + " · say \"list my lessons\" or \"forget lesson 2\"; kept on the phone; never used for payments, and risky steps still ask first", null);
        if (lessonCount > 0) button("See and edit lessons", v -> showLessons());

        // ---------- 8. Advanced ----------
        rows.icon = R.drawable.ic_advanced;
        group("advanced", "Advanced", false);
        section("Phone");
        row("Android version", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")", null);
        row("Device model", Build.MANUFACTURER + " " + Build.MODEL, null);
        row("KALKI app version", appVersion(), null);
        row("Hardware hotword (DSP)", "Not available to normal apps (Android keeps this API for system apps). Jarvis will use a software wake word.", null);

        section("Voice");
        boolean sr = SpeechRecognizer.isRecognitionAvailable(this);
        String srText = sr ? "Available" : "Not available";
        if (Build.VERSION.SDK_INT >= 31) srText += SpeechRecognizer.isOnDeviceRecognitionAvailable(this) ? " · offline engine available" : " · no offline engine";
        ComponentName delegate = JarvisRecognitionService.findDelegate(this);
        if (delegate != null) srText += " · uses " + delegate.getPackageName();
        row("Speech recognition", srText, sr);
        row("Text to speech", ttsStatus, ttsStatus.startsWith("Ready") ? Boolean.TRUE : ttsStatus.startsWith("Checking") ? null : Boolean.FALSE);

        section("Network");
        boolean online = isOnline();
        row("Internet", online ? "Connected" : "Offline", online);

        section("Self-test");
        note("Checks every command on this phone by itself. If Jarvis control is on, it also opens YouTube, searches, scrolls and comes back here (about 15 seconds). It never calls anyone, sets alarms or sends messages.");
        button("Run self-test", v -> {
            Toast.makeText(this, "Self-test running… please don't touch the phone for 15 seconds", Toast.LENGTH_LONG).show();
            new SelfTest(this).run(this::render);
        });
        String st = SelfTest.last(this);
        if (st != null) row("Last self-test", st.trim(), st.contains("\nFAIL ") || st.startsWith("FAIL") ? Boolean.FALSE : Boolean.TRUE);
        note("Hearing test: record everyday commands once in your own voice (or use a computer voice), then Jarvis replays them to the speech engine and counts what it understood. Recordings stay on this phone.");
        button("Hearing test", v -> new HearingTest(this).show());
        String ht = HearingTest.last(this);
        if (ht != null) row("Last hearing test", ht.split("\n", 2)[0], null);

        section("Share results");
        button("Copy report", v -> copyReport());
        note("Paste the report in the KALKI project chat so Claude can see your phone's real results. The report has every section, open or closed.");

        voiceUnlockSection(sender);
        scheduledWhatsAppSection();

        rows.outside();
        rows.alone("Refresh", v -> render());
    }

    /**
     * Top of the screen: which AI answers, its model, which services have a saved key (each keeps its own), and the
     * buttons to change the service, model or key, switch between saved keys, or remove them.
     */
    private void aiSection() {
        boolean ai = GeminiClient.hasKey(this);
        AiProvider.Choice aiChoice = ai ? AiProvider.current(this) : null;
        row("Your AI", ai
                ? aiChoice.provider.title + " · model " + (aiChoice.provider == AiProvider.GEMINI && aiChoice.model.equals(aiChoice.provider.defaultModel()) ? "automatic (newest Flash first)" : aiChoice.model)
                        + " · key saved encrypted on this phone; only your words" + (aiChoice.provider == AiProvider.GEMINI && (LiveEars.on(this) || LiveTalk.on(this)) ? ", your voice while you give a command or talk in live mode" : "") + " (and a screenshot for screen jobs, and what you show Jarvis's eyes) go to " + AiProvider.keyHosts(aiChoice.provider, AiProvider.host(aiChoice))
                : "No key yet · add one so Jarvis can answer any question. Google Gemini's key is free.", ai);
        if (ai) row(AiVoice.label(aiChoice.provider), AiVoice.savedLine(this, aiChoice.provider), true);
        int others = ai ? AiSetupDialogs.otherSaved(this, aiChoice.provider).size() : 0;
        if (LiveEars.key(this).isEmpty()) rows.mainButton("Add a free Gemini key", v -> KeyPaste.askGemini(this, this::render)); // everything live needs it
        button(ai ? "Change AI service" : "Choose AI and paste key", v -> AiSetupDialogs.chooseService(this, this::render));
        button("Paste all my AI keys", v -> KeyPaste.ask(this, this::render));
        if (ai) button("Change " + aiChoice.provider.label + " model", v -> AiSetupDialogs.chooseModel(this, aiChoice.provider, this::render));
        if (ai) button("Change " + aiChoice.provider.label + " key", v -> AiSetupDialogs.askKey(this, aiChoice.provider, this::render));
        if (others > 0) button("Switch to another saved key", v -> AiSetupDialogs.switchSaved(this, this::render));
        if (ai) button(others > 0 ? "Remove all AI keys" : "Remove AI key", v -> { GeminiClient.removeKeyInSetup(this); Toast.makeText(this, others > 0 ? "All AI keys removed from this phone" : "AI key removed from this phone", Toast.LENGTH_SHORT).show(); render(); });
        if (!ai) note("Gemini, ChatGPT, Claude, Grok, OpenRouter, Groq, DeepSeek, Mistral or another. The key stays on this phone; with a paid service you pay that service directly.");
        note("Say \"switch to Claude\" to change by voice, or \"which model are you using\" to hear which key is in use.");
    }

    private void updateLive() {
        ui.removeCallbacks(liveTick);
        if (liveView == null || !WakeWordService.running) return;
        String s = String.format(Locale.US, "Mic level: %.0f dB%s\nBuilt-in model: now %.2f · best in 10 s %.2f\nYour voice match: now %.2f · best in 10 s %.2f (1.00 wakes)",
                WakeWordService.liveDb, WakeWordService.liveDb < -85 ? " (silent?)" : "", WakeWordService.liveScore, WakeWordService.bestScore, WakeWordService.liveMatch, WakeWordService.bestMatch);
        if (!WakeWordService.engineInfo.isEmpty()) s += "\nEngine: " + WakeWordService.engineInfo;
        float id = OwnerVoice.lastScore;
        if (id == SpeakerCheck.TOO_SHORT) s += "\nVoice ID, last check: too short to tell, ignored (say \"Hey Jarvis\" a little slower)";
        else if (!Float.isNaN(id)) s += String.format(Locale.US, "\nVoice ID, last check: %.2f · %s", id, OwnerVoice.lastAccepted ? "you" : "not you, ignored");
        liveView.setText(s);
        liveWave.level(WaveView.ofDb(WakeWordService.liveDb));
        liveText = s.replace("\n", " · ");
        ui.postDelayed(liveTick, 250);
    }

    @Override protected void onPause() { VoiceBus.removeListener(turns); ui.removeCallbacks(liveTick); ui.removeCallbacks(refresh); super.onPause(); }

    /** Opens the page (or asks the permission) for one checklist item. */
    private void fixItem(String key) {
        switch (key) {
            case "mic": requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_REQUEST); return;
            case "wake": if (!WakeWordService.isEnabled(this)) toggleWake(); return;
            case "contacts": requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, CONTACTS_REQUEST); return;
            case "phone": requestPermissions(new String[]{Manifest.permission.CALL_PHONE, Manifest.permission.ANSWER_PHONE_CALLS}, CONTACTS_REQUEST + 1); return;
            case "post": if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, CONTACTS_REQUEST + 4); return;
            case "gemini":
                AiSetupDialogs.chooseService(this, this::render);
                return;
            default: {
                Intent i = Readiness.fix(this, key);
                Toast.makeText(this, SetupHealth.howTo(key), Toast.LENGTH_LONG).show();
                try { startActivity(i != null ? i : new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); }
                catch (Exception e) { openAppDetails(); }
            }
        }
    }

    private void toggleWake() {
        boolean on = !WakeWordService.isEnabled(this);
        if (on && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_REQUEST);
            return;
        }
        WakeWordService.setEnabled(this, on);
        list.postDelayed(this::render, 800);
    }

    private int batteryNow() {
        android.os.BatteryManager bm = (android.os.BatteryManager) getSystemService(BATTERY_SERVICE);
        return bm == null ? -1 : bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY);
    }

    private boolean assistantServiceDeclared() {
        Intent i = new Intent(VoiceInteractionService.SERVICE_INTERFACE).setPackage(getPackageName());
        return !getPackageManager().queryIntentServices(i, 0).isEmpty();
    }

    private void openAssistantSettings() {
        for (String action : new String[]{Settings.ACTION_VOICE_INPUT_SETTINGS, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, Settings.ACTION_SETTINGS}) {
            try { startActivity(new Intent(action)); return; } catch (Exception ex) { ErrorLog.ignored("AssistantSetupActivity.openAssistantSettings", ex); }
        }
        Toast.makeText(this, "Could not open settings", Toast.LENGTH_SHORT).show();
    }

    /** Android's own yes/no dialog; KALKI never changes this setting by itself. */
    private void askBatteryExemption() {
        try { startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()))); }
        catch (Exception e) { openAppDetails(); }
    }

    private void openAppDetails() {
        try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); }
        catch (Exception e) { Toast.makeText(this, "Could not open settings", Toast.LENGTH_SHORT).show(); }
    }

    private boolean isOnline() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm == null || cm.getActiveNetwork() == null) return false;
            NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (Exception e) { return false; }
    }

    private String describeTts(int status) {
        try { return describeTtsUnsafe(status); } catch (Exception e) { return "Not available (" + e.getClass().getSimpleName() + ")"; }
    }

    private String describeTtsUnsafe(int status) {
        if (status != TextToSpeech.SUCCESS || tts == null) return "Not available";
        String engine = tts.getDefaultEngine();
        int en = tts.isLanguageAvailable(new Locale("en", "IN"));
        boolean ok = en >= TextToSpeech.LANG_AVAILABLE;
        return (ok ? "Ready · English (India) voice" : "Ready · English (India) voice missing") + (engine == null ? "" : " · " + engine);
    }

    private String appVersion() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return "?"; }
    }

    private void copyReport() {
        ClipboardManager cb = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cb == null) return;
        String text = rows.report.toString() + (liveView != null && liveText != null ? "\n[Live]\n" + liveText + "\n" : "");
        cb.setPrimaryClip(ClipData.newPlainText("Jarvis report", text));
        Toast.makeText(this, "Report copied", Toast.LENGTH_SHORT).show();
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        render();
    }

    /** Applies a listening setting change at once. */
    private static final int VOICE_PICK = 91;

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != VOICE_PICK || res != RESULT_OK || data == null || data.getData() == null) return;
        final android.net.Uri uri = data.getData();
        String name = "your voice";
        try (android.database.Cursor cur = getContentResolver().query(uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cur != null && cur.moveToFirst()) name = cur.getString(0);
        } catch (Exception ex) { ErrorLog.ignored("AssistantSetupActivity.onActivityResult", ex); }
        final String label = name;
        Toast.makeText(this, "Loading your voice… this can take a minute", Toast.LENGTH_LONG).show();
        new Thread(() -> {
            String err = MyVoice.importZip(this, uri, label);
            runOnUiThread(() -> {
                Toast.makeText(this, err == null ? "Your voice is ready. Tap \"Say hello in my voice\" to try it." : "Couldn't use it: " + err, Toast.LENGTH_LONG).show();
                render();
                restartWake();
            });
        }, "jarvis-voice-import").start();
    }

    /** Refreshes the screen while the fast listening model downloads. */
    private void pollDownload() {
        ui.postDelayed(() -> { if (isFinishing() || isDestroyed()) return; render(); if (FastEars.downloading()) pollDownload(); }, 1000);
    }

    private void restartWake() { if (WakeWordService.isEnabled(this)) WakeWordService.start(this, null); }

    private static String time(long ms) { return DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(ms)); }

    // ---- simple views ----
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    // ---------- scheduled WhatsApp ----------

    /** Everything a scheduled WhatsApp message needs to go out by itself, and what happened to the last ones. */
    private void scheduledWhatsAppSection() {
        section("Scheduled WhatsApp messages");
        boolean wa = Contacts.whatsappPackage(this) != null;
        row("WhatsApp", wa ? "Installed" : "Not found", wa);
        boolean on = WhatsAppSender.isOn(this), running = WhatsAppSender.running();
        row("Jarvis control (presses Send)", on ? (running ? "On and running" : "On, but Android stopped it · turn it off and on again") : "Off · you'll get a \"tap to send\" notification instead", on && running);
        if (!on || !running) button(on ? "Restart Jarvis control" : "Turn on Jarvis control", v -> fixItem("control"));
        boolean exact = AutomationStore.canExact(this);
        row("Alarms & reminders", exact ? "Allowed · sent on the minute" : "Not allowed · may be a few minutes late", exact);
        if (!exact && Build.VERSION.SDK_INT >= 31) button("Allow alarms & reminders", v -> {
            try { startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName()))); }
            catch (Exception e) { openAppDetails(); }
        });
        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
        boolean battery = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        row("Battery unrestricted", battery ? "Yes" : "No · Motorola may stop Jarvis before the message goes", battery);
        if (!battery) button("Let KALKI run in the background", v -> askBatteryExemption());
        boolean notes = JarvisNotifications.isOn(this);
        row("Notification access", notes ? "On · I can send from the lock screen as a reply when that person has a WhatsApp notification" : "Off · needed to send while locked (as a reply to their notification)", notes);
        if (!notes) button("Allow notification access", v -> fixItem("notifications"));
        android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        boolean full = nm == null || Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent();
        row("Show over the lock screen", full ? "Allowed · the screen turns on with \"Unlock to send\"" : "Not allowed · you'll only get a notification", full);
        if (!full) button("Allow full-screen notifications", v -> {
            try { startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + getPackageName()))); }
            catch (Exception e) { openAppDetails(); }
        });
        android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        boolean secure = km != null && km.isDeviceSecure();
        row("Screen lock", secure ? "PIN, pattern or fingerprint" : "None or swipe · I can send while locked", null);
        if (secure) {
            note("While your phone is locked with a PIN or fingerprint, Android lets no app open WhatsApp, and Jarvis never stores "
                    + "or types your PIN for this. So when a message is due on a locked phone: (1) if that person has a WhatsApp "
                    + "notification, I send it as a reply from the lock screen; (2) otherwise the screen turns on with \"Unlock to "
                    + "send\", and one fingerprint touch sends it; (3) or it goes the moment you next unlock (up to 30 minutes).");
            note("To send with no touch at all, let Smart Lock keep the phone unlocked when it's safe: Settings → Security → "
                    + "Smart Lock (or \"Extend Unlock\"), then Trusted devices (your watch or earbuds), Trusted places (home) or "
                    + "On-body detection where your phone has it. While Smart Lock keeps it unlocked, I send by myself.");
            button("Open Smart Lock settings", v -> {
                Toast.makeText(this, "Tap Smart Lock (or Extend Unlock). It may ask for your PIN.", Toast.LENGTH_LONG).show();
                try { startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS)); } catch (Exception e) { openAppDetails(); }
            });
        }
        int waiting = ScheduledSender.pending(this).size();
        row("Waiting to be sent", waiting == 0 ? "None" : String.valueOf(waiting), null);
        java.util.List<String> log = ScheduledLog.lines(this, 15);
        if (log.isEmpty()) note("No scheduled messages yet. What happens to each one shows here, step by step.");
        else {
            note("What happened (newest first):");
            StringBuilder all = new StringBuilder();
            for (String l : log) { note(l); all.append(l).append('\n'); }
            rows.report.append("\nScheduled WhatsApp log:\n").append(all);
            button("Copy this log", v -> {
                android.content.ClipboardManager cb = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                java.util.List<String> lines = ScheduledLog.lines(this, ScheduledLog.MAX);
                if (cb != null) cb.setPrimaryClip(android.content.ClipData.newPlainText("Scheduled WhatsApp log", String.join("\n", lines)));
                Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
            });
        }
    }

    // ---------- voice unlock ----------

    private void voiceUnlockSection(boolean control) {
        section("Voice unlock");
        String m = VoiceUnlock.mode(this);
        String state = VoiceUnlock.MODE_SECRET.equals(m) ? "On · you say your secret password; the PIN is saved encrypted"
                : "Off";
        row("Unlock by voice (\"Hey Jarvis, unlock my phone\")", state + (control || VoiceUnlock.MODE_OFF.equals(m) ? "" : " · needs Jarvis control"),
                VoiceUnlock.MODE_OFF.equals(m) ? null : control);
        rows.warning("Security warning: voice unlock is weaker than your lock screen. Anyone nearby can hear what you say, and a "
                + "recording of your voice can be played back to unlock the phone. Keep it off unless you need it hands-free, "
                + "and never use it in public.");
        note("Works only with a number PIN lock. After a restart Android always asks for the PIN once. After "
                + VoiceUnlock.MAX_WRONG + " wrong tries, voice unlock waits until you unlock the phone yourself.");
        button(VoiceUnlock.MODE_SECRET.equals(m) ? "Change secret password or PIN" : "Use: a secret password", v -> {
            if (VoiceUnlock.MODE_SECRET.equals(m)) { secretDialog(); return; }
            confirm("Unlock with a secret password?", "Your PIN is saved encrypted in the phone's secure hardware, and Jarvis types it "
                    + "when it hears your password.\n\nRisk: someone who hears or records you saying the password can unlock your phone. "
                    + "Pick words you never say in other sentences.", this::secretDialog);
        });
        if (!VoiceUnlock.MODE_OFF.equals(m)) button("Turn off voice unlock", v -> { VoiceUnlock.turnOff(this); Toast.makeText(this, "Voice unlock is off. The saved PIN was deleted.", Toast.LENGTH_LONG).show(); render(); });
    }

    private void confirm(String title, String message, Runnable yes) {
        new android.app.AlertDialog.Builder(this).setTitle(title).setMessage(message)
                .setPositiveButton("Turn on", (d, w) -> yes.run()).setNegativeButton("Cancel", null).show();
    }

    private void secretDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(4), dp(24), 0);
        android.widget.EditText word = new android.widget.EditText(this);
        word.setHint("Secret password, e.g. blue mango");
        word.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        android.widget.EditText pin = new android.widget.EditText(this);
        pin.setHint("Your phone's lock screen PIN");
        pin.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        android.widget.EditText pin2 = new android.widget.EditText(this);
        pin2.setHint("PIN again");
        pin2.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        for (android.view.View f : new android.view.View[]{word, pin, pin2}) box.addView(f, Look.wide(dp(8)));
        boolean onPhone = FastEars.on(this) || PhoneRecognizer.offlineOnly(this);
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this)
                .setTitle("Secret password")
                .setMessage("Say this password to unlock. Jarvis keeps only a scrambled copy of it, and keeps the PIN encrypted in the phone's secure key store. Anyone who hears and repeats the password can unlock your phone."
                        + (onPhone ? "" : "\n\nFast listening is off, so your phone's speech app hears the password and may send it over the internet. Turn fast listening on to keep it on the phone."))
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    String p1 = pin.getText().toString(), p2 = pin2.getText().toString();
                    String err = !p1.equals(p2) ? "The two PINs are different." : VoiceUnlock.useSecret(this, word.getText().toString(), p1);
                    word.setText(""); pin.setText(""); pin2.setText("");
                    Toast.makeText(this, err == null ? "Voice unlock is on. Say \"Hey Jarvis, unlock my phone\"." : err, Toast.LENGTH_LONG).show();
                    render();
                })
                .setNegativeButton("Cancel", null)
                .create();
        dialog.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE); // no screenshot or screen recording of the PIN
        dialog.show();
    }

    /** The owner's standing instructions for screen jobs (AgentSettings); they never outrank the safety rules. */
    private void askAgentRules(String now) {
        android.widget.EditText box = new android.widget.EditText(this);
        box.setHint("For example: prefer YouTube Music for songs; always use dark mode");
        box.setText(now);
        new android.app.AlertDialog.Builder(this)
                .setTitle("Instructions for screen jobs")
                .setMessage("Jarvis follows these during screen jobs. Safety rules still win: money apps stay off, and sending, paying or deleting still asks you first.")
                .setView(Look.inBox(box))
                .setPositiveButton("Save", (d, w) -> {
                    WakeWordService.prefs(this).edit().putString(AgentSettings.KEY_RULES, AgentSettings.cleanRules(box.getText().toString())).apply();
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** The lessons, newest first: tap one to change its right steps or delete it. */
    private void showLessons() {
        final java.util.List<Lessons.Lesson> all = Lessons.all(this);
        java.util.Collections.reverse(all);
        if (all.isEmpty()) { recreate(); return; }
        String[] items = new String[all.size()];
        for (int i = 0; i < all.size(); i++) items[i] = all.get(i).id + ". \"" + all.get(i).when + "\" → " + all.get(i).describe();
        new android.app.AlertDialog.Builder(this).setTitle("Lessons")
                .setAdapter(Look.choices(this, items), (d, which) -> editLesson(all.get(which)))
                .setNegativeButton("Close", null)
                .setNeutralButton("Delete all", (d, w) -> new android.app.AlertDialog.Builder(this).setMessage("Delete all " + all.size() + " lessons?")
                        .setPositiveButton("Delete", (d2, w2) -> { Lessons.clear(this); recreate(); }).setNegativeButton("Cancel", null).show())
                .show();
    }

    private void editLesson(Lessons.Lesson l) {
        final android.widget.EditText box = new android.widget.EditText(this);
        box.setText(l.replays() ? String.join(", then ", l.steps) : l.meaning);
        new android.app.AlertDialog.Builder(this).setTitle("When I say \"" + l.when + "\"")
                .setMessage(l.wrong.isEmpty() ? "What Jarvis should do:" : "Wrong before: " + l.wrong + "\nWhat Jarvis should do:")
                .setView(Look.inBox(box))
                .setPositiveButton("Save", (d, w) -> {
                    Lessons.Taught t = Lessons.edit(this, l, box.getText().toString().replace(", then ", " and then "));
                    Toast.makeText(this, t.refused != null ? t.refused : "Saved", Toast.LENGTH_LONG).show();
                    showLessons();
                })
                .setNeutralButton("Delete", (d, w) -> { Lessons.forget(this, l); Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show(); showLessons(); })
                .setNegativeButton("Cancel", null).show();
    }

    // ---- the list (SetupList) ----

    private void section(String name) { rows.section(name); }

    private void group(String key, String name, boolean openByDefault) { rows.group(key, name, openByDefault); }

    private void note(String words) { rows.note(words); }

    /** Lines of the command log on the screen; the copied report has all {@link CommandLog#MAX}. */
    private static final int SHOWN = 12;

    /** ok: true = fine, false = it needs a look, null = only to know. */
    private void row(String label, String value, Boolean ok) { rows.row(label, value, value, ok); }

    /** The same with more in the copied report than on the screen. */
    private void row(String label, String value, String forReport, Boolean ok) { rows.row(label, value, forReport, ok); }

    private void toggle(String label, String value, boolean on, Boolean ok, View.OnClickListener tap) { rows.toggle(label, value, on, ok, tap); }

    private void button(String label, View.OnClickListener tap) { rows.button(label, tap); }
}
