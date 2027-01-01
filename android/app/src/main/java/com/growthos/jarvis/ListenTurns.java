package com.growthos.jarvis;

import android.media.AudioManager;
import android.os.SystemClock;
import android.speech.SpeechRecognizer;
import java.util.ArrayList;
import java.util.List;

/**
 * Hearing one command for {@link WakeWordService}: live online listening ({@link LiveEars}), real-time talk in live mode
 * ({@link LiveTalk}), the live translator ({@link Interpreter}), live typing ({@link LiveTyping}) or fast listening on the
 * phone, all fed by the microphone that is already open, with the phone's own recognizer as the fallback, and the short
 * beep that says "I'm listening". Main thread only, unless a method says otherwise.
 */
final class ListenTurns {
    private final WakeWordService s;

    ListenTurns(WakeWordService s) { this.s = s; }

    /** How loud the room is and whether someone talks: it hears all sound of the microphone. Audio thread only. */
    final VoiceLevel level = new VoiceLevel();
    /** This listen is heard live online, or is real-time talk, the live translator's or live typing's; what it is for. Set before the audio thread opens the ears. */
    private volatile boolean live, talk, translates, types;
    private volatile LiveHearing.For what = LiveHearing.For.COMMAND;

    /** True when the next command can be heard live online: never the spoken password, never in a call. */
    boolean live() {
        return !s.secretListen && !alwaysFast() && !ListenPolicy.inCall(s.audioMode()) && LiveEars.ready(s);
    }

    /** The last listen was heard live: the microphone stays open for the next one. */
    boolean usesLive() { return live; }

    /** The next listen of a conversation is the live translator's, or real-time talk. */
    boolean talks() { return Interpreter.on() || LiveTalk.ready(s); }

    private boolean alwaysFast() { return s.fastOn && WakeWordService.prefs(s).getBoolean(EarsChoice.KEY_ALWAYS_FAST, false); }

    /** "Hey Jarvis" was heard (audio thread): true when the ears that get this microphone's sound can start at once. */
    boolean wake() {
        live = live();
        talk = translates = types = false;
        what = LiveHearing.For.COMMAND;
        return live || s.fastOn;
    }

    /** The ears of the listen that starts now, or null when none can start. Audio thread. */
    Hearing open() {
        Hearing t = translates ? Interpreter.open(s, level) : types ? LiveTyping.open(s, level) : talk ? LiveTalk.open(s, level) : null;
        if (t != null) return t;
        if (talk || translates || types) { talk = translates = types = false; live = live(); } // no speaker for it: live mode answers one question after another
        if (live) return LiveEars.open(s, level, what);
        com.k2fsa.sherpa.onnx.OnlineRecognizer r = FastEars.recognizer(s);
        return r == null ? null : new FastEars.Session(r);
    }

    /** A half-confirmed wake was checked with fast listening, which already holds the sentence: true when it may go on with it. */
    boolean keeps(FastEars.Session checked) { return checked != null && !live; }

    void listenFast(java.util.function.Consumer<List<String>> handler, int attempt, boolean quiet) {
        if (!quiet) LiveTyping.cut("something else was asked");
        if (TestHooks.answered(s, handler)) return; // phone tests only (null in the app)
        translates = quiet && s.sessionListen && Interpreter.on();
        types = !translates && quiet && s.sessionListen && LiveTyping.on() && live();
        talk = !translates && !LiveTyping.on() && quiet && s.sessionListen && LiveTalk.ready(s);
        live = talk || translates || types || live();
        if (!live && !(s.fastOn && fastHears())) { // the phone's recognizer understands Indian English far better (EarsChoice)
            s.asrWanted = false; // the wake may already have started fast listening
            s.fastHandler = null;
            listenGoogle(handler, attempt, quiet);
            return;
        }
        s.main.removeCallbacks(s.watchdog);
        s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
        s.fastHandler = handler; s.fastAttempt = attempt; s.fastQuiet = quiet; s.fastTurn = s.turn;
        // Listening that starts the moment a yes/no question ends is its answer (a later "Hey Jarvis" is a new command).
        boolean asked = !quiet && SystemClock.elapsedRealtime() - s.speech.endedAt < 1000;
        answersQuestion = asked && AnswerYesNo.yesNoQuestion(s.lastSpoken);
        shortAnswer = answersQuestion;
        what = LiveHearing.For.of(quiet, s.sessionListen, asked ? s.lastSpoken : null);
        WakeWordService.state = "Listening to your command";
        s.updateNotification("Listening…", false);
        VoiceBus.state(quiet ? "Ready" : "Listening");
        if (!quiet) beep(); // conversation mode listens again and again: a beep every few seconds would annoy
        s.asrWanted = true;
        s.micForRecognizer = false;
        s.ensureMic();
    }

    private EarsChoice.Failure phoneFailure = EarsChoice.Failure.NONE;
    private long phoneFailedAt;

    private boolean fastHears() {
        return EarsChoice.fast(alwaysFast(), ListenPolicy.inCall(s.audioMode()), s.owner != null,
                phoneFailure, SystemClock.elapsedRealtime() - phoneFailedAt, GeminiClient.online(s));
    }

    /**
     * The phone's recognizer has no internet or did not start: fast listening takes over for a while and hears this
     * command again. False when fast listening can't (not downloaded, off, or this command was already its turn).
     */
    boolean fastTakesOver(EarsChoice.Failure why, java.util.function.Consumer<List<String>> handler, int attempt, boolean quiet) {
        if (!s.fastOn || fastHears()) return false;
        phoneFailure = why;
        phoneFailedAt = SystemClock.elapsedRealtime();
        if (!fastHears()) return false;
        s.remember("", "phone recognizer failed (" + why + "), fast listening takes over");
        if (quiet) listenFast(handler, attempt, true);
        else s.say("Sorry Boss, please say that again.", () -> listenFast(handler, attempt, false));
        return true;
    }

    /** Turn in which an unclear yes/no answer was already asked again (only once per question). */
    private int reaskedTurn = -1;
    /** This listen started right as a yes/no question ended. */
    private boolean answersQuestion;
    /**
     * A short yes/no answer is expected now, so a clear "yes"/"haan"/"vaddu" ends the listen after a short pause instead
     * of the normal end-of-command silence ({@link ShortAnswer}). Read by the audio thread and {@link PhoneRecognizer}.
     */
    volatile boolean shortAnswer;
    /** Jarvis's own voice comes back through the mic only this soon after a reply ends. */
    static final long ECHO_WINDOW_MS = 2000;

    /** True when words heard at now could still be the echo of a reply that ended at endedAt. */
    static boolean heardSoonAfterReply(long now, long endedAt) { return heardSoonAfterReply(now, endedAt, ""); }

    /**
     * The same, measured from when the heard words began: the words arrive only once they have been said (about 80 ms a
     * letter, as {@link WakeNote#speakingMs}), so a long echo of a long reply still counts as heard back.
     */
    static boolean heardSoonAfterReply(long now, long endedAt, String words) {
        long saying = words == null ? 0 : Math.min(15_000L, words.length() * 80L);
        return endedAt > 0 && now - endedAt < ECHO_WINDOW_MS + saying;
    }

    void fastPartial(String words) {
        if (s.fastHandler == null || words.isEmpty()) return;
        s.main.removeCallbacks(s.watchdog); // still talking: a long message isn't cut off
        s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
        s.updateNotification("Heard: " + VoiceUnlockFlow.shown(s, words), false);
        if (!s.secretListen) VoiceBus.partial(words);
    }

    /**
     * The end of Jarvis's own question heard back ("send it boss" after "Message to Amma: hi. Send it, Boss?"): never
     * the owner's yes. Three words or more, the very last words of the question.
     */
    static boolean echoOfQuestion(String heard, String lastSpoken) {
        if (heard == null || lastSpoken == null || !lastSpoken.trim().endsWith("?")) return false;
        String h = plain(heard), q = plain(lastSpoken);
        return h.split(" ").length >= 3 && (" " + q).endsWith(" " + h);
    }

    private static String plain(String s) {
        return s.toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{N}' ]+", " ").replaceAll("\\s+", " ").trim();
    }

    /**
     * The command fast listening heard. voice = how much it sounded like the owner (voice ID), NaN when not checked;
     * need = the score voice ID asks for.
     */
    void fastResult(String words, float voice, float need) {
        java.util.function.Consumer<List<String>> h = s.fastHandler;
        s.fastHandler = null;
        shortAnswer = false;
        if (h == null || s.mode != WakeWordService.Mode.RESPONDING || s.stopping || s.fastTurn != s.turn) return;
        final int attempt = s.fastAttempt;
        final boolean quiet = s.fastQuiet;
        // Jarvis's own reply coming back through the mic is not a command: treat it as nothing heard.
        // Only right after the reply ended (within ECHO_WINDOW_MS): later, "timer for 5 minutes" after "Timer for 5 minutes
        // is set." is the owner saying it again, not the speaker heard back.
        if (heardSoonAfterReply(SystemClock.elapsedRealtime(), s.speech.endedAt, words) && (ListenRecovery.echoOfReply(words, s.lastSpoken) || echoOfQuestion(words, s.lastSpoken))) { s.remember(words, "ignored: my own reply heard back"); words = ""; voice = Float.NaN; }
        // Voice ID: someone else talking. In conversation mode (no "Hey Jarvis" this turn) Jarvis just keeps waiting
        // for the owner; after the owner's own "Hey Jarvis" only a clearly different voice is turned away.
        // Too short to judge: fine right after the owner's checked "Hey Jarvis", never in conversation mode (no wake word),
        // except "Stop Jarvis": ending the conversation is always safe, and the owner must be able to say it.
        boolean shortAfterWake = voice == SpeakerCheck.TOO_SHORT && (!quiet || VoiceCommand.endsWithStop(words));
        if (!words.isEmpty() && !Float.isNaN(voice) && !shortAfterWake && !SpeakerCheck.commandOk(voice, need, !quiet)) {
            s.remember(words, String.format(java.util.Locale.US, "ignored: not the owner's voice (match %.2f, needs %.2f)", voice, quiet ? need : need - SpeakerCheck.AFTER_WAKE_SLACK));
            if (quiet) { s.talk.quietMiss(); return; }
            s.say("Sorry Boss, that didn't sound like you, so I ignored it.", s::endInteraction);
            return;
        }
        if (words.isEmpty()) {
            if (quiet) { s.talk.quietMiss(); return; }
            s.remember("", "fast listening heard nothing" + (attempt < 1 ? ", listening again" : ""));
            final boolean wasQuestion = answersQuestion; // the answer to "Send it?" is still an answer when asked again
            if (attempt < 1) s.say("Sorry Boss, please say that again.", () -> { listenFast(h, attempt + 1, false); answersQuestion = wasQuestion; shortAnswer = wasQuestion; });
            else s.say("Sorry Boss, I didn't catch that.", s::endInteraction);
            return;
        }
        // Answer to "Shall I send it?" that is neither a clear yes nor a clear no ("hmm", half a word): ask once more
        // instead of guessing. A known command is passed on as before.
        if (!quiet && answersQuestion && reaskedTurn != s.turn && AnswerYesNo.read(words) == AnswerYesNo.Answer.UNCLEAR
                && VoiceCommand.parse(words).type == VoiceCommand.Type.UNKNOWN && words.trim().split("\\s+").length <= 4) {
            reaskedTurn = s.turn;
            s.remember(words, "unclear answer to a yes/no question, asking once more");
            s.say("Sorry Boss, was that a yes or a no?", () -> { listenFast(h, attempt, false); answersQuestion = true; shortAnswer = true; });
            return;
        }
        VoiceBus.heard(VoiceUnlockFlow.shown(s, words));
        VoiceBus.state("Thinking");
        h.accept(withPlainAnswer(words, answersQuestion));
    }

    /**
     * "bhej do", "kar do", "cheyyi", "vaddu", "rehne do": also given as a plain "yes"/"no", which every confirmation reads.
     * Right after a yes/no question it comes first (some confirmations read only the first guess); otherwise it is an
     * extra guess after the words, so a command is still read from the words.
     */
    static List<String> withPlainAnswer(String words, boolean afterQuestion) {
        List<String> r = new ArrayList<>();
        String plain = AnswerYesNo.plainWord(words);
        if (plain != null && afterQuestion) r.add(plain);
        r.add(words);
        if (plain != null && !afterQuestion) r.add(plain);
        return r;
    }

    /**
     * The command is over (audio thread): its words go to {@link #fastResult}, with the voice ID check when that is on;
     * or the live service couldn't hear it. sound = the command's own sound, len = how much of it.
     */
    void ended(Hearing ears, short[] sound, int len, float backgroundDb) {
        if (ears instanceof Interpret) { s.main.post(() -> Interpreter.ended(s, (Interpret) ears)); return; }
        if (ears instanceof TypingEars) { typed((TypingEars) ears, backgroundDb); return; }
        if (ears.gaveUp()) { final LiveHearing.Why why = ears.why(); final boolean spoken = ears.heardVoice(); s.main.post(() -> liveFailed(why, spoken)); return; }
        if (ears instanceof Talk) { talked((Talk) ears, backgroundDb); return; }
        final String words = ears.text(), note = ears.note();
        // Voice ID: was this command the owner's? (NaN = not checked: voice ID off, or too little sound.)
        SpeakerCheck.Profile p = s.owner;
        final float need = p == null ? 0f : OwnerVoice.needed(p, sound, len, backgroundDb);
        final float voice = p == null || words.isEmpty() ? Float.NaN : OwnerVoice.commandScore(s, p, sound, len, need);
        s.main.post(() -> {
            if (note != null) SpeechRoute.live(s, words, note);
            fastResult(words, voice, need);
        });
    }

    /** Live typing ended this listen (audio thread). Its last sentence may be a command for the phone, which only the owner gives. */
    private void typed(TypingEars t, float backgroundDb) {
        SpeakerCheck.Profile p = s.owner;
        final short[] own = p == null || t.text().isEmpty() ? new short[0] : t.lastSound();
        final float need = p == null ? 0f : OwnerVoice.needed(p, own, own.length, backgroundDb);
        final float voice = own.length == 0 ? Float.NaN : OwnerVoice.commandScore(s, p, own, own.length, need);
        final boolean mine = Float.isNaN(voice) || voice == SpeakerCheck.TOO_SHORT || SpeakerCheck.commandOk(voice, need, true) || VoiceCommand.endsWithStop(t.text());
        s.main.post(() -> LiveTyping.ended(s, t, mine));
    }

    /** Real-time talk ended this listen (audio thread): it has a job for the phone, or live mode is over. */
    private void talked(Talk t, float backgroundDb) {
        final Talk.Job job = t.job();
        SpeakerCheck.Profile p = s.owner;
        final short[] own = p == null || job == null ? new short[0] : t.lastWords();
        final float need = p == null ? 0f : OwnerVoice.needed(p, own, own.length, backgroundDb);
        final float voice = p == null || job == null ? Float.NaN : OwnerVoice.commandScore(s, p, own, own.length, need);
        s.main.post(() -> {
            java.util.function.Consumer<List<String>> h = s.fastHandler;
            s.fastHandler = null;
            if (h == null || s.mode != WakeWordService.Mode.RESPONDING || s.stopping || s.fastTurn != s.turn) return;
            if (job == null) { s.talk.quietMiss(); return; }
            // Voice ID: anyone may talk in live mode, but only the owner's voice gives the phone a job. "Stop Jarvis" is always fine.
            if (!Float.isNaN(voice) && !SpeakerCheck.commandOk(voice, need, false) && !VoiceCommand.endsWithStop(job.words)) {
                s.remember(job.words, String.format(java.util.Locale.US, "not done in live mode: not the owner's voice (match %.2f, needs %.2f)", voice, need));
                LiveTalk.tell("Not done: that wasn't the owner's voice, and only the owner may use the phone.");
                s.talk.quietMiss();
                return;
            }
            LiveTalk.run(s, job);
        });
    }

    /**
     * The live service couldn't hear this command (no connection, the key's free limit): the phone's own ears take over at
     * once, silently when nothing was said yet. {@link LiveEars} rests meanwhile, so the next commands don't wait for it.
     */
    private void liveFailed(LiveHearing.Why why, boolean spoken) {
        java.util.function.Consumer<List<String>> h = s.fastHandler;
        s.fastHandler = null;
        final boolean asked = answersQuestion;
        s.remember("", (talk ? "real-time talk" : "live listening") + " stopped (" + LiveEars.reason(why) + "), the phone's own ears take over");
        if (talk) LiveTalk.stop();
        if (h == null || s.mode != WakeWordService.Mode.RESPONDING || s.stopping || s.fastTurn != s.turn) return;
        final int attempt = s.fastAttempt;
        final boolean quiet = s.fastQuiet;
        if (spoken && (talk || !quiet)) s.say("Sorry Boss, please say that again.", () -> { s.listen(h, attempt, quiet); answersQuestion = shortAnswer = asked; });
        else { s.listen(h, attempt, quiet); answersQuestion = shortAnswer = asked; }
    }

    /** Fast listening could not run: use the phone's recognizer for this and later commands. */
    void fastFailed() {
        java.util.function.Consumer<List<String>> h = s.fastHandler;
        s.fastHandler = null;
        if (translates) { translates = false; Interpreter.noMic(s); return; } // none of what the two say is a command
        s.fastOn = false;
        boolean wasShort = shortAnswer;
        shortAnswer = false;
        if (h == null || s.mode != WakeWordService.Mode.RESPONDING || s.stopping || s.fastTurn != s.turn) return;
        s.remember("", "fast listening unavailable, using the phone recognizer");
        listenGoogle(h, s.fastAttempt, s.fastQuiet);
        shortAnswer = wasShort; // the phone's recognizer hears the same answer
    }

    void beep() {
        s.speech.ownSound(600);
        try {
            if (s.beeper == null) s.beeper = new android.media.ToneGenerator(AudioManager.STREAM_MUSIC, 45);
            s.beeper.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 90);
        } catch (Throwable ex) { ErrorLog.ignored("ListenTurns.beep", ex); }
    }

    /** The phone's recognizer (Google app). It needs the microphone, so the audio thread lets go first. */
    void listenGoogle(java.util.function.Consumer<List<String>> handler, int attempt, boolean quiet) {
        if (!quiet) LiveTyping.cut("something else was asked");
        if (TestHooks.answered(s, handler)) return; // phone tests only (null in the app)
        shortAnswer = !quiet && AnswerYesNo.yesNoQuestion(s.lastSpoken) && SystemClock.elapsedRealtime() - s.speech.endedAt < 1000;
        s.main.removeCallbacks(s.watchdog);
        s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
        s.micForRecognizer = true;
        final int myTurn = s.turn;
        s.whenMicFree(() -> { if (myTurn == s.turn && s.mode == WakeWordService.Mode.RESPONDING && !s.stopping) s.phoneRecognizer.startRecognizer(handler, attempt, quiet); }, 0);
    }

    void releaseRecognizer() {
        s.main.removeCallbacks(s.commandTimeout);
        s.main.removeCallbacks(s.notReady);
        s.micForRecognizer = false;
        SpeechRecognizer r = s.recognizer; s.recognizer = null;
        if (r != null) { try { r.cancel(); } catch (Exception ex) { ErrorLog.ignored("ListenTurns.releaseRecognizer", ex); } try { r.destroy(); } catch (Exception ex) { ErrorLog.ignored("ListenTurns.releaseRecognizer", ex); } }
    }
}
