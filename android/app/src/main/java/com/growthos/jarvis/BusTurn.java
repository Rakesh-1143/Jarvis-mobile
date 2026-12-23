package com.growthos.jarvis;

import java.util.Locale;

/** The Turn given to VoiceBus handlers. Everything runs on the main thread and only while this command is current. */
final class BusTurn implements VoiceBus.Turn {
    private final WakeWordService s;
    private final int id;
    private boolean finished;
    /** How long one AI step of a job may take before Jarvis says so and stops: just before the watchdog would end it silently. */
    static final long STEP_LIMIT_MS = 55_000;
    private int beat; // grows with every sign of life, so only the newest step's limit counts

    BusTurn(WakeWordService s, int id) { this.s = s; this.id = id; }

    @Override public boolean active() { return !finished && id == s.turn && s.mode == WakeWordService.Mode.RESPONDING && !s.stopping; }

    private void keepAlive() { beat++; s.main.removeCallbacks(s.watchdog); s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS); }

    @Override public void say(String text) {
        s.main.post(() -> { if (!active()) return; finished = true; keepAlive(); s.say(text, s::endInteraction); });
    }

    @Override public void ask(String text, java.util.function.Consumer<String> answer) {
        s.main.post(() -> {
            if (!active()) return;
            keepAlive();
            s.say(text, () -> s.listen(r -> {
                if (!active()) return;
                keepAlive();
                answer.accept(r.isEmpty() || r.get(0) == null ? "" : r.get(0).toLowerCase(Locale.ROOT));
            }));
        });
    }

    @Override public void done() { s.main.post(() -> { if (!active()) return; finished = true; s.endInteraction(); }); }

    @Override public void sayThen(String text, Runnable next) {
        s.main.post(() -> { if (!active()) return; keepAlive(); s.say(text, () -> { if (active()) { keepAlive(); next.run(); } }); });
    }

    @Override public void working() {
        s.main.post(() -> {
            if (!active()) return;
            s.main.removeCallbacks(s.watchdog);
            s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS + 30000); // a Gemini step can take up to ~45 s on slow internet
            final int b = ++beat;
            s.main.postDelayed(() -> { if (b == beat) say(GeminiClient.problemText(GeminiClient.Problem.TIMEOUT, AiProvider.currentProvider(s)) + " I stopped the job."); }, STEP_LIMIT_MS);
            s.ensureMic(); // "Hey Jarvis" stops the job
        });
    }
}
