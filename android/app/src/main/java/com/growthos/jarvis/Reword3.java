package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Third look at a sentence, for how the owner speaks through phone recognition (Indian English with Hindi mixed in),
 * found with {@code IndianPhrasingsProbeTest}:
 * <ul>
 * <li>Filler around the command: "bhai open youtube", "yaar call rahul", "go back na", "open camera yaar". Dropped when
 * nothing understood the sentence, or when the filler ended up in a name ("call rahul yaar" called "rahul yaar").
 * A message's own words keep it ("message ravi saying call me yaar").</li>
 * <li>Common mishearings ({@link Heard#fix}, e.g. "set a remainder", "set allarm") inside the parser, so they also work
 * as one step of several.</li>
 * <li>A few wordings read wrongly: "make call to office" (a calendar entry), "start a timer of 2 minutes" (an app),
 * "show route to mg road" (an app), "make brightness full", "yaad dilana kal subah ...".</li>
 * <li>Leftovers in a target: "call mummy ko" (the Hindi "to").</li>
 * </ul>
 * Calls and messages stay calls and messages, so they still ask first. Pure Java, unit-tested.
 */
final class Reword3 {
    private Reword3() { }

    /** Set while a reworded sentence is read, so a rewording is never reworded again. */
    private static final ThreadLocal<Boolean> BUSY = ThreadLocal.withInitial(() -> false);

    /**
     * Words said before a command that add nothing ("bhai", "yaar", "arre"); never before "ko"/"se" ("bhai ko call karo" is a
     * person). Not "haan": "haan call karo" answers a question.
     */
    private static final Pattern LEAD = Pattern.compile("^(?:bhai|bhaiya|bhaiyya|yaar|yar|yr|arre|arey|arrey|abe|oye|oi|acha|accha|achha|achcha|suno|sunno|dekho|ek\\s+kaam\\s+karo|bro|dude"
            + "|" + Reword3.HEY + ")\\s*,?\\s+(?!(?:ko|ku|se|ka|ki|ke|ne|ka|kaa)\\b)");
    /**
     * English words said to get attention before a command ("hey", "listen", "look", "so", "um"): never the app, the
     * search or the person. Not "listen to" or "look for/at/up" (those are the command), not before "no"/"yes", and only
     * as the first word.
     */
    static final String HEY = "(?:hey|hi|hello|oh|so|um|umm|uh|uhh|hmm|hm|well|listen(?!\\s+(?:to|kar|karo)\\b)|look(?!\\s+(?:for|at|up|into|after|like)\\b))"
            + "(?!\\s*,?\\s+(?:no|nope|yes|yeah|nahi|haan|god|wow)\\b)"; // "oh no", "oh yes" are answers, not filler before a command
    /**
     * Words said after a command that add nothing ("na", "yaar", "jaldi"). Not "ji", "bhai" or "didi": "papa ji" and
     * "rahul bhai" are how people save names.
     */
    private static final Pattern TAIL = Pattern.compile("\\s+(?:na|naa|yaar|yar|yr|re|bro|jaldi|jaldi\\s+se|jaldi\\s+karo|zara|abhi|please|pls|plz|ok|okay)$");
    /** The same words as whole words at either end of a name or a search. */
    private static final Pattern IN_TARGET = Pattern.compile("^(?:bhai|bhaiya|yaar|yar|arre|arey|abe|oye|acha|accha|achha|suno|dekho|bro|hey|listen|hmm|um|uh)\\s+\\S.*"
            + "|.*\\S\\s+(?:na|naa|yaar|yar|yr|re|bro|jaldi|zara|abhi|please|pls|plz)$");
    /**
     * A search's app that is only the words said before the command: "hey search kesariya" read "hey" as the app,
     * "bhai search ipl score" read "bhai", "hey can you search kesariya" read "hey can you".
     */
    private static final Pattern LEAD_AS_APP = Pattern.compile("^(?:(?:bhai|bhaiya|bhaiyya|yaar|yar|yr|arre|arey|arrey|abe|oye|oi|acha|accha|achha|achcha|suno|sunno|dekho|bro|dude"
            + "|hey|hi|hello|oh|so|um|umm|uh|uhh|hmm|hm|well|listen|look|ok|okay|can you|could you|please|just)(?:\\s+|$))+$");

    private static final String[][] RULES = {
            // "make call to office" was a calendar entry called "Call to office"
            // (a name only: "place a call to ravi later" stays a reminder)
            {"^(?:make|do|place|give|put)\\s+(?:a\\s+|one\\s+|ek\\s+)?(?:phone\\s+)?call\\s+(?:to|for)\\s+(?!.*\\b(?:later|tomorrow|tonight|today|morning|evening|night|baad|kal)$)((?!(?:me|him|her|them|us)\\b)[a-z]+(?:\\s+[a-z]+)?)$", "call $1"},
            // "start a timer of 2 minutes" opened an app called "a timer of 2 minutes"
            {"^(?:start|put|keep|set|create|run)\\s+(?:a\\s+|an\\s+|the\\s+|one\\s+)?timer\\s+(?:of|for|on)\\s+(.+)$", "set a timer for $1"},
            // "show route to mg road", "show me the way to the airport", "give me directions to the station" (never "the way to make pasta")
            {"^(?:show|give)\\s+(?:me\\s+)?(?:the\\s+)?(?:route|way|directions?|path|rasta|raasta)\\s+(?:to|for|till)\\s+((?!(?:make|cook|do|get|be|learn|use|play|fix|say|write|lose|earn|save)\\b).+)$", "navigate to $1"},
            // "make brightness full", "keep the brightness low"
            {"^(?:make|keep|put|set|turn|do|kar\\s+do)\\s+(?:the\\s+|my\\s+)?(?:screen\\s+)?brightness\\s+(?:to\\s+|at\\s+)?(?:full|max|maximum|high|highest)$", "full brightness"},
            {"^(?:make|keep|put|set|turn|do)\\s+(?:the\\s+|my\\s+)?(?:screen\\s+)?brightness\\s+(?:to\\s+|at\\s+)?(?:low|lowest|min|minimum|less|dim)$", "low brightness"},
            {"^(?:make|keep|put|set|turn)\\s+(?:the\\s+|my\\s+)?volume\\s+(?:to\\s+|at\\s+)?(?:low|lowest|min|minimum|less)$", "volume down"},
            // "yaad dilana kal subah doctor appointment": the time said after "yaad dilana"
            {"^yaad\\s+(?:dilana|dilao|dila\\s+dena|dila\\s+do)\\s+kal\\s+subah\\s+(?:ki\\s+|ke\\s+|ko\\s+)?(.+)$", "remind me tomorrow morning to $1"},
            {"^yaad\\s+(?:dilana|dilao|dila\\s+dena|dila\\s+do)\\s+kal\\s+(?:shaam|sham)\\s+(?:ki\\s+|ke\\s+|ko\\s+)?(.+)$", "remind me tomorrow evening to $1"},
            {"^yaad\\s+(?:dilana|dilao|dila\\s+dena|dila\\s+do)\\s+kal\\s+raat\\s+(?:ki\\s+|ke\\s+|ko\\s+)?(.+)$", "remind me tomorrow night to $1"},
            // "rahul ko message bhejo ki kal milte hain": "bhejo" (send) as the verb
            {"^([a-z]+(?:\\s+[a-z]+)?)\\s+ko\\s+(?:message|msg|whatsapp)\\s+(?:bhejo|bhej\\s+do|bhejna|bhej\\s+dena)\\s+(?:ki\\s+)?(.+)$", "message $1 saying $2"},
    };
    private static final Pattern[] RULES_P = new Pattern[RULES.length];
    static {
        for (int i = 0; i < RULES.length; i++) RULES_P[i] = Pattern.compile(RULES[i][0]);
    }

    /** "call mummy ko": the Hindi "to" left at the end of the name. */
    private static final Pattern CALL_KO = Pattern.compile("^(.+?)\\s+(?:ko|ku|ke|ki)$");

    /**
     * What {@link VoiceCommand#parse} made of {@code text} ({@code c}), made better when the sentence had filler,
     * a common mishearing, or a wording known to be read wrongly. Returns {@code c} itself when nothing is better.
     */
    static VoiceCommand fix(String text, VoiceCommand c) {
        if (c == null || text == null || BUSY.get()) return c;
        c = tidied(c);
        String t = VoicePatterns.stripRepeated(VoicePatterns.WAKE_START.matcher(HeardCleanup.tidy(text)).replaceFirst(""), VoiceCommand.POLITE_START);
        if (t.isEmpty()) return c;
        // "start a timer", "put an alarm": the "start/open" catch-all must not open an app called "a timer"; Jarvis asks for the time.
        if (c.type == VoiceCommand.Type.OPEN_APP && AskMissing.bare(t) != null) return new VoiceCommand(VoiceCommand.Type.UNKNOWN, t);
        boolean catchAll = c.type == VoiceCommand.Type.UNKNOWN || c.type == VoiceCommand.Type.OPEN_APP || c.type == VoiceCommand.Type.CAL_ADD;
        boolean fillerInTarget = !catchAll && fillerIn(c);
        if (!catchAll && !fillerInTarget) return c;
        String plain = unfill(t), lead = unlead(t);
        String both = plain != null && !plain.equals(lead) ? plain : null; // filler dropped at the end too
        // Words cut from the end ("na", "please", "abhi") may be a message's or a name's own: such a command is only taken
        // from the sentence with its end as said ("message ravi saying aaja na" keeps "aaja na").
        boolean cut = both != null && TAIL.matcher(lead == null ? t : lead).find();
        BUSY.set(true);
        try {
            if (catchAll) {
                // A wording read wrongly, said as it is or without its filler: only these may replace an app or a calendar entry.
                for (String w : new String[]{t, lead, both}) {
                    VoiceCommand v = known(rule(w));
                    if (v != null && !(cut && w == both && Understand.keepsWords(v.type))) return v;
                }
                if (c.type != VoiceCommand.Type.UNKNOWN && !(c.type == VoiceCommand.Type.OPEN_APP && fillerIn(c))) return c;
                // Nothing understood it (or "open youtube na" kept the "na"): a mishearing fixed, the filler dropped.
                String heard = Heard.fix(t);
                String[] words = {heard.equals(t) ? null : heard, lead, lead == null ? null : Heard.fix(lead), both, both == null ? null : Heard.fix(both)};
                for (int i = 0; i < words.length; i++) {
                    VoiceCommand v = known(words[i]);
                    if (v != null && cut && i >= 3 && Understand.keepsWords(v.type)) continue;
                    if (v != null && (c.type == VoiceCommand.Type.UNKNOWN || v.type == c.type)) return v;
                }
                return c;
            }
            // "call rahul yaar", "bhai rahul ko message bhejo ...": the same kind of command, without the filler in the name.
            VoiceCommand v = known(plain);
            if (v == null) v = known(rule(plain));
            if (v == null || v.type != c.type) return c;
            // Only the name loses its filler: a message's own words stay as the parser read them ("... kal milte hain na").
            if (c.type == VoiceCommand.Type.SEND_MESSAGE || c.type == VoiceCommand.Type.SMS) return keep(c, new VoiceCommand(c.type, v.target, c.message));
            return v;
        } finally {
            BUSY.set(false);
        }
    }

    /** The sentence without the filler words around the command, or null when there were none. */
    static String unfill(String t) {
        if (t == null) return null;
        String s = t, before;
        do {
            before = s;
            s = LEAD.matcher(s).replaceFirst("");
            s = TAIL.matcher(s).replaceFirst("");
        } while (!s.equals(before) && !s.isEmpty());
        return s.isEmpty() || s.equals(t) ? null : s;
    }

    /** Only the filler words before the command dropped (the end, where a message's words are, stays), or null. */
    static String unlead(String t) {
        if (t == null) return null;
        String s = t, before;
        do {
            before = s;
            s = LEAD.matcher(s).replaceFirst("");
        } while (!s.equals(before) && !s.isEmpty());
        return s.isEmpty() || s.equals(t) ? null : s;
    }

    /** A wording known to be read wrongly, said in words the parser reads right, or null. */
    static String rule(String t) {
        if (t == null || t.isEmpty()) return null;
        for (int i = 0; i < RULES_P.length; i++) {
            Matcher m = RULES_P[i].matcher(t);
            if (m.matches()) {
                String out = VoicePatterns.oneSpace(m.replaceFirst(RULES[i][1])).trim();
                return out.equals(t) ? null : out;
            }
        }
        return null;
    }

    /** True when filler ended up in a name, an app or a search ("rahul yaar", "camera yaar", "kesariya na"). */
    private static boolean fillerIn(VoiceCommand c) {
        switch (c.type) {
            case CALL: case WHATSAPP_CALL: case OPEN_APP: case CLOSE_APP: case NAVIGATE: case SEND_MESSAGE: case SMS:
                return IN_TARGET.matcher(c.target.trim()).matches();
            case SEARCH:
                return IN_TARGET.matcher(c.message.trim()).matches() || !c.target.trim().isEmpty() && LEAD_AS_APP.matcher(c.target.trim()).matches();
            default:
                return false;
        }
    }

    /** The command for these words, or null when none (the words are read in full, rewordings included, then tidied). */
    private static VoiceCommand known(String w) {
        if (w == null || w.isEmpty()) return null;
        VoiceCommand v = VoiceCommand.parse(w);
        return v.type == VoiceCommand.Type.UNKNOWN ? null : tidied(v);
    }

    /** Leftovers in a target: "call mummy ko" calls "mummy". */
    private static VoiceCommand tidied(VoiceCommand c) {
        Matcher m;
        switch (c.type) {
            case CALL: case WHATSAPP_CALL:
                if ((m = CALL_KO.matcher(c.target.trim())).matches()) return keep(c, new VoiceCommand(c.type, m.group(1), c.message));
                return c;
            default:
                return c;
        }
    }

    private static VoiceCommand keep(VoiceCommand old, VoiceCommand v) { v.loose = old.loose; v.askBrain = old.askBrain; v.when = old.when; return v; }
}
