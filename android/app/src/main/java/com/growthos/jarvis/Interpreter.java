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
    /** After Google refused a second connection, one does for this long. */
    private static final long ONE_MS = 10 * 60_000L;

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
    /** Which of {@link InterpretLine#MODELS} this key can use; the service refused the extra settings; it refused a second connection then. */
    private static volatile int model;
    private static volatile boolean plain;
    private static volatile long oneSince = -ONE_MS;

    private final WakeWordService s;
    private final String owner, other;
    private final Interpret talk;
    /** What each connection was made with. */
    private final int[] models = new int[3];
    private final boolean[] plains = new boolean[3];
    private volatile boolean earphones;
    private long watchedAt;

    private Interpreter(WakeWordService s, VoiceLevel level) {
        this.s = s;
        owner = owner(s);
        other = other(s);
        look();
        talk = new Interpret(this, new TalkVoice(s), level, SystemClock::elapsedRealtime, SystemClock.elapsedRealtime() - oneSince < ONE_MS);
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
        if (current == null || s == null) return;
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
        QuickAct.open(s, "Okay Boss. " + names + ": just talk, I'll translate.", new Intent(s, InterpreterActivity.class));
    }

    /** True while its screen is in front: the next listen is the translator's. */
    static boolean on() { return screen != null; }

    /** The screen is in front: it listens from now on, or once Jarvis has said its sentence. */
    static void begin(Context c, Screen front) {
        screen = front;
        aloud(c);
        if (LiveMode.isOn()) { LiveMode.set(false); front.state(Interpret.State.CONNECTING); new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> { if (screen == front) listen(c, front); }); } // live mode ends its own listening first
        else listen(c, front);
    }

    private static void listen(Context c, Screen front) {
        WakeWordService s = WakeWordService.running();
        if (s != null && s.mode == WakeWordService.Mode.RESPONDING) {
            s.session.start(SystemClock.elapsedRealtime());
            if (s.speakingId == null) WakeWordService.interruptNow();
        } else if (!WakeWordService.start(c, WakeWordService.ACTION_LISTEN_NOW)) { screen = null; front.ended("Jarvis can't use the microphone now."); }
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
            stopped("Paused.");
            if (here) s.endInteraction();
        }
    }

    private static void stopped(String why) {
        Screen front = screen;
        screen = null;
        if (front != null) front.ended(why);
    }

    /** Something else stopped it (the pause button, a new command). A change of languages goes on in a moment. */
    @Override public void closed() { s.main.postDelayed(() -> { if (current == this) { current = null; stopped("Paused."); } }, 2000); }

    // ---- For the translator (audio thread) ----

    @Override public Interpret.Line open(int into) {
        models[into] = model;
        plains[into] = plain;
        return new InterpretLine(LiveEars.key(s), into == Interpret.BOTH ? InterpretLine.both(owner, other, plain)
                : InterpretLine.translate(InterpretLine.MODELS[model], into, into == Interpret.OWNER ? owner : other, plain));
    }

    @Override public boolean failed(int into, LiveHearing.Why why, boolean more) {
        if (more && why == LiveHearing.Why.REFUSED && !plains[into]) { plain = true; return true; }
        if (more && why == LiveHearing.Why.NOT_SERVED && into != Interpret.BOTH && models[into] + 1 < InterpretLine.MODELS.length) { model = models[into] + 1; return true; }
        if (more && (why == LiveHearing.Why.DROPPED || why == LiveHearing.Why.NO_CONNECTION || why == LiveHearing.Why.SLOW)) return true;
        if (into != Interpret.BOTH && why == LiveHearing.Why.LIMIT) oneSince = SystemClock.elapsedRealtime();
        return false;
    }

    @Override public boolean earphones() { return earphones; }

    @Override public boolean aloud() { return aloud; }

    @Override public boolean stops(String words) {
        String end = words.substring(Math.max(0, words.length() - 80)), w = TeluguScript.latin(HindiScript.latin(end));
        return InterpretWords.stop(w) || VoiceCommand.endsWithStop(w);
    }

    @Override public int whose(String words) {
        Boolean mine = InterpretWords.writtenIn(words, owner, other);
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

    private void look() {
        AudioManager am = (AudioManager) s.getSystemService(Context.AUDIO_SERVICE);
        earphones = am != null && PhoneSound.earphones(am);
    }

    @Override public boolean goOn(long quietMs) {
        if (screen == null || s.phoneLocked() || !ListenPolicy.micHears(s.audioMode(), WhatsAppSender.running()) || quietMs > IDLE_MS) return false;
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
