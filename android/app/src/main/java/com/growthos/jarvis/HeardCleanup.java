package com.growthos.jarvis;

import java.util.Locale;

/**
 * The first tidy-up of what the recognizer wrote, before {@link VoiceCommand} reads it. Pure Java, unit-tested.
 *
 * - Punctuation goes, except a dot inside a number ("99.50 rupees", "6.30").
 * - "a.m." / "p.m." / "a. m." become "am" / "pm" (Google writes "6:30 p.m.", which used to fail every alarm rule).
 * - Hesitations go: "um open camera", "jarvis uh what's the time", "set an alarm for, um, 7".
 * - "ok jarvis", "okay jarvis", "hi jarvis", "hello jarvis" start like "hey jarvis".
 * - "what's app" / "whats app" is WhatsApp (otherwise "open what's app" opened an app called "what's").
 * - "please jarvis open youtube", "so open youtube", "okay well set an alarm", "kindly call ravi", "do one thing call amma":
 *   the extra words before the command go.
 * - "message ravi i'm late" is a message to Ravi, like "text ravi i'm late".
 * - "make a call to ravi" / "place a call to ravi" is a call (it used to become a calendar event "Call to ravi").
 * - "connect to wifi" / "connect to bluetooth" (no network named) opens that settings page, instead of looking for a
 *   network called "to".
 * - "jarvis jarvis open youtube" (the wake word said twice) and "ok google open youtube" (habit) lose the extra name.
 * - For alarms and reminders, "wake me at 6" and "set my alarm for 6" are the usual wordings, and "7 tonight" is 7 pm and "6:30 tomorrow morning" is 6:30 am tomorrow (never 12: "12 tonight"
 *   is midnight; a message's words are never changed).
 * - Words the recognizer often mishears at the start of a command: "said an alarm" / "sat a timer" (set), "turn of the
 *   torch" / "switch the wifi of" (off), "cal amma" (call), "remained me to" (remind me to), "volume app" (volume up),
 *   "send message ravi saying hi" (message to ravi). See {@link HearMisheard}.
 * - Whole commands that used to fail ("buzz me in 10 minutes", "call priya too", "play it again"): see {@link HeardGaps}.
 * - Clock words for alarms and reminders: "alarm for half 7" is 7:30, "at 6 sharp" / "at sharp 6" is 6.
 */
final class HeardCleanup {
    private HeardCleanup() { }

    private static final Pattern AM_PM = Pattern.compile("\\b([ap])\\s?\\.\\s?m\\b\\.?");
    private static final Pattern FILLER = Pattern.compile("(?<![\\p{L}'])(?:u+m+|u+h+m*|e+r+m+|h+m+|a+h+m+)(?![\\p{L}'])");
    private static final Pattern WAKE_GREETING = Pattern.compile("^(?:(?:ok|okay|hi|hello|yo|hai|please|so)\\s+)+(jarvis|kalki)\\b");
    private static final Pattern LEAD_FILLER = Pattern.compile("^((?:(?:hey|ok|okay|please|jarvis|kalki)\\s+)*)(?:so|well|actually|basically|alright|all right|kindly|do one thing|ek kaam karo)\\s+(?=\\S)");
    private static final Pattern CONNECT_BARE = Pattern.compile("^(.*?)\\bconnect\\s+(?:me\\s+)?(?:to|with)\\s+(?:the\\s+|a\\s+)?(wifi|wi-fi|wi fi|bluetooth)$");
    /** "message ravi i'm late" / "whatsapp amma reached home": said like "text ravi i'm late", which is understood. */
    private static final Pattern MESSAGE_NAME = Pattern.compile("^((?:(?:hey|ok|okay|please|jarvis|kalki)\\s+)*)(?:message|whatsapp)\\s+(?=(?!(?:me|him|her|them|us|to|back|everyone|everybody|all|someone|somebody|web|status|group|groups|call|video|voice|settings|notifications?|chat|chats|update|backup|business|app|messages?|story)\\b)\\S+\\s+(?:i|i'm|im|i'll|ill|we|we're|we'll|my|our|reached|coming|running|late)\\b)");
    /**
     * "whatsapp amma hi", "text ravi good morning", "message amma on the way": a one-word name, then words that plainly
     * start a message, becomes "message amma saying hi" (understood, and confirmed before sending). A two-word name
     * ("ravi kumar hi") is left alone, since its second word doesn't start a message.
     */
    private static final Pattern MESSAGE_SPLIT = Pattern.compile("^((?:(?:hey|ok|okay|please|jarvis|kalki)\\s+)*)(?:message|whatsapp|text)\\s+"
            + "(?!(?:me|him|her|them|to|back|the|a|my|your|on|in|at|and|saying|that|everyone|everybody|someone|somebody|all|us|group|status|story|jarvis|kalki|whatsapp|sms)\\b)([a-z]+)\\s+"
            + "((?:hi|hello|hey|good (?:morning|night|evening|afternoon)|happy birthday|thanks|thank you|sorry|ok|okay|on the way|on my way|call me|where are you|see you|love you|miss you|coming|reached)\\b.*)$");
    private static final Pattern MAKE_CALL = Pattern.compile("^(.*?)\\b(?:make|place|do)\\s+a\\s+(?:phone\\s+|quick\\s+|voice\\s+)?call\\s+to\\s+(?!.*\\b(?:later|tomorrow|tonight|today|kal|baad mein)\\b)([^\\d]+?)$");
    private static final Pattern WHEN_WORDS = Pattern.compile("\\b(?:today|tomorrow|tonight|at|on|am|pm|morning|evening|monday|tuesday|wednesday|thursday|friday|saturday|sunday|calendar)\\b");
    private static final Pattern WAKE_TWICE = Pattern.compile("^(?:hey\\s+)?(jarvis|kalki)(?:\\s+(?:hey\\s+)?(?:jarvis|kalki))+\\b");
    private static final Pattern OK_GOOGLE = Pattern.compile("^(?:ok|okay|hey)\\s+google\\s+(?=\\S)");
    private static final String HOUR_1_11 = "((?:[1-9]|1[01])(?:[: ][0-5]\\d)?)";
    /** Only a number said as a time ("at 7 tonight", "alarm 7 tonight"), never a count ("remind me to take 2 tonight"). */
    private static final String AS_TIME = "\\b(at|for|by|around|till|until|alarm|me|up)\\s+";
    private static final Pattern TONIGHT = Pattern.compile(AS_TIME + HOUR_1_11 + "\\s+(?:tonight|this evening|in the night)\\b");
    private static final Pattern TOMORROW_MORNING = Pattern.compile(AS_TIME + "(\\d{1,2}(?::\\d{2})?)(?:\\s+(?:am|a m))?\\s+tomorrow morning\\b");
    private static final Pattern TOMORROW_EVENING = Pattern.compile(AS_TIME + HOUR_1_11 + "(?:\\s+(?:pm|p m))?\\s+tomorrow (?:evening|night)\\b");
    private static final Pattern CLOCK_JOB = Pattern.compile("\\b(?:alarm|wake me|remind me|reminder)\\b");
    private static final Pattern MESSAGE_JOB = Pattern.compile("\\b(?:message|msg|text|whatsapp|saying|tell|email|mail|sms)\\b");
    /** "silent kar dena", "torch on kar dena" (the polite "please do it" form): the same job as "kar do". */
    private static final Pattern POLITE_END = Pattern.compile("^(.*?\\b(?:kar|laga|bhej|chala|khol|utha|bula|mila|lagwa|dikha|baja|rok|hata))\\s+dena$");
    /** A message's own words stay as said: "ravi ko bolo ki paise bhej dena" keeps "bhej dena". */
    private static final Pattern SAID_WORDS = Pattern.compile("\\b(?:ki|ke|bolo|bol do|bolna|keh do|kehna|kaho|batao|bata do|bata dena)\\b");
    /** "amma ko message kar dena ki …", "ravi ko call kar dena": only the verb after the name changes, never the words. */
    private static final Pattern POLITE_TO = Pattern.compile("^(.{1,40}?\\s+(?:ko|ku)\\s+(?:message|msg|call|phone|whatsapp|sms)\\s+kar)\\s+dena(?=\\s+ki\\s|$)");
    /** "torch on karo yaar", "youtube kholo na", "light veyyi ra": the friendly word after the verb adds nothing to the job. */
    private static final Pattern FRIENDLY_END = Pattern.compile("(?<=\\b(?:karo|kar do|kardo|do|kholo|chalao|lagao|badhao|ghatao|bujhao|jalao|hatao|bhejo|cheyi|cheyyi|chey|cheyandi|cheyyandi|veyyi|teeyi|pettu|penchu|thagginchu|tagginchu|pampu|open|on|off))"
            + "(?:\\s+(?:yaar|yar|bhai|bhaiya|na|naa|ra|raa|jaldi|jaldi se|zara|jara|ji|re))+$");
    private static final Pattern FRIENDLY_START = Pattern.compile("^(?:zara|jara|jaldi se|jaldi)\\s+(?=\\S+\\s+\\S)");
    private static final Pattern WHATS_APP = Pattern.compile("\\b(?:what'?s|whats)\\s+app\\b");
    // Compiled once (these used to be compiled again on every sentence); same patterns, same order.
    private static final Pattern LONE_DOT = Pattern.compile("(?<!\\w)\\.|\\.(?!\\w)");
    /** Marks that go; a comma inside a written amount stays ("1,500", "1,50,000"), so a message keeps its number as said. */
    private static final Pattern MARKS = Pattern.compile("[!?]+|(?<!\\d),+|,+(?!\\d{3}(?!\\d)|\\d{2},\\d)");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern TWELVE_TONIGHT = Pattern.compile("\\b12(:\\d{2})\\s+(?:tonight|at night)\\b");
    private static final Pattern MIDNIGHT = Pattern.compile("\\b(?:12\\s+)?(?:midnight|12 tonight|12 at night)\\b");
    private static final Pattern NOON = Pattern.compile("\\b(?:12\\s+)?noon\\b");
    private static final Pattern WAKE_ME = Pattern.compile("\\bwake me (?=at |by |for |tomorrow )");
    private static final Pattern SET_MY_ALARM = Pattern.compile("\\bset (?:my|me an?|up an?) alarm\\b");
    private static final Pattern ALARM_ON = Pattern.compile("\\balarm on (?=\\d)");
    private static final Pattern MORNING_AT = Pattern.compile("\\btomorrow morning at (\\d{1,2}(?::\\d{2})?)\\b(?!\\s*(?:am|pm|a m|p m))");
    private static final Pattern TONIGHT_AT = Pattern.compile("\\b(?:tonight|this evening) at " + HOUR_1_11 + "\\b(?!\\s*(?:am|pm|a m|p m))");
    private static final Pattern TOMORROW_NIGHT_AT = Pattern.compile("\\btomorrow (?:evening|night) at " + HOUR_1_11 + "\\b(?!\\s*(?:am|pm|a m|p m))");

    /** Lowercase, tidied words of what was heard ("" for null). */
    private static final Pattern WHATS = Pattern.compile("^whats\\b(?!\\s+app)");

    static String tidy(String text) { return ReadOnce.tidied(text, HeardCleanup::tidyUp); }

    private static String tidyUp(String text) {
        if (text == null) return "";
        String t = text.toLowerCase(Locale.ROOT);
        t = AM_PM.matcher(t).replaceAll("$1m");
        t = SPACES.matcher(MARKS.matcher(LONE_DOT.matcher(t).replaceAll(" ")).replaceAll(" ")).replaceAll(" ").trim();
        t = SPACES.matcher(FILLER.matcher(t).replaceAll(" ")).replaceAll(" ").trim();
        t = WAKE_GREETING.matcher(t).replaceFirst("$1");
        t = WAKE_TWICE.matcher(t).replaceFirst("$1");
        t = OK_GOOGLE.matcher(t).replaceFirst("");
        t = LEAD_FILLER.matcher(t).replaceFirst("$1");
        t = WHATS.matcher(WHATS_APP.matcher(t).replaceAll("whatsapp")).replaceFirst("what's"); // "whats app ravi hi" is WhatsApp; "whats my next alarm" is "what's"
        t = HearMisheard.fix(t);
        t = HeardGaps.fix(t);
        Matcher bare = CONNECT_BARE.matcher(t);
        // Only a command of its own: "send a message to ravi saying connect to wifi" keeps the message's words.
        if (bare.matches() && !MESSAGE_JOB.matcher(bare.group(1)).find()) t = bare.group(1) + "open " + (bare.group(2).startsWith("wi") ? "wifi" : "bluetooth") + " settings";
        t = MESSAGE_NAME.matcher(t).replaceFirst("$1text ");
        if (!t.contains(" saying ")) t = MESSAGE_SPLIT.matcher(t).replaceFirst("$1message $2 saying $3");
        Matcher call = MAKE_CALL.matcher(t);
        if (call.matches() && !WHEN_WORDS.matcher(call.group(2)).find() && !MESSAGE_JOB.matcher(call.group(1)).find()) t = call.group(1) + "call " + call.group(2);
        t = Midnight.fix(PartHour.fix(t)); // "tomorrow morning 5", "today evening at 6"; "tonight at 12" is midnight
        if (CLOCK_JOB.matcher(t).find() && !MESSAGE_JOB.matcher(t).find()) { // a message's own words stay as said
            t = TWELVE_TONIGHT.matcher(t).replaceAll("12$1 am"); // "12:30 tonight" is just after midnight
            t = NOON.matcher(MIDNIGHT.matcher(t).replaceAll("12 am")).replaceAll("12 pm");
            t = HearMisheard.clockWords(t);
            t = SET_MY_ALARM.matcher(WAKE_ME.matcher(t).replaceAll("wake me up ")).replaceAll("set an alarm");
            t = ALARM_ON.matcher(t).replaceAll("alarm for ");
            t = MORNING_AT.matcher(t).replaceAll("tomorrow at $1 am");
            t = TONIGHT_AT.matcher(t).replaceAll("at $1 pm");
            t = TOMORROW_NIGHT_AT.matcher(t).replaceAll("tomorrow at $1 pm");
            t = TONIGHT.matcher(t).replaceAll("$1 $2 pm");
            t = TOMORROW_MORNING.matcher(t).replaceAll("$1 $2 am tomorrow");
            t = TOMORROW_EVENING.matcher(t).replaceAll("$1 $2 pm tomorrow");
        }
        if (t.endsWith(" dena") && !SAID_WORDS.matcher(t).find() && !MESSAGE_JOB.matcher(t).find()) t = POLITE_END.matcher(t).replaceFirst("$1 do");
        else if (t.contains(" dena")) t = POLITE_TO.matcher(t).replaceFirst("$1 do");
        if (!SAID_WORDS.matcher(t).find() && !MESSAGE_JOB.matcher(t).find()) t = FRIENDLY_START.matcher(FRIENDLY_END.matcher(t).replaceFirst("")).replaceFirst("");
        t = WHATS_APP.matcher(t).replaceAll("whatsapp");
        t = Voice13.endCall(t); // "call cut karo", "phone kaat do", "call cut cheyi": hang up, never a call to "cut karo"
        return t;
    }
}
