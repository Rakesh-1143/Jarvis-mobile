package com.growthos.jarvis;

import java.util.Locale;

/** The Turn given to VoiceBus handlers. Everything runs on the main thread and only while this command is current. */
final class BusTurn implements VoiceBus.Turn {
    private final WakeWordService s;
    private final int id;
    private boolean finished;

    BusTurn(WakeWordService s, int id) { this.s = s; this.id = id; }

    @Override public boolean active() { return !finished && id == s.turn && s.mode == WakeWordService.Mode.RESPONDING && !s.stopping; }

    private long openUntil; // elapsedRealtime

    private void keepAlive() { keepOpen(WakeWordService.RESPONSE_WATCHDOG_MS); }

    /** Never shortens the time already given: "On it, Boss" is spoken while the AI is asked, and cut its 60 s to 30. */
    private void keepOpen(long ms) {
        long now = android.os.SystemClock.elapsedRealtime();
        openUntil = Math.max(openUntil, now + ms);
        s.main.removeCallbacks(s.watchdog);
        s.main.postDelayed(s.watchdog, openUntil - now);
    }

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
            keepOpen(WakeWordService.RESPONSE_WATCHDOG_MS + 30000); // a Gemini step can take up to ~45 s on slow internet
            s.ensureMic(); // "Hey Jarvis" stops the job
        });
    }
}
