package com.growthos.jarvis;

import java.util.List;

/**
 * "Unlock my phone" for {@link WakeWordService}: asks for the secret password, checks it (see {@link VoiceUnlock}),
 * then types the saved PIN on the lock screen. Stops after too many wrong tries. Runs on the service's main thread only.
 */
final class VoiceUnlockFlow {
    private final WakeWordService s;

    VoiceUnlockFlow(WakeWordService s) { this.s = s; }

    /** Heard words as the notification and the log may have them: never the spoken unlock password. */
    static String shown(WakeWordService s, String words) { return s.secretListen && !words.isEmpty() ? "(password, hidden)" : words; }

    /** "Unlock my phone": asks for the password, then types the PIN on the lock screen. See VoiceUnlock. */
    void unlockByVoice() {
        String m = VoiceUnlock.mode(s);
        if (!PinTyper.locked(s)) { s.say("Boss, your phone is already unlocked.", s::endInteraction); return; }
        if (VoiceUnlock.MODE_OFF.equals(m)) { s.say("Boss, voice unlock is off. You can turn it on in Jarvis setup under Advanced.", s::endInteraction); return; }
        if (!WhatsAppSender.running()) { s.remember("", "voice unlock: Jarvis control is off"); s.say(WakeWordService.CONTROL_OFF, s::endInteraction); return; }
        if (VoiceUnlock.lockedOut(s)) {
            s.remember("", "voice unlock: stopped after " + VoiceUnlock.MAX_WRONG + " wrong tries");
            s.say("Boss, there were too many wrong passwords. Please unlock with your fingerprint or PIN.", s::endInteraction);
            return;
        }
        s.say("What's the password, Boss?", () -> { s.secretListen = true; s.listen(this::onUnlockAnswer); });
    }

    void onUnlockAnswer(List<String> guesses) {
        s.secretListen = false;
        String pin = null;
        if (VoiceUnlock.checkSecret(s, guesses)) {
            pin = VoiceUnlock.storedPin(s);
            if (pin == null) { s.remember("", "voice unlock: saved PIN could not be read"); s.say("Boss, I couldn't read the saved PIN. Please set voice unlock again in Jarvis setup.", s::endInteraction); return; }
        }
        if (pin == null) { wrongUnlock("Sorry Boss, that's not the password."); return; }
        s.remember("", "voice unlock: typing PIN (hidden)");
        s.main.removeCallbacks(s.watchdog);
        s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
        WhatsAppSender.typeLockScreenPin(pin, r -> s.main.post(() -> {
            s.remember("", "voice unlock: " + r);
            switch (r) {
                case PinTyper.OK: s.say("Unlocked, Boss.", s::endInteraction); break;
                case PinTyper.WRONG: wrongUnlock("Boss, the saved PIN didn't work. Please set it again in Jarvis setup."); break;
                case PinTyper.NO_PAD: s.say("Boss, I couldn't find the PIN pad. Voice unlock works only with a number PIN lock.", s::endInteraction); break;
                default: s.say("Boss, I couldn't type the PIN.", s::endInteraction);
            }
        }));
    }

    void wrongUnlock(String msg) {
        int left = VoiceUnlock.wrong(s);
        s.remember("", "voice unlock: wrong (" + left + " tries left)");
        s.say(left > 0 ? msg : msg + " Voice unlock is paused until you unlock the phone yourself.", s::endInteraction);
    }
}
