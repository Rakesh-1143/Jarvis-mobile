package com.growthos.jarvis;

import java.util.regex.Pattern;

/**
 * Whole-command wordings that used to be "not understood", put into words {@link VoiceCommand} knows. Pure Java,
 * unit-tested. Each rule matches the whole command, so a message's own words are never changed.
 * - "set a timer for half a minute" is a 30 second timer.
 * - "half past six alarm" / "6:30 alarm" is an alarm for that time.
 * - "buzz me in 10 minutes" is a 10 minute timer.
 * - "call priya too" / "call priya also" calls Priya.
 * - "play that again" / "play it once more" / "repeat one" / "gaana phir se chalao" / "malli play cheyyi" repeat the
 *   song that is playing. A bare "play it again" is left as heard here; {@link Everyday} reads it as repeat this song,
 *   so it is never searched as a song called "it again".
 * - "ravi ki whatsapp lo hi ani pampu" / "ravi ki hi ani pampu" (Telugu: send Ravi "hi") is a message saying "hi", not
 *   one saying "whatsapp lo hi ani"; "whatsapp lo" (on WhatsApp) is never part of the message,
 *   and "whatsapp pe ravi ko message bhejo ki …" goes to Ravi, not to a contact called "whatsapp pe ravi".
 * - "ravi ko 5 baje call karna hai" / "ravi ko call karo 5 baje" is a reminder to call Ravi at 5; "ravi ko abhi call karo" calls now;
 *   "sms me" is not a text to a contact called "me"; "call me back" / "call me a cab" / "call me later" never rename the user.
 * - "phone silent tonight" / "ring alarm at night" / "call back later" never call anyone; "baad mein ravi ko message karo ki …"
 *   goes to Ravi; "mujhe kal 5 baje call karna" is an alarm like "call me tomorrow at 5"; a dangling Telugu "ani" leaves the message.
 */
final class HeardGaps {
    private HeardGaps() { }

    private static final String P = "^((?:(?:hey|ok|okay|please|jarvis|kalki)\\s+)*)";
    private static final Pattern HALF_MINUTE = Pattern.compile(P + "((?:(?:set|start)\\s+)?(?:a\\s+|the\\s+)?timer\\s+(?:for\\s+)?)half (?:a )?minute$");
    private static final Pattern TIME_ALARM = Pattern.compile(P + "((?:half past|quarter past|quarter to)\\s+[a-z0-9]+|\\d{1,2}(?::\\d{2})?(?:\\s*(?:am|pm))?)\\s+alarm$");
    private static final Pattern BUZZ = Pattern.compile(P + "buzz me\\s+(?:in|after)\\s+(\\S.*\\b(?:seconds?|secs?|minutes?|mins?|hours?|hrs?))$");
    private static final Pattern CALL_TOO = Pattern.compile(P + "(call\\s+(?!(?:me|him|her|them)\\b)\\S.*?)\\s+(?:too|also)$");
    private static final Pattern AGAIN = Pattern.compile(P + "(?:play\\s+(?:this|that)(?:\\s+song)?\\s+again|play\\s+it(?:\\s+song)?\\s+(?:again\\s+please|once\\s+more(?:\\s+please)?)|repeat\\s+one|(?:gaana|song|gana)\\s+(?:phir|fir)\\s+se\\s+(?:chalao|bajao|lagao)|malli\\s+play\\s+cheyyi)$");

    private static final String SEND = "(?:pampu|pampandi|pampinchu|pampey)";
    private static final Pattern WHATSAPP_LO = Pattern.compile(P + "(\\S+(?:\\s+\\S+)?\\s+(?:ki|ku))\\s+(?:whatsapp|whats app)\\s+lo\\s+(.+\\s+" + SEND + ")$");
    private static final Pattern TELUGU_SAY = Pattern.compile(P + "(\\S+(?:\\s+\\S+)?)\\s+(ki|ku)\\s+(?!(?:message|msg)\\b)(.+?)\\s+ani\\s+(" + SEND + ")$");

    /** "whatsapp pe ravi ko message bhejo ki …": messages go by WhatsApp anyway, and "whatsapp pe" is not part of the name. */
    private static final Pattern WHATSAPP_PE = Pattern.compile(P + "(?:whatsapp|whats app)\\s+(?:pe|par|mein|me|se|par se)\\s+(?=\\S+(?:\\s+\\S+)?\\s+(?:ko|ku)\\s+(?!(?:video\\s+|voice\\s+)?call\\b)\\S)");
    /** "whatsapp pe ravi ko call karo" is a WhatsApp call, not a phone call (dropping "whatsapp pe" made it dial). */
    private static final Pattern WHATSAPP_PE_CALL = Pattern.compile(P + "(?:whatsapp|whats app)\\s+(?:pe|par|mein|me|se|par se)\\s+(\\S+(?:\\s+\\S+)?)\\s+(?:ko|ku)\\s+(video\\s+|voice\\s+)?call\\s+(?:karo|kar do|kardo|karna|lagao|laga do|milao|mila do|chey|cheyyi)$");

    /** "sms me" / "send an sms to me": not a text to a contact called "me" (no command; the sentence goes to the AI instead). */
    private static final Pattern SMS_ME = Pattern.compile(P + "(?:send\\s+(?:an?\\s+)?)?sms\\s+(?:to\\s+)?(?:me|myself)(?=\\s|$)");
    /** "ravi ko 5 baje call karna hai" / "kal subah ravi ko call karna" / "ravi ko 5 baje call karo": a reminder to call then, not a call now. */
    private static final String WHEN_W = "(?:kal|aaj|subah|savere|shaam|sham|raat|dopahar|\\d{1,2}(?::\\d{2})?|baje)";
    private static final Pattern CALL_AT_BAJE = Pattern.compile(P + "(?:(?:mujhe|main|mai)\\s+)?((?:" + WHEN_W + "\\s+)*)((?!" + WHEN_W + "\\b)[a-z]+(?:\\s+(?!" + WHEN_W + "\\b)[a-z]+)?)\\s+(?:ko|ku)\\s+((?:" + WHEN_W + "\\s+)*)"
            + "(?:phone|call)\\s+(?:karna hai|karna|karna h|kar dena|kar lena|karne ko bolna|yaad dilana|karna yaad dilana|karo|kar do|kardo)$");
    /** The when of {@link #CALL_AT_BAJE}: day, part of day and clock time ("kal subah 9 baje", "shaam 6 baje", "5 baje"). */
    private static final Pattern WHEN_HI = Pattern.compile("^(?:(kal|aaj)\\s*)?(?:(subah|savere|shaam|sham|raat|dopahar)\\s*)?(?:(\\d{1,2}(?::\\d{2})?)\\s+baje)?(?:\\s*(subah|savere|shaam|sham|raat|dopahar))?$");
    /** "ring me at 6 am" / "call me in 10 minutes" / "call me tomorrow at 7": an alarm (never the name "at 6 am" or a call to "me"). */
    private static final Pattern CALL_ME_AT = Pattern.compile(P + "(?:call|ring)\\s+me\\s+(?:back\\s+)?(?=(?:at|by)\\s+\\d{1,2}(?:[:. ]\\d{2})?(?:\\s*(?:am|pm|a m|p m|o'clock|o clock|oclock))?(?:\\s+(?:today|tomorrow|tonight|in\\s+the\\s+(?:morning|evening)))?$"
            + "|in\\s+(?:\\d+|an?|one)\\s+(?:minutes?|mins?|hours?|hrs?)$|(?:tomorrow|tonight)(?:\\s+(?:at\\s+)?\\d.*)?$)");
    /** "call me back" / "ring me back later" / "call me a cab": never the name "back" or "a cab", and never a call to "me back" (no command; the AI answers). */
    private static final Pattern CALL_ME_BACK = Pattern.compile(P + "(?:call|ring)\\s+me\\s+(?:back(?:\\s+(?:later|soon|please|sometime))?|(?:a|an)\\s+(cab|taxi|auto|car|ride|rickshaw))$");
    /** What "call me …" says that is never a name: "call me at 98480 …", "call me later", "call me when you're free" (the AI answers). */
    private static final Pattern CALL_ME_NOT_NAME = Pattern.compile(P + "(?:call|ring)\\s+me\\s+((?:at|on|in|by|after|tomorrow|tonight|today|later|soon|now|when|whenever|if|once|asap|back)\\b.*)$");
    /** "call me ravi from now on": the name is "ravi". */
    private static final Pattern NAME_FROM_NOW = Pattern.compile(P + "(call\\s+me\\s+\\S.*?)\\s+(?:from\\s+now(?:\\s+on)?|hereafter|from\\s+today(?:\\s+onwards?)?)$");
    /** "ravi ko abhi call karo" / "ravi ko turant phone karo": a call now, the same as "ravi ko call karo". */
    private static final Pattern HI_NOW = Pattern.compile(P + "(\\S+(?:\\s+\\S+)?\\s+(?:ko|ku))\\s+(?:abhi\\s+ke\\s+abhi|abhi\\s+turant|abhi|turant|jaldi|jaldi\\s+se|fauran|isi\\s+waqt)\\s+((?:phone|call)\\s+(?:karo|kar do|kardo|lagao|laga do|milao|mila do))$");
    /** "ravi ko call karo 5 baje" / "ravi ko call karna kal subah": the when said last, read as {@link #CALL_AT_BAJE}. */
    private static final Pattern CALL_THEN_WHEN = Pattern.compile(P + "(\\S+(?:\\s+\\S+)?\\s+(?:ko|ku))\\s+((?:phone|call)\\s+(?:karna hai|karna|karo|kar do|kardo|kar dena|kar lena))\\s+((?:(?:kal|aaj|subah|savere|shaam|sham|raat|dopahar|\\d{1,2}(?::\\d{2})?|baje)\\s*)+)$");
    /** "ek ghanta baad ravi ko message karo ki …": a message sent later ({@link ScheduledMessages}, asked first), not to "ek ghanta baad ravi". */
    private static final Pattern HI_AFTER = Pattern.compile(P + "(ek|do|teen|char|chaar|paanch|panch|das|pandrah|bees|tees|aadha|adha|\\d{1,3})\\s+(ghante|ghanta|ghanton|minute|minat|mint|minutes)\\s+(?:ke\\s+)?baad\\s+"
            + "(?=\\S+(?:\\s+\\S+)?\\s+(?:ko|ku)\\s+(?:whatsapp\\s+)?(?:message|msg|whatsapp|text)\\s)");
    /** "phone silent tonight" / "phone silent at night": a wish about later, never a call to "silent tonight" (no command; the AI answers). */
    private static final Pattern PHONE_MODE_LATER = Pattern.compile(P + "(?:phone|mobile)\\s+((?:silent|silence|vibrate|vibration|mute|dnd|off|switch off|band)(?:\\s+mode)?\\s+(?:tonight|at night|in the night|tomorrow|today|later|raat ko|raat mein|raat me|raat bhar|kal)(?:\\s+.*)?)$");
    /** "ring alarm at night" / "ring the alarm": never a call to "alarm at night" (no command; the AI answers). */
    /** "ring the bell" / "ring a bell": not a contact called "the bell"; left for the AI (like "ring the alarm"). */
    private static final Pattern RING_BELL = Pattern.compile(P + "ring\\s+((?:the\\s+|a\\s+|my\\s+)?(?:door\\s*)?bells?)(\\s+.*)?$");
    private static final Pattern RING_ALARM = Pattern.compile(P + "ring\\s+(?:the\\s+|an\\s+|my\\s+)?(alarms?)(\\s+.*)?$");
    /** "call back later": never a call to "back later" (no command; the AI answers). */
    private static final Pattern CALL_BACK_LATER = Pattern.compile(P + "(call\\s+back\\s+(?:later|soon|sometime|some time|after some time|in a while|baad mein|baad me))$");
    /** "baad mein ravi ko message karo ki …": "baad mein" (later) is never part of the name; the message is read as usual. */
    private static final Pattern BAAD_MEIN = Pattern.compile(P + "baad\\s+(?:mein|me|main|mai)\\s+(?=\\S+(?:\\s+\\S+)?\\s+(?:ko|ku)\\s+(?:whatsapp\\s+)?(?:message|msg|whatsapp|text|sms)\\s)");
    /** "mujhe kal 5 baje call karna" (call me at 5 tomorrow): read as "call me tomorrow at 5", an alarm. */
    private static final Pattern CALL_ME_HI = Pattern.compile(P + "(?:mujhe|mujhko|muje)\\s+((?:(?:kal|aaj|subah|savere|shaam|sham|raat|dopahar)\\s+)*\\d{1,2}(?::\\d{2})?\\s+baje(?:\\s+(?:subah|savere|shaam|sham|raat|dopahar))?)\\s+(?:call|phone)\\s+(?:karna|karo|kar do|kardo|kar dena)$");
    /** "ravi ki (whatsapp lo) message pampu 25 nimishalu lo vastanu ani": the dangling "ani" (Telugu quote mark) is not part of the message. */
    private static final Pattern MSG_ANI = Pattern.compile(P + "(\\S+(?:\\s+\\S+)?\\s+(?:ki|ku))\\s+((?:whatsapp|whats app)\\s+lo\\s+)?(?:message|msg)\\s+" + SEND + "\\s+(ani\\s+(?=\\S))?(\\S.*?)(\\s+ani)?$");
    /** "dedh ghante baad yaad dilana" (no task): a plain reminder in 90 minutes, as "remind me in an hour and a half". */
    private static final Pattern HI_HALF_REMIND = Pattern.compile(P + "(?:mujhe\\s+|muje\\s+)?(dedh|dhai|dhaai|aadha|adha)\\s+(?:ghante|ghanta|ganta)\\s+(?:(?:ke\\s+)?baad|mein|me|main)\\s+(?:mujhe\\s+|muje\\s+)?(?:yaad dilana|yaad dila dena|yaad dilao|yaad dila do)$");
    private static final String[] HI_NUM = {"ek", "1", "do", "2", "teen", "3", "char", "4", "chaar", "4", "paanch", "5", "panch", "5", "das", "10", "pandrah", "15", "bees", "20", "tees", "30"};
    /** Telugu tens and units said apart, "iravai aidu" (25): one number, never "20 5". */
    private static final Pattern TE_TENS = Pattern.compile("\\b(iravai|muppai|nalabhai|nalabai|yabhai|yabai)\\s+(okati|oka|rendu|moodu|mudu|naalugu|nalugu|aidu|aaru|edu|enimidi|tommidi)\\b");
    private static final String[] TE_UNITS = {"okati", "oka", "rendu", "moodu", "mudu", "naalugu", "nalugu", "aidu", "aaru", "edu", "enimidi", "tommidi"};
    private static final int[] TE_UNIT_VALUES = {1, 1, 2, 3, 3, 4, 4, 5, 6, 7, 8, 9};

    /** "type in the search box hotels near me" / "search box mein hotels near me type karo": the box named first. */
    private static final Pattern TYPE_BOX_FIRST = Pattern.compile(P + "(?:type|write|enter)\\s+in(?:to|side)?\\s+(?:the\\s+)?((?:\\S+\\s+){0,2}?)(box|bar|field)\\s+(?!and\\b|then\\b)(.+)$");
    private static final Pattern TYPE_BOX_HI = Pattern.compile(P + "((?:\\S+\\s+){0,2}?)(box|bar|field)\\s+(?:mein|me|main|lo)\\s+(.+?)\\s+(?:type|likho|likh|enter|tyep)\\s+(?:karo|kar do|kardo|do|dena|chey|cheyi|cheyyi)$");
    /** "ok pe click karo", "ok button dabao", "ok meeda click cheyi": the OK button, not a polite "ok" before the words. */
    private static final Pattern TAP_OK = Pattern.compile(P + "(?:ok|okay)\\s+(?:button\\s+)?(?:(?:pe|par|per|meeda|mida|pai)\\s+)?(?:click|tap|touch|press|dabao|daba do|nokku)(?:\\s+(?:karo|kar do|kardo|cheyi|cheyyi|chey))?$");

    /** The rewritten command, or the same words when no rule fits. Expects lowercase, tidied words. */
    static String fix(String t) {
        if (t == null) return "";
        t = HALF_MINUTE.matcher(t).replaceFirst("$1$2 30 seconds").replace("for  30", "for 30");
        t = TYPE_BOX_FIRST.matcher(t).replaceFirst("$1type $4 in the $2$3");
        t = TYPE_BOX_HI.matcher(t).replaceFirst("$1type $4 in the $2$3");
        t = TAP_OK.matcher(t).replaceFirst("$1tap ok");
        t = TIME_ALARM.matcher(t).replaceFirst("$1set an alarm for $2");
        t = BUZZ.matcher(t).replaceFirst("$1set a timer for $2");
        t = CALL_TOO.matcher(t).replaceFirst("$1$2");
        t = AGAIN.matcher(t).replaceFirst("$1repeat this song");
        t = WHATSAPP_LO.matcher(t).replaceFirst("$1$2 $3");
        t = WHATSAPP_PE_CALL.matcher(t).replaceFirst("$1whatsapp $3call $2");
        t = WHATSAPP_PE.matcher(t).replaceFirst("$1");
        t = TELUGU_SAY.matcher(t).replaceFirst("$1$2 $3 $4 ani message $5");
        java.util.regex.Matcher ani = MSG_ANI.matcher(t);
        if (ani.matches() && (ani.group(3) != null || ani.group(4) != null || ani.group(6) != null)) t = ani.group(1) + ani.group(2) + " message pampu " + ani.group(5);
        t = PHONE_MODE_LATER.matcher(t).replaceFirst("$1keep phone $2");
        t = RING_BELL.matcher(t).replaceFirst("$1i want $2 to ring$3"); // "ring the bell at 5" too: never a reminder to call "the bell"
        java.util.regex.Matcher ring = RING_ALARM.matcher(t);
        if (ring.matches()) t = ring.group(3) != null && ring.group(3).matches("\\s+(?:at|for)\\s+\\d.*") ? ring.group(1) + "set an alarm" + ring.group(3) : ring.replaceFirst("$1i want the $2 to ring$3");
        t = CALL_BACK_LATER.matcher(t).replaceFirst("$1i will $2");
        t = BAAD_MEIN.matcher(t).replaceFirst("$1");
        java.util.regex.Matcher hh = HI_HALF_REMIND.matcher(t);
        if (hh.matches()) t = hh.group(1) + "remind me in " + (hh.group(2).startsWith("de") ? "an hour and a half" : hh.group(2).startsWith("dh") ? "2 and a half hours" : "half an hour");
        t = callMeHindi(t);
        t = SMS_ME.matcher(t).replaceFirst("$1send sms");
        t = CALL_ME_AT.matcher(t).replaceFirst("$1wake me up ");
        java.util.regex.Matcher back = CALL_ME_BACK.matcher(t);
        if (back.matches()) t = back.group(1) + (back.group(2) != null ? "book a " + back.group(2) : "i want a call back");
        t = CALL_ME_NOT_NAME.matcher(t).replaceFirst("$1i want a call $2");
        t = NAME_FROM_NOW.matcher(t).replaceFirst("$1$2");
        t = HI_NOW.matcher(t).replaceFirst("$1$2 $3");
        java.util.regex.Matcher late = CALL_THEN_WHEN.matcher(t);
        if (late.matches() && late.group(4).trim().matches(".*\\b(?:kal|aaj|subah|savere|shaam|sham|raat|dopahar|baje)\\b.*")) {
            String moved = late.group(1) + late.group(4).trim() + " " + late.group(2) + " " + late.group(3);
            String done = callLater(moved);
            if (!done.equals(moved)) return done;
        }
        t = afterHours(t);
        t = teluguTens(t);
        return callLater(t);
    }

    /** "mujhe kal 5 baje call karna" → "call me tomorrow at 5" (then read as an alarm, like the English). */
    private static String callMeHindi(String t) {
        java.util.regex.Matcher c = CALL_ME_HI.matcher(t);
        if (!c.matches()) return t;
        java.util.regex.Matcher w = WHEN_HI.matcher(c.group(2).trim().replaceAll("\\s+", " "));
        if (!w.matches() || w.group(3) == null) return t;
        String part = w.group(2) != null ? w.group(2) : w.group(4), clock = w.group(3);
        int h = Integer.parseInt(clock.split(":")[0]);
        String ap = part == null ? "" : part.startsWith("s") && !part.startsWith("sh") ? " am" : part.startsWith("sh") ? " pm"
                : part.equals("raat") ? (h == 12 || h < 6 ? " am" : " pm") : (h == 12 || h <= 6 ? " pm" : " am");
        return c.group(1) + "call me " + ("kal".equals(w.group(1)) ? "tomorrow " : "") + "at " + clock + ap;
    }

    /** "kal subah ravi ko call karna" → "remind me tomorrow morning to call ravi"; anything else unchanged. */
    private static String callLater(String t) {
        // "ravi ko shaam ko call karna": "shaam ko" (in the evening) is the when, never part of the name.
        java.util.regex.Matcher c = CALL_AT_BAJE.matcher(t.replaceAll("\\b(subah|savere|shaam|sham|raat|dopahar)\\s+(?:ko|mein|me|main)\\s+(?=(?:\\S+\\s+)*?(?:phone|call)\\s+\\S+(?:\\s+\\S+)?$)", "$1 "));
        if (!c.matches() || c.group(3).matches("(?:mujhe|mere|main|mai|isko|usko|unko|sabko)(?:\\s.*)?")) return t;
        java.util.regex.Matcher w = WHEN_HI.matcher((c.group(2) + " " + c.group(4)).trim().replaceAll("\\s+", " "));
        if (!w.matches() || w.group().isEmpty()) return t;
        boolean kal = "kal".equals(w.group(1));
        String part = w.group(2) != null ? w.group(2) : w.group(4), clock = w.group(3), who = " to call " + c.group(3);
        String en = part == null ? null : part.startsWith("s") && !part.startsWith("sh") ? "morning" : part.equals("dopahar") ? "afternoon" : part.equals("raat") ? "night" : "evening";
        if (clock != null) {
            int h = Integer.parseInt(clock.split(":")[0]);
            String ap = en == null ? "" : en.equals("morning") ? " am" : en.equals("evening") ? " pm"
                    : en.equals("night") ? (h == 12 || h < 6 ? " am" : " pm") : (h == 12 || h <= 6 ? " pm" : " am");
            return c.group(1) + "remind me " + (kal ? "tomorrow " : "") + "at " + clock + ap + who;
        }
        if (en != null) return c.group(1) + "remind me " + (kal ? "tomorrow " + en : en.equals("night") ? "tonight" : en.equals("morning") ? "in the morning" : "this " + en) + who;
        return c.group(1) + "remind me " + (kal ? "tomorrow" : "this evening") + who;
    }

    /** "ek ghanta baad ravi ko message karo ki …" → "after 1 hour ravi ko message karo ki …" (read by {@link ScheduledMessages}). */
    private static String afterHours(String t) {
        java.util.regex.Matcher m = HI_AFTER.matcher(t);
        if (!m.find()) return t;
        String n = m.group(2);
        for (int i = 0; i < HI_NUM.length; i += 2) if (HI_NUM[i].equals(n)) n = HI_NUM[i + 1];
        boolean hours = m.group(3).startsWith("ghant");
        if (n.startsWith("a")) { n = hours ? "30" : null; hours = false; } // "aadha ghanta": half an hour
        if (n == null) return t;
        return m.group(1) + "after " + n + (!hours ? " minutes " : "1".equals(n) ? " hour " : " hours ") + t.substring(m.end());
    }

    /** "iravai aidu" → "25". */
    private static String teluguTens(String t) {
        java.util.regex.Matcher m = TE_TENS.matcher(t);
        if (!m.find()) return t;
        StringBuffer b = new StringBuffer();
        do {
            String tens = m.group(1);
            int v = tens.startsWith("i") ? 20 : tens.startsWith("m") ? 30 : tens.startsWith("n") ? 40 : 50;
            for (int i = 0; i < TE_UNITS.length; i++) if (TE_UNITS[i].equals(m.group(2))) v += TE_UNIT_VALUES[i];
            m.appendReplacement(b, String.valueOf(v));
        } while (m.find());
        m.appendTail(b);
        return b.toString();
    }
}
