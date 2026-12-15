package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Everyday spoken wordings that the main rules missed or misread, each mapped straight to an action Jarvis
 * already has: "play previous track", "skip to the next song", "call back the last caller",
 * "open camera and take a photo", "get directions to charminar", "switch to vibrate", "is my phone charging".
 *
 * Whole-sentence rules only, so a sentence that already worked never changes meaning. Also a guard: "phone ko
 * silent karo" / "phone silent cheyyi" is about the ringer, never a call to someone named "silent".
 * Plain Java, unit-tested (RoundTenCommandsTest).
 */
final class SpokenEveryday {
    private SpokenEveryday() { }

    private static final String SPEAKER = "(?:speaker|speakerphone|speaker phone|loudspeaker|loud speaker)";

    /** {pattern, type, target ($1 = first group), message}. The first whole-sentence match wins. */
    private static final String[][] RULES = {
            // Music and video
            {"^(?:play|skip to|go to|jump to|switch to|move to)\\s+(?:the\\s+)?next\\s+(?:track|song|video|music)$|^(?:change|skip)\\s+(?:the|this)\\s+(?:song|track)$", "MEDIA", "next", ""},
            {"^(?:play\\s+|go\\s+back\\s+to\\s+|back\\s+to\\s+|skip\\s+back\\s+to\\s+)?(?:the\\s+)?previous\\s+(?:track|song|video)$|^previous track$", "MEDIA", "previous", ""},
            {"^(?:unpause|un pause|unpause (?:the )?(?:music|song|video)|start (?:the )?music|start playing(?: (?:the )?music)?|play (?:the )?music again"
                    + "|continue (?:the )?(?:music|song|video)|resume playback|resume playing)$", "MEDIA", "play", ""},
            {"^(?:restart|replay)\\s+(?:the|this)\\s+(?:video|song|track)$|^(?:play|start|watch)\\s+(?:it|this|the video|the song|this video|this song)\\s+(?:again\\s+)?from\\s+the\\s+(?:beginning|start)$"
                    + "|^(?:play|start)\\s+from\\s+the\\s+(?:beginning|start)$|^go\\s+(?:back\\s+)?to\\s+the\\s+(?:beginning|start)\\s+of\\s+the\\s+(?:video|song)$"
                    + "|^(?:video|song)\\s+modati\\s+nunchi\\s+(?:play cheyi|pettu)$", "MEDIA", "restart", ""},
            {"^(?:play|put on)\\s+(?:something|anything|some songs|any song|a song)$", "MEDIA", "play", ""},
            {"^(?:mute|stop|turn off|switch off|close)\\s+(?:the\\s+)?music$|^music\\s+off$", "MEDIA", "pause", ""},
            {"^(?:music|song)\\s+band$", "MEDIA", "pause", ""},
            // Volume: "turn it down", "turn the music down", "increase the music volume", "increase volume to max"
            {"^(?:turn|bring)\\s+(?:it|the music|the song|the video|the sound|music)\\s+down$|^(?:decrease|reduce|lower)\\s+(?:the\\s+)?(?:music|media|song)\\s+volume$", "VOLUME", "down", ""},
            {"^turn\\s+(?:the music|the song|the video|the sound|music)\\s+up$|^(?:increase|raise)\\s+(?:the\\s+)?(?:music|media|song)\\s+volume$", "VOLUME", "up", ""},
            {"^(?:increase|raise|turn up|put|set)\\s+(?:the\\s+)?volume\\s+(?:to\\s+)?(?:the\\s+)?(?:max|maximum|full|highest)$", "VOLUME", "max", ""},
            // "take me back" is the back button, not directions to a place called "back".
            {"^take me back$", "BACK", "", ""},
            // Calls
            {"^(?:call\\s+back|ring\\s+back|redial|return)\\s+(?:the\\s+|my\\s+)?(?:last|latest|missed)\\s+(?:caller|number|person|call|missed call)$"
                    + "|^redial\\s+(?:the\\s+|my\\s+)?last\\s+(?:number|call)$|^call\\s+(?:the\\s+)?last\\s+(?:dialed|dialled)\\s+number$"
                    + "|^call\\s+(?:the\\s+)?last\\s+(?:person|number)\\s+(?:who|that)\\s+called(?:\\s+me)?$|^return\\s+(?:the|my|that)\\s+(?:last\\s+)?missed\\s+call$"
                    + "|^call\\s+back\\s+(?:the\\s+)?(?:last\\s+)?missed\\s+call$", "CALL_BACK", "", ""},
            // "call amma and put it on speaker": the call (the speaker button only exists once it connects).
            {"^(?:call|phone|dial|ring)\\s+(.+?)\\s+and\\s+(?:put|turn|keep|switch)\\s+(?:it\\s+|the call\\s+)?(?:on\\s+)?(?:the\\s+)?" + SPEAKER + "(?:\\s+on)?$", "CALL", "$1", ""},
            {"^(?:call|phone|dial|ring)\\s+(.+?)\\s+on\\s+(?:his|her|their|the)\\s+(?:mobile|phone|cell|mobile number|number)$", "CALL", "$1", ""},
            {"^(?:start|make|place|do|begin)\\s+(?:a\\s+)?video\\s+call\\s+(?:with|to)\\s+(.+?)(?:\\s+(?:on|in|through|via)\\s+(?:whatsapp|whats app))?$", "WHATSAPP_CALL", "$1", "video"},
            // Camera
            {"^(?:open|launch|start)\\s+(?:the\\s+)?(?:front\\s+)?camera\\s+(?:and|to|then|and then)\\s+(?:take|click|capture|snap)\\s+(?:a\\s+|my\\s+)?selfie$"
                    + "|^(?:take|click|capture|snap)\\s+(?:a\\s+)?(?:photo|picture|pic)\\s+(?:with|using|from|on)\\s+(?:the\\s+)?front\\s+camera$", "PHOTO", "selfie", ""},
            {"^(?:open|launch|start)\\s+(?:the\\s+)?(?:back\\s+)?camera\\s+(?:and|to|then|and then)\\s+(?:take|click|capture|snap)\\s+(?:a\\s+)?(?:photo|picture|pic|snap)$"
                    + "|^(?:take|click|capture|snap)\\s+(?:a\\s+)?(?:photo|picture|pic)\\s+(?:with|using|from|on)\\s+(?:the\\s+)?(?:back|rear|main)\\s+camera$", "PHOTO", "photo", ""},
            {"^(?:open|launch|start)\\s+(?:the\\s+)?camera\\s+(?:and|to|then|and then)\\s+(?:record|take|shoot|start recording|make)\\s+(?:a\\s+)?video$", "VIDEO", "back", ""},
            {"^(?:take|click|capture|snap)\\s+(?:a\\s+)?(?:quick|nice|new)\\s+(photo|picture|pic|selfie)$", "PHOTO", "$1", ""},
            // Directions
            {"^(?:get|give me|show me|find|open)\\s+(?:the\\s+)?(?:directions|direction|route)\\s+(?:to|for)\\s+(.+)$|^(?:get|give me|show me)\\s+(?:the\\s+)?way\\s+(?:to|for)\\s+(.+)$|^(?:start|begin)\\s+(?:the\\s+)?navigation\\s+(?:to|for)\\s+(.+)$"
                    + "|^navigate\\s+me\\s+(?:to\\s+)?(.+)$"
                    + "|^open\\s+(?:google\\s+)?maps?\\s+(?:and|then)\\s+(?:navigate|take me|get directions|show me the way|show the way|show me the route|go)\\s+to\\s+(.+)$", "NAVIGATE", "$1", ""},
            // Phone state
            {"^(?:is\\s+(?:my\\s+|the\\s+)?(?:phone|mobile|it)\\s+(?:still\\s+)?(?:charging|charged|fully charged)|am i charging|charging status|charge status|is\\s+(?:the\\s+)?charger\\s+(?:connected|working|plugged in))$", "BATTERY", "", ""},
            {"^what\\s+(?:month|year|day of the week)\\s+is\\s+(?:it|this)(?:\\s+(?:now|today))?$|^which\\s+(?:month|year)\\s+is\\s+(?:it|this)$", "DATE", "", ""},
            {"^(silent|vibrate)$", "RINGER", "$1", ""},
            {"^lock(?:\\s+it)?$", "LOCK", "", ""},
            {"^what(?:'s| is)\\s+today$|^what(?:'s| is)\\s+the\\s+day\\s+today$", "DATE", "", ""},
            {"^(?:switch|change|go|set it)\\s+(?:to|into)\\s+(silent|vibrate|vibration|normal|ring|ringing|general)(?:\\s+mode)?$", "RINGER", "$1", ""},
            {"^(?:put|set|keep|switch)\\s+(?:the\\s+|my\\s+)?(?:phone|mobile)\\s+(?:on|in|to|into)\\s+(?:do not disturb|dnd)(?:\\s+mode)?$|^(?:switch|go)\\s+to\\s+(?:do not disturb|dnd)(?:\\s+mode)?$", "DND", "on", ""},
            // "phone ko silent karo", "phone silent cheyyi", "mobile vibrate pe daal do": the ringer, never a call.
            {"^(?:phone|mobile)\\s+(?:ko\\s+|ni\\s+|nu\\s+)?(silent|vibrate|vibration|normal|general)(?:\\s+mode)?(?:\\s+(?:pe|par|mein|me|lo|loki|on|mode))?"
                    + "(?:\\s+(?:karo|kar do|kardo|kar|kar dena|rakho|rakh do|daalo|daal do|dal do|cheyyi|chey|cheyandi|cheyyandi|pettu|pettandi|please))?$", "RINGER", "$1", ""},
            {"^(?:turn|switch)\\s+(on|off)\\s+(?:the\\s+|my\\s+)?(?:data|net)$|^(?:turn|switch)\\s+(?:the\\s+|my\\s+)?(?:data|net)\\s+(on|off)$", "TOGGLE", "mobile data", "$1"},
            {"^show\\s+me\\s+(?:my\\s+|the\\s+)?(photos|pictures|pics|gallery)$", "OPEN_APP", "$1", ""},
            {"^(?:ringer|ring|ringtone|sound profile)\\s+on$|^(?:silent|vibrate|silent mode|vibrate mode|vibration)\\s+off$|^(?:turn|switch)\\s+off\\s+(?:the\\s+)?silent$", "RINGER", "normal", ""},
            {"^(?:capture|grab)\\s+(?:the|my|this)\\s+screen$", "SCREENSHOT", "", ""},
            // Messages
            // "reply ok to ravi": a short answer to Ravi (not "ok to ravi" into whatever chat is open); "reply going to college" stays a reply.
            {"^reply\\s+(ok|okay|ok done|yes|yeah|yes done|no|nope|thanks|thank you|done|sure|fine|coming|on my way|noted|got it|haan|haan ji|nahi|will do|busy|i'm busy|i am busy|i'll call you later|i will call you later|call you later)\\s+to\\s+(?!(?:him|her|them|me|you|it|us|everyone|everybody|all|this|that|the)\\b)([a-z]+(?:\\s+[a-z]+)?)$", "SEND_MESSAGE", "$2", "$1"},
            // "last notification", "what was that notification": the newest one only, as "what was the last notification" already does.
            {"^(?:read|tell|show)\\s+(?:me\\s+)?(?:my\\s+|the\\s+)?(?:last|latest|newest|most recent)\\s+notification$|^what\\s+(?:was|is)\\s+(?:my\\s+|the\\s+)?(?:last|latest|newest)\\s+notification$"
                    + "|^(?:my\\s+|the\\s+)?(?:last|latest)\\s+notification$|^what\\s+(?:was|is)\\s+that\\s+notification$|^who\\s+(?:was|is)\\s+(?:the\\s+)?(?:last|latest)\\s+notification\\s+from$", "READ_NOTIFICATIONS", "", "last"},
            {"^who\\s+(?:messaged|texted|pinged|wrote to)\\s+me(?:\\s+(?:today|recently|just now))?$", "READ_NOTIFICATIONS", "", ""},
            {"^(?:read|check|show)\\s+(?:me\\s+)?(?:my\\s+|the\\s+)?(?:new\\s+|latest\\s+|recent\\s+)?(?:sms|smses|text messages|texts)$", "READ_NOTIFICATIONS", "sms", ""},
    };
    private static final Pattern[] PATTERNS = new Pattern[RULES.length];
    static { for (int i = 0; i < RULES.length; i++) PATTERNS[i] = Pattern.compile(RULES[i][0]); }
    /** For each first letter, the rules that can match a sentence starting with it, in order (see RuleFirstChars). */
    private static final int[][] BY_FIRST;
    static {
        String[] firsts = new String[RULES.length];
        for (int i = 0; i < RULES.length; i++) firsts[i] = RuleFirstChars.of(RULES[i][0]);
        BY_FIRST = RuleFirstChars.index(firsts);
    }

    private static final Pattern BARE_WORD = Pattern.compile("^(?:silent|vibrate|lock)$");

    /** The command for one of these wordings, or null (then the usual rules decide). */
    static VoiceCommand parse(String t) {
        if (t == null || t.isEmpty()) return null;
        if (NowPlaying.asks(t)) return new VoiceCommand(VoiceCommand.Type.INFO, "now_playing", ""); // "what song is this", "kaunsa gaana chal raha hai"
        for (int i : RuleFirstChars.rulesFor(BY_FIRST, t)) {
            Matcher m = PATTERNS[i].matcher(t);
            if (!m.matches()) continue;
            String type = RULES[i][1], target = RULES[i][2], message = RULES[i][3];
            if (target.contains("$2") || message.contains("$2")) { // two groups in one alternative
                if (m.group(1) == null || m.group(2) == null) continue;
                target = target.replace("$1", m.group(1).trim()).replace("$2", m.group(2).trim());
                message = message.replace("$1", m.group(1).trim()).replace("$2", m.group(2).trim());
            } else if (target.contains("$1") || message.contains("$1")) {
                String g = null; // the first group that took part ("$1" of whichever alternative matched)
                for (int k = 1; k <= m.groupCount() && g == null; k++) g = m.group(k);
                if (g == null || g.trim().isEmpty()) continue;
                target = target.replace("$1", g.trim());
                message = message.replace("$1", g.trim());
            }
            if (type.equals("RINGER")) target = target.equals("silent") ? "silent" : target.startsWith("vibrat") ? "vibrate" : "normal";
            VoiceCommand c = new VoiceCommand(VoiceCommand.Type.valueOf(type), target, message);
            // One bare word ("silent", "lock") may be someone else in the room: only after a clear "Hey Jarvis",
            // never in conversation mode or after an unsure wake.
            c.loose = BARE_WORD.matcher(t).matches();
            return c;
        }
        return null;
    }
}
