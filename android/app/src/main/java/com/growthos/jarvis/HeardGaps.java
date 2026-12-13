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
 * - "ravi ki whatsapp lo hi ani pampu" / "ravi ki hi ani pampu" (Telugu: send Ravi "hi") is a message saying "hi", not
 *   one saying "whatsapp lo hi ani"; "whatsapp lo" (on WhatsApp) is never part of the message,
 *   and "whatsapp pe ravi ko message bhejo ki …" goes to Ravi, not to a contact called "whatsapp pe ravi".
 * - "ravi ko 5 baje call karna hai" is a reminder to call Ravi at 5; "sms me" is not a text to a contact called "me".
 */
final class HeardGaps {
    private HeardGaps() { }

    private static final String P = "^((?:(?:hey|ok|okay|please|jarvis|kalki)\\s+)*)";
    private static final Pattern HALF_MINUTE = Pattern.compile(P + "((?:(?:set|start)\\s+)?(?:a\\s+|the\\s+)?timer\\s+(?:for\\s+)?)half (?:a )?minute$");
    private static final Pattern TIME_ALARM = Pattern.compile(P + "((?:half past|quarter past|quarter to)\\s+[a-z0-9]+|\\d{1,2}(?::\\d{2})?(?:\\s*(?:am|pm))?)\\s+alarm$");
    private static final Pattern BUZZ = Pattern.compile(P + "buzz me\\s+(?:in|after)\\s+(\\S.*\\b(?:seconds?|secs?|minutes?|mins?|hours?|hrs?))$");
    private static final Pattern CALL_TOO = Pattern.compile(P + "(call\\s+(?!(?:me|him|her|them)\\b)\\S.*?)\\s+(?:too|also)$");
    private static final Pattern AGAIN = Pattern.compile(P + "(?:play\\s+(?:this|that)(?:\\s+song)?\\s+again|play\\s+it(?:\\s+song)?\\s+(?:again\\s+please|once\\s+more(?:\\s+please)?)|repeat\\s+one|(?:gaana|song|gana)\\s+(?:phir|fir)\\s+se\\s+(?:chalao|bajao|lagao)|malli\\s+play\\s+cheyyi)$");

    private static final String SEND = "(?:pampu|pampandi|pampinchu|pampey)";
    private static final Pattern WHATSAPP_LO = Pattern.compile(P + "(\\S+(?:\\s+\\S+)?\\s+(?:ki|ku))\\s+(?:whatsapp|whats app)\\s+lo\\s+(.+\\s+" + SEND + ")$");
    private static final Pattern TELUGU_SAY = Pattern.compile(P + "(\\S+(?:\\s+\\S+)?)\\s+(ki|ku)\\s+(?!(?:message|msg)\\b)(.+?)\\s+ani\\s+(" + SEND + ")$");

    /** "whatsapp pe ravi ko message bhejo ki …": messages go by WhatsApp anyway, and "whatsapp pe" is not part of the name. */
    private static final Pattern WHATSAPP_PE = Pattern.compile(P + "(?:whatsapp|whats app)\\s+(?:pe|par|mein|me|se|par se)\\s+(?=\\S+(?:\\s+\\S+)?\\s+(?:ko|ku)\\s+(?!(?:video\\s+|voice\\s+)?call\\b)\\S)");
    /** "whatsapp pe ravi ko call karo" is a WhatsApp call, not a phone call (dropping "whatsapp pe" made it dial). */
    private static final Pattern WHATSAPP_PE_CALL = Pattern.compile(P + "(?:whatsapp|whats app)\\s+(?:pe|par|mein|me|se|par se)\\s+(\\S+(?:\\s+\\S+)?)\\s+(?:ko|ku)\\s+(video\\s+|voice\\s+)?call\\s+(?:karo|kar do|kardo|karna|lagao|laga do|milao|mila do|chey|cheyyi)$");

    /** "sms me" / "send an sms to me": not a text to a contact called "me" (no command; the sentence goes to the AI instead). */
    private static final Pattern SMS_ME = Pattern.compile(P + "(?:send\\s+(?:an?\\s+)?)?sms\\s+(?:to\\s+)?(?:me|myself)(?=\\s|$)");
    /** "ravi ko 5 baje call karna hai" / "kal 5 baje amma ko call karna" / "mujhe ravi ko ...": a reminder to call then, not a call now. */
    private static final Pattern CALL_AT_BAJE = Pattern.compile(P + "(?:(?:mujhe|main|mai)\\s+)?(?:(kal|aaj)\\s+)?(?:(\\d{1,2}(?::\\d{2})?)\\s+baje\\s+)?([a-z]+(?:\\s+[a-z]+)?)\\s+(?:ko|ku)\\s+(?:(kal|aaj)\\s+)?(?:(\\d{1,2}(?::\\d{2})?)\\s+baje\\s+)?"
            + "(?:phone|call)\\s+(?:karna hai|karna|karna h|kar dena|kar lena|karne ko bolna|yaad dilana|karna yaad dilana)$");

    /** The rewritten command, or the same words when no rule fits. Expects lowercase, tidied words. */
    static String fix(String t) {
        if (t == null) return "";
        t = HALF_MINUTE.matcher(t).replaceFirst("$1$2 30 seconds").replace("for  30", "for 30");
        t = TIME_ALARM.matcher(t).replaceFirst("$1set an alarm for $2");
        t = BUZZ.matcher(t).replaceFirst("$1set a timer for $2");
        t = CALL_TOO.matcher(t).replaceFirst("$1$2");
        t = AGAIN.matcher(t).replaceFirst("$1repeat this song");
        t = WHATSAPP_LO.matcher(t).replaceFirst("$1$2 $3");
        t = WHATSAPP_PE_CALL.matcher(t).replaceFirst("$1whatsapp $3call $2");
        t = WHATSAPP_PE.matcher(t).replaceFirst("$1");
        t = TELUGU_SAY.matcher(t).replaceFirst("$1$2 $3 $4 ani message $5");
        t = SMS_ME.matcher(t).replaceFirst("$1send sms");
        java.util.regex.Matcher c = CALL_AT_BAJE.matcher(t);
        if (c.matches() && (c.group(3) != null) != (c.group(6) != null) && !c.group(4).matches("(?:kal|aaj|mujhe|mere|main|mai)(?:\\s.*)?")) {
            String day = c.group(2) != null ? c.group(2) : c.group(5), when = c.group(3) != null ? c.group(3) : c.group(6);
            t = c.group(1) + "remind me " + ("kal".equals(day) ? "tomorrow " : "") + "at " + when + " to call " + c.group(4);
        }
        return t;
    }
}
