package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Eighth look at a sentence, for things on the screen said the way the owner says them (found with
 * {@code ScreenVoiceProbeTest}):
 * <ul>
 * <li>Taps by the words on a button: "click where it says continue", "tap the button that says next", "tap on the word
 * hello" tap "continue", "next", "hello"; "click on to settings" taps "settings"; "tab on settings" and "top on
 * settings" are a misheard "tap on".</li>
 * <li>Taps said in Hindi: "settings ko click karo", "click karo settings pe", "us pe click karo" (= tap it), "pehle wale pe
 * click karo" (the first one), "last wala kholo", "upar wala button dabao" (the button at the top), "right wale pe click
 * karo" (the one on the right).</li>
 * <li>What a button looks like stays in the words: "tap the blue button" taps "blue button", not "blue".</li>
 * <li>Typing: "write thank you", "likho hello", "type karo hello" type the words; "type 'see you soon'" types them
 * without the quote marks. "write a poem about rain" and "write to rahul" are not typing.</li>
 * <li>Moving around: "go back once", "pichhe jao", "back button dabao", "band karo ye app", "pichla app kholo",
 * "upar tak scroll karo", "swipe to the left", "open control center", "notification bar kholo".</li>
 * <li>Text: "select everything", "paste it here", "yaha paste karo", "clear the box", "long press karo", "share the post".</li>
 * </ul>
 * Only taps, typing and moving around are made here; a tap on Send, Pay or Delete still asks first where it is run.
 * Pure Java.
 */
final class Reword8 {
    private Reword8() { }

    /** Set while a reworded sentence is read, so a rewording is never reworded again. */
    private static final ThreadLocal<Boolean> BUSY = ThreadLocal.withInitial(() -> false);

    private static final Pattern TAIL = Pattern.compile("\\s+(?:please|pls|na|naa|yaar|jaldi|jarvis|boss|for me)$");
    private static final String KARO = "(?:\\s+(?:karo|kar do|kardo|kar dijiye|kijiye|karna|kar|kar de|karde))?";
    /** "settings pe click karo", "settings ko click karo", "upar wala button dabao", "pehla video chalao". */
    private static final Pattern HINDI_TAP = Pattern.compile("^(.+?)\\s+(?:(?:pe|par|per|ko|ke upar)\\s+)?(?:click|tap|touch|press|select)" + KARO + "$"
            + "|^(.+?)\\s+(?:dabao|daba do|dabaiye|daba de|press karo)$");
    private static final Pattern HINDI_OPEN = Pattern.compile("^(.+?)\\s+(?:(?:pe|par)\\s+)?(?:chalao|chala do|kholo|khol do|open karo|play karo|chalu karo)$");
    /** "click karo settings pe", "tap karo next". */
    private static final Pattern VERB_FIRST = Pattern.compile("^(?:click|tap|press)\\s+(?:karo|kar do|kardo)\\s+(.+?)(?:\\s+(?:pe|par|per))?$");
    /** "tab on settings", "top on settings", "tapp on next": "tap on" misheard. */
    private static final Pattern SLIP = Pattern.compile("^(?:tab|top|tapp|tep|tip|tup|tapped|taps|clik|clic|klik|klick|clicked|clicks)\\s+(?:on|at)\\s+(.+)$");
    private static final String NOUN = "(video|chat|message|post|result|option|link|one|button|item|photo|reel|song|email|mail|story|contact|icon)";
    private static final Pattern PRONOUN = Pattern.compile("(?:us|is|ispe|uspe|isko|usko|ise|use|ye|yeh|isi|usi|iss|uss|is wale|us wale)");
    private static final Pattern HI_ORDINAL = Pattern.compile("^(pehla|pehle|pehli|pahla|pahle|pahli|first|dusra|dusre|dusri|doosra|doosre|doosri|second|teesra|teesre|teesri|tisra|tisre|third|chautha|chauthe|chauthi|fourth)"
            + "(?:\\s+(?:wala|wale|wali|waala|waale|waali))?(?:\\s+" + NOUN + ")?$");
    private static final Pattern HI_LAST = Pattern.compile("^(?:last|aakhri|akhri|aakhiri|akhiri|antim|sabse neeche wala|sabse niche wala)(?:\\s+(?:wala|wale|wali|waala|waale|waali))?(?:\\s+" + NOUN + ")?$");
    private static final Pattern HI_PLACE = Pattern.compile("^(upar|upper|oopar|uppar|top|neeche|niche|nichey|neechay|bottom|left|right|baayen|bayen|daayen|dayen|baaye|daaye)(?:\\s+(?:side|taraf|wala side))?"
            + "(?:\\s+(?:wala|wale|wali|waala|waale|waali))(?:\\s+(button|icon|one|option))?$|^(left|right)\\s+side(?:\\s+(?:wala|wale|wali))?(?:\\s+(button|icon|one|option))?$");
    /** What a tap target says the button reads: "where it says continue", "the button that says next", "the word hello". */
    private static final Pattern SAYS = Pattern.compile("^(?:where it says|where it is written|where it's written|where you see|(?:the\\s+)?(?:button|option|link|text|tab|icon|word|thing|one|item|setting)\\s+"
            + "(?:that says|which says|saying|called|named|that reads|with the text|with the word|written)|(?:the\\s+)?word)\\s+(.+)$");
    private static final Pattern MY_THING = Pattern.compile("^my\\s+(profile(?: picture| photo| pic| icon)?|dp|display picture|avatar|account(?: picture| photo)?|photo|picture)$");
    /** Words that say which button when "button" itself is left out: "the blue button", "the last button", "the second button". */
    private static final Pattern LOOKS = Pattern.compile("(?:blue|green|red|yellow|orange|purple|pink|black|white|grey|gray|golden|big|small|round|last|first|second|third|fourth|fifth)");
    /** "write thank you", "likho hello": typing. Not a writing job for the AI ("write a poem"), nor a person ("write to rahul"). */
    private static final Pattern WRITE = Pattern.compile("^(?:write|likho|likh do|likh de|likh dijiye|type karo|type kar do|type kardo|likh)\\s+(.+)$");
    private static final Pattern NOT_TYPED = Pattern.compile("^(?:a|an|me|us|him|her|them|some|about|down|back|to|on|in|into|up|out|the|this|that|it|for|an?other|something|anything|why|explain|describe|what is|what are|what was|who is|who was|how to|how do|how does|how many|how much)\\b"
            + "|\\b(?:poem|essay|story|letter|email|e-mail|mail|application|program|code|song|lyrics|summary|caption|review|paragraph|article|speech|script|function|resume|cv|note|notes|report|blog|tweet|post)s?\\b");
    /** "write hello to rahul" is a message for Rahul, not typing. */
    private static final Pattern TO_SOMEONE = Pattern.compile("\\s(?:to|for)\\s+\\S+(?:\\s+\\S+)?$");
    /** "likho mera naam": the owner's own detail, said in Hindi ("my name"), so the remembered one is typed. */
    private static final Pattern MINE_HI = Pattern.compile("^(?:mera|meri|mere)\\s+(naam|name|email|e-mail|email id|number|phone number|mobile number|address|pata|pin ?code)$");
    /** "here", "yaha" after the owner's detail: "write my name here" is the name, not "my name here". */
    private static final Pattern MINE_HERE = Pattern.compile("\\s+(?:here|over here|in the box|in this box|in the field|in this field|yaha|yahan|yahaan|idhar|isme|is mein|box mein|box me)$");
    /** Two details at once ("my name and number"): never typed as words, and not one detail either. */
    private static final Pattern MINE_TWO = Pattern.compile("^((?:my|mera|meri|mere)\\s+\\S+(?:\\s+\\S+)?)\\s+(?:and|aur|or|&)\\s+.*");
    /** A question for the AI that ends in a tap word: "should i tap", "what button do i press", "where do i click". Not a tap. */
    private static final Pattern ASKING = Pattern.compile("^(?:what|which|where|how|why|when|who|whom|whose|kya|kaise|kaisa|kahan|kaha|kidhar|kaun|kaunsa|konsa|kyun|kyu|kab|kis|kisko|kisse)\\s(?!it\\s+says).*"
            + "|^(?:should|shall|can|could|do|does|did|will|would|may|must)\\s+(?:i|we|you)\\b.*|.*\\s(?:i|we|karu|karun|karoon|kare|karein|karen)$");
    private static final Pattern QUOTED = Pattern.compile("^[\"'‘’“”](.+)[\"'‘’“”]$");
    private static final Pattern HERE = Pattern.compile("(?:yaha|yahan|yahaan|idhar|here|isme|is mein|is app mein|is app me)");
    private static final Pattern KARO_START = Pattern.compile("^(?:karo|kar do|kardo|kijiye|kar)\\s+");

    private static final Pattern BACK = Pattern.compile("^go back(?: once| one step| one page| a step| one time| one screen| a page| by one)$|^(?:pichhe|piche|peechhe|pichhey|peeche|peechay|pichhay|pichay)\\s+(?:jao|chalo|jaao|ja|chale jao|le jao)$"
            + "|^back(?:\\s+(?:button|key))?\\s+(?:dabao|daba do|press karo|pe click karo|pe tap karo|karo)$");
    private static final Pattern CLOSE = Pattern.compile("^(?:band karo|band kar do|close karo|close kar do)\\s+(?:ye|yeh|is|this)\\s+app$");
    private static final Pattern RECENT = Pattern.compile("^(?:show|open)\\s+(?:me\\s+)?(?:the\\s+|my\\s+)?(?:recent apps|recents|recent screens|recent tasks|app switcher)$");
    private static final Pattern LAST_APP = Pattern.compile("^(?:pichla|pichhla|pichle|pichhle|purana|previous|last)\\s+app\\s+(?:kholo|khol do|pe jao|par jao|open karo|me jao|mein jao)$");
    private static final Pattern EDGE = Pattern.compile("^(?:(upar|oopar|uppar|top)|(neeche|niche|nichey|bottom|end))\\s+(?:tak|takk)\\s+(?:scroll|jao|le jao|chalo|swipe)(?:\\s+(?:karo|kar do|kardo))?$");
    private static final Pattern QUICK = Pattern.compile("^(?:open|show|pull down|bring down)\\s+(?:me\\s+)?(?:the\\s+)?(?:control cent(?:er|re)|quick settings (?:panel|menu|tiles|bar)|quick panel|quick toggles)$"
            + "|^(?:control cent(?:er|re)|quick settings|quick panel)\\s+(?:kholo|khol do|dikhao|open karo)$");
    private static final Pattern NOTIF_BAR = Pattern.compile("^(?:notification|notifications)\\s+(?:bar|panel|shade|tray)\\s+(?:kholo|khol do|dikhao|open karo|neeche karo|kheecho)$");
    private static final Pattern SELECT_ALL = Pattern.compile("^select\\s+(?:everything|the text|the whole text|all of it|the entire text|whole text|pura text|poora text|sab kuch|sabkuch)$");
    private static final Pattern PASTE = Pattern.compile("^paste\\s+(?:it\\s+|this\\s+|that\\s+|the text\\s+)?(?:here|over here|there|right here)$|^(?:yaha|yahan|yahaan|idhar)\\s+paste\\s+(?:karo|kar do|kardo)$");
    private static final Pattern CLEAR = Pattern.compile("^(?:clear|empty|erase)\\s+(?:the\\s+|this\\s+)?(?:box|field|text box|text field|typing box|input)$|^(?:clear|erase)\\s+(?:all\\s+|all the\\s+|this\\s+|the whole\\s+|the typed\\s+)text$");
    private static final Pattern SHARE = Pattern.compile("^share\\s+(?:the|that)\\s+(?:post|video|reel|photo|picture|pic|link|page|story|song|article)$");
    private static final Pattern CHAT_WITH = Pattern.compile("^(?:open|go to|show(?: me)?|take me to)\\s+the\\s+(?:chat|conversation)\\s+with\\s+(.+)$");
    private static final Pattern OPEN_LAST = Pattern.compile("^(?:open|go to|show)\\s+(?:the\\s+)?(?:last|bottom|aakhri)\\s+(chat|message|conversation|video|post|photo|picture|result|link|reel|story|song|item|one)$");

    /** What {@link VoiceCommand#parse} made of {@code text} ({@code c}), made better when a wording above was read wrongly. */
    static VoiceCommand fix(String text, VoiceCommand c) {
        if (c == null || text == null || BUSY.get()) return c;
        String t = VoicePatterns.stripRepeated(VoicePatterns.WAKE_START.matcher(HeardCleanup.tidy(text)).replaceFirst(""), VoiceCommand.POLITE_START);
        t = TAIL.matcher(t).replaceFirst("").trim();
        if (t.isEmpty()) return c;
        BUSY.set(true);
        try {
            VoiceCommand v = better(t, c);
            return v == null ? c : v;
        } finally {
            BUSY.set(false);
        }
    }

    private static VoiceCommand better(String t, VoiceCommand c) {
        VoiceCommand.Type type = c.type;
        switch (type) {
            case UNKNOWN: case TAP: case OPEN_APP: case TYPE: case TYPE_IN: case SEARCH: case SCREEN_CMD: case MEDIA: case PLAY_ITEM:
                break;
            default:
                return null;
        }
        VoiceCommand moved = moving(t, type);
        if (moved != null) return moved;
        Matcher m;
        if (type == VoiceCommand.Type.SCREEN_CMD) {
            // "swipe to the left" read as scroll until "left" shows up; "long press karo" as a long press on "karo".
            if (c.target.matches("find:(?:left|right)")) return as("swipe " + c.target.substring(5), VoiceCommand.Type.SCREEN_CMD);
            if (c.target.matches("find:(?:next|previous) (?:photo|picture|pic|image|slide)")) return as(c.target.substring(5), null);
            if (c.target.matches("long:(?:karo|kar do|kardo|kar)")) return new VoiceCommand(VoiceCommand.Type.SCREEN_CMD, "long:");
            return null;
        }
        if (type == VoiceCommand.Type.TYPE || type == VoiceCommand.Type.TYPE_IN) {
            if ((m = QUOTED.matcher(c.message.trim())).matches()) return new VoiceCommand(type, c.target, m.group(1).trim());
            String own = type == VoiceCommand.Type.TYPE ? mine(c.message) : null;
            if (own != null && !own.equals(c.message.trim())) return new VoiceCommand(type, c.target, own); // "type my name here": the name, not "my name here"
            if (type == VoiceCommand.Type.TYPE && KARO_START.matcher(c.message).find() && t.startsWith("type ")) return typed(KARO_START.matcher(c.message).replaceFirst(""));
            return null;
        }
        if (type == VoiceCommand.Type.SEARCH) {
            String target = c.target.trim().replaceFirst("\\s+(?:then|and|and then)$", "");
            String words = c.message;
            if (HERE.matcher(target).matches() && KARO_START.matcher(words).find() || target.isEmpty() && KARO_START.matcher(words).find()) {
                target = "";
                words = KARO_START.matcher(words).replaceFirst("");
            }
            return target.equals(c.target.trim()) && words.equals(c.message) ? null : VoiceCommand.search(target, words.trim());
        }
        if (type == VoiceCommand.Type.UNKNOWN) {
            if ((m = SLIP.matcher(t)).matches() && !(t.matches("(?:top|tip|tup)\\s.*") && m.group(1).matches("(?:the|of|a|an|my|your|this|that)\\s.*")) && !ASKING.matcher(m.group(1)).matches()) return tapLike("tap on " + m.group(1)); // "top on the list" is no tap
            if ((m = WRITE.matcher(t)).matches() && mine(m.group(1)) != null) return typed(m.group(1)); // "write my email": the remembered one
            if (m.matches() && two(m.group(1))) return null;
            if (m.matches() && !NOT_TYPED.matcher(m.group(1)).find() && !TO_SOMEONE.matcher(m.group(1)).find() && m.group(1).split(" ").length <= 12) return typed(m.group(1));
        }
        if ((m = VERB_FIRST.matcher(t)).matches()) return target(m.group(1), true, c);
        if ((m = HINDI_TAP.matcher(t)).matches()) return target(m.group(1) != null ? m.group(1) : m.group(2), true, c);
        if ((m = HINDI_OPEN.matcher(t)).matches()) {
            VoiceCommand v = target(m.group(1), false, c);
            if (v != null) return v;
        }
        if ((m = OPEN_LAST.matcher(t)).matches() && type != VoiceCommand.Type.PLAY_ITEM) return VoiceCommand.tap("last " + m.group(1));
        if (type == VoiceCommand.Type.TAP) return cleanTap(t, c);
        return null;
    }

    /** Going back, home, between apps, to the top, and the shade: said in ways the earlier looks missed. */
    private static VoiceCommand moving(String t, VoiceCommand.Type type) {
        Matcher m;
        if (BACK.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.BACK, "");
        if (CLOSE.matcher(t).matches()) return as("close this app", VoiceCommand.Type.CLOSE_APP);
        if (RECENT.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.RECENTS, "");
        if (LAST_APP.matcher(t).matches()) return as("switch to the previous app", null);
        if ((m = EDGE.matcher(t)).matches()) return as(m.group(1) != null ? "scroll to the top" : "scroll to the bottom", VoiceCommand.Type.SCREEN_CMD);
        if (QUICK.matcher(t).matches()) return as("open quick settings", null);
        if (NOTIF_BAR.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.NOTIFICATIONS, "");
        if (SELECT_ALL.matcher(t).matches()) return as("select all", null);
        if (PASTE.matcher(t).matches()) return as("paste", null);
        if (CLEAR.matcher(t).matches()) return as("clear the text", null);
        if (SHARE.matcher(t).matches()) return as("share this", VoiceCommand.Type.TAP);
        if ((m = CHAT_WITH.matcher(t)).matches() && type != VoiceCommand.Type.SEND_MESSAGE) return as("open chat with " + m.group(1), null);
        return null;
    }

    /**
     * A tap on the thing said in Hindi: "us" (it), "pehla wala" (the first one), "last wala" (the last one), "upar wala
     * button" (the button at the top), or the words themselves. {@code tap} = said with click/tap/dabao, so plain
     * words are a tap too ("settings ko click karo"); with kholo/chalao only a place or position is ("youtube kholo" opens YouTube).
     */
    private static VoiceCommand target(String raw, boolean tap, VoiceCommand c) {
        String w = raw.trim().replaceFirst("^(?:the|on|on the)\\s+", "").replaceFirst("\\s+(?:pe|par|per|ko)$", "").trim();
        if (w.isEmpty()) return null;
        if (PRONOUN.matcher(w).matches()) return tap ? VoiceCommand.tap("it") : null;
        Matcher m;
        if ((m = HI_ORDINAL.matcher(w)).matches()) {
            String n = m.group(2) == null ? "one" : m.group(2);
            String o = m.group(1);
            String ord = o.matches("pe.*|pa.*|first") ? "first" : o.matches("du.*|doo.*|second") ? "second" : o.matches("te.*|ti.*|third") ? "third" : "fourth";
            return tapLike("tap the " + ord + " " + n);
        }
        if ((m = HI_LAST.matcher(w)).matches()) return VoiceCommand.tap("last " + (m.group(1) == null ? "one" : m.group(1)));
        if ((m = HI_PLACE.matcher(w)).matches()) {
            String p = m.group(1) != null ? m.group(1) : m.group(3);
            String n = m.group(2) != null ? m.group(2) : m.group(4) != null ? m.group(4) : "one";
            String where = p.matches("up.*|oo.*|top") ? "at the top" : p.matches("ne.*|ni.*|bottom") ? "at the bottom" : p.matches("left|ba.*") ? "on the left" : "on the right";
            return VoiceCommand.tap(n + " " + where);
        }
        if (!tap) return null;
        if (c.type != VoiceCommand.Type.UNKNOWN && c.type != VoiceCommand.Type.TAP) return null;
        if ((m = SAYS.matcher(w)).matches()) w = m.group(1).trim(); // "where it says continue, click"
        else if (ASKING.matcher(w).matches()) return null; // "where do i click": a question for the AI
        String words = w.replaceFirst("\\s+(?:button|icon|wala|wale|wali|option)$", "").trim();
        if (words.isEmpty() || words.split(" ").length > 5 || words.matches("(?:call|message|whatsapp|video call|it|this|that)")) return null;
        if (c.type == VoiceCommand.Type.TAP && c.target.trim().equals(words)) return null;
        VoiceCommand v = tapLike("tap " + words);
        return v != null ? v : VoiceCommand.tap(words);
    }

    /** The TAP's words without what only points at them: "where it says", "on to", "my"; and "button" kept after a colour or a place in a row. */
    private static VoiceCommand cleanTap(String t, VoiceCommand c) {
        String w = c.target.trim();
        String was = w;
        Matcher m;
        w = w.replaceFirst("^(?:to|onto|on to)\\s+", "");
        if ((m = SAYS.matcher(w)).matches()) w = m.group(1).trim();
        if ((m = MY_THING.matcher(w)).matches()) w = m.group(1);
        if (w.matches("(?:bottom|lower)\\s+(?:one|button|icon)")) w = w.replaceFirst("^\\S+\\s+", "") + " at the bottom";
        else if (w.matches("bottom|lower") && (m = Pattern.compile("\\b(?:bottom|lower)\\s+(button|icon)\\b").matcher(t)).find()) w = m.group(1) + " at the bottom"; // "tap the bottom button"
        if (LOOKS.matcher(w).matches() && t.matches(".*\\b" + Pattern.quote(w) + "\\s+button\\b.*")) w = w + " button";
        if (w.equals("is") || w.equals("us")) w = "it";
        return w.isEmpty() || w.equals(was) ? null : VoiceCommand.tap(w);
    }

    /** The sentence said the usual way, read again; kept only when it is the kind of command expected (any when {@code want} is null). */
    private static VoiceCommand as(String said, VoiceCommand.Type want) {
        VoiceCommand v = VoiceCommand.parse(said);
        if (v.type == VoiceCommand.Type.UNKNOWN || want != null && v.type != want) return null;
        return v;
    }

    /** A tap (or the n-th item) read from the usual words, or null. */
    private static VoiceCommand tapLike(String said) {
        VoiceCommand v = VoiceCommand.parse(said);
        return v.type == VoiceCommand.Type.TAP || v.type == VoiceCommand.Type.PLAY_ITEM ? v : null;
    }

    private static VoiceCommand typed(String words) {
        String w = words.trim();
        Matcher m = QUOTED.matcher(w);
        if (m.matches()) w = m.group(1).trim();
        String own = mine(w);
        if (own != null) w = own;
        else if (MINE_HI.matcher(MINE_HERE.matcher(w).replaceFirst("")).matches() || two(w)) return null; // "mera pin code": nothing remembered can be typed for it
        return w.isEmpty() ? null : new VoiceCommand(VoiceCommand.Type.TYPE, "", w);
    }

    /** "my name and number": two of the owner's details. Not "my mom and dad are coming", which is just words to type. */
    static boolean two(String words) {
        Matcher m = MINE_TWO.matcher(words == null ? "" : words.trim());
        if (!m.matches()) return false;
        String first = m.group(1);
        return mine(first) != null || mine(first.replaceFirst("\\s+\\S+$", "")) != null;
    }

    /**
     * The owner's own detail as typing expects it ("my name", "my email"), said in English or Hindi and maybe with
     * "here" after it, so the remembered one is typed (see EverydayJobs.mine); null for any other words.
     */
    static String mine(String words) {
        if (words == null) return null;
        String w = MINE_HERE.matcher(words.trim()).replaceFirst("");
        Matcher m = MINE_HI.matcher(w);
        if (m.matches()) w = "my " + m.group(1).replace("naam", "name").replace("pata", "address");
        return Memory.isDetail(w) ? w : null;
    }
}
