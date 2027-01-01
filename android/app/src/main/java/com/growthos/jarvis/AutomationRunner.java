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
        List<String> said = Automations.safeSteps(s, a);
        List<VoiceCommand> steps = new ArrayList<>();
        for (String st : said) steps.add(VoiceCommand.parse(st));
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

    /** One job at its time. byItself: it waits while the owner talks with Jarvis, and is dropped when a call or music began meanwhile. */
    void runNow(VoiceCommand job, int attempt, boolean byItself) {
        if (s.stopping) return;
        if (s.mode == WakeWordService.Mode.RESPONDING) {
            if (attempt < 6) s.main.postDelayed(() -> runNow(job, attempt + 1, byItself), byItself ? 20_000L : 3_000L);
            return;
        }
        if (byItself && !DailyBriefing.quietToSpeak(s)) return; // its notification stays
        s.mode = WakeWordService.Mode.RESPONDING;
        s.turn++;
        s.quietRun = false;
        s.pending.clear();
        s.main.removeCallbacks(s.watchdog);
        s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
        s.commands.execute("sheet reminder", job, java.util.Collections.singletonList("sheet reminder"), null, true);
    }
}
