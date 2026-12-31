package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Command words the speech recognizer often writes as a similar word, put back before the command is read
 * (called from {@link HeardCleanup#tidy}). Only at the start of a command, so a message's own words never change:
 * "said an alarm for 6" (set), "turn of the torch" (off), "cal amma" (call), "remained me to pay rent" (remind me),
 * "volume app" (volume up), "send message ravi saying hi" (to ravi), "phone karo ravi ko" (call ravi), "ring up amma"
 * (call amma), "shoot a message to ravi" (send), "msg ravi saying hi", "tmrw" (tomorrow). And clock words for alarms and reminders:
 * "half 7" is 7:30, "6 sharp" is 6. Plain Java, unit-tested.
 */
final class HearMisheard {
    private HearMisheard() { }

    private static final String P = "^((?:(?:hey|ok|okay|please|jarvis|kalki)\\s+)*)";
    private static final Pattern SET = Pattern.compile(P + "(?:said|sat|sit|sed)\\s+(?=(?:(?:a|an|the|my|me\\s+an?)\\s+)?(?:alarm|timer|reminder)\\b)");
    private static final Pattern OFF_FIRST = Pattern.compile(P + "(turn|switch|shut)\\s+of\\s+(?!events?\\b|fate\\b|phrase\\b)(?=\\S)");
    private static final Pattern OFF_LAST = Pattern.compile(P + "(turn|switch)\\s+((?:the\\s+|my\\s+)?[a-z-]+(?:\\s+[a-z-]+)?)\\s+of$");
    private static final Pattern CALL = Pattern.compile(P + "(?:cal|caal|coll)\\s+(?=\\S)");
    private static final Pattern REMIND = Pattern.compile(P + "(?:remained|remain|remine|remaind|remand)\\s+me\\b");
    private static final Pattern UP = Pattern.compile(P + "((?:turn\\s+(?:the\\s+)?)?(?:volume|brightness|sound))\\s+(?:app|op)$");
    private static final Pattern MESSAGE_TO = Pattern.compile(P + "((?:send|sent)\\s+(?:a\\s+)?(?:whatsapp\\s+)?(?:message|msg|text)(?:\\s+(?:message|msg))?)\\s+"
            + "(?!(?:to|saying|that|on|via|through|for|me|him|her|them|the|a|message|msg|text)\\b)([a-z]+(?:\\s+[a-z]+)?)\\s+saying\\b");

    /** "phone karo ravi ko", "call lagao amma ko": the verb said before the name (Hindi word order) is a call to that name. */
    private static final Pattern CALL_KO = Pattern.compile(P + "(?:phone|call|fone)\\s+(?:karo|kar do|kardo|lagao|laga do|lagado|kijiye|karna|milao|mila do)\\s+"
            + "(?!(?:mujhe|mere|mera|use|usko|unko|isko)\\b)([a-z]+(?:\\s+[a-z]+)?)\\s+(?:ko|ku)$");

    /** "put an alarm for 6", "keep alarm at 6" (Indian English), "alarm keep at 6 am", "keep a timer of 5 minutes": set. */
    private static final Pattern KEEP_ALARM = Pattern.compile(P + "(?:put|keep|kept|place|create|add)\\s+(?:an?\\s+|the\\s+|my\\s+|one\\s+)?(alarm|timer)\\b"
            + "(?!\\s+(?:off|on|sound|tone|ringtone|volume|running|going|ringing|louder|quieter|softer|again)\\b)");
    /** "fix an alarm for 6" / "make a timer of 5 minutes" only with a time after: "fix the alarm", "make the alarm louder" keep their words. */
    private static final Pattern FIX_ALARM = Pattern.compile(P + "(?!make\\s+(?:my|the)\\s+alarm\\s+\\d)(?:fix|make)\\s+(?:an?\\s+|the\\s+|my\\s+|one\\s+)?(alarm|timer)\\b(?=\\s+(?:for|at|of|in|by)\\s|\\s+\\d)");
    private static final Pattern ALARM_KEEP = Pattern.compile(P + "(alarm|timer)\\s+(?:keep|put|kept)\\s+(?=(?:at|for|of)\\s)");
    private static final Pattern TIMER_OF = Pattern.compile("^(.*\\bset an? timer) of (?=\\d)");

    private static final Pattern RING_UP = Pattern.compile(P + "(?:ring\\s+up|phone\\s+up)\\s+(?!(?:me|him|her|them)\\b)(?=\\S)");
    private static final Pattern SHOOT = Pattern.compile(P + "(?:shoot|ping|fire\\s+off|drop)\\s+(?:a\\s+|an\\s+)?(?:quick\\s+)?(?:whatsapp\\s+)?(message|msg|text)\\s+to\\s+");
    private static final Pattern MESSAGE_WORDS = Pattern.compile("\\b(?:message|msg|text|whatsapp|saying|tell|email|mail|sms|note|write)\\b");
    /** "volume dawn" (down); "turn on the touch" / "touch light off" (torch, often heard as touch). */
    private static final Pattern DOWN = Pattern.compile(P + "((?:turn\\s+(?:the\\s+)?)?(?:volume|brightness|sound))\\s+(?:dawn|done|town|don)$");
    private static final Pattern TOUCH = Pattern.compile(P + "((?:turn|switch)\\s+(?:on|off)\\s+(?:the\\s+|my\\s+)?)touch(?:\\s+light)?$");
    private static final Pattern TOUCH_LAST = Pattern.compile(P + "(?:the\\s+)?touch(?:\\s+light)?\\s+(on|off|on karo|off karo|band karo|jalao|bujhao|on cheyi|off cheyi)$");
    private static final Pattern MSG = Pattern.compile(P + "msg\\s+(?=\\S+(?:\\s+\\S+)?\\s+saying\\b)");

    /** The command words put right; anything else unchanged. Expects the lowercase, tidied words. */
    static String fix(String t) {
        if (t == null || t.isEmpty()) return t == null ? "" : t;
        t = SET.matcher(t).replaceFirst("$1set ");
        t = OFF_FIRST.matcher(t).replaceFirst("$1$2 off ");
        t = OFF_LAST.matcher(t).replaceFirst("$1$2 $3 off");
        t = CALL.matcher(t).replaceFirst("$1call ");
        t = REMIND.matcher(t).replaceFirst("$1remind me");
        t = UP.matcher(t).replaceFirst("$1$2 up");
        t = KEEP_ALARM.matcher(t).replaceFirst("$1set a $2");
        t = FIX_ALARM.matcher(t).replaceFirst("$1set a $2");
        t = ALARM_KEEP.matcher(t).replaceFirst("$1set a $2 ");
        t = t.replaceFirst("^((?:(?:hey|ok|okay|please|jarvis|kalki)\\s+)*)set a alarm\\b", "$1set an alarm");
        t = TIMER_OF.matcher(t).replaceFirst("$1 for ");
        t = RING_UP.matcher(t).replaceFirst("$1call ");
        t = SHOOT.matcher(t).replaceFirst("$1send a message to ");
        t = MSG.matcher(t).replaceFirst("$1message ");
        t = DOWN.matcher(t).replaceFirst("$1$2 down");
        t = TOUCH.matcher(t).replaceFirst("$1$2torch");
        t = TOUCH_LAST.matcher(t).replaceFirst("$1torch $2");
        if (!MESSAGE_WORDS.matcher(t).find()) // a message's own words stay as said ("see you tmrw")
            t = t.replaceAll("\\b(?:tmrw|tmrrw|tmrow|tmr|2moro|2morrow|2mrw)\\b", "tomorrow").replaceAll("\\btonite\\b", "tonight")
                    .replaceAll("\\bblue tooth\\b", "bluetooth").replaceAll("\\bspot if (?:i|y)\\b", "spotify");
        t = CALL_KO.matcher(t).replaceFirst("$1call $2");
        t = MESSAGE_TO.matcher(t).replaceFirst("$1$2 to $3 saying");
        return t;
    }

    private static final String HOUR = "(\\d{1,2}|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve)";
    private static final Pattern HALF = Pattern.compile("\\b(at|for|by|around|till|until)\\s+half\\s+" + HOUR
            + "\\b(?!\\s*(?:an?\\s+)?(?:hours?|hrs?|minutes?|mins?|seconds?|past|of|and)\\b)");
    private static final Pattern SHARP_BEFORE = Pattern.compile("\\b(at|for|by)\\s+sharp\\s+(?=\\d|" + HOUR.substring(1, HOUR.length() - 1) + "\\b)");
    private static final Pattern SHARP_AT = Pattern.compile("\\bsharp\\s+(at|by)\\s+(?=\\d|" + HOUR.substring(1, HOUR.length() - 1) + "\\b)");
    private static final Pattern SHARP_AFTER = Pattern.compile("\\b(\\d{1,2}(?::\\d{2})?|" + HOUR.substring(1, HOUR.length() - 1) + "|o'?clock|o clock|am|pm)\\s+sharp\\b");
    private static final String[] WORDS = {"one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve"};

    /** For an alarm or reminder only: "half 7" → "7:30" (British "half seven"), "6 sharp" / "sharp 6" / "sharp at 6" → "6". */
    static String clockWords(String t) {
        if (t == null) return "";
        Matcher m = HALF.matcher(t);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            String h = m.group(2);
            for (int i = 0; i < WORDS.length; i++) if (WORDS[i].equals(h)) h = String.valueOf(i + 1);
            int hour = Integer.parseInt(h);
            m.appendReplacement(b, hour >= 1 && hour <= 12 ? m.group(1) + " " + hour + ":30" : Matcher.quoteReplacement(m.group()));
        }
        m.appendTail(b);
        t = b.toString();
        t = t.replaceAll("\\b(wake me up|alarm) by (?=\\d)", "$1 at "); // "wake me up by 6 tomorrow"
        t = t.replaceAll("\\b(at|by|alarm for|alarm) ([01]\\d|2[0-3])([0-5]\\d)\\b(?!\\s*(?:hours?|hrs?|minutes?|mins?|rupees?|rs)\\b)", "$1 $2:$3"); // "at 0630"
        t = SHARP_BEFORE.matcher(t).replaceAll("$1 ");
        t = SHARP_AT.matcher(t).replaceAll("$1 ");
        t = SHARP_AFTER.matcher(t).replaceAll("$1");
        return t;
    }
}
