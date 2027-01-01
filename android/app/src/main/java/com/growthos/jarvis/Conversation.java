package com.growthos.jarvis;

import android.content.Intent;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What happens with the words Jarvis heard, for {@link WakeWordService}: running the command, multi-step requests,
 * conversation mode (10 minutes without the wake word after "Hey Jarvis") and learning app names. Main thread only.
 */
final class Conversation {
    private final WakeWordService s;
    /** How the reminders were last read out, for "delete the second one" and then "the first one too". */
    private String remindersTold = "";

    Conversation(WakeWordService s) { this.s = s; }

    /** The recognizer gives up to 3 guesses of what was said; use the first one that makes sense. */
    void handleCommand(List<String> heard) {
        if (LiveTyping.takes(s, heard)) return; // the words of live typing, when they aren't heard live
        // "open YouTube hey Jarvis", "so hey Jarvis turn on the torch": the wake phrase can be anywhere.
        List<String> guesses = new ArrayList<>();
        boolean onlyWake = false;
        for (int k = 0; k < heard.size(); k++) {
            String g = heard.get(k);
            // "Stop Jarvis" and "turn off Jarvis" need the name; "... stop jarvis" after other talk still means stop.
            if (VoiceCommand.isTurnOff(g)) { guesses.add(g); continue; }
            if (VoiceCommand.endsWithStop(g)) { guesses.add("stop jarvis"); continue; }
            String cmd = s.softWake && !s.sessionListen ? WakePhrase.afterSoftWake(g) : WakePhrase.command(g);
            if (k == 0) s.softWakeHadName = cmd != null;
            if (cmd == null) { if (g != null) guesses.add(g); }
            else if (!cmd.isEmpty()) guesses.add(cmd);
            else if (k == 0) onlyWake = true;
        }
        if (onlyWake) {
            // Only "Hey Jarvis" was heard: listen for the command instead of saying "sorry".
            s.remember("", "heard only the wake phrase, listening for the command");
            if (!s.softWake) s.session.start(SystemClock.elapsedRealtime());
            s.sessionListen = false;
            s.listen(this::handleCommand, 0, false);
            return;
        }
        String text = guesses.isEmpty() || guesses.get(0) == null ? "" : guesses.get(0);
        if (Ringing.handle(s, text)) return; // "stop", "5 more minutes" while an alarm rings; "stop" while a call rings or music plays
        // "Chup", "khamosh", "bas bas": be quiet now, silently (not "Okay Boss", and never sent to the AI).
        if (ReplyHush.isHush(text)) { s.remember(text, "told to be quiet: stopped"); s.speech.stopTalking(); s.turn++; s.endInteraction(); return; }
        // Live mode (LiveMode): "start live mode" / "stop live mode"; while on, Jarvis keeps listening without the wake word.
        Boolean live = LiveMode.command(text);
        if (live != null) {
            LiveMode.set(live);
            s.remember(text, live ? "live mode on" : "live mode off");
            if (live) {
                s.session.start(SystemClock.elapsedRealtime());
                s.say(LiveTalk.start(s), () -> s.followUp(s.launcherApps()));
            } else s.say("Live mode off, Boss.", s::endInteraction);
            return;
        }
        // "Translate live between Telugu and Hindi", "be my interpreter": the live translator, on its own screen.
        String[] two = InterpretWords.start(text, Interpreter.owner(s), Interpreter.other(s));
        if (two != null) { Interpreter.ask(s, text, two); return; }
        if (InterpretWords.stop(text)) { s.remember(text, "the live translator is off already"); s.say("I'm not translating now, Boss.", s::endInteraction); return; }
        if (Eyes.handle(s, text) || LiveTyping.handle(s, text)) return; // "open your eyes", "look at this"; "start typing", "type what I say"
        if (LiveMode.isOn() && !text.isEmpty()) LiveMode.touch();
        // A command restarts the 10 minutes; in conversation mode only once it is known not to be background talk.
        if (!text.isEmpty() && !s.sessionListen) s.session.touch(SystemClock.elapsedRealtime());
        // Lessons the owner taught: "that was wrong, do it like this …", "remember, when I say X, do Y", "forget lesson 2",
        // then a lesson for these very words (similar words ask first). Before plug-ins, so screen jobs can be corrected too.
        boolean meant = !s.softWake || s.sessionListen || s.softWakeHadName; // not an unsure wake that may be the TV
        // Conversation mode also hears the TV: talk that is no command is never noted as the request a correction fixes,
        // and only a lesson for exactly these words may answer it (no "should I use your lesson?" over the room).
        boolean background = s.sessionListen && !text.isEmpty() && VoiceCommand.parse(text).type == VoiceCommand.Type.UNKNOWN && !ActiveSession.forTheAi(text);
        // "Write a Python program for ...", and with code on screen "make the button blue", "undo", "copy it" (CodeTalk).
        if (!text.isEmpty() && meant && CodeTalk.handle(s, text)) return;
        if (!text.isEmpty() && meant && s.lessons.command(text, guesses, background)) { s.session.touch(SystemClock.elapsedRealtime()); return; }
        if (!text.isEmpty() && meant && s.lessons.apply(text, guesses, background)) { s.session.touch(SystemClock.elapsedRealtime()); return; }
        if (!text.isEmpty() && !s.phoneLocked() && VoiceBus.dispatch(text.toLowerCase(Locale.ROOT), guesses, new BusTurn(s, s.turn))) {
            s.remember(text, "handled by a plug-in (screen agent)");
            s.session.touch(SystemClock.elapsedRealtime());
            s.ensureMic(); // "Hey Jarvis" can still interrupt
            return;
        }
        // "agent, ...", "show numbers": the screen agent takes these, but only runs with Jarvis control on. Without this they
        // became a Google search or "numbers is not installed".
        if (!text.isEmpty() && meant && !WhatsAppSender.running() && AgentRules.needsControl(text)) {
            s.remember(text, "screen job: Jarvis control is off");
            s.session.touch(SystemClock.elapsedRealtime());
            s.say(WakeWordService.CONTROL_OFF, s::endInteraction);
            return;
        }
        // A routine the owner made ("good night") wins over everything else: they chose that name.
        // Only the top guesses: a far-off 4th or 5th guess must not run a routine the owner didn't ask for.
        for (String g : guesses.subList(0, Math.min(VoiceUnlock.SECRET_GUESSES, guesses.size()))) {
            List<String> routine = g == null ? null : Routines.find(s, g);
            if (routine != null && !routine.isEmpty()) { s.session.touch(SystemClock.elapsedRealtime()); s.commands.runRoutine(g, routine, guesses); return; }
        }
        text = Reword13.asks(Reword13.callAndTell(ChangedMind.fix(text, n -> Contacts.allowed(s) && isContact(n))));
        VoiceCommand c = VoiceCommand.parse(text);
        // "tell ravi amma ki call chey" is a message to Ravi, never a call.
        if (Contacts.allowed(s)) {
            String said = Framed.saying(text, c, this::isContact);
            if (!said.equals(text)) { text = said; c = VoiceCommand.parse(said); }
        }
        // "massage Ravi I'm late", "turn on the touch": a commonly misheard word, fixed only when the sentence as heard
        // wasn't understood, so nothing that already worked changes.
        if (c.type == VoiceCommand.Type.UNKNOWN && !text.isEmpty()) {
            String fixed = Heard.fix(text);
            VoiceCommand fc = fixed.equals(text.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim()) ? null : VoiceCommand.parse(fixed);
            if (fc != null && fc.type != VoiceCommand.Type.UNKNOWN) {
                s.remember(text, "heard as \"" + fixed + "\"");
                c = fc; text = fixed;
            }
            String slip = c.type == VoiceCommand.Type.UNKNOWN ? Reword13.heard(Reword12.plain(text)) : null; // "alarm theesey": which alarm?
            if (slip != null && AskMissing.bare(slip) != null) text = slip;
        }
        // "band karo" after the torch, "send the same to priya", "cancel" after a timer, "what about london", "times 2".
        if (meant && !text.isEmpty()) {
            long since = SystemClock.elapsedRealtime() - s.lastActionAt;
            VoiceCommand then = since > (s.sessionListen ? AfterThat.QUIET_MS : AfterThat.SOON_MS) ? null : AfterThat.next(s.lastAction, s.lastActionHeard, text, c, s.lastSpoken);
            if (then != null && then.type == VoiceCommand.Type.PLAY_ITEM && !Searches.YOUTUBE.equals(WhatsAppSender.foregroundApp())) then = null; // YouTube's results are no longer on the screen
            if (then != null) {
                s.remember(text, "about the last " + s.lastAction.type + ": " + then.type + " " + then.target);
                s.softWake = false;
                s.session.touch(SystemClock.elapsedRealtime());
                s.commands.execute(text, then, java.util.Collections.singletonList(text), null, true);
                return;
            }
        }
        // "remove the milk", "and another one at 6 30", "make it friday", "play it on spotify": one or two whole commands about the last one.
        if (meant && !text.isEmpty() && SystemClock.elapsedRealtime() - s.lastActionAt <= (s.sessionListen ? AfterThat.QUIET_MS : AfterThat.SOON_MS)) {
            if (s.lastAction != null && s.lastAction.type == VoiceCommand.Type.REMINDER_LIST) remindersTold = s.lastSpoken; // "delete the second one", then "and the first one"
            List<VoiceCommand> then = ThenThat.next(s.lastAction, s.lastActionHeard, text, c, s.lastAction != null && s.lastAction.type == VoiceCommand.Type.REMINDER_DELETE ? remindersTold : s.lastSpoken);
            if (then != null && !then.isEmpty()) {
                s.remember(text, "changes the last " + s.lastAction.type + " " + s.lastAction.target);
                s.pending.clear();
                for (int i = 1; i < then.size(); i++) s.pending.add(then.get(i));
                s.pendingHeard = text; s.pendingGuesses = guesses;
                s.softWake = false;
                s.session.touch(SystemClock.elapsedRealtime());
                s.commands.execute(ThenThat.words(then.get(0), s.lastActionHeard, text), then.get(0), guesses, null, true);
                return;
            }
        }
        // "not clock, Claude", "no, call Rahul Sharma not Rahul Kumar", "wapas karo", "thoda aur", "also message Priya", "the other one".
        if (meant && new FixLast(s).handle(text, c, guesses)) return;
        List<AppMatcher.App> apps = null;
        if (c.type == VoiceCommand.Type.OPEN_APP || c.type == VoiceCommand.Type.SEARCH || c.type == VoiceCommand.Type.UNKNOWN) {
            apps = s.launcherApps();
            final String top = text;
            for (String g : guesses) {
                if (g == null || !g.equals(top) && !VoiceCommand.closeGuess(top, g)) continue; // a far-off guess ("skip") must not win
                VoiceCommand gc = VoiceCommand.parse(ChangedMind.fix(g, n -> Contacts.allowed(s) && isContact(n))); // "call rahul later" stays for later
                if (gc.type == VoiceCommand.Type.OPEN_APP && AppMatcher.match(gc.target, apps) != null) { c = gc; text = g; break; }
                if (c.type == VoiceCommand.Type.UNKNOWN && gc.type != VoiceCommand.Type.UNKNOWN) { c = gc; text = g; }
            }
            // "open Claude" heard as "open clock" first and "open claude" next: ask which, never open the Clock unasked.
            AppChoice.Decision pick = meant && c.type == VoiceCommand.Type.OPEN_APP ? AppChoice.decide(top, guesses, apps) : null;
            if (pick != null && pick.open != null) c = new VoiceCommand(VoiceCommand.Type.OPEN_APP, pick.open.label);
            else if (pick != null && pick.ask()) { askApp(text, pick, apps, false); return; }
        }
        // "kya bola" / "malli cheppu" (say it again), "dheere bolo" / "jaldi bolo" (speed, remembered), and "message her too"
        // right after calling Amma ("too" must never be sent as the message). In conversation mode a bare "kya bola" may be
        // the TV, so it only repeats within a minute of Jarvis speaking.
        if (meant && (c.type == VoiceCommand.Type.UNKNOWN || c.type == VoiceCommand.Type.REPLY && SayAgainOrSlower.isFollowUpToPerson(text))) {
            VoiceCommand said = SayAgainOrSlower.command(text, recentPerson());
            boolean late = s.sessionListen && SystemClock.elapsedRealtime() - s.speech.endedAt > 60_000;
            if (said != null && !(said.type == VoiceCommand.Type.REPEAT && late)) c = said;
        }
        // "also turn off the torch", "aur volume full", "and then call amma": the joining word is dropped and the rest runs as
        // usual (a call or message still asks first). "phir se karo", "dobara karo", "ek baar aur": do the last thing again.
        if (meant && c.type == VoiceCommand.Type.UNKNOWN) {
            String rest = Follow12.afterLead(text);
            if (rest != null) { text = rest; c = VoiceCommand.parse(rest); }
            else if (Follow12.again(text)) c = new VoiceCommand(VoiceCommand.Type.AGAIN, "");
        }
        if (meant && (c.type == VoiceCommand.Type.REPLY || c.type == VoiceCommand.Type.UNKNOWN && text.length() < 40) && Contacts.allowed(s)) c = Reword13.replyTo(text, c, this::isContact);
        // Live mode: a question that is no command is answered with the screen in view (text, and a screenshot if allowed).
        // In real-time talk a question about the screen comes as one (LiveTalk.run); other words are a job for the phone.
        if (meant && Eyes.asked(c, text)) { Eyes.answer(s, text); return; }
        if (meant && !LiveTalk.running() && LiveMode.asksScreen(LiveMode.isOn(), c.type == VoiceCommand.Type.UNKNOWN, text)) c = new VoiceCommand(VoiceCommand.Type.SCREEN_LOOK, text);
        // "send good morning to amma every 2 days at 7", "roju 9 ki amma ki call chey": not possible, so never done once or now instead.
        String cant = meant ? SetTimes.cant(text, c) : null;
        if (cant == null && meant && !s.sessionListen) cant = HomeThings.cant(text, c, s::launcherApps); // "turn on the fan", "what's my otp"
        VoiceCommand byApp = cant == null && meant && !s.sessionListen && WhatsAppSender.running() && GeminiClient.hasKey(s) ? HomeThings.byApp(text, c, s::launcherApps) : null; // in Google Home or the brand's own app
        if (byApp != null) { s.pending.clear(); s.softWake = false; s.session.touch(SystemClock.elapsedRealtime()); s.commands.execute(text, byApp, guesses, null, false); return; }
        if (cant != null) { s.pending.clear(); s.remember(text, "not possible that way: nothing done"); s.say(cant, s::endInteraction); return; }
        // "timer for 5" (minutes?), "message ravi tomorrow" (when?), "alarm for monday 7 am" (every Monday?): one short question.
        final AskUnclear.Ask unclear = meant ? AskUnclear.of(text, c, java.time.LocalDateTime.now()) : null;
        if (unclear != null) { s.pending.clear(); askUnclear(text, unclear, false); return; }
        // A bare "set an alarm" / "set a timer" / "remind me": ask for the time instead of sending it to the AI.
        final AskMissing.Kind missing = c.type == VoiceCommand.Type.UNKNOWN && meant ? AskMissing.bare(text) : null;
        if (missing != null) { askMissing(text, missing); return; }
        // "make it 7" right after "set an alarm for 6", "actually 50" after the volume: change what was just done.
        // Not after an unsure wake without the name: that may be the TV.
        if (c.type == VoiceCommand.Type.UNKNOWN && (!s.softWake || s.sessionListen || s.softWakeHadName)) {
            VoiceCommand last = SystemClock.elapsedRealtime() - s.lastActionAt < WakeWordService.LAST_ACTION_MS ? s.lastAction : null;
            int timer = FollowUps.newTimer(last, text);
            // "make it 10" after a 5 minute timer: same unit as the timer.
            String unitAdded = timer <= 0 && last != null && last.type == VoiceCommand.Type.TIMER ? SayAgainOrSlower.withTimerUnit(text, last.target) : null;
            if (unitAdded != null) timer = FollowUps.newTimer(last, unitAdded);
            if (timer > 0) {
                final VoiceCommand next = new VoiceCommand(VoiceCommand.Type.TIMER, String.valueOf(timer));
                final String said = text;
                s.remember(text, "asked before a second timer of " + timer + " s");
                // The question comes last, so an unclear answer ("hmm") is asked once more instead of read as a no.
                s.say("Boss, Android doesn't let me stop the timer that's running; stop the old one in the Clock app. Should I start a new "
                        + PlanCheck.spokenLength(timer) + " timer as well?", () -> s.listen(r -> {
                    boolean yes = false;
                    for (String g : r) if (AnswerYesNo.read(g) == AnswerYesNo.Answer.YES) { yes = true; break; }
                    if (!yes) { s.say("Okay Boss.", s::endInteraction); return; }
                    s.commands.execute(said, next, guesses, null, true);
                }));
                return;
            }
            List<VoiceCommand> changed = FollowUps.adjust(last, text);
            // "and the bluetooth too" / "bluetooth bhi" after wifi on; "cancel that" after an alarm or a reminder.
            if (changed == null) changed = Follow12.next(last, text, SystemClock.elapsedRealtime() - s.lastActionAt, Follow12.TOO_WINDOW_MS);
            if (changed != null && !changed.isEmpty()) {
                s.remember(text, "changes the last " + last.type + " " + last.target);
                s.pending.clear();
                for (int i = 1; i < changed.size(); i++) s.pending.add(changed.get(i));
                s.pendingHeard = text; s.pendingGuesses = guesses;
                s.session.touch(SystemClock.elapsedRealtime());
                s.commands.execute(text, changed.get(0), guesses, apps, true);
                return;
            }
        }
        c = toContact(text, c);
        // Several jobs in one sentence (up to 6), every one done: "set an alarm for 6, turn off wifi and play believer".
        // Parts Jarvis can't read alone go to the AI one by one while the rest run at once.
        int plain = VoiceCommand.steps(text).size();
        boolean split = false;
        if (!VoiceCommand.runsAsSteps(text) && plain < 2 || plain >= 2 && MultiTask.parts(text).size() > plain) {
            List<String> jobs = MultiTask.parts(text);
            // "open youtube and search arijit singh" is one search inside YouTube, not YouTube and then a search on Google.
            boolean searchInApp = jobs.size() == 2 && c.type == VoiceCommand.Type.SEARCH && !c.target.isEmpty() && !c.message.isEmpty() && VoiceCommand.parse(jobs.get(0)).type == VoiceCommand.Type.OPEN_APP && VoiceCommand.parse(jobs.get(1)).type == VoiceCommand.Type.SEARCH;
            if (jobs.size() >= 2 && !searchInApp) {
                List<VoiceCommand> steps = new java.util.ArrayList<>();
                for (String j : jobs) {
                    VoiceCommand v = VoiceCommand.parse(j);
                    if (v.type == VoiceCommand.Type.UNKNOWN && MultiTask.saidTo(j, steps)) v = toContact(j, v); // "open whatsapp and tell priya hi"
                    if (v.type == VoiceCommand.Type.UNKNOWN) v.askBrain = true;
                    steps.add(v);
                }
                split = true;
                s.remember(text, "understood as " + steps.size() + " jobs");
                s.pending.clear();
                for (int i = 1; i < steps.size(); i++) s.pending.add(steps.get(i));
                s.pendingHeard = text; s.pendingGuesses = guesses;
                c = steps.get(0);
            }
        }
        // "turn on the torch and set a timer for 5 minutes", "open gmail and turn on dnd": several known commands,
        // done on the phone (no Gemini wait).
        // "open whatsapp and send hi to ravi" was read as a message first, so the apps were not looked up yet.
        if (c.type == VoiceCommand.Type.OPEN_APP && apps == null) apps = s.launcherApps();
        if (c.type == VoiceCommand.Type.UNKNOWN || c.type == VoiceCommand.Type.OPEN_APP && AppMatcher.match(c.target, apps) == null || !split && VoiceCommand.runsAsSteps(text)) {
            List<VoiceCommand> steps = VoiceCommand.steps(text);
            if (steps.size() >= 2) {
                s.remember(text, "understood as " + steps.size() + " steps on the phone");
                s.pending.clear();
                for (int i = 1; i < steps.size(); i++) s.pending.add(steps.get(i));
                s.pendingHeard = text; s.pendingGuesses = guesses;
                c = steps.get(0);
            }
        }
        // "book a train ticket to chennai", "reorder my last order on swiggy" with agent mode off: open the app for the job.
        if (c.type == VoiceCommand.Type.UNKNOWN && (!s.softWake || s.sessionListen || s.softWakeHadName)) {
            String jobApp = AppJobs.app(text);
            if (jobApp != null) { c = new VoiceCommand(VoiceCommand.Type.OPEN_APP, jobApp); s.remember(text, "opened " + jobApp + " for the job"); }
        }
        // A loose guess ("play outside" read as a song) only counts after a clear "Hey Jarvis".
        if (c.loose && (s.sessionListen || s.softWake && !s.softWakeHadName)) { c = new VoiceCommand(VoiceCommand.Type.UNKNOWN, text); s.pending.clear(); }
        if ((s.sessionListen || s.softWake && !s.softWakeHadName) && Nag.overheard(s, c)) c = new VoiceCommand(VoiceCommand.Type.UNKNOWN, text);
        // A half-confirmed wake whose sentence has no name at the start and no known command is most likely the TV
        // ("they told Travis to call mom"): nothing is sent to Gemini and nothing is said.
        if (s.softWake && !s.sessionListen && c.type == VoiceCommand.Type.UNKNOWN && !s.softWakeHadName) {
            s.remember(text, "ignored after an unsure wake (no name and no command)");
            s.softWake = false;
            s.pending.clear();
            s.endInteraction();
            return;
        }
        // Conversation mode also hears the TV and other people: a short sentence that is no command and no request is ignored.
        // A bare "good night" there is most likely people saying it to each other (not "good night jarvis").
        // With a video playing out loud, only what sounds like a request or a question goes to the AI: the rest is the video.
        if (s.sessionListen && (c.type == VoiceCommand.Type.UNKNOWN && (!ActiveSession.forTheAi(text) || s.sound.loud() && !RequestWords.request(text)) || Daily12.overheard(c, text))) {
            s.remember(text, "ignored in conversation mode (not a command)");
            s.pending.clear();
            s.endInteraction();
            return;
        }
        // After a half-confirmed wake, a known command is what proves the owner was talking: only then start conversation mode.
        if (s.softWake && !s.sessionListen && c.type != VoiceCommand.Type.UNKNOWN) s.session.start(SystemClock.elapsedRealtime());
        s.softWake = false;
        s.session.touch(SystemClock.elapsedRealtime());
        // "set a timer for fifteen minutes" heard as 15 by one guess and 50 by another: ask, never pick one (named timers
        // too, and a timer later in a chain: "turn on wifi and set a pasta timer for 15 minutes"; the steps queued just now).
        final int[] doubt = PlanCheck.usesNumber(c.type) || FunVoice.usesNumber(c) ? PlanCheck.soundAlike(guesses)
                : PlanCheck.chainDoubt(null, s.pendingGuesses == guesses ? s.pending : null, guesses);
        if (doubt != null) { askNumber(text, guesses, doubt); return; }
        s.commands.execute(text, c, guesses, apps, false);
    }

    /** This name, as AppMatcher writes it, is a whole name in the contacts. */
    private boolean isContact(String name) {
        for (String l : s.people.labels()) if (AppMatcher.norm(l).equals(AppMatcher.norm(name))) return true;
        return false;
    }

    /** The message to a contact that {@code text} is, when the parser alone ({@code c}) can't tell where the name ends. */
    private VoiceCommand toContact(String text, VoiceCommand c) {
        ScheduledMessages.Found first = c.type == VoiceCommand.Type.UNKNOWN ? ScheduledMessages.messageFirst(text) : null;
        if (first != null) {
            VoiceCommand v = toContact(first.rest, VoiceCommand.parse(first.rest));
            if (v.type == VoiceCommand.Type.SEND_MESSAGE && !v.message.isEmpty()) { v = new VoiceCommand(VoiceCommand.Type.SEND_LATER, v.target, v.message); v.when = first.spec; return v; }
        }
        // "message Amma I'm coming", "tell Ravi I'll be late": the contacts say where the name ends.
        // "send whatsapp message to ravi hello how are you": no "saying", so the name ran into the words; the contacts split them.
        boolean runOn = c.type == VoiceCommand.Type.SEND_MESSAGE && c.message.isEmpty() && c.target.trim().contains(" ");
        // "send message to ravi happy birthday tomorrow at 9": the same, with the time taken off the end.
        boolean runOnLater = c.type == VoiceCommand.Type.SEND_LATER && c.message.isEmpty() && c.target.trim().contains(" ");
        if ((c.type == VoiceCommand.Type.UNKNOWN || runOn || runOnLater) && Contacts.allowed(s)) {
            List<String[]> splits = Everyday.messageSplits(runOn ? "message " + c.target.trim().toLowerCase(Locale.ROOT) : text.toLowerCase(Locale.ROOT));
            String[] pick = null;
            List<AppMatcher.App> contacts = splits.isEmpty() ? null : Contacts.withNumbers(s);
            if (runOn && contacts != null && AppMatcher.matchName(c.target, contacts) != null) splits.clear(); // "ravi kumar" is a saved name
            if (!splits.isEmpty()) {
                // A contact's full name said exactly wins ("ravi kumar"); otherwise the shortest name that matches,
                // so no word of the message is lost ("ravi" + "i'm coming", not "ravi i'm" + "coming").
                outer:
                for (String[] sp : splits) for (AppMatcher.App p : contacts) if (AppMatcher.norm(p.label).equals(AppMatcher.norm(sp[0]))) { pick = sp; break outer; }
                for (int i = splits.size() - 1; pick == null && i >= 0; i--) if (AppMatcher.matchName(splits.get(i)[0], contacts) != null) pick = splits.get(i);
                if (pick == null && splits.size() == 1 && SomeonesKin.of(splits.get(0)[0]) != null) pick = splits.get(0); // "tell priya's dad ...": says that nobody is saved so
            }
            // "message amma and nanna happy anniversary": both names, not "and nanna …" sent to Amma.
            if (pick != null && !runOn) { String[] all = Recipients.namesThenWords(splits.get(splits.size() - 1), s.people.labels()); if (all == null) all = Recipients.notSaved(pick); if (all != null) pick = all; }
            if (pick != null && (!runOnLater || !EndsInTime.timeOnly(pick[1]))) c = VoiceCommand.message(pick[0], pick[1]);
        }
        return c;
    }

    /** Whoever Jarvis just called or messaged: "message her too" means them. */
    private String recentPerson() {
        String noted = s.recentPerson();
        if (noted != null && noted.equals(WhatsAppChats.openPerson())) return noted; // the chat opened since then
        VoiceCommand last = SystemClock.elapsedRealtime() - s.lastActionAt < WakeWordService.LAST_ACTION_MS ? s.lastAction : null;
        return SayAgainOrSlower.person(last, noted);
    }

    /** Asks "did you say 15 or 50?" and runs the guess with the number picked; anything unclear does nothing. */
    private void askNumber(String text, List<String> guesses, int[] pair) { askNumber(text, guesses, pair, false); }

    /** again = this is the second ask: an unclear answer then ends (asked once more, never guessed). */
    private void askNumber(String text, List<String> guesses, int[] pair, boolean again) {
        s.remember(text, "unsure of the number: " + pair[0] + " or " + pair[1]);
        s.pending.clear();
        String question = again ? "Sorry Boss, " + pair[0] + " or " + pair[1] + "?" : PlanCheck.doubtQuestion(pair);
        s.say(question, () -> s.listen(r -> {
            String pick = PlanCheck.pickGuess(guesses, pair, r);
            boolean heard = !r.isEmpty() && r.get(0) != null && !r.get(0).trim().isEmpty();
            boolean stop = heard && (AnswerYesNo.read(r.get(0)) == AnswerYesNo.Answer.NO || ListenRecovery.endsFollowUp(r.get(0)));
            if (pick == null && !again && heard && !stop) { askNumber(text, guesses, pair, true); return; }
            if (pick == null) { s.remember(text, "number not picked"); s.say("Okay Boss, please say it again.", s::endInteraction); return; }
            List<String> one = new ArrayList<>();
            one.add(pick);
            handleCommand(one);
        }));
    }

    /** "Claude or Clock, Boss?": opens the one named and remembers it for these words; anything unclear is asked once more. */
    private void askApp(String text, AppChoice.Decision pick, List<AppMatcher.App> apps, boolean again) {
        s.remember(text, "unsure which app: " + pick.first.label + " or " + pick.second.label);
        s.pending.clear();
        s.softWake = false;
        s.session.touch(SystemClock.elapsedRealtime());
        s.say(AppChoice.question(pick.first, pick.second, again), () -> s.listen(r -> {
            AppMatcher.App chosen = AppChoice.answer(r, pick.first, pick.second);
            String said = r.isEmpty() ? null : r.get(0);
            boolean heard = said != null && !said.trim().isEmpty();
            boolean stop = heard && (AnswerYesNo.read(said) == AnswerYesNo.Answer.NO || ListenRecovery.endsFollowUp(said));
            if (chosen == null && heard && !stop && !again) { askApp(text, pick, apps, true); return; }
            if (chosen == null) { s.remember(text, "app not picked"); s.say("Okay Boss.", s::endInteraction); return; }
            FixLast.chose(java.util.Arrays.asList(pick.first.label, pick.second.label), chosen == pick.first ? 0 : 1); // for "the other one"
            boolean kept = Learning.learnApp(s, pick.key, chosen);
            s.remember(text, "picked " + chosen.label + (kept ? "; remembered for \"" + pick.key + "\"" : ""));
            List<String> one = new ArrayList<>();
            one.add(text);
            s.commands.execute(text, new VoiceCommand(VoiceCommand.Type.OPEN_APP, chosen.label), one, apps, false);
        }));
    }

    /** Asks for the missing time ("For how long?") and runs the bare command completed with the next answer. */
    private void askMissing(String text, AskMissing.Kind kind) { askMissing(text, kind, false); }

    /** again = the second ask (the same question once more): an unclear answer then ends instead of a third ask. */
    private void askMissing(String text, AskMissing.Kind kind, boolean again) {
        s.remember(text, "asked for the missing part of a " + kind);
        s.pending.clear();
        s.softWake = false;
        s.session.touch(SystemClock.elapsedRealtime());
        final String alarm = kind == AskMissing.Kind.CANCEL_ALARM ? Extras.nextAlarmDay(s) : null, clock = alarm == null ? null : Extras.nextAlarmClock(s);
        s.say(alarm == null ? AskMissing.question(kind) : AskMissing.thatAlarm(alarm), () -> s.listen(r -> {
            String said = r.isEmpty() ? null : r.get(0);
            String cmd = said == null ? null : WakePhrase.command(said); // "Hey Jarvis, 6 30" answers too
            if (cmd != null && !cmd.isEmpty()) said = cmd;
            String whole = ListenRecovery.endsFollowUp(said) ? null : AskMissing.complete(kind, text, said);
            if (clock != null && said != null && AskMissing.thatOne(clock, said) != null) whole = AskMissing.thatOne(clock, said);
            // "hmm", half a word: asked once more. "Never mind", "nahi", silence: ends.
            boolean unclear = said != null && !said.trim().isEmpty() && !ListenRecovery.endsFollowUp(said) && AnswerYesNo.read(said) != AnswerYesNo.Answer.NO
                    && VoiceCommand.parse(said).type == VoiceCommand.Type.UNKNOWN && AskMissing.bare(said) == null;
            if (whole == null && unclear && !again) { askMissing(text, kind, true); return; }
            if (whole == null) { s.remember(text, "missing part not given"); s.say("Okay Boss.", s::endInteraction); return; }
            List<String> one = new ArrayList<>();
            one.add(whole);
            handleCommand(one);
        }));
    }

    /** Asks the question of a command that can be read two ways, and runs it as the answer says; asked once more when unclear. */
    private void askUnclear(String text, AskUnclear.Ask ask, boolean again) {
        s.softWake = false;
        s.session.touch(SystemClock.elapsedRealtime());
        VoiceCommand clear = ask.question == null ? ask.done("") : null;
        if (clear != null) { runAnswered(text, clear); return; }
        if (ask.question == null) { handleCommand(new ArrayList<>(java.util.Collections.singletonList(ask.complete("")))); return; }
        s.remember(text, "asked: " + ask.question);
        s.say(ask.question, () -> s.listen(r -> {
            String said = r.isEmpty() || r.get(0) == null ? "" : r.get(0).trim();
            String cmd = said.isEmpty() ? null : WakePhrase.command(said); // "Hey Jarvis, minutes" answers too
            if (cmd != null && !cmd.isEmpty()) said = cmd;
            VoiceCommand done = said.isEmpty() ? ask.otherwise() : ask.done(said);
            if (done != null) { runAnswered(text, done); return; }
            String whole = said.isEmpty() ? null : ask.complete(said);
            if (whole != null) { handleCommand(new ArrayList<>(java.util.Collections.singletonList(whole))); return; }
            boolean over = said.isEmpty() || ListenRecovery.endsFollowUp(said) || AnswerYesNo.read(said) == AnswerYesNo.Answer.NO || VoiceCommand.parse(said).type != VoiceCommand.Type.UNKNOWN;
            if (!over && !again) { askUnclear(text, ask, true); return; }
            s.remember(text, "no clear answer: nothing done");
            s.say("Okay Boss.", s::endInteraction);
        }));
    }

    /** A message whose words end in a time: scheduled, or "tomorrow at 9, or now?". False when there is nothing to ask. */
    boolean askTime(String text, VoiceCommand c) {
        AskUnclear.Ask ask = EndsInTime.ask(text, c, java.time.LocalDate.now());
        if (ask == null) return false;
        askUnclear(text, ask, false);
        return true;
    }

    /** A message for later goes to one person at a time, so several people get one each, read back one by one. */
    void runAnswered(String text, VoiceCommand c) {
        List<String> names = c.type == VoiceCommand.Type.SEND_LATER ? s.people.several(c.target) : null;
        if (names != null && names.size() > 1) {
            List<VoiceCommand> rest = new ArrayList<>(s.pending);
            s.pending.clear();
            for (int i = 1; i < names.size(); i++) s.pending.add(EndsInTime.to(c, names.get(i)));
            s.pending.addAll(rest);
            s.pendingHeard = text; s.pendingGuesses = java.util.Collections.singletonList(text);
            c = EndsInTime.to(c, names.get(0));
        }
        s.commands.execute(text, c, java.util.Collections.singletonList(text), null, true);
    }

    /** When the quiet listen of conversation mode began, and the command that got its "go on" beep. */
    private long listeningSince, beepedFor;

    /** A quiet listen heard nothing: end silently (conversation mode then listens again, slower when it keeps failing at once). */
    void quietMiss() {
        s.followUps = 0;
        if (s.sessionListen) s.nextSessionDelay = s.session.missed(SystemClock.elapsedRealtime() - listeningSince);
        s.endInteraction();
    }

    /**
     * Conversation mode: instead of going back to waiting for "Hey Jarvis", listen for the next command.
     * Returns false when the 10 minutes are over, Jarvis was stopped, or a call needs the microphone.
     */
    boolean continueConversation() {
        long now = SystemClock.elapsedRealtime();
        if (s.stopping || s.mode != WakeWordService.Mode.RESPONDING || !s.session.active(now)) return false;
        if (!ListenPolicy.micHears(s.audioMode(), WhatsAppSender.running()) || s.phoneLocked()) { s.session.end(); return false; }
        long pausedFor = WakeWordService.prefs(s).getLong(WakeWordService.KEY_PAUSED_UNTIL, 0) - System.currentTimeMillis();
        if (pausedFor > 0 && !Interpreter.on()) { s.session.end(); return false; } // who opens the live translator wants to be heard
        // A video or music out loud drowns the next command, and its own talk can be taken for one. So for a short while it is
        // lowered, and after that "Hey Jarvis" is needed again: the wake word is heard over it better than a sentence is.
        boolean loud = s.sound.loud();
        if (loud && s.session.quietFor(now) > ActiveSession.LOUD_MS) { s.remember("", "a video or music is playing: say \"Hey Jarvis\" for the next command"); s.session.end(); return false; }
        s.sound.duck(loud && !aboutSound(s.lastStep, s.lastActionHeard));
        boolean cue = goOn(s.lastStep) && s.lastActionAt != beepedFor && s.lastActionAt > s.speech.endedAt; // done without a word: a beep says "go on"
        if (cue) beepedFor = s.lastActionAt;
        s.refreshVoiceSettings(); // voice ID, noisy place mode or interrupting may have changed in setup since "Hey Jarvis"
        Speed.warmUp(s); // a follow-up after minutes of local-only commands: the AI's connection reopens while the owner talks
        if (!ListenPolicy.conversationWithoutWake(s.owner != null, s.fastOn || s.ears.live() || s.ears.talks())) { s.remember("", "voice ID on without fast listening: say \"Hey Jarvis\" for each command"); s.session.end(); return false; }
        s.sessionListen = true;
        s.primeWithPreroll = false;
        s.followUps = 0;
        s.pending.clear();
        s.turn++;
        final int myTurn = s.turn;
        WakeWordService.state = "Active: say \"Stop Jarvis\" to end";
        s.updateNotification("Active for " + s.session.minutesLeft(now) + " more min. Just talk, or say \"Stop Jarvis\".", false);
        VoiceBus.state("Ready");
        long delay = s.nextSessionDelay;
        s.nextSessionDelay = 150;
        s.main.removeCallbacks(s.watchdog);
        s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS + delay);
        s.main.postDelayed(() -> {
            if (myTurn != s.turn || s.mode != WakeWordService.Mode.RESPONDING || s.stopping) return;
            if (!s.session.active(SystemClock.elapsedRealtime())) { s.endInteraction(); return; }
            listeningSince = SystemClock.elapsedRealtime();
            if (cue) s.ears.beep();
            s.listen(r -> {
                if (r.isEmpty() || r.get(0) == null || r.get(0).trim().isEmpty()) { quietMiss(); return; }
                handleCommand(r);
            }, 0, true);
        }, delay);
        return true;
    }

    /** Commands about the sound itself: it isn't lowered right after them, or "play a song" and "volume up" would seem not to work. */
    static boolean aboutSound(VoiceCommand.Type t, String heard) {
        if (t == VoiceCommand.Type.SEARCH) return heard != null && VoiceCommand.wantsPlay(heard);
        return t == VoiceCommand.Type.MEDIA || t == VoiceCommand.Type.PLAY_ITEM || t == VoiceCommand.Type.VOLUME || t == VoiceCommand.Type.VOLUME_SET || t == VoiceCommand.Type.STREAM_VOLUME;
    }

    /** Jobs on the screen that people ask for again and again ("scroll down", "scroll down"). */
    static boolean goOn(VoiceCommand.Type t) { return t == VoiceCommand.Type.SCROLL || t == VoiceCommand.Type.TAP || t == VoiceCommand.Type.BACK || t == VoiceCommand.Type.SCREEN_CMD; }

    /** Runs the next queued step, if any. Returns true if one was started. */
    boolean runPending() {
        if (s.pending.isEmpty() || s.mode != WakeWordService.Mode.RESPONDING || s.stopping) { s.pending.clear(); return false; }
        final VoiceCommand next = s.pending.poll();
        s.main.removeCallbacks(s.watchdog);
        s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
        final int myTurn = s.turn;
        // "open YouTube then scroll down": a step that works on the screen must wait for the opened app,
        // or it scrolls (or taps) the home screen while YouTube is still starting.
        // An app (or its search results) needs a moment to open before Jarvis can use its screen; a torch or a volume doesn't (StepWait).
        long delay = s.lastStep == VoiceCommand.Type.PHOTO && WhatsAppSender.running() ? StepWait.PHOTO_MS : StepWait.before(s.lastStep, next.type);
        s.main.postDelayed(() -> { if (s.mode == WakeWordService.Mode.RESPONDING && myTurn == s.turn) s.commands.execute(s.pendingHeard, next, s.pendingGuesses, null, true); }, delay);
        return true;
    }

    static boolean needsScreen(VoiceCommand.Type t) {
        switch (t) {
            case SCROLL: case TAP: case TYPE: case PLAY_ITEM: case READ_SCREEN: case SEARCH: case SCREEN_TASK: return true;
            default: return false;
        }
    }

    void noteOpened(String said) {
        s.lastOpenSpoken = said == null ? "" : said;
        s.lastOpenAt = SystemClock.elapsedRealtime();
    }

    /** Teaches "said" -> the app named by "appWords", then opens it. */
    void learnAppName(String heard, String said, String appWords, List<AppMatcher.App> apps, boolean open) {
        String key = Learning.spokenKey(said);
        AppMatcher.App app = AppMatcher.match(appWords, apps);
        if (!key.isEmpty() && app == null && !open) {
            // "when I say bro, I mean Ravi": no app by that name, so it's kept as a lesson (the AI reads it with requests).
            Lessons.Taught t = Lessons.teach(s, said, "", appWords);
            if (t.refused != null) { s.remember(heard, "lesson refused"); s.say(t.refused, s::endInteraction); return; }
            s.remember(heard, "lesson learned: " + t.lesson.when + " = " + t.lesson.describe());
            s.say(Lessons.confirm(t), s::endInteraction);
            return;
        }
        AppMatcher.App known = key.isEmpty() || app == null ? null : AppMatcher.aliasInstead(key, app, apps); // "when I say cloud, open Clock"
        if (known != null) { s.remember(heard, "not learned: " + key + " is " + known.label); s.say("Boss, " + key + " is how I hear " + known.label + ", so I'll keep opening " + known.label + " for it.", s::endInteraction); return; }
        if (key.isEmpty() || app == null) { s.remember(heard, "could not learn: no app " + appWords); s.say("Boss, I couldn't find " + appWords + ". Please say the app's name as it shows on the phone.", s::endInteraction); return; }
        if (!Learning.learnApp(s, key, app)) { s.remember(heard, "refused to learn " + app.label); s.say("Boss, I don't learn shortcuts for money or password apps.", s::endInteraction); return; }
        noteOpened(key);
        s.remember(heard, "learned: " + key + " = " + app.label);
        Intent launch = open ? s.getPackageManager().getLaunchIntentForPackage(app.packageName) : null;
        s.say("Got it, Boss. When you say " + key + ", I'll open " + app.label + ".", () -> { if (launch != null) AppOpener.open(s, launch); s.endInteraction(); });
    }
}
