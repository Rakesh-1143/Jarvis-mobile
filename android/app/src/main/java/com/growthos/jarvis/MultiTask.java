package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Several jobs in one sentence, every one of them done: "set an alarm for 6, turn off wifi, lower the brightness and
 * play believer", "open whatsapp and send hi to ravi and then turn on dnd", "turn on wifi and bluetooth". Up to 6 jobs.
 * Words that belong to the job before ("send hi to ravi saying let's meet and have lunch") stay with it. A part Jarvis
 * can't read by itself is kept so the AI can work out that part alone, while the others run at once. Plain Java, unit-tested.
 */
final class MultiTask {
    private MultiTask() { }

    static final int MAX = 6;

    /** Jobs that carry the user's own words: "and ..." after them is usually still those words. */
    private static final Set<VoiceCommand.Type> FREE_TEXT = EnumSet.of(VoiceCommand.Type.SEND_MESSAGE, VoiceCommand.Type.SMS, VoiceCommand.Type.EMAIL,
            VoiceCommand.Type.NOTE, VoiceCommand.Type.REMINDER, VoiceCommand.Type.SEARCH, VoiceCommand.Type.LIST_ADD, VoiceCommand.Type.LIST_REMOVE,
            VoiceCommand.Type.TYPE_IN, VoiceCommand.Type.TYPE, VoiceCommand.Type.CAL_ADD, VoiceCommand.Type.REMEMBER, VoiceCommand.Type.SCREEN_TASK);

    /** Whole sentences that are one job even with "and" in them (a routine, a list, a note...). */
    private static final Set<VoiceCommand.Type> WHOLE = EnumSet.of(VoiceCommand.Type.ROUTINE_SAVE, VoiceCommand.Type.AUTOMATION_SAVE,
            VoiceCommand.Type.LIST_ADD, VoiceCommand.Type.LIST_REMOVE, VoiceCommand.Type.NOTE, VoiceCommand.Type.REMINDER, VoiceCommand.Type.CAL_ADD,
            VoiceCommand.Type.EMAIL, VoiceCommand.Type.SMS, VoiceCommand.Type.EXPENSE_ADD, VoiceCommand.Type.REMEMBER, VoiceCommand.Type.TYPE_IN,
            VoiceCommand.Type.SCREEN_TASK);

    /** "turn on wifi and bluetooth": the second job borrows the first one's verb. */
    private static final Pattern VERB = Pattern.compile("^(turn on|turn off|switch on|switch off|open|close|call|increase|decrease|play|search|set)\\b");
    /** A verb alone, with nothing to act on: "play" from "play | phir | se ud chala". */
    private static final Pattern BARE_VERB = Pattern.compile("^(?:play|open|launch|call|dial|ring|search|find|send|message|text|whatsapp|set|start"
            + "|turn on|turn off|switch on|switch off|turn|switch|put|show|remind|add|chalao|lagao|karo|kar do)$");
    private static final Pattern TO_ME = Pattern.compile("^(?:me|us|myself)\\b.*");
    /** How a new job starts. After a job with the user's own words, anything else is still those words. */
    private static final String VERBS = "turn|switch|open|launch|close|call|dial|ring|set|play|search|find|send|message|text|whatsapp|"
            + "start|stop|pause|resume|increase|decrease|lower|raise|reduce|lock|take|read|show|go|remind|add|delete|remove|mute|unmute|put|make|"
            + "scroll|tap|click|navigate|book|check|wake|enable|disable|clear|what|how|tell";
    private static final Pattern STARTS_VERB = Pattern.compile("^(?:" + VERBS + ")\\b");
    private static final Pattern STARTS_JOB = Pattern.compile("^(?:" + VERBS + "|brightness|volume|torch|flashlight|wifi|bluetooth|dnd|silent)\\b");

    /** The words of each job (2 to 6), or an empty list when the sentence is one job. */
    private static final String SWITCH = "(?:wifi|wi-fi|bluetooth|mobile data|data|hotspot|torch|flashlight|location|gps|nfc|dnd|do not disturb|airplane mode|dark mode|battery saver)";
    private static final Pattern SWITCH_LIST = Pattern.compile("^(?:(?:turn|switch)\\s+(?:on|off)|enable|disable)\\s+" + SWITCH + "(?:\\s+" + SWITCH + ")+\\s+(?:and|aur|mariyu)\\s+" + SWITCH + "$"
            + "|^" + SWITCH + "(?:\\s+" + SWITCH + ")+\\s+(?:and|aur|mariyu)\\s+" + SWITCH + "\\s+(?:on|off)(?:\\s+(?:karo|kar do|cheyi|cheyyi|chey))?$");
    private static final Pattern NEXT_SWITCH = Pattern.compile("\\b(" + SWITCH + ")\\s+(?=" + SWITCH + "\\b)");

    /** "turn off wifi bluetooth and data" (said with no comma) gets its missing "and"s; anything else stays as it is. */
    static String listedSwitches(String t) {
        if (!SWITCH_LIST.matcher(t).matches()) return t;
        return NEXT_SWITCH.matcher(t).replaceAll("$1 and ");
    }

    static List<String> parts(String text) { return ReadOnce.together(() -> cut(text)); }

    private static List<String> cut(String text) {
        if (text == null) return new ArrayList<>();
        if (SpokenSearch.oneJob(clean(text))) return new ArrayList<>(); // "search in google and tell me the gold rate"
        if (PlaceReminder.one(text)) return new ArrayList<>(); // "when i reach the shop, remind me to buy milk, eggs and bread"
        List<String> two = Reword13.jobs(text); // "ravi ko … bolo aur priya ko … bolo"
        if (two != null) return two;
        List<String> parts = split(text);
        if (parts.isEmpty()) two = Reword13.joined(text); // "wifi off chesi bluetooth on chey"
        if (two == null && !TeluguScript.has(text) && !HindiScript.has(text)) parts = TwoJobs.each(clean(text), parts); // "lower the brightness turn on battery saver"
        if (oneSheetJob(text, two != null ? two : parts)) return new ArrayList<>();
        return RemindMore.listed(text, two != null ? two : parts); // "add milk to my list and remind me at 6 to buy it": the milk
    }

    /** What is sent and not said: "send priya the photo", "send ravi 200". */
    private static final Pattern THING = Pattern.compile("^send\\s+\\S+(?:\\s+\\S+)?\\s+(?:the|an?|my|your|his|her|their|this|that|these|those|it|them|one|some|all|same|money|cash|payment|rs|rupees|e-?mail|mail|photos?|pics?|pictures?|images?|videos?|songs?|links?|location|address|number|contact|screenshots?|files?|documents?|pdf|list|report|details|order|\\d+)\\b.*");

    /** "Tell priya hi", "send priya good morning" after these jobs: words for somebody whose name only the contacts know. In another app than WhatsApp ("open telegram and tell priya hi") it is a job for that app. */
    static boolean saidTo(String part, List<VoiceCommand> before) {
        List<String[]> splits = Everyday.messageSplits(part);
        if (splits.isEmpty() || splits.get(splits.size() - 1)[1].isEmpty() || THING.matcher(part.trim().toLowerCase(Locale.ROOT)).matches()) return false;
        for (VoiceCommand b : before) if (b.type == VoiceCommand.Type.OPEN_APP && !b.target.contains("whatsapp")) return false;
        return true;
    }

    private static String clean(String text) {
        return Pattern.replaceFirst(Pattern.replaceAll(text.toLowerCase(Locale.ROOT), "[.!?]+", " ", "\\s+", " ").trim(), "^(?:hey\\s+|ok\\s+|okay\\s+)?(?:jarvis|kalki)\\s*,?\\s+", "");
    }

    private static final Pattern ONE_SAYING = Pattern.compile("^(?:(?:vaa?l+aki|at?h?aniki|aa?meki|vaa?diki|vaa?riki|aa?yanaki|aa?vidaki)|\\S+(?:\\s\\S+)?\\s+(?:ki|ku|tho|to))\\s+(?:(?:message|msg|whatsapp|reply|sms)\\s+)?(?:chey|cheyi|cheyyi|cheyyandi|pampu|pampandi|pampinchu|pettu|cheppu|cheppandi)\\s+.+\\s+ani$");

    private static List<String> split(String text) {
        List<String> none = new ArrayList<>();
        if (HindiScript.has(text)) return HindiScript.originals(text, parts(HindiScript.latin(text)));
        if (TeluguScript.has(text)) return TeluguScript.originals(text, parts(TeluguScript.latin(text)));
        String t = Pattern.replaceFirst(clean(text),
                // "turn on wifi and bluetooth both", "wifi aur bluetooth dono on karo": "both" adds nothing
                "\\s+(?:both|both of them|dono|donon|dono ko|rendu|rendoo)(?=\\s+(?:on|off|band|chalu|bandh)\\b|$)", "");
        t = Pattern.replaceFirst(t, "^(open\\s+whatsapp)\\s+(?=(?:tell|ask|send|text|message)\\s+(?!(?:to|the)\\b)\\S+\\s+\\S)", "$1 and ",
                "^whatsapp\\s+(?:kholo|khol\\s*(?:ke|kar|do))\\s+(?=(?!aur\\b)\\S+(?:\\s+\\S+)?\\s+ko\\s)", "whatsapp kholo aur "); // "open whatsapp tell priya hi", "whatsapp kholke priya ko hi bolo"
        if (Reword14.onSpeaker(t) != null) return none; // "call amma and turn on the speaker"
        List<String> alarms = Reword12.twoAlarms(t);
        if (alarms != null || (alarms = TwoJobs.alarms(t)) != null || (alarms = AlarmDays.two(t)) != null || (alarms = MoreAlarms.two(t)) != null) return alarms;
        List<String> awhile = ForAWhile.of(t); // "torch on for 5 minutes", "silent the phone from 10 pm to 6 am"
        if (awhile != null) return awhile;
        t = Voice13.copyPaste(t); // "copy this and paste it in whatsapp": copy, open WhatsApp, paste
        List<String> closing = VideoWords.closing(t); // "close the video"
        if (closing != null) return closing;
        List<String> saying = TwoJobs.sayingThen(t); // "ravi ki message chey vastunna ani tarvata amma ki call chey": a call to all of these words
        if (saying != null) return saying;
        VoiceCommand whole = VoiceCommand.parse(t);
        if (AlarmChange.JOB.equals(whole.target) || TimeApart.JOB.equals(whole.target) || RemindMore.many(whole)) return none; // "change my 6 am alarm to 7", "the time difference between india and london": one job
        if (ONE_SAYING.matcher(t).matches() && t.indexOf(" ani ") < 0) return none; // "ravi ki message chey nenu tarvata call chesta ani": all of it is the message
        if (whole.type == VoiceCommand.Type.SEND_MESSAGE) { List<String> two = messageThen(t); if (two != null) return two; }
        List<String> jobs = TwoJobs.of(t, whole); // "remind me at 5 to call ravi and at 6 to go to the gym"
        if (jobs != null) return jobs;
        if (WHOLE.contains(whole.type) || PlayWords.oneJob(t) || OpenWords.part(t) != null) return none;
        // "open swiggy and order biryani", "open the calculator and add 25 and 30": one job in that app, not "open" + "open order biryani".
        if ((whole.type == VoiceCommand.Type.CALCULATE || whole.type == VoiceCommand.Type.SEARCH) && t.startsWith("open ") && !Phrasings.rewrite(t).equals(t)) return none;
        // English "and / then / ,", Hindi "aur / phir", Telugu "chesi / tarvata": each joining word is kept for the
        // words that go back together ("ravi ko message karo ki main aa raha hoon aur khana lao" stays as said).
        // "wifi aur bluetooth on karo", "turn wifi and bluetooth off": the on/off said once is for every switch.
        t = listedSwitches(t); // "turn off wifi bluetooth and data": "wifi and bluetooth and data"
        List<String> raw = ChainSplit.split(ChainSplit.shareTail(t));
        if (raw.size() < 3) return none;
        List<String> out = new ArrayList<>();
        List<VoiceCommand> kinds = new ArrayList<>();
        String verb = null;
        for (int i = 0; i < raw.size(); i += 2) {
            String part = raw.get(i).trim();
            String sep = i == 0 ? " and " : raw.get(i - 1);
            if (part.isEmpty()) continue;
            if (i + 2 < raw.size() && HimWords.looksUp(part + " and " + raw.get(i + 2).trim(), true)) { part += " and " + raw.get(i + 2).trim(); raw.set(i + 2, ""); } // "find sandeep and tell him hi": one job
            // "send hi to ravi saying let's meet and have lunch", "search tom and jerry on youtube": still the same job.
            if (!kinds.isEmpty() && FREE_TEXT.contains(kinds.get(kinds.size() - 1).type) && !STARTS_JOB.matcher(part).find()) {
                int last = out.size() - 1;
                out.set(last, ChainSplit.join(out.get(last), sep, part));
                kinds.set(kinds.size() - 1, read(out.get(last)));
                continue;
            }
            String later = Automations.offLater(part, kinds.isEmpty() ? null : kinds.get(kinds.size() - 1)); // "… aur 5 minute baad band karo"
            if (later != null) part = later;
            VoiceCommand c = read(part);
            if (c.type == VoiceCommand.Type.UNKNOWN && saidTo(part, kinds)) c = VoiceCommand.message("someone", part); // "tell priya hi": the contacts know the name (Conversation)
            // "sheet mein sales 5000 aur expenses 200 likho", "open the sheet and write sales 5000": all of it goes into the sheet.
            if (valuesOnly(c, part) && !kinds.isEmpty() && SheetWords.TARGET.equals(kinds.get(kinds.size() - 1).target)) {
                int last = out.size() - 1;
                VoiceCommand both = read(ChainSplit.join(out.get(last), sep, part));
                if (SheetWords.TARGET.equals(both.target)) { out.set(last, ChainSplit.join(out.get(last), sep, part)); kinds.set(last, both); continue; }
            }
            // "amma ki call chesi ravi ki hi ani pampu": "chesi" ("having done") carries the first job's verb "cheyi".
            if (c.type == VoiceCommand.Type.UNKNOWN && i + 1 < raw.size() && Pattern.matches("chesi|chesaka|chesi tarvata", raw.get(i + 1).trim())) {
                VoiceCommand done = read(part + " cheyi");
                if (done.type != VoiceCommand.Type.UNKNOWN) { part = part + " cheyi"; c = done; }
            }
            // "spotify kholo aur arijit ke gaane lagao": songs asked for right after opening a music app play there, not on YouTube.
            if (c.type == VoiceCommand.Type.SEARCH && c.loose && !kinds.isEmpty()) {
                String[] there = inMusicApp(part, kinds.get(kinds.size() - 1));
                if (there != null) { part = there[0]; c = read(part); }
            }
            // "youtube kholo aur kesariya chalao", "youtube open chesi kesariya pettu": the song plays in the app just opened
            // (never "open an app called kesariya").
            if ((c.type == VoiceCommand.Type.UNKNOWN || c.type == VoiceCommand.Type.OPEN_APP) && !kinds.isEmpty() && PLAY_IT.matcher(part).matches()) {
                String[] there = inMusicApp(part, kinds.get(kinds.size() - 1), true);
                if (there != null) { part = there[0]; c = read(part); }
            }
            // "set an alarm for 6 and a timer for 10 minutes": the verb said once is for both ("a"/"an" starts the second one).
            int words = part.split(" ").length;
            // A bare "airplane mode" takes only an on/off verb ("turn off wifi and airplane mode"), never "call",
            // "play", "open" or "close" ("call mom and airplane mode" must not call a contact "airplane mode").
            boolean switchVerb = verb != null && Pattern.matches("(?:turn|switch) (?:on|off)", verb);
            if ((c.type == VoiceCommand.Type.UNKNOWN || Reword6.bareSwitch(part) && switchVerb) && verb != null && (words <= 3 || words <= 6 && part.matches("(?:a|an|another)\\s+\\S.*")) && !STARTS_VERB.matcher(part).find()) {
                VoiceCommand borrowed = read(verb + " " + part);
                if (borrowed.type != VoiceCommand.Type.UNKNOWN) { part = verb + " " + part; c = borrowed; }
            }
            // Still unknown right after a job with the user's own words: it is part of those words.
            if (c.type == VoiceCommand.Type.UNKNOWN && !kinds.isEmpty() && FREE_TEXT.contains(kinds.get(kinds.size() - 1).type)) {
                int last = out.size() - 1;
                out.set(last, ChainSplit.join(out.get(last), sep, part));
                continue;
            }
            // "play phir se ud chala", "play fir se", "play aur ek gaana": a verb left with nothing to act on means the joining
            // word was part of a name or a song, not a second job: the sentence is one job.
            if (BARE_VERB.matcher(part).matches()) return none;
            Matcher v = VERB.matcher(part);
            if (v.find()) verb = v.group(1);
            out.add(part);
            kinds.add(c);
        }
        int known = 0;
        for (VoiceCommand k : kinds) if (k.type != VoiceCommand.Type.UNKNOWN) known++;
        if (out.size() < 2 || out.size() > MAX || known < 2) return none;
        return out;
    }

    /** "sheet open chesi sales 5000 rayi": all of it goes into the sheet, so one job, unless a real second job was said. */
    private static boolean oneSheetJob(String text, List<String> parts) {
        if (parts.size() < 2 || !SheetWords.TARGET.equals(VoiceCommand.parse(text).target)) return false;
        for (String p : parts) { VoiceCommand c = read(p); if (!SheetWords.TARGET.equals(c.target) && !valuesOnly(c, p)) return false; }
        return true;
    }

    /** Words that are only something to write ("expenses 200 likho", "notes good day rayi"), not a job like a call or an app. */
    private static boolean valuesOnly(VoiceCommand c, String part) {
        return c.type == VoiceCommand.Type.TYPE || (c.type == VoiceCommand.Type.NOTE || c.type == VoiceCommand.Type.EXPENSE_ADD || c.type == VoiceCommand.Type.UNKNOWN) && !STARTS_VERB.matcher(part).find();
    }

    /** "ravi ko message karo ki main late hoon aur phir amma ko call karo": a job said after "then", ending in its own verb. */
    private static final Pattern THEN_JOB = Pattern.compile("^(.+?)\\s+(?:aur phir|aur fir|aur uske baad|uske baad|and then|tarvata|taruvatha|aa tarvata)\\s+"
            + "(.+?\\s+(?:karo|kar do|kardo|cheyi|cheyyi|chey|lagao|laga do|kholo|chalao|pettu|open cheyi|call cheyi))$");
    private static final java.util.EnumSet<VoiceCommand.Type> THEN_OK = java.util.EnumSet.of(VoiceCommand.Type.CALL, VoiceCommand.Type.OPEN_APP,
            VoiceCommand.Type.TOGGLE, VoiceCommand.Type.TORCH, VoiceCommand.Type.HOME_DEVICE, VoiceCommand.Type.ALARM, VoiceCommand.Type.TIMER, VoiceCommand.Type.VOLUME, VoiceCommand.Type.RINGER, VoiceCommand.Type.MEDIA);

    /** {the message, the job after it}, when the words after "then" are a plain phone job; else null (all one message). */
    static List<String> messageThen(String t) {
        Matcher m = THEN_JOB.matcher(t);
        if (!m.matches()) return null;
        VoiceCommand job = read(m.group(2)), msg = read(m.group(1));
        if (!THEN_OK.contains(job.type) || job.loose || msg.type != VoiceCommand.Type.SEND_MESSAGE || msg.message == null || msg.message.isEmpty()) return null;
        List<String> out = new ArrayList<>();
        out.add(m.group(1));
        out.add(m.group(2));
        return out;
    }

    private static final Pattern MUSIC_APP = Pattern.compile("^(?:spotify|jiosaavn|saavn|gaana|wynk|wynk music|youtube music|yt music|amazon music|apple music)$");

    /** {the words, said in that app} when the step before opened a music app and these words play there; else null. */
    static String[] inMusicApp(String part, VoiceCommand before) { return inMusicApp(part, before, false); }

    private static final Pattern PLAY_IT = Pattern.compile("^.+\\s+(?:chalao|chala do|chalado|lagao|laga do|bajao|baja do|pettu|pettandi|play karo|play kar do|play cheyi|vinipinchu|vinipinchandi)$");

    /** youTubeToo: the step before may also have opened YouTube ("youtube kholo aur kesariya chalao"). */
    static String[] inMusicApp(String part, VoiceCommand before, boolean youTubeToo) {
        if (before == null || before.type != VoiceCommand.Type.OPEN_APP) return null;
        if (!MUSIC_APP.matcher(before.target).matches() && !(youTubeToo && before.target.equals("youtube"))) return null;
        String app = before.target;
        String[] tries = part.matches("^(?:play|search|find|put on)\\b.*") ? new String[]{part + " on " + app}
                : new String[]{app + " pe " + part, app + " lo " + part};
        for (String w : tries) {
            VoiceCommand c = VoiceCommand.parse(w);
            if (c.type == VoiceCommand.Type.SEARCH && app.equals(c.target) && !c.loose) return new String[]{w};
        }
        return null;
    }

    /** One part, with "call me later" / "message us" read as not a job of its own. */
    private static VoiceCommand read(String part) {
        VoiceCommand c = VoiceCommand.parse(part);
        if ((c.type == VoiceCommand.Type.CALL || c.type == VoiceCommand.Type.SEND_MESSAGE) && TO_ME.matcher(c.target).matches()
                || c.type == VoiceCommand.Type.SET_NAME)
            return new VoiceCommand(VoiceCommand.Type.UNKNOWN, part);
        return c;
    }
}
