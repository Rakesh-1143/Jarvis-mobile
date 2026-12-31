package com.growthos.jarvis;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * "Send him a message", "text her back", "whatsapp him I'm late", "call him at 5", "usko bolo main aa raha hoon", "atanki
 * message pettu". With a name all of these are read right. With him, her or them the words to send became "a message", "back" or
 * "on whatsapp", or nothing was understood. So the sentence is read with a name in that place, and the person is put back.
 * Who it is comes when it runs: the person of the open chat, or the one named last ({@link WakeWordService#recentPerson}).
 * Also "ask Ravi where he is": the message says "where are you". Plain Java (HimWordsTest).
 */
final class HimWords {
    private HimWords() { }

    /** Stands in for the person while the sentence is read. */
    private static final String NAME = "ravi";
    /** Somebody without a name. */
    private static final Pattern HIM = Pattern.compile("(?i)him|her|them|he|she|they");

    private static final String START = "^(?:(?:please|can you|could you|will you|would you|i want (?:you )?to|and|then|also|now|just|ok|okay|hey|jarvis|kalki|boss)\\s+)*";
    private static final String A_MESSAGE = "(?:(?:an?|one)\\s+)?(?:(?:quick|short|small|new|whatsapp|text)\\s+)*(?:message|msg|text|whatsapp|line)(?=\\s|$)";
    private static final String ON_WHATSAPP = "(?:\\s+(?:on|in|via|through|over|using)\\s+whatsapp(?=\\s|$))?";
    /** Him, her, them or a name of up to three words; "me", "a" and "the" start none: "send me a message", "write a message". */
    private static final String WORD = "(?!(?:on|in|via|through|over|using|to|and|that|saying|an?)\\b)[a-z']+";
    private static final String SOMEONE = "(him|her|them|(?!(?:him|her|them|me|us|you|it|the|this|that|these|those|one|some|any|new|quick|short)\\s)" + WORD + "(?:\\s+" + WORD + "){0,2}?)";

    /** "Send him a message ...", "drop Ravi a text ...": who, and what comes after. */
    private static final Pattern GIVE = Pattern.compile(START + "(?:send|give|drop|write|leave|shoot)\\s+" + SOMEONE + "\\s+" + A_MESSAGE + ON_WHATSAPP + "(.*)$");
    /** "Text her back ...", "message Ravi back". */
    private static final Pattern BACK = Pattern.compile(START + "(?:message|msg|text|whatsapp|write)\\s+(?:to\\s+)?" + SOMEONE + "\\s+back" + ON_WHATSAPP + "(?=\\s*$|\\s+(?:saying|that|to|asking)\\s)(.*)$");
    /** "Message him", "whatsapp her I'm late", "write to them", "tell him something". */
    private static final Pattern TELL = Pattern.compile(START + "(?:(?:message|msg|text|whatsapp|ping|write(?:\\s+to)?)|(?:tell|say\\s+something\\s+to)(?=\\s+\\S+(?:\\s+something)?$))\\s+(him|her|them)(?:\\s+something(?=$))?" + ON_WHATSAPP + "(.*)$");
    /** "Send a message to Ravi asking if he is coming". */
    private static final Pattern ASKING = Pattern.compile(START + "(?:send\\s+(?:an?\\s+)?(?:whatsapp\\s+)?(?:message|msg|text)\\s+to|message|msg|text|whatsapp)\\s+" + SOMEONE + "\\s+asking\\s+(?:(?:him|her|them)\\s+)?(.+)$");
    /** "Send him hi on WhatsApp"; not "text him I am on WhatsApp", "tell her to call me on WhatsApp". */
    private static final Pattern SEND_ON = Pattern.compile(START + "(?:send|message|msg|text|tell)\\s+(him|her|them)\\s+(?:(?:that|saying)\\s+)?(.+?)(?<!\\b(?:am|is|are|was|be|me|us|you|him|her|them|it|not|online|available|active|free|busy|here|there|call|message|text|add|check|see|come|reply|talk|chat))\\s+(?:on|in|via|through|over|using)\\s+whatsapp$");
    private static final Pattern SMS = Pattern.compile(START + "send\\s+(him|her|them)\\s+(?:an?\\s+)?sms\\b(.*)$"), MAIL = Pattern.compile(START + "send\\s+(him|her|them)\\s+(?:an?\\s+)?e?-?mail\\b(.*)$");
    /** "Call him at 5 pm", "ask her to call me", "video call them", "any message from him". */
    private static final Pattern OTHER = Pattern.compile("^(.*?\\b(?:call|phone|ring|dial|ask|inform|remind|wish|(?:messages?|msgs?|texts?|notifications?|anything)\\s+from)\\s+)(him|her|them)(?=\\s|$)(.*)$");
    private static final Pattern HINDI = Pattern.compile("\\b(?:usko|use|usse|unko|unhe|unhein|isko|ise|inko|inhe)\\b(?=\\s.*\\b(?:message|msg|text|whatsapp|call|phone|photo|location|bol(?:o|na|do|iye)?|bata(?:o|na|do|iye)?|kah(?:o|na|iye)|keh(?:na)?|p[uo]+c?ch+(?:o|na|iye)?|bhej(?:o|na|do|iye)?)\\b)");
    private static final Pattern TELUGU = Pattern.compile("\\b(?:atan(?:a|i)?ki|ayana?ki|aa?meki|aa?miki|vaa?di?ki|vaa?lla?ki)\\b");

    /** What follows is a time or a wish, which the reading of a named message knows, and no words to send yet. */
    private static final Pattern NOT_YET_WORDS = Pattern.compile("(?:saying|that|to|telling|about|regarding|for|and|with|at|on|in|after|before|by|tomorrow|tonight|today|every|daily|when|if|once|kal|repu)\\b.*");
    /** Words nobody means to send. */
    private static final Pattern GIVEN = Pattern.compile("^" + A_MESSAGE), NOT_THE_WORDS = Pattern.compile("^(?:" + A_MESSAGE + "|(?:on|in|via|through)\\s+whatsapp\\b|back\\b|(?:an?\\s+)?(?:sms|e?-?mail)\\b|something$|(?:at|after|in)\\s+(?:\\d|an?\\s|half\\s|one\\s|two\\s|five\\s|ten\\s)|tomorrow\\b|tonight\\b|every\\s|daily\\b)|\\s(?:on|in|via|through)\\s+whatsapp$");

    /** Commands that are for one person. */
    private static final Set<VoiceCommand.Type> FOR_SOMEONE = EnumSet.of(VoiceCommand.Type.SEND_MESSAGE, VoiceCommand.Type.SEND_LATER, VoiceCommand.Type.SMS, VoiceCommand.Type.EMAIL, VoiceCommand.Type.CALL,
            VoiceCommand.Type.WHATSAPP_CALL, VoiceCommand.Type.OPEN_CHAT, VoiceCommand.Type.SHARE_SCREEN, VoiceCommand.Type.SHARE_LINK, VoiceCommand.Type.MESSAGES_FROM);
    /** Of those, the ones that don't look up "him" themselves when they run. */
    private static final Set<VoiceCommand.Type> NEEDS_NAME = EnumSet.of(VoiceCommand.Type.SEND_LATER, VoiceCommand.Type.SMS, VoiceCommand.Type.EMAIL, VoiceCommand.Type.SHARE_SCREEN, VoiceCommand.Type.SHARE_LINK, VoiceCommand.Type.MESSAGES_FROM);

    static boolean is(String who) { return who != null && HIM.matcher(who.trim()).matches(); }

    /** True for a timed message, an SMS, sharing and the like for him, her or them: it needs a name before it runs. */
    static boolean unnamed(VoiceCommand c) { return NEEDS_NAME.contains(c.type) && is(c.target); }

    /** The person a command is about, as said; null when it names nobody. */
    static String person(VoiceCommand c) {
        String who = c.type == VoiceCommand.Type.INFO && (c.target.equals("moto14:num") || c.target.equals("moto14:card")) ? c.message.substring(c.message.indexOf('|') + 1)
                : c.type == VoiceCommand.Type.CONTACT_ADD || FOR_SOMEONE.contains(c.type) ? c.target : c.target.startsWith("save_number:") ? c.target.substring(12) : "";
        return is(who) || !Pattern.matches("\\p{L}.*", who.trim()) ? null : who.trim();
    }

    /**
     * Who "him", "her" and "reply" mean from here on, now that {@code c} runs; null: as before. "Open Priya's chat", "Priya's
     * number", "any message from Priya" name somebody for certain. Other names (a call, a message) count once the contact is
     * found, but in one sentence at once: "call Priya and tell her hi" is never for the person of an earlier sentence.
     */
    static String nowMeant(VoiceCommand c, Iterable<VoiceCommand> then) {
        String who = person(c);
        if (who == null || !FOR_SOMEONE.contains(c.type) || c.type == VoiceCommand.Type.OPEN_CHAT || c.type == VoiceCommand.Type.MESSAGES_FROM) return who;
        for (VoiceCommand v : then) if (v.type == VoiceCommand.Type.REPLY || FOR_SOMEONE.contains(v.type) && is(v.target)) return who;
        return null;
    }

    /** A name of up to three words, no app and no thing. */
    private static final String ONE = "((?!(?:out|my|the|an?|this|that|these|those|it|him|her|them|me|us|some|any|all|more|one|someone|somebody|anyone|for|on|in|whatsapp|google|youtube|instagram|facebook|telegram|contacts?|chrome|maps|settings|weather|news|songs?|videos?|photos?|pictures?|numbers?|address|location|phone)\\b)[a-z]+(?:\\s+(?!(?:in|on|and|then|from|to|for|chat|contact|number|name|profile)\\b)[a-z]+){0,2}?)";
    /** Somebody looked up only to write to or call them: "find Sandeep and tell him hi", "search Priya in whatsapp and call her". 1: who, 2: what to do. */
    private static final Pattern LOOKED_UP = Pattern.compile("(?i)(?:(?:please|can you|hey|ok|okay|jarvis|kalki|just|now)\\s+)*(?:find|search(?:\\s+for)?|look\\s+(?:for|up)|select|choose|pick|open(?=\\s+\\S+(?:\\s+\\S+)?\\s+(?:contact|profile)\\b))\\s+(?:my\\s+(?:friend|brother|sister)\\s+)?" + ONE
            + "(?:(?:'?s)?\\s+(?:chat|contact|number|name|profile))?(?:\\s+(?:in|on|from)\\s+(?:whatsapp|(?:(?:my|the)\\s+)?(?:contacts?|contact\\s+list|phone\\s*book|chats?)))?(?:\\s*,\\s*(?:and\\s+)?(?:then\\s+)?|\\s+and\\s+(?:then\\s+)?|\\s+then\\s+)((?:message|text|msg|whatsapp|tell|send|ask|(?:video\\s+)?call|ring|phone)\\s+(?:him|her)(?:\\s.*)?)");

    /** The words are, or hold, somebody looked up and then written to or called: one job. */
    static boolean looksUp(String t, boolean all) { Matcher m = LOOKED_UP.matcher(t); return all ? m.matches() : m.find(); }

    /** {@code c} for {@code who} (null: nobody is known) where it says him, her or them. */
    static VoiceCommand named(VoiceCommand c, String who) { return who == null || !unnamed(c) ? c : with(c, who, c.message); }

    /** What was meant when {@code c}, the parser's own reading, missed the person or took "a message" for the words. */
    static VoiceCommand fix(String text, VoiceCommand c) {
        if (text == null || text.length() > 300) return c;
        Matcher up = LOOKED_UP.matcher(text);
        if (up.matches()) {
            VoiceCommand v = VoiceCommand.parse(up.group(2));
            if (v.type == VoiceCommand.Type.REPLY) return VoiceCommand.message(up.group(1), v.message);
            if (FOR_SOMEONE.contains(v.type) && is(v.target)) return with(v, up.group(1), v.message);
        }
        boolean lost = c.type == VoiceCommand.Type.UNKNOWN || c.type == VoiceCommand.Type.TYPE || c.type == VoiceCommand.Type.SEND_MESSAGE && (c.target.endsWith(" back") || c.target.contains(" asking"))
                || c.type == VoiceCommand.Type.CALL && Pattern.matches("(?:him|her|them)\\s.+", c.target), wrongWords = c.type == VoiceCommand.Type.REPLY && NOT_THE_WORDS.matcher(c.message).find();
        if (!lost && !wrongWords && c.type != VoiceCommand.Type.SEND_MESSAGE) return c;
        boolean hindi = HindiScript.has(text), telugu = TeluguScript.has(text);
        String t = HeardCleanup.tidy(hindi ? HindiScript.latin(text) : telugu ? TeluguScript.latin(text) : text);
        String[] read = lost || wrongWords ? reading(t, c.type == VoiceCommand.Type.TYPE) : null;
        if (read == null) return asked(t, c);
        VoiceCommand v = VoiceCommand.read(read[1]);
        if (v.type == VoiceCommand.Type.REMINDER && c.type == VoiceCommand.Type.CALL) return with(v, v.target, v.message.replaceFirst("\\b" + read[0] + "\\b", read[2])); // "call him at 5 pm"
        if (!FOR_SOMEONE.contains(v.type) || !v.target.equals(read[0])) return wrongWords && GIVEN.matcher(c.message).find() ? new VoiceCommand(VoiceCommand.Type.UNKNOWN, t) : c; // "send him a message about the leave": the AI writes it
        v = asked(read[1], with(v, read[2], v.message));
        return hindi ? HindiScript.ownWords(text, v) : telugu ? TeluguScript.ownWords(text, v) : v;
    }

    /** {the name it was read with, the sentence, who that is}; null when it isn't about a person that way. */
    private static String[] reading(String t, boolean typed) {
        Matcher m = GIVE.matcher(t);
        if (m.matches()) return forWho(m.group(1), "send %s a message", m.group(2));
        if (typed) return null; // "type hi to him" types it
        m = ASKING.matcher(t);
        if (m.matches()) return forWho(m.group(1), "ask %s " + m.group(2), "");
        m = BACK.matcher(t);
        if (m.matches()) return forWho(m.group(1), "message %s", m.group(2));
        m = SMS.matcher(t);
        if (m.matches()) return forWho(m.group(1), "sms %s" + m.group(2), "");
        m = MAIL.matcher(t);
        if (m.matches()) return forWho(m.group(1), "send an email to %s" + m.group(2), "");
        m = SEND_ON.matcher(t);
        if (m.matches()) return forWho(m.group(1), "message %s saying " + m.group(2), "");
        m = TELL.matcher(t);
        if (m.matches()) return forWho(m.group(1), "message %s", m.group(2));
        m = OTHER.matcher(t);
        if (m.matches()) return new String[]{NAME, m.group(1) + NAME + m.group(3), m.group(2)};
        m = HINDI.matcher(t);
        if (m.find()) return new String[]{NAME, t.substring(0, m.start()) + NAME + " ko" + t.substring(m.end()), "them"};
        m = TELUGU.matcher(t);
        return m.find() ? new String[]{NAME, t.substring(0, m.start()) + NAME + " ki" + t.substring(m.end()), "them"} : null;
    }

    /** {@code sentence} with the person in it, and then the rest: "saying" comes before words that follow at once ("send him a message I'm late"). */
    private static String[] forWho(String who, String sentence, String rest) {
        String name = is(who) ? NAME : who, r = rest.trim();
        if (r.startsWith("asking ")) { sentence = "ask %s"; r = r.substring(7).replaceFirst("^(?:him|her|them)\\s+", ""); }
        else if (!r.isEmpty() && !NOT_YET_WORDS.matcher(r).matches()) r = "saying " + r;
        return new String[]{name, Pattern.replaceFirst(sentence + (r.isEmpty() ? "" : " " + r), "%s", name), who};
    }

    // ---------- "ask Ravi where he is" ----------

    private static final Pattern ASK = Pattern.compile(START + "ask\\s");
    private static final String QUESTION = "((?:where|when|why|who|whom|what(?:\\s+time)?|which(?:\\s+[a-z]+)?|how(?:\\s+(?:much|many|long|old|far|soon|often))?(?:\\s+(?:money|time|days|hours|people))?)\\s+)", THEY = "(he|she|they)";
    /** "Where he is", "what she is doing", "when they will come", "how he feels", "where he went". */
    private static final Pattern TOLD = Pattern.compile("^" + QUESTION + THEY + "(?:(?:'s|'re|\\s+(?:is|are))(\\s.+)?|\\s+(was|were|will|can|could|would|should)(\\s.+)?|\\s+([a-z]+)(\\s.+)?)$");
    /** "Where is he", "is she coming", "did he eat", "what does she want". */
    private static final Pattern STRAIGHT = Pattern.compile("^" + QUESTION + "?(is|are|was|were|will|can|could|would|should|did|does|do|has|have)\\s+" + THEY + "(\\s.+)?$");
    /** What "he" does, as one asks him: "wants" is "want", "went" is "go". */
    private static final Map<String, String> PAST = new HashMap<>(), NOW = new HashMap<>();
    static {
        for (String p : "went go,came come,did do,ate eat,said say,got get,left leave,bought buy,told tell,gave give,saw see,sent send,found find,took take,made make,met meet,paid pay,reached reach,wanted want,needed need,called call,kept keep".split(",")) PAST.put(p.split(" ")[0], p.split(" ")[1]);
        for (String p : "wants want,needs need,likes like,thinks think,goes go,comes come,does do,eats eat,feels feel,gets get,has have,lives live,works work,means mean,plans plan,leaves leave,reaches reach,studies study,want want,need need,like like,think think,feel feel,live live,work work,have have".split(",")) NOW.put(p.split(" ")[0], p.split(" ")[1]);
    }
    private static final Pattern WOMAN = Pattern.compile("\\b(?:amma|mom|mum|mummy|mother|sister|sis|wife|aunt|aunty|auntie|akka|didi|chelli|daughter|grandma|grandmother|girlfriend|her)\\b"),
            MAN = Pattern.compile("\\b(?:dad|daddy|nanna|naanna|papa|father|brother|bro|husband|uncle|bhai|bhaiya|anna|annayya|tammudu|son|grandpa|grandfather|boyfriend|him)\\b");

    /** The message of "ask Ravi where he is" as Ravi should read it. Not when he or she is somebody else ("ask amma where he is"). */
    private static VoiceCommand asked(String t, VoiceCommand c) {
        if (!ASK.matcher(t).find()) return c;
        Matcher m = STRAIGHT.matcher(c.message);
        String words = null, they = "";
        if (m.matches()) { they = m.group(3); words = part(m.group(1)) + you(m.group(2)) + part(m.group(4)); }
        else if ((m = TOLD.matcher(c.message)).matches()) {
            they = m.group(2);
            String verb = m.group(6);
            if (verb == null) words = m.group(1) + you(m.group(4) == null ? "are" : m.group(4)) + part(m.group(4) == null ? m.group(3) : m.group(5));
            else if (PAST.containsKey(verb)) words = m.group(1) + "did you " + PAST.get(verb) + part(m.group(7));
            else if (NOW.containsKey(verb)) words = m.group(1) + "do you " + NOW.get(verb) + part(m.group(7));
        }
        if (words == null || they.equals("he") && WOMAN.matcher(c.target).find() || they.equals("she") && MAN.matcher(c.target).find()) return c;
        return with(c, c.target, words.replaceAll("\\b(?:his|their)\\b", "your"));
    }

    private static String part(String s) { return s == null ? "" : s; }

    /** "Is" and "does" as they go with you. */
    private static String you(String verb) {
        return (verb.equals("is") ? "are" : verb.equals("was") ? "were" : verb.equals("does") ? "do" : verb.equals("has") ? "have" : verb) + " you";
    }

    private static VoiceCommand with(VoiceCommand c, String who, String message) {
        VoiceCommand v = new VoiceCommand(c.type, who, message);
        v.when = c.when;
        v.loose = c.loose;
        v.askBrain = c.askBrain;
        return v;
    }
}
