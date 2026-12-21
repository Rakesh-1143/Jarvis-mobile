package com.growthos.jarvis;

import java.util.List;

/**
 * The words sent with each screen agent step (after ScreenAgent.SYSTEM), kept free of Android so their size can be
 * measured in tests (AgentPromptSizeTest). Built for speed without losing what the AI needs to choose well:
 *  - Stable first: the job, standing tips and rules, then the steps done so far (which only grow), then the step
 *    count and the screen, which change every step. Services keep the read start of a request for a while (Gemini and
 *    OpenAI by themselves, Claude with cache_control), so a longer shared start means less to read again each step.
 *  - The latest steps in full, older ones cut short. A step that failed or changed nothing stays whole (so the AI
 *    doesn't try it again), and so does every answer the owner gave, however long ago.
 *  - Short notes: the screenshot's explanation lives once in the rules, not in every step.
 */
final class AgentPrompt {
    /** The latest steps shown whole; the ones before them shortened; anything older is only counted. */
    static final int FULL_STEPS = 5, SHORT_STEPS = 5, SHORT_CHARS = 40;
    /** Said when a screenshot goes with the step (the rules explain the numbered boxes). */
    static final String SHOT_NOTE = "\n(Screenshot attached.)";

    private AgentPrompt() { }

    /** One step's words. hint, rules, guide and extras may be null or empty; log is the steps done so far, oldest first. */
    static String build(String goal, String hint, String rules, String guide, String extras, int step, int maxSteps, List<String> log, String screen) {
        StringBuilder b = new StringBuilder("Job: ").append(goal).append('\n');
        if (hint != null && !hint.isEmpty()) b.append("Tip from earlier: ").append(hint).append('\n');
        if (rules != null) b.append(rules);
        if (guide != null) b.append(guide);
        if (extras != null) b.append(extras);
        b.append(history(log));
        b.append("Step ").append(step).append(" of at most ").append(maxSteps).append('\n');
        b.append("Screen now:\n").append(screen == null ? "" : screen);
        return b.toString();
    }

    /** "Done so far:" with the steps, or "" before the first step. */
    static String history(List<String> log) {
        if (log == null || log.isEmpty()) return "";
        StringBuilder b = new StringBuilder("Done so far:\n");
        int n = log.size(), fullFrom = Math.max(0, n - FULL_STEPS), shortFrom = Math.max(0, fullFrom - SHORT_STEPS);
        int hidden = 0;
        for (int i = 0; i < shortFrom; i++) { // the oldest: only counted, except the owner's answers
            String line = log.get(i) == null ? "" : log.get(i);
            if (!ownerSaid(line)) { hidden++; continue; }
            hidden = earlier(b, hidden);
            b.append("- ").append(line).append('\n');
        }
        earlier(b, hidden);
        for (int i = shortFrom; i < n; i++) {
            String line = log.get(i) == null ? "" : log.get(i);
            b.append("- ").append(i >= fullFrom || keepWhole(line) ? line : ScreenLine.clip(line, SHORT_CHARS)).append('\n');
        }
        return b.toString();
    }

    private static int earlier(StringBuilder b, int hidden) {
        if (hidden > 0) b.append("- (").append(hidden).append(hidden == 1 ? " earlier step)\n" : " earlier steps)\n");
        return 0;
    }

    /** A step whose words matter whole: it failed, missed or changed nothing (so it isn't tried again), or the owner answered. */
    static boolean keepWhole(String line) { return ownerSaid(line) || !AgentQueue.lastStepOk(line); }

    /** The owner's own answer or hand-over: never shortened or dropped. */
    static boolean ownerSaid(String line) { return line != null && (line.contains("Owner said:") || line.startsWith("Asked the owner to do")); }
}
