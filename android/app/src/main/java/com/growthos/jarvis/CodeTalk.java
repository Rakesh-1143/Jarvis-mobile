package com.growthos.jarvis;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/**
 * Writing code by talking: "write a calculator in HTML" opens {@link CodeActivity} and shows the code while the AI writes
 * it; Jarvis then says in a sentence or two what it made and keeps listening, so "make the buttons blue", "add a history",
 * "explain it" or "undo" need no "Hey Jarvis". The code is never read aloud and never run. Main thread only, except the
 * request itself.
 */
final class CodeTalk {
    private CodeTalk() { }

    /** How often the turn is kept open while the AI writes, and when Jarvis says that it still does. */
    private static final long ALIVE_MS = 10_000, STILL_MS = 45_000;

    /** Counts the requests, so one that was stopped never touches the screen of the next. Main thread only. */
    private static int jobs;

    /** Takes the sentence when it is about code; false leaves it to Jarvis's other commands. */
    static boolean handle(WakeWordService s, String text) {
        boolean onScreen = CodeActivity.showing();
        if (!onScreen && !CodeAsk.names(text)) return false; // almost every sentence stops here
        CodeDesk desk = CodeDesk.get(s);
        boolean recent = desk.recent(System.currentTimeMillis());
        CodeAsk.What what = CodeAsk.read(text, onScreen && desk.now != null, recent, onScreen ? VoiceCommand.parse(text).type : VoiceCommand.Type.UNKNOWN);
        if (what == CodeAsk.What.NONE || what == CodeAsk.What.SHOW && desk.now == null) return false;
        s.pending.clear();
        s.softWake = false;
        s.session.touch(SystemClock.elapsedRealtime());
        if (s.phoneLocked()) {
            s.remember(text, "code: the phone is locked");
            s.say("Unlock your phone, then ask me again, Boss.", s::endInteraction);
            return true;
        }
        switch (what) {
            case WRITE: write(s, text, null, null, true); return true;
            case CHANGE: write(s, text, desk.now, null, false); return true;
            case CONTINUE: finish(s, text, desk); return true;
            case SHOW: s.remember(text, "code: opened " + desk.now.name); QuickAct.open(s, "Here is your code, Boss.", screen(s)); return true;
            case UNDO: {
                boolean done = desk.undo();
                if (done) { desk.talked(text, "I went back to the version before."); desk.save(s); CodeActivity.refresh(); }
                s.remember(text, done ? "code: undid the last change" : "code: nothing to undo");
                s.say(done ? "Done, Boss. The earlier version is back." : "Boss, there is no earlier version.", s::endInteraction);
                return true;
            }
            case COPY: s.remember(text, "code: copied"); s.say(CodeOut.copy(s, desk.now), s::endInteraction); return true;
            case SAVE: s.remember(text, "code: saved"); CodeOut.save(s, desk.now, said -> s.say(said, s::endInteraction)); return true;
            case SHARE: s.remember(text, "code: share sheet"); QuickAct.open(s, "Choose where to share it, Boss.", CodeOut.share(desk.now)); return true;
            default: // CLOSE
                s.remember(text, "code: closed");
                CodeActivity.close();
                s.say("Okay Boss. Say show my code to open it again.", s::endInteraction);
                return true;
        }
    }

    static Intent screen(Context c) { return new Intent(c, CodeActivity.class); }

    /** "Continue the code": the rest of a file that was cut off; a whole file has nothing to continue. */
    private static void finish(WakeWordService s, String text, CodeDesk desk) {
        if (desk.now.complete) {
            s.remember(text, "code: already complete");
            s.say("Boss, the code is complete. Tell me what to add or change.", s::endInteraction);
            return;
        }
        String asked = desk.turns.isEmpty() ? "Write " + desk.now.name : desk.turns.get(desk.turns.size() - 1).asked;
        write(s, asked, null, CodeWriter.begun(desk.now), false);
    }

    /** begun = a cut-off reply to finish, or null; fresh = new code, not a change. */
    private static void write(WakeWordService s, String asked, CodeDesk.Version base, String begun, boolean fresh) {
        GeminiClient.Problem no = !GeminiClient.hasKey(s) ? GeminiClient.Problem.NO_KEY : !GeminiClient.online(s) ? GeminiClient.Problem.OFFLINE : null;
        if (no != null) { failed(s, asked, no, base != null || begun != null); return; }
        if (base != null && base.code.length() > CodeWriter.MAX_CODE) {
            s.remember(asked, "code: too long to change");
            s.say("Boss, this code is too long for me to change by voice.", s::endInteraction);
            return;
        }
        s.session.start(SystemClock.elapsedRealtime()); // the talk goes on without "Hey Jarvis", however it began
        final CodeDesk desk = CodeDesk.get(s);
        final List<CodeDesk.Turn> talk = fresh || begun != null ? Collections.emptyList() : new java.util.ArrayList<>(desk.turns);
        final int myTurn = s.turn;
        final int job = ++jobs;
        final AtomicBoolean on = new AtomicBoolean(true); // read by the request's thread
        final BooleanSupplier wanted = () -> {
            if (on.get() && (myTurn != s.turn || s.mode != WakeWordService.Mode.RESPONDING || s.stopping)) { // stopped, or a new command
                on.set(false);
                if (job == jobs) CodeActivity.writing(null);
            }
            return on.get();
        };
        s.updateNotification("Writing code…", false);
        VoiceBus.state("Thinking");
        CodeActivity.writing(begun == null ? "" : begun);
        String words = base != null ? "On it, Boss." : begun != null ? "Finishing it, Boss." : "Writing it, Boss.";
        if (CodeActivity.showing()) s.say(words, null); else QuickAct.open(s, words, screen(s), null);
        final long started = SystemClock.elapsedRealtime();
        final Runnable alive = new Runnable() {
            private boolean told;
            @Override public void run() {
                if (!wanted.getAsBoolean()) return;
                s.main.removeCallbacks(s.watchdog);
                s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
                s.ensureMic(); // "Hey Jarvis" stops it
                if (!told && SystemClock.elapsedRealtime() - started > STILL_MS) { told = true; s.say("Still writing, Boss.", null); }
                s.main.postDelayed(this, ALIVE_MS);
            }
        };
        s.main.post(alive);
        new Thread(() -> {
            CodeWriter.Result r;
            try { r = CodeWriter.write(s, asked, base, talk, begun, t -> s.main.post(() -> { if (wanted.getAsBoolean()) CodeActivity.writing(t); }), on::get); }
            catch (RuntimeException e) { ErrorLog.ignored("CodeTalk.write", e); r = new CodeWriter.Result(); r.problem = GeminiClient.Problem.BUSY; }
            final CodeWriter.Result got = r;
            s.main.post(() -> {
                s.main.removeCallbacks(alive);
                if (!wanted.getAsBoolean()) return;
                CodeActivity.writing(null);
                if (got.text == null) failed(s, asked, got.problem, base != null || begun != null); else arrived(s, desk, asked, got, base, begun, fresh);
            });
        }, "jarvis-code").start();
    }

    private static void failed(WakeWordService s, String asked, GeminiClient.Problem why, boolean had) {
        s.remember(asked, "code: failed, " + why);
        s.say(GeminiClient.problemText(why, GeminiClient.lastProvider) + (had ? " Your code is unchanged." : ""), s::endInteraction);
    }

    private static void arrived(WakeWordService s, CodeDesk desk, String asked, CodeWriter.Result got, CodeDesk.Version base, String begun, boolean fresh) {
        CodeReply r = CodeReply.read(got.text);
        String said = spoken(r.say);
        if (r.code == null || r.code.trim().isEmpty()) { // an answer about the code, or a question back
            if (said.isEmpty()) { failed(s, asked, GeminiClient.Problem.EMPTY, base != null); return; }
            if (fresh) desk.turns.clear();
            desk.talked(asked, said);
            desk.save(s);
            s.remember(asked, "code: answered");
            if (!said.endsWith("?")) { s.say(said, s::endInteraction); return; }
            s.say(said, () -> s.listen(heard -> {
                String a = heard.isEmpty() || heard.get(0) == null ? "" : heard.get(0).trim();
                if (ListenRecovery.endsFollowUp(a)) { s.say("Okay Boss.", s::endInteraction); return; }
                write(s, a, base, null, false);
            }));
            return;
        }
        CodeDesk.Version v = new CodeDesk.Version(r.file, r.lang, r.code, r.complete);
        if (begun != null) desk.finish(v); else desk.put(v, base == null && fresh);
        if (begun != null || said.isEmpty()) said = begun != null && r.complete ? "The code is complete now, Boss." : base == null ? "Here is your code, Boss." : "Done, Boss.";
        if (begun == null) desk.talked(asked, said);
        desk.save(s);
        CodeActivity.refresh();
        s.remember(asked, "code: " + (base == null ? "wrote " : "changed ") + v.name + ", " + CodeReply.lines(v.code) + " lines" + (v.complete ? "" : ", cut off"));
        if (!v.complete) said = "Boss, the code was cut off before the end. Say continue the code, and I'll write the rest.";
        if (!CodeActivity.showing()) said += CodeOut.notice(s, v) ? " Tap my notification to see the code." : " Say show my code to see it.";
        s.say(said, s::endInteraction);
    }

    /** At most a few short sentences are spoken, whatever the AI wrote. */
    static String spoken(String say) {
        String t = say == null ? "" : say.trim();
        if (t.length() <= 320) return t;
        int cut = -1;
        for (int i = 0; i < 320; i++) if (".!?\u0964".indexOf(t.charAt(i)) >= 0 && t.charAt(i + 1) == ' ') cut = i + 1;
        return cut > 0 ? t.substring(0, cut) : t.substring(0, t.lastIndexOf(' ', 320) > 0 ? t.lastIndexOf(' ', 320) : 320);
    }
}
