package com.growthos.jarvis;

import android.content.Context;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Lessons: corrections the owner gives Jarvis so it doesn't make the same mistake again.
 *
 * - "That was wrong, do it like this: open YouTube and play Believer" right after a request teaches: when the owner says
 *   that request again, do those steps.
 * - "Remember, when I say lights, turn on the torch and set brightness 20" teaches the same without a mistake first.
 * - When the right steps are all commands Jarvis knows, the lesson is replayed like a routine. Otherwise the owner's words
 *   are kept as the right meaning and given to the AI with every request it matches.
 * - Exactly the same words: the lesson is used. Only similar words: Jarvis asks first (no over-generalizing). Different
 *   numbers ("alarm at 6" vs "alarm at 7") never match.
 * - A lesson never pays, never touches passwords, and never skips a yes: steps that delete or act on the screen are read
 *   back first, and calls and messages still ask as always.
 *
 * Kept in the app's private files on the phone. "What have you learned" lists them; "forget lesson 2", "change lesson 2 to …"
 * and the KALKI settings screen edit them. Plain Java except the small phone part at the end, unit-tested.
 */
final class Lessons {
    private Lessons() { }

    static final int MAX_LESSONS = 40, MAX_STEPS = 6, MAX_PROMPT = 8;
    /** How long after a request "that was wrong, do it like this" still corrects it. */
    static final long CORRECTION_MS = 10 * 60 * 1000L;

    static final class Lesson {
        int id;
        /** The owner's words this lesson is for, as heard ("play some music"). */
        String when;
        /** What Jarvis did wrong, from its own log, or "". */
        String wrong;
        /** The right steps as words Jarvis understands ("open youtube", "play believer"); empty for a meaning lesson. */
        final List<String> steps = new ArrayList<>();
        /** The right meaning in the owner's words, for the AI, when the steps aren't all known commands. */
        String meaning = "";
        long at;
        int used;

        boolean replays() { return !steps.isEmpty(); }

        /** "open youtube, then play believer" or "do: book the cheapest cab". */
        String describe() { return replays() ? Routines.describe(steps) : meaning; }
    }

    /** What happened when the owner tried to teach. */
    static final class Taught {
        final Lesson lesson;
        /** Why it was refused, spoken; null when learned. */
        final String refused;
        final boolean replaced;
        Taught(Lesson lesson, String refused, boolean replaced) { this.lesson = lesson; this.refused = refused; this.replaced = replaced; }
    }

    enum Fit { EXACT, PARTIAL }

    static final class Match {
        final Lesson lesson; final Fit fit;
        Match(Lesson lesson, Fit fit) { this.lesson = lesson; this.fit = fit; }
    }

    // ---------- the lessons ----------

    static final class Book {
        final List<Lesson> lessons = new ArrayList<>();
        int nextId = 1;

        /**
         * Learns "when the owner says {@code when}, the right thing is {@code right}". Replaces an older lesson for the same
         * words. {@code wrong} is what Jarvis did (may be empty).
         */
        Taught teach(String when, String wrong, String right, long now) {
            String w = clip(when, 120), r = clip(right, 300);
            String refused = refusal(w, r);
            if (refused != null) return new Taught(null, refused, false);
            Lesson l = new Lesson();
            l.when = w;
            l.wrong = clip(wrong, 160);
            l.at = now;
            List<String> st = stepsOf(r);
            if (st.isEmpty()) l.meaning = r; else l.steps.addAll(st);
            boolean replaced = false;
            for (int i = lessons.size() - 1; i >= 0; i--) {
                if (key(lessons.get(i).when).equals(key(w))) { l.id = lessons.get(i).id; lessons.remove(i); replaced = true; }
            }
            if (!replaced) l.id = nextId++;
            // Make room first, so the lesson just taught is never the one dropped.
            while (lessons.size() >= MAX_LESSONS) lessons.remove(leastUsed());
            lessons.add(l);
            return new Taught(l, null, replaced);
        }

        /** Changes the right steps of a lesson ("change lesson 2 to …"); the same checks as teaching. */
        Taught edit(Lesson old, String right, long now) {
            if (old == null || !lessons.contains(old)) return new Taught(null, "I don't have that lesson.", false);
            return teach(old.when, old.wrong, right, now);
        }

        boolean forget(Lesson l) { return l != null && lessons.remove(l); }

        Lesson byId(int id) {
            for (Lesson l : lessons) if (l.id == id) return l;
            return null;
        }

        /** "lesson 2", "the lesson about play music", "the last lesson": the lesson the owner means, or null. */
        Lesson find(String about) {
            if (about == null) return null;
            String a = AppMatcher.norm(about);
            if (lessons.isEmpty() || a.isEmpty()) return null;
            if (a.matches("(?:the )?(?:last|latest|newest|recent|previous) (?:one|lesson|correction)|that(?: one)?|last")) return lessons.get(lessons.size() - 1);
            int n = number(a);
            if (n > 0) return byId(n);
            Match m = match(Arrays.asList(about));
            if (m != null) return m.lesson;
            // "the lesson about music" for "play some music": all the words said are in the lesson.
            Set<String> want = words(a);
            Lesson best = null;
            for (Lesson l : lessons) {
                Set<String> has = words(key(l.when));
                if (!want.isEmpty() && has.containsAll(want)) best = l;
            }
            return best;
        }

        /** The lesson for what was heard: the same words (EXACT), similar words (PARTIAL, ask first), or null. */
        Match match(List<String> guesses) {
            Match partial = null, lowerExact = null;
            String topKey = "";
            double bestScore = 0;
            if (guesses == null) return null;
            boolean best = true;
            for (String g : guesses) {
                if (g == null) continue;
                String k = key(g);
                if (k.isEmpty()) continue;
                if (best) topKey = k;
                for (int i = lessons.size() - 1; i >= 0; i--) {
                    Lesson l = lessons.get(i);
                    String lk = key(l.when);
                    // Exact on the best guess: use it. Exact only on a lower guess that doesn't sound like the best one
                    // ("play news" heard, "play music" taught): the owner may have said something else, so ask first.
                    // A lower guess counts as exact only when the best guess sounds like it ("lay some music"), a mishearing.
                    if (lk.equals(k)) {
                        if (best || closeness(topKey, lk) >= PARTIAL_AT) return new Match(l, Fit.EXACT);
                        if (lowerExact == null) lowerExact = new Match(l, Fit.PARTIAL);
                    }
                    // Only the recognizer's best guess may half-match: the others are often far off.
                    double s = best ? closeness(k, lk) : 0;
                    if (s > bestScore) { bestScore = s; partial = new Match(l, Fit.PARTIAL); }
                }
                best = false;
            }
            return bestScore >= PARTIAL_AT ? partial : lowerExact;
        }

        /** Lessons for the AI, most relevant to these words first, one per line; "" when none. */
        String forPrompt(String heard) {
            if (lessons.isEmpty()) return "";
            List<Lesson> order = new ArrayList<>(lessons);
            final String k = key(heard);
            order.sort((x, y) -> Double.compare(closeness(k, key(y.when)), closeness(k, key(x.when))));
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < Math.min(MAX_PROMPT, order.size()); i++) {
                Lesson l = order.get(i);
                b.append("- When the user says \"").append(l.when).append("\": ")
                        .append(l.replays() ? "do these steps in order: " + String.join("; ", l.steps) : "it means: " + l.meaning).append('.');
                if (!l.wrong.isEmpty()) b.append(" (Wrong before: ").append(l.wrong).append(')');
                b.append('\n');
            }
            return b.toString().trim();
        }

        private int leastUsed() {
            int drop = 0;
            for (int i = 1; i < lessons.size(); i++) if (lessons.get(i).used < lessons.get(drop).used) drop = i;
            return drop;
        }

        List<String> lines() {
            List<String> out = new ArrayList<>();
            try {
                for (Lesson l : lessons) {
                    out.add(new JSONObject().put("id", l.id).put("when", l.when).put("wrong", l.wrong).put("steps", new JSONArray(l.steps))
                            .put("meaning", l.meaning).put("at", l.at).put("used", l.used).toString());
                }
            } catch (Exception ex) { ErrorLog.ignored("Lessons.lines", ex); }
            return out;
        }

        static Book parse(List<String> lines) {
            Book b = new Book();
            for (String line : lines) {
                if (line == null || line.trim().isEmpty()) continue;
                try {
                    JSONObject o = new JSONObject(line);
                    Lesson l = new Lesson();
                    l.id = o.getInt("id");
                    l.when = o.getString("when");
                    l.wrong = o.optString("wrong", "");
                    JSONArray a = o.optJSONArray("steps");
                    for (int i = 0; a != null && i < a.length(); i++) l.steps.add(a.getString(i));
                    l.meaning = o.optString("meaning", "");
                    l.at = o.optLong("at");
                    l.used = o.optInt("used");
                    if (l.when.isEmpty() || l.steps.isEmpty() && l.meaning.isEmpty()) continue;
                    b.lessons.add(l);
                    b.nextId = Math.max(b.nextId, l.id + 1);
                } catch (Exception ex) { ErrorLog.ignored("Lessons.parse", ex); } // skip a broken line, keep the rest
            }
            return b;
        }
    }

    // ---------- checks ----------

    /** Money and secrets: never learned, whatever the owner says. */
    private static final Pattern MONEY_OR_SECRET = Pattern.compile("\\b(?:pay|pays|paying|payment|payments|paid|upi|gpay|google pay|phonepe|phone pe|paytm|bhim|bank|banking|"
            + "transfer|send money|money transfer|wallet|credit card|debit card|card number|cvv|password|passcode|pin|mpin|otp|net banking|recharge|buy|purchase|checkout)\\b");

    /** Words that are answers or stop words, never a lesson's trigger: a lesson for "yes" would hijack every question. */
    private static final Set<String> TOO_SHORT = new HashSet<>(Arrays.asList("yes", "no", "ok", "okay", "stop", "cancel", "haan", "nahi", "ha", "avunu", "kadu",
            "yeah", "yep", "nope", "sure", "done", "wait", "hey", "hello", "hi", "thanks", "thank you", "jarvis", "kalki", "boss"));

    /** Why this lesson can't be learned (spoken), or null. */
    static String refusal(String when, String right) {
        String w = AppMatcher.norm(when), r = AppMatcher.norm(right);
        if (key(when).isEmpty() || TOO_SHORT.contains(w)) return "Boss, that's too short for a lesson. Tell me the whole request.";
        if (r.isEmpty()) return "Boss, I didn't hear the right steps.";
        if (MONEY_OR_SECRET.matcher(w).find() || MONEY_OR_SECRET.matcher(r).find() || AgentRules.saysSecret(right) || AgentRules.saysSecret(when))
            return "Boss, I don't learn anything about payments, banks or passwords. Those always stay with you.";
        for (String st : stepsOf(right)) {
            VoiceCommand c = VoiceCommand.parse(st);
            if (c.type == VoiceCommand.Type.MONEY) return "Boss, I don't learn anything about payments, banks or passwords. Those always stay with you.";
        }
        VoiceCommand trig = VoiceCommand.parse(when);
        switch (trig.type) {
            case CANCEL: case STOP_LISTENING: case END_SESSION: case UNLOCK:
                return "Boss, I can't change what " + when + " does. It must always work the same way.";
            default:
                return null;
        }
    }

    /** Steps that are read back for a yes before a lesson does them. Calls and messages ask on their own, as always. */
    static boolean needsYes(VoiceCommand c) {
        if (c == null) return false;
        switch (c.type) {
            case SCREEN_TASK: case TAP: case TYPE: case TYPE_IN: case RIDE: case CAL_ADD: case CONTACT_ADD: case SHARE_SCREEN: case SHARE_LINK:
            case REMEMBER: case SET_NAME: case PHONE_ACTION: case CONNECT: case UNLOCK: case MONEY:
                return true;
            default:
                return PlanCheck.destructive(c.type);
        }
    }

    /** True when any of these step words needs a yes first (see {@link #needsYes(VoiceCommand)}). */
    static boolean needsYes(List<String> steps) {
        for (String s : steps) if (needsYes(VoiceCommand.parse(s))) return true;
        return false;
    }

    /** Commands a lesson can't contain: talk about Jarvis itself, routines, lessons. */
    private static boolean usable(VoiceCommand c) {
        switch (c.type) {
            case UNKNOWN: case CANCEL: case STOP_LISTENING: case END_SESSION: case HELP: case ROUTINE_SAVE: case ROUTINE_LIST: case ROUTINE_DELETE:
            case AUTOMATION_SAVE: case AUTOMATION_LIST: case AUTOMATION_DELETE: case TEACH: case CORRECT: case LEARNED: case RESET_LEARNING:
            case AGAIN: case UNDO: case IT_SWITCH: case REPEAT:
                return false;
            default:
                return true;
        }
    }

    /**
     * The right steps as command words when every one is a command Jarvis knows ("open youtube and play believer" →
     * "open youtube", "play believer"), else empty (the words are kept as a meaning for the AI).
     */
    static List<String> stepsOf(String right) {
        List<String> out = new ArrayList<>();
        String r = right == null ? "" : right.toLowerCase(Locale.ROOT).replaceAll("[.!?;:]+", " ").replaceAll("\\s+", " ").trim()
                .replaceFirst("^(?:(?:just|please|first|you should|you have to|simply)\\s+)+", "");
        if (r.isEmpty()) return out;
        List<String> parts = VoiceCommand.stepTexts(r);
        if (parts.isEmpty()) parts = MultiTask.parts(r);
        if (parts.isEmpty()) parts = Arrays.asList(r.replace(",", " ").replaceAll("\\s+", " ").trim());
        if (parts.size() > MAX_STEPS) return out;
        for (String p : parts) {
            String t = p.replaceFirst("^(?:and\\s+)?(?:then\\s+)?", "").trim();
            VoiceCommand c = VoiceCommand.parse(t);
            if (!usable(c)) return new ArrayList<>();
            out.add(t);
        }
        return out;
    }

    // ---------- matching ----------

    private static final String FILLER = "(?:please|pls|plz|the|a|an|my|me|for|boss|jarvis|kalki|hey|ok|okay|can|could|would|you|now|just|some|up|go|ahead|kindly|right)";

    /** The words that matter for matching: lower case, no filler. */
    static String key(String s) {
        return AppMatcher.norm(s).replaceAll("\\b" + FILLER + "\\b", " ").replaceAll("\\s+", " ").trim();
    }

    /** At or above this, the words are close enough to ask "did you mean the lesson?". */
    static final double PARTIAL_AT = 0.6;

    /** 0..1: how alike two keys are. Different numbers never match ("alarm at 6" is not "alarm at 7"). */
    static double closeness(String a, String b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        if (a.equals(b)) return 1;
        if (!numbers(a).equals(numbers(b))) return 0;
        Set<String> x = words(a), y = words(b);
        Set<String> both = new HashSet<>(x);
        both.retainAll(y);
        Set<String> any = new HashSet<>(x);
        any.addAll(y);
        double overlap = any.isEmpty() ? 0 : (double) both.size() / any.size();
        // Every word of one inside the other ("play music" in "play music in the car"): similar, worth asking about.
        if (both.size() >= 2 && both.size() == Math.min(x.size(), y.size())) overlap = Math.max(overlap, 0.75);
        // A short request that shares one word ("play music" / "play news") is not the same request.
        if (both.size() < 2 && Math.max(x.size(), y.size()) > 1) overlap = Math.min(overlap, 0.4);
        double spelling = Math.min(a.length(), b.length()) >= 6 ? AppMatcher.similarity(a, b) : 0;
        return Math.max(overlap, spelling >= 0.85 ? spelling * 0.9 : 0);
    }

    private static Set<String> words(String s) {
        Set<String> out = new HashSet<>();
        for (String w : s.split(" ")) if (!w.isEmpty()) out.add(w);
        return out;
    }

    private static Set<String> numbers(String s) {
        Set<String> out = new HashSet<>();
        Matcher m = Pattern.compile("\\d+").matcher(s);
        while (m.find()) out.add(m.group());
        for (String w : s.split(" ")) if (WORD_NUMBERS.contains(" " + w + " ")) out.add(String.valueOf(number(w)));
        return out;
    }

    private static final String WORD_NUMBERS = " one two three four five six seven eight nine ten eleven twelve ";

    /** "2", "two", "number 2", "lesson two" → 2; 0 when not a number. */
    static int number(String s) {
        String t = AppMatcher.norm(s).replaceFirst("^(?:lesson|correction|number|no)\\s+", "").replaceFirst("^number\\s+", "").trim();
        if (t.matches("\\d{1,3}")) return Integer.parseInt(t);
        String[] w = WORD_NUMBERS.trim().split(" ");
        for (int i = 0; i < w.length; i++) if (w[i].equals(t)) return i + 1;
        return 0;
    }

    // ---------- what the owner says ----------

    enum Ask { CORRECT, TEACH, LIST, FORGET, FORGET_ALL, EDIT }

    /** A lesson command heard: what to do and its words. */
    static final class Talk {
        final Ask ask;
        /** TEACH: the trigger words; FORGET / EDIT: which lesson. */
        final String about;
        /** CORRECT / TEACH / EDIT: the right steps or meaning ("" = not said yet). */
        final String right;
        Talk(Ask ask, String about, String right) { this.ask = ask; this.about = about; this.right = right; }
    }

    private static final String LEAD = "^(?:(?:hey\\s+)?(?:jarvis|kalki)\\s+)?(?:(?:no|nope|nahi|oh|ugh|boss|listen|hmm)\\s+)*";
    private static final String WRONG = "(?:that(?:s| was| is|'s)? (?:wrong|not right|not correct|incorrect|a mistake|not what i (?:wanted|asked|meant))|this is wrong|"
            + "you (?:did it|did that|got it|got that|did|have done it|made it|understood it|understood) (?:wrong|wrongly|incorrectly)|you made a mistake|galat (?:hai|kiya|ho gaya)|tappu)";
    /** A bare "wrong" / "galat": the right steps count only after a "do it like this"-style phrase, so "wrong song" is not a lesson. */
    private static final String WRONG_BARE = "(?:wrong(?: way| thing| steps)?|galat)";
    private static final String HOW = "(?:(?:next time|from now on|in future)\\s+)?(?:(?:please\\s+)?(?:do it like this|do it this way|do it like|do it as|do it by|do this|"
            + "instead you should|instead|the right way is|the correct way is|the right steps are|the correct steps are|the steps are|the right thing is|it should be|"
            + "you should have|you should|you have to|i wanted you to|i want you to|what i wanted was|what i meant was|i meant|correct is|right is|it is|its)\\s+)?";
    private static final Pattern CORRECT_P = Pattern.compile(LEAD + "(?:" + WRONG + "(?:\\s+(?:and\\s+)?" + HOW + "(.+))?"
            + "|" + WRONG_BARE + "(?:\\s+(?:and\\s+)?" + HOW.substring(0, HOW.length() - 1) + "(.+))?)$");
    /** "no, do it like this: …", "next time do it like this: …": a correction without the word "wrong". */
    private static final Pattern CORRECT_SOFT = Pattern.compile(LEAD + "(?:(?:next time|from now on)\\s+(?:when i say (?:that|this)\\s+)?)?"
            + "(?:do it like this|do it this way|the right way is|the correct way is|the right steps are|the correct steps are|next time do|next time you should|next time please)\\s+(.+)$");

    private static final Pattern TEACH_P = Pattern.compile("^(?:(?:hey\\s+)?(?:jarvis|kalki)\\s+)?(?:please\\s+)?(?:remember|learn|note|keep in mind|from now on|in future|next time|always)"
            + "(?:\\s+(?:that|this))?\\s+(?:when(?:ever)?|if)\\s+i\\s+(?:say|ask(?:\\s+you)?(?:\\s+to)?|tell you(?:\\s+to)?)\\s+(.+)$");
    /** "let me teach you something", "learn this", "teach you a new command": a lesson whose words come next. */
    private static final Pattern TEACH_START = Pattern.compile("^(?:(?:hey\\s+)?(?:jarvis|kalki)\\s+)?(?:(?:let me|i want to|i'll|i will|can i|i wanna)\\s+)?(?:teach|train) (?:you|jarvis)(?: (?:something|something new|a (?:new )?(?:command|thing|lesson|word)))?"
            + "|^(?:learn (?:this|something new|a new (?:command|word))|new lesson|(?:make|add) a (?:new )?lesson)$"
            // Hindi "main tumhe kuch sikhata hoon", "ye seekh lo"; Telugu "neeku okati nerpista", "idi nerchuko".
            + "|^(?:main\\s+)?(?:tumhe|tujhe|aapko|tumko)\\s+(?:kuch|kuch naya|ek nayi command|ek naya command|ek cheez|ek baat)\\s+(?:sikhata|sikhati|sikhaunga|sikhaungi|sikhana chahta|sikhana chahti)(?:\\s+(?:hoon|hu|hun|hai))?$"
            + "|^(?:ye|yeh|isko|ise|ek nayi command|kuch naya|nayi command)\\s+(?:seekh lo|seekho|sikh lo|sikho|seekh le|sikh le)$"
            + "|^(?:nenu\\s+)?(?:neeku|niku)\\s+(?:okati|edo okati|oka kotha command|kotha command|kothadi)\\s+(?:nerpista|nerpistanu|nerputha|nerputanu)$"
            + "|^(?:idi|deenni|kotha command)\\s+(?:nerchuko|nerchuko ra|nerchukko)$");
    /** Clear words between the trigger and the right steps: "… it means …", "… you should …". */
    private static final Pattern TEACH_SPLIT = Pattern.compile("^(.+?)\\s+(?:then\\s+)?(?:it means|that means|i mean|means|you should|you have to|do it like this|do it like|do this|"
            + "the right way is|the right thing is)\\s+(.+)$");
    /** Weak joining words, tried last: "when i say play music do open spotify", "… then …". */
    private static final Pattern TEACH_WEAK = Pattern.compile("^(.+?)\\s+(?:do|then|please|just)\\s+(.+)$");

    private static final Pattern LIST_P = Pattern.compile("^(?:what|which) (?:lessons|corrections|things) (?:have|did) (?:i (?:taught|teach|given|give|gave) you|you (?:learned|learnt|learn) from me)"
            + "|^(?:list|read|tell me|show me|show|say)(?: all)? (?:my |your |the )?(?:lessons|corrections)$|^what (?:have|did) i (?:teach|taught) you(?: so far)?$|^(?:my|your) lessons$");
    private static final Pattern FORGET_ALL_P = Pattern.compile("^(?:forget|delete|clear|erase|reset|remove|wipe)\\s+(?:all\\s+|every\\s+)(?:of\\s+)?(?:my\\s+|the\\s+|your\\s+)?(?:lessons|corrections|lesson|correction)$");
    private static final Pattern FORGET_P = Pattern.compile("^(?:forget|delete|remove|erase|drop|cancel|undo)\\s+(?:the\\s+|that\\s+|this\\s+)?"
            + "(?:(?:last|latest)\\s+)?(lesson|correction|thing i taught you|what i taught you)(?:\\s+(?:about|for|on)\\s+(.+)|\\s+(?:number\\s+)?(\\w+))?$");
    private static final Pattern EDIT_P = Pattern.compile("^(?:change|update|edit|fix|correct)\\s+(?:the\\s+)?(?:lesson|correction)\\s+(?:(?:number\\s+)?(\\w+)|(?:about|for|on)\\s+(.+?))\\s+(?:to|so (?:that )?(?:it|you)|as)\\s+(.+)$");

    /** The lesson command in these words, or null when it isn't one. */
    static Talk talk(String heard) {
        String t = heard == null ? "" : heard.toLowerCase(Locale.ROOT).replaceAll("[.!?,;:\"]+", " ").replace("’", "'").replaceAll("\\s+", " ").trim();
        if (t.isEmpty() || appCorrection(t)) return null;
        Matcher m;
        if ((m = FORGET_ALL_P.matcher(t)).matches()) return new Talk(Ask.FORGET_ALL, "", "");
        if ((m = LIST_P.matcher(t)).find()) return new Talk(Ask.LIST, "", "");
        if ((m = EDIT_P.matcher(t)).matches()) return new Talk(Ask.EDIT, m.group(1) != null ? m.group(1) : m.group(2), m.group(3).trim());
        if ((m = FORGET_P.matcher(t)).matches()) {
            String about = m.group(2) != null ? m.group(2) : m.group(3);
            // "forget what I taught you" means all of it (asked first); "forget that lesson" the newest one.
            if (about == null && m.group(1).equals("what i taught you")) return new Talk(Ask.FORGET_ALL, "", "");
            return new Talk(Ask.FORGET, about == null ? "last" : about.trim(), "");
        }
        if (TEACH_START.matcher(t).matches()) return new Talk(Ask.TEACH, "", "");
        if ((m = TEACH_P.matcher(t)).matches()) {
            String rest = m.group(1).trim();
            Matcher s = TEACH_SPLIT.matcher(rest);
            if (s.matches() && !s.group(1).trim().isEmpty()) return new Talk(Ask.TEACH, s.group(1).trim(), s.group(2).trim());
            // No clear joining word: the trigger is the shortest start whose rest are all known commands ("when i say lights torch on").
            String[] w = rest.split(" ");
            for (int k = 1; k <= Math.min(6, w.length - 1); k++) {
                String right = String.join(" ", Arrays.copyOfRange(w, k, w.length));
                if (!stepsOf(right).isEmpty()) return new Talk(Ask.TEACH, String.join(" ", Arrays.copyOfRange(w, 0, k)), right);
            }
            Matcher weak = TEACH_WEAK.matcher(rest);
            if (weak.matches()) return new Talk(Ask.TEACH, weak.group(1).trim(), weak.group(2).trim());
            return new Talk(Ask.TEACH, rest, "");
        }
        if ((m = CORRECT_P.matcher(t)).matches()) {
            String right = m.group(1) != null ? m.group(1) : m.group(2);
            return new Talk(Ask.CORRECT, "", right == null ? "" : right.trim());
        }
        if ((m = CORRECT_SOFT.matcher(t)).matches()) return new Talk(Ask.CORRECT, "", m.group(1).trim());
        return null;
    }

    /** True for "wrong app", "wrong one" and "I meant …": the app-name correction in {@link Learning} handles those. */
    static boolean appCorrection(String heard) {
        String t = heard == null ? "" : heard.toLowerCase(Locale.ROOT).replaceAll("[.!?,]+", " ").replaceAll("\\s+", " ").trim();
        return VoiceCommand.WRONG.matcher(t).matches() || VoiceCommand.CORRECT.matcher(t).matches();
    }

    // ---------- what Jarvis says ----------

    /** "Got it, Boss. When you say play music, I'll open spotify, then play liked songs." */
    static String confirm(Taught t) {
        if (t.refused != null) return t.refused;
        Lesson l = t.lesson;
        return "Got it, Boss. When you say " + l.when + ", I'll " + (l.replays() ? l.describe() : "take it as: " + l.meaning) + ".";
    }

    /** For "what have you learned" / "list my lessons". */
    static String speak(Book b) {
        if (b.lessons.isEmpty()) return "";
        StringBuilder s = new StringBuilder("You taught me ").append(b.lessons.size()).append(b.lessons.size() == 1 ? " lesson. " : " lessons. ");
        for (int i = Math.max(0, b.lessons.size() - 5); i < b.lessons.size(); i++) {
            Lesson l = b.lessons.get(i);
            s.append("Lesson ").append(l.id).append(": when you say ").append(l.when).append(", I ").append(l.replays() ? l.describe() : "take it as: " + l.meaning).append(". ");
        }
        s.append("To remove one, say: forget lesson, and the number.");
        return s.toString();
    }

    /** "Boss, you taught me: when you say X, Y. Should I do that now?" for a lesson that only partly matches. */
    static String askPartial(Lesson l) {
        return "Boss, you taught me: when you say " + l.when + ", " + (l.replays() ? l.describe() : "it means " + l.meaning) + ". Should I do that now?";
    }

    private static String clip(String s, int max) {
        String t = s == null ? "" : s.replaceAll("[\\t\\r\\n]+", " ").replaceAll("\\s+", " ").trim();
        return t.length() > max ? t.substring(0, max).trim() : t;
    }

    // ---------- on the phone ----------

    private static Book book;

    private static File file(Context c) { return new File(c.getFilesDir(), "lessons.jsonl"); }

    static synchronized Book load(Context c) {
        if (book == null) {
            List<String> lines = new ArrayList<>();
            try { File f = file(c); if (f.exists()) lines = Files.readAllLines(f.toPath(), StandardCharsets.UTF_8); } catch (Exception ex) { ErrorLog.ignored("Lessons.load", ex); }
            book = Book.parse(lines);
        }
        return book;
    }

    static synchronized void save(Context c) {
        if (book == null) return;
        try { Files.write(file(c).toPath(), String.join("\n", book.lines()).getBytes(StandardCharsets.UTF_8)); } catch (Exception ex) { ErrorLog.ignored("Lessons.save", ex); }
    }

    static synchronized Taught teach(Context c, String when, String wrong, String right) {
        Taught t = load(c).teach(when, wrong, right, System.currentTimeMillis());
        if (t.refused == null) save(c);
        return t;
    }

    static synchronized Taught edit(Context c, Lesson l, String right) {
        Taught t = load(c).edit(l, right, System.currentTimeMillis());
        if (t.refused == null) save(c);
        return t;
    }

    static synchronized boolean forget(Context c, Lesson l) {
        if (!load(c).forget(l)) return false;
        save(c);
        return true;
    }

    static synchronized void used(Context c, Lesson l) { if (l != null) { l.used++; save(c); } }

    static synchronized Match match(Context c, List<String> guesses) { return load(c).match(guesses); }

    static synchronized String forPrompt(Context c, String heard) { return load(c).forPrompt(heard); }

    /**
     * For the plan self-check: only the lesson that matches these very words (its steps or meaning), or "".
     * Names and numbers from unrelated lessons must not make a misheard plan look right.
     */
    static synchronized String forCheck(Context c, List<String> guesses) {
        Match m = load(c).match(guesses);
        if (m == null || m.fit != Fit.EXACT) return "";
        Lesson l = m.lesson;
        return l.when + " " + (l.replays() ? String.join(" ", l.steps) : l.meaning);
    }

    static synchronized List<Lesson> all(Context c) { return new ArrayList<>(load(c).lessons); }

    static synchronized void clear(Context c) {
        book = new Book();
        file(c).delete();
    }
}
