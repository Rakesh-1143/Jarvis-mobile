package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;

/**
 * After {@link PlanCheck}: asks the one clarifying question and runs a checked plan, for {@link CommandRunner#brain}.
 * Main thread only.
 */
final class PlanRunner {
    private final WakeWordService s;
    private final CommandRunner commands;

    PlanRunner(WakeWordService s, CommandRunner commands) { this.s = s; this.commands = commands; }

    /** Acts on the verdict: one question, a read-back that waits for a yes, or the steps at once. */
    void act(String heard, PlanCheck.Verdict v, List<VoiceCommand> steps, List<String> guesses, List<AppMatcher.App> appList, boolean secondTry) {
        // Asked once already: read the plan back and act only on a yes (never a second question).
        if (v.ask != null && secondTry) v.readBackInsteadOfAsking(steps);
        if (v.ask != null) { clarify(heard, guesses, appList, v.ask); return; }
        if (v.run.isEmpty()) { s.say("Boss, " + v.skippedNote(), s::endInteraction); return; }
        if (v.confirm != null) {
            final PlanCheck.Verdict plan = v;
            s.say(v.confirm, () -> s.listen(ans -> {
                boolean yes = false;
                for (String g : ans) if (g != null && VoiceCommand.isYes(g)) { yes = true; break; }
                if (!yes) { s.remember(heard, "plan not confirmed"); s.say("Okay Boss, I won't. Tell me again what you need.", s::endInteraction); return; }
                s.remember(heard, "plan confirmed");
                run(heard, plan, guesses, appList);
            }));
            return;
        }
        run(heard, v, guesses, appList);
    }

    /**
     * Asks one short question ("Which Ravi?", "6 in the morning or evening?") instead of guessing, then gives the AI the
     * request again together with the answer. Silence, "no" or "cancel" ends it without doing anything.
     */
    void clarify(String heard, List<String> guesses, List<AppMatcher.App> apps, String question) {
        s.remember(heard, "asked: " + question);
        GeminiClient.noteSpoken(question);
        s.say(question, () -> s.listen(r -> {
            String a = r.isEmpty() || r.get(0) == null ? "" : r.get(0).trim();
            VoiceCommand.Type t = a.isEmpty() ? VoiceCommand.Type.CANCEL : VoiceCommand.parse(a).type;
            if (t == VoiceCommand.Type.CANCEL || t == VoiceCommand.Type.END_SESSION || t == VoiceCommand.Type.STOP_LISTENING) {
                s.remember(heard, "clarification cancelled"); s.say("Okay Boss.", s::endInteraction); return;
            }
            List<String> again = new ArrayList<>();
            again.add(heard + " (" + question + " " + a + ")");
            for (String g : r) if (g != null && !g.trim().isEmpty() && !g.trim().equals(a) && again.size() < 3) again.add(heard + " (" + question + " " + g.trim() + ")");
            commands.brain(again.get(0), again, apps, true);
        }));
    }

    /** Runs the checked plan: says what was left out first, then the steps one after another. */
    void run(String heard, PlanCheck.Verdict v, List<String> guesses, List<AppMatcher.App> apps) {
        // Keep jobs still waiting from the same sentence ("…, then this part, then turn on dnd").
        List<VoiceCommand> later = new ArrayList<>(s.pending);
        s.pending.clear();
        for (int i = 1; i < v.run.size(); i++) s.pending.add(v.run.get(i));
        s.pending.addAll(later);
        if (later.isEmpty()) { s.pendingHeard = heard; s.pendingGuesses = guesses; }
        final VoiceCommand first = v.run.get(0);
        if (v.skipped.isEmpty()) { commands.execute(heard, first, guesses, apps, true); return; }
        s.say("Boss, " + v.skippedNote(), () -> commands.execute(heard, first, guesses, apps, true));
    }

    static String plan(List<VoiceCommand> steps) {
        StringBuilder what = new StringBuilder();
        for (VoiceCommand bc : steps) what.append(what.length() > 0 ? ", then " : "").append(bc.type).append(bc.target.isEmpty() ? "" : " " + bc.target);
        return what.toString();
    }
}
