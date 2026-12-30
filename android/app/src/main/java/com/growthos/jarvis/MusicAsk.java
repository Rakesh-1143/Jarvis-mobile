package com.growthos.jarvis;

import android.content.Context;
import android.media.AudioManager;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * "Play a song", "gaana bajao", "oka paata pettu" with nothing paused that could go on: the play key alone did nothing then, and
 * Jarvis said nothing. The key still goes out first, because the player used last may start; when it stays quiet, Jarvis
 * asks what to play. (MusicAskTest)
 */
final class MusicAsk {
    private MusicAsk() { }

    private static final Pattern MUSIC = Pattern.compile("(?i).*\\b(?:songs?|music|gaan[ae]|gana|paa?ta(?:lu)?)\\b.*");
    private static final Pattern ANY = Pattern.compile("(?i)(?:play\\s+)?(?:any(?:thing|\\s+songs?|\\s+music|\\s+one)?|something|whatever|some\\s+(?:songs?|music)|a\\s+song|songs?|music|kuch\\s+bhi|koi\\s+bhi(?:\\s+gaan[ae])?|edaina|edo\\s+okati)(?:\\s+(?:you like|is fine|is ok(?:ay)?))?");
    private static final Pattern REQUEST = Pattern.compile("(?i)(?:play|open|start|put|search|find|stop|cancel|go|call)\\b.*");
    static final int WAIT_MS = 2000;

    /** The words after "play" for what was answered: "believer" is "play believer", "anything" the newest songs. */
    static String request(String answer) {
        String a = answer.trim();
        return ANY.matcher(a).matches() ? "play latest songs" : REQUEST.matcher(a).matches() ? a : "play " + a;
    }

    /** True for music in general with no player that is playing or could go on. */
    static boolean needed(Context c, String heard, String what) {
        return "play".equals(what) && heard != null && MUSIC.matcher(heard).matches() && MediaKeys.sessions(c).isEmpty() && !playing(c);
    }

    private static boolean playing(Context c) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (am != null && am.isMusicActive()) return true;
        for (android.media.session.MediaController m : MediaKeys.sessions(c)) if (MediaKeys.playing(m)) return true;
        return false;
    }

    static void start(WakeWordService s, String heard) {
        final int turn = s.turn;
        MediaKeys.send(s, "play");
        s.main.postDelayed(() -> {
            if (turn != s.turn || s.mode != WakeWordService.Mode.RESPONDING) return; // stopped, or a new request
            if (playing(s)) { s.remember(heard, "media play"); s.endInteraction(); return; }
            s.remember(heard, "nothing to go on with: asked what to play");
            s.say("What should I play, Boss?", () -> s.listen(r -> answered(s, heard, r)));
        }, WAIT_MS);
    }

    private static void answered(WakeWordService s, String heard, List<String> r) {
        String said = r == null || r.isEmpty() || r.get(0) == null ? "" : r.get(0).trim();
        if (said.isEmpty() || VoiceCommand.isNo(said) || VoiceCommand.parse(said).type == VoiceCommand.Type.CANCEL) { s.remember(heard, "no song named"); s.say("Okay Boss.", s::endInteraction); return; }
        s.talk.handleCommand(Collections.singletonList(request(said)));
    }
}
