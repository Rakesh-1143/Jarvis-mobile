package com.growthos.jarvis;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Hooks for the phone tests only; both stay null in the app, so nothing changes there. said hears each text
 * {@link WakeWordService#say} is about to speak; answer, when it gives words, is the owner's spoken reply the next
 * time Jarvis listens (instead of the microphone), so a test can answer "yes" to "Send it?".
 */
final class TestHooks {
    static volatile Consumer<String> said;
    static volatile Supplier<List<String>> answer;

    private TestHooks() { }

    static void heard(String text) {
        Consumer<String> c = said;
        if (c != null && text != null) c.accept(text);
    }

    /** True when a test answered for the owner: handler then gets the test's words on the main thread. */
    static boolean answered(WakeWordService s, Consumer<List<String>> handler) {
        Supplier<List<String>> a = answer;
        List<String> words = a == null ? null : a.get();
        if (words == null) return false;
        s.main.removeCallbacks(s.watchdog);
        s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
        s.main.postDelayed(() -> handler.accept(words), 300);
        return true;
    }
}
