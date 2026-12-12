package com.growthos.jarvis;

import java.util.regex.Pattern;

/**
 * Whole-command wordings that used to be "not understood", put into words {@link VoiceCommand} knows. Pure Java,
 * unit-tested. Each rule matches the whole command, so a message's own words are never changed.
 * - "set a timer for half a minute" is a 30 second timer.
 * - "half past six alarm" / "6:30 alarm" is an alarm for that time.
 * - "buzz me in 10 minutes" is a 10 minute timer.
 * - "call priya too" / "call priya also" calls Priya.
 * - "play that again" / "play it once more" / "repeat one" / "gaana phir se chalao" / "malli play cheyyi" repeat the
 *   song that is playing. A bare "play it again" is left as heard here; {@link Everyday} reads it as repeat this song,
 *   so it is never searched as a song called "it again".
 */
final class HeardGaps {
    private HeardGaps() { }

    private static final String P = "^((?:(?:hey|ok|okay|please|jarvis|kalki)\\s+)*)";
    private static final Pattern HALF_MINUTE = Pattern.compile(P + "((?:(?:set|start)\\s+)?(?:a\\s+|the\\s+)?timer\\s+(?:for\\s+)?)half (?:a )?minute$");
    private static final Pattern TIME_ALARM = Pattern.compile(P + "((?:half past|quarter past|quarter to)\\s+[a-z0-9]+|\\d{1,2}(?::\\d{2})?(?:\\s*(?:am|pm))?)\\s+alarm$");
    private static final Pattern BUZZ = Pattern.compile(P + "buzz me\\s+(?:in|after)\\s+(\\S.*\\b(?:seconds?|secs?|minutes?|mins?|hours?|hrs?))$");
    private static final Pattern CALL_TOO = Pattern.compile(P + "(call\\s+(?!(?:me|him|her|them)\\b)\\S.*?)\\s+(?:too|also)$");
    private static final Pattern AGAIN = Pattern.compile(P + "(?:play\\s+(?:this|that)(?:\\s+song)?\\s+again|play\\s+it(?:\\s+song)?\\s+(?:again\\s+please|once\\s+more(?:\\s+please)?)|repeat\\s+one|(?:gaana|song|gana)\\s+(?:phir|fir)\\s+se\\s+(?:chalao|bajao|lagao)|malli\\s+play\\s+cheyyi)$");

    /** The rewritten command, or the same words when no rule fits. Expects lowercase, tidied words. */
    static String fix(String t) {
        if (t == null) return "";
        t = HALF_MINUTE.matcher(t).replaceFirst("$1$2 30 seconds").replace("for  30", "for 30");
        t = TIME_ALARM.matcher(t).replaceFirst("$1set an alarm for $2");
        t = BUZZ.matcher(t).replaceFirst("$1set a timer for $2");
        t = CALL_TOO.matcher(t).replaceFirst("$1$2");
        t = AGAIN.matcher(t).replaceFirst("$1repeat this song");
        return t;
    }
}
