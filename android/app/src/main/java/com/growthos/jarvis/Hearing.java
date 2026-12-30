package com.growthos.jarvis;

/**
 * One spoken command while it is being heard. The audio thread feeds it 80 ms of sound at a time: on the phone
 * ({@link FastEars.Session}), live online ({@link LiveHearing}), or in the real-time talk of live mode ({@link Talk}).
 * Used only by the audio thread.
 */
interface Hearing {
    /** 80 ms of sound from before this listen began, oldest first ("Hey Jarvis" itself and the words said with it). */
    void prime(short[] pcm);

    /**
     * 80 ms of sound. shortAnswer = Jarvis just asked a yes/no question, so a clear "yes" or "haan" ends sooner.
     * Returns true when the command has ended: a pause after words, nothing said, or these ears gave up.
     */
    boolean feed(short[] pcm, boolean shortAnswer);

    /** The words heard so far; they still change while the owner speaks. */
    String text();

    void close();

    /** True when these ears could not hear the command at all, so others should (never just "nothing was said"). */
    default boolean gaveUp() { return false; }

    /** Why, or null. */
    default LiveHearing.Why why() { return null; }

    /** True when someone spoke that these ears lost: the owner has to say it again. */
    default boolean heardVoice() { return false; }

    /** Jarvis speaks while it listens ({@link Talk}), so "Hey Jarvis" can cut it short ({@link #interrupt}). */
    default boolean speaking() { return false; }

    default void interrupt() { }

    /** A line for the activity log about how this command was heard, or null. */
    default String note() { return null; }
}
