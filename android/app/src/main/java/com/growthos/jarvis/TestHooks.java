package com.growthos.jarvis;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Hooks for the phone tests only; all stay null in the app, so nothing changes there. said hears each text
 * {@link WakeWordService#say} is about to speak; answer, when it gives words, is the owner's spoken reply the next
 * time Jarvis listens (instead of the microphone), so a test can answer "yes" to "Send it?".
 */
final class TestHooks {
    static volatile Consumer<String> said;
    /** Hears each short note Jarvis says by itself ({@link WakeNote}: a reminder that goes off), when it is about to be spoken. */
    static volatile Consumer<String> noted;
    static volatile Supplier<List<String>> answer;
    /** How long the owner takes to say it. */
    static volatile long answerMs = 300;
    /**
     * The screen agent's AI, replaced by a scripted one in phone tests (CI has no AI key): given the step's rules and
     * words (the job, the steps so far and the screen), it returns the reply JSON. Null in the app: AgentCall asks the
     * real AI. No app code ever sets it (TestHooksTest checks).
     */
    static volatile AgentAi agentAi;
    /** Phone tests take pictures of the AI key boxes, which screenshots can't show otherwise. No app code ever sets it either. */
    static volatile boolean pictures;

    /** Phone tests of the morning brief say what time it is. No app code ever sets it. */
    static volatile java.time.LocalDateTime morning;
    /** Pretend lights and fans for phone tests (a virtual phone has none around it). No app code ever sets it. */
    static volatile HomeLink homeLink;

    interface AgentAi { String reply(String system, String prompt); }

    private TestHooks() { }

    static void heard(String text) {
        Consumer<String> c = said;
        if (c != null && text != null) c.accept(text);
    }

    static void note(String text) {
        Consumer<String> c = noted;
        if (c != null) c.accept(text);
    }

    /** True when a test answered for the owner: handler then gets the test's words on the main thread. */
    static boolean answered(WakeWordService s, Consumer<List<String>> handler) {
        Supplier<List<String>> a = answer;
        List<String> words = a == null ? null : a.get();
        if (words == null) return false;
        s.main.removeCallbacks(s.watchdog);
        s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
        s.main.postDelayed(() -> handler.accept(words), answerMs);
        return true;
    }
}
