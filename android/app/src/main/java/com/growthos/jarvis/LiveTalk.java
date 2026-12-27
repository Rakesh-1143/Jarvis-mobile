package com.growthos.jarvis;

import android.content.Context;
import android.os.SystemClock;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;

/**
 * Real-time talk while live mode is on ({@link LiveMode}): joins {@link Talk} to the phone. It uses the owner's own Gemini
 * key (Google's real-time voice model is part of the free tier) and is only there between "start live mode" and its end.
 * When it can't be used (off in Jarvis setup, no key, no internet, a used-up limit), live mode works as before.
 */
final class LiveTalk implements Talk.Host {
    static final String KEY_ON = "live_talk_on";
    /** What Jarvis said about a job goes to the other side up to this length. */
    private static final int TOLD = 300;

    private static final LiveRest rest = new LiveRest();
    /** The service refused the voice or the way the functions were described: ask for less from now on. */
    private static volatile boolean plain;
    private static volatile LiveTalk current;

    private final WakeWordService s;
    private final Talk talk;
    /** What Jarvis had said last when the job began. */
    private volatile String saidBefore = "";
    private volatile String refused;
    private long watchedAt;

    private LiveTalk(WakeWordService s, VoiceLevel level) {
        this.s = s;
        talk = new Talk(this, new TalkVoice(s), level, SystemClock::elapsedRealtime);
    }

    static boolean on(Context c) { return WakeWordService.prefs(c).getBoolean(KEY_ON, true); }

    static void setOn(Context c, boolean on) {
        WakeWordService.prefs(c).edit().putBoolean(KEY_ON, on).apply();
        if (!on) stop();
    }

    /** True when live mode will be real-time talk: switched on, a Gemini key that works, and sound may leave the phone. */
    static boolean usable(Context c) { return on(c) && !LiveEars.phoneOnly(c) && !LiveEars.key(c).isEmpty() && rest.resting(LiveEars.print(c), SystemClock.elapsedRealtime()) == null; }

    /** True when the next listen of live mode can be real-time talk. */
    static boolean ready(Context c) { return LiveMode.isOn() && usable(c) && GeminiClient.online(c); }

    /** Live mode began: connects in the background while Jarvis still says so. True when it will be real-time talk. */
    static boolean start(WakeWordService s) {
        if (!ready(s)) return false;
        Speed.AI.execute(() -> { synchronized (LiveTalk.class) { if (current == null && LiveMode.isOn()) current = make(s, s.ears.level); } });
        return true;
    }

    /** The talk goes on, or begins; null when Android has no speaker for it now. Audio thread. */
    static synchronized Hearing open(WakeWordService s, VoiceLevel level) {
        if (current == null) current = make(s, level);
        if (current == null) return null;
        current.talk.begin(current.outcome());
        return current.talk;
    }

    private static LiveTalk make(WakeWordService s, VoiceLevel level) {
        try { return new LiveTalk(s, level); }
        catch (RuntimeException e) {
            ErrorLog.ignored("LiveTalk.make", e);
            rest.failed(LiveHearing.Why.NO_SPEAKER, LiveEars.print(s), SystemClock.elapsedRealtime());
            return null;
        }
    }

    /** Live mode is over, or goes on without this because it gave up. */
    static synchronized void stop() {
        if (current != null) current.talk.hangUp();
        current = null;
    }

    static boolean running() { return current != null; }

    /** For Jarvis setup: how real-time talk is doing now. */
    static String status(Context c) {
        if (!on(c)) return "Off · live mode answers one question after another, with the phone's voice";
        if (LiveEars.phoneOnly(c)) return "Not used, as fast listening hears everything on the phone";
        if (LiveEars.key(c).isEmpty()) return "Needs a Gemini key (free, under \"AI key\")";
        LiveHearing.Why why = rest.resting(LiveEars.print(c), SystemClock.elapsedRealtime());
        return why == null ? "On · in live mode Jarvis answers by voice within about a second, and you can talk over it"
                : "Resting: " + LiveEars.reason(why) + ". Until then live mode answers one question after another";
    }

    // ---- Jobs for the phone (main thread) ----

    /** Runs what the talk asked for, exactly like a command after "Hey Jarvis": the phone answers, and asks before it sends or calls. */
    static void run(WakeWordService s, Talk.Job job) {
        LiveTalk t = current;
        if (t != null) t.saidBefore = s.lastSpoken;
        s.lastStep = null;
        s.sessionListen = false; // clearly meant for Jarvis, not the TV
        s.softWake = false;
        goesOn(s);
        VoiceBus.heard(job.words);
        VoiceBus.state("Thinking");
        if (job.screen) s.commands.execute(job.words, new VoiceCommand(VoiceCommand.Type.SCREEN_LOOK, job.words), Collections.singletonList(job.words), null, false);
        else s.talk.handleCommand(Collections.singletonList(job.words));
    }

    /** Someone just spoke. The conversation stays open as long as live mode, also when it began with a button (a minute after each command). */
    private static void goesOn(WakeWordService s) {
        if (!LiveMode.isOn()) return;
        LiveMode.touch();
        s.session.start(SystemClock.elapsedRealtime());
    }

    /** The job wasn't done, and why. */
    static void refuse(String why) {
        LiveTalk t = current;
        if (t != null) t.refused = why;
    }

    /** What came of the last job, for the other side. */
    private String outcome() {
        String no = refused;
        refused = null;
        return talk.job() == null ? null : no != null ? "Not done: " + no : told(s.lastStep, s.lastSpoken, saidBefore);
    }

    /**
     * What the other side is told about a job that is over, so it can go on from there: what the phone said, without long
     * numbers. Nothing of what the phone read out from messages, notes, the calendar or the screen. step = the last thing
     * it did, null when it isn't known. Plain Java, unit-tested.
     */
    static String told(VoiceCommand.Type step, String said, String saidBefore) {
        if (said.isEmpty() || said.equals(saidBefore)) return "Done.";
        if (step == null || step == VoiceCommand.Type.REPEAT || VoiceCommand.isPrivate(step)) return "The phone answered the owner itself. What it said is private.";
        String masked = ScreenControl.maskForAi(said);
        return "The phone told the owner: " + (masked.length() > TOLD ? masked.substring(0, TOLD) + "…" : masked);
    }

    // ---- For the talk (audio thread) ----

    @Override public Talk.Line open(String soFar) {
        android.content.SharedPreferences p = WakeWordService.prefs(s);
        String language = p.getString(AnswerLanguage.KEY, "");
        return new TalkLine(LiveEars.key(s), TalkLine.rules(p.getString(WakeWordService.KEY_NAME, "Boss"), new SimpleDateFormat("EEEE d MMMM yyyy, h:mm a", Locale.ENGLISH).format(new Date()),
                p.getString(WakeWordService.KEY_CITY, ""), "hi".equals(language) ? "Hindi" : "te".equals(language) ? "Telugu" : "", Memory.forPrompt(s), soFar), plain);
    }

    @Override public boolean failed(LiveHearing.Why why, boolean more) {
        if (more && why == LiveHearing.Why.REFUSED && !plain) { plain = true; return true; }
        if (more && (why == LiveHearing.Why.DROPPED || why == LiveHearing.Why.NO_CONNECTION || why == LiveHearing.Why.SLOW)) return true;
        rest.failed(why, LiveEars.print(s), SystemClock.elapsedRealtime());
        return false;
    }

    @Override public void connected(long ms) { s.main.post(() -> s.remember("", String.format(Locale.ROOT, "real-time talk: connected in %.1f s", ms / 1000f))); }

    @Override public void worked() { rest.worked(); }

    @Override public boolean own(String words) {
        String w = TeluguScript.latin(HindiScript.latin(words));
        return Boolean.FALSE.equals(LiveMode.command(w)) || VoiceCommand.isTurnOff(w) || VoiceCommand.endsWithStop(w);
    }

    @Override public void thinking() { s.main.post(() -> VoiceBus.state("Thinking")); }

    @Override public void quiet() { s.main.post(() -> VoiceBus.state("Ready")); }

    @Override public void saying(String words, int to) { s.main.post(() -> VoiceBus.saying(words, to)); }

    @Override public void late(String owner) { s.main.post(() -> VoiceBus.late(owner)); }

    @Override public void turn(String owner, String jarvis, long afterMs) {
        s.main.post(() -> {
            LiveMode.touch();
            s.remember(owner, String.format(Locale.ROOT, "answered in real-time talk, %.1f s after the last word", afterMs / 1000f));
            if (jarvis.isEmpty()) return;
            s.lastSpoken = jarvis;
            GeminiClient.noteAnswered(owner, jarvis);
        });
    }

    @Override public boolean goOn(long quietMs) {
        if (!LiveMode.isOn()) { stop(); return false; }
        // A video or music out loud can't be told from the owner: after a while "Hey Jarvis" is needed again (Conversation).
        if (s.phoneLocked() || !ListenPolicy.micHears(s.audioMode(), WhatsAppSender.running()) || quietMs > ActiveSession.LOUD_MS && s.sound.loud()) return false;
        long now = SystemClock.elapsedRealtime();
        boolean watch = now - watchedAt > WakeWordService.RESPONSE_WATCHDOG_MS / 3;
        if (watch) watchedAt = now;
        if (watch || quietMs < 1500) s.main.post(() -> {
            if (!s.asrWanted || s.mode != WakeWordService.Mode.RESPONDING) return; // it ended meanwhile
            if (quietMs < 1500) goesOn(s);
            s.main.removeCallbacks(s.watchdog); // a long talk isn't cut off
            s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
        });
        return true;
    }
}
