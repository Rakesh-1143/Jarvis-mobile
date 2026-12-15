package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Everyday English said another way: "give Amma a call" → "call amma", "let Ravi know I reached" → a message,
 * "put some music on", "make it quieter", "what did I miss". Whole-sentence rules only; VoiceCommand uses the
 * result only when it is a command it knows. Plain Java (unit-tested).
 */
final class Phrasings {
    private Phrasings() { }

    /** The start of a message said straight after a one-word name ("whatsapp to ravi I'm late"). */
    private static final String I_WORDS = "(?:i|i'm|im|i'll|ill|i am|we|we're|we'll|my|our|reached|coming|running|on my way)\\b.*";
    private static final String PLACES = "petrol pump|petrol bunk|gas station|atm|hospital|pharmacy|medical shop|medical store|chemist|police station|bus stop|bus stand|railway station|metro station|restaurant|hotel|bank|temple|mandir|masjid|mosque|church|park|mall|toilet|washroom|clinic|market|post office|parking|cng pump|charging station|dhaba";
    /** Words after "message"/"whatsapp" that are not a contact's name ("whatsapp open", "message sent"). */
    private static final String NOT_NAME = "(?:me|him|her|them|us|back|someone|somebody|everyone|everybody|all|messages?|mode|size|box|reply|please|open|close|kholo|launch|start|band|karo|kar|kardo|bhejo|bhej|sent|send|delivered|received|seen|mute|unmute|status|web|settings|backup|chat|chats|group|groups|call|calls|video|update|notifications?|app|read|check|show|delete|clear|chalao|dikhao|padho|sunao|nahi|no|yes|ok|okay|again|aaya|tone|ringtone|lock|search|history|forward|copy|karna|karo|chey|cheyyi|pampu|business|story|stories|dp|photo|photos|images?|media|data|storage|cheyandi|speech|voice|audio|english|hindi|telugu|download|install|uninstall|kar|lo|pe|par|later|now|deleted|here|there|this|that|it|tomorrow|today|tonight|unread|new|last|pending|failed|requests?|sound)$";
    /** The same words, for the start of a longer name ("message ravi kumar I'm late"). */
    private static final String NOT_NAME_WORD = NOT_NAME.substring(0, NOT_NAME.length() - 1) + "\\b";
    /** A name of one to three words said before the message: "ravi", "ravi kumar", "mom and dad" (shortest that fits). */
    private static final String NAME = "((?!" + NOT_NAME_WORD + "|the\\b|a\\b|my\\b|your\\b)[a-z]+(?:\\s+(?!" + NOT_NAME_WORD + "|(?:i|i'm|im|i'll|ill|i've|we|we're|we'll|my|our|reached|coming|running|on|ring|saying|to|when|whenever|once|if|after|before|as)\\b)[a-z]+){0,2}?)";
    /** How a message said without "saying" starts: "I'm late", "reached home", "call me". */
    private static final String MSG = "((?:i|i'm|im|i'll|ill|i am|i've|we|we're|we'll|my|our|reached|coming|running|on my way)\\b.*|(?:call|ring)\\s+me\\b.*)";
    /** A time after "give a call to ravi": a reminder to call, never a call now. */
    private static final String LATER = "((?:tomorrow|today|tonight|in\\s+\\d+|at\\s+\\d+|after\\s+\\d+)\\b.*)";
    /** Who "call … today" is for: a name of one or two words, never a phone setting ("ring alarm", "phone silent"). */
    private static final String CALLEE = "((?!(?:me|him|her|them|us|back|of|silent|silence|lock|tone|mode|off|on|restart|reboot|vibrate|vibration|charge|charging|recording|alarms?|dnd|mute|unmute|ringer|ringtone|switch|shut|battery|screen|volume|logs?|history|waiting|settings|bell|data|wifi|hotspot|bluetooth|torch|power)\\b)[a-z]+(?:\\s+(?!(?:tomorrow|today|tonight|in|at|after|on|this|later)\\b)[a-z]+)??)";
    private static final String THINGS = "(torch|flashlight|flash light|wifi|wi-fi|bluetooth|hotspot|mobile data|data|location|gps|dnd|do not disturb|airplane mode|flight mode|dark mode|battery saver)";
    private static final String[][] RULES = {
            {"^give\\s+(.+?)\\s+a\\s+(?:call|ring|buzz)$", "call $1"},
            {"^let\\s+(?!me\\b|us\\b)(.+?)\\s+know\\s+(?:that\\s+)?(.+)$", "send message to $1 saying $2"},
            {"^(?:go\\s+back\\s+to|play|go\\s+to)\\s+the\\s+(previous|last)\\s+(?:song|track|video)$", "previous song"},
            {"^(?:play|go\\s+to)\\s+the\\s+next\\s+track$|^next track$", "next song"},
            {"^(?:put|turn)\\s+(?:some\\s+|the\\s+)?(?:music|songs?)\\s+on$|^(?:put|turn)\\s+on\\s+(?:some\\s+|the\\s+)?(?:music|songs?)$", "play music"},
            {"^make\\s+(?:it|the\\s+(?:music|sound|volume|video|song))\\s+(?:louder|higher)$|^(?:a\\s+(?:bit|little)\\s+)?louder$", "louder"},
            {"^make\\s+(?:it|the\\s+(?:music|sound|volume|video|song))\\s+(?:quieter|softer|lower)$|^(?:a\\s+(?:bit|little)\\s+)?(?:quieter|softer)$", "quieter"},
            {"^(?:set\\s+)?(?:the\\s+)?brightness\\s+(?:to\\s+)?(max|maximum|full|highest)$", "max brightness"},
            {"^(?:set\\s+)?(?:the\\s+)?brightness\\s+(?:to\\s+)?(min|minimum|lowest)$", "min brightness"},
            {"^(?:the\\s+)?(?:torch|flashlight|flash light)(?:\\s+light)?$", "turn on the torch"},
            {"^tell me the (?:date|day)(?:\\s+today)?$|^which date is (?:it|today)$|^(?:the\\s+)?date\\s+today$|^today'?s\\s+date$|^what\\s+date\\s+is\\s+(?:it|today)$", "what's the date"},
            {"^what day is it today$|^which day is (?:it|today)$", "what day is it"},
            {"^(?:is it going to|will it|is it gonna)\\s+rain\\s+(?:tomorrow|today|later|tonight|this evening)$", "will it rain today"},
            {"^(like|subscribe|dislike)$", "tap $1"},
            {"^(?:i\\s+(?:want|need)\\s+to\\s+)?(?:make|place)\\s+a\\s+(?:phone\\s+)?call$|^call$", "call someone"},
            {"^(mute|unmute)\\s+(?:the|this|my)\\s+call$", "$1 my mic"},
            {"^(?:open\\s+|show\\s+|go to\\s+)?(?:the\\s+)?(about phone|developer options)(?:\\s+page)?$|^(wifi|bluetooth|sound|battery|display|storage|location|security) settings$", "open $1$2 settings"},
            {"^(?:speed up|clean up|clean|boost)\\s+(?:my\\s+|the\\s+)?phone$|^(?:my\\s+|the\\s+)?phone\\s+is\\s+(?:slow|hanging|lagging|stuck|very slow|so slow)$|^why is my phone (?:so )?(?:slow|hanging|lagging)$|^free up (?:some )?(?:ram|memory)$|^clear (?:the )?(?:ram|memory)$", "is my phone slow"},
            {"^(?:i\\s+(?:want|need)\\s+to\\s+)?(?:send|write)\\s+(?:a\\s+)?(?:new\\s+)?(?:whatsapp\\s+)?(?:message|text|msg)$|^(?:text|message)\\s+(?:someone|somebody)$", "send message to someone"},
            {"^(?:turn|switch)\\s+on\\s+(?:the\\s+)?light\\s+(?:mode|theme)$|^(?:use|go to)\\s+(?:the\\s+)?light\\s+(?:mode|theme)$", "turn off dark mode"},
            {"^(?:make|turn)\\s+(?:the\\s+)?(?:screen|display|phone)\\s+(?:a\\s+)?(?:bit|little|little\\s+bit|tad)\\s+(brighter|darker|dimmer)$", "make the screen $1"},
            {"^(increase|decrease|raise|lower|reduce)\\s+(?:the\\s+)?brightness\\s+(?:(?:a\\s+)?(?:bit|little|little\\s+bit|tad)|slightly)$", "$1 brightness"},
            {"^make\\s+it\\s+(?:a\\s+)?(?:bit|little|little\\s+bit|tad)\\s+(louder|quieter|softer)$", "a little $1"},
            {"^(?:ee roju|eeroju|ivvala|ippudu|aaj|aaj ka|aaj ki)\\s+(?:weather|vatavaranam|climate|mausam)$", "what's the weather"},
            {"^remind\\s+me\\s+(?:in|after)\\s+(\\d{1,4})\\s*(minutes?|mins?|hours?|hrs?)$", "remind me in $1 $2 to reminder"},
            {"^remind\\s+me\\s+(?:in|after)\\s+(?:an|one|a)\\s+hour$", "remind me in 1 hour to reminder"},
            {"^wake\\s+me\\s+(?:up\\s+)?(?:at|by)\\s+(\\d{1,2}(?:[:. ]\\d{2})?\\s*(?:am|pm)?)\\s+(every\\s*day|daily|on weekdays|every weekday|on weekends|every weekend)$", "set an alarm for $1 $2"},
            // Plain "I want to ..." asks: "i want to know the weather", "i want to see my photos", "i need a timer for 10 minutes".
            {"^(?:i\\s+(?:want|need|would like|'d like|wanna)\\s+to\\s+)?(?:know|check|hear)\\s+(?:the\\s+|today's\\s+)?weather(?:\\s+(today|tomorrow))?$", "what's the weather $1"},
            {"^(?:i\\s+(?:want|need|would like|'d like|wanna)\\s+to\\s+)?(?:see|look at|view)\\s+(?:my|the)\\s+(?:photos|pictures|pics|gallery)$", "open photos"},
            {"^i\\s+(?:need|want)\\s+(?:the\\s+)?directions?\\s+to\\s+(.+)$", "directions to $1"},
            {"^i\\s+(?:need|want)\\s+(?:a\\s+)?timer\\s+for\\s+(.+)$", "set a timer for $1"},
            {"^i\\s+(?:need|want)\\s+(?:an?\\s+)?alarm\\s+(?:for|at)\\s+(.+)$", "set an alarm for $1"},
            {"^(?:i\\s+(?:want|need|would like|'d like|wanna)\\s+to\\s+|i\\s+wanna\\s+)?watch\\s+(youtube|netflix|hotstar|jiohotstar|prime video|jiocinema|zee5|sonyliv|mx player)$", "open $1"},
            {"^(?:please\\s+)?(?:do\\s+me\\s+a\\s+favou?r|quick\\s+one)\\s+(?:and\\s+)?(.{3,})$", "$1"},
            // "ask ravi if he's coming", "ask amma to call me": a message to that person, asked to them ("are you coming").
            {"^ask\\s+(?!google|jarvis|kalki|gemini|chatgpt|chat gpt|claude|cloud|meta ai|perplexity|copilot|grok|deepseek|siri|alexa|me\\b|him\\b|her\\b|them\\b|us\\b)([a-z]+(?:\\s+[a-z]+)?)\\s+(?:if|whether)\\s+(?:he|she|they)(?:'s|\\s+is|'re|\\s+are)\\s+(.+)$", "message $1 saying are you $2"},
            {"^ask\\s+(?!google|jarvis|kalki|gemini|chatgpt|chat gpt|claude|cloud|meta ai|perplexity|copilot|grok|deepseek|siri|alexa|me\\b|him\\b|her\\b|them\\b|us\\b)([a-z]+(?:\\s+[a-z]+)?)\\s+(?:if|whether)\\s+(?:he|she|they)\\s+(can|will|could|would)\\s+(.+)$", "message $1 saying $2 you $3"},
            {"^ask\\s+(?!google|jarvis|kalki|gemini|chatgpt|chat gpt|claude|cloud|meta ai|perplexity|copilot|grok|deepseek|siri|alexa|me\\b|him\\b|her\\b|them\\b|us\\b)([a-z]+(?:\\s+[a-z]+)?)\\s+(?:if|whether)\\s+(?:he|she|they)\\s+(?:wants?|needs?)\\s+(.+)$", "message $1 saying do you want $2"},
            {"^ask\\s+(?!google|jarvis|kalki|gemini|chatgpt|chat gpt|claude|cloud|meta ai|perplexity|copilot|grok|deepseek|siri|alexa|me\\b|him\\b|her\\b|them\\b|us\\b)([a-z]+(?:\\s+[a-z]+)?)\\s+(?:if|whether)\\s+(?:he|she|they)\\s+(?:has|have)\\s+((?:[a-z]+ed|done|seen|eaten|gone|taken|left|got|sent|been|written|spoken|heard|paid|bought|brought|made|told|found)\\b.*)$", "message $1 saying have you $2"},
            {"^ask\\s+(?!google|jarvis|kalki|gemini|chatgpt|chat gpt|claude|cloud|meta ai|perplexity|copilot|grok|deepseek|siri|alexa|me\\b|him\\b|her\\b|them\\b|us\\b)([a-z]+(?:\\s+[a-z]+)?)\\s+(?:if|whether)\\s+(?:he|she|they)\\s+(?:has|have)\\s+(.+)$", "message $1 saying do you have $2"},
            {"^ask\\s+(?!google|jarvis|kalki|gemini|chatgpt|chat gpt|claude|cloud|meta ai|perplexity|copilot|grok|deepseek|siri|alexa|me\\b|him\\b|her\\b|them\\b|us\\b)([a-z]+(?:\\s+[a-z]+)?)\\s+(when|where|what time|why|how long)\\s+(?:he|she|they)(?:'s|\\s+is|'re|\\s+are)\\s+(.+)$", "message $1 saying $2 are you $3"},
            {"^ask\\s+(?!google|jarvis|kalki|gemini|chatgpt|chat gpt|claude|cloud|meta ai|perplexity|copilot|grok|deepseek|siri|alexa|me\\b|him\\b|her\\b|them\\b|us\\b)([a-z]+(?:\\s+[a-z]+)?)\\s+(what|where|when|how)\\s+to\\s+(.+)$", "message $1 saying $2 should i $3"},
            {"^ask\\s+(?!google|jarvis|kalki|gemini|chatgpt|chat gpt|claude|cloud|meta ai|perplexity|copilot|grok|deepseek|siri|alexa|me\\b|him\\b|her\\b|them\\b|us\\b)([a-z]+(?:\\s+[a-z]+)?)\\s+to\\s+(.+)$", "message $1 saying please $2"},
            {"^(?:take|make|start|do)\\s+(?:a\\s+)?screen\\s+(?:recording|record|video)$|^(?:screen\\s+recording)\\s+(?:start\\s+karo|chalu\\s+karo|on\\s+karo|start\\s+cheyi)$", "record the screen"},
            // "show me my day", "how does my day look": the day's briefing.
            {"^(?:show|tell)\\s+(?:me\\s+)?my\\s+day$|^how\\s+does\\s+my\\s+day\\s+look(?:\\s+like)?(?:\\s+today)?$|^how(?:'s| is)\\s+my\\s+day\\s+looking$", "what's my day look like"},
            // "show me my calendar", "show me my missed calls": the same as "show my ...", not an app called "me my calendar".
            {"^show\\s+me\\s+my\\s+(calendar|schedule|agenda|messages|missed calls|call history|call log|wifi password)$", "show my $1"},
            {"^show\\s+(?:me\\s+)?(?:my\\s+)?(screenshots|contacts|files)$", "open $1"},
            {"^show\\s+(?:me\\s+)?my\\s+recent\\s+apps$", "show recent apps"},
            {"^show\\s+me\\s+my\\s+data\\s+usage$", "open data usage settings"},
            // "reply to ravi's message saying ok": the person is ravi, not "ravi's message".
            {"^reply\\s+to\\s+([a-z]+(?:\\s+[a-z]+)?)'s\\s+(?:last\\s+)?(?:whatsapp\\s+)?(?:message|msg|text)\\s+(?:saying|that|with)\\s+(.+)$", "reply to $1 saying $2"},
            {"^reply\\s+to\\s+([a-z]+(?:\\s+[a-z]+)?)'s\\s+(?:last\\s+)?(?:whatsapp\\s+)?(?:message|msg|text)$", "reply to $1"},
            // "play music in the car", "play arijit songs on loop": where it plays is not an app to search in.
            {"^(play\\s+.+?)\\s+(?:in|on|through)\\s+(?:the\\s+|my\\s+)?(?:car|background|loop|repeat|speakers?|bluetooth speaker|bluetooth|room|bedroom|house|headphones|earphones|earbuds)$", "$1"},
            {"^how\\s+many\\s+(?:new\\s+)?(?:messages|notifications)\\s+(?:do i have|did i get|have i got)$", "catch me up"},
            {"^how\\s+many\\s+(?:missed\\s+)?calls\\s+(?:did i miss|do i have|have i missed)$|^how\\s+many\\s+missed\\s+calls$", "who called me"},
            {"^do\\s+i\\s+have\\s+(?:a|any)\\s+(?:meeting|meetings)\\s+today$", "what's on my calendar today"},
            {"^snooze (?:it|that|this)$", "snooze"},
            {"^where did i park(?:\\s+it)?$", "what did i tell you about parked"},
            {"^(?:is|are)\\s+(?:the\\s+)?([a-z][a-z' ]{1,40}?)\\s+open(?:\\s+(now|today|right now|tomorrow|on sunday|on sundays))?$", "google is $1 open $2"},
            // Motorola-style driving mode: new messages are read aloud, so the phone needn't be looked at.
            {"^(?:turn on|switch on|start|enable|activate)\\s+(?:the\\s+)?(?:driving|drive|car)\\s+mode$|^(?:driving|drive|car)\\s+mode(?:\\s+on)?$|^i(?:'m| am)\\s+driving(?:\\s+now)?$", "read my messages aloud"},
            {"^(?:turn off|switch off|stop|disable|end|exit)\\s+(?:the\\s+)?(?:driving|drive|car)\\s+mode$|^(?:driving|drive|car)\\s+mode\\s+off$|^i(?:'m| am)\\s+(?:done driving|not driving)$", "stop reading messages"},
            {"^(?:send|share|text|message|whatsapp)\\s+([a-z]+(?:\\s+[a-z]+)?)\\s+(?:a|my|the)\\s+(?:last\\s+|latest\\s+)?(photo|picture|pic|video|selfie|document|file|pdf|location|sticker|gif|contact|voice note|voice message)$", "send a $2 to $1"},
            {"^(?:send|share|forward)\\s+([a-z]+(?:\\s+[a-z]+)?)\\s+(?:this|that|this photo|this picture|this screenshot|the screenshot|this page|this video)$", "send this to $1"},
            {"^(?:i need|i want|get me|book me|call me)\\s+(?:a\\s+)?(?:ride|cab|taxi|uber|ola)\\s+(?:back\\s+)?home$", "book a cab to home"},
            {"^(?:who|whose)\\s+(?:called me last|was the last call|was my last call|called last)$|^who was the last (?:person )?(?:to call|who called) me$", "who called me"},
            // "take a screenshot and share it on whatsapp": the screen's picture, then the share list (the person picks who).
            {"^(?:take|capture|grab)\\s+(?:a\\s+)?screen ?shot\\s+and\\s+(?:send|share)\\s+it(?:\\s+(?:on|via|in|through|to)\\s+(?:whatsapp|instagram|telegram|gmail|mail|email))?$", "share this screenshot"},
            {"^(?:am i|will i be)\\s+(?:free|busy)(?:\\s+(?:at|around|after|before)\\s+\\d{1,2}(?:[:. ]\\d{2})?\\s*(?:am|pm)?)?(?:\\s+today)?$|^(?:do i have|have i got)\\s+(?:any\\s+)?(?:meetings?|events?|plans?)(?:\\s+(?:at|around|after|before)\\s+\\d{1,2}(?:[:. ]\\d{2})?\\s*(?:am|pm)?)?(?:\\s+today)?$", "what's on my calendar today"},
            {"^(?:am i|will i be)\\s+(?:free|busy)(?:\\s+(?:at|around|after|before)\\s+\\d{1,2}(?:[:. ]\\d{2})?\\s*(?:am|pm)?)?\\s+tomorrow(?:\\s+(?:at|around|after|before)\\s+\\d{1,2}(?:[:. ]\\d{2})?\\s*(?:am|pm)?)?$|^(?:do i have|have i got)\\s+(?:any\\s+)?(?:meetings?|events?|plans?)\\s+tomorrow$", "what's on my calendar tomorrow"},
            {"^(?:show|check|open)?\\s*(?:my\\s+)?(?:mobile\\s+)?data usage$", "open data usage settings"},
            {"^(?:read|check|show)\\s+(?:me\\s+)?(?!my\\b|the\\b|this\\b|that\\b)([a-z]+(?:\\s+[a-z]+)?)'s\\s+(?:last|latest|new|recent|unread)?\\s*(?:whatsapp\\s+)?(?:messages?|texts?|msgs?)$", "read messages from $1"},
            {"^(?:read|check|show)\\s+(?:me\\s+)?(?:my|the)\\s+(?:last|latest|newest)\\s+(?:whatsapp\\s+)?(?:messages?|texts?|msgs?)\\s+from\\s+(.+)$", "read messages from $1"},
            {"^what did\\s+([a-z]+(?:\\s+[a-z]+)?)\\s+(?:say|send|write)(?:\\s+me)?\\s+(?:on|in)\\s+whatsapp$", "what did $1 say"},
            {"^my\\s+(birthday|anniversary|wedding anniversary)\\s+is\\s+(?:on\\s+)?(\\d{1,2}(?:st|nd|rd|th)?\\s+(?:of\\s+)?[a-z]+|[a-z]+\\s+\\d{1,2}(?:st|nd|rd|th)?)$", "remember my $1 is $2"},
            {"^(?:clean|clear|delete|remove)\\s+(?:the\\s+|my\\s+|all\\s+)?junk(?:\\s+files)?$|^clean up my phone$", "open storage settings"},
            // Keep the screen awake (like a phone that stays on while you look at it): the longest timeout Android allows.
            {"^(?:keep|leave)\\s+(?:the\\s+|my\\s+)?screen\\s+(?:on|awake)(?:\\s+(?:while i (?:read|cook|watch|work)|for (?:a while|now)))?$|^don't let (?:the|my) screen (?:turn off|sleep|go off|go dark|lock)$|^stop the screen from (?:turning off|sleeping|locking)$", "screen timeout 30 minutes"},
            {"^(?:screen off timer|screen sleep|sleep timer for the screen)\\s+(\\d{1,2})\\s+(minutes?|mins?)$|^(?:lock|turn off) (?:the )?screen after (\\d{1,2}) (minutes?|mins?)$", "screen timeout $1$3 $2$4"},
            {"^(?:do|should)\\s+i\\s+(?:need|take|wear|carry)\\s+(?:a\\s+)?(?:jacket|sweater|coat|hoodie|shawl)(?:\\s+today)?$", "is it cold today"},
            {"^(?:rewind|skip back|go back)\\s+(?:the|this)\\s+(?:video|song|track)$|^skip back(?:wards)?$", "rewind"},
            {"^(?:forward|fast forward|skip forward|skip ahead)\\s+(?:the\\s+|this\\s+)?(?:video|song|track)$|^skip (?:forward|ahead)$", "forward"},
            {"^(?:turn on|switch on|enable)\\s+(?:the\\s+)?eye\\s+(?:comfort|protection|care)(?:\\s+mode)?$|^eye\\s+(?:comfort|protection|care)(?:\\s+mode)?\\s+(?:on|on karo|chalu karo|on cheyi)$", "turn on night light"},
            {"^(?:turn off|switch off|disable)\\s+(?:the\\s+)?eye\\s+(?:comfort|protection|care)(?:\\s+mode)?$|^eye\\s+(?:comfort|protection|care)(?:\\s+mode)?\\s+(?:off|off karo|band karo|off cheyi)$", "turn off night light"},
            {"^(?:is|is my|is the)\\s+(?:phone|mobile|battery)\\s+(?:too\\s+|very\\s+)?(?:hot|warm|heating up|overheating)$|^(?:my\\s+)?(?:phone|mobile)\\s+is\\s+(?:too\\s+|very\\s+)?(?:hot|heating up|overheating)$|^why is my phone (?:so\\s+)?(?:hot|heating up)$|^(?:what's|what is)?\\s*(?:the\\s+|my\\s+)?(?:phone|battery|mobile)\\s+(?:temperature|temp|health)$|^how hot is (?:my|the) (?:phone|battery)$", "is my phone hot"},
            {"^(?:calculate\\s+|what(?:'s| is)\\s+)?(?:the\\s+|a\\s+)?tip\\s+(?:for|on)\\s+(?:rs\\.?\\s*)?(\\d+)(?:\\s+rupees)?$", "10 percent tip on $1"},
            {"^(?:turn on |switch on |start |enable |put on )?(?:the\\s+)?(?:meeting|focus|study|class)\\s+mode(?:\\s+on)?$|^(?:i'm|im|i am)\\s+(?:in a |in )(?:meeting|class|exam)(?:\\s+now)?$", "meeting mode for 1 hour"},
            {"^(?:turn off |switch off |stop |end |disable )(?:the\\s+)?(?:meeting|focus|study|class|bedtime|sleep)\\s+mode$|^(?:meeting|focus|study|class|bedtime|sleep)\\s+mode\\s+off$|^(?:the\\s+)?meeting\\s+(?:is\\s+)?(?:over|done|finished)$", "turn off do not disturb"},
            {"^(?:turn on |switch on |start |enable )?(?:the\\s+)?(?:bedtime|sleep)\\s+mode(?:\\s+on)?$", "turn on do not disturb"},
            {"^(?:i'm|im|i am)\\s+going\\s+to\\s+(?:sleep|bed)(?:\\s+now)?$", "good night"},
            {"^(?:share|show)\\s+(?:my\\s+|the\\s+)?(?:wifi|wi-fi)\\s+(?:password|qr(?:\\s+code)?)$|^(?:wifi|wi-fi)\\s+(?:password|qr(?:\\s+code)?)\\s+(?:batao|dikhao|share karo|cheppu|chupinchu)$", "open wifi settings"},
            {"^i(?:'ve| have)?\\s+parked\\s+(?:my\\s+|the\\s+)?(?:car\\s+|bike\\s+|scooty\\s+)?((?:at|in|on|near|outside|behind)\\s+.{1,40})$", "remember i parked $1"},
            {"^what(?:'s| is| does)\\s+(?:written|it say|this say)(?:\\s+here)?$", "read this"},
            {"^(?:turn|switch)\\s+off\\s+(?:the\\s+)?(?:silent|vibrate|vibration)(?:\\s+mode)?$|^(?:turn|switch)\\s+(?:the\\s+)?(?:sound|ringer)\\s+(?:back\\s+)?on$", "ringer normal"},
            {"^what did i miss$|^anything new$|^any (?:updates|news for me)$|^what's new$", "catch me up"},
            {"^(?:the\\s+|ye\\s+|yeh\\s+)?(?:reel|reels|short|shorts|podcast|radio|fm)\\s+(?:band|bandh|stop|ruko|roko|rok)\\s+(?:karo|kar do|kardo|kar dijiye|do|cheyi|cheyyi|chey)$", "pause"},
            {"^(?:the\\s+|ye\\s+|yeh\\s+)?(?:ad|ads|advertisement)\\s+(?:band|bandh|skip|hatao|hata)\\s+(?:karo|kar do|kardo|kar dijiye|do|cheyi|cheyyi|chey)$|^(?:ad|ads)\\s+(?:skip|hatao)$", "skip this ad"},
            {"^(?:ringtone|ring|ringer)\\s+(?:band|bandh|off)\\s+(?:karo|kar do|kardo|kar dijiye|do|cheyi|cheyyi|chey)$", "put my phone on silent"},
            {"^keyboard\\s+(?:band|bandh|hatao|hata|chupao|chhupao|off)\\s+(?:karo|kar do|kardo|kar dijiye|do|cheyi|cheyyi|chey)$|^keyboard\\s+(?:hatao|chupao|chhupao)$", "hide the keyboard"},
            {"^(?:power|battery)\\s+(?:saving|saver)(?:\\s+mode)?\\s+(?:band|bandh|off)\\s+(?:karo|kar do|kardo|kar dijiye|do|cheyi|cheyyi|chey)$", "turn off battery saver"},
            {"^(?:power|battery)\\s+(?:saving|saver)(?:\\s+mode)?\\s+(?:on|chalu|shuru)\\s+(?:karo|kar do|kardo|kar dijiye|do|cheyi|cheyyi|chey)$", "turn on battery saver"},
            {"^(?:open|go to|switch to|go back to)\\s+(?:the\\s+|my\\s+)?(?:last|previous|recent|last used)\\s+app$", "switch to the previous app"},
            {"^(?:take me to|go to)\\s+(?:the\\s+)?(?:play store|playstore|google play(?: store)?)$", "open play store"},
            {"^reply to (?:the |my )?(?:last|latest|recent|new) (?:message|msg|text|chat)(?: on whatsapp)?\\s+(?:saying|with|that)\\s+(.+)$", "reply saying $1"},
            {"^(?:show|open)(?: me)?\\s+the\\s+(?:last|latest|most recent)\\s+(?:photo|picture|pic)(?:\\s+i took)?$", "show my last photo"},
            {"^what\\s+(?:did|have)\\s+(?:i\\s+(?:ask|asked|tell|told)\\s+you\\s+to\\s+remember|you\\s+(?:remember|remembered))$|^what\\s+(?:all\\s+)?(?:have\\s+i\\s+taught|did\\s+i\\s+teach)\\s+you$", "what do you remember"},
            {"^remember\\s+(?!(?:that|to|me|this|it|when|where|what|my|i|i'm|im|our|we|mine|us)\\b)((?:the\\s+)?[a-z]+(?:'s|s')?\\s+.{2,60}?\\s+(?:is|are|was)\\s+.+)$", "remember that $1"},
            {"^(?:open|show(?: me)?|go to)\\s+(?:the\\s+)?comments(?:\\s+section)?$", "tap comments"},
            {"^(?:cancel|delete|remove|clear)\\s+(?:all\\s+)?(?:of\\s+)?(?:my|the)\\s+alarms$", "turn off all alarms"},
            {"^(?:it's\\s+|its\\s+|it is\\s+)?(?:too|very)\\s+(?:quiet|soft|low)$", "volume up"},
            {"^lower\\s+(?:it|the sound)$", "volume down"},
            {"^turn\\s+(on|off)\\s+(?:the\\s+)?power\\s+saving$|^(?:switch|put)\\s+(on|off)\\s+(?:the\\s+)?power\\s+saving$", "turn $1$2 battery saver"},
            {"^(?:free up|clean up|clear up|make)\\s+(?:some\\s+)?(?:space|storage)(?:\\s+on\\s+(?:my|the)\\s+phone)?$|^(?:my\\s+)?(?:phone|storage|phone storage)\\s+is\\s+full$", "open storage settings"},
            {"^(?:send|share)\\s+(?!(?:my|the|this|that|a|an)\\b)([a-z][a-z ]{1,25}?)\\s+my\\s+(?:current\\s+|live\\s+)?location$", "send my location to $1"},
            {"^reply\\s+to\\s+(?:this|that|the|his|her|their|the last|the latest|my last)\\s+(?:message|msg|chat|text)$", "reply"},
            {"^(?:send|share|forward)\\s+(?:my|the)\\s+(?:last|latest|recent|newest)\\s+(?:photo|picture|pic|image|screenshot)\\s+(?:to|with)\\s+([a-z][a-z ]{1,25})$", "send a photo to $1"},
            {"^(?:read|tell)(?:\\s+me)?\\s+(?:the\\s+)?(?:last|latest)\\s+(?:message|messages|msg|text)\\s+from\\s+([a-z][a-z ]{1,25})$|^read(?:\\s+me)?\\s+([a-z][a-z ]{1,25}?)'s\\s+(?:last|latest)\\s+(?:message|messages|msg|text)$", "what did $1$2 say"},
            {"^read\\s+(?:this|that|it)\\s+out(?:\\s+(?:loud|aloud))?(?:\\s+(?:to me|for me))?$", "read this"},
            {"^(?:show(?: me)?\\s+)?(?!(?:open|show|this|that|the|my|current)\\b)([a-z][a-z0-9 ]{1,25}?)\\s+app\\s+(?:info|details)$", "open app info for $1"},
            // Something Jarvis copied, sent on: "send the copied link to Ravi", "paste it in WhatsApp to Ravi".
            {"^(?:send|share|forward|paste)\\s+(?:the copied (?:text|link|number|address|message|thing|one)|what (?:you|i) (?:just )?copied|the copy)\\s+(?:to|with)\\s+(?!me$)(.+?)(?:\\s+on whatsapp)?$", "send it to $1"},
            {"^paste\\s+(?:it|this|that)\\s+(?:(?:in|on)\\s+whatsapp\\s+)?(?:to|for)\\s+(?!me$)(.+?)(?:\\s+on whatsapp)?$", "send it to $1"},
            {"^install\\s+(?:the\\s+)?(?!(?:this|that|it|updates?|the update|now|later)\\b)([a-z][a-z0-9 ]{1,28}?)(?:\\s+app)?(?:\\s+from\\s+(?:the\\s+)?play\\s*store)?$", "search $1 on play store"},
            {"^download\\s+(?:the\\s+)?(?!(?:this|that|it)\\b)([a-z][a-z0-9 ]{1,28}?)\\s+(?:app\\s+from\\s+(?:the\\s+)?play\\s*store|from\\s+(?:the\\s+)?play\\s*store|app)$", "search $1 on play store"},
            {"^(?:expand|pull down)\\s+(?:the\\s+|my\\s+)?notifications?(?:\\s+(?:panel|bar|shade))?$", "open notifications"},
            {"^search\\s+(?:on\\s+|in\\s+)?google\\s+(?:for\\s+|about\\s+)?(.{3,})$", "search $1 on google"},
            {"^(?:do|will) i need an? (?:umbrella|raincoat|jacket for the rain)(?:\\s+(today|tomorrow|tonight))?$", "will it rain $1"},
            {"^subscribe(?:\\s+to)?\\s+(?:this|the|that)\\s+channel$", "tap subscribe"},
            {"^(?:phone\\s+)?(?:speaker|loudspeaker)\\s+(?:on|chalu|chalu|start)\\s+(?:karo|kar do|kardo|cheyi|cheyyi|chey)$", "turn on speaker"},
            {"^(?:phone\\s+)?(?:speaker|loudspeaker)\\s+(?:off|band|bandh)\\s+(?:karo|kar do|kardo|cheyi|cheyyi|chey)$", "turn off speaker"},
            {"^(?:summari[sz]e|sum up|recap)\\s+(?:my\\s+|the\\s+)?(?:new\\s+)?(?:messages|notifications|chats|whatsapp)$", "catch me up"},
            {"^(?:summari[sz]e|sum up|recap)\\s+(?:my\\s+|the\\s+)?(?:whatsapp\\s+|new\\s+)?(?:messages?|chats?|texts?)\\s+(?:from|with|of)\\s+(.+)$", "what did $1 say"},
            {"^play\\s+(?:something|some songs?|some music|a song|songs|music)\\s+(?:that's\\s+|thats\\s+|which is\\s+|for\\s+|)(?:a\\s+|my\\s+)?(relaxing|calm|chill|peaceful|soothing|happy|sad|romantic|party|dance|workout|gym|focus|study|sleep|sleepy|motivational|energetic|devotional|bhakti|lofi|lo fi|upbeat|old|retro|90s|80s|evergreen)(?:\\s+mood)?$", "play some $1 music"},
            {"^play\\s+(?:some\\s+)?(relaxing|calm|chill|peaceful|soothing|happy|sad|romantic|party|dance|workout|gym|focus|study|sleep|sleepy|motivational|energetic|devotional|bhakti|lofi|lo fi|upbeat|old|retro|90s|80s|evergreen)\\s+(?:songs?|gaane|gane|gaana|tracks)$", "play some $1 music"},
            {"^(?:i'm|im|i am|i feel|feeling)\\s+(?:feeling\\s+|very\\s+|a bit\\s+|so\\s+)*(?:sad|low|down|upset)\\s+(?:jarvis\\s+)?play\\s+(?:something|some music|some songs|a song)$", "play some sad music"},
            {"^(?:i'm|im|i am|i feel|feeling)\\s+(?:feeling\\s+|very\\s+|a bit\\s+|so\\s+)*(?:happy|great|good)\\s+(?:jarvis\\s+)?play\\s+(?:something|some music|some songs|a song)$", "play some happy music"},
            {"^(?:i'm|im|i am|i feel|feeling)\\s+(?:feeling\\s+|very\\s+|a bit\\s+|so\\s+)*(?:tired|stressed|anxious|sleepy|exhausted)\\s+(?:jarvis\\s+)?play\\s+(?:something|some music|some songs|a song)$", "play some relaxing music"},
            {"^(?:i'm|im|i am|i feel|feeling)\\s+(?:feeling\\s+|very\\s+|a bit\\s+|so\\s+)*bored\\s+(?:jarvis\\s+)?play\\s+(?:something|some music|some songs|a song)$", "play some upbeat music"},
            {"^(?:take me to|go to|show me)\\s+(?:the\\s+)?settings$", "open settings"},
            {"^(?:what's|whats|what is)\\s+the\\s+time\\s+(?:in india|here)$", "what's the time"},
            {"^(?:got|have you got|do you have)\\s+the\\s+time$", "what time is it"},
            // Torch: "kill the flashlight" (not "close the flashlight app")
            {"^(?:kill|cut|shut off|shut)\\s+(?:the\\s+)?(?:torch|flashlight|flash light|flash)(?:\\s+off)?$", "turn off the torch"},
            // Volume said as a feeling or slang
            {"^(?:turn|crank|put|set|pump)\\s+(?:the\\s+)?(?:volume|sound|music)\\s+all\\s+the\\s+way\\s+up$", "volume max"},
            {"^(?:crank|pump|bump|turn)\\s+up\\s+(?:the\\s+)?(?:volume|sound|music)(?:\\s+(?:a\\s+bit|a\\s+little|more))?$"
                    + "|^(?:crank|pump|bump|turn)\\s+(?:it|the\\s+(?:volume|sound|music))\\s+up(?:\\s+(?:a\\s+bit|a\\s+little|more))?$", "volume up"},
            {"^(?:i\\s+can'?t\\s+hear(?:\\s+(?:anything|you|it|the\\s+(?:music|video|song)))?|it'?s\\s+too\\s+(?:quiet|low|soft))(?:\\s+turn\\s+it\\s+up)?$", "volume up"},
            {"^(?:it'?s|its|this\\s+is|that'?s)\\s+too\\s+loud$", "volume down"},
            // Brightness said as a feeling
            {"^(?:it'?s|its|the\\s+screen\\s+is|screen\\s+is|the\\s+screen'?s|screen'?s)\\s+too\\s+(?:dark|dim)$", "increase brightness"},
            {"^(?:it'?s|its|the\\s+screen\\s+is|screen\\s+is|the\\s+screen'?s|screen'?s)\\s+too\\s+bright$", "decrease brightness"},
            {"^(?:mute|silence)\\s+(?:my|the|this)\\s+phone$", "put my phone on silent"},
            // Alarms, timers and reminders said another way
            {"^get\\s+me\\s+up\\s+(.+)$", "wake me up $1"},
            {"^i\\s+(?:need|have|want|got)\\s+to\\s+(?:wake|get)\\s+up\\s+(.+)$", "wake me up $1"},
            {"^(?:wake|get)\\s+up\\s+((?:at|by|tomorrow)\\b.*)$", "wake me up $1"},
            {"^(?:find|get|show)\\s+me\\s+(?!a\\s+coffee)(.+?\\s+(?:near me|nearby|near by|around me|close by))$", "find $1"},
            {"^(?:countdown|count\\s+down)\\s+(?:from\\s+)?(\\d.*)$", "set a timer for $1"},
            // "set a reminder for 5 pm to call ravi", "add a reminder for 10 minutes to stretch", "create a reminder to pay rent tomorrow"
            {"^(?:set|add|create|make|put|keep)\\s+(?:up\\s+)?(?:a\\s+|an\\s+|one\\s+|me\\s+a\\s+)?reminder\\s+for\\s+(?:me\\s+)?(\\d+\\s*(?:minutes?|mins?|hours?|hrs?|seconds?|days?|weeks?)\\s+(?:to|about)\\s+.+)$", "remind me in $1"},
            {"^(?:set|add|create|make|put|keep)\\s+(?:up\\s+)?(?:a\\s+|an\\s+|one\\s+|me\\s+a\\s+)?reminder\\s+for\\s+(?:me\\s+)?(\\d{1,2})\\s*o'?clock\\b(.*)$", "remind me at $1$2"},
            {"^(?:set|add|create|make|put|keep)\\s+(?:up\\s+)?(?:a\\s+|an\\s+|one\\s+|me\\s+a\\s+)?reminder\\s+for\\s+(?:me\\s+)?(\\d{1,2}(?:(?:[:.]\\d{2})\\s*(?:am|pm|a m|p m)?|\\s*(?:am|pm|a m|p m|o'?clock))(?:\\s.*)?|\\d{1,2}\\s+(?:to|about)\\s+.+)$", "remind me at $1"},
            {"^(?:set|add|create|make|put|keep)\\s+(?:up\\s+)?(?:a\\s+|an\\s+|one\\s+|me\\s+a\\s+)?reminder\\s+(?:for\\s+(?:me\\s+)?)?(?!\\d)(?=.*\\S\\s)(.+)$", "remind me $1"},
            {"^(?:don'?t|do\\s+not)\\s+let\\s+me\\s+forget\\s+to\\s+(.+?)\\s+((?:at|in|on|by|tomorrow|tonight|today|this)\\b.*)$", "remind me $2 to $1"},
            // Calls and messages said another way
            {"^get\\s+(?!me\\b)(.+?)\\s+on\\s+the\\s+(?:phone|line)$", "call $1"},
            {"^drop\\s+(?:a\\s+)?(?:message|msg|text|line)\\s+to\\s+(.+)$", "send message to $1"},
            {"^text\\s+(?!me\\b|him\\b|her\\b|them\\b|back\\b|message\\b|messages\\b)(\\S+)\\s+((?:i|i'm|im|i'll|ill|we|we're|we'll|my|our|reached|coming|running|late|ok|okay|yes|no)\\b.*)$", "send message to $1 saying $2"},
            {"^tell\\s+(?!me\\b|him\\b|her\\b|them\\b|us\\b|jarvis\\b|kalki\\b)(\\S+)\\s+(?:that\\s+)?((?:i|i'm|im|i'll|ill|we|we're|we'll|my|our)\\b.*)$", "send message to $1 saying $2"},
            // Opening apps: "fire up youtube", "pull up the camera", "take me to the instagram app"
            {"^(?:fire\\s+up|pull\\s+up|bring\\s+up|load\\s+up|boot\\s+up)\\s+(?:the\\s+|my\\s+)?(.+?)(?:\\s+app)?$", "open $1"},
            {"^take\\s+me\\s+to\\s+(?:the\\s+|my\\s+)?(.+?)\\s+app$", "open $1"},
            // Round 12, as people in India say them: "give a call to suresh", "dial papa's number", "on the wifi"
            {"^(?:give|put|place)\\s+a\\s+(?:phone\\s+)?call\\s+to\\s+(.+?)\\s+" + LATER + "$", "remind me $2 to call $1"},
            {"^(?:give|put|place)\\s+a\\s+(?:phone\\s+)?call\\s+to\\s+(?!.*\\b(?:later|tomorrow|tonight|today|baad mein|kal)\\b)(.+)$", "call $1"},
            {"^call\\s+of\\s+duty(?:\\s+mobile)?$", "open call of duty"},
            // "call ravi at 5 pm" / "call amma in 10 minutes": a reminder to call then, never a call now to "ravi at 5 pm"
            // (never "phone silent at 10 pm" / "ring alarm at 6": not a person; "call ravi at 5 pm on whatsapp" keeps "on whatsapp" with the call; "... sharp" is dropped; "... and turn on wifi" is left to the usual call, which asks first)
            // "call ravi today" / "call ravi in the morning" / "call ravi this evening": a reminder to call then (bare "today" is this evening)
            {"^(?:call|ring|phone)\\s+" + CALLEE + "\\s+(?:later\\s+)?today(?:\\s+(?:itself|only|sometime|anytime))?$", "remind me this evening to call $1"},
            {"^(?:call|ring|phone)\\s+" + CALLEE + "\\s+(?:today|this)\\s+(morning|afternoon|evening)$", "remind me this $2 to call $1"},
            {"^(?:call|ring|phone)\\s+" + CALLEE + "\\s+(in\\s+the\\s+(?:morning|afternoon|evening)|at\\s+night|in\\s+the\\s+night)$", "remind me $2 to call $1"},
            {"^(?:call|ring|phone)\\s+" + CALLEE + "\\s+today\\s+night$", "remind me tonight to call $1"},
            {"^(?:call|ring|phone)\\s+((?!(?:me|him|her|them|us|back|of|silent|silence|lock|tone|mode|off|on|restart|reboot|vibrate|vibration|charge|charging|recording|alarms?|dnd|mute|unmute|ringer|ringtone|switch|shut|battery|screen|volume|logs?|history|waiting|settings|bell|data|wifi|hotspot|bluetooth|torch|power)\\b)[a-z]+(?:\\s+(?!(?:tomorrow|today|tonight|in|at|after|on)\\b)[a-z]+)??)\\s+on\\s+(whatsapp|whats app|video|speaker)\\s+(?!.*\\b(?:and|then|aur|phir)\\b)(?!.*\\bon\\s+(?!(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b))" + LATER + "$", "remind me $3 to call $1 on $2"},
            {"^(?:call|ring|phone)\\s+((?!(?:me|him|her|them|us|back|of|silent|silence|lock|tone|mode|off|on|restart|reboot|vibrate|vibration|charge|charging|recording|alarms?|dnd|mute|unmute|ringer|ringtone|switch|shut|battery|screen|volume|logs?|history|waiting|settings|bell|data|wifi|hotspot|bluetooth|torch|power)\\b)[a-z]+(?:\\s+(?!(?:tomorrow|today|tonight|in|at|after|on)\\b)[a-z]+)??)\\s+(?!.*\\b(?:and|then|aur|phir)\\b)((?:tomorrow|today|tonight|in\\s+\\d+|at\\s+\\d+|after\\s+\\d+)\\b.*?)\\s+on\\s+(whatsapp|whats app|video|speaker)$", "remind me $2 to call $1 on $3"},
            {"^(video|whatsapp|whats app)\\s+call\\s+((?!(?:me|him|her|them|us|back|of|silent|silence|lock|tone|mode|off|on|restart|reboot|vibrate|vibration|charge|charging|recording|alarms?|dnd|mute|unmute|ringer|ringtone|switch|shut|battery|screen|volume|logs?|history|waiting|settings|bell|data|wifi|hotspot|bluetooth|torch|power)\\b)[a-z]+(?:\\s+(?!(?:tomorrow|today|tonight|in|at|after|on)\\b)[a-z]+)??)\\s+(?!.*\\b(?:and|then|aur|phir)\\b)(?!.*\\bon\\s+(?!(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b))" + LATER + "$", "remind me $3 to $1 call $2"},
            {"^(?:call|ring|phone)\\s+((?!(?:me|him|her|them|us|back|of|silent|silence|lock|tone|mode|off|on|restart|reboot|vibrate|vibration|charge|charging|recording|alarms?|dnd|mute|unmute|ringer|ringtone|switch|shut|battery|screen|volume|logs?|history|waiting|settings|bell|data|wifi|hotspot|bluetooth|torch|power)\\b)[a-z]+(?:\\s+(?!(?:tomorrow|today|tonight|in|at|after|on|and|then|aur|phir|to)\\b)[a-z]+){0,2}?)\\s+(?!.*\\b(?:and|then|aur|phir)\\b)(?!.*\\bon\\s+(?!(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b))((?:tomorrow|today|tonight|in\\s+\\d+|at\\s+\\d+|after\\s+\\d+)\\b.*?)(?:\\s+sharp)?(\\s+(?:about|regarding)\\s+\\S.*|\\s+(?:urgently|without fail|asap|immediately))?$", "remind me $2 to call $1$3"},
            {"^(?:add|put|write)\\s+(.+?)\\s+(?:to|on|in|into|onto)\\s+(?:the\\s+|my\\s+)?list$", "add $1 to my shopping list"},
            {"^(?:remove|delete|take|cross|strike)\\s+(.+?)\\s+(?:off|from|out of)\\s+(?:the\\s+|my\\s+)?list$", "remove $1 from my shopping list"},
            {"^(?:call|dial|ring|phone)\\s+(?:to\\s+)?(.+?)'s\\s+(?:(?:mobile|phone|cell)\\s+)?(?:number|mobile|phone|cell)$", "call $1"},
            {"^(?:send\\s+(?:a\\s+)?)?(?:whatsapp|whats app)(?:\\s+(?:message|msg|text))?\\s+to\\s+(\\S+)\\s+(" + I_WORDS + ")$", "send whatsapp message to $1 saying $2"},
            {"^send\\s+(?:a\\s+)?(?:message|msg|text)\\s+to\\s+(\\S+)\\s+(" + I_WORDS + ")$", "send message to $1 saying $2"},
            {"^(?:send\\s+(?:an?\\s+)?)?sms\\s+(?:to\\s+)?(\\S+)\\s+(" + I_WORDS + "|(?:call|ring)\\s+me\\b.*|reached\\b.*)$", "send sms to $1 saying $2"},
            {"^(?:message|msg|text)\\s+(?!" + NOT_NAME + ")([a-z]+)$", "send message to $1"},
            {"^sms\\s+(?!" + NOT_NAME + ")([a-z]+)$", "send sms to $1"},
            {"^(?:whatsapp|whats app|message|msg)\\s+(?:karo|kar do|bhejo|bhej do)\\s+(\\S+)\\s+(?:ko|ku)\\s+(?:ki\\s+|ke\\s+)?(.+)$", "send whatsapp message to $1 saying $2"},
            {"^timer\\s+(\\d+\\s*(?:minutes?|mins?|seconds?|secs?|hours?|ghante|ghanta))\\s+(?:ka|ki|ke liye)\\s+(?:lagao|laga do|laga dena|set karo|set kar do|chalu karo|start karo|lagana)$", "set a timer for $1"},
            {"^(?:set\\s+(?:a\\s+)?)?reminder\\s+(?:for\\s+)?((?:tomorrow|today|tonight)\\s+(?:at\\s+)?\\d{1,2}(?::\\d{2})?\\s*(?:am|pm))\\s+(?:for\\s+|to\\s+|about\\s+)?(.+)$", "remind me $1 to $2"},
            {"^(on|off)\\s+(?:the\\s+|my\\s+)?(torch|flashlight|flash light|wifi|wi-fi|bluetooth|hotspot|mobile data|data|location|gps|dnd|do not disturb|airplane mode|flight mode|aeroplane mode|auto rotate|rotation|battery saver|dark mode)$", "turn $1 the $2"},
            {"^(?:sound|aawaz)\\s+(?:thoda\\s+)?(?:badhao|badha do|tez karo|tez kar do|zyada karo|badhaiye)$", "volume up"},
            {"^(?:sound)\\s+(?:thoda\\s+)?(?:kam karo|kam kar do|ghatao|ghata do|dheere karo|dheema karo)$", "volume down"},
            {"^brightness\\s+(?:full|poori|puri|max|maximum)\\s+(?:karo|kar do|kardo)$", "max brightness"},
            {"^(?:abhi\\s+)?(?:time|samay|tym|tyme)\\s+(?:batao|bata do|bolo|bataiye|kitna hua|kitne baje hain|kya ho raha hai)$", "what time is it"},
            {"^(?:aaj\\s+(?:ki\\s+)?)?(?:date|tareekh|tarikh)\\s+(?:batao|bata do|bolo|bataiye)$", "what's the date"},
            {"^(?:(?:paas|pass|nazdeek|najdeek)\\s+(?:mein|me|ka|ki|wala|wali)\\s+|nazdeeki\\s+|sabse\\s+(?:paas|nazdeek)\\s+(?:ka|ki|wala|wali)\\s+)?(" + PLACES + ")\\s+(?:kahan|kaha|kidhar|kahaan)\\s+(?:hai|he|h|milega|milegi)$", "nearest $1"},
            {"^(?:mera\\s+|meri\\s+|my\\s+)?(.+?)\\s+(?:ki\\s+taraf|ke\\s+liye|tak)\\s+(?:navigate|navigation|rasta|raasta|route)\\s+(?:karo|kar do|dikhao|dikha do|batao|chalu karo|start karo|lagao)$", "navigate to $1"},
            {"^note\\s+(?:this|that|it)\\s+down\\s+(.+)$", "take a note $1"},
            {"^call\\s+(\\S+)\\s+garu$", "call $1"},
            {"^(\\S+a)ku\\s+(?:phone|call|fone)\\s+(?:chey|cheyyi|cheyi|cheyandi|kalupu)$", "call $1"},
            {"^" + THINGS + "\\s+(?:veyyi|veyi|vey|veyandi|aan\\s+cheyyi|aan\\s+chey|on\\s+chey)$", "turn on $1"},
            {"^" + THINGS + "\\s+(?:aarpu|arpu|aarpey|aapu|aapey|aapandi|aapeyi|off\\s+chey|band\\s+cheyyi)$", "turn off $1"},
            {"^volume\\s+(?:taggiyyi|taggiyi|tagginchu|tagginchandi|thaggiyyi|thaggiyi|thagginchandi)$|^volume\\s+decrease$", "volume down"},
            {"^volume\\s+increase$", "volume up"},
            {"^(?:send\\s+(?:a\\s+)?)?(?:whatsapp|whats app|message|msg|text)\\s+to\\s+(?!" + NOT_NAME + ")([a-z]+)$|^whatsapp\\s+(?!" + NOT_NAME + ")([a-z]+)$", "send message to $1$2"},
            {"^(?:send\\s+(?:a\\s+)?)?(?:message|msg|text)\\s+to\\s+(\\S+)\\s+(" + I_WORDS + ")$|^send\\s+(?:a\\s+)?(?:whatsapp|whats app)\\s+(?!to\\b)(\\S+)\\s+(" + I_WORDS + ")$", "send message to $1$3 saying $2$4"},
            {"^play\\s+(?:the\\s+)?(next|previous)(?:\\s+one)?$", "$1 song"},
            {"^timer\\s+(?:of|for)\\s+(\\d.*)$", "set a timer for $1"},
            {"^(?:set\\s+(?:a\\s+)?)?reminder\\s+(at\\s+\\d{1,2}(?::\\d{2})?\\s*(?:am|pm))\\s+(?:to\\s+|for\\s+|about\\s+)?(.+)$", "remind me $1 to $2"},
            {"^today'?s?\\s+date$", "what's the date"},
            {"^(\\S+(?:\\s+\\S+)?)\\s+(?:ko|ku)\\s+(?:sms|text)\\s+(?:karo|kar do|kardo|bhejo|bhej do)$", "send sms to $1"},
            {"^(?:ringer|ringtone|phone\\s+ki\\s+ring)\\s+(?:on|chalu|wapas\\s+on)\\s+(?:karo|kar do|kardo)$", "ringer normal"},
            {"^brightness\\s+(?:thoda\\s+aur|thoda|aur)\\s+(?:badhao|badha do|tez karo|zyada karo)$", "increase brightness"},
            {"^brightness\\s+(?:thoda\\s+aur|thoda|aur)\\s+(?:kam karo|kam kar do|ghatao|ghata do)$", "decrease brightness"},
            {"^(?:nearest|nearby|near by)\\s+(.+?)\\s+(?:dikhao|dikha do|batao|bata do|dhundo|dhoondo|khojo)$", "nearest $1"},
            {"^(?:paas|pass|nazdeek|najdeek)\\s+(?:mein|me|ka|ki|wala|wali)\\s+(" + PLACES + ")$", "nearest $1"},
            {"^(\\d+)\\s+(?:ghante|ghanta|ghanton)\\s+ka\\s+timer(?:\\s+(?:lagao|laga do|set karo|set kar do|chalu karo|start karo))?$", "set a timer for $1 hours"},
            {"^(?:saare|sare|sab|sabhi|all)\\s+alarms?\\s+(?:delete|hatao|hata do|cancel|band)(?:\\s+(?:karo|kar do|kardo))?$", "delete all alarms"},
            {"^note\\s+(?:karo|kar lo|kar do|karlo|kardo)\\s+(?:ki\\s+)?(.+)$", "take a note $1"},
            {"^(?:phone|mobile)\\s+(?:ka\\s+|ki\\s+|mein\\s+|me\\s+)?(?:charge|charging|battery)\\s+(?:kitna|kitni|kitne)\\s+(?:hai|he|h|bacha hai|bachi hai|baki hai)$", "how much battery is left"},
            {"^(?:missed\\s+calls?|miss\\s+calls?)\\s+(?:dikhao|dikha do|batao|bata do|padho|sunao)$", "who called me"},
            {"^alarm\\s+set\\s+((?:for|at)\\s+.+)$", "set alarm $1"},
            {"^(?:show|list|read|check)\\s+(?:me\\s+)?(?:all\\s+)?(?:my|the)\\s+alarms$", "what alarms do i have"},
            {"^show\\s+(?:me\\s+)?(?:the\\s+)?(?:nearby|near by)\\s+(.+)$", "nearby $1"},
            {"^(?:how(?:'s|s| is)\\s+(?:the\\s+)?)?traffic\\s+(?:to|towards|for)\\s+(?:my\\s+)?(.+)$|^is\\s+there\\s+(?:any\\s+)?traffic\\s+(?:on\\s+the\\s+way|on\\s+my\\s+way)\\s+(?:to\\s+)?(?:my\\s+)?(.+)$", "how long to reach $1$2"},
            {"^(?:weather|mausam)\\s+kaisa\\s+(?:hai|rahega|hoga|he)\\s+kal$|^kal\\s+(?:ka\\s+)?(?:weather|mausam)\\s+(?:kaisa\\s+)?(?:hai|rahega|hoga|batao)$", "weather tomorrow"},
            {"^kal\\s+(?:barish|baarish|baarish|rain)\\s+(?:hogi|aayegi|ayegi|hoga)(?:\\s+kya)?$", "will it rain tomorrow"},
            {"^(?:aaj\\s+)?(?:barish|baarish|rain)\\s+(?:hogi|aayegi|ayegi|hoga)(?:\\s+kya)?(?:\\s+aaj)?$", "will it rain today"},
            {"^(?:what(?:'s|s| is)\\s+(?:the\\s+)?)?humidity(?:\\s+(?:today|now|outside|right now))?$", "what's the weather"},
            {"^today\\s+is\\s+which\\s+day$|^today\\s+which\\s+day$", "what day is it"},
            {"^(?:restart|reboot|switch\\s+off|turn\\s+off|power\\s+off|shut\\s+down)\\s+(?:the\\s+|my\\s+)?(?:phone|mobile)$", "power menu"},
            // Names of two or three words before a message said without "saying" (one-word names are read above)
            {"^(?:send\\s+(?:an?\\s+)?)?(?:whatsapp|whats app)(?:\\s+(?:message|msg|text))?\\s+(?:to\\s+)?" + NAME + "\\s+" + MSG + "$", "send whatsapp message to $1 saying $2"},
            {"^(?:send\\s+(?:an?\\s+)?)?(?:message|msg|text)\\s+(?:to\\s+)?" + NAME + "\\s+" + MSG + "$", "send message to $1 saying $2"},
            {"^(?:send\\s+(?:a\\s+)?)?(?:whatsapp|whats app|message|msg|text)\\s+to\\s+((?!" + NOT_NAME_WORD + ")[a-z]+\\s+(?!" + NOT_NAME_WORD + ")[a-z]+)$", "send message to $1"},
            {"^(?:send\\s+(?:an?\\s+)?)?sms\\s+(?:to\\s+)?" + NAME + "\\s+" + MSG + "$", "send sms to $1 saying $2"},
            // Plain wishes: "i want to listen to some music", "i wanna hear arijit singh", "mujhe station jana hai"
            {"^(?:i\\s+(?:want|wanna|would like|'d like)\\s+(?:to\\s+)?)?(?:hear|read|listen\\s+to|know|get)\\s+(?:the\\s+|today's\\s+|the\\s+latest\\s+|some\\s+)?(?:news|headlines)$", "what's the news"},
            {"^(?:i\\s+(?:want|wanna|would like|'d like)\\s+(?:to\\s+)?)?(?:listen\\s+to|hear)\\s+(?:some\\s+|a\\s+few\\s+|good\\s+)?(?:music|songs?)$", "play music"},
            {"^(?:i\\s+(?:want|wanna|would like|'d like)\\s+(?:to\\s+)?)?(?:listen\\s+to|hear)\\s+(?!(?:me|this|that|him|her|it|them|you|us|the\\s+news|news|what|my|the\\s+message|messages?|the\\s+call|calls?)\\b)(?:some\\s+)?(.{2,40}?)(?:\\s+(?:songs?|music))?$", "play $1 songs"},
            {"^(?:open|start)\\s+(?:the\\s+)?camera\\s+(?:in|on)\\s+video\\s+mode$|^(?:switch|change)\\s+(?:the\\s+)?camera\\s+to\\s+video$", "record a video"},
            {"^(?:make|create|build)\\s+(?:me\\s+)?(?:a\\s+)?playlist\\s+for\\s+(?:my\\s+|a\\s+|the\\s+)?(workout|gym|road trip|party|study|studying|sleep|focus|running|drive|long drive|wedding|dance)$", "play some $1 music"},
            {"^(?:what(?:'s| is)|check|tell me|find)\\s+the\\s+(?:price|cost|rate)\\s+of\\s+(?:the\\s+|an?\\s+)?(.{2,40}?)\\s+on\\s+(amazon|flipkart|myntra|meesho|nykaa|ajio|blinkit|zepto|jiomart)$", "search $1 on $2"},
            {"^(?:compare|check)\\s+(?:the\\s+)?prices?\\s+(?:of|for)\\s+(?:the\\s+|an?\\s+)?(?!it$|this$|that$|them$)(.{2,40})$|^(?:what(?:'s| is)|tell me)\\s+the\\s+(?:price|cost)\\s+of\\s+(?:the\\s+|an?\\s+)?(?!it$|this$|that$|gold$|silver$|petrol$|diesel$)(.{2,40})$", "search for $1$2 price"},
            {"^(uber|ola)\\s+(?:to|for)\\s+(.+)$", "book a cab to $2 on $1"},
            {"^rapido\\s+(?:to|for)\\s+(.+)$", "book a ride to $1 on rapido"},
            {"^(?:turn\\s+on\\s+|start\\s+|switch\\s+on\\s+|put\\s+on\\s+)?(?:the\\s+)?(?:focus|study|work)\\s+mode\\s+(for\\s+.+)$", "do not disturb $1"},
            {"^ghar\\s+le\\s+chalo$|^mujhe\\s+ghar\\s+(?:jana|jaana)\\s+hai$|^(?:naaku|nenu)\\s+intiki\\s+(?:vellali|vellaali)$", "navigate to home"},
            {"^mujhe\\s+(.{2,30}?)\\s+(?:jana|jaana)\\s+hai\\s+(?:ek\\s+)?(?:cab|taxi|auto|gaadi)\\s+(?:book\\s+karo|book\\s+kar\\s+do|bulao|mangao)$", "book a cab to $1"},
            {"^mujhe\\s+(?!kuch\\b|bahar\\b|kahin\\b)(.{2,30}?)\\s+(?:jana|jaana)\\s+hai$", "navigate to $1"},
            // "open X and do Y" that is one job in X ("open the calculator and add 25 and 30", "open swiggy and order biryani"); MultiTask keeps it whole.
            {"^open\\s+(?:the\\s+)?(?:calculator|calc)\\s+(?:app\\s+)?and\\s+((?:add|calculate|multiply|divide|subtract)\\b.+|(?:what(?:'s| is)\\s+)?\\d.+)$", "$1"},
            {"^open\\s+(swiggy|zomato|zepto|blinkit|instamart|bigbasket|big basket|amazon|flipkart|myntra|meesho|nykaa|ajio|jiomart|dmart)\\s+(?:app\\s+)?and\\s+(?:order|buy|get|search(?:\\s+for)?|find|look\\s+for)\\s+(?:some\\s+|a\\s+|an\\s+)?(.+)$", "order $2 on $1"},
            {"^(?:what(?:'s| is)\\s+)?(?:the\\s+|today's\\s+)?(gold|silver)\\s+(?:rate|price)(?:\\s+(?:today|now))?(?:\\s+in\\s+([a-z ]{2,20}))?(?:\\s+today)?$", "search for $1 rate today $2"},
            {"^(?:what(?:'s| is)\\s+(?:the\\s+)?|tell me the\\s+|show me the\\s+|check the\\s+)?(?:live\\s+)?(cricket|ipl|india|football|kabaddi|test match|odi|t20)(?:\\s+match)?\\s+score(?:\\s+(?:now|today|right now))?$", "search for $1 score today"},
            {"^(book|get|call)\\s+(?:me\\s+)?(?:a\\s+)?(cab|taxi|ride|uber|ola|rapido|auto)\\s+(home|office|to work|back home)$", "$1 a $2 to $3"},
            {"^(?:make|put|keep)\\s+(?:my\\s+|the\\s+)?phone\\s+(?:on\\s+)?(?:vibrate|vibration)(?:\\s+only|\\s+mode)?$|^vibrate only$", "vibrate mode"},
            {"^(?:what is this|what's this|identify this|which)\\s+(object|thing|plant|flower|tree|insect|bug|bird|animal|dog breed|breed|leaf|mushroom|product)(?:\\s+is this)?$|^(?:identify|scan)\\s+(?:this\\s+)?(?:object|plant|flower|tree|insect|bird|product)$", "open google lens"},
            {"^(?:help me|i (?:need|want) to|let me)\\s+(?:focus|concentrate|study|work in peace)$", "turn on do not disturb for 1 hour"},
            {"^(?:(?:help me|i (?:need|want) to|let me)\\s+)?(?:focus|concentrate|study|work in peace)\\s+for\\s+(an hour|half an hour|\\d{1,3}\\s+(?:minutes?|hours?))$", "turn on do not disturb for $1"},
            {"^(?:the\\s+|my\\s+)?(?:sound|volume|music|audio|phone)\\s+is\\s+(?:too|very|so)\\s+(?:low|soft|quiet)$", "volume up"},
            {"^(?:the\\s+|my\\s+)?(?:sound|volume|music|audio|phone)\\s+is\\s+(?:too|very|so)\\s+(?:loud|high)$", "volume down"},
            {"^(?:my\\s+|the\\s+)?(?:screen|display|phone)\\s+is\\s+(?:too|very|so)\\s+(?:dark|dim)$", "brightness up"},
            {"^i(?:'m| am)\\s+(?:leaving|heading|going|off)\\s+(?:for|to)\\s+(?:work|the office|office)(?:\\s+now)?$", "how long to reach office"},
            {"^(?:plan|organi[sz]e)\\s+my\\s+day$|^what(?:'s| is)\\s+my\\s+plan\\s+(?:for\\s+)?today$", "what's on my calendar today"},
            {"^(?:call|return|ring)\\s+(?:back\\s+)?(?:my\\s+|the\\s+)?(?:last\\s+)?missed\\s+call(?:er)?(?:\\s+back)?$|^call\\s+back\\s+(?:the\\s+|my\\s+)?(?:last\\s+)?missed\\s+call(?:er)?$", "call back"},
            {"^what\\s+(?:should|shall|do)\\s+i\\s+wear(?:\\s+(today|tomorrow))?$", "what's the weather $1"},
            {"^(?:what|which)\\s+day\\s+(?:is|will be|is it|will it be)(?:\\s+on)?\\s+((?:\\d{1,2}(?:st|nd|rd|th)?\\s+[a-z]+|[a-z]+\\s+\\d{1,2}(?:st|nd|rd|th)?)(?:\\s+\\d{4})?|christmas|new year(?:'s day)?|republic day|independence day|gandhi jayanti|valentine's day|children's day)(?:\\s+(?:this|next)\\s+year)?$", "what day is $1"},
            {"^search\\s+(youtube|google|amazon|flipkart|myntra|meesho|swiggy|zomato|spotify|instagram|chrome|maps|google maps|play store|wikipedia|netflix|hotstar|jiohotstar|prime video|x|twitter)\\s+for\\s+(.+)$", "search for $2 on $1"},
            {"^(?:find|search(?:\\s+for)?|look for|show me)\\s+((?:cheap(?:est)?\\s+)?(?:flights?|flight tickets?|trains?|buses?|bus tickets?|hotels?)\\s+(?:from|to|in)\\s+.+)$", "google $1"},
            {"^(?:check\\s+(?:my\\s+)?)?pnr(?:\\s+status)?(?:\\s+(?:of|for))?\\s+(\\d[\\d ]{8,12}\\d)$", "search for pnr status $1"},
            {"^(?:what(?:'s| is)\\s+)?trending\\s+on\\s+(?:twitter|x)(?:\\s+(?:today|now))?$", "search for trending on x"},
            {"^(?:whats|what's|what is|tell me)\\s+my\\s+(?:schedule|plan|plans|agenda|calendar)(?:\\s+(?:for\\s+)?(today|tomorrow|this week))?$", "what's on my calendar $1"},
            {"^(?:ivala|eeroju|ee roju)\\s+(?:naa\\s+)?(?:schedule|plan|meetings?)\\s+(?:enti|emiti|em undi)$", "what's on my calendar today"},
            {"^(?:repu)\\s+(?:naa\\s+)?(?:schedule|plan|meetings?)\\s+(?:enti|emiti|em undi)$", "what's on my calendar tomorrow"},
            {"^(?:mera|meri)\\s+(?:phone|mobile)\\s+(?:kho gaya|kho gayi|gum ho gaya|nahi mil raha)(?:\\s+hai)?$|^naa\\s+(?:phone|mobile)\\s+(?:kanipinchatledu|kanipistaledu)$", "find my phone"},
            {"^(?:naa|na|mera|meri)\\s+(?:phone|mobile)\\s+(?:heat|vedi|veadi)\\s+(?:avtundi|avutundi|ayyindi)$", "is my phone hot"},
            {"^(?:mute|silence)\\s+(?:everything|all|the phone|my phone)\\s+(?:until|till)\\s+(?:the\\s+)?morning$|^(?:silent|silent mode|do not disturb|dnd)\\s+(?:until|till)\\s+(?:the\\s+)?morning$", "turn on do not disturb until 7 am"},
            {"^(?:(?:put\\s+(?:my\\s+|the\\s+)?phone\\s+(?:on|in)\\s+)?silent(?:\\s+mode)?|(?:turn on\\s+)?(?:do not disturb|dnd))\\s+(?:for|during)\\s+(?:the|my|this)\\s+meeting$", "turn on do not disturb for 1 hour"},
            {"^(?:(?:add|set up|setup|register|change|remove|delete|turn on|turn off|enable|disable|open|use)\\s+)?(?:a\\s+|my\\s+|the\\s+|new\\s+|another\\s+)*(?:fingerprints?|finger print|face unlock|face id|face recognition|screen lock|lock screen (?:password|pin|pattern|settings)|(?:phone|screen) (?:lock )?(?:password|pin|pattern))(?:\\s+(?:settings|lock|unlock))?$", "open security settings"},
            {"^(?:open|show|use|put)\\s+(?:two|2)\\s+apps\\s+(?:side by side|together|at once|at the same time)$|^(?:use|open|start)\\s+(?:the\\s+)?(?:split screen|multi window|multiwindow)(?:\\s+mode)?$", "split screen"},
            {"^(?:turn on|turn off|enable|disable|hide|remove)\\s+(?:the\\s+)?battery percentage(?:\\s+in (?:the )?status bar)?$|^(?:show|hide|put)\\s+(?:the\\s+)?battery percentage\\s+(?:in|on|from)\\s+(?:the\\s+)?(?:status bar|top|notification bar)$", "open battery settings"},
            {"^(?:what(?:'s| is)\\s+(?:the\\s+)?|tell me\\s+(?:the\\s+)?|check\\s+(?:the\\s+)?)?((?:petrol|diesel|cng|lpg|gas cylinder|gold|silver|onion|tomato)\\s+(?:price|prices|rate|rates)(?:\\s+(?:today|now|in [a-z ]{2,20}|in [a-z ]{2,20} today))?)$", "google $1"},
            {"^(?:what are your features|what features do you have|(?:list|tell me)(?: all)? your features|(?:show|tell) me what you can do|how (?:do|can|should) i use you|what do you know how to do)$", "what can you do"},
            {"^remind me\\s+(?:at|during|after)\\s+lunch(?:\\s*time)?\\s+to\\s+(.+)$", "remind me at 1 pm to $1"},
            {"^remind me\\s+(?:at|during|after)\\s+dinner(?:\\s*time)?\\s+to\\s+(.+)$", "remind me at 8 pm to $1"},
            {"^(?:send|share)\\s+(?:my\\s+)?eta\\s+(?:to|with)\\s+([a-z]+(?:\\s+[a-z]+)?)$|^(?:send|share)\\s+([a-z]+(?:\\s+[a-z]+)?)\\s+my\\s+eta$", "send my location to $1$2"},
            {"^(?:read|say|tell me)\\s+(?:the\\s+)?caller(?:'s)?\\s+name$|^who(?:'s| is)\\s+calling(?:\\s+me)?(?:\\s+now)?$", "who is this calling"},
            {"^(?:play\\s+(?:it|this|the music|the song)\\s+(?:a\\s+(?:bit|little)\\s+)?louder|turn\\s+(?:it|this|the music)\\s+up(?:\\s+a\\s+(?:bit|little))?)$", "louder"},
            {"^reply\\s+to\\s+(?:this|that|the|his|her|their)(?:\\s+(?:last|latest|new))?\\s+(?:message|msg|text|chat)\\s+(?:saying|with|that)\\s+(.+)$", "reply saying $1"},
            {"^copy\\s+(?:this|that|the|all the|all of the|all this)\\s+(?:text|message|words)$", "copy"},
            {"^(?:send|tell|text|message|whatsapp)\\s+((?!(?:me|him|her|us|them|to|a)\\b)[a-z]+(?:\\s+(?!saying\\b)[a-z]+)?)\\s+(thanks|thank you(?:\\s+so much)?|thanks a lot)$", "send message to $1 saying $2"},
            {"^(?:read|say|give)\\s+(?:me\\s+)?(?:the\\s+)?(?:weather|weather report|forecast)(?:\\s+(?:today|for today))?$", "what's the weather today"},
            {"^(?:what|which)\\s+reminders\\s+(?:do i have|have i got|are there|are set)(?:\\s+(?:today|for today|now|set))?$|^do i have any reminders(?:\\s+today)?$", "show my reminders"},
            {"^(?:set|choose|pick)\\s+(?:a\\s+)?(?:new|different)\\s+(?:ringtone|ring tone)$", "change my ringtone"},
            {"^which\\s+day\\s+is\\s+([a-z][a-z' ]{2,30})$", "what day is $1"},
            {"^(?:i\\s+(?:lost|can't find|cant find|cannot find)\\s+my\\s+(?:phone|mobile)|my\\s+(?:phone|mobile)\\s+(?:is|got|was)\\s+(?:lost|missing)|where is my (?:phone|mobile))$", "find my phone"},
            {"^(?:find|show me|where(?:'s| is| are))\\s+(?:the\\s+|my\\s+)?(?:pdf|file|files|document|apk|download|downloads)(?:\\s+(?:i|that i)\\s+(?:just\\s+)?downloaded)?$", "open my downloads"},
            {"^(?:mujhe|mujhko|naaku|nenu)\\s+(?:padhai|padhna|focus|study|kaam|chaduvukovali|chadavali)\\s*(?:karni|karna|karne)?\\s*(?:hai|do|undi)?$", "turn on do not disturb for 1 hour"},
            {"^(?:screen|display|phone)\\s+(?:bahut|kaafi|chala|baaga)\\s+(?:dark|dim|andhera)\\s*(?:hai|undi|ga undi)?$", "brightness up"},
            {"^(?:put|keep|make|turn)\\s+(?:my\\s+|the\\s+)?phone\\s+(?:on\\s+|to\\s+)?(silent|do not disturb|dnd)\\s+(?:for\\s+the\\s+night|till\\s+(?:the\\s+)?morning|until\\s+(?:the\\s+)?morning|overnight)$|^(silent|do not disturb|dnd)\\s+(?:for\\s+the\\s+night|till\\s+morning|until\\s+morning|overnight)$", "$1$2 until 7 am"},
            {"^facetime\\s+([a-z][a-z ]{1,25})$", "video call $1"},
            {"^start\\s+(?:a\\s+)?recording$|^record\\s+(?:my\\s+)?(?:voice|audio)$", "start audio recording"},
            {"^(?:play|show|watch|put|stream)\\s+(?!music\\b|song\\b|a song\\b)[a-z0-9' ]{2,40}\\s+on\\s+(?:the\\s+|my\\s+)?(?:tv|television|smart tv|big screen)$", "cast my screen to tv"},
            {"^(?:increase|raise|turn up|put|set)\\s+(?:the\\s+)?brightness\\s+(?:to\\s+)?(?:max|maximum|full|highest|100\\s*(?:percent|%)?)$", "brightness max"},
            {"^(?:turn|switch)\\s+(on|off)\\s+(?:the\\s+)?caption$", "turn $1 captions"},
            {"^(?:do i have|have i got|is there|are there)\\s+(?:anything|something|any\\s+(?:meetings?|plans|events))(?:\\s+(?:planned|on|scheduled))?\\s+(today|tomorrow)$|^(?:am i|are we)\\s+(?:busy|free)\\s+(today|tomorrow)$", "what's on my calendar $1$2"},
            {"^(?:post|put|add|upload)\\s+(?:a\\s+|my\\s+)?(?:new\\s+)?(?:whatsapp\\s+)?status(?:\\s+(?:on|in)\\s+whatsapp)?$|^(?:check|see|show|view|watch)\\s+(?:my\\s+|the\\s+)?(?:whatsapp\\s+status(?:es)?|status(?:es)?\\s+(?:on|in)\\s+whatsapp)$", "open whatsapp status"},
            {"^my\\s+(?!name\\b)([a-z]+(?:'s)?(?:\\s+[a-z]+(?:'s)?)?)\\s+(name|birthday|anniversary|blood group|favou?rite colou?r|favou?rite food)\\s+is\\s+([a-z0-9 ]{2,40})$", "remember that my $1 $2 is $3"},
            {"^(?:from now on|henceforth|always|you can|you should)\\s*,?\\s+call me\\s+([a-z ]{2,20})$", "call me $1"},
            {"^who won\\s+(?:the\\s+|today's\\s+|yesterday's\\s+|last night's\\s+)?(cricket\\s+|ipl\\s+|india\\s+)?match\\s*(today|yesterday|last night)?$", "search for who won the $1match $2"},
            {"^(?:what(?:'s| is)\\s+(?:the\\s+)?)?(?:live\\s+)?score\\s+(?:of\\s+)?(?:the\\s+|today's\\s+)?(?:cricket\\s+|ipl\\s+|india\\s+)?match$|^(?:who is winning|who's winning)\\s+(?:the\\s+|today's\\s+)?(?:cricket\\s+|ipl\\s+|india\\s+)?match$|^(?:match|cricket)\\s+(?:ka\\s+)?score\\s+(?:kya|batao|cheppu|entha)\\s*(?:hai)?$", "search for cricket score today"},
            {"^(?:where(?:'s| is)\\s+my\\s+train|(?:live\\s+)?train\\s+(?:running\\s+)?status|(?:check\\s+)?(?:the\\s+)?running\\s+status\\s+of\\s+my\\s+train)$", "search for live train running status"},
            {"^(?:meditate|let's meditate|i want to meditate|start (?:a\\s+)?meditation)\\s+for\\s+(\\d{1,2})\\s*(?:minutes?|mins?)$", "set a timer for $1 minutes"},
            {"^(?:read|say|tell me)\\s+(?:the|that)\\s+(?:message|last message|last thing|answer)\\s+again$", "repeat that"},
            {"^remind\\s+me\\s+(?:before\\s+i\\s+(?:sleep|go\\s+to\\s+(?:bed|sleep))|before\\s+(?:bed|bedtime|sleeping)|at\\s+bedtime)\\s+to\\s+(.+)$|^remind\\s+me\\s+to\\s+(.+?)\\s+(?:before\\s+i\\s+(?:sleep|go\\s+to\\s+(?:bed|sleep))|before\\s+(?:bed|bedtime|sleeping)|at\\s+bedtime)$", "remind me at 10 pm to $1$2"},
            {"^add\\s+(\\d{1,6})\\s*(?:rupees?|rs\\.?|inr)?\\s+(?:for|on|towards)\\s+(?!my\\b)([a-z][a-z ]{1,30})$|^(?:i\\s+)?paid\\s+(\\d{1,6})\\s*(?:rupees?|rs\\.?)?\\s+(?:for|on)\\s+([a-z][a-z ]{1,30})$", "i spent $1$3 on $2$4"},
            // English asks for the short-video feeds (Hindi14 already has "reels dikhao"): AppPlaces opens the feed itself.
            {"^(?:open|show|play|start|watch|go to)\\s+(?:me\\s+)?(?:the\\s+|some\\s+)?(?:instagram\\s+|insta\\s+)?reels(?:\\s+(?:on|in)\\s+(?:instagram|insta))?$|^(?:open\\s+)?(?:instagram|insta)\\s+and\\s+(?:show|open|play|watch|start)\\s+(?:me\\s+)?reels$|^(?:instagram|insta)\\s+kholo\\s+aur\\s+reels\\s+(?:dikhao|chalao|kholo)$", "open instagram reels"},
            {"^(?:open|show|play|start|watch|go to)\\s+(?:me\\s+)?(?:the\\s+|some\\s+)?(?:youtube\\s+)?shorts(?:\\s+(?:on|in)\\s+youtube)?$|^(?:open\\s+)?youtube\\s+and\\s+(?:show|open|play|watch|start)\\s+(?:me\\s+)?shorts$", "open youtube shorts"},
            {"^(?:make|take|write|add)\\s+a\\s+note\\s+to\\s+(?!my\\b|the\\b|list\\b)(.+)$", "take a note $1"}};
    private static final Pattern[] PATTERNS = new Pattern[RULES.length];
    static { for (int i = 0; i < RULES.length; i++) PATTERNS[i] = Pattern.compile(RULES[i][0]); }
    /** For each first letter of a sentence, the rules that can match it, in order (the rest cannot, so they are skipped). */
    private static final int[][] BY_FIRST;
    static {
        String[] firsts = new String[RULES.length];
        for (int i = 0; i < RULES.length; i++) firsts[i] = RuleFirstChars.of(RULES[i][0]);
        BY_FIRST = RuleFirstChars.index(firsts);
    }

    /** The plain command for this sentence, or the sentence unchanged. */
    static String rewrite(String t) {
        for (int i : RuleFirstChars.rulesFor(BY_FIRST, t)) {
            Matcher m = PATTERNS[i].matcher(t);
            if (m.matches()) return m.replaceFirst(RULES[i][1]).trim();
        }
        String hi = Hindi14.rewrite(t); // "meri photos dikhao", "kisne call kiya tha", "neeche scroll karo"
        if (hi != null) return hi;
        return SaidInIndia.reminder(t); // "yaad dilana kal 10 baje meeting hai"
    }
}
