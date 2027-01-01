package com.growthos.jarvis;

import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.SystemClock;

/**
 * The live translator on the phone: joins {@link Interpret} to the microphone that {@link WakeWordService} holds, and to
 * its screen ({@link InterpreterActivity}). It is on only while that screen is in front, so nobody is heard without seeing
 * it. It uses the owner's own Gemini key; nothing of the talk is saved, and nothing said in it can do anything on the phone.
 */
final class Interpreter implements Interpret.Host {
    /** Settings: the owner's language, the one of whom they talked with last, and whether translations are spoken. */
    static final String KEY_OWNER = "translator_owner", KEY_OTHER = "translator_other", KEY_ALOUD = "translator_aloud";
    /** Nobody spoke for so long: the microphone closes. */
    static final long IDLE_MS = 10 * 60_000L;
    /** After Google refused a second connection, or translated nothing on one, the one for both directions does for this long. */
    private static final long ONE_MS = 10 * 60_000L;
    /** What it refused is tried again the next day. */
    private static final long DAY_MS = 24 * 60 * 60_000L;
    /** The microphone comes within a second or two, on an old phone that has to start everything first within five. */
    private static final long SOON_MS = 6000;
    /** Checks in a row (one a second) that found the microphone taken by another app. */
    private static final int TAKEN = 3;
    /** What the microphone gives then (dBFS). */
    private static final float SILENCE = -110f;
    private static final String NO_MIC = "Jarvis can't use the microphone now.", MIC_TAKEN = "Another app is using the microphone.";

    /** Main thread. */
    interface Screen {
        void words(String owner, String other, boolean over);
        void state(Interpret.State state);
        /** The translator stopped. why = for the owner to read, null when they asked for it. */
        void ended(String why);
    }

    /** The screen in front that wants translations, or null. */
    private static volatile Screen screen;
    private static volatile Interpreter current;
    private static volatile boolean aloud;
    /** How often a screen asked for the microphone, and when Jarvis last said "just talk, I'll translate". Changed on the main thread. */
    private static volatile int asked;
    private static long announcedAt;
    /** What Google accepts with this key ({@link InterpretLine#way}), for two connections and for the one that does both, and since when that is known; when it refused a second one. */
    private static volatile String key = "";
    private static volatile int two, both;
    private static volatile long knownSince, oneSince = -ONE_MS;

    private final WakeWordService s;
    private final String owner, other;
    private final Interpret talk;
    /** What each connection was made with. */
    private final int[] ways = new int[3];
    private final VoiceLevel level;
    /** For which of the {@link #asked} times it works. */
    private final int no = asked;
    private volatile boolean earphones;
    private long watchedAt;
    private int taken;
    /** What its screen says when it ended without a fault. */
    private volatile String ending = "Paused.";

    private Interpreter(WakeWordService s, VoiceLevel level) {
        this.s = s;
        this.level = level;
        owner = owner(s);
        other = other(s);
        look();
        String k = LiveEars.key(s);
        long now = SystemClock.elapsedRealtime();
        if (!k.equals(key) || now - knownSince > DAY_MS) { key = k; two = both = 0; knownSince = now; oneSince = -ONE_MS; } // another key may do more
        talk = new Interpret(this, new TalkVoice(s), level, SystemClock::elapsedRealtime, now - oneSince < ONE_MS);
    }

    // ---- Settings ----

    /** The owner's language: the one they chose, else the one they want answers in. */
    static String owner(Context c) {
        String answers = WakeWordService.prefs(c).getString(AnswerLanguage.KEY, "");
        String l = WakeWordService.prefs(c).getString(KEY_OWNER, answers.isEmpty() ? "en" : answers);
        return InterpretWords.knows(l) ? l : "en";
    }

    static String other(Context c) {
        String mine = owner(c), l = WakeWordService.prefs(c).getString(KEY_OTHER, "hi");
        return InterpretWords.knows(l) && !l.equals(mine) ? l : "en".equals(mine) ? "hi" : "en";
    }

    /** Other languages from now on, also in the middle of a talk. */
    static void languages(Context c, String owner, String other) {
        WakeWordService.prefs(c).edit().putString(KEY_OWNER, owner).putString(KEY_OTHER, other).apply();
        WakeWordService s = WakeWordService.running();
        if (current == null || screen == null || s == null) return;
        s.session.start(SystemClock.elapsedRealtime()); // it may have been open for hours
        WakeWordService.interruptNow(); // the next listen begins with them
    }

    static boolean aloud(Context c) { return aloud = WakeWordService.prefs(c).getBoolean(KEY_ALOUD, true); }

    static void setAloud(Context c, boolean on) { WakeWordService.prefs(c).edit().putBoolean(KEY_ALOUD, aloud = on).apply(); }

    /** Why it can't work now, for people, or null. */
    static String problem(Context c) {
        if (LiveEars.phoneOnly(c)) return "Live translation needs Google, and you chose that every word is heard on the phone only (fast listening for every command, in Jarvis setup).";
        if (LiveEars.key(c).isEmpty()) return "Live translation needs a Gemini key. It is free: add it in Jarvis setup under AI service and key.";
        return GeminiClient.online(c) ? null : "Live translation needs the internet.";
    }

    // ---- On and off (main thread) ----

    /** "Translate live between Telugu and Hindi": opens the screen, which begins it. */
    static void ask(WakeWordService s, String heard, String[] two) {
        String no = s.phoneLocked() ? "Please unlock your phone first." : problem(s);
        String names = InterpretWords.name(two[0]) + " and " + InterpretWords.name(two[1]);
        s.remember(heard, "live translator, " + names + (no == null ? "" : ": not now, " + no));
        if (no != null) { s.say("Boss, " + Character.toLowerCase(no.charAt(0)) + no.substring(1), s::endInteraction); return; }
        languages(s, two[0], two[1]);
        announcedAt = SystemClock.elapsedRealtime();
        QuickAct.open(s, "Okay Boss. " + names + ": just talk, I'll translate.", new Intent(s, InterpreterActivity.class));
    }

    /** True while its screen is in front: the next listen is the translator's. */
    static boolean on() { return screen != null; }

    /** The screen is in front: it listens from now on, or once Jarvis has said its sentence. */
    static void begin(Context c, Screen front) {
        screen = front;
        int no = ++asked;
        aloud(c);
        if (LiveMode.isOn()) { LiveMode.set(false); front.state(Interpret.State.CONNECTING); later(() -> { if (screen == front) listen(c, front); }, 0); } // live mode ends its own listening first
        else listen(c, front);
        later(() -> waits(c, front, no, true), SOON_MS);
    }

    private static void listen(Context c, Screen front) {
        WakeWordService s = WakeWordService.running();
        long now = SystemClock.elapsedRealtime();
        boolean busy = s != null && s.mode == WakeWordService.Mode.RESPONDING;
        if (busy) {
            s.session.start(now);
            if (s.afterSpeech == null || now - announcedAt > SOON_MS) WakeWordService.interruptNow(); // else once Jarvis has said his sentence
            announcedAt = 0;
        }
        // Also when he is busy: with "Hey Jarvis" off he may have been told to stop a moment ago, and only this starts him again.
        if (!WakeWordService.start(c, WakeWordService.ACTION_LISTEN_NOW) && !busy) stopped(NO_MIC);
    }

    /** Nobody looks at "Connecting…" for ever: when the microphone hasn't come it is asked for once more, then the screen says so. */
    private static void waits(Context c, Screen front, int no, boolean again) {
        if (screen != front || no != asked || current != null) return;
        WakeWordService s = WakeWordService.running();
        boolean speaks = s != null && s.mode == WakeWordService.Mode.RESPONDING && s.afterSpeech != null; // it begins after that
        if (!speaks && !again) { stopped(NO_MIC); return; }
        if (!speaks) listen(c, front);
        later(() -> waits(c, front, no, speaks && again), SOON_MS);
    }

    /** On the main thread, also when the service has just been stopped. */
    private static void later(Runnable r, long ms) { new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(r, ms); }

    /** Jarvis ended a turn and doesn't go on listening: a screen that waits for the microphone hears why. Main thread. */
    static void notNow(WakeWordService s) {
        if (screen == null || current != null) return;
        if (s.phoneLocked()) stopped("Unlock the phone first.");
        else if (!ListenPolicy.micHears(s.audioMode(), WhatsAppSender.running())) stopped("The microphone is needed for your call.");
    }

    /** Another app has the microphone. Main thread. */
    static void taken() { stopped(MIC_TAKEN); }

    /** The microphone broke off or couldn't be opened. What the two say must not reach other ears that take it for commands. Main thread. */
    static void noMic(WakeWordService s) {
        stopped(NO_MIC);
        deaf(s);
    }

    /** The screen has gone: the microphone is Jarvis's again, and he waits for "Hey Jarvis". */
    static void end(Screen front) {
        if (screen != front) return;
        screen = null;
        WakeWordService s = WakeWordService.running();
        if (s == null) return;
        s.session.end();
        if (current != null) WakeWordService.interruptNow();
    }

    /** The voice is silent at once; what comes next is spoken again. */
    static void hush() {
        Interpreter t = current;
        if (t != null) t.talk.hush();
    }

    // ---- For the microphone's owner ----

    /** The translator's ears, or null when the phone has no speaker for it now. Audio thread. */
    static Hearing open(WakeWordService s, VoiceLevel level) {
        Interpreter t;
        try { current = t = new Interpreter(s, level); }
        catch (RuntimeException e) {
            ErrorLog.ignored("Interpreter.open", e);
            s.main.post(() -> { stopped("The phone's speaker is busy."); deaf(s); });
            return null;
        }
        if (screen == null) s.main.post(() -> deaf(s)); // it was closed in this very moment
        return t.talk;
    }

    /** Nothing more is heard until "Hey Jarvis". Main thread. */
    private static void deaf(WakeWordService s) {
        s.session.end();
        WakeWordService.interruptNow();
    }

    /** It ended by itself. Main thread. */
    static void ended(WakeWordService s, Interpret t) {
        if (current == null || current.talk != t) return;
        String how = current.ending;
        current = null;
        s.session.end(); // the two may go on talking, and none of that is a command
        boolean here = s.mode == WakeWordService.Mode.RESPONDING && !s.stopping;
        if (t.why() != null) {
            String why = "Translation stopped: " + LiveEars.reason(t.why()) + ".";
            s.remember("", "live translator stopped (" + LiveEars.reason(t.why()) + ")");
            stopped(why);
            if (here) s.say("Sorry Boss. " + why, s::endInteraction);
        } else if (t.stopped()) {
            stopped(null);
            if (here) s.say("Okay Boss, no more translating.", s::endInteraction);
        } else {
            stopped(how);
            if (here) s.endInteraction();
        }
    }

    private static void stopped(String why) {
        Screen front = screen;
        screen = null;
        if (front != null) front.ended(why);
    }

    /** Something else stopped it (the pause button, a new command). A change of languages goes on in a moment. */
    @Override public void closed() {
        String how = talk.report(), with = InterpretLine.name(talk.one() ? both : two, talk.one());
        later(() -> { if (!how.isEmpty()) s.remember("", "live translator: " + how + ", " + with); }, 0);
        later(() -> {
            if (current != this) return;
            current = null;
            if (no == asked) stopped(ending); // else its screen was opened again meanwhile, and the next one is on its way
        }, 2000);
    }

    // ---- For the translator (audio thread) ----

    @Override public Interpret.Line open(int into) {
        return new InterpretLine(key, InterpretLine.way(ways[into] = into == Interpret.BOTH ? both : two, into, owner, other));
    }

    @Override public boolean failed(int into, LiveHearing.Why why, boolean more) {
        if (more && (why == LiveHearing.Why.REFUSED || why == LiveHearing.Why.NOT_SERVED) && ways[into] + 1 < (into == Interpret.BOTH ? InterpretLine.BOTH_WAYS : InterpretLine.WAYS)) {
            if (into == Interpret.BOTH) both = ways[into] + 1; else two = ways[into] + 1;
            return true;
        }
        if (more && (why == LiveHearing.Why.DROPPED || why == LiveHearing.Why.NO_CONNECTION || why == LiveHearing.Why.SLOW || why == LiveHearing.Why.SILENT)) return true;
        if (into == Interpret.BOTH) oneSince = -ONE_MS; // that one doesn't work either: two are tried again the next time
        else if (why == LiveHearing.Why.LIMIT || why == LiveHearing.Why.SILENT) oneSince = SystemClock.elapsedRealtime();
        return false;
    }

    @Override public boolean earphones() { return earphones; }

    @Override public boolean aloud() { return aloud; }

    @Override public boolean stops(String words) {
        String end = words.substring(Math.max(0, words.length() - 80)), w = TeluguScript.latin(HindiScript.latin(end));
        return InterpretWords.stop(w) || VoiceCommand.endsWithStop(w);
    }

    @Override public int whose(String words, String language) {
        Boolean mine = InterpretWords.spokenIn(words, language, owner, other);
        return mine == null ? -1 : mine ? Interpret.OWNER : Interpret.OTHER;
    }

    @Override public void words(String owner, String other, boolean over) { show(front -> front.words(owner, other, over)); }

    @Override public void state(Interpret.State state) { show(front -> front.state(state)); }

    private void show(java.util.function.Consumer<Screen> what) {
        s.main.post(() -> {
            Screen front = screen;
            if (front != null && current == this) what.accept(front);
        });
    }

    private boolean ends(String how) {
        ending = how;
        return false;
    }

    private void look() {
        AudioManager am = (AudioManager) s.getSystemService(Context.AUDIO_SERVICE);
        earphones = am != null && PhoneSound.earphones(am);
    }

    @Override public boolean goOn(long quietMs) {
        if (screen == null || s.phoneLocked()) return false;
        if (!ListenPolicy.micHears(s.audioMode(), WhatsAppSender.running())) return ends("Paused for your call.");
        if (quietMs > IDLE_MS) return ends("Paused: nobody spoke for " + IDLE_MS / 60_000 + " minutes.");
        taken = s.sound.silenced() && level.db() < SILENCE ? taken + 1 : 0;
        if (taken >= TAKEN) return ends(MIC_TAKEN);
        look();
        long now = SystemClock.elapsedRealtime();
        if (now - watchedAt < WakeWordService.RESPONSE_WATCHDOG_MS / 3) return true;
        watchedAt = now;
        s.main.post(() -> {
            if (current != this || s.mode != WakeWordService.Mode.RESPONDING) return; // it ended meanwhile
            s.main.removeCallbacks(s.watchdog); // a long talk isn't cut off
            s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
        });
        return true;
    }
}
