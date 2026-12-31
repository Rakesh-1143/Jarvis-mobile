package com.growthos.jarvis;

/**
 * Fifteenth look at a sentence: what was left over after saying some 1,500 everyday ones to the app. "Naa alarm 7 ki pettu",
 * "redial on speaker", "bill wala reminder hatao", "photo ravi ki pampu". Each rule gives a sentence the parser already
 * knows. Plain Java (Reword15Test).
 */
final class Reword15 {
    private Reword15() { }

    private static final String DO = "(?:karo|kar do|kardo|kar dena|karna|chey|cheyi|cheyyi|cheyandi|cheyyandi|chesey|cheseyi)", SEND = "(?:pampu|pampinchu|pampandi|pampey|bhejo|bhej do|bhej dena|send " + DO + ")", OFF = "(?:hatao|hata do|teesey|teeseyi|(?:cancel|delete|remove|band) " + DO + ")";
    private static final String AT = "(\\d{1,2}(?:[: ][0-5]\\d)?(?: ?(?:am|pm))?)", PUT = "(?:pettu|pettandi|petti|petteyi|set " + DO + "|laga do|lagao|laga dena|rakho|rakh do|veyyi)", SPEAKER = "(?:on (?:the )?(?:loud ?)?speaker|(?:loud ?)?speaker (?:pe|par|mein|lo|on))";

    /** Nothing understood these. */
    private static final WordRules SAID = new WordRules(new String[][]{
            {"^(?:(?:naa?|mera|meri|my|ek|oka|naa?ku|mujhe) )*alarm (?:at |ko |ni )?" + AT + " (?:gantalaki |gantalaku |baje )?(?:ki |ku |ka |ke liye )?" + PUT + "$", "set an alarm for $1"},
            {"^(?:cancel|delete|remove|clear) (?:the |my )?reminder (?!(?:at|for|on|of|to|about|that|which|called|named|and|then) )([a-z]{2,}.*)$", "delete the reminder to $1"},
            {"^(?!(?:aaj|kal|repu|ivala|ee roju|parso) )(.+?) (?:wala|waala|wali|ka|ki|ke) reminder (?:ko )?" + OFF + "$", "delete the reminder about $1"},
            {"^(?:redial|call (?:them |him |her )?back|(?:wapas|phir se|malli|tirigi|tirigi malli) call " + DO + ") " + SPEAKER + "$", "call back"},
            {"^what did ([a-z][a-z ]*?) (?:say|send|write|text|message)(?: me)? (?:last|lastly|at last|finally|just now)$", "what did $1 say"},
            {"^(photo|picture|pic|video|location|document) (?!naa?k|mujh)([a-z]{2,}) ?(?:ki|ku|ko) " + SEND + "$", "send a $1 to $2"},
            {"^(?:add|save|put) ([a-z][a-z ]*?) (?:to|in|into) (?:my |the )?contacts?(?: list)? (?:with (?:the )?(?:number )?|number )?(\\+?\\d[\\d ]{6,})$", "create a contact $1 $2"},
            {"^(?:add|save|put) (\\+?\\d[\\d ]{6,}?) (?:to|in|into) (?:my |the )?contacts?(?: list)? as ([a-z][a-z ]*)$", "create a contact $2 $1"},
            {"^skip (?:the |this )?(intro|recap|credits|outro|song)$", "tap skip $1"},
    });

    /** Understood, but as something else: "reply to the last message on my way" would have sent "to the last message on my way". */
    private static final WordRules SURE = new WordRules(new String[][]{
            {"^(?:reply|respond|answer) (?:to )?(?:the |that |this |my )?(?:last |latest |new )?(?:message|msg|text|whatsapp)(?: (?:with|saying|that))? (?!from |of |in |on (?:whatsapp|instagram|telegram|sms)\\b)(.+)$", "reply $1"},
            {"^(?:last|latest) (?:message|msg|whatsapp) (?:kisne bheja|kisne kiya|kisne bheja hai|kiska hai|kiska tha|kiska aaya|evaru pamparu|evaru pettaru|evaridi)$", "who messaged me last"},
            {"^(?:show|open|see|view)(?: me)? (?:the |my |all my |all the )?contacts?(?: list| book|s list)?$", "open contacts"},
            {"^last (?:song|gaana|paata) (?:play " + DO + "|chalao|bajao|laga do|pettu|veyyi)$", "previous song"},
    });

    static String said(String t) { return SAID.say(t); }
    static String sure(String t) { return SURE.say(t); }
}
