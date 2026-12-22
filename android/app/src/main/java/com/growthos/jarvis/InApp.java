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
        tapSoon(s, heard, delay, null, done, manual, labels);
    }

    /**
     * The same, but presses as soon as one of the labels is on screen (at most delay later) instead of always waiting
     * the whole delay (WaitUntil), and only once pkg is the app in front (never a same-named button on the screen
     * before it). Only for harmless presses, like a tab inside an app ("open youtube shorts").
     */
    static void tapWhenShown(WakeWordService s, String heard, long delay, String pkg, String done, String manual, String... labels) {
        tapSoon(s, heard, delay, pkg, done, manual, labels);
    }

    private static void tapSoon(WakeWordService s, String heard, long delay, String frontPkg, String done, String manual, String... labels) {
        if (!WhatsAppSender.running()) { s.remember(heard, "opened; Jarvis control off"); s.say(manual, s::endInteraction); return; }
        final int myTurn = s.turn;
        s.updateNotification("Working…", false);
        Runnable press = () -> {
            if (myTurn != s.turn || s.mode != WakeWordService.Mode.RESPONDING) return;
            String hit = tapFirst(labels);
            s.remember(heard, hit == null ? "button not found: " + WhatsAppSender.describeScreen() : "pressed " + hit);
            s.say(hit == null ? manual : done, s::endInteraction);
        };
        if (frontPkg != null) WaitUntil.then(s.main, delay, () -> frontPkg.equals(WhatsAppSender.foregroundApp()) && shown(labels), press);
        else s.main.postDelayed(press, delay);
    }

    /** True when one of the labels is on screen now. */
    static boolean shown(String... labels) {
        for (String l : labels) if (WhatsAppSender.peek(l) != null) return true;
        return false;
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
