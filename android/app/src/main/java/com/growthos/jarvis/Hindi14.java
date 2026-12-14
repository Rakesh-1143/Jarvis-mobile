package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Everyday Hindi and Telugu said the usual way, turned into the English command Jarvis already knows, so they are
 * answered on the phone at once instead of waiting for the AI: "meri photos dikhao", "kisne call kiya tha",
 * "ravi ko bolo main late hoon", "neeche scroll karo", "100 ka 18 percent kitna hai", "brightness thaggincu".
 * Whole-sentence rules only. Plain Java (unit-tested).
 */
final class Hindi14 {
    private Hindi14() { }

    private static final String DO = "(?:\\s+(?:karo|kar do|kardo|kar dijiye|kar dena|do|de do|dedo|dijiye|dena|kar))?";
    /** A name of one or two words ("ravi", "ravi bhaiya"), never a phone word. */
    private static final String WHO = "((?!(?:phone|mobile|screen|volume|brightness|video|gaana|gana|ye|yeh|is|isko|usko|sab|sabko|mujhe|main)\\b)[a-z]+(?:\\s+(?!(?:ko|ka|ki|ke)\\b)[a-z]+)?)";
    private static final String[][] RULES = {
            {"^(?:screen|phone|mobile)\\s+(?:ki\\s+)?(?:roshni|light|chamak)\\s+(?:badhao|badha do|tez karo|zyada karo)$", "increase brightness"},
            {"^(?:screen|phone|mobile)\\s+(?:ki\\s+)?(?:roshni|light|chamak)\\s+(?:kam karo|kam kar do|ghatao|ghata do)$", "decrease brightness"},
            {"^(?:ek\\s+)?video\\s+(?:record|recording|bana|banao|shoot)" + DO + "$", "record a video"},
            {"^(?:meri|mere|apni|apne)\\s+(?:photos?|tasveer|tasveerein|pics?|pictures?)\\s+(?:dikhao|dikha do|kholo)$", "show me my photos"},
            {"^(?:mere|meri)\\s+(?:reminders?|yaad dilane wali baatein)\\s+(?:batao|bata do|dikhao|sunao|padho)$", "what are my reminders"},
            {"^(?:aaj|today)\\s+(?:meri|mere|ki)?\\s*(?:meetings?|events?)\\s+(?:kya|kaun si|kab)\\s+(?:hai|hain|he)$|^(?:aaj|today)\\s+(?:ki\\s+)?(?:meetings?|calendar)\\s+(?:batao|dikhao)$", "what's on my calendar today"},
            {"^kal\\s+(?:meri|mere|ki)?\\s*(?:meetings?|events?)\\s+(?:kya|kaun si|kab)\\s+(?:hai|hain|he)$|^kal\\s+(?:ki\\s+)?(?:meetings?|calendar)\\s+(?:batao|dikhao)$", "what's on my calendar tomorrow"},
            {"^(?:last|pichla|pichli)\\s+call\\s+(?:wapas|vapas|back)" + DO + "$|^(?:wapas|vapas)\\s+call" + DO + "$|^call\\s+back" + DO + "$", "call back"},
            {"^(?:kisne|kis ne)\\s+(?:call|phone)\\s+(?:kiya|kia)(?:\\s+tha)?$|^(?:kiska|kis ka)\\s+(?:call|phone)\\s+(?:aaya|aya)(?:\\s+tha)?$", "who called me"},
            {"^" + WHO + "\\s+(?:ka|ke|ki)\\s+(?:message|messages|msg|sandesh)\\s+(?:padho|padh do|sunao|suna do|batao|bata do|dikhao)$", "what did $1 say"},
            {"^" + WHO + "\\s+ko\\s+(?:bolo|bol do|bata do|batao|kaho|keh do|kah do)\\s+(?:ki\\s+)?(.+)$", "send a message to $1 saying $2"},
            {"^" + WHO + "\\s+ko\\s+(?:meri\\s+|apni\\s+)?(?:location|lokeshan|live location)\\s+(?:bhejo|bhej do|send karo|send kar do|share karo)$", "send my location to $1"},
            {"^(\\d+)\\s+(?:second|seconds|sec)\\s+(?:aage|aage karo|aage kar do|forward karo|skip karo)$", "skip $1 seconds"},
            {"^(\\d+)\\s+(?:second|seconds|sec)\\s+(?:peeche|piche|peeche karo|piche karo|peeche kar do|rewind karo)$", "rewind $1 seconds"},
            {"^(?:peeche|piche|wapas|vapas|back)\\s+(?:jao|chalo|jaao)$", "go back"},
            {"^(?:home|home screen)\\s+(?:pe|par)?\\s*(?:jao|chalo|jaao)$", "go home"},
            {"^(?:neeche|niche)\\s+(?:scroll|scroll karo|karo|jao|kar do)$|^(?:neeche|niche)\\s+scroll\\s+(?:karo|kar do)$", "scroll down"},
            {"^(?:upar|oopar)\\s+(?:scroll|scroll karo|karo|jao|kar do)$|^(?:upar|oopar)\\s+scroll\\s+(?:karo|kar do)$", "scroll up"},
            {"^(\\d+(?:\\.\\d+)?)\\s+(?:ka|ke|ki)\\s+(\\d+(?:\\.\\d+)?)\\s+(?:percent|pratishat|%)(?:\\s+(?:kitna|kitne|kya)\\s+(?:hai|hoga|he))?(?:\\s+batao)?$", "what is $2 percent of $1"},
            {"^(?:paas|pass|nazdeek|najdeek)\\s+(?:mein|me|main)\\s+(.+?)\\s+(?:dikhao|dikha do|batao|bata do|dhundo|dhoondo|khojo)$", "find $1 near me"},
            {"^(.+?)\\s+(?:ke liye|tak|ko)\\s+(uber|ola|rapido)\\s+(?:book|bulao|mangao)" + DO + "$", "book an $2 to $1"},
            {"^google\\s+(?:pe|par|mein|me)\\s+(?:search|dhundo|khojo)\\s+(?:karo|kar do)\\s+(.{3,})$", "search $1 on google"},
            {"^google\\s+(?:pe|par|mein|me)\\s+(.{3,}?)\\s+(?:search|dhundo|khojo)" + DO + "$", "search $1 on google"},
            {"^(?:meri|mere)\\s+notes?\\s+(?:padho|sunao|dikhao|batao)$", "read my notes"},
            {"^(?:maine\\s+)?(.+?)\\s+(?:pe|par|mein|me)\\s+(\\d+)\\s+(?:rupaye\\s+|rupees\\s+|rs\\s+)?(?:kharch|kharche|kharcha|lagaye|lagaaye|diye)(?:\\s+(?:kiye|kiya|hue|hua|kar diye))?$", "i spent $2 on $1"},
            {"^(?:aaj|today)\\s+(?:kitna|kitne)\\s+(?:kharch|kharcha|paise)\\s+(?:hua|hue|lage|gaye|kiya|kiye)$", "how much did i spend today"},
            // Telugu
            {"^(?:brightness|screen light)\\s+(?:thaggincu|tagginchu|thagginchu|takkuva cheyi|thaggu)$", "decrease brightness"},
            {"^(?:brightness|screen light)\\s+(?:penchu|penchandi|ekkuva cheyi|perugu)$", "increase brightness"},
            {"^(?:time|tym|samayam)\\s+(?:enta|entha|yenta|yentha)(?:\\s+(?:ayindi|aindi|ayyindi))?$", "what's the time"},
            {"^repu\\s+(?:weather|vaatavaranam|vatavaranam)\\s+(?:ela|yela)\\s+(?:untundi|undi|untadi)$", "weather tomorrow"},
            {"^(?:missed\\s+calls?|miss\\s+calls?)\\s+(?:chupinchu|chupinchandi|cheppu|chudu)$|^(?:evaru|yevaru)\\s+(?:call|phone)\\s+(?:chesaru|chesindi|chesadu|chesaaru)$", "who called me"},
            {"^" + WHO + "\\s+(?:message|messages|msg|msgs)\\s+(?:chaduvu|chadavu|chadivi vinipinchu|cheppu)$", "what did $1 say"},
            {"^google\\s+(?:lo|lu)\\s+(?:search|vethuku|vetuku)\\s+(?:cheyi|cheyyi|chey)\\s+(.{3,})$", "search $1 on google"},
            {"^google\\s+(?:lo|lu)\\s+(.{3,}?)\\s+(?:search cheyi|search cheyyi|vethuku|vetuku)$", "search $1 on google"},
            {"^(.+?)\\s+(?:ki|ku|varaku)\\s+(?:daari|dari|route|map)\\s+(?:chupinchu|chupinchandi|chupi)$", "navigate to $1"},
            {"^(?:naa|na|nā)\\s+(?:reminders?)\\s+(?:chupinchu|cheppu|chudu)$", "what are my reminders"},
            {"^(?:reminder|gurthu|gurtu)\\s+(?:pettu|cheyi)\\s+(\\d+)\\s+(?:nimishallo|nimishala lo|minutes lo|nimishalaki)\\s+(.+)$", "remind me in $1 minutes to $2"},
            {"^note\\s+(?:rasko|raasko|raayi|rayi|raasuko|cheyi|cheyyi)\\s+(.+)$", "take a note $1"},
            {"^(?:volume|sound|sowndu)\\s+(?:thaggincu|tagginchu|thagginchu|takkuva cheyi|thaggu)$", "volume down"},
    };
    private static final Pattern[] PATTERNS = new Pattern[RULES.length];
    /** Rules by first letter, so a command only tries the few rules that can match it (no slowdown). */
    private static final int[][] BY_FIRST;
    static {
        String[] firsts = new String[RULES.length];
        for (int i = 0; i < RULES.length; i++) { PATTERNS[i] = Pattern.compile(RULES[i][0]); firsts[i] = RuleFirstChars.of(RULES[i][0]); }
        BY_FIRST = RuleFirstChars.index(firsts);
    }

    /** The English command, or null when no rule fits. Expects lowercase, tidied words. */
    static String rewrite(String t) {
        if (t == null || t.isEmpty()) return null;
        for (int i : RuleFirstChars.rulesFor(BY_FIRST, t)) {
            Matcher m = PATTERNS[i].matcher(t);
            if (m.matches()) return m.replaceFirst(RULES[i][1]).trim();
        }
        return null;
    }
}
