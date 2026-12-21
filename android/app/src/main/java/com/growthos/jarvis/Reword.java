package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Everyday wordings the parser missed (found by running some 900 English, Hinglish and Tenglish commands through it),
 * said again in words it already knows: "2 minute ka timer" → "set a timer for 2 minutes", "ask mom what's for dinner"
 * → a message, "turn on the ringer" → "ringer on". {@link #unknown} is only tried when nothing understood the sentence,
 * so nothing that already worked changes; {@link #wrong} fixes a few sentences that were understood wrongly
 * ("kesariya search karo youtube pe" searched for "karo youtube pe"). Pure Java, unit-tested.
 */
final class Reword {
    private Reword() { }

    /** Who a message is for: one or two words, never Jarvis, another assistant or "me/him/her". */
    private static final String WHO = "((?!(?:google|jarvis|kalki|gemini|chatgpt|chat|gpt|alexa|siri|claude|cloud|meta|perplexity|copilot|grok|deepseek|bard|ai|me|him|her|them|us|you|the|my|a|an)\\b)[a-z]+(?:\\s+(?!(?:what|whats|what's|where|wheres|where's|when|why|how|who|which|whether|if|is|are|do|does|did|can|will|could|would|should|that|to)\\b)[a-z]+)?)";
    private static final String DO = "(?:\\s+(?:karo|kar do|kardo|kar dena|lagao|laga do|laga dena|set karo|set kar do|chalu karo|start karo|lagana hai|please))?";
    private static final String MINS = "(?:minute|minutes|min|mins|minat)";

    private static final String[][] UNKNOWN = {
            // timers said the Hindi way without a verb: "2 minute ka timer", "aadha ghanta ka timer", "do minute ka timer"
            {"^(\\d{1,3})\\s+" + MINS + "\\s+(?:ka|ki|ke|ke\\s+liye)\\s+timer" + DO + "$", "set a timer for $1 minutes"},
            {"^(\\d{1,3})\\s+(?:second|seconds|sec|secs|sekand)\\s+(?:ka|ki|ke)\\s+timer" + DO + "$", "set a timer for $1 seconds"},
            {"^do\\s+" + MINS + "\\s+(?:ka|ki|ke)\\s+timer" + DO + "$", "set a timer for 2 minutes"},
            {"^(?:aadha|aadhe|adha|adhe|half)\\s+(?:ghanta|ghante|ganta|gante|hour)\\s+(?:ka|ki|ke)\\s+timer" + DO + "$", "set a timer for 30 minutes"},
            // dates, names, the screen, the weather in Hindi
            {"^aaj\\s+ki\\s+(?:date|tareekh|tarikh|taareekh|tarik)(?:\\s+(?:kya\\s+hai|kya\\s+he|batao|bata\\s+do|kya))?$", "what's the date"},
            {"^(?:mera|mera\\s+kya)\\s+naam\\s+(?:kya\\s+)?(?:hai|he)$", "what is my name"},
            {"^(?:screen|screen\\s+par|screen\\s+pe|screen\\s+mein)\\s+(?:pe\\s+|par\\s+)?kya\\s+(?:likha\\s+)?(?:hai|he)$", "read the screen"},
            {"^(?:bahar\\s+|aaj\\s+)?(?:kitni|kitna)\\s+(?:garmi|thand|thandi|sardi)\\s+(?:hai|he|ho\\s+rahi\\s+hai)$", "what's the temperature outside"},
            // songs: "agla wala gaana", "pichla wala gaana"
            {"^(?:agla|agle|next)\\s+(?:wala|vala|waala)\\s+(?:gaana|gana|song|gaane)$", "next song"},
            {"^(?:pichla|pichle|previous)\\s+(?:wala|vala|waala)\\s+(?:gaana|gana|song|gaane)$", "previous song"},
            // rides and the way home: "uber bulao", "ghar jaane ka rasta"
            {"^(uber|ola|rapido)\\s+(?:bulao|bula\\s+do|mangao|mangwao|bulana\\s+hai)$", "book an $1"},
            {"^(.+?)\\s+(?:jaane|jane)\\s+ka\\s+(?:rasta|raasta)(?:\\s+(?:dikhao|batao|bata\\s+do|dikha\\s+do))?$", "$1 ka rasta dikhao"},
            {"^(.+?)\\s+ka\\s+(?:rasta|raasta)$", "$1 ka rasta dikhao"},
            // reminders said with "yaad dilao" first: "yaad dilao 10 minute baad paani peena hai"
            {"^yaad\\s+(?:dilao|dilana|dila\\s+do|dila\\s+dena)\\s+(\\d{1,3}\\s+(?:minute|minutes|min|ghante|ghanta|hour|hours)\\s+(?:baad|mein|me))\\s+(?:ki\\s+)?(.+)$", "$1 yaad dilao ki $2"},
            {"^yaad\\s+(?:dilao|dilana|dila\\s+do|dila\\s+dena)\\s+ki\\s+(.+?)\\s+(\\d{1,3}\\s+(?:minute|minutes|min|ghante|ghanta|hour|hours)\\s+(?:baad|mein|me))$", "$2 yaad dilao ki $1"},
            {"^kal\\s+subah\\s+yaad\\s+(?:dilana|dilao|dila\\s+dena|dila\\s+do)\\s+(?:ki\\s+)?(.+)$", "remind me tomorrow morning to $1"},
            {"^kal\\s+(?:shaam|sham)\\s+yaad\\s+(?:dilana|dilao|dila\\s+dena|dila\\s+do)\\s+(?:ki\\s+)?(.+)$", "remind me tomorrow evening to $1"},
            {"^kal\\s+raat\\s+yaad\\s+(?:dilana|dilao|dila\\s+dena|dila\\s+do)\\s+(?:ki\\s+)?(.+)$", "remind me tomorrow night to $1"},
            // Telugu: "anna ki call kalupu" (connect a call), "repu 6 gantalaki alarm pettu", "ravi ki message cheyyi hello ani"
            {"^([a-z]+(?:\\s+[a-z]+)?)\\s+(?:ki|ku|tho)\\s+(?:call|phone)\\s+(?:kalupu|kalapu|kalpu|kalipi\\s+pettu|kalupandi)$", "call $1"},
            {"^(.*?)\\b(\\d{1,2}(?:[:.]\\d{2})?)\\s+(?:gantalaki|gantaki|gantalaku|gantalu|gantala|ganta)\\s+(.+)$", "$1$2 ki $3"},
            {"^([a-z]+(?:\\s+[a-z]+)?)\\s+(?:ki|ku)\\s+(?:message|msg|whatsapp)\\s+(?:cheyyi|cheyi|chey|pampu|pampandi)\\s+(.+?)\\s+ani$", "message $1 saying $2"},
            {"^([a-z]+(?:\\s+[a-z]+)?)\\s+(?:ki|ku)\\s+(.+?)\\s+ani\\s+(?:message|msg|whatsapp)\\s+(?:cheyyi|cheyi|chey|pampu|pampandi)$", "message $1 saying $2"},
            // "brightness thodi kam karo", "volume zara badhao": the softening word changes nothing
            {"^(brightness|volume|awaaz|aawaz|sound)\\s+(?:thoda|thodi|zara|jara|konchem|kuch)\\s+(.+)$", "$1 $2"},
            // messages: "ask mom what's for dinner", "inform ravi that the meeting is cancelled"
            {"^ask\\s+" + WHO + "\\s+((?:what|whats|what's|where|wheres|where's|when|why|how|who|which|is|are|do|does|did|can|will|could|would|should)\\b.+)$", "message $1 saying $2"},
            {"^inform\\s+" + WHO + "\\s+that\\s+(.+)$", "message $1 saying $2"},
            {"^send\\s+([a-z]+(?:\\s+[a-z]+)?)\\s+an?\\s+(?:whatsapp|whats app)\\s+(?:saying|that says|that)\\s+(.+)$", "message $1 saying $2"},
            {"^(?:whatsapp|whats app)\\s+(?:message|msg|text)\\s+(?:to\\s+)?([a-z]+(?:\\s+[a-z]+)?)$", "send a message to $1"},
            // phone and screen: "turn on the ringer", "lower the brightness to 30", "like the video", "check whatsapp", "send"
            {"^(?:turn|switch)\\s+on\\s+(?:the\\s+)?(?:ringer|ringtone|ring)$|^(?:ringer|ringtone)\\s+(?:back\\s+)?on$", "ringer on"},
            {"^(?:turn|switch)\\s+(on|off)\\s+(?:the\\s+)?(?:torture|torch\\s+light)$", "turn $1 the torch"},
            {"^(?:lower|reduce|decrease|increase|raise|turn\\s+up|turn\\s+down|change|put|bring)\\s+(?:the\\s+|my\\s+)?(?:screen\\s+)?brightness\\s+(?:to|at)\\s+(\\d{1,3})(?:\\s*(?:percent|%))?$", "set brightness to $1"},
            {"^(?:lower|reduce|decrease|increase|raise|turn\\s+up|turn\\s+down|change|put|bring)\\s+(?:the\\s+|my\\s+)?volume\\s+(?:to|at)\\s+(\\d{1,3})(?:\\s*(?:percent|%))?$", "set volume to $1"},
            {"^(?:like|hit\\s+like\\s+on)\\s+(?:the|this|that)\\s+(?:video|song|post|reel|photo|picture|short)$", "tap like"},
            {"^(?:check|see|show)\\s+(?:my\\s+)?(whatsapp|instagram|insta|facebook|telegram|snapchat|twitter|linkedin)$", "open $1"},
            {"^erase\\s+(?:everything|all|it\\s+all|all\\s+the\\s+text)$", "clear the text"},
            {"^youtube\\s+((?:[a-z0-9']+\\s+){1,5}(?:videos?|songs?|trailer|trailers|vlogs?|tutorials?|recipes?|comedy|news|shorts))$", "search $1 on youtube"},
            {"^how\\s+many\\s+(dollars|rupees|euros|pounds|dirhams|yen)\\s+(?:is|are|in|for)\\s+(\\d[\\d,.]*)\\s+(dollars|rupees|euros|pounds|dirhams|yen|rs)$", "convert $2 $3 to $1"},
            {"^(volume|brightness)\\s+(up|down)\\s+(?:a\\s+little(?:\\s+bit)?|a\\s+bit|slightly|a\\s+lot|a\\s+little\\s+more|more)$", "$1 $2"},
            {"^(?:increase|raise|turn\\s+up)\\s+(?:the\\s+)?volume\\s+(?:a\\s+lot|by\\s+\\d{1,2}(?:\\s+steps?)?)$|^volume\\s+up\\s+by\\s+\\d{1,2}$", "volume up"},
            {"^(?:decrease|reduce|lower|turn\\s+down)\\s+(?:the\\s+)?volume\\s+(?:a\\s+lot|by\\s+\\d{1,2}(?:\\s+steps?)?)$|^volume\\s+down\\s+by\\s+\\d{1,2}$", "volume down"},
            {"^(?:turn|switch)\\s+(on|off)\\s+(?:the\\s+|my\\s+)?(?:internet|net|mobile\\s+internet)$|^(?:internet|mobile\\s+internet)\\s+(on|off)$", "turn $1$2 mobile data"},
            {"^power\\s+off(?:\\s+(?:the|my)\\s+phone)?$|^shut\\s+down\\s+(?:the\\s+|my\\s+)?phone$", "switch off the phone"},
            {"^(?:set\\s+)?(?:an?\\s+)?alarm\\s+(?:for\\s+|at\\s+)?([1-9]|1[0-2])([0-5]\\d)(\\s*(?:am|pm))?$", "set an alarm for $1:$2$3"},
            {"^find\\s+me\\s+(?:a\\s+|an\\s+|some\\s+)?(?:good\\s+|nice\\s+|best\\s+|cheap\\s+)?(restaurant|hotel|cafe|coffee shop|hospital|pharmacy|atm|petrol pump|gas station|salon|gym|park|mall|dhaba)s?(?:\\s+nearby|\\s+near\\s+me)?$", "find $1 near me"},
            // more Hindi: "ravi ko ek call lagao", "ravi se pucho kab aa raha hai", "alarm 6 baje ka", "kitna baja", "pizza mangwao"
            {"^([a-z]+(?:\\s+[a-z]+)?)\\s+ko\\s+ek\\s+((?:call|phone|message|msg|video call)\\s+.+)$", "$1 ko $2"},
            {"^" + WHO + "\\s+se\\s+(?:pucho|poocho|puchho|puchiye|puch\\s+lo|pooch\\s+lo|puchna)\\s+(?:ki\\s+)?(.+)$", "message $1 saying $2"},
            {"^alarm\\s+(\\d{1,2}(?:[:.]\\d{2})?)\\s+baje\\s+(?:ka|ki|wala)$", "$1 baje ka alarm laga do"},
            {"^(repu|ivala|eroju|udayam|sayantram|repu\\s+udayam)\\s+(\\d{1,2}(?:[:.]\\d{2})?)\\s+ki\\s+alarm$", "$1 $2 ki alarm pettu"},
            {"^(?:kitna|kitne)\\s+(?:baja|baje)(?:\\s+(?:hai|hain|he))?$", "what time is it"},
            {"^(?:baarish|barish)\\s+(?:hogi|aayegi|ayegi)\\s+(?:kya\\s+)?kal(?:\\s+kya)?$|^kal\\s+(?:baarish|barish)\\s+(?:hogi|aayegi|ayegi)(?:\\s+kya)?$", "will it rain tomorrow"},
            {"^(.+?)\\s+(?:mangwao|mangwa\\s+do|mangva\\s+do|mangvao|mangwana\\s+hai)$", "$1 mangao"},
            {"^(?:mera|aaj\\s+ka|mera\\s+aaj\\s+ka)\\s+din\\s+kaisa\\s+(?:hai|rahega|he)$|^aaj\\s+(?:mere|mera)\\s+kya\\s+(?:kaam|plan|schedule)\\s+(?:hain|hai|he)$", "what's my day look like"},
            {"^(?:calendar|schedule)\\s+(?:dikhao|kholo|batao|dikha\\s+do|chupinchu)$", "show my calendar"},
            // more Telugu: "volume taggiinchu", "sound peddadi cheyyi", "photo teeyandi", "home screen ki vellu", "eroju date enti"
            {"^(?:volume|sound|saundu)\\s+(?:taggiinchu|tagginchu|taggincu|thaggiinchu|taggu|thaggu|takkuva\\s+cheyyi|takkuva\\s+cheyi)$", "volume down"},
            {"^(?:volume|sound|saundu)\\s+(?:peddadi|pedda|ekkuva)\\s+(?:cheyyi|cheyi|chey)$", "volume up"},
            {"^(?:photo|foto|pic)\\s+(?:teeyandi|tiyyandi|teeyyi|tiyyi|teeyu)$", "take a photo"},
            {"^home\\s+(?:screen\\s+)?(?:ki|ku)\\s+(?:vellu|vello|vellandi|velli)$", "go home"},
            {"^(?:ee\\s*roju|eroju|eeroju|ivala|ivvala|ivaala)\\s+(?:date|tedi|tareeku|tariku)\\s+(?:enti|entha|emiti|enta)$", "what's the date"},
            {"^(?:ivala\\s+|eroju\\s+|ee\\s+roju\\s+)?(?:vaanalu|vaana|varsham)\\s+(?:padathaya|padutunda|padthunda|padtunda|vastunda|vasthunda|padutundaa)$", "will it rain today"},
            {"^repu\\s+(?:vaanalu|vaana|varsham)\\s+(?:padathaya|padutunda|padthunda|padtunda|vastunda|vasthunda)$", "will it rain tomorrow"},
            {"^(?:go\\s+to\\s+)?(?:the\\s+)?(?:previous|last)\\s+page$", "scroll up"},
            {"^what(?:'s|\\s+is)\\s+(?:the\\s+|my\\s+)?(?:wifi|wi-fi|wi fi)\\s+password$|^(?:tell\\s+me\\s+)?(?:the\\s+)?(?:wifi|wi-fi)\\s+password$", "show wifi password"},
            {"^(?:is\\s+there\\s+)?(?:any\\s+)?traffic\\s+on\\s+(?:the\\s+|my\\s+)?way\\s+to\\s+(.+)$", "traffic to $1"},
            {"^did\\s+" + WHO + "\\s+call(?:\\s+me)?(?:\\s+today)?$|^(?:any\\s+)?missed\\s+calls?\\s+from\\s+[a-z ]+$|^[a-z]+(?:\\s+[a-z]+)?\\s+ka\\s+(?:call|phone)\\s+(?:aaya|aya)\\s+tha(?:\\s+kya)?$", "missed calls"},
            {"^kal\\s+(?:ki|ke|ka)\\s+(?:meeting|meetings|events?|schedule|plan|program)(?:\\s+(?:batao|dikhao|kya\\s+hai|kya\\s+hain))?$", "what's on my calendar tomorrow"},
            {"^aaj\\s+(?:ki|ke|ka)\\s+(?:meeting|meetings|events?|schedule|program)(?:\\s+(?:batao|dikhao|kya\\s+hai|kya\\s+hain))?$", "what's on my calendar today"},
            {"^wake\\s+me\\s+(?:up\\s+)?early\\s+(tomorrow\\s+.+|at\\s+.+)$", "wake me up $1"},
    };

    /** Sentences the parser read, but wrongly: a wording that means the same, said in words it reads right. */
    private static final String[][] WRONG = {
            // "kesariya search karo youtube pe": the app said last, after the verb
            {"^(.+?)\\s+search\\s+(?:karo|kar\\s+do|kardo|cheyyi|cheyi|chey)\\s+(youtube|google|spotify|amazon|flipkart|instagram|chrome|play store|maps|google maps|whatsapp)\\s+(?:pe|par|mein|me|lo|meeda)$", "search $1 on $2"},
            // "send a message on whatsapp to ravi hi": the app's name came before the person
            {"^send\\s+(?:a\\s+|an\\s+)?(?:message|msg|text)\\s+(?:on|in|via|through|using)\\s+(?:whatsapp|whats app)\\s+to\\s+(.+)$", "send a whatsapp message to $1"},
            // "take me to bluetooth settings" is a settings page, not a place on the map
            {"^(?:take\\s+me|go)\\s+to\\s+(?:the\\s+)?(.+?\\s+settings)$", "open $1"},
            // "reply to the notification saying ok": a reply, not a message to someone called "the notification"
            {"^reply\\s+to\\s+(?:the|this|that)\\s+(?:notification|message|msg|chat|text)\\s+(?:saying|with|that)\\s+(.+)$", "reply saying $1"},
            // "koi aur gaana chalao": another song, not a search for "koi aur"
            {"^(?:koi\\s+aur|ek\\s+aur|aur\\s+ek|koi\\s+dusra|koi\\s+doosra)\\s+(?:gaana|gana|song)\\s+(?:chalao|lagao|bajao|sunao|chala\\s+do|laga\\s+do)$", "next song"},
            // "call cheyyi amma ki": the verb came before the name
            {"^call\\s+(?:cheyyi|cheyi|chey|cheyandi|karo|kar\\s+do|lagao)\\s+([a-z]+(?:\\s+[a-z]+)?)\\s+(?:ki|ku|ko)$", "call $1"},
            // "open whatsapp chat of amma"
            {"^(?:open|show)\\s+(?:the\\s+)?(?:whatsapp|whats app)\\s+chat\\s+(?:of|for)\\s+(.+)$", "open chat with $1"},
    };

    private static final Pattern[] UNKNOWN_P = compile(UNKNOWN), WRONG_P = compile(WRONG);

    private static Pattern[] compile(String[][] rules) {
        Pattern[] out = new Pattern[rules.length];
        for (int i = 0; i < rules.length; i++) out[i] = Pattern.compile(rules[i][0]);
        return out;
    }

    /** The same request in words the parser knows, or null. For sentences nothing understood. */
    static String unknown(String t) { return apply(t, UNKNOWN, UNKNOWN_P); }

    /** The same request in words the parser reads right, or null. For sentences it read wrongly. */
    static String wrong(String t) { return apply(t, WRONG, WRONG_P); }

    private static String apply(String t, String[][] rules, Pattern[] ps) {
        if (t == null || t.isEmpty()) return null;
        for (int i = 0; i < ps.length; i++) {
            Matcher m = ps[i].matcher(t);
            if (m.matches()) {
                String out = VoicePatterns.oneSpace(m.replaceFirst(rules[i][1])).trim();
                return out.equals(t) ? null : out;
            }
        }
        return null;
    }
}
