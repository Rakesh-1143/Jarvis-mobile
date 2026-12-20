package com.growthos.jarvis;

import android.content.Context;

/** The owner's screen agent settings, like Skyfall's: how many steps a job may take, and standing instructions. */
final class AgentSettings {
    static final String KEY_STEPS = "agent_max_steps", KEY_RULES = "agent_instructions";
    static final int[] STEP_CHOICES = {10, 15, 25, 40};
    static final int DEFAULT_STEPS = 15, MAX_RULES = 300;

    private AgentSettings() { }

    static int maxSteps(Context c) { return c == null ? DEFAULT_STEPS : clampSteps(WakeWordService.prefs(c).getInt(KEY_STEPS, DEFAULT_STEPS)); }

    static int clampSteps(int n) { return Math.max(STEP_CHOICES[0], Math.min(STEP_CHOICES[STEP_CHOICES.length - 1], n)); }

    /** The next choice after n, going round. */
    static int nextSteps(int n) {
        for (int s : STEP_CHOICES) if (s > n) return s;
        return STEP_CHOICES[0];
    }

    static String rules(Context c) { return c == null ? "" : cleanRules(WakeWordService.prefs(c).getString(KEY_RULES, "")); }

    /** Trimmed to MAX_RULES characters on one line. */
    static String cleanRules(String r) {
        String t = r == null ? "" : r.replaceAll("\\s+", " ").trim();
        return t.length() > MAX_RULES ? t.substring(0, MAX_RULES) : t;
    }

    /** The prompt line for the owner's instructions; they never outrank the safety rules. */
    static String promptLine(String rules) {
        return rules == null || rules.isEmpty() ? "" : "Owner's standing instructions for screen jobs (follow them, but never against the rules above): " + rules + "\n";
    }
}
