package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which chat is meant by "open the family group chat", "open Sandeep's chat in WhatsApp", "open WhatsApp and open the cricket
 * group", "WhatsApp lo Sandeep chat open chey", "family group kholo". Most of these were read as an app's name ("that
 * application is not installed"), and "open new chat" went looking through every chat for the name "new".
 * Plain Java (ChatWordsTest).
 */
final class ChatWords {
    private ChatWords() { }

    private static final String IN = "(?:in|on|from|inside|of|at|me|mein|main|mai|pe|par|lo|la|lona|loni)";
    private static final String CHAT = "(?:group\\s+chat|group|grp|chats?|chait|conversation|messages|thread|dm)";
    private static final String OPEN = "(?:open(?:\\s+up)?|go\\s+(?:to|into|inside)|get\\s+into|show(?:\\s+me)?|take\\s+me\\s+to|bring\\s+up|find|pull\\s+up)";
    /** Opening, at the end as in Hindi and Telugu; "cheyyatledu" (isn't working) and "terichi pettu" (keep it open) are none of these. */
    private static final String KHOLO = "(?:kholo|khol\\s*do|khol|kholna|kholiye|open(?:\\s+(?:karo|kar\\s*do|kar|karna|kariye|kijiye|ch[ei]+y?y?[iu]?|chey+andi|chese?y+i?|chese?y+andi))?|dikhao|dikha\\s*do"
            + "|ter[au]?vu|ter[au]?vandi|th?ee?yi|th?iyy?[iu]|ch[ou]+pin?chu|ch[ou]+pin?chandi|chup[ei]+)";

    /** "open whatsapp and ..." */
    private static final Pattern APP_FIRST = Pattern.compile("^(?:open|launch|start|go\\s+to)\\s+(?:the\\s+|my\\s+)?whatsapp\\s*(?:and\\s+then|and|then|aur|phir|tar[uv]+ath?a)?\\s+(?=" + OPEN + "\\s)");
    private static final Pattern APP_SEARCH = Pattern.compile("^(?:open|launch|start|go\\s+to)\\s+(?:the\\s+|my\\s+)?whatsapp\\s*(?:and\\s+then|and|then|aur|phir)?\\s+(?:search|look)(?:\\s+(?:for|up))?\\s+(.+)$");
    private static final Pattern VERB_FIRST = Pattern.compile("^" + OPEN + "\\s+(.+)$");
    private static final Pattern VERB_LAST = Pattern.compile("^(.+?)\\s+" + KHOLO + "$");
    /** WhatsApp said before or after the name, with its little word. */
    private static final Pattern APP_AT_START = Pattern.compile("^(?:(?:in|on|inside)\\s+)?whatsapp(?:\\s+" + IN + ")?\\s+"), APP_AT_END = Pattern.compile("\\s+(?:" + IN + "\\s+)?(?:the\\s+|my\\s+)?whatsapp(?:\\s+" + IN + ")?$|\\s+(?:in|on|from)\\s+(?:the\\s+|my\\s+)?whatsapp\\s+(?:chats?|messages)$");
    /** "whatsapp lo", "whatsapp mein": in it, not WhatsApp itself. */
    private static final Pattern INSIDE = Pattern.compile("\\bwhatsapp\\s+(?:lo|la|lona|loni|me|mein|main|mai|pe|par)\\b");
    private static final Pattern CHAT_WITH = Pattern.compile("^(?:the\\s+|my\\s+)?(?:whatsapp\\s+)?(?:chats?|conversation|messages)\\s+(?:with|of|from)\\s+(.+)$");
    private static final Pattern NAMED = Pattern.compile("^(?:(?:the|my|our|me|mere|meri|apna|apni|naa?|maa|mana)\\s+)*(.+?)(?:'s|\\s+s)?(?:\\s+(?:ka|ki|ke|to|tho|th?oh?ti|yokka|wala|wali))?\\s+(?:whatsapp\\s+)?(" + CHAT + ")(?:\\s+(?:ko|ni|nu))?$");
    /** Not a person or a group: places in WhatsApp, a chat pointed at by where it is, other apps. */
    private static final Pattern NOBODY = Pattern.compile("(?:(?:a|an|the|this|that|these|those|my|our|your|his|her|their|new|old|last|latest|recent|first|second|third|fourth|fifth|next|previous|top|bottom|other|another|same|all|any|some|every|one|two|three"
            + "|unread|unseen|archived?|starred|pinned|locked|deleted|blocked|muted|live|video|voice|audio|group|groups|ai|meta|gpt|google|secret|private|public|broadcast|whatsapp|business|telegram|instagram|facebook|messenger|snap|discord|slack|teams|jarvis|kalki|gemini|claude|chatgpt|copilot|perplexity"
            + "|status|statuses|updates?|stories|story|channels?|communit(?:y|ies)|calls?|call log|calling|settings?|camera|scanner|qr|code|linked|devices?|web|profile|photo|picture|payments?|notifications?|messages?|chats?|contacts?|list|page|screen|app|back|home|it|me|you|us|and|to|in|on|ka|ki|ko)(?:\\s+|$))+");

    /** With one of these a name alone is no chat: "open the link in WhatsApp", "whatsapp open karo", "Ravi's profile". */
    private static final Pattern THING = Pattern.compile("'s\\s|\\b(?:links?|pdfs?|files?|docs?|documents?|photos?|pics?|pictures?|images?|videos?|audios?|songs?|locations?|profile|dp|status|story|settings?|numbers?|stickers?|gifs?|polls?|bio|about|from|with|and|then|or|who|what|which|how|where|when"
            + "|open|close|search|send|type|call|read|play|turn|karo|kar|karna|do|kholo|khol|kholna|dikhao|band|chey\\w*|ch[ei]y\\w*|chupinchu|choopinchu|pettu|petu)\\b");
    private static final Pattern LOOK_UP = Pattern.compile("^(?:find|search|look\\s+up)\\s.*"), BY_NAME = Pattern.compile("^(?:the\\s+)?(?:name|contact|person)\\s+(.+)$");
    /** Words of a message, or a wish to write one. */
    private static final Pattern WRITES = Pattern.compile("\\b(?:messages?|msg|text|send|tell|say(?:ing)?|reply|write|type)\\b"), OPENED_FIRST = Pattern.compile("\\bwhatsapp\\s+(?:(?:and|then|aur|phir)\\s+)*" + OPEN + "\\s");

    /** "Message Ravi on WhatsApp are you coming": the app's name ends the person's, and what follows are the words. */
    private static final Pattern WRITE_ON = Pattern.compile("^(?:(?:message|msg|text|tell|ping)|send(?:\\s+an?)?\\s+(?:message|msg|text)\\s+to|send(?=.*\\s(?:message|msg|text)\\s+(?:on|in|via|through|over|using)\\s))\\s+(.{2,40}?)"
            + "(?:\\s+an?\\s+(?:message|msg|text))?\\s+(?:on|in|via|through|over|using)\\s+whatsapp\\s+(?:(?:that|saying|to\\s+say|and\\s+(?:say|(?:tell|ask)\\s+(?:him|her|them)(?:\\s+that)?))\\s+)?(.+)$");
    /** Not the name alone, or not words to send: a second job, a time, "WhatsApp group". */
    private static final Pattern NOT_A_NAME = Pattern.compile(".*\\b(?:to|saying|that|and|about|me|us|when|if)\\b.*");
    private static final Pattern NOT_WORDS = Pattern.compile("(?:and|then|aur|or|groups?|chat|call|status|with|from|at|on|in|after|before|every|when|if|tomorrow|tonight|today|later|now|kal|repu)\\b.*");

    private static VoiceCommand write(String t) {
        Matcher m = WRITE_ON.matcher(t);
        if (!m.matches() || NOT_A_NAME.matcher(m.group(1)).matches() || NOT_WORDS.matcher(m.group(2)).matches()) return null;
        return VoiceCommand.message(m.group(1).trim(), m.group(2).trim().replaceFirst("^to\\s+(?=[a-z])", "please ")); // "tell amma on whatsapp to call me"
    }

    private static String plain(String t) { return t.trim().toLowerCase(Locale.ROOT).replace("whats app", "whatsapp").replace("what's app", "whatsapp").replace("watsapp", "whatsapp").replaceAll("\\s+", " "); }

    /** The words to open (or search for) a chat with WhatsApp named in them; null for anything else ("open WhatsApp settings", "open WhatsApp and message Ravi"). */
    static VoiceCommand command(String text) {
        if (text == null || text.length() > 90) return null;
        String t = plain(text);
        if (!t.contains("whatsapp")) return null;
        t = t.replaceFirst("\\s+please$", "");
        VoiceCommand write = write(t);
        if (write != null) return write;
        Matcher search = APP_SEARCH.matcher(t);
        if (search.matches()) return VoiceCommand.search("whatsapp", search.group(1)); // "open whatsapp and search ravi" asked what to write to Ravi
        Matcher app = APP_FIRST.matcher(t);
        boolean opensFirst = app.find();
        t = opensFirst ? t.substring(app.end()) : APP_AT_START.matcher(t).replaceFirst("");
        Matcher m = VERB_FIRST.matcher(t);
        boolean verbLast = !m.matches();
        if (verbLast) { m = VERB_LAST.matcher(t); if (!m.matches()) return null; }
        String rest = bare(m.group(1)), who = named(rest);
        if (who == null) { // "open sandeep in whatsapp", "find hotel in whatsapp": a name or a word alone
            Matcher name = BY_NAME.matcher(rest);
            if (opensFirst && name.matches()) return withoutWords(person(name.group(1).replaceFirst("'s$", ""))); // "open whatsapp and find the name ravi"
            String word = rest.replaceFirst("'s$", "").replaceFirst("^(?:the\\s+)?(?:words?|name|message)\\s+(?=\\S)", "").replaceFirst("\\s+in$", "");
            if (word.contains("whatsapp") || THING.matcher(word).find() || verbLast && !INSIDE.matcher(plain(text)).find()) return null;
            who = person(word);
            if (who != null && LOOK_UP.matcher(t).matches()) return VoiceCommand.search("whatsapp", who);
        }
        return opensFirst ? withoutWords(who) : who == null ? null : new VoiceCommand(VoiceCommand.Type.OPEN_CHAT, who, "");
    }

    /** "Open WhatsApp and open Ravi's chat" is a message to Ravi that has no words yet, as it always was; {@link #onlyOpens} tells that the chat is all that was asked for. */
    private static VoiceCommand withoutWords(String who) { return who == null ? null : new VoiceCommand(VoiceCommand.Type.SEND_MESSAGE, who, ""); }

    /** "Open WhatsApp and open Ravi's chat": nothing about writing, so Jarvis opens the chat instead of asking what to say to Ravi. */
    static boolean onlyOpens(String heard) {
        String t = heard == null ? "" : plain(heard);
        return OPENED_FIRST.matcher(t).find() && !WRITES.matcher(t).find();
    }

    /**
     * The person or group in "the family group chat" (family group), "Sandeep's chat" (sandeep), "cricket friends group", also
     * with WhatsApp named; null when it isn't a chat of somebody.
     */
    static String named(String said) {
        if (said == null) return null;
        String t = bare(plain(said));
        Matcher m = CHAT_WITH.matcher(t);
        if (m.matches()) return person(m.group(1));
        m = NAMED.matcher(t);
        if (!m.matches()) return null;
        String who = person(m.group(1));
        return who == null ? null : m.group(2).startsWith("g") && !ChatNames.saysGroup(who) ? who + " group" : who;
    }

    /** The name to look for, however it came ("whatsapp lo sandeep", "Sandeep's chat" from the online AI). Null when it names nobody. */
    static String who(String said) {
        String n = named(said);
        return n != null || said == null ? n : person(bare(plain(said)));
    }

    /** Without "whatsapp lo" at the start or "in whatsapp" at the end. */
    private static String bare(String t) { return APP_AT_END.matcher(APP_AT_START.matcher(t).replaceFirst("")).replaceFirst("").trim(); }

    /** A name of one to four words that isn't only words like "new" or "status"; null otherwise. */
    private static String person(String name) {
        String n = name.trim().replaceFirst("^(?:the|my|our)\\s+", "");
        return n.isEmpty() || n.split(" ").length > 4 || n.matches("(?:and|then|aur|phir)\\s.*") || NOBODY.matcher(n).matches() ? null : n;
    }
}
