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
            {"^snooze (?:it|that|this)$", "snooze"},
            {"^where did i park(?:\\s+it)?$", "what did i tell you about parked"},
            {"^(?:turn|switch)\\s+off\\s+(?:the\\s+)?(?:silent|vibrate|vibration)(?:\\s+mode)?$|^(?:turn|switch)\\s+(?:the\\s+)?(?:sound|ringer)\\s+(?:back\\s+)?on$", "ringer normal"},
            {"^what did i miss$|^anything new$|^any (?:updates|news for me)$|^what's new$", "read my notifications"},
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
            {"^take\\s+me\\s+to\\s+(?:the\\s+|my\\s+)?(.+?)\\s+app$", "open $1"}};
    private static final Pattern[] PATTERNS = new Pattern[RULES.length];
    static { for (int i = 0; i < RULES.length; i++) PATTERNS[i] = Pattern.compile(RULES[i][0]); }

    /** The plain command for this sentence, or the sentence unchanged. */
    static String rewrite(String t) {
        for (int i = 0; i < RULES.length; i++) {
            Matcher m = PATTERNS[i].matcher(t);
            if (m.matches()) return m.replaceFirst(RULES[i][1]).trim();
        }
        return t;
    }
}
