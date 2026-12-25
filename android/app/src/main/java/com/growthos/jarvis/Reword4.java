package com.growthos.jarvis;

import java.util.EnumSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fourth look at a sentence, for wordings found with {@code VoiceAccuracy4ProbeTest}:
 * <ul>
 * <li>A correction said mid-sentence: "set alarm for 6, no 7", "timer for 10 minutes sorry 15 minutes", "remind me at 9
 * actually 10 to take medicine", "call papa sorry call mummy". The last number (or name) said is the one meant.</li>
 * <li>Long polite forms: "would you mind setting an alarm for 6", "would you be able to call papa", "i was wondering if you
 * could ...", "can you tell me who called me".</li>
 * <li>Questions said other ways: "who all called me today", "what's showing on the screen", "which day is it today".</li>
 * <li>Hindi times and lengths said without a verb: "saat baje alarm", "paanch minute ka timer", "aath baje yaad dilana
 * dawai lene ka".</li>
 * <li>A bare "make call", "take me there": no person or place said, so Jarvis asks ({@link AskMissing}).</li>
 * </ul>
 * Only sentences nothing understood (or understood as an app, a calendar entry or a half-read command) are reworded, so
 * nothing that already worked changes. Calls and messages stay calls and messages, so they still ask first. Pure Java.
 */
final class Reword4 {
    private Reword4() { }

    /** Set while a reworded sentence is read, so a rewording is never reworded again. */
    private static final ThreadLocal<Boolean> BUSY = ThreadLocal.withInitial(() -> false);

    // ---------- corrections ----------

    /** Words that take back what was just said ("no", "sorry", "i mean", "actually", "nahi"). */
    private static final String TAKE_BACK = "(?:no\\s+no|no\\s+wait|wait\\s+no|no\\s+sorry|sorry\\s+no|no\\s+i\\s+mean|sorry\\s+i\\s+mean|i\\s+mean\\s+to\\s+say|i\\s+mean"
            + "|no\\s+actually|actually\\s+no|actually|sorry|wait|make\\s+it|make\\s+that|or\\s+rather|rather|nahi\\s+nahi|nahi|no)";
    /** A time or an amount: "6", "5 30", "6:30", "7 pm", "40". */
    private static final String NUM = "(?:\\d{1,2}(?:[:.]\\d{2}|\\s\\d{2})?(?:\\s?[ap]m)?|\\d{1,4})";
    private static final String UNIT = "(?:minutes?|mins?|hours?|hrs?|seconds?|secs?|percent|baje|o'?clock)";
    private static final Pattern FIX_NUM = Pattern.compile("\\b(" + NUM + ")(\\s+" + UNIT + ")?\\s+" + TAKE_BACK + "\\s+(?:it\\s+|to\\s+|for\\s+|at\\s+)?(" + NUM + ")(\\s+" + UNIT + ")?\\b");
    /** "call papa sorry call mummy", "call rahul no priya": the second name. Not "call lag nahi raha" (the call isn't going through). */
    private static final Pattern FIX_CALL = Pattern.compile("^(?!.*\\bnahin?\\s+(?:raha|rahi|rahe|ho|lag|aa|mil|ja)\\b)((?:video\\s+)?call)\\s+([a-z]+(?:\\s+[a-z]+)?)\\s+" + TAKE_BACK + "\\s+(?:(?:video\\s+)?call\\s+)?([a-z]+(?:\\s+[a-z]+)?)((?:\\s+on\\s+(?:whatsapp|speaker))?)$");

    /** Commands with a time, amount or person that a correction can change (never a message: its words are the owner's). */
    private static final Set<VoiceCommand.Type> CORRECTABLE = EnumSet.of(VoiceCommand.Type.UNKNOWN, VoiceCommand.Type.ALARM, VoiceCommand.Type.TIMER,
            VoiceCommand.Type.REMINDER, VoiceCommand.Type.REMINDER_PLAN, VoiceCommand.Type.VOLUME_SET, VoiceCommand.Type.BRIGHTNESS,
            VoiceCommand.Type.CALL, VoiceCommand.Type.WHATSAPP_CALL, VoiceCommand.Type.OPEN_APP, VoiceCommand.Type.CAL_ADD);

    /** The sentence with a spoken correction applied ("set alarm for 6 no 7" → "set alarm for 7"), or the sentence as it was. */
    static String corrected(String t) {
        if (t == null || t.isEmpty()) return t;
        Matcher c = FIX_CALL.matcher(t);
        if (c.matches()) return c.group(1) + " " + c.group(3) + c.group(4);
        String s = t;
        for (int i = 0; i < 3; i++) {
            Matcher m = FIX_NUM.matcher(s);
            if (!m.find()) break;
            String unit = m.group(4) != null ? m.group(4) : m.group(2) != null ? m.group(2) : "";
            s = VoicePatterns.oneSpace(s.substring(0, m.start()) + m.group(3) + unit + s.substring(m.end())).trim();
        }
        return s;
    }

    // ---------- wordings ----------

    /** Tried when nothing understood the sentence (or only the catch-all "open"/calendar read it): said again in known words. */
    private static final String[][] RULES = {
            // "make call", "place a phone call": nobody named, so Jarvis asks who
            {"^(?:make|place|do|give)\\s+(?:a\\s+|one\\s+|ek\\s+)?(?:phone\\s+)?call$", "call someone"},
            // long polite starts ("would you" is already gone): "mind setting an alarm", "be able to call papa"
            {"^(?:be\\s+able\\s+to|be\\s+so\\s+kind\\s+as\\s+to|be\\s+kind\\s+enough\\s+to|kindly|possibly|help\\s+me\\s+(?:to\\s+)?)\\s+(.+)$", "$1"},
            {"^i\\s+(?:was\\s+wondering|wonder|was\\s+thinking)\\s+if\\s+you\\s+(?:could|can|would|will)\\s+(?:please\\s+)?(.+)$", "$1"},
            {"^is\\s+it\\s+possible\\s+(?:for\\s+you\\s+)?to\\s+(.+)$", "$1"},
            {"^(?:check|tell\\s+me|let\\s+me\\s+know|find\\s+out)\\s+((?:what|who|how|when|which|whether|if)\\b.+)$", "$1"},
            // questions said other ways
            {"^who\\s+(?:all\\s+)?(?:called|rang|was\\s+calling|tried\\s+calling|tried\\s+to\\s+call)(?:\\s+me)?(?:\\s+(?:just\\s+now|recently|earlier|today|in\\s+the\\s+morning|a\\s+while\\s+ago|now))*$", "who called me"},
            {"^(?:any|were\\s+there\\s+any|are\\s+there\\s+any)?\\s*calls?\\s+(?:that\\s+)?i\\s+missed(?:\\s+today)?$|^did\\s+i\\s+miss\\s+any\\s+calls?(?:\\s+today)?$", "any missed calls"},
            {"^what(?:'s|s|\\s+is)\\s+(?:there\\s+|showing\\s+|written\\s+|displayed\\s+|visible\\s+)?(?:on|in)\\s+(?:the|my|this)\\s+screen(?:\\s+right\\s+now|\\s+now)?$"
                    + "|^what(?:'s|s|\\s+is)\\s+(?:showing|written|displayed)\\s+(?:on|in)\\s+(?:the|my|this)\\s+screen$|^what\\s+does\\s+(?:the|my|this)\\s+screen\\s+say$", "read the screen"},
            {"^which\\s+day\\s+is\\s+(?:it\\s+)?(?:today|it)(?:\\s+today)?$", "what day is today"},
            {"^what\\s+notifications\\s+do\\s+i\\s+have$|^what\\s+are\\s+my\\s+(?:new\\s+)?notifications$", "read my notifications"},
            {"^go\\s+back\\s+to\\s+(?:the\\s+)?home(?:\\s+screen)?$", "go to home screen"},
            // "set a reminder for 15 minutes from now", "remind me in an hour from now to ..."
            {"^(?:set|create|add|put|keep)\\s+(?:a\\s+|an\\s+|one\\s+)?reminder\\s+(?:for|in|after)\\s+(.+?)\\s+from\\s+now(.*)$", "remind me in $1$2"},
            {"^remind\\s+me\\s+(?:in|after|for)\\s+(.+?)\\s+from\\s+now(.*)$", "remind me in $1$2"},
            // Hindi: a time or a length with no verb ("saat baje alarm", "paanch minute ka timer", "aadha ghanta timer lagao")
            {"^(.*\\b(?:baje|bajey))\\s+(?:ka\\s+|ki\\s+|wala\\s+|vala\\s+)?alarm$", "$1 ka alarm laga do"},
            {"^(.+?\\s+(?:minute|minutes|min|mins|minat|ghante|ghanta|ganta|gante|second|seconds|sec|secs))\\s+(?:ka\\s+|ki\\s+|ke\\s+)?timer(?:\\s+(?:lagao|laga\\s+do|laga\\s+dena|chalu\\s+karo|start\\s+karo|set\\s+karo))?$", "$1 ka timer laga do"},
            // "aath baje yaad dilana dawai lene ka", "shaam saat baje yaad dilana ki gym jaana hai"
            {"^(.*\\b(?:baje|bajey))\\s+(?:mujhe\\s+)?yaad\\s+(?:dilana|dilao|dila\\s+do|dila\\s+dena)\\s+(?:ki\\s+|ke\\s+)?(.+)$", "remind me at $1 to $2"},
            // "volume ekdum kam karo", "screen ki brightness badhao": the extra words change nothing
            {"^(volume|awaaz|aawaz|brightness)\\s+(?:ekdum|bilkul|poora|pura|puri|poori)\\s+(.+)$", "$1 $2"},
            {"^(?:screen|phone|mobile)\\s+(?:ki|ka)\\s+(brightness|volume)\\s+(.+)$", "$1 $2"},
            // "lofi chalao youtube pe": the app said last
            {"^(.+?)\\s+(chalao|chala\\s+do|lagao|laga\\s+do|bajao|baja\\s+do)\\s+(youtube|spotify|youtube\\s+music)\\s+(?:pe|par|mein|me)$", "$3 pe $1 $2"},
    };
    private static final Pattern[] RULES_P = new Pattern[RULES.length];
    static {
        for (int i = 0; i < RULES.length; i++) RULES_P[i] = Pattern.compile(RULES[i][0]);
    }

    /** "would you mind setting an alarm ..." ("would you" already gone): the -ing verb said plainly. */
    private static final Pattern MIND = Pattern.compile("^mind\\s+([a-z]+?)ing\\s+(.+)$");
    /** "take me there", "navigate there": no place said, so Jarvis asks where. */
    private static final Pattern NO_PLACE = Pattern.compile("^(?:there|here|it|that\\s+place|this\\s+place|somewhere|wahan|wahaan|vahan|udhar|idhar)$");

    /**
     * What {@link VoiceCommand#parse} made of {@code text} ({@code c}), made better when the sentence had a correction, a
     * long polite start, or a wording known to be read wrongly. Returns {@code c} itself when nothing is better.
     */
    static VoiceCommand fix(String text, VoiceCommand c) {
        if (c == null || text == null || BUSY.get()) return c;
        String t = VoicePatterns.stripRepeated(VoicePatterns.WAKE_START.matcher(HeardCleanup.tidy(text)).replaceFirst(""), VoiceCommand.POLITE_START);
        if (t.isEmpty()) return c;
        if (c.type == VoiceCommand.Type.NAVIGATE && NO_PLACE.matcher(c.target.trim()).matches()) return new VoiceCommand(VoiceCommand.Type.UNKNOWN, t);
        BUSY.set(true);
        try {
            if (CORRECTABLE.contains(c.type)) {
                String fixed = corrected(t);
                if (!fixed.equals(t)) {
                    VoiceCommand v = known(fixed);
                    if (v != null) return v;
                }
            }
            boolean catchAll = c.type == VoiceCommand.Type.UNKNOWN || c.type == VoiceCommand.Type.OPEN_APP || c.type == VoiceCommand.Type.CAL_ADD;
            if (!catchAll) return c;
            String plain = Reword3.unfill(t);
            for (String w : new String[]{t, plain}) {
                if (w == null) continue;
                String r = rule(w);
                VoiceCommand v = known(r);
                if (v != null && (c.type == VoiceCommand.Type.UNKNOWN || v.type != VoiceCommand.Type.OPEN_APP)) return v;
                if (r != null && c.type == VoiceCommand.Type.UNKNOWN && AskMissing.bare(r) != null) return new VoiceCommand(VoiceCommand.Type.UNKNOWN, r);
                if (c.type == VoiceCommand.Type.UNKNOWN) { v = mind(w); if (v != null) return v; }
            }
            return c;
        } finally {
            BUSY.set(false);
        }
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

    /** "mind setting an alarm for 6" → "set an alarm for 6": the verb as it is, with an "e" back, or one letter of a double less. */
    private static VoiceCommand mind(String t) {
        Matcher m = MIND.matcher(t);
        if (!m.matches()) return null;
        String stem = m.group(1), rest = " " + m.group(2);
        String[] tries = {stem, stem + "e", stem.length() > 2 && stem.charAt(stem.length() - 1) == stem.charAt(stem.length() - 2) ? stem.substring(0, stem.length() - 1) : null};
        for (String verb : tries) {
            if (verb == null) continue;
            VoiceCommand v = known(verb + rest);
            if (v != null && v.type != VoiceCommand.Type.OPEN_APP && v.type != VoiceCommand.Type.CAL_ADD && !v.loose) return v;
        }
        return null;
    }

    /** The command for these words, or null when none. */
    private static VoiceCommand known(String w) {
        if (w == null || w.isEmpty()) return null;
        VoiceCommand v = VoiceCommand.parse(w);
        return v.type == VoiceCommand.Type.UNKNOWN ? null : v;
    }
}
