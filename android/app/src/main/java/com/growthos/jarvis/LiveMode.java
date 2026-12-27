package com.growthos.jarvis;

import android.os.SystemClock;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Live mode, like Skyfall's and DroidDive's live sessions: the owner turns it on ("start live mode"), then talks
 * without the wake word. With a Gemini key that is a real-time conversation ({@link LiveTalk}); without one, questions
 * that aren't commands are answered one by one with the screen in view (its text, and a screenshot when "Jarvis sees the
 * screen" is on; never in money or password apps). A LIVE pill shows while it is on; tap it, say "stop live mode", or
 * stay quiet for IDLE_MS and it ends.
 */
final class LiveMode {
    static final long IDLE_MS = 90_000;
    private static final Pattern ON = Pattern.compile("^(?:start|turn on|switch on|begin|open)\\s+(?:the\\s+)?live(?: mode)?|live mode(?: on| start| chalu karo| shuru karo)?$");
    private static final Pattern OFF = Pattern.compile("^(?:stop|end|turn off|switch off|close|exit)\\s+(?:the\\s+)?live(?: mode)?|live mode(?: off| band karo| stop| band)$");
    private static volatile boolean on;
    private static volatile long lastAt;

    private LiveMode() { }

    /** TRUE to start, FALSE to stop, null for other words. */
    static Boolean command(String heard) {
        String t = heard == null ? "" : heard.toLowerCase(Locale.ROOT).replaceAll("[.!?,]", "").trim();
        if (OFF.matcher(t).matches()) return Boolean.FALSE;
        if (ON.matcher(t).matches()) return Boolean.TRUE;
        return null;
    }

    static boolean active(long now, boolean on, long lastAt) { return on && now - lastAt < IDLE_MS; }

    static boolean isOn() {
        if (on && !active(SystemClock.elapsedRealtime(), true, lastAt)) set(false);
        return on;
    }

    /** Something was said or answered in live mode: the idle time starts again. */
    static void touch() {
        lastAt = SystemClock.elapsedRealtime();
        WakeWordService w = WakeWordService.running();
        if (w != null) w.session.touch(lastAt); // conversation listening lasts as long as live mode
    }

    private static android.os.Handler main; // made on first use (unit tests have no main looper)
    private static final Runnable idleCheck = new Runnable() {
        @Override public void run() { if (isOn()) handler().postDelayed(this, 15_000); }
    };

    private static synchronized android.os.Handler handler() {
        if (main == null) main = new android.os.Handler(android.os.Looper.getMainLooper());
        return main;
    }

    static void set(boolean want) {
        boolean was = on;
        on = want;
        lastAt = SystemClock.elapsedRealtime();
        if (was != want) { ScreenInk.live(want); handler().post(() -> VoiceBus.live(want)); }
        if (!want) LiveTalk.stop();
        if (was && !want) handler().post(() -> { // stopping live mode also stops listening without the wake word
            WakeWordService w = WakeWordService.running();
            if (w != null) w.session.end();
        });
        handler().removeCallbacks(idleCheck);
        if (want) handler().postDelayed(idleCheck, 15_000); // ends live mode (and its pill) after IDLE_MS of quiet
    }

    /** Live mode answers a question about the screen when the words are no command and worth answering. */
    static boolean asksScreen(boolean liveOn, boolean unknownCommand, String text) {
        // Same bar as conversation mode, so the TV or a short "okay" isn't answered.
        return liveOn && unknownCommand && ActiveSession.worthAnswering(text, false);
    }
}
