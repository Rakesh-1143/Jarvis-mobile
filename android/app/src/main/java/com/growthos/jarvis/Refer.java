package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Follow-ups that refer back to what Jarvis just did, worked out on the phone without the AI (the phone side is
 * {@link FixLast}):
 * <ul>
 * <li>corrections right after an action: "not clock, Claude", "galat app", "nahi, Claude bola" after opening the wrong
 *     app; "no, call Rahul Sharma not Rahul Kumar", "wrong person" after a call or a message;</li>
 * <li>undo: "wapas karo", "pehle jaisa karo", "never mind, turn it off", "revert that";</li>
 * <li>more of the same: "more", "a bit more", "thoda aur", "less", "thoda kam" after a volume or brightness change;</li>
 * <li>the same to someone else: "also message Priya", "Priya ko bhi", "send it to Priya too" (the same words, asked
 *     again before sending), "Priya ko bhi" after a call (asked again before calling);</li>
 * <li>"the other one", "the second one", "dusra wala" right after a "which one" question.</li>
 * </ul>
 * Nothing here sends, calls or pays: it only says which command was meant, and that command asks first as it always
 * does. Plain Java, unit-tested.
 */
final class Refer {
    private Refer() { }

    /** How long after an action these follow-ups count when said with "Hey Jarvis". */
    static final long SOON_MS = 2 * 60_000L;
    /** The same in conversation mode, said without the wake word: the TV saying "thoda aur" later must not change anything. */
    static final long QUIET_MS = 30_000L;

    enum Kind { APP, PERSON, RUN }

    /** What a follow-up means: an app correction (words, "" = ask which), a person correction, or a command to run. */
    static final class Fix {
        final Kind kind;
        final String words;
        final VoiceCommand run;
        /** Loose wording ("no youtube", "and priya"): only counts when the app or contact really exists. */
        final boolean loose;
        Fix(Kind kind, String words, VoiceCommand run, boolean loose) { this.kind = kind; this.words = words; this.run = run; this.loose = loose; }
    }

    static String clean(String text) {
        if (text == null) return "";
        return text.toLowerCase(Locale.ROOT).replace('’', '\'').replaceAll("[.!?,;:\"]+", " ").replaceAll("\\s+", " ").trim()
                .replaceFirst("^(?:hey\\s+|ok\\s+|okay\\s+)?(?:jarvis|kalki)\\s+", "").replaceFirst("\\s+(?:please|boss|jarvis|yaar)$", "").trim();
    }

    /**
     * Reads a follow-up about the last action. parsed: how the words read alone (only UNKNOWN, or CORRECT right after a
     * call or message, are looked at). woke: said with the wake word (conversation mode allows a shorter time).
     * offered / picked / sinceOffer: the last "which one" question and the answer. Null when the words are no such follow-up.
     */
    static Fix read(String text, VoiceCommand.Type parsed, VoiceCommand last, long sinceLast, boolean woke,
                    String lastOpen, long sinceOpen, List<String> offered, int picked, long sinceOffer, String wrongPerson) {
        if (last == null || text == null) return null;
        long window = woke ? SOON_MS : QUIET_MS;
        if (sinceLast > window) return null;
        boolean person = isPersonAction(last.type);
        String t = clean(text);
        if (t.isEmpty()) return null;
        boolean unknown = parsed == VoiceCommand.Type.UNKNOWN;
        // Words the parser reads as another command, but that right after this action are a follow-up about it:
        // "galat app claude kholo" (not an app called "galat app claude"), "nahi rahul sharma ko call karo",
        // "isko band karo" after the torch (not "close the app"), "thoda kam" after brightness, "send it to priya" after a message.
        boolean correcting = CORRECTING.matcher(t).find();
        if (!unknown && !(parsed == VoiceCommand.Type.CORRECT && person) && !(correcting && (parsed == VoiceCommand.Type.OPEN_APP || isPersonAction(parsed)))
                && !(parsed == VoiceCommand.Type.CLOSE_APP && VoiceCommand.withState(last, false) != null)
                && !(parsed == VoiceCommand.Type.VOLUME && last.type == VoiceCommand.Type.BRIGHTNESS)
                && !(parsed == VoiceCommand.Type.SHARE_SCREEN && last.type == VoiceCommand.Type.SEND_MESSAGE && SEND_SAME_NOT_THIS.matcher(t).matches())) return null;
        // "no, the second one" / "the other one" after a "which one" question.
        if (unknown && offered != null && offered.size() >= 2 && sinceOffer <= window && (person || last.type == VoiceCommand.Type.OPEN_APP)) {
            int i = choice(t, offered.size(), picked);
            if (i >= 0) {
                String label = offered.get(i);
                if (person && t.matches("^(?:no|nahi|nope|arre)\\b.*")) return new Fix(Kind.PERSON, label, null, false);
                return new Fix(Kind.RUN, label, withTarget(last, label), false);
            }
        }
        if (last.type == VoiceCommand.Type.OPEN_APP && lastOpen != null && !lastOpen.isEmpty() && sinceOpen <= window && (unknown || correcting)) {
            Fix f = appFix(t, lastOpen);
            if (f != null) return f;
        }
        if (person) {
            Fix f = unknown || correcting || parsed == VoiceCommand.Type.CORRECT ? personFix(t, last, wrongPerson) : null;
            if (f != null) return f;
            VoiceCommand to = unknown || parsed == VoiceCommand.Type.SHARE_SCREEN ? alsoTo(t, last) : null;
            if (to != null) return new Fix(Kind.RUN, to.target, to, !strictAlso(t));
        }
        if (unknown || parsed == VoiceCommand.Type.CLOSE_APP) {
            VoiceCommand undo = undoWords(t);
            if (undo != null) return new Fix(Kind.RUN, "", undo, false);
        }
        if (unknown || parsed == VoiceCommand.Type.VOLUME) {
            VoiceCommand more = more(t, last);
            if (more != null) return new Fix(Kind.RUN, "", more, false);
        }
        return null;
    }

    /** Words that start a correction: "no", "nahi", "not", "wrong", "galat". */
    private static final Pattern CORRECTING = Pattern.compile("^(?:(?:no|nope|nahi|nahin|arre|arey|oh|oops|sorry)\\s+)*(?:not|wrong|galat)\\b|^(?:no|nope|nahi|nahin)\\s");
    private static final Pattern SEND_SAME_NOT_THIS = Pattern.compile("^(?:and\\s+)?(?:send|forward)\\s+(?:it|that|the same(?: message)?|same message|the message)\\s+to\\s+.+$");

    static boolean isPersonAction(VoiceCommand.Type t) {
        return t == VoiceCommand.Type.CALL || t == VoiceCommand.Type.WHATSAPP_CALL || t == VoiceCommand.Type.SEND_MESSAGE;
    }

    /** The last command done for another person or app (a message keeps its words). */
    static VoiceCommand withTarget(VoiceCommand last, String target) {
        if (last.type == VoiceCommand.Type.OPEN_APP) return new VoiceCommand(VoiceCommand.Type.OPEN_APP, target);
        return new VoiceCommand(last.type, target, last.message);
    }

    // ---------- the wrong app ----------

    private static final String NO = "(?:(?:no|nope|nahi|nahin|arre|arey|oh|oops|sorry|wait|kaadu|vaddu)\\s+)*";
    private static final Pattern APP_BARE = Pattern.compile("^" + NO + "(?:galat app|galat wala(?: app)?|galat app (?:khola|khol diya|khul gaya|hai)|galat (?:khola|khol diya|khul gaya)"
            + "|wrong app (?:khola|opened|khol diya)|you opened the wrong app|(?:ye|yeh) galat (?:hai|app hai|app)|galat hai|galat kiya|(?:ye|yeh) nahi|(?:ye|yeh) wala nahi"
            + "|(?:ye|yeh) app nahi|not this app|this is not the app|this is the wrong app|tappu app|idi kaadu|ee app kaadu)$");
    /** "galat app, claude kholo", "wrong app open claude", "wrong app i said claude". */
    private static final Pattern APP_WRONG_THEN = Pattern.compile("^" + NO + "(?:galat app|wrong app|galat|wrong)\\s+(?:hai\\s+)?(?:i (?:said|meant|wanted|asked for)\\s+|open\\s+)?(.+?)"
            + "(?:\\s+(?:kholo|khol do|kholna tha|open karo|chahiye|chahiye tha|bola tha|bola|kaha tha))?$");
    /** "nahi, claude bola", "maine claude bola tha", "claude kaha tha", "claude annanu". */
    private static final Pattern APP_SAID_IN = Pattern.compile("^" + NO + "(?:maine|main ne|mai ne|maine to|nenu)?\\s*(.+?)\\s+(?:bola|bole|boli|kaha|bola hai|kaha hai|annanu|cheppanu)"
            + "(?:\\s+(?:tha|thi|maine|yaar|na))*$");
    /** "no open claude", "no i want claude", "nahi claude kholo", "no, claude". */
    private static final Pattern APP_LOOSE = Pattern.compile("^(?:no|nope|nahi|nahin|arre nahi|not that|not this)\\s+(?:i (?:want|wanted|asked for)\\s+|open\\s+|i said open\\s+)?(.+?)"
            + "(?:\\s+(?:kholo|khol do|open karo|chahiye|tha))?$");
    private static final Pattern NOT_A_NAME = Pattern.compile("^(?:kya|kuch|kaun|kaunsa|ye|yeh|woh|wo|that|this|it|thanks|thank you|nothing|never mind|nevermind|stop|cancel|wait|"
            + "problem|worries|need|way|more|now|yet|yes|no|okay|ok|fine|good|leave it|sorry|maine|i|you|me|again|both|not now)$");

    /** A correction of the app just opened ("not clock, claude"): the right app's words, "" when not said (ask), or null. */
    static Fix appFix(String t, String lastOpen) {
        String k = Learning.spokenKey(lastOpen);
        if (k.isEmpty()) return null;
        if (APP_BARE.matcher(t).matches()) return new Fix(Kind.APP, "", null, false);
        String q = Pattern.quote(k);
        Matcher m = Pattern.compile("^" + NO + "not\\s+(?:the\\s+)?" + q + "(?:\\s+app)?\\s+(?:but\\s+)?(?:i (?:said|meant|wanted)\\s+)?(?:open\\s+)?(.+)$").matcher(t);
        if (m.matches()) return appWords(m.group(1), k, false);
        m = Pattern.compile("^" + NO + "(?:i (?:said|meant|wanted)\\s+)?(?:open\\s+)?(.+?)\\s+not\\s+(?:the\\s+)?" + q + "(?:\\s+app)?$").matcher(t);
        if (m.matches()) return appWords(m.group(1), k, false);
        if ((m = APP_WRONG_THEN.matcher(t)).matches()) return appWords(m.group(1), k, true);
        if ((m = APP_SAID_IN.matcher(t)).matches()) return appWords(m.group(1), k, true);
        if ((m = APP_LOOSE.matcher(t)).matches()) return appWords(m.group(1), k, true);
        return null;
    }

    private static Fix appWords(String words, String wrongKey, boolean loose) {
        String w = words.trim().replaceFirst("^(?:the|my)\\s+", "").replaceFirst("\\s+(?:app|application)$", "").trim();
        if (w.isEmpty() || w.split(" ").length > 3 || NOT_A_NAME.matcher(w).matches() || Learning.spokenKey(w).equals(wrongKey)) return null;
        if (w.matches(".*\\d.*") || VoiceCommand.isNo(w) || VoiceCommand.isYes(w)) return null;
        // "no, play music", "no, what's the time": a new command after a "no", not an app's name ("no, google maps" still is).
        if (loose && COMMAND_VERB.matcher(w).find() && !isAppWords(VoiceCommand.parse(w).type)) return null;
        return new Fix(Kind.APP, w, null, loose);
    }

    private static final Pattern COMMAND_VERB = Pattern.compile("^(?:play|call|phone|ring|dial|message|text|send|tell|set|turn|switch|what|whats|what's|search|show|read|remind|start|stop|pause)\\b");

    private static boolean isAppWords(VoiceCommand.Type t) { return t == VoiceCommand.Type.UNKNOWN || t == VoiceCommand.Type.OPEN_APP; }

    /**
     * Whether an app correction may teach Jarvis that the words just heard mean the other app. A loose "no, open
     * YouTube" may be a new command after a "no" to something else: it only opens the app, and "clock" stays Clock.
     */
    static boolean teachesApp(Fix f, String text) { return f != null && f.kind == Kind.APP && (!f.loose || clearCorrection(text)); }

    /**
     * Whether "the same to Priya" must name a real contact first: loose words ("and priya"), and any of it heard
     * without "Hey Jarvis" (the TV saying "also message Priya" must not offer the owner's last message to anyone).
     */
    static boolean needsContact(Fix f, boolean quiet) { return f != null && f.run != null && isPersonAction(f.run.type) && (f.loose || quiet); }

    // ---------- the wrong person ----------

    private static final Pattern PERSON_BARE = Pattern.compile("^" + NO + "(?:wrong (?:person|contact|number|one|name)|galat (?:aadmi|banda|bande ko|insaan|number|contact|person|naam|wala)"
            + "|not (?:him|her|that person|this person)|you called the wrong (?:person|number)|that's the wrong (?:person|number|contact)|that is the wrong (?:person|number|contact)"
            + "|ye nahi|yeh nahi|isko nahi|usko nahi)$");
    private static final String VERB = "(?:call|phone|ring|dial|message|text|whatsapp|tell)";
    /** "no call rahul sharma not rahul kumar", "rahul sharma not rahul kumar". */
    private static final Pattern RIGHT_NOT_WRONG = Pattern.compile("^" + NO + "(?:i (?:said|meant|wanted)\\s+)?(?:to\\s+)?(?:" + VERB + "\\s+)?(.+?)\\s+not\\s+(.+)$");
    /** "no i said rahul sharma", "i meant to call rahul sharma", "maine rahul sharma bola tha". */
    private static final Pattern SAID_PERSON = Pattern.compile("^" + NO + "(?:i (?:said|meant|wanted|asked for)|maine|main ne)\\s+(?:to\\s+)?(?:" + VERB + "\\s+)?(.+?)"
            + "(?:\\s+(?:ko\\s+)?(?:bola|kaha)(?:\\s+tha)?)?$");
    /** "nahi rahul sharma ko call karo", "rahul sharma ko bola tha", "rahul sharma ko call karna tha". */
    private static final Pattern PERSON_IN = Pattern.compile("^" + NO + "(.+?)\\s+ko\\s+(?:bola tha|kaha tha|bola|kaha|call karna tha|message karna tha|(?:call|phone|message)\\s+(?:karo|kar do|lagao|bhejo))$");
    /** "no call rahul sharma", "nahi rahul sharma": loose, only when it really is a contact. */
    private static final Pattern PERSON_LOOSE = Pattern.compile("^(?:no|nope|nahi|nahin|not that one|kaadu|kadu|[a-z]+\\s?(?:ki|ku|ko)?\\s+(?:kaadu|kadu|nahi|nahin)(?=\\s.*\\s?(?:ki|ku|ko)$))\\s+(?:" + VERB + "\\s+)?(.+)$");

    /** A correction of who was just called or messaged: the right name, "" when not said (ask who), or null. */
    static Fix personFix(String t, VoiceCommand last, String wrongPerson) {
        if (PERSON_BARE.matcher(t).matches()) return new Fix(Kind.PERSON, "", null, false);
        // "no, message priya" after a call (or "no, call priya" after a message) asks for another kind of action: a new command.
        boolean saysCall = SAYS_CALL.matcher(t).find(), saysMessage = SAYS_MESSAGE.matcher(t).find();
        if (last.type == VoiceCommand.Type.SEND_MESSAGE ? saysCall && !saysMessage : saysMessage && !saysCall) return null;
        List<String> wrong = new ArrayList<>();
        if (last.target != null && !last.target.trim().isEmpty()) wrong.add(AppMatcher.norm(last.target));
        if (wrongPerson != null && !wrongPerson.trim().isEmpty()) wrong.add(AppMatcher.norm(wrongPerson));
        // "not rahul kumar, rahul sharma": the wrong name is the one Jarvis used.
        for (String w : wrong) {
            Matcher m = Pattern.compile("^" + NO + "not\\s+" + Pattern.quote(w) + "\\s+(?:but\\s+)?(?:i (?:said|meant)\\s+)?(?:" + VERB + "\\s+)?(.+)$").matcher(t);
            if (m.matches()) return personWords(m.group(1), last, false);
        }
        // Not anchored on the wrong name: only counts when the words really are a contact (FixLast checks).
        Matcher m = RIGHT_NOT_WRONG.matcher(t);
        if (m.matches()) return personWords(m.group(1), last, true);
        if ((m = SAID_PERSON.matcher(t)).matches()) return personWords(m.group(1), last, true);
        if ((m = PERSON_IN.matcher(t)).matches()) return personWords(m.group(1), last, true);
        if ((m = PERSON_LOOSE.matcher(t)).matches()) return personWords(m.group(1), last, true);
        return null;
    }

    private static final Pattern SAYS_CALL = Pattern.compile("\\b(?:call|phone|ring|dial)\\b");
    private static final Pattern SAYS_MESSAGE = Pattern.compile("\\b(?:message|text|tell)\\b");

    private static Fix personWords(String words, VoiceCommand last, boolean loose) {
        String w = words.trim().replaceFirst("^(?:to|ko)\\s+", "").replaceFirst("\\s+(?:ko|ki|ku)$", "").trim(); // "kaadu amma ki"
        if (w.isEmpty() || w.split(" ").length > 4 || NOT_A_NAME.matcher(w).matches() || w.matches("(?:him|her|them|usko|use)")) return null;
        // "no, open youtube", "no, what's the weather" after a call: a new command, not a name.
        if (loose && VoiceCommand.parse(w).type != VoiceCommand.Type.UNKNOWN) return null;
        if (VoiceCommand.isNo(w) || VoiceCommand.isYes(w) || AppMatcher.norm(w).equals(AppMatcher.norm(last.target))) return null;
        return new Fix(Kind.PERSON, w, null, loose);
    }

    /**
     * Whether "the owner corrected {@code spoken} from wrongLabel to rightLabel" should be remembered: only when the
     * words were not the wrong contact's whole name (then they named that person, and it was a mishearing or a change
     * of mind), and not already the right one's.
     */
    static boolean learnable(String spoken, String wrongLabel, String rightLabel) {
        String k = AppMatcher.norm(spoken == null ? "" : spoken);
        if (k.isEmpty() || k.length() > 40 || rightLabel == null || k.matches("(?:him|her|them)")) return false;
        if (k.equals(AppMatcher.norm(rightLabel))) return false;
        return wrongLabel == null || !k.equals(AppMatcher.norm(wrongLabel));
    }

    private static final Pattern CLEAR_FIX = Pattern.compile("\\b(?:not|i said|i meant|i wanted|maine|bola|kaha|wrong|galat)\\b");

    /** "not X, Y", "I said Y", "Y bola tha": clear enough to remember. A loose "nahi bhai" may be talk, so it is only done, never learned. */
    static boolean clearCorrection(String text) { return CLEAR_FIX.matcher(clean(text)).find(); }

    static final int MAX_NAMES = 30;

    /** "rahul\tRahul Sharma" lines → map (oldest first). */
    static Map<String, String> parseNames(String saved) {
        Map<String, String> m = new LinkedHashMap<>();
        if (saved == null) return m;
        for (String l : saved.split("\n")) {
            int tab = l.indexOf('\t');
            if (tab > 0 && tab < l.length() - 1) m.put(l.substring(0, tab), l.substring(tab + 1));
        }
        return m;
    }

    static String withName(String saved, String spoken, String label) {
        Map<String, String> m = parseNames(saved);
        String k = AppMatcher.norm(spoken);
        m.remove(k);
        m.put(k, label.replaceAll("[\\t\\r\\n]+", " "));
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, String> e : m.entrySet()) lines.add(e.getKey() + "\t" + e.getValue());
        while (lines.size() > MAX_NAMES) lines.remove(0);
        return String.join("\n", lines);
    }

    /** The contact the owner said they mean by these words, or null. */
    static String nameFor(String saved, String spoken) {
        if (spoken == null || spoken.trim().isEmpty()) return null;
        return parseNames(saved).get(AppMatcher.norm(spoken));
    }

    // ---------- undo ----------

    private static final Pattern UNDO_WORDS = Pattern.compile("^(?:wapas|vapas|wapis)\\s+(?:karo|kar do|kardo|kar dijiye)|^(?:pehle|pahle)\\s+(?:jaisa|jaise|wala)(?:\\s+(?:karo|kar do|kardo|hi karo))?"
            + "|^jaisa tha (?:waisa|vaisa)\\s+(?:karo|kar do|kardo)|^undo\\s+(?:karo|kar do|kardo)|^(?:change|set|put|turn|switch)\\s+it\\s+back(?:\\s+(?:to how it was|like before))?"
            + "|^revert(?:\\s+(?:that|it|this|the last (?:one|change)))?|^go back to (?:how|what) it was|^(?:make|put) it (?:like|as) (?:before|it was)|^(?:like|as) (?:before|it was)"
            + "|^cancel that change|^(?:mundu la|mundhu la|munupati la)\\s+(?:cheyyi|chey|cheyi|pettu)");
    private static final Pattern UNDO_LEAD = Pattern.compile("^(?:(?:never mind|nevermind|sorry|oops|actually|galti se|galti ho gayi|arre|arey|no|nahi|wait)\\s+)+(.+)$");
    /** "wapas band karo", "isko band kar do", "usko on karo": the thing just switched, switched again. */
    private static final Pattern SWITCH_IN = Pattern.compile("^(?:wapas|vapas|use|usko|isko|ise|woh|wo|adi|daanni)\\s+(band|off|on|chalu|aapu|aapey|aapeyi|on cheyyi)(?:\\s+(?:karo|kar do|kardo|cheyyi|chey))?$");

    /** "wapas karo", "never mind, turn it off", "isko band karo": an UNDO / IT_SWITCH command, or null. */
    static VoiceCommand undoWords(String t) {
        String w = t;
        Matcher lead = UNDO_LEAD.matcher(t);
        boolean hadLead = lead.matches();
        if (hadLead) w = lead.group(1);
        if (UNDO_WORDS.matcher(w).matches()) return new VoiceCommand(VoiceCommand.Type.UNDO, "");
        Matcher m = SWITCH_IN.matcher(w);
        if (m.matches()) {
            String s = m.group(1);
            return new VoiceCommand(VoiceCommand.Type.IT_SWITCH, s.equals("on") || s.equals("chalu") || s.equals("on cheyyi") ? "on" : "off");
        }
        if (!hadLead) return null;
        // "never mind, undo that", "sorry, turn it off": the words after the lead are a known context command.
        VoiceCommand c = VoiceCommand.parse(w);
        return c.type == VoiceCommand.Type.UNDO || c.type == VoiceCommand.Type.IT_SWITCH ? c : null;
    }

    /** Words were just written in the Google Sheet. */
    private static boolean sheet(VoiceCommand last) { return last != null && SheetWords.TARGET.equals(last.target) && Pattern.matches("(?:fill|set|new|due)\\|.*\\|.*", last.message); }

    /** The undo of the last command: its opposite, or the level it had before (volume or brightness set to a number). */
    static VoiceCommand undo(VoiceCommand last, VoiceCommand levelFor, String before) {
        VoiceCommand inv = last != null && last.type == VoiceCommand.Type.NOTE ? new VoiceCommand(VoiceCommand.Type.CLEAR_NOTES, NoteWords.LAST) : sheet(last) ? new VoiceCommand(VoiceCommand.Type.INFO, SheetWords.TARGET, "undo|" + last.message.split("\\|", -1)[1] + "|") : VoiceCommand.inverse(last);
        if (inv != null || last == null || levelFor != last || before == null || before.isEmpty()) return inv;
        switch (last.type) {
            case VOLUME_SET: return before.matches("\\d{1,3}") ? new VoiceCommand(VoiceCommand.Type.VOLUME_SET, before) : null;
            case BRIGHTNESS: return before.matches("set:\\d{1,3}|auto:on") ? new VoiceCommand(VoiceCommand.Type.BRIGHTNESS, before) : null;
            default: return null;
        }
    }

    // ---------- more of the same ----------

    private static final Pattern MORE = Pattern.compile("^(?:(?:a\\s+)?(?:little|bit|little bit|tiny bit|lil)\\s+)?(?:more|bit more|some more|even more|more more|still more)"
            + "|^(?:a\\s+)?(?:little|bit|little bit|tiny bit)\\s+more|^(?:thoda|thodi|thoda sa)\\s+(?:aur|or|zyada|jyada)|^aur(?:\\s+(?:thoda|zyada|jyada|bhi))?|^(?:zyada|jyada)"
            + "|^(?:inka|inkoncham|inka konchem|konchem inka)|^keep going|^(?:a\\s+)?(?:little|bit)\\s+more\\s+please");
    private static final Pattern LESS = Pattern.compile("^(?:(?:a\\s+)?(?:little|bit|little bit|tiny bit)\\s+)?less|^(?:thoda|thodi|thoda sa)\\s+kam(?:\\s+(?:karo|kar do))?|^kam\\s+(?:karo|kar do)"
            + "|^too much|^(?:konchem\\s+)?thaggu|^(?:konchem\\s+)?thagginchu");

    /** "more" / "thoda aur" / "less" right after the volume or brightness changed: the same change again (or back), or null. */
    static VoiceCommand more(String t, VoiceCommand last) {
        if (last == null) return null;
        boolean more = MORE.matcher(t).matches(), less = !more && LESS.matcher(t).matches();
        if (!more && !less) return null;
        String dir;
        switch (last.type) {
            case VOLUME: case BRIGHTNESS:
                if ("up".equals(last.target) || "down".equals(last.target)) dir = last.target;
                else if (last.type == VoiceCommand.Type.BRIGHTNESS && last.target.startsWith("set:")) dir = "up";
                else return null;
                break;
            case VOLUME_SET: dir = "up"; break;
            default: return null;
        }
        if (less) dir = dir.equals("up") ? "down" : "up";
        return new VoiceCommand(last.type == VoiceCommand.Type.VOLUME_SET ? VoiceCommand.Type.VOLUME : last.type, dir);
    }

    // ---------- the same for someone else ----------

    private static final Pattern ALSO_VERB = Pattern.compile("^(?:and\\s+)?(?:also|plus)\\s+(" + VERB + "|send (?:it|that|this|the same(?: message)?) to|send to)\\s+(.+?)(?:\\s+(?:too|as well|also))?$");
    private static final Pattern SEND_SAME = Pattern.compile("^(?:and\\s+)?(?:send|forward)\\s+(?:it|that|this|the same(?: message)?|same message|the message)\\s+to\\s+(.+?)(?:\\s+(?:too|as well|also))?$");
    private static final Pattern VERB_TOO = Pattern.compile("^(?:and\\s+)?(" + VERB + ")\\s+(.+?)\\s+(?:too|as well|also)$");
    private static final Pattern SAME_TO = Pattern.compile("^(?:and\\s+)?(?:the\\s+)?same(?:\\s+(?:message|thing))?\\s+(?:to|for)\\s+(.+)$");
    private static final Pattern KO_BHI = Pattern.compile("^(?:aur\\s+)?(.+?)\\s+(?:ko\\s+bhi|ko\\s+bhee|ki\\s+kuda|ku\\s+kuda|kiki\\s+kuda)(?:\\s+(?:bhejo|bhej do|message karo|message kar do|bolo|bol do|bata do|call karo|call kar do|phone karo|lagao|pampu|cheyyi))?$");
    private static final Pattern AND_NAME = Pattern.compile("^(?:and|aur|plus)\\s+(.+?)(?:\\s+(?:too|also|bhi|as well))?$|^(.+?)\\s+(?:too|bhi)$");

    /** True when the words clearly say "the same to this person" (not just "and priya"). */
    static boolean strictAlso(String t) {
        return ALSO_VERB.matcher(t).matches() || SEND_SAME.matcher(t).matches() || VERB_TOO.matcher(t).matches() || SAME_TO.matcher(t).matches() || KO_BHI.matcher(t).matches();
    }

    /**
     * "also message priya" after "message rahul I'm late": the same message to Priya (still read back and asked before
     * sending). "priya ko bhi" after a call: call Priya (asked first). Null when it is no such follow-up, when the verb
     * asks for another kind of action ("also call priya" after a message is a new command), or a message looks secret.
     */
    static VoiceCommand alsoTo(String t, VoiceCommand last) {
        if (last == null || !isPersonAction(last.type)) return null;
        String verb = null, who = null;
        Matcher m;
        if ((m = ALSO_VERB.matcher(t)).matches()) { verb = m.group(1); who = m.group(2); }
        else if ((m = SEND_SAME.matcher(t)).matches()) { verb = "send"; who = m.group(1); }
        else if ((m = VERB_TOO.matcher(t)).matches()) { verb = m.group(1); who = m.group(2); }
        else if ((m = SAME_TO.matcher(t)).matches()) who = m.group(1);
        else if ((m = KO_BHI.matcher(t)).matches()) who = m.group(1);
        else if ((m = AND_NAME.matcher(t)).matches()) who = m.group(1) != null ? m.group(1) : m.group(2);
        if (who == null) return null;
        boolean message = last.type == VoiceCommand.Type.SEND_MESSAGE;
        if (verb != null) {
            boolean saysCall = verb.matches("call|phone|ring|dial");
            if (saysCall == message) return null; // another kind of action: read as a new command
        }
        if (verb != null && verb.startsWith("send") && !message) return null;
        who = who.trim().replaceFirst("^(?:to|the)\\s+", "").trim();
        if (who.isEmpty() || who.split(" ").length > 3 || who.matches("(?:him|her|them|usko|use|me|myself|everyone|all)") || NOT_A_NAME.matcher(who).matches()) return null;
        if (AppMatcher.norm(who).equals(AppMatcher.norm(last.target))) return null;
        if (message && (last.message == null || last.message.trim().isEmpty() || AgentRules.saysSecret(last.message))) return null;
        return new VoiceCommand(last.type, who, last.message);
    }

    // ---------- "the other one" ----------

    private static final String LEAD_ONE = "^(?:(?:and|also|no|nahi|now|actually|then|aur)\\s+)*(?:the\\s+)?";
    private static final Pattern OTHER = Pattern.compile(LEAD_ONE + "(?:other one|other|dusra wala|doosra wala|dusre wala|doosre wala|dusri wali|vere di|vere okati|inkokati)"
            + "(?:\\s+(?:too|also|bhi|one|please|kuda))*$");
    private static final Pattern ORDINAL = Pattern.compile(LEAD_ONE + "(first|second|third|last|1st|2nd|3rd|pehla|pehle|pehli|dusra|doosra|dusri|teesra|tisra|teesri|modatidi|rendodi|moododi)"
            + "(?:\\s+(?:one|wala|waala|wali|vala))?(?:\\s+(?:too|also|bhi|please|kuda))*$");

    /** Which of the offered choices "the other one" / "the second one" means, or -1. */
    static int choice(String t, int size, int picked) {
        if (size < 2) return -1;
        if (OTHER.matcher(t).matches()) return size == 2 && picked >= 0 && picked < 2 ? 1 - picked : -1;
        Matcher m = ORDINAL.matcher(t);
        if (!m.matches()) return -1;
        String w = m.group(1);
        int i = w.equals("last") ? size - 1 : w.matches("first|1st|pehla|pehle|pehli|modatidi") ? 0 : w.matches("second|2nd|dusra|doosra|dusri|rendodi") ? 1 : 2;
        return i < size ? i : -1;
    }
}
