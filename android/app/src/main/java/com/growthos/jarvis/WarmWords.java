package com.growthos.jarvis;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Gets the understanding of commands ready before the first one is spoken. The sentence rules are more than a thousand
 * patterns that Android builds the first time each is used, so the first command after Jarvis starts (a restart of the
 * phone, an app update) waited for all of them: about a third of a second on a computer, longer on a phone. Here a
 * background thread reads a few sentences once, right after Jarvis starts; nothing is run, said, logged or sent.
 * These patterns were kept after the first command anyway, so this takes no extra memory once Jarvis has been used.
 */
final class WarmWords {
    private WarmWords() { }

    private static final AtomicBoolean started = new AtomicBoolean();

    /** One of each kind: plain English, a question nothing on the phone answers (tries every rule), Hinglish, Telugu, both scripts, several jobs. */
    static final String[] SENTENCES = {"open settings", "who wrote the ramayana and when", "ravi ko message karo ki main aa raha hoon",
            "repu udayam 7 ki alarm pettu", "कल सुबह सात बजे अलार्म लगाओ", "టార్చ్ ఆన్ చెయ్యి", "turn off the torch and set a timer for five minutes"};

    /** Starts getting ready, once per process. Never blocks the caller. */
    static void start() {
        if (!started.compareAndSet(false, true)) return;
        Thread t = new Thread(() -> {
            try { run(); } catch (Throwable ex) { ErrorLog.ignored("WarmWords.start", ex); } // the first command then gets ready by itself, as before
        }, "jarvis-warm-words");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1); // never slower listening
        t.start();
    }

    /** Reads the sentences with the rules a spoken command goes through (Conversation.handleCommand). Only reads: no Android calls, nothing kept. */
    static void run() {
        for (String said : SENTENCES) {
            VoiceCommand c = VoiceCommand.parse(said);
            WakePhrase.command(said);
            WakePhrase.afterSoftWake(said);
            ReplyHush.isHush(said);
            LiveMode.command(said);
            Eyes.command(said, true, true);
            InterpretWords.start(said, "en", "hi");
            InterpretWords.stop(said);
            TypingWords.starts(said);
            TypingWords.stops(said);
            Lessons.talk(said);
            ActiveSession.worthAnswering(said, false);
            Heard.fix(said);
            MultiTask.parts(said);
            VoiceCommand.steps(said);
            AppJobs.app(said);
            AskMissing.bare(said);
            Follow12.afterLead(said);
            Follow12.again(said);
            SayAgainOrSlower.command(said, null);
            Everyday.messageSplits(said);
            Daily12.overheard(c, said);
            List<String> guesses = Collections.singletonList(said);
            PlanCheck.soundAlike(guesses);
            // A command right after another one goes through the follow-up rules too.
            VoiceCommand last = new VoiceCommand(VoiceCommand.Type.TORCH, "on");
            FollowUps.adjust(last, said);
            AfterThat.next(last, "turn on the torch", said, c, "");
            AnswerYesNo.read(said);
            ClearCommand.complete(said);
            SpeechText.parts(SayClean.forVoiceOnly(said));
        }
    }
}
