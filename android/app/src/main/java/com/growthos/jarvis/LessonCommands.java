package com.growthos.jarvis;

import android.os.SystemClock;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The voice side of {@link Lessons}, for {@link Conversation}: teaching ("that was wrong, do it like this …",
 * "remember, when I say X, do Y"), listing, changing and forgetting lessons, and using a lesson when its words are heard.
 * Main thread only.
 */
final class LessonCommands {
    private final WakeWordService s;
    /** The owner's last request (not a lesson command) and when, for "that was wrong, do it like this …". */
    private String lastRequest = "";
    private long lastRequestAt;
    /** A request the owner said "no" to using a half-matching lesson for: handled once without lessons. */
    private String lessonSkip;
    /** A request the owner just said "yes, do the same" to after a past mistake: handled once without asking again. */
    private String doubtSkip;

    LessonCommands(WakeWordService s) { this.s = s; }

    /**
     * A lesson command ("that was wrong …", "list my lessons", "forget lesson 2") is handled and true is returned.
     * Anything else is noted as the owner's last request (what a later correction fixes) and false is returned;
     * background = conversation-mode talk that is no command (the TV, other people), never noted.
     */
    boolean command(String text, List<String> guesses, boolean background) {
        Lessons.Talk t = Lessons.talk(text);
        if (t == null) {
            if (!background && saidNoToLastAction(text)) return true;
            if (!background && text != null && !text.trim().isEmpty() && !AgentRules.saysSecret(text)) { lastRequest = text.trim(); lastRequestAt = SystemClock.elapsedRealtime(); }
            return false;
        }
        // "that's wrong" alone just after opening an app: the app-name correction asks which app was meant.
        boolean appJustOpened = !s.lastOpenSpoken.isEmpty() && SystemClock.elapsedRealtime() - s.lastOpenAt < WakeWordService.CORRECTION_MS;
        if (t.ask == Lessons.Ask.CORRECT && t.right.isEmpty() && appJustOpened) return false;
        if (s.phoneLocked()) {
            s.remember(text, "lesson refused on lock screen");
            s.say("Boss, please unlock your phone first. I don't change what I've learned on the lock screen.", s::endInteraction);
            return true;
        }
        switch (t.ask) {
            case CORRECT: correct(text, t.right); return true;
            case TEACH: teach(text, t.about, t.right); return true;
            case LIST: list(text); return true;
            case FORGET: forget(text, t.about); return true;
            case FORGET_ALL: forgetAll(text); return true;
            case EDIT: edit(text, t.about, t.right); return true;
            default: return false;
        }
    }

    /**
     * A bare "no" / "not that" right after Jarvis did something: noted as a mistake (Learning), and Jarvis asks what it
     * should have done; the answer becomes a lesson and is done now. True when handled.
     */
    private boolean saidNoToLastAction(String text) {
        if (!Learning.saysThatWasWrong(text) || lastRequest.isEmpty() || SystemClock.elapsedRealtime() - lastRequestAt > Learning.DOUBT_MS) return false;
        if (!Learning.doubtWorthy(s.lastStep) || s.lastResult == null || s.lastResult.isEmpty() || s.phoneLocked()) return false;
        final String when = lastRequest, wrong = s.lastResult;
        lastRequest = ""; // this "no" was about it; a second "no" is not another mistake
        Learning.doubt(s, when, wrong);
        s.remember(text, "noted as a mistake: " + when);
        s.say("Sorry Boss. What should I have done?", () -> s.listen(r -> {
            String w = meant(first(r));
            if (w.isEmpty()) { s.remember(text, "mistake noted, no lesson"); s.say("Okay Boss. Next time you say that, I'll check with you first.", s::endInteraction); return; }
            learn(text + " -> " + w, when, wrong, w, true);
        }));
        return true;
    }

    /** Before repeating something the owner said "no" to: asks first. True when it asked (the answer is handled). */
    private boolean checkPastMistake(String text, List<String> guesses) {
        if (text.equals(doubtSkip)) { doubtSkip = null; return false; }
        final Learning.Doubt d = Learning.doubtFor(s, text);
        if (d == null) return false;
        final List<String> heard = guesses.isEmpty() ? Collections.singletonList(text) : guesses;
        s.remember(text, "said no to this before; asking");
        s.say("Boss, last time you said no when I " + Learning.whatIDid(d.what) + ". Should I do the same?", () -> s.listen(r -> {
            if (yes(r)) { Learning.clearDoubt(s, text); doubtSkip = text; s.talk.handleCommand(heard); return; }
            String w = meant(first(r));
            if (!w.isEmpty()) { learn(text + " -> " + w, text, d.what, w, true); return; } // "no, play Believer": that's the lesson
            if (first(r).isEmpty() || VoiceCommand.parse(first(r)).type == VoiceCommand.Type.CANCEL) { s.remember(text, "not done (past mistake)"); s.say("Okay Boss, I won't.", s::endInteraction); return; }
            s.say("What should I do instead, Boss?", () -> s.listen(r2 -> {
                String a = meant(first(r2));
                if (a.isEmpty()) { s.remember(text, "not done (past mistake)"); s.say("Okay Boss, I won't.", s::endInteraction); return; }
                learn(text + " -> " + a, text, d.what, a, true);
            }));
        }));
        return true;
    }

    /** What the owner says they meant: "no, play Believer" → "play Believer"; "" for a plain no, cancel or nothing. */
    private static String meant(String w) {
        String m = w == null ? "" : w.replaceFirst("(?i)^(?:no+|nope|not that|kadu|kaadu)[,.!\\s]+", "").trim();
        if (m.isEmpty() || Learning.saysThatWasWrong(m) || VoiceCommand.isNo(m) || VoiceCommand.parse(m).type == VoiceCommand.Type.CANCEL) return "";
        return m;
    }

    /**
     * Uses a lesson for these words: the same words run it (risky steps read back first), similar words ask first.
     * True when a lesson took over the request. exactOnly: only a lesson for these very words (background talk).
     */
    boolean apply(String text, List<String> guesses, boolean exactOnly) {
        if (text == null || text.isEmpty()) return false;
        if (text.equals(lessonSkip)) { lessonSkip = null; return false; } // the owner said no to the lesson just now
        if (s.phoneLocked()) return false; // lessons are private: never read back or replayed on a locked phone
        Lessons.Match m = Lessons.match(s, guesses.isEmpty() ? Collections.singletonList(text) : guesses);
        if (m == null) return !exactOnly && checkPastMistake(text, guesses); // background talk never gets a question
        if (m.fit == Lessons.Fit.EXACT) { use(text, guesses, m.lesson); return true; }
        if (exactOnly) return false;
        // Only similar: a routine with that exact name wins, otherwise ask before using the lesson.
        if (Routines.find(s, text) != null) return false;
        final Lessons.Lesson l = m.lesson;
        s.remember(text, "lesson " + l.id + " partly matches; asking");
        s.say(Lessons.askPartial(l), () -> s.listen(r -> {
            if (yes(r)) { use(text, guesses, l); return; }
            s.remember(text, "lesson " + l.id + " not used");
            lessonSkip = text;
            s.talk.handleCommand(guesses.isEmpty() ? Collections.singletonList(text) : guesses);
        }));
        return true;
    }

    private void use(String heard, List<String> guesses, Lessons.Lesson l) {
        Lessons.used(s, l);
        if (!l.replays()) {
            // A meaning for the AI: it reads the request with the lesson (see Lessons.forPrompt); its plan is still checked.
            s.remember(heard, "using lesson " + l.id + " (meaning)");
            s.commands.brain(heard, guesses.isEmpty() ? Collections.singletonList(heard) : guesses, s.launcherApps());
            return;
        }
        final List<String> steps = l.steps;
        Runnable go = () -> { s.remember(heard, "using lesson " + l.id); s.commands.runRoutine(heard, steps, guesses); };
        if (!Lessons.needsYes(steps)) { go.run(); return; }
        // A lesson never skips a yes: steps that delete, tap, type or act on the screen are read back first.
        s.say("Boss, as you taught me, I'll " + l.describe() + ". Shall I?", () -> s.listen(r -> {
            if (yes(r)) go.run();
            else { s.remember(heard, "lesson " + l.id + " not confirmed"); s.say("Okay Boss, I won't.", s::endInteraction); }
        }));
    }

    /** "That was wrong, do it like this: …" for the last request. Learns it, says so in one sentence, then does it right. */
    private void correct(String heard, String right) {
        boolean recent = !lastRequest.isEmpty() && SystemClock.elapsedRealtime() - lastRequestAt < Lessons.CORRECTION_MS;
        if (!recent) {
            s.remember(heard, "lesson: nothing recent to correct");
            s.say("Boss, I'm not sure which request to fix. Say: remember, when I say, the words, do, the right steps.", s::endInteraction);
            return;
        }
        final String when = lastRequest, wrong = s.lastResult;
        if (right.isEmpty()) {
            s.say("Sorry Boss. What should I have done?", () -> s.listen(r -> {
                String w = first(r);
                if (w.isEmpty() || VoiceCommand.parse(w).type == VoiceCommand.Type.CANCEL) { s.remember(heard, "lesson cancelled"); s.say("Okay Boss.", s::endInteraction); return; }
                learn(heard + " -> " + w, when, wrong, w, true);
            }));
            return;
        }
        learn(heard, when, wrong, right, true);
    }

    /** "Remember, when I say X, do Y": learns without a mistake first. */
    private void teach(String heard, String when, String right) {
        if (when.isEmpty()) {
            // "let me teach you something": the lesson itself comes next, in the usual words.
            s.say("Sure Boss, teach me. Say: when I say, the words, it means, and what to do.", () -> s.listen(r -> {
                String w = first(r);
                String lw = w.toLowerCase(Locale.ROOT);
                Lessons.Talk t = Lessons.talk(lw.startsWith("when") || lw.startsWith("if ") ? "remember " + w : w); // "when I say X do Y" alone is a lesson here
                if (t == null || t.ask != Lessons.Ask.TEACH || t.about.isEmpty()) { s.remember(heard, "lesson cancelled"); s.say("Okay Boss.", s::endInteraction); return; }
                teach(heard + " -> " + w, t.about, t.right);
            }));
            return;
        }
        if (right.isEmpty()) {
            s.say("What should I do when you say " + when + ", Boss?", () -> s.listen(r -> {
                String w = first(r);
                if (w.isEmpty() || VoiceCommand.parse(w).type == VoiceCommand.Type.CANCEL) { s.remember(heard, "lesson cancelled"); s.say("Okay Boss.", s::endInteraction); return; }
                learn(heard + " -> " + w, when, "", w, false);
            }));
            return;
        }
        learn(heard, when, "", right, false);
    }

    private void learn(String heard, String when, String wrong, String right, boolean doItNow) {
        Lessons.Taught t = Lessons.teach(s, when, wrong, right);
        if (t.refused != null) { s.remember(heard, "lesson refused"); s.say(t.refused, s::endInteraction); return; }
        s.remember(heard, (t.replaced ? "lesson changed: " : "lesson learned: ") + t.lesson.when + " = " + t.lesson.describe());
        Learning.clearDoubt(s, when); // a lesson now says what to do for these words
        final Lessons.Lesson l = t.lesson;
        if (!doItNow) { s.say(Lessons.confirm(t), s::endInteraction); return; }
        // Said in one sentence, then done the right way now (a risky step still asks).
        s.say(Lessons.confirm(t), () -> use(when, Collections.singletonList(when), l));
    }

    private void list(String heard) {
        String said = Lessons.speak(Lessons.load(s));
        s.remember(heard, "listed lessons");
        s.say(said.isEmpty() ? "Boss, you haven't taught me any lessons yet. When I get something wrong, say: that was wrong, do it like this, and the right steps."
                : "Boss, " + said, s::endInteraction);
    }

    private void forget(String heard, String about) {
        Lessons.Lesson l = Lessons.load(s).find(about);
        if (l == null || !Lessons.forget(s, l)) {
            s.remember(heard, "no lesson " + about);
            s.say("Boss, I didn't find that lesson. Say: list my lessons, to hear their numbers.", s::endInteraction);
            return;
        }
        s.remember(heard, "lesson forgotten: " + l.when);
        s.say("Done, Boss. I forgot the lesson for " + l.when + ".", s::endInteraction);
    }

    private void forgetAll(String heard) {
        int n = Lessons.load(s).lessons.size();
        if (n == 0) { s.remember(heard, "no lessons to forget"); s.say("Boss, you haven't taught me any lessons.", s::endInteraction); return; }
        s.say("Forget all " + n + (n == 1 ? " lesson" : " lessons") + " you taught me, Boss?", () -> s.listen(r -> {
            if (yes(r)) { Lessons.clear(s); s.remember(heard, "lessons cleared"); s.say("Done, Boss. I've forgotten the lessons.", s::endInteraction); }
            else { s.remember(heard, "lessons kept"); s.say("Okay Boss, I'll keep them.", s::endInteraction); }
        }));
    }

    private void edit(String heard, String about, String right) {
        Lessons.Lesson l = Lessons.load(s).find(about);
        if (l == null) { s.remember(heard, "no lesson " + about); s.say("Boss, I didn't find that lesson. Say: list my lessons, to hear their numbers.", s::endInteraction); return; }
        Lessons.Taught t = Lessons.edit(s, l, right);
        s.remember(heard, t.refused != null ? "lesson edit refused" : "lesson changed: " + t.lesson.when);
        s.say(Lessons.confirm(t), s::endInteraction);
    }

    private static boolean yes(List<String> r) {
        for (String g : r) if (g != null && VoiceCommand.isYes(g)) return true;
        return false;
    }

    private static String first(List<String> r) { return r == null || r.isEmpty() || r.get(0) == null ? "" : r.get(0).trim(); }
}
