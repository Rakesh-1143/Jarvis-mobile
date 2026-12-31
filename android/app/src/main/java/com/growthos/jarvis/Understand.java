package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Second look at what {@link VoiceCommand#parse} made of a sentence, for wordings it got wrong (found by running
 * everyday English and Hinglish commands through the parser):
 * <ul>
 * <li>"ravi ko whatsapp pe hello bolo" sent the words "whatsapp pe hello"; now just "hello".</li>
 * <li>"media volume full", "set ring volume to max", "ringtone full karo" weren't understood.</li>
 * </ul>
 * Pure Java, unit-tested.
 */
final class Understand {
    private static final Pattern MSG_APP = Pattern.compile("^(?:on\\s+)?(?:whatsapp|sms|message|msg)\\s+(?:pe|par|pai|se|mein|me|lo|par se)\\s+(.+)$");
    private static final Pattern STREAM = Pattern.compile("^(?:please\\s+)?(?:set\\s+|make\\s+|turn\\s+)?(?:the\\s+|my\\s+)?(media|music|video|ring|ringer|ringtone|notification|notifications|alarm(?=\\s+(?:volume|sound|tone)\\b)|call(?=\\s+(?:volume|sound)\\b)|in[- ]call)"
            + "(?:\\s+(?:volume|sound|tone))?(?:\\s+(?:to|at|ko))?\\s+(full|max|maximum|zero|0|mute|off|low|\\d{1,3})(?:\\s*(?:percent|%))?(?:\\s+(?:karo|kar do|kardo|cheyi|please))?$");

    private Understand() { }

    /** Set while a reworded sentence is read, so a rewording is never reworded again. */
    private static final ThreadLocal<Boolean> BUSY = ThreadLocal.withInitial(() -> false);

    static VoiceCommand fix(String text, VoiceCommand c) {
        if (c == null || text == null) return c;
        String t = text.toLowerCase(Locale.ROOT).replaceAll("[.!?,]+", " ").replaceAll("\\s+", " ").trim();
        VoiceCommand again = reworded(text, c);
        if (again != null) return again;
        if (agentWords(c, t)) return new VoiceCommand(VoiceCommand.Type.UNKNOWN, t);
        c = tidied(c, t);
        // A message that kept the app's name: "ravi ko whatsapp pe hello bolo".
        if (c.type == VoiceCommand.Type.SEND_MESSAGE && c.message != null) {
            Matcher m = MSG_APP.matcher(c.message.trim().toLowerCase(Locale.ROOT));
            if (m.matches()) return new VoiceCommand(c.type, c.target, m.group(1).trim());
        }
        if (c.type == VoiceCommand.Type.UNKNOWN) {
            Matcher s = STREAM.matcher(t);
            if (s.matches()) return stream(s.group(1), s.group(2));
            // "download instagram": an app, so the Play Store (never "download this photo")
            Matcher d = DOWNLOAD.matcher(t);
            if (d.matches() && AppMatcher.isKnownApp(d.group(1))) return new VoiceCommand(VoiceCommand.Type.SEARCH, "play store", d.group(1));
            VoiceCommand weekly = weeklyAlarm(VoicePatterns.stripRepeated(VoicePatterns.WAKE_START.matcher(HeardCleanup.tidy(text)).replaceFirst(""), VoiceCommand.POLITE_START));
            if (weekly != null) return weekly;
        }
        return c;
    }

    /**
     * The sentence said again in words the parser knows ({@link Reword}): only when nothing understood it, or for the few
     * wordings it is known to read wrongly. Null when there is nothing better.
     */
    private static VoiceCommand reworded(String text, VoiceCommand c) {
        if (BUSY.get()) return null;
        String t = VoicePatterns.WAKE_START.matcher(HeardCleanup.tidy(text)).replaceFirst("");
        t = VoicePatterns.stripRepeated(t, VoiceCommand.POLITE_START);
        String r = Reword.wrong(t);
        if (r == null) r = Reword2.wrong(t);
        java.util.List<String> tries = new java.util.ArrayList<>(12);
        java.util.List<Boolean> cutEnd = new java.util.ArrayList<>(12);
        if (r != null) { tries.add(r); cutEnd.add(false); }
        else if (c.type == VoiceCommand.Type.UNKNOWN) {
            // The wording itself, then a common mishearing fixed ("turn on mobile date"), then the polite words before the
            // command dropped, then the filler at both ends dropped ("can you please just quickly turn on the wifi for me"):
            // each also said in known words.
            String heard = Heard.fix(t), lead = Reword2.unlead(heard), plain = Reword2.unfill(heard);
            boolean cut = Reword2.cutsTail(heard);
            String[] words = {t, heard.equals(t) ? null : heard, lead, plain == null || plain.equals(lead) ? null : plain};
            for (int i = 0; i < words.length; i++) {
                String w = words[i];
                if (w == null) continue;
                boolean ends = i == 3 && cut;
                for (String x : new String[]{w == t ? null : w, Reword.unknown(w), Reword2.unknown(w)}) { tries.add(x); cutEnd.add(ends); }
            }
        }
        if (tries.isEmpty()) return null;
        BUSY.set(true);
        try {
            for (int i = 0; i < tries.size(); i++) {
                String w = tries.get(i);
                if (w == null) continue;
                VoiceCommand v = VoiceCommand.parse(w);
                // Words cut from the end ("now", "thanks", "for me") may be a message's, a name's or a search's own words.
                if (v.type != VoiceCommand.Type.UNKNOWN && !(cutEnd.get(i) && keepsWords(v.type))) return v;
            }
            return null;
        } finally {
            BUSY.set(false);
        }
    }

    /**
     * Commands that carry the owner's own words (a message, typed text, a note, a search) or a person's name: filler
     * dropped from the end of the sentence must not change them, so such a command is only taken from a rewording that
     * kept the end as said. Pure.
     */
    static boolean keepsWords(VoiceCommand.Type t) {
        switch (t) {
            case SEND_MESSAGE: case SMS: case SEND_LATER: case REPLY: case TYPE: case TYPE_IN: case NOTE: case EMAIL: case MAIL:
            case REMEMBER: case REMINDER: case CAL_ADD: case LIST_ADD: case SEARCH: case CALL: case WHATSAPP_CALL: case OPEN_CHAT:
                return true;
            default:
                return false;
        }
    }

    /**
     * "run the last job again", "show my job history", "start agent mode", "start live mode", "open your eyes", "start typing":
     * screen-agent words (handled by the agent when Jarvis control is on, live mode, the eyes and live typing before any
     * parsing) must never open or close an app called "the last job again" or "your eyes", or forget a memory.
     */
    private static boolean agentWords(VoiceCommand c, String t) {
        if (c.type != VoiceCommand.Type.OPEN_APP && c.type != VoiceCommand.Type.FORGET && c.type != VoiceCommand.Type.CLOSE_APP) return false;
        return AgentExtras.parse(t) != null || AgentRules.startsMode(t) || LiveMode.command(t) != null || Eyes.command(t, false, false) != null || TypingWords.starts(t) || TypingWords.stops(t); // "start live mode", "live mode band karo"
    }

    private static final Pattern CALL_TAIL = Pattern.compile("^(.+?)\\s+(?:again|back|once more|one more time|now|right now|immediately|quickly|urgently)$");
    private static final Pattern DOWNLOAD = Pattern.compile("^(?:please\\s+)?download\\s+(?:the\\s+)?([a-z][a-z0-9 ]{1,25}?)(?:\\s+app)?$");
    private static final Pattern TOLD_TO = Pattern.compile("^(?:him|her|them)\\s+to\\s+(.+)$");
    private static final Pattern FROM_HERE = Pattern.compile("^from\\s+(?:home|here|my location|my current location|current location|my place)\\s+to\\s+(.+)$");
    /** Kinds of songs. "Play old hindi songs" looks for all of its words; "play arijit singh songs" for the singer. */
    private static final String KIND = "(?:(?:hindi|telugu|tamil|kannada|malayalam|marathi|bengali|punjabi|gujarati|bhojpuri|english|korean|bollywood|tollywood|kollywood|latest|new|romantic|sad|happy|party|devotional|bhakti|love|dance|workout|gym|wedding|marriage"
            + "|birthday|\\d0s|retro|melody|folk|trending|viral|rap|hip\\s?hop|pop|rock|dj|remix|item|mass|lofi|sufi|classical|carnatic|patriotic|motivational|instrumental|kids|children|nursery|travel|road trip|christmas|holi|diwali|ganesh|ganesha|krishna|shiva|hanuman|ayyappa|durga"
            + "|jesus|christian|unplugged|acoustic|most|famous|popular|hit|super|top|best|good|old|slow|relaxing|sleep|study|bass|bgm|movie|film|cinema|\\d{1,3})(?:\\s+|$))+";
    private static final Pattern SONG_KIND = Pattern.compile("^(?:hindi|telugu|tamil|kannada|malayalam|marathi|bengali|punjabi|gujarati|english|bollywood|tollywood|latest|new|romantic|sad|party|devotional|love|dance|workout|gym|wedding|90s|80s|retro|melody|folk|trending)$"),
            SONG_KINDS = Pattern.compile("^(?!.*\\b(?:songs?|music)\\b)(?:" + KIND + "|(?:old|new|latest|best|top|hit) .+|.+ (?:old|new|latest|best|top|hit))$"), SONGS_SAID = Pattern.compile(".*\\b(?:songs?|music|gaan[ae]|gan[ae]|gaanon|paa?ta(?:lu)?|paa?tala)\\b.*");

    /** Words that don't belong in a target: "call ravi again" calls "ravi", "telling him to call me" sends "please call me". */
    private static VoiceCommand tidied(VoiceCommand c, String t) {
        Matcher m;
        switch (c.type) {
            case CALL: case WHATSAPP_CALL:
                if ((m = CALL_TAIL.matcher(c.target)).matches() && !c.target.matches("\\d[\\d ]*.*")) return keep(c, new VoiceCommand(c.type, m.group(1), c.message));
                return c;
            case SEND_MESSAGE:
                if ((m = TOLD_TO.matcher(c.message.trim())).matches()) return keep(c, new VoiceCommand(c.type, c.target, "please " + m.group(1)));
                return c;
            case NAVIGATE:
                if ((m = FROM_HERE.matcher(c.target)).matches()) return keep(c, new VoiceCommand(c.type, m.group(1), c.message));
                if (c.target.matches("(?:inti|intiki|illu|maa inti|naa inti)")) return keep(c, new VoiceCommand(c.type, "home", c.message));
                return c;
            case MAP_SEARCH: // "nearest atm kahan hai", "yahan se station kitna door hai"; "how far is the moon" is no trip
                if (c.target.matches("dir:(?:the\\s+)?(?:moon|sun|mars|venus|jupiter|saturn|stars?|space|pluto|mercury|neptune|uranus)")) return new VoiceCommand(VoiceCommand.Type.UNKNOWN, t);
                String place = c.target.replaceFirst("\\s+(?:kahan|kaha|kidhar|kithe|ekkada)(?:\\s+(?:hai|he|undi|unnadi))?$", "").replaceFirst("^dir:(?:yahan|idhar|ikkada)\\s+(?:se|nundi)\\s+", "dir:");
                return place.equals(c.target) || place.isEmpty() || place.equals("dir:") ? c : keep(c, new VoiceCommand(c.type, place, c.message));
            case SEARCH:
                // "play hindi songs" searches "hindi songs", not the word "hindi"
                if (!c.loose || !"youtube".equals(c.target)) return c;
                String kind = kindInEnglish(c.message);
                boolean songs = SONG_KIND.matcher(kind).matches() || SONGS_SAID.matcher(t).matches() && SONG_KINDS.matcher(kind).matches();
                return songs ? keep(c, VoiceCommand.withMessage(c, kind + " songs")) : c;
            default: return c;
        }
    }

    /** "Purane hindi", "koi kotha telugu": "old hindi", "new telugu". Other words stay as they are. */
    private static String kindInEnglish(String words) {
        String k = words.replaceFirst("^(?:koi|kuch|konni|edaina)\\s+", "").replaceFirst("^(?:puraa?n[aei]|paa?th?a)(?=\\s|$)", "old").replaceFirst("^(?:nay[aei]|nai|kott?h?a)(?=\\s|$)", "new");
        return SONG_KINDS.matcher(k).matches() ? k : words;
    }

    private static final String DAY = "(sunday|monday|tuesday|wednesday|thursday|friday|saturday)s?";
    private static final String TIME = "(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm|a m|p m|in the morning|in the evening|at night)?";
    private static final String SET = "^(?:(?:set|put|create|make|add|keep)\\s+(?:me\\s+)?(?:an?\\s+|the\\s+|my\\s+)?)?(?:repeating\\s+|weekly\\s+)?alarm\\s+";
    // "set an alarm for 7 am every monday", "alarm at 6 on sundays", "set an alarm for every monday at 8 am"
    private static final Pattern WEEKLY_AFTER = Pattern.compile(SET + "(?:for|at)\\s+" + TIME + "\\s+(?:every|each|on)\\s+" + DAY + "$");
    private static final Pattern WEEKLY_FIRST = Pattern.compile(SET + "(?:for\\s+|on\\s+)?(?:every|each)\\s+" + DAY + "\\s+(?:at\\s+)?" + TIME + "$");
    private static final Pattern PLURAL_DAY = Pattern.compile(SET + "(?:for\\s+|on\\s+)?" + DAY + "\\s+(?:at\\s+)?" + TIME + "$");

    /**
     * An alarm said to ring every week on one day: ALARM "07:00" with "weekly:2" (every Monday). "on monday" alone is the
     * next Monday only, which the clock app can't be asked for, so only "every monday" / "on mondays" count.
     */
    static VoiceCommand weeklyAlarm(String t) {
        Matcher m = WEEKLY_AFTER.matcher(t);
        String day, h, mi, ap;
        if (m.matches()) {
            if (!t.matches(".*\\b(?:every|each)\\b.*") && !t.endsWith("s")) return null; // "on monday": once, not every week
            h = m.group(1); mi = m.group(2); ap = m.group(3); day = m.group(4);
        } else if ((m = WEEKLY_FIRST.matcher(t)).matches()) {
            day = m.group(1); h = m.group(2); mi = m.group(3); ap = m.group(4);
        } else if ((m = PLURAL_DAY.matcher(t)).matches() && t.matches(".*days\\b.*")) {
            day = m.group(1); h = m.group(2); mi = m.group(3); ap = m.group(4);
        } else return null;
        String clock = VoiceCommand.clock(h, mi, ap == null ? null : ap.replace("a m", "am").replace("p m", "pm"));
        if (clock == null) return null;
        int n = java.util.Arrays.asList("sunday", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday").indexOf(day) + 1;
        return new VoiceCommand(VoiceCommand.Type.ALARM, clock, "weekly:" + n);
    }

    private static VoiceCommand keep(VoiceCommand old, VoiceCommand v) { v.loose = old.loose; v.askBrain = old.askBrain; v.when = old.when; return v; }

    private static VoiceCommand stream(String which, String level) {
        String w = which.replace("-", " ");
        String v = level.matches("full|max|maximum") ? "100" : level.matches("zero|0|mute|off") ? "0" : level.equals("low") ? "20" : String.valueOf(Math.min(100, Integer.parseInt(level)));
        if (w.matches("media|music|video")) return v.equals("100") ? new VoiceCommand(VoiceCommand.Type.VOLUME, "max") : new VoiceCommand(VoiceCommand.Type.VOLUME_SET, v);
        String s = w.startsWith("ring") ? "ring" : w.startsWith("notification") ? "notification" : w.equals("alarm") ? "alarm" : "call";
        return new VoiceCommand(VoiceCommand.Type.STREAM_VOLUME, s + ":" + v);
    }

}
