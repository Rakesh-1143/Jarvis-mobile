package com.growthos.jarvis;

/**
 * The pause between two jobs of one sentence ("turn off the torch and set the volume to 50"). It was always 1.2 s (3 s
 * before using an app just opened). A job that is over the moment it is done needs no such pause.
 */
final class StepWait {
    private StepWait() { }

    /** After a job that opens or changes a screen, or before one that uses the screen. */
    static final long USUAL_MS = 1200;
    /** After a job that is already over: only so that two answers don't run into each other. */
    static final long SHORT_MS = 150;
    /** Before using an app (or search results) just opened. */
    static final long APP_MS = 3000;
    /** After "take a photo" with Jarvis control on: the shutter is pressed once the camera is ready, and the picture has to be saved ("... and send it to Ravi" opened the chat over the camera). */
    static final long PHOTO_MS = 6500;

    /** Jobs that are over once Jarvis has answered: they open no app, page or panel. */
    static boolean overAtOnce(VoiceCommand.Type t) {
        if (t == null) return false;
        switch (t) {
            case TORCH: case VOLUME: case VOLUME_SET: case STREAM_VOLUME: case TIME: case DATE: case WORLD_TIME: case BATTERY:
            case CALCULATE: case CONVERT: case DAYS_UNTIL: case DAY_OF: case CHANCE: case SPELL: case NOTE: case REMEMBER:
            case LIST_ADD: case LIST_READ: case EXPENSE_ADD: case WEATHER: case NEXT_ALARM: return true;
            default: return false;
        }
    }

    /** Pause before the next job, given the one just done. An app opened earlier in the sentence may still be loading, so a job on the screen never gets the short pause. */
    static long before(VoiceCommand.Type last, VoiceCommand.Type next) {
        boolean screen = Conversation.needsScreen(next);
        if (screen && (last == VoiceCommand.Type.OPEN_APP || last == VoiceCommand.Type.SEARCH)) return APP_MS;
        return overAtOnce(last) && !screen ? SHORT_MS : USUAL_MS;
    }
}
