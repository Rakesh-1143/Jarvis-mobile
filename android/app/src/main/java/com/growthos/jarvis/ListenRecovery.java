package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Small listening decisions for {@link PhoneRecognizer} and {@link WakeWordService}, in plain Java so they are
 * unit-tested: which recognizer errors are worth a quiet retry (and how long to wait, so a broken recognizer can't
 * spin in a tight loop), how to tidy the recognizer's alternatives, and which words end a follow-up.
 */
final class ListenRecovery {
    private ListenRecovery() { }

    // The same numbers as android.speech.SpeechRecognizer.ERROR_*.
    static final int ERROR_NETWORK_TIMEOUT = 1, ERROR_NETWORK = 2, ERROR_AUDIO = 3, ERROR_SERVER = 4, ERROR_CLIENT = 5,
            ERROR_SPEECH_TIMEOUT = 6, ERROR_NO_MATCH = 7, ERROR_RECOGNIZER_BUSY = 8, ERROR_INSUFFICIENT_PERMISSIONS = 9,
            ERROR_TOO_MANY_REQUESTS = 10, ERROR_SERVER_DISCONNECTED = 11, ERROR_LANGUAGE_NOT_SUPPORTED = 12,
            ERROR_LANGUAGE_UNAVAILABLE = 13;

    /** Retries of a passing recognizer problem (busy, client, audio glitch) before Jarvis gives up and says so. */
    static final int MAX_GLITCH_RETRIES = 2;

    /** No internet or the recognizer's server dropped. */
    static boolean offline(int e) {
        return e == ERROR_NETWORK || e == ERROR_NETWORK_TIMEOUT || e == ERROR_SERVER || e == ERROR_SERVER_DISCONNECTED
                || e == ERROR_TOO_MANY_REQUESTS;
    }

    /**
     * After the recognizer was already listening: a passing problem (still busy from the last session, a client error
     * that some phones send right after "no match", a short audio glitch) is retried quietly. Returns the wait in ms
     * before the retry, growing with each try so it never loops tightly, or -1 when Jarvis should give up.
     */
    static long glitchRetryDelay(int e, int attempt) {
        boolean passing = e == ERROR_RECOGNIZER_BUSY || e == ERROR_CLIENT || e == ERROR_AUDIO;
        if (!passing || attempt >= MAX_GLITCH_RETRIES) return -1;
        return 500L * (attempt + 1);
    }

    /**
     * The recognizer's alternatives, tidied: blank ones dropped, repeats (ignoring case) removed, order kept. When the
     * top guess is only "Hey Jarvis" but another guess also heard the command said in the same breath ("hey jarvis call
     * amma"), that guess goes first, so the command runs without asking again.
     */
    static ArrayList<String> tidyGuesses(List<String> heard) {
        ArrayList<String> out = new ArrayList<>();
        if (heard == null) return out;
        List<String> seen = new ArrayList<>();
        for (String g : heard) {
            if (g == null) continue;
            String t = g.trim();
            String key = t.toLowerCase(Locale.ROOT);
            if (t.isEmpty() || seen.contains(key)) continue;
            seen.add(key);
            out.add(t);
        }
        if (out.size() > 1 && "".equals(WakePhrase.command(out.get(0)))) {
            for (int k = 1; k < out.size(); k++) {
                String cmd = WakePhrase.command(out.get(k));
                if (cmd != null && !cmd.isEmpty()) { out.add(0, out.remove(k)); break; }
            }
        }
        return out;
    }

    /** Extra 80 ms chunks of pause allowed after a sentence that stops mid-way (about 1.2 s). */
    static final int DANGLING_EXTRA_CHUNKS = 15;

    private static final Pattern DANGLING = Pattern.compile("(?:^|\\s)(?:call|dial|ring|phone|message|text|send|whatsapp|email|mail|tell|ask|remind me"
            + "|open|launch|start|play|search|search for|look up|find|set|turn|switch|navigate|directions|to|for|at|about|with|saying|say|that says"
            + "|the|a|an|my|and|of|in|on)$");

    /**
     * The sentence so far stops on a word that needs more after it ("call", "send a message to", "set an alarm for"):
     * the speaker is probably pausing before a name, number or time, not finished.
     */
    static boolean dangling(String heard) {
        if (heard == null) return false;
        String t = heard.toLowerCase(Locale.ROOT).replaceAll("[.!?,]+", " ").replaceAll("\\s+", " ").trim();
        if (t.isEmpty()) return false;
        String cmd = WakePhrase.command(t);
        if (cmd != null) t = cmd.toLowerCase(Locale.ROOT);
        // "turn the torch on", "wifi on": a switch flipped is a whole command, not a pause before more words.
        if (SWITCHED_ON.matcher(t).find()) return false;
        return !t.isEmpty() && DANGLING.matcher(t).find();
    }

    private static final Pattern SWITCHED_ON = Pattern.compile("(?:^|\\s)(?:torch|flashlight|flash|light|lights|wifi|wi-fi|bluetooth|hotspot|data|location|gps|dnd|mode"
            + "|saver|nfc|it|this|that|tv|fan|ac|subtitles|captions|volume|sound)\\s+on$");

    private static final Pattern END_FOLLOW_UP = Pattern.compile("(?:no|nope|nothing|no thanks|no thank you|thanks|thank you|thank you so much|thanks a lot"
            + "|ok|okay|ok thanks|okay thanks|that's all|thats all|that's it|thats it|done|bye|goodbye|stop|cancel|cancel that|never mind|nevermind"
            + "|forget it|leave it|no need|not now|nothing else)(?: thanks| thank you)?(?: jarvis| boss)?");

    /**
     * Jarvis's own reply heard back through the mic (the speaker's tail reaching the next listen), not the owner: three
     * or more words that all appear, in order, inside the last thing Jarvis said. Only for replies that are statements:
     * after a question ("Shall I set an alarm for 6?") the owner may well repeat its words as the answer.
     */
    static boolean echoOfReply(String heard, String lastSpoken) {
        if (heard == null || lastSpoken == null) return false;
        String reply = lastSpoken.trim();
        if (reply.isEmpty() || reply.endsWith("?")) return false;
        String h = words(heard), r = words(reply);
        if (h.split(" ").length < 3) return false;
        return (" " + r + " ").contains(" " + h + " ");
    }

    private static String words(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}' ]+", " ").replaceAll("\\s+", " ").trim();
    }

    /** Words that end a follow-up instead of being a new question ("never mind", "that's all, thanks"). */
    static boolean endsFollowUp(String heard) {
        if (heard == null) return true;
        String t = heard.toLowerCase(Locale.ROOT).replaceAll("[.!?,]+", " ").replaceAll("\\s+", " ").trim();
        return t.isEmpty() || END_FOLLOW_UP.matcher(t).matches();
    }
}
