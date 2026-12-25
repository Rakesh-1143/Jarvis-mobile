package com.growthos.jarvis;

import java.io.IOException;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Look-ups on the internet that always end in words. Each site's own time limits only cover a silent connection: on
 * very slow internet a page can trickle in for minutes, and Jarvis's 30-second watchdog then ended the turn without a
 * word. Here the owner hears an answer, or why there is none, within a fixed time.
 */
final class NetAnswer {
    private NetAnswer() { }

    /** How long a spoken question may take before Jarvis says the internet is too slow. */
    static final long LIMIT_MS = 20_000;
    /** The same for a question the AI answers: its own retries fit inside, and Jarvis's watchdog (50 s there) comes later. */
    static final long AI_LIMIT_MS = 45_000;
    static final String TOO_SLOW = "Boss, the internet is too slow right now. Please try again in a bit.";
    static final String NO_INTERNET = "Boss, I can't reach the internet right now. Check your Wi-Fi or mobile data.";

    /** The page isn't there (404): the site works, it just doesn't know this word or name. */
    static final class NotThere extends IOException { NotThere() { super("HTTP 404"); } }

    /** Runs work off the main thread, then hands its words to then on the main thread, or null when it failed or took too long. */
    static void ask(WakeWordService s, String thread, Supplier<String> work, Consumer<String> then) { ask(s, thread, LIMIT_MS, work, then); }

    static void ask(WakeWordService s, String thread, long limitMs, Supplier<String> work, Consumer<String> then) {
        s.main.removeCallbacks(s.watchdog);
        s.main.postDelayed(s.watchdog, limitMs + 10_000);
        Consumer<String> once = once(s, then);
        Runnable slow = () -> once.accept(null);
        s.main.postDelayed(slow, limitMs);
        new Thread(() -> {
            String words = null;
            try { words = work.get(); } catch (RuntimeException e) { ErrorLog.ignored("NetAnswer.ask", e); }
            final String said = words;
            s.main.post(() -> { s.main.removeCallbacks(slow); once.accept(said); });
        }, thread).start();
    }

    /** then, for the first words only, and only while the same request is still being answered. Main thread. */
    static Consumer<String> once(WakeWordService s, Consumer<String> then) {
        final int myTurn = s.turn;
        final boolean[] over = {false};
        return words -> {
            if (over[0]) return;
            over[0] = true;
            if (s.mode != WakeWordService.Mode.RESPONDING || myTurn != s.turn) return; // interrupted by a new command
            then.accept(words);
        };
    }

    /** Why a look-up failed, in words. Plain Java (unit-tested). */
    static String why(Exception e) {
        if (Weather.offline(e)) return NO_INTERNET;
        if (e instanceof java.net.SocketTimeoutException) return TOO_SLOW;
        return "Boss, that service isn't answering right now.";
    }

    /** Throws when a page has been arriving for too long (each small piece resets the connection's own time limit). Plain Java. */
    static void checkTime(long startedNanos) throws IOException {
        if (System.nanoTime() - startedNanos > LIMIT_MS * 1_000_000L) throw new java.net.SocketTimeoutException("still arriving");
    }
}
