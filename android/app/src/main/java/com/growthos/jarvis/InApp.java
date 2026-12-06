package com.growthos.jarvis;

import java.util.List;

/**
 * Finishing a job inside another app (Messages, Gmail, Calendar, Contacts, Camera) by pressing its button with
 * Jarvis control, so the owner never has to touch the screen. Without Jarvis control the app is left open with
 * everything filled in and Jarvis says what to tap.
 *
 * Sending always needs a spoken "yes" first. Saving a contact or a calendar event is done straight away (easy to
 * undo, nothing leaves the phone).
 */
final class InApp {
    private InApp() { }

    /** How long a just-opened app needs before its buttons can be found. */
    static final long OPEN_DELAY_MS = 2500;

    /**
     * The app is open with the message filled in. Asks question; on "yes" presses the first of labels found.
     * sent = what to say after; manual = what to say when Jarvis control is off.
     */
    static void confirmSend(WakeWordService s, String heard, String question, String sent, String manual, String... labels) {
        if (!WhatsAppSender.running()) { s.remember(heard, "opened; Jarvis control off"); s.say(manual, s::endInteraction); return; }
        s.say(question, () -> s.listen(r -> {
            if (!anyYes(r)) { s.remember(heard, "not sent (no yes)"); s.say("Okay Boss, not sent. It's still open if you want to change it.", s::endInteraction); return; }
            String hit = tapFirst(labels);
            s.remember(heard, hit == null ? "send button not found: " + WhatsAppSender.describeScreen() : "sent (" + hit + ")");
            s.say(hit == null ? "Boss, I can't find the send button. Please tap it." : sent, s::endInteraction);
        }));
    }

    /** Presses save (or record) once the app has opened. done / manual = what to say. */
    static void tapSoon(WakeWordService s, String heard, long delay, String done, String manual, String... labels) {
        if (!WhatsAppSender.running()) { s.remember(heard, "opened; Jarvis control off"); s.say(manual, s::endInteraction); return; }
        final int myTurn = s.turn;
        s.updateNotification("Working…", false);
        s.main.postDelayed(() -> {
            if (myTurn != s.turn || s.mode != WakeWordService.Mode.RESPONDING) return;
            String hit = tapFirst(labels);
            s.remember(heard, hit == null ? "button not found: " + WhatsAppSender.describeScreen() : "pressed " + hit);
            s.say(hit == null ? manual : done, s::endInteraction);
        }, delay);
    }

    static String tapFirst(String... labels) {
        for (String l : labels) { String hit = WhatsAppSender.tap(l); if (hit != null) return hit; }
        return null;
    }

    static boolean anyYes(List<String> r) {
        for (String g : r) if (g != null && VoiceCommand.isYes(g)) return true;
        return false;
    }
}
