package com.growthos.jarvis;

import android.content.Context;
import android.media.AudioManager;
import android.os.Handler;
import java.util.regex.Pattern;

/**
 * "call amma on speaker", "amma ko speaker pe call karo", "call ravi and put it on speaker": the call screen's own
 * Speaker button only works once the call has started, so after placing the call Jarvis looks once a second (for at
 * most {@link #LOOKS} seconds, then stops) and presses Speaker as soon as the call is going. Nothing runs unless the
 * command asked for the speaker, and it needs Jarvis control (the button is pressed like a finger would).
 */
final class SpeakerAfterCall {
    private SpeakerAfterCall() { }

    /** How many one-second looks: long enough to confirm the call and for it to start, then it gives up. */
    static final int LOOKS = 30;

    private static final Pattern ASKED = Pattern.compile("\\b(?:on|pe|par|lo|mein|me)\\s+(?:the\\s+)?(?:speaker|speakerphone|speaker phone|loudspeaker|loud speaker)\\b"
            + "|\\b(?:speaker|speakerphone|loudspeaker)\\s+(?:pe|par|lo|mein|me|on)\\b|\\bput\\s+it\\s+on\\s+(?:the\\s+)?speaker\\b");

    /** Whether what was heard asked for the call to be on speaker. */
    static boolean asked(String heard) { return heard != null && ASKED.matcher(heard.toLowerCase(java.util.Locale.ROOT)).find(); }

    /** The handler that is looking now, so a second call asked for replaces the first watch rather than adding one. */
    private static Runnable looking;

    /** Starts looking for the call to begin when the heard command asked for the speaker; otherwise does nothing. */
    static void armIf(Context c, Handler main, String heard) {
        if (!asked(heard) || main == null) return;
        if (looking != null) main.removeCallbacks(looking);
        final AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        final int[] left = {LOOKS};
        looking = new Runnable() {
            @Override public void run() {
                if (--left[0] < 0 || !WhatsAppSender.running()) { looking = null; return; }
                if (ListenPolicy.inCall(am.getMode())) {
                    looking = null;
                    @SuppressWarnings("deprecation") boolean on = am.isSpeakerphoneOn();
                    if (!on) WhatsAppSender.tap("speaker");
                    return;
                }
                main.postDelayed(this, 1000);
            }
        };
        main.postDelayed(looking, 1000);
    }
}
