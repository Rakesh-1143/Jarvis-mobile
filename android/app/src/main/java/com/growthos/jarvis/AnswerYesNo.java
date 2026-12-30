package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Reading the owner's answer to Jarvis's own yes/no questions ("Shall I send it?", "Should I start a new timer?")
 * in English, Hindi and Telugu, in Latin or native script (read in Latin letters): "kar do", "bhej do", "cheyyi", "pampu" are a yes;
 * "mat karo", "rehne do", "vaddu", "ledu" are a no. Anything else is unclear, and Jarvis asks once more
 * instead of guessing. Plain Java, unit-tested.
 */
final class AnswerYesNo {
    private AnswerYesNo() { }

    enum Answer { YES, NO, UNCLEAR }

    private static final String TAIL = "(?:\\s+(?:please|pls|plz|boss|jarvis|kalki|ji|na|yaar|andi|ra|now|abhi|it|that|do it|send it|thanks|thank you))*";
    private static final Pattern YES = Pattern.compile("^(?:(?:yes|yeah|haan|han|ha|ji|jee|ok|okay|avunu|sare|haa)\\s+)*(?:"
            + "yes|yeah|yea|yep|yup|ya|yah|yes yes|sure|of course|ok|okay|ok ok|okay okay|alright|all right|fine|correct|right|that's right|absolutely|definitely"
            + "|go ahead|go on|do it|do that|send|send it|start it|set it|proceed|confirm|confirmed"
            + "|haan|han|ha|haa|haanji|haan ji|han ji|ji|jee|ji haan|ji han|theek hai|thik hai|theek|thik|achha|achchha|accha|acha|chalo|bilkul|zaroor|jarur|zarur"
            + "|kar do|kardo|karo|kar|kar de|karde|bhej do|bhejdo|bhejo|bhej de|bhej dijiye|kar dijiye|haan kar do|haan bhej do|chalega|ho jaye"
            + "|avunu|avnu|aunu|avunandi|sare|sari|saree|alage|cheyyi|cheyi|cheyandi|cheyyandi|chey|pampu|pampandi|pampinchu|pampinchandi|ok cheyyi|send (?:cheyyi|cheyi|chey|cheyandi|cheyyandi|karo|kar do|kardo)"
            + ")" + TAIL + "$");
    private static final Pattern NO = Pattern.compile("^(?:(?:no|nah|na|nahi|nahin|mat|vaddu|ledu|kadu)\\s+)*(?:"
            + "no|nope|nah|na|no no|no thanks|no thank you|not now|not yet|never mind|nevermind|don't|dont|do not|don't do it|don't send|do not send"
            + "|cancel|cancel it|stop|wait|leave it|skip|skip it|forget it|wrong|that's wrong|not that"
            + "|nahi|nahin|nai|na na|mat|mat karo|mat kar|mat bhejo|mat bhej|rehne do|rahne do|rehne de|rahne de|chhodo|chodo|chhoro|chhod do|chod do|chhor do|ruko|ruk|ruk jao|bas"
            + "|vaddu|vadhu|oddu|ledu|kadu|kaadu|aagu|aagandi|apu|apandi|pampaku|cheyyaku|vaddule"
            + ")" + TAIL + "$");

    /** Laughter ("ha ha", "haha") and half a word ("kar"): never a yes, so nothing is sent on them. */
    private static final Pattern NOT_AN_ANSWER = Pattern.compile("^(?:ha\\s*){2,}$|^(?:ha){2,}h?$|^(?:hehe|hihi|hehehe|lol)$|^kar$");

    /** This class's own yes words only (no call back into VoiceCommand), so VoiceCommand.isYes can use them too. */
    static boolean ownYes(String heard) {
        String t = clean(heard);
        return !t.isEmpty() && !NOT_AN_ANSWER.matcher(t).matches() && !NO.matcher(t).matches() && YES.matcher(t).matches();
    }

    /** This class's own no words only, for VoiceCommand.isNo. */
    static boolean ownNo(String heard) {
        String t = clean(heard);
        return !t.isEmpty() && NO.matcher(t).matches();
    }

    /** YES, NO, or UNCLEAR for one heard answer. */
    static Answer read(String heard) {
        String t = clean(heard);
        if (t.isEmpty() || NOT_AN_ANSWER.matcher(t).matches()) return Answer.UNCLEAR;
        if (NO.matcher(t).matches() || VoiceCommand.isNo(t)) return Answer.NO; // a no wins: nothing is done by mistake
        if (YES.matcher(t).matches() || VoiceCommand.isYes(t)) return Answer.YES;
        return Answer.UNCLEAR;
    }

    /**
     * The plain word older confirmation code understands ("yes" or "no") for an answer it would miss,
     * like "bhej do" or "vaddu"; null when the answer is already understood or is unclear.
     */
    static String plainWord(String heard) {
        if (heard == null || VoiceCommand.isYes(heard)) return null;
        Answer a = read(heard);
        if (a == Answer.YES) return "yes";
        if (a == Answer.NO && !VoiceCommand.isNo(heard)) return "no";
        return null;
    }

    private static final Pattern QUESTION_START = Pattern.compile("^(?:boss\\s*,?\\s*)?(?:shall|should|send it|send|do you|did you want|is that|is it|is this|are you|can i|may i|want me|would you|will i|okay to|ok to|start|set|call|delete|save|use)\\b.*");
    private static final Pattern NOT_YES_NO = Pattern.compile("\\b(?:or|what|which|who|whom|when|where|how|why)\\b");

    /** True when the last thing Jarvis said ends with a yes/no question ("Message to Amma: hi. Send it, Boss?"). */
    static boolean yesNoQuestion(String spoken) {
        if (spoken == null) return false;
        String t = spoken.trim();
        if (!t.endsWith("?")) return false;
        String body = t.substring(0, t.length() - 1);
        int cut = Math.max(body.lastIndexOf(". "), Math.max(body.lastIndexOf("! "), body.lastIndexOf("? ")));
        String last = (cut >= 0 ? body.substring(cut + 2) : body).toLowerCase(Locale.ROOT).trim();
        if (last.isEmpty() || NOT_YES_NO.matcher(last).find()) return false;
        return QUESTION_START.matcher(last).matches();
    }

    /** The answer in small Latin letters, without marks ("అవును, పంపు." is "avunu pampu"). */
    private static String clean(String text) {
        if (text == null) return "";
        if (TeluguScript.has(text)) text = TeluguScript.latin(text);
        else if (HindiScript.has(text)) text = HindiScript.latin(text);
        return text.toLowerCase(Locale.ROOT).replaceAll("[.!?,।]+", " ").replaceAll("\\s+", " ").trim()
                .replaceFirst("^(?:hey\\s+)?(?:jarvis|kalki)\\s+", "");
    }
}
