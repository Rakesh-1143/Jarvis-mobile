package com.growthos.jarvis;

import android.Manifest;
import android.content.pm.PackageManager;

/**
 * When the phone rings: "Boss, Ravi is calling. Answer or reject?", then answers or rejects on the spoken reply.
 * Works for phone calls and for WhatsApp, Telegram and other apps whose call notification has Answer/Decline
 * buttons. Nothing happens on an unclear reply: the phone just keeps ringing.
 */
final class IncomingCalls {
    private IncomingCalls() { }

    /** Say who is calling when the phone rings, then listen for "answer" or "reject". On by default. */
    static final String KEY_ANNOUNCE = "announce_calls";

    /** From the notification listener (any thread): the phone, WhatsApp or Telegram is ringing. who = words to say. */
    static void incoming(String who) {
        WakeWordService w = WakeWordService.running();
        if (w != null) w.main.post(() -> ringing(w, who));
    }

    /** Main thread. */
    static void ringing(WakeWordService s, String who) {
        if (!WakeWordService.prefs(s).getBoolean(KEY_ANNOUNCE, true)) return;
        boolean canAct = JarvisNotifications.ringingCallActions()
                || s.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED;
        boolean canListen = canAct && ListenPolicy.micHears(s.audioMode(), WhatsAppSender.running());
        if (!s.startOwnTurn("Incoming call")) return; // busy with a command: don't talk over it
        final int myTurn = s.turn;
        s.remember("", "incoming call announced");
        String line = ListenPolicy.announcement(who, canListen);
        if (!canListen) { s.say(line, s::endInteraction); return; }
        s.say(line, () -> s.listen(r -> {
            if (myTurn != s.turn || s.mode != WakeWordService.Mode.RESPONDING) return;
            String a = "";
            for (String g : r) { a = ListenPolicy.callReply(g); if (!a.isEmpty()) break; }
            if (a.isEmpty()) { s.remember("", "call: no clear answer, left ringing"); s.endInteraction(); return; }
            String problem = JarvisNotifications.ringingCall(a) ? null : PhoneActions.callControl(s, "answer".equals(a) ? "answer" : "end");
            s.remember("", "call " + a + (problem == null ? "" : ": " + problem));
            if (problem == null) s.endInteraction(); else s.say(problem, s::endInteraction);
        }, 0, true));
    }
}
