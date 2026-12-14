package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * When Jarvis may listen, and how. Plain Java (unit-tested); the service passes in what Android reports.
 *
 * Android's microphone sharing rules (developer.android.com/media/platform/sharing-audio-input):
 *  - During a phone or VoIP call (audio mode IN_CALL or IN_COMMUNICATION) the call always gets the mic, and an
 *    ordinary app gets silence. An app with an enabled accessibility service still gets the sound. So with
 *    Jarvis control on, "Hey Jarvis" keeps working in a call; without it the mic is silent and waiting is pointless.
 *  - Google's speech recognizer is another app, so in a call it hears silence too: commands must be heard by
 *    Jarvis's own on-phone engine (fast listening).
 *  - While the phone rings (RINGTONE mode) nothing is blocked, so Jarvis can listen for "answer" or "reject".
 *  - With music or a video playing, the echo canceller removes the phone's own sound from the mic.
 */
final class ListenPolicy {
    private ListenPolicy() { }

    // The same numbers as android.media.AudioManager.MODE_*.
    static final int MODE_NORMAL = 0, MODE_RINGTONE = 1, MODE_IN_CALL = 2, MODE_IN_COMMUNICATION = 3, MODE_CALL_SCREENING = 4;

    /** A phone or internet call is going on (not just ringing). */
    static boolean inCall(int audioMode) {
        return audioMode == MODE_IN_CALL || audioMode == MODE_IN_COMMUNICATION || audioMode == MODE_CALL_SCREENING;
    }

    static boolean ringing(int audioMode) { return audioMode == MODE_RINGTONE; }

    /** Does Jarvis's own microphone get real sound now? controlOn = Jarvis control (accessibility) is running. */
    static boolean micHears(int audioMode, boolean controlOn) { return !inCall(audioMode) || controlOn; }

    /** May "Hey Jarvis" start a command now? */
    static boolean mayWake(int audioMode, boolean controlOn) { return micHears(audioMode, controlOn); }

    /** Does the phone's (Google) recognizer hear anything now? It is an ordinary app: silent during calls. */
    static boolean phoneRecognizerHears(int audioMode) { return !inCall(audioMode); }

    /**
     * Echo canceller and noise filter. Off while quietly waiting (on some phones they bend the sound enough that the
     * wake model stops firing), but on whenever the phone itself makes sound that would drown the voice: Jarvis
     * talking, music or a video playing, a ringtone, or a call. In noisy place mode the owner chose to keep the noise
     * filter on all the time: the room's noise is the bigger problem there.
     */
    static boolean filters(boolean jarvisTalkingOrListening, boolean musicActive, int audioMode, boolean noisyPlace) {
        // Not for music or a video while waiting: the phone's filters can't remove another app's sound from this kind
        // of mic, but they do bend the voice enough that "Hey Jarvis" was missed over a playing video (Moto G31).
        return noisyPlace || jarvisTalkingOrListening || audioMode != MODE_NORMAL;
    }

    /**
     * May conversation mode take commands without "Hey Jarvis"? Not when voice ID is on but fast listening is off: the
     * Google recognizer doesn't give its sound to apps, so the command's voice can't be checked, and anyone talking
     * would be obeyed. Then every command needs its own (checked) "Hey Jarvis".
     */
    static boolean conversationWithoutWake(boolean voiceIdOn, boolean fastListening) { return !voiceIdOn || fastListening; }

    /** What a "Hey Jarvis" does after the voice ID / noisy place check. */
    enum WakeAction { WAKE, HUSH, IGNORE }

    /**
     * passed = the voice ID / noisy place check let it through (or is off). A "Hey Jarvis" that failed while Jarvis was
     * talking can't be judged fairly (Jarvis's own voice is in the clip), so it only stops Jarvis talking (HUSH): the
     * owner can always interrupt, but someone else can never give a command that way. Otherwise a failed check is ignored.
     */
    static WakeAction afterVoiceCheck(boolean passed, boolean jarvisTalking, boolean bargeInOn) {
        if (passed) return WakeAction.WAKE;
        return jarvisTalking && bargeInOn ? WakeAction.HUSH : WakeAction.IGNORE;
    }

    /** Lower music and videos while Jarvis listens or talks, so the command is heard and the reply is clear. */
    static boolean duckMedia(boolean musicActive, int audioMode) { return musicActive && !inCall(audioMode); }

    // ---------- incoming calls ----------

    private static final Pattern NOT_A_NAME = Pattern.compile("(?i)^(?:(?:incoming|ongoing|missed)\\s+)?(?:(?:whatsapp|voice|video|audio|telegram|signal)\\s+)*(?:call|calling|phone call)$|^(?:phone|calling|unknown|private number|no caller id)$");
    private static final Pattern CALL_WORDS = Pattern.compile("(?i)^(?:incoming\\s+(?:voice\\s+|video\\s+|whatsapp\\s+)?call\\s+(?:from\\s+)?|call\\s+from\\s+)|\\s+(?:is\\s+)?calling(?:\\s+you)?\\.*$");
    private static final Pattern DIGITS = Pattern.compile("[+\\d][\\d\\s()-]{5,}");

    /**
     * Who is calling, from the call notification's title and text ("Ravi", "Incoming call" + "Ravi", "+91 98480 12345").
     * Returns words to say: a name, or the number spaced digit by digit; "an unknown number" when there is nothing usable.
     */
    static String caller(String title, String text) {
        String t = clean(title), x = clean(text);
        if (!t.isEmpty() && !NOT_A_NAME.matcher(t).matches()) return speakable(t);
        if (!x.isEmpty() && !NOT_A_NAME.matcher(x).matches()) return speakable(x);
        return "an unknown number";
    }

    private static String clean(String s) {
        if (s == null) return "";
        String c = CALL_WORDS.matcher(s.trim()).replaceAll("").trim();
        return c.replaceAll("\\s+", " ");
    }

    private static String speakable(String who) {
        Matcher m = DIGITS.matcher(who);
        if (m.matches()) {
            String d = who.replaceAll("[^\\d]", "");
            if (d.length() > 10) d = d.substring(d.length() - 10); // drop the country code
            StringBuilder b = new StringBuilder();
            for (char ch : d.toCharArray()) { if (b.length() > 0) b.append(' '); b.append(ch); }
            return "the number " + b;
        }
        return who.length() > 40 ? who.substring(0, 40) : who;
    }

    /** The sentence said when the phone rings. */
    static String announcement(String caller, boolean canListen) {
        return "Boss, " + caller + " is calling." + (canListen ? " Answer or reject?" : "");
    }

    private static final String OK = "(?:(?:yes|yeah|yep|ok|okay|haan|ha|sure)\\s+)?";
    private static final Pattern ANSWER = Pattern.compile("^" + OK + "(?:yes|yeah|yep|ok|okay|haan|ha|sure|answer|answer it|pick up|pick it up|pickup|accept|attend|lift|lift it|receive|take it|take the call|answer the call|connect|uthao|utha lo|utha do|uthalo|call uthao|phone uthao|receive karo|ethu|etthu|lift cheyi|matladu)(?:\\s+(?:it|the call|please|boss))*$");
    private static final Pattern REJECT = Pattern.compile("^(?:(?:no|nope|nah)\\s+)?(?:no|nope|nah|reject|reject it|decline|cut|cut it|cut the call|end|end it|hang up|ignore|ignore it|not now|busy|i am busy|i'm busy|nahi|don't answer|do not answer|later|kaat do|kat do|kaato|cut karo|cut kar do|call kaat do|baad mein|baad me|abhi nahi|mat uthao|vaddu|cut cheyi|tarvata)(?:\\s+(?:it|the call|please|boss))*$");

    /** What the owner said after "Ravi is calling": "answer", "reject", or "" when unclear (then Jarvis does nothing). */
    static String callReply(String said) {
        String s = said == null ? "" : said.toLowerCase(Locale.ROOT).replaceAll("[.!?,]+", " ").replaceAll("\\s+", " ").trim();
        if (ANSWER.matcher(s).matches()) return "answer";
        if (REJECT.matcher(s).matches()) return "reject";
        return "";
    }

    private static final Pattern ANSWER_BUTTON = Pattern.compile("(?i)^\\s*(?:answer|accept|pick up|receive|attend|answer call|accept call|answer as audio|answer video|accept video)\\s*$");
    private static final Pattern REJECT_BUTTON = Pattern.compile("(?i)^\\s*(?:decline|reject|dismiss|hang up|end call|ignore|decline call|reject call)\\s*$");

    /** Is this notification button the one for "answer" (or "reject")? Matches the words call apps put on them. */
    static boolean callButton(String which, String buttonTitle) {
        if (buttonTitle == null) return false;
        return ("answer".equals(which) ? ANSWER_BUTTON : REJECT_BUTTON).matcher(buttonTitle).matches();
    }
}
