package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Which sentences are about writing code: "write a Python program for prime numbers", "calculator code raayi",
 * "login page ka code likho", and, with code on screen, "make the button blue", "undo", "copy it". Whole rules, no
 * guessing by the AI, so other commands stay exactly as they were. Plain Java, unit-tested.
 */
final class CodeAsk {
    private CodeAsk() { }

    enum What { NONE, WRITE, CHANGE, CONTINUE, SHOW, COPY, SHARE, SAVE, UNDO, CLOSE }

    private static final String LANG = "python|java ?script|type ?script|java|kotlin|html|css|sql|php|c plus plus|c\\+\\+|c sharp|golang|rust|swift|dart|flutter|react|arduino|bash";
    private static final String STRONG = "codes?|coding|programs?|programmes?|scripts?|" + LANG;
    private static final String WEAK = "functions?|websites?|web ?sites?|web ?pages?|web ?apps?|landing pages?|login pages?|portfolio pages?|apps?|games?|quer(?:y|ies)|regex|algorithms?|calculators?";
    private static final String THING = STRONG + "|" + WEAK;
    /** "The door code is 1234", "QR code": not programming. */
    private static final Pattern OTHER_CODE = Pattern.compile("\\b(?:door|gate|wi-?fi|q ?r|pin|otp|promo|coupon|discount|referral|zip|postal|area|country|std|isd|bar|access|pass|dress|secret|security|verification|ifsc|swift|gst|hsn|ussd|tv|radio) ?codes?\\b"
            + "|\\bcodes? (?:is |of )?\\d|\\bwrite down\\b|\\b(?:tv|television|radio|exercise|workout|training|loyalty) (?:programs?|programmes?)\\b");
    private static final String PLEASE = "^(?:(?:hey|ok|okay|so|now|please|jarvis|can you|could you|will you|would you|i want you to|you|help me|let us|let's|lets)\\s+)*";
    /** Words that mean the sentence is about something else ("write a message to Ravi about the app"). */
    private static final String MIDDLE = "(?:(?!(?:to|on|from|at|call|messages?|whatsapp|mail|email|sms|notes?|reminder|alarm|list|folder|shortcut|routine|sure|down|volume|payment|booking|open|this|that|my|video|photo)\\b)[\\p{L}\\p{M}\\p{N}'+#-]+\\s+){0,7}?";
    private static final Pattern WRITE_EN = Pattern.compile(PLEASE + "(?:write|create|make|build|generate|develop|design|code|program)\\s+(?:me\\s+|us\\s+)?" + MIDDLE + "(?:(?:" + STRONG + ")|(?<!\\bthe )(?:" + WEAK + ")(?!\\s+(?:mode|folder|icon|shortcut|plan|list|night|louder)\\b))\\b.*$");
    private static final Pattern CODE_VERB = Pattern.compile(PLEASE + "(?:code|program)\\s+(?:me\\s+)?(?:a|an)\\s+.+$");
    private static final Pattern GIVE_EN = Pattern.compile(PLEASE + "(?:i\\s+(?:want|need)|give me|show me|get me|tell me)\\s+(?:a\\s+|an\\s+|the\\s+|some\\s+)?" + MIDDLE + "(?:codes?|programs?|programmes?|scripts?|function|sql query|regex)\\s+(?:for|to|that|which|of)\\b.*$");
    private static final String RAAYI = "r(?:a+)(?:yi|yu|yandi|yava|yagalava|yamma|yara|yochu|stava|si ivvu|si ivvandi|si pettu|si petu|sivvu)";
    private static final Pattern WRITE_MIX = Pattern.compile("^.*\\b(?:" + THING + ")\\b.*\\b(?:" + RAAYI + "|rayi|rayu|likho|likh do|likh ke do|likh kar do|likhkar do|likhiye|likh dijiye|likh sakte ho"
            + "|banao|bana do|bana ke do|banaiye|(?:tay+aru|create|write|generate|build|develop|make) (?:chey+i|chey|cheyyandi|cheyandi|chesi ivvu|chesi pettu|karo|kar do|kijiye))\\b.*$");
    // Telugu and Hindi letters: no word edges, because the verb's endings are joined to it.
    private static final String THING_IN = "కోడ్|ప్రోగ్రామ్|ప్రోగ్రాం|స్క్రిప్ట్|వెబ్\\s?సైట్|వెబ్\\s?పేజ్|యాప్|గేమ్|पायथन|कोड|प्रोग्राम|स्क्रिप्ट|वेबसाइट|वेब पेज|ऐप|गेम|పైథాన్|\\b(?:" + THING + ")\\b";
    private static final Pattern WRITE_IN = Pattern.compile("^.*(?:" + THING_IN + ").*(?:రాయి|రాయండి|రాయు|రాయవా|రాయగల|రాసి\\s?ఇవ్వు|రాసివ్వు|రాసి\\s?పెట్టు|తయారు\\s?చెయ్|తయారు\\s?చేయ|క్రియేట్\\s?చెయ్|క్రియేట్\\s?చేయ|लिखो|लिख दो|लिखिए|लिख के दो|लिखकर दो|बनाओ|बना दो|बनाइए).*$");
    /** Words for someone else, a reminder or a note that only speak of code: "ravi ko bolo code likho", "kal 9 baje yaad dilana code likho". */
    private static final Pattern TO_SOMEONE = Pattern.compile("\\b(?:whatsapp|sms|message|remind me|yaad dil[a-z]*|yaad dila [a-z]+|gurth?u (?:chey[a-z]*|cheyyi)|bolo|bol do|bolna|cheppu|cheppandi)\\b|^(?:tell|ask|inform|remind)\\b|^(?:ek |oka |a )?note (?:likho|likh do|karo|raasko|rasko|raasuko|down|that)\\b");
    private static final Pattern TO_SOMEONE_IN = Pattern.compile("(?:మెసేజ్|వాట్సాప్|గుర్తు\\s?చె|గుర్తు\\s?చేయ|చెప్పు|మెసేజీ|मैसेज|मेसेज|व्हाट्सएप|व्हाट्सऐप|याद\\s?दिल|बोलो|बोल दो|^नोट\\s|^నోట్\\s)");
    private static final Pattern OTHER_IN = Pattern.compile("(?:డోర్|పిన్|క్యూఆర్|వైఫై|ఓటీపీ|दरवाज़े|पिन|वाईफाई|ओटीपी|क्यूआर)");

    private static final String IT = "(?:(?:the|this|my|that|our|your|last|whole|full|all|all the|entire)\\s+)*";
    private static final String CODE = "(?:code|program|script|coding|file)";
    private static final String DO = "(?:karo|kar do|kijiye|chey+i|chey|cheyandi|cheyyandi|cheseyi)";
    private static final Pattern SHOW = Pattern.compile("^(?:open|show|see|view|bring back)\\s+(?:me\\s+)?" + IT + "(?:code|coding|program|script)(?:\\s+(?:again|screen|page))?$|^(?:na+\\s+|mera\\s+)?(?:code|program)\\s+(?:chupinchu|choopinchu|dikhao|open " + DO + ")$");
    private static final Pattern COPY = Pattern.compile("^copy\\s+" + IT + CODE + "$|^" + CODE + "\\s+copy\\s+" + DO + "$"), COPY_IT = Pattern.compile("^copy(?:\\s+(?:it|this|that|all|everything))?$|^copy " + DO + "$");
    private static final Pattern SHARE = Pattern.compile("^share\\s+" + IT + CODE + "(?:\\s+(?:with|to|on|in|by)\\s+.+)?$|^" + CODE + "\\s+share\\s+" + DO + "$"), SHARE_IT = Pattern.compile("^(?:share|send)(?:\\s+(?:it|this|that))?$|^share " + DO + "$");
    private static final Pattern SAVE = Pattern.compile("^(?:save|download)\\s+" + IT + CODE + "(?:\\s+(?:in|to|on|as)\\s+.+)?$|^" + CODE + "\\s+(?:save|download)\\s+" + DO + "$"), SAVE_IT = Pattern.compile("^(?:save|download)(?:\\s+(?:it|this|that))?(?:\\s+(?:in|to|on)\\s+(?:my\\s+|the\\s+)?(?:phone|downloads?|files))?$|^(?:save|download) " + DO + "$");
    private static final Pattern UNDO = Pattern.compile("^(?:undo|revert)\\s+" + IT + "(?:code|code changes?|program)$|^(?:go back to|bring back|restore)\\s+(?:the\\s+|my\\s+)?(?:old|previous|earlier|last)\\s+(?:code|version|program)(?:\\s+of the code)?$");
    private static final Pattern UNDO_IT = Pattern.compile("^(?:undo|revert)(?:\\s+(?:it|this|that|(?:the|that|this|my)?\\s*(?:last\\s+)?change))?$|^undo " + DO + "$");
    private static final Pattern MORE = Pattern.compile("^(?:continue|finish|complete)\\s+(?:writing\\s+)?" + IT + CODE + "$|^" + CODE + "\\s+(?:continue|complete|poora|purti)\\s+" + DO + "$"), MORE_IT = Pattern.compile("^(?:continue|go on|keep going|finish it|complete it|continue " + DO + "|complete " + DO + ")$");
    private static final Pattern CLOSE = Pattern.compile("^(?:close|exit|stop|quit|leave)\\s+(?:the\\s+|this\\s+)?(?:code|coding|program)(?:\\s+(?:screen|mode|page))?$"), CLOSE_IT = Pattern.compile("^(?:close|exit|close it|close this|close the screen)$");

    private static final String EDITS = "add|make|change|remove|delete|rename|replace|use|put|fix|increase|decrease|reduce|convert|move|update|modify|edit|improve|rewrite|optimi[sz]e|simplify|shorten|translate|explain|include|insert|give|write|create|build|turn (?:it|this|the code) into|let|center|centre|align|show";
    private static final Pattern EDIT = Pattern.compile(PLEASE + "(?:also\\s+|and\\s+|then\\s+|instead\\s+|just\\s+)*(?:" + EDITS + ")\\b.*$");
    private static final Pattern EDIT_MIX = Pattern.compile("\\b(?:ma+rchu|ma+rchandi|pettu|pettandi|teesey+i|tiseyi|tiyyi|jodinchu|kalupu|badlo|badal do|hatao|hata do|jodo|jod do|lagao|laga do|(?:add|change|update|remove|delete|fix|edit|modify|convert|explain) " + DO + ")\\b|మార్చు|మార్చండి|పెట్టు|తీసేయ్|తీసేయి|చెయ్|చేయి|బదులు|बदलो|बदल दो|हटाओ|हटा दो|जोड़ो|जोड़ दो|लगाओ|करो|कर दो");
    private static final Pattern NAMES_CODE = Pattern.compile("\\b(?:code|coding|program|script|function|website|web ?page)\\b|కోడ్|ప్రోగ్రామ్|ప్రోగ్రాం|कोड|प्रोग्राम");
    private static final Pattern ABOUT_CODE = Pattern.compile("^(?:what|how|why|where|which|does|is|can|will|explain|run)\\b.*$");
    /** Parts of a program or a page: with code on screen, "increase the font size" is about it, not the phone. */
    private static final Pattern PART = Pattern.compile("\\b(?:buttons?|text|titles?|headings?|headers?|footers?|colou?rs?|background|fonts?|page|functions?|variables?|lines?|loops?|inputs?|boxe?s?|tables?|menus?|icons?|images?|logo|animations?|scores?|players?|levels?|dark (?:mode|theme)|errors?|bugs?|comments?|class|form|links?|columns?|rows?|sound|speed|timer|counter|size)\\b");
    private static final Pattern THE_CODE = Pattern.compile("^(?:please\\s+)?(?:explain|improve|fix|simplify|shorten|rewrite|convert|optimi[sz]e)\\s+(?:it|this|that)\\b.*$|^(?:how|what|why)\\s+(?:does|do|did)\\s+(?:it|this|that|i run|i use|i open|i test)\\b.*$");
    /** Things on the phone that a sentence with an edit word can still mean. */
    private static final Pattern PHONE = Pattern.compile("\\b(?:volume|brightness|alarm|reminder|remind|wi-?fi|bluetooth|torch|flashlight|hotspot|shopping|grocery|my (?:list|notes?|calendar)|phone|ringtone|wallpaper|whatsapp|call|message|sms|contact|screenshot|notifications?)\\b");

    static String tidy(String heard) {
        return heard == null ? "" : heard.toLowerCase(Locale.ROOT).replaceAll("[\u200c\u200d]", "").replaceAll("[?!,;:\u0964]+|\\.(?=\\s|$)", " ").replaceAll("\\s+", " ").trim();
    }

    /** True for a request to write something new. */
    static boolean writes(String heard) {
        String t = tidy(heard);
        if (t.length() < 6 || OTHER_CODE.matcher(t).find()) return false;
        return WRITE_EN.matcher(t).matches() || CODE_VERB.matcher(t).matches() || GIVE_EN.matcher(t).matches() || WRITE_MIX.matcher(t).matches() && !TO_SOMEONE.matcher(t).find()
                || WRITE_IN.matcher(t).matches() && !OTHER_IN.matcher(t).find() && !TO_SOMEONE_IN.matcher(t).find() && !TO_SOMEONE.matcher(t).find();
    }

    /** A quick first look: could this sentence be about code when no code is on screen? */
    static boolean names(String heard) { return NAMES_CODE.matcher(tidy(heard)).find() || writes(heard); }

    /**
     * What the sentence asks. onScreen = code is in front of the owner; recent = code was talked about in the last hour;
     * known = how Jarvis's own commands read it ("open YouTube" stays theirs, also over code).
     */
    static What read(String heard, boolean onScreen, boolean recent, VoiceCommand.Type known) {
        String t = tidy(heard);
        if (t.isEmpty()) return What.NONE;
        boolean has = onScreen || recent;
        if (SHOW.matcher(t).matches()) return What.SHOW;
        if (has) {
            if (COPY.matcher(t).matches() || onScreen && COPY_IT.matcher(t).matches()) return What.COPY;
            if (SHARE.matcher(t).matches() || onScreen && SHARE_IT.matcher(t).matches()) return What.SHARE;
            if (SAVE.matcher(t).matches() || onScreen && SAVE_IT.matcher(t).matches()) return What.SAVE;
            if (UNDO.matcher(t).matches() || onScreen && UNDO_IT.matcher(t).matches()) return What.UNDO;
            if (MORE.matcher(t).matches() || onScreen && MORE_IT.matcher(t).matches()) return What.CONTINUE;
            if (CLOSE.matcher(t).matches() || onScreen && CLOSE_IT.matcher(t).matches()) return What.CLOSE;
        }
        boolean other = OTHER_CODE.matcher(t).find() || OTHER_IN.matcher(t).find();
        // "Write the code in Java instead", "make this program shorter": the code there is, not a new one.
        boolean same = has && t.matches(".*(?:\\b(?:the|this|that|same|existing) (?:same )?(?:code|program|script|page|website|app|game|function)\\b|\\b(?:it|instead)\\b).*");
        if (writes(t) && !same && !(onScreen && t.matches(PLEASE + "(?:write|create|make|build|design)\\s+(?:a|an|one|another|me a)\\s+(?:\\S+\\s+)?function\\b.*"))) return What.WRITE;
        if (!has || other) return What.NONE;
        boolean edits = EDIT.matcher(t).matches() || EDIT_MIX.matcher(t).find();
        boolean names = NAMES_CODE.matcher(t).find();
        if (names && (edits || ABOUT_CODE.matcher(t).matches())) return What.CHANGE;
        if (!onScreen) return What.NONE;
        if (THE_CODE.matcher(t).matches()) return What.CHANGE;
        if (known == VoiceCommand.Type.UNKNOWN) return edits || ActiveSession.worthAnswering(t, false) ? What.CHANGE : What.NONE;
        return edits && PART.matcher(t).find() && !PHONE.matcher(t).find() ? What.CHANGE : What.NONE;
    }
}
