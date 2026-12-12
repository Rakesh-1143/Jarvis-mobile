package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Talk about Jarvis's own speech and the last command, in English, Hindi and Telugu, that the command list misses:
 * "kya bola", "malli cheppu" (say that again), "dheere bolo", "jaldi bolo", "slow down" (speech speed, which is
 * remembered), and "message her too" / "usko bhi message karo" right after calling someone. Plain Java, unit-tested.
 */
final class SayAgainOrSlower {
    private SayAgainOrSlower() { }

    private static final String TAIL = "(?:\\s+(?:please|pls|plz|boss|jarvis|kalki|ji|na|yaar|andi|ra|again|once more))*";
    private static final Pattern REPEAT = Pattern.compile("^(?:sorry\\s+|what\\s+)?(?:"
            + "repeat|repeat (?:that|it|again|please)|say (?:that|it) again|say again|say (?:that|it) once more|what did you (?:just )?say|what was that|come again|pardon|pardon me|i didn't (?:get|catch|hear) (?:that|it|you)|didn't (?:get|catch) (?:that|it)"
            + "|kya bola|kya bole|kya kaha|kya boli|kya bataya|phir se bolo|phir se bol|phir se batao|fir se bolo|fir se bol|dobara bolo|dobara bol|ek baar aur bolo|ek baar phir bolo|ek bar aur bolo|wapas bolo|firse bolo|phirse bolo|samjha nahi|samajh nahi aaya|sunai nahi diya"
            + "|malli cheppu|malli cheppandi|inkosari cheppu|inko sari cheppu|inkokasari cheppu|emannavu|emi annavu|em annav|em chepparu|ardham kaledu|vinapadaledu"
            + ")" + TAIL + "$");
    private static final Pattern SLOWER = Pattern.compile("^(?:"
            + "(?:please\\s+)?(?:speak|talk|say it|read it|bolo|go)\\s+(?:a\\s+(?:bit|little)\\s+|little\\s+|bit\\s+|more\\s+)?(?:slower|slowly|slow)|slow down|slower"
            + "|(?:thoda\\s+)?(?:dheere|dhire|dheeme|aaram se)(?:\\s+dheere)?\\s+(?:bolo|bol|boliye|baat karo)|(?:thoda\\s+)?(?:slow|slowly)\\s+(?:bolo|bol)"
            + "|(?:konchem\\s+)?(?:nemmadiga|nidanamga|slow ga|slowga)\\s+(?:cheppu|matladu|cheppandi|matladandi)"
            + ")" + TAIL + "$");
    private static final Pattern FASTER = Pattern.compile("^(?:"
            + "(?:please\\s+)?(?:speak|talk|say it|read it|go)\\s+(?:a\\s+(?:bit|little)\\s+|little\\s+|bit\\s+|more\\s+)?(?:faster|quickly|quicker|fast)|speed up|faster"
            + "|(?:thoda\\s+)?(?:jaldi|jaldi jaldi|tez|tezi se|fast)\\s+(?:bolo|bol|boliye)"
            + "|(?:konchem\\s+)?(?:twaraga|tondaraga|fast ga|fastga|speed ga)\\s+(?:cheppu|matladu|cheppandi|matladandi)"
            + ")" + TAIL + "$");
    private static final Pattern NORMAL = Pattern.compile("^(?:(?:speak|talk)\\s+(?:at\\s+)?(?:normal|normally|normal speed)|normal speed|normal (?:bolo|speed mein bolo)|normal ga (?:cheppu|matladu))" + TAIL + "$");

    /** "her too" after a call: the person, a message or a call. */
    private static final Pattern MESSAGE_TOO = Pattern.compile("^(?:and\\s+|also\\s+)?(?:"
            + "(?:message|text|whatsapp|send (?:a )?message to|send (?:him|her|them) a message|msg)\\s*(?:him|her|them|to (?:him|her|them))?\\s+(?:too|also|as well)"
            + "|(?:also|then)\\s+(?:message|text|whatsapp)\\s+(?:him|her|them)"
            + "|(?:usko|usse|unko|isko|use|unhe|inko|inhe)\\s+(?:bhi\\s+)?(?:message|msg|whatsapp|text)\\s+(?:bhi\\s+)?(?:karo|kar do|kardo|kar|bhejo|bhej do|kariye)"
            + "|(?:atanaki|ataniki|aameki|vaallaki|valla?ki|tanaki)\\s+(?:kuda\\s+)?(?:message|msg|whatsapp)\\s+(?:kuda\\s+)?(?:pampu|cheyyi|pettu|pampandi)"
            + ")" + TAIL + "$");
    private static final Pattern CALL_TOO = Pattern.compile("^(?:and\\s+|also\\s+)?(?:"
            + "(?:call|ring|phone)\\s+(?:him|her|them)\\s+(?:too|also|as well)|(?:also|then)\\s+call\\s+(?:him|her|them)"
            + "|(?:usko|unko|isko|use|unhe|inko)\\s+(?:bhi\\s+)?(?:call|phone)\\s+(?:bhi\\s+)?(?:karo|kar do|kardo|kar|lagao|kariye)"
            + "|(?:atanaki|ataniki|aameki|vaallaki|tanaki)\\s+(?:kuda\\s+)?(?:call|phone)\\s+(?:kuda\\s+)?(?:cheyyi|chey|cheyandi)"
            + ")" + TAIL + "$");

    /**
     * The command these words mean, or null. recentPerson = whoever Jarvis just called or messaged (null if nobody).
     * "message her too" with nobody recent is left alone (it then asks who, as before).
     */
    static VoiceCommand command(String heard, String recentPerson) {
        String t = clean(heard);
        if (t.isEmpty()) return null;
        if (REPEAT.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.REPEAT, "");
        if (NORMAL.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.SPEECH_SPEED, "normal");
        if (SLOWER.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.SPEECH_SPEED, "slower");
        if (FASTER.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.SPEECH_SPEED, "faster");
        if (recentPerson != null && !recentPerson.trim().isEmpty()) {
            if (MESSAGE_TOO.matcher(t).matches()) return VoiceCommand.message(recentPerson.trim(), "");
            if (CALL_TOO.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.CALL, recentPerson.trim());
        }
        return null;
    }

    /**
     * Who "message her too" means. recentAction = the last command (null when too old); noted = the person Jarvis last
     * messaged, called or read (null when too old). The last command wins when it was about a person ("message Ravi",
     * then a WhatsApp call to Amma: Amma), because a WhatsApp call notes no one; otherwise the noted person.
     */
    static String person(VoiceCommand recentAction, String noted) {
        VoiceCommand a = recentAction;
        boolean aboutPerson = a != null && a.target != null && !a.target.trim().isEmpty()
                && (a.type == VoiceCommand.Type.CALL || a.type == VoiceCommand.Type.SEND_MESSAGE || a.type == VoiceCommand.Type.WHATSAPP_CALL)
                && !a.target.trim().matches("(?i)(?:him|her|them|this number|\\+?[0-9 ]+)");
        if (aboutPerson) return a.target.trim();
        return noted == null || noted.trim().isEmpty() ? null : noted.trim();
    }

    /** True for "message her too" style words, which must never send "too" as the message. */
    static boolean isFollowUpToPerson(String heard) {
        String t = clean(heard);
        return MESSAGE_TOO.matcher(t).matches() || CALL_TOO.matcher(t).matches();
    }

    /**
     * "make it 10" right after a 5 minute timer: the number alone keeps the timer's unit ("make it 10 minutes").
     * timerSeconds = the last timer's length. Null when the words don't end in a bare number.
     */
    static String withTimerUnit(String heard, String timerSeconds) {
        String t = clean(heard);
        if (!t.matches("(?:[a-z']+\\s+){0,4}\\d{1,3}(?:\\s+(?:karo|kar do|please|boss))?")) return null;
        long secs;
        try { secs = Long.parseLong(timerSeconds == null ? "" : timerSeconds.trim()); } catch (NumberFormatException ex) { return null; }
        if (secs <= 0) return null;
        String unit = secs >= 3600 && secs % 3600 == 0 ? "hours" : secs % 60 == 0 ? "minutes" : "seconds";
        return t.replaceFirst("(\\d{1,3})", "$1 " + unit);
    }

    private static String clean(String text) {
        if (text == null) return "";
        return text.toLowerCase(Locale.ROOT).replaceAll("[.!?,।]+", " ").replaceAll("\\s+", " ").trim()
                .replaceFirst("^(?:(?:hey|ok|okay)\\s+)?(?:jarvis|kalki)\\s+", "");
    }
}
