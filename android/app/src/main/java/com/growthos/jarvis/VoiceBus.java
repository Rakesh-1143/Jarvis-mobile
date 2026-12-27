package com.growthos.jarvis;

import android.content.Context;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * The voice pipeline's public plug: other parts of the app (for example the screen agent that reads
 * and taps the screen) use this instead of touching {@link WakeWordService}.
 *
 * <pre>
 * // In an accessibility service's onServiceConnected():
 * VoiceBus.addHandler(handler);   // gets every spoken command first
 * VoiceBus.addListener(listener); // live words, final words and state, for a UI
 * // In onUnbind()/onDestroy():
 * VoiceBus.removeHandler(handler); VoiceBus.removeListener(listener);
 * </pre>
 *
 * Handlers are called on the main thread. Safety: handlers are never asked while a payment, UPI or
 * bank app is on screen (the same list Jarvis control uses), so they can't act inside money apps.
 */
public final class VoiceBus {
    private VoiceBus() { }

    /** Gets a spoken command before Jarvis's built-in commands. */
    public interface Handler {
        /**
         * @param heard   best guess of what was said (lower case)
         * @param guesses all guesses, best first
         * @param turn    use it to answer; call exactly one of say / ask / done when finished
         * @return true if this handler takes the command (it then must finish the turn), false to pass
         */
        boolean onCommand(String heard, List<String> guesses, Turn turn);
    }

    /**
     * One back-and-forth with the user. Calls after the user started a new command are ignored.
     * Finish within 30 seconds (each say/ask call restarts that timer), or Jarvis ends the turn itself.
     */
    public interface Turn {
        /** Speaks and ends the turn. */
        void say(String text);
        /**
         * Speaks, then listens for one answer (lower case). The turn stays open. If nothing is heard,
         * Jarvis says so and ends the turn, and answer is not called.
         */
        void ask(String text, Consumer<String> answer);
        /** Ends the turn without speaking. */
        void done();
        /** False once the turn is over or the user interrupted it. */
        boolean active();
        /** Speaks and keeps the turn open; then runs next (only if the turn is still active). */
        default void sayThen(String text, Runnable next) { say(text); }
        /** "Still working": gives a long job (like the screen agent waiting for Gemini) more time before Jarvis ends the turn. */
        default void working() { }
    }

    /** Live updates, for a screen that shows what Jarvis hears. All methods are optional. */
    public interface Listener {
        /** Words so far, while the user is still speaking. */
        default void onPartial(String text) { }
        /** Final words of one command. */
        default void onHeard(String text) { }
        /** In real-time talk: all the words of the question that Jarvis is already answering, when some of them came late. */
        default void onLate(String text) { }
        /**
         * "Listening" (for one command now), "Ready" (in a conversation: the next command needs no "Hey Jarvis"),
         * "Thinking", "Speaking", "Waiting" (for "Hey Jarvis").
         */
        default void onState(String state) { }
        /** Jarvis is saying this sentence; its voice has got to saidTo in it (-1 when the voice doesn't tell). */
        default void onSaying(String sentence, int saidTo) { }
        /** Live mode began or ended (main thread). */
        default void onLive(boolean on) { }
    }

    private static final CopyOnWriteArrayList<Handler> handlers = new CopyOnWriteArrayList<>();
    private static final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();

    public static void addHandler(Handler h) { if (h != null) handlers.addIfAbsent(h); }
    public static void removeHandler(Handler h) { handlers.remove(h); }
    public static void addListener(Listener l) { if (l != null) listeners.addIfAbsent(l); }
    public static void removeListener(Listener l) { listeners.remove(l); }

    /** Speaks a short note if Jarvis is running (does not interrupt a conversation). */
    public static void speak(String text) { WakeWordService.announce(text); }

    /** Starts listening for one command now, like saying "Hey Jarvis". Returns false if Android refused. */
    public static boolean listenNow(Context c) { return WakeWordService.start(c, WakeWordService.ACTION_LISTEN_NOW); }

    /** Stops what Jarvis is saying or doing now (same as interrupting with "Hey Jarvis", but without listening). */
    public static void interrupt() { WakeWordService.interruptNow(); }

    // ---------- used by WakeWordService ----------

    /** Offers the command to handlers. True if one took it. Never while a money app is on screen. */
    static boolean dispatch(String heard, List<String> guesses, Turn turn) {
        if (handlers.isEmpty()) return false;
        String fg = WhatsAppSender.foregroundApp();
        if (fg != null && WhatsAppSender.blocked(fg)) return false;
        for (Handler h : handlers) {
            try { if (h.onCommand(heard, guesses, turn)) return true; }
            catch (Throwable t) { android.util.Log.w("JarvisVoiceBus", "handler failed", t); }
        }
        return false;
    }

    static void partial(String text) {
        if (!LiveTyping.on()) try { EarlyOpen.heard(text); } catch (Throwable ex) { ErrorLog.ignored("VoiceBus.earlyOpen", ex); }
        for (Listener l : listeners) try { l.onPartial(text); } catch (Throwable ex) { ErrorLog.ignored("VoiceBus.dispatch", ex); } }
    static void heard(String text) { for (Listener l : listeners) try { l.onHeard(text); } catch (Throwable ex) { ErrorLog.ignored("VoiceBus.dispatch", ex); } }
    static void saying(String sentence, int saidTo) { for (Listener l : listeners) try { l.onSaying(sentence, saidTo); } catch (Throwable ex) { ErrorLog.ignored("VoiceBus.dispatch", ex); } }
    static void late(String text) { for (Listener l : listeners) try { l.onLate(text); } catch (Throwable ex) { ErrorLog.ignored("VoiceBus.dispatch", ex); } }
    static void live(boolean on) { for (Listener l : listeners) try { l.onLive(on); } catch (Throwable ex) { ErrorLog.ignored("VoiceBus.dispatch", ex); } }
    static void state(String s) { for (Listener l : listeners) try { l.onState(s); } catch (Throwable ex) { ErrorLog.ignored("VoiceBus.dispatch", ex); } }
}
