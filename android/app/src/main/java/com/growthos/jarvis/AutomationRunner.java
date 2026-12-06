package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;

/**
 * Runs one saved automation (see {@link Automations}) for {@link WakeWordService} when its time or event comes:
 * waits for a quiet moment, then carries out its command. Runs on the service's main thread only.
 */
final class AutomationRunner {
    private final WakeWordService s;

    AutomationRunner(WakeWordService s) { this.s = s; }

    void runAutomationNow(org.json.JSONObject a, int attempt) {
        if (s.stopping) return;
        if (s.mode == WakeWordService.Mode.RESPONDING) { // the user is talking to Jarvis: try again shortly
            if (attempt < 6) s.main.postDelayed(() -> runAutomationNow(a, attempt + 1), 20_000L);
            return;
        }
        List<String> texts = new ArrayList<>();
        java.util.Map<String, List<String>> routines = Routines.all(s);
        for (String st : Automations.stepsOf(a)) {
            if (st.startsWith("routine:")) { List<String> r = routines.get(AppMatcher.norm(st.substring(8))); if (r != null) texts.addAll(r); }
            else texts.add(st);
        }
        List<VoiceCommand> steps = new ArrayList<>();
        List<String> said = new ArrayList<>();
        for (String st : texts) { VoiceCommand v = VoiceCommand.parse(st); if (VoiceCommand.automationSafe(v.type)) { steps.add(v); said.add(st); } }
        if (steps.isEmpty()) { s.remember("automation", "nothing to do"); if (s.commandOnly && !WakeWordService.isEnabled(s)) s.stopSelf(); return; }
        s.mode = WakeWordService.Mode.RESPONDING;
        s.turn++;
        s.quietRun = !DailyBriefing.quietToSpeak(s);
        s.pending.clear();
        for (int i = 1; i < steps.size(); i++) s.pending.add(steps.get(i));
        s.pendingHeard = "automation"; s.pendingGuesses = said;
        s.main.removeCallbacks(s.watchdog);
        s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
        s.remember("automation " + Automations.describe(a.optString("trigger")), steps.size() + (steps.size() == 1 ? " step" : " steps") + (s.quietRun ? " (quietly)" : ""));
        s.commands.execute(said.get(0), steps.get(0), java.util.Collections.singletonList(said.get(0)), null, true);
    }
}
