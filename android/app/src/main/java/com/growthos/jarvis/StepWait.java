package com.growthos.jarvis;

/**
 * The pause between two jobs of one sentence ("turn off the torch and set the volume to 50"). It was always 1.2 s, and
 * 3 s before using an app just opened. Now a job that is over the moment it is done needs no pause, and an app just
 * opened is used as soon as its screen is ready.
 */
final class StepWait {
    private StepWait() { }

    /** After a job that opens or changes a screen. */
    static final long USUAL_MS = 1200;
    /** After a job that is already over: only so that two answers don't run into each other. */
    static final long SHORT_MS = 150;
    /** The longest wait for the app that was just opened to show itself; then its screen may settle for up to SETTLE_MS. */
    static final long APP_MS = 3000, SETTLE_MS = 1000;

    /** Jobs that are over once Jarvis has answered: they open no app, page or panel, and leave the sound and screen alone. */
    static boolean overAtOnce(VoiceCommand.Type t) {
        if (t == null) return false;
        switch (t) {
            case TORCH: case VOLUME: case VOLUME_SET: case STREAM_VOLUME: case TIME: case DATE: case WORLD_TIME: case BATTERY:
            case CALCULATE: case CONVERT: case DAYS_UNTIL: case DAY_OF: case CHANCE: case SPELL: case NOTE: case REMEMBER:
            case LIST_ADD: case LIST_READ: case EXPENSE_ADD: case WEATHER: case NEXT_ALARM: return true;
            default: return false;
        }
    }

    /** Pause before the next job, given the one just done. */
    static long before(VoiceCommand.Type last, VoiceCommand.Type next) {
        if (Conversation.needsScreen(next) && (last == VoiceCommand.Type.OPEN_APP || last == VoiceCommand.Type.SEARCH)) return APP_MS;
        return overAtOnce(last) ? SHORT_MS : USUAL_MS;
    }

    /** True when the next job works inside the app just opened, so the wait can end when that app is ready. A search's results load from the internet: those keep the full wait. */
    static boolean forApp(VoiceCommand.Type last, VoiceCommand.Type next) { return last == VoiceCommand.Type.OPEN_APP && Conversation.needsScreen(next); }

    /** Runs go after the right pause for these two jobs. Main thread. */
    static void then(WakeWordService s, VoiceCommand.Type last, VoiceCommand.Type next, Runnable go) {
        String pkg = AppOpener.lastPackage;
        if (forApp(last, next) && pkg != null && WhatsAppSender.running()) {
            // The first 1.2 s stay: an app fills its first screen just after it shows.
            s.main.postDelayed(() -> ScreenSettle.afterLaunch(s.main, pkg, APP_MS - USUAL_MS, SETTLE_MS, go), USUAL_MS);
        } else s.main.postDelayed(go, before(last, next));
    }
}
