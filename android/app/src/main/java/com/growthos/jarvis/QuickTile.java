package com.growthos.jarvis;

/**
 * The decisions behind the KALKI Quick Settings tile ({@link JarvisTile}), in plain Java so they are unit-tested.
 */
final class QuickTile {
    private QuickTile() { }

    static final String LABEL = "KALKI", SUBTITLE = "Tap to talk";

    /** What a tap opens. */
    enum Target { TALK, SETUP }

    /** Without the microphone permission the setup screen asks for it (as {@link TalkActivity} does); otherwise talk. */
    static Target target(boolean micAllowed) { return micAllowed ? Target.TALK : Target.SETUP; }

    /** Lit only while "Hey Jarvis" is switched on and actually running, not while a one-off command runs. */
    static boolean active(boolean serviceRunning, boolean wakeEnabled) { return serviceRunning && wakeEnabled; }

    /** Read out by TalkBack with the tile's state. */
    static String state(boolean active) { return active ? "Hey Jarvis is on" : "Hey Jarvis is off"; }

    /** On the lock screen the phone is unlocked first: Jarvis can read and do private things once it is listening. */
    static boolean unlockFirst(boolean locked) { return locked; }
}
