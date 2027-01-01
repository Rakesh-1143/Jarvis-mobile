package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The self-check on the AI's plan, before Jarvis does anything: every step the AI chose is compared with the words
 * that were really heard.
 *
 * - A time, length of time, percent or amount must match what was said ("alarm at 6" never becomes 7:00 or 16:00;
 *   "5 minute timer" never becomes 50 minutes). A step with an invented number makes Jarvis ask instead.
 * - A person to call or message must be someone the words named (or "him"/"her" after just talking about them, or
 *   a remembered fact like "my wife is Priya"). An invented name makes Jarvis ask first.
 * - Steps that delete or turn things off for good (clear notes, forget everything, cancel all alarms ...) need words
 *   that asked for it; otherwise they are skipped and Jarvis says so.
 * - When the AI itself says it is unsure (confidence), Jarvis reads the plan back and only acts on a yes, or asks
 *   the AI's own short question.
 *
 * Plain Java, unit-tested. Used by {@link CommandRunner#brain}.
 */
final class PlanCheck {
    private PlanCheck() { }

    /** Below this the AI is guessing: read the whole plan back (or ask its question) before doing anything. */
    static final double UNSURE = 0.5;
    /** Below this, steps that delete or change things for good are read back first. */
    static final double FAIRLY_SURE = 0.75;

    /** What to do with the plan. */
    static final class Verdict {
        /** The steps that passed, in order. */
        final List<VoiceCommand> run = new ArrayList<>();
        /** Steps whose time, number or name didn't match: asked about instead of done. */
        final List<VoiceCommand> asked = new ArrayList<>();
        /** Spoken notes about steps left out ("I didn't clear your notes: ..."). */
        final List<String> skipped = new ArrayList<>();
        /** An open question to ask instead of acting (the answer goes back to the AI with the request). */
        String ask;
        /** A yes/no question that reads the plan back; act on {@link #run} only after a yes. */
        String confirm;

        boolean actNow() { return ask == null && confirm == null; }

        /**
         * After the one question was already asked and answered: don't ask again, read the whole plan back instead
         * (the asked steps included, in the order the AI gave them) and act only on a yes.
         */
        void readBackInsteadOfAsking(List<VoiceCommand> steps) {
            if (ask == null) return;
            List<VoiceCommand> all = new ArrayList<>();
            for (VoiceCommand c : steps) if (run.contains(c) || asked.contains(c)) all.add(c);
            run.clear(); run.addAll(all);
            asked.clear();
            ask = null;
            confirm = run.isEmpty() ? null : readBack(run);
        }

        /** One spoken sentence for the skipped steps, or "". */
        String skippedNote() { return skipped.isEmpty() ? "" : String.join(" ", skipped); }
    }

    /** Things that only read, show or move around: a wrong guess costs nothing, so they never need a yes. */
    private static final Set<VoiceCommand.Type> HARMLESS = EnumSet.of(VoiceCommand.Type.TIME, VoiceCommand.Type.DATE, VoiceCommand.Type.BATTERY,
            VoiceCommand.Type.WEATHER, VoiceCommand.Type.NEWS, VoiceCommand.Type.CALENDAR, VoiceCommand.Type.NEXT_ALARM, VoiceCommand.Type.READ_NOTIFICATIONS,
            VoiceCommand.Type.READ_NOTES, VoiceCommand.Type.READ_SCREEN, VoiceCommand.Type.READ_MEMORY, VoiceCommand.Type.MISSED_CALLS, VoiceCommand.Type.HELP,
            VoiceCommand.Type.REPEAT, VoiceCommand.Type.WORLD_TIME, VoiceCommand.Type.INFO, VoiceCommand.Type.CALCULATE, VoiceCommand.Type.EXPENSE_TOTAL,
            VoiceCommand.Type.LIST_READ, VoiceCommand.Type.REMINDER_LIST, VoiceCommand.Type.ROUTINE_LIST, VoiceCommand.Type.BRIEFING, VoiceCommand.Type.OPEN_APP,
            VoiceCommand.Type.SEARCH, VoiceCommand.Type.SCROLL, VoiceCommand.Type.BACK, VoiceCommand.Type.HOME, VoiceCommand.Type.RECENTS,
            VoiceCommand.Type.NOTIFICATIONS, VoiceCommand.Type.MEDIA, VoiceCommand.Type.PLAY_ITEM, VoiceCommand.Type.NAVIGATE, VoiceCommand.Type.MAP_SEARCH,
            VoiceCommand.Type.SCREEN_LOOK, VoiceCommand.Type.MAIL, VoiceCommand.Type.MESSAGES_FROM, VoiceCommand.Type.CANCEL, VoiceCommand.Type.END_SESSION,
            VoiceCommand.Type.SETTINGS, VoiceCommand.Type.OPEN_SCREEN, VoiceCommand.Type.FIND_PHONE, VoiceCommand.Type.SCHEDULED_LIST);

    /** Steps that delete something or switch Jarvis or the phone off: only when the words asked for it. */
    private static final Set<VoiceCommand.Type> DESTRUCTIVE = EnumSet.of(VoiceCommand.Type.CLEAR_NOTES, VoiceCommand.Type.FORGET, VoiceCommand.Type.LIST_CLEAR,
            VoiceCommand.Type.LIST_REMOVE, VoiceCommand.Type.REMINDER_DELETE, VoiceCommand.Type.EXPENSE_UNDO, VoiceCommand.Type.NOTIF_CLEAR,
            VoiceCommand.Type.STOP_LISTENING, VoiceCommand.Type.LOCK, VoiceCommand.Type.CLOSE_APP, VoiceCommand.Type.ROUTINE_DELETE,
            VoiceCommand.Type.AUTOMATION_DELETE, VoiceCommand.Type.SCHEDULED_CANCEL, VoiceCommand.Type.RESET_LEARNING);

    /** True for steps that delete something or switch Jarvis or the phone off (see {@link Lessons#needsYes}). */
    static boolean destructive(VoiceCommand.Type t) { return DESTRUCTIVE.contains(t); }

    /** Words that ask to delete, cancel, close or switch off, in English, Hindi and Telugu. */
    private static final Pattern REMOVE_WORDS = Pattern.compile("\\b(?:clear|delete|erase|remove|forget|wipe|empty|cancel|undo|close|exit|quit|kill|uninstall|stop|"
            + "turn off|switch off|shut|lock|dismiss|reset|scratch|cross|drop|take off|get rid|discard|"
            + "hatao|hata do|mitao|mita do|band|bandh|bhool|bhul|nikalo|nikal do|"
            + "teeseyi|teesey|tiseyi|theesey|teesi|theesi|tisi|teeyi|theeyi|aapu|apu|aapey|apey|marchipo|marchipoo|marchipovu|moseyi|mooseyi|lock cheyyi|clear cheyyi|delete cheyyi)\\b");

    private static final Pattern PRONOUN = Pattern.compile("\\b(?:him|her|them|he|she|they|his|same person|usko|use|unko|unhe|isko|inko|vaadiki|vadiki|aameki|ameki|ataniki|aayanaki|vallaki|tanaki)\\b");
    private static final Pattern RELATION = Pattern.compile("\\b(?:wife|husband|mom|mother|mummy|mum|amma|dad|father|daddy|papa|nanna|naanna|brother|bro|sister|sis|anna|akka|tammudu|chelli|"
            + "son|daughter|uncle|aunt|aunty|grandma|grandpa|boss|manager|friend|bestie|wifey|hubby|biwi|pati|patni|bhai|behen|didi|beta|beti)\\b");

    /**
     * Checks the AI's plan against what was heard.
     *
     * @param guesses      what the recognizer heard (best first)
     * @param steps        the AI's steps, already through {@link BrainCommands#fromBrain}
     * @param confidence   the AI's own 0..1 confidence (1 when it gave none)
     * @param question     the AI's own short clarifying question, or ""
     * @param recentPerson who "him"/"her" means right now, or null
     * @param facts        the remembered facts sent to the AI ("my wife is Priya"), or ""
     */
    static Verdict check(List<String> guesses, List<VoiceCommand> steps, double confidence, String question, String recentPerson, String facts) {
        Verdict v = new Verdict();
        String heard = heardText(guesses);
        String ask = null;
        for (VoiceCommand c : steps) {
            Problem p = problem(c, heard, recentPerson, facts);
            if (p == null) { v.run.add(c); continue; }
            switch (p.kind) {
                case SKIP: v.skipped.add(p.words); break;
                case ASK: v.asked.add(c); if (ask == null) ask = p.words; break;
                case CONFIRM: v.run.add(c); if (v.confirm == null) v.confirm = p.words; break;
            }
        }
        // "fifteen" and "fifty" sound alike: when the recognizer's guesses disagree on such a number, ask which.
        if (ask == null) {
            int[] pair = soundAlike(guesses);
            if (pair != null) for (VoiceCommand c : v.run) if (usesNumber(c)) { ask = doubtQuestion(pair); v.asked.add(c); break; }
            if (ask != null) v.run.removeAll(v.asked);
        }
        if (ask != null) { v.ask = ask; v.confirm = null; return v; }
        boolean allHarmless = true, anyDestructive = false;
        for (VoiceCommand c : v.run) { if (!HARMLESS.contains(c.type)) allHarmless = false; if (DESTRUCTIVE.contains(c.type)) anyDestructive = true; }
        String q = question == null ? "" : question.trim();
        if (!v.run.isEmpty() && !allHarmless && (confidence < UNSURE || anyDestructive && confidence < FAIRLY_SURE)) {
            if (confidence < UNSURE && !q.isEmpty()) { v.ask = q; v.confirm = null; v.run.clear(); return v; }
            v.confirm = readBack(v.run);
        } else if (v.confirm != null) {
            v.confirm = readBack(v.run, v.confirm);
        }
        return v;
    }

    private enum Kind { SKIP, ASK, CONFIRM }

    private static final class Problem {
        final Kind kind; final String words;
        Problem(Kind kind, String words) { this.kind = kind; this.words = words; }
    }

    /** What is wrong with one step, or null when it matches the words. */
    private static Problem problem(VoiceCommand c, String heard, String recentPerson, String facts) {
        switch (c.type) {
            case ALARM: case DAILY_BRIEFING:
                if (c.target.matches("\\d{2}:\\d{2}") && !timeFits(heard, c.target))
                    return new Problem(Kind.ASK, "Boss, what time exactly? I want to be sure I set it right.");
                return null;
            case REMINDER:
                if (c.target.startsWith("+")) {
                    if (!durationFits(heard, Integer.parseInt(c.target.substring(1)), true)) return new Problem(Kind.ASK, "Boss, when should I remind you?");
                } else if (!timeFits(heard, c.target)) return new Problem(Kind.ASK, "Boss, what time should I remind you?");
                return null;
            case REMINDER_PLAN:
                return timeFits(heard, c.target.substring(c.target.indexOf(' ') + 1)) ? null : new Problem(Kind.ASK, "Boss, what time should I remind you?");
            case TIMER:
                return durationFits(heard, VoiceCommand.number(c.target), false) ? null : new Problem(Kind.ASK, "Boss, for how long should the timer be?");
            case SCREEN_TIMEOUT:
                return durationFits(heard, VoiceCommand.number(c.target), false) ? null : new Problem(Kind.SKIP, "I didn't change the screen timeout because I didn't catch how long.");
            case QUIET_FOR:
                if (c.message.startsWith("+")) return durationFits(heard, 60 * VoiceCommand.number(c.message.substring(1)), true) ? null : new Problem(Kind.ASK, "Boss, until when should I keep the phone quiet?");
                return timeFits(heard, c.message) ? null : new Problem(Kind.ASK, "Boss, until what time should I keep the phone quiet?");
            case VOLUME_SET:
                return percentFits(heard, VoiceCommand.number(c.target)) ? null : new Problem(Kind.ASK, "Boss, what volume should I set, in percent?");
            case BRIGHTNESS:
                if (c.target.startsWith("set:") && !percentFits(heard, VoiceCommand.number(c.target.substring(4)))) return new Problem(Kind.ASK, "Boss, what brightness should I set, in percent?");
                return null;
            case STREAM_VOLUME: {
                String n = c.target.substring(c.target.indexOf(':') + 1);
                return n.matches("\\d+") && !percentFits(heard, Integer.parseInt(n)) ? new Problem(Kind.ASK, "Boss, what volume should I set, in percent?") : null;
            }
            case BATTERY_ALERT: {
                if (c.target.equals("off")) return mentions(heard, REMOVE_WORDS) || heard.contains("off") ? null : new Problem(Kind.SKIP, "I didn't cancel the battery alert because you didn't ask me to.");
                int n = VoiceCommand.number(c.target.substring(c.target.indexOf(':') + 1));
                return percentFits(heard, n) ? null : new Problem(Kind.ASK, "Boss, at what battery percent should I tell you?");
            }
            case EXPENSE_ADD: {
                double amount;
                try { amount = Double.parseDouble(c.target); } catch (Exception e) { return new Problem(Kind.ASK, "Boss, how much was it?"); }
                return amountFits(heard, amount) ? null : new Problem(Kind.ASK, "Boss, how much was it, in rupees?");
            }
            case CALL: case SEND_MESSAGE: case SMS: case WHATSAPP_CALL: case OPEN_CHAT: case SHARE_LINK: case SEND_LATER: case CONTACT_ADD:
                if (c.type == VoiceCommand.Type.CONTACT_ADD && !c.message.isEmpty() && !digitsFit(heard, c.message))
                    return new Problem(Kind.ASK, "Boss, what is the phone number? Please say it slowly.");
                return personFits(heard, c.target, recentPerson, facts) ? null
                        : new Problem(Kind.CONFIRM, "I didn't clearly hear " + c.target + "'s name.");
            case EMAIL: case SHARE_SCREEN:
                return c.target.isEmpty() || personFits(heard, c.target, recentPerson, facts) ? null : new Problem(Kind.CONFIRM, "I didn't clearly hear " + c.target + "'s name.");
            case REMEMBER:
                return AgentRules.saysSecret(c.message) || SECRET_WORDS.matcher(c.message.toLowerCase(Locale.ROOT)).find()
                        ? new Problem(Kind.SKIP, "I don't keep passwords, PINs, OTPs or bank details.") : null;
            case ALARM_CONTROL:
                if (c.target.equals("all") || c.target.startsWith("cancel:"))
                    return mentions(heard, REMOVE_WORDS) ? null : new Problem(Kind.SKIP, "I didn't delete any alarm because you didn't ask me to.");
                return null;
            case PHONE_ACTION:
                return c.target.equals("close_all") && !mentions(heard, REMOVE_WORDS) ? new Problem(Kind.SKIP, "I didn't close your apps because you didn't ask me to.") : null;
            case SCREEN_CMD:
                return c.target.equals("uninstall") && !heard.contains("uninstall") && !heard.contains("remove") && !heard.contains("delete")
                        ? new Problem(Kind.SKIP, "I didn't uninstall anything because you didn't ask me to.") : null;
            case FORGET:
                if (c.target.equals("everything") && !heard.matches(".*\\b(?:everything|all|sab|sabh|sabkuch|sab kuch|anni|antha|mottham)\\b.*"))
                    return new Problem(Kind.ASK, "Boss, what should I forget?");
                // fall through
            default:
                if (DESTRUCTIVE.contains(c.type) && !mentions(heard, REMOVE_WORDS))
                    return new Problem(Kind.SKIP, "I didn't " + describe(c) + " because I wasn't sure you asked for that.");
                return null;
        }
    }

    private static final Pattern SECRET_WORDS = Pattern.compile("\\b(?:password|passcode|pin|otp|cvv|upi pin|atm pin|card number|account number|ifsc|net banking)\\b");

    // ---------- numbers that sound alike ----------

    /** Numbers speech recognizers mix up: thirteen/thirty, fourteen/forty ... nineteen/ninety. */
    private static final int[][] ALIKE = {{13, 30}, {14, 40}, {15, 50}, {16, 60}, {17, 70}, {18, 80}, {19, 90}};

    private static final Set<VoiceCommand.Type> NUMBERED = EnumSet.of(VoiceCommand.Type.TIMER, VoiceCommand.Type.ALARM, VoiceCommand.Type.REMINDER,
            VoiceCommand.Type.VOLUME_SET, VoiceCommand.Type.BRIGHTNESS, VoiceCommand.Type.EXPENSE_ADD, VoiceCommand.Type.QUIET_FOR, VoiceCommand.Type.BATTERY_ALERT,
            VoiceCommand.Type.SCREEN_TIMEOUT, VoiceCommand.Type.STREAM_VOLUME, VoiceCommand.Type.DAILY_BRIEFING, VoiceCommand.Type.SEND_LATER);

    /** True when a wrong number in this command would do the wrong thing (a timer, an alarm, a volume, an amount ...). */
    static boolean usesNumber(VoiceCommand.Type t) { return t != null && NUMBERED.contains(t); }

    /** Same, for a whole command: a named timer ("set a pasta timer for 15 minutes", an INFO fun:timer) counts too. */
    static boolean usesNumber(VoiceCommand c) { return c != null && (usesNumber(c.type) || FunVoice.usesNumber(c)); }

    /**
     * The 15-or-50 doubt for a request done on the phone: the first command and the steps queued after it
     * ("turn on wifi and set a pasta timer for 15 minutes"), so a timer later in a chain is asked like a timer alone.
     */
    static int[] chainDoubt(VoiceCommand first, java.util.Collection<VoiceCommand> rest, List<String> guesses) {
        boolean numbered = usesNumber(first);
        if (rest != null) for (VoiceCommand c : rest) numbered |= usesNumber(c);
        return numbered ? soundAlike(guesses) : null;
    }

    /**
     * {15, 50} when one recognizer guess says 15 (or "fifteen") and another says 50 for the same request; null when the
     * guesses agree or have no such numbers. With only one guess there is nothing to compare, so null.
     */
    static int[] soundAlike(List<String> guesses) {
        if (guesses == null || guesses.size() < 2) return null;
        List<Set<Integer>> per = new ArrayList<>();
        // Only the top 3 guesses: the recognizer's lower alternatives are often noise and would make Jarvis ask too often.
        for (String g : guesses.subList(0, Math.min(3, guesses.size()))) {
            Set<Integer> nums = new java.util.HashSet<>();
            if (g != null) {
                Matcher m = Pattern.compile("(?<![\\d.:])(\\d{2})(?![\\d])").matcher(Spoken.numbers(g.toLowerCase(Locale.ROOT)));
                while (m.find()) nums.add(Integer.parseInt(m.group(1)));
            }
            per.add(nums);
        }
        for (int[] p : ALIKE)
            for (int i = 0; i < per.size(); i++)
                for (int j = 0; j < per.size(); j++)
                    if (i != j && per.get(i).contains(p[0]) && !per.get(i).contains(p[1]) && per.get(j).contains(p[1]) && !per.get(j).contains(p[0])) return p;
        return null;
    }

    /** "Boss, did you say 15 or 50?" */
    static String doubtQuestion(int[] pair) { return "Boss, did you say " + pair[0] + " or " + pair[1] + "?"; }

    /** The guess that has the number the answer picked ("fifteen", "1 5", "the first one"), or null. */
    static String pickGuess(List<String> guesses, int[] pair, List<String> answers) {
        if (guesses == null || pair == null || answers == null) return null;
        int want = -1;
        for (String a : answers) {
            if (a == null) continue;
            String t = Spoken.numbers(a.toLowerCase(Locale.ROOT)).replaceAll("\\b1\\s+([3-9])\\b", "1$1");
            boolean small = t.matches(".*\\b" + pair[0] + "\\b.*") || t.matches(".*\\b(?:first|teen|smaller|less|chinna|kam)\\b.*");
            boolean big = t.matches(".*\\b" + pair[1] + "\\b.*") || t.matches(".*\\b(?:second|ty|bigger|more|pedda|zyada)\\b.*");
            if (small != big) { want = small ? pair[0] : pair[1]; break; }
        }
        if (want < 0) return null;
        for (String g : guesses) if (g != null && Spoken.numbers(g.toLowerCase(Locale.ROOT)).matches(".*(?<![\\d.:])" + want + "(?![\\d]).*")) return g;
        return null;
    }

    // ---------- what was heard ----------

    /** All the guesses, lower case, with numbers as digits and Hindi/Telugu times as English. */
    static String heardText(List<String> guesses) {
        StringBuilder b = new StringBuilder();
        if (guesses != null) for (String g : guesses) {
            if (g == null || g.trim().isEmpty()) continue;
            String t = g.toLowerCase(Locale.ROOT).replaceAll("(\\d),(\\d)", "$1$2").replaceAll("[!?,]+", " ");
            b.append(' ').append(t).append(" | ").append(Hinglish.times(Spoken.numbers(t)));
        }
        return " " + b.toString().replaceAll("\\s+", " ").trim() + " ";
    }

    private static boolean mentions(String heard, Pattern p) { return p.matcher(heard).find(); }

    /** A clock time said in the words: hour, minute, and "am"/"pm" or null when not said. */
    private static final Pattern CLOCK = Pattern.compile("(?<![\\d:.])(\\d{1,2})(?:[:. ]([0-5]\\d))?\\s*(a\\.?\\s?m\\.?|p\\.?\\s?m\\.?|o'?clock|baje)?(?![\\d%])(?!\\s*(?:minutes?|mins?|seconds?|secs?|hours?|hrs?|percent|per cent|rupees|rs|%|times|kg|km|days?))");

    /** True when hh:mm (24-hour) matches a time in the words, or the words give no clock time to check against. */
    static boolean timeFits(String heard, String hhmm) {
        Matcher hm = Pattern.compile("(\\d{1,2}):(\\d{2})").matcher(hhmm == null ? "" : hhmm);
        if (!hm.matches()) return false;
        int H = Integer.parseInt(hm.group(1)), M = Integer.parseInt(hm.group(2));
        String t = heard;
        if (t.matches(".*\\b(?:noon|midday|dopahar 12)\\b.*") && H == 12 && M == 0) return true;
        if (t.matches(".*\\b(?:midnight|aadhi raat)\\b.*") && H == 0 && M == 0) return true;
        // "in 2 hours" / "after 10 minutes" gives no clock time: the AI's sum can't be checked here.
        // A time said with am/pm (or "subah", "evening" ...) is the strict one: "subah 7 baje" is never 7 PM.
        boolean sawClock = false, sawHalf = false, fitsLoose = false;
        Matcher m = CLOCK.matcher(t);
        while (m.find()) {
            int h = Integer.parseInt(m.group(1));
            int mi = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            String suffix = m.group(3) == null ? "" : m.group(3).replaceAll("[.\\s]", "");
            if (h > 23) continue;
            // A bare number with no clock words around it ("call 2 people") is not a time.
            if (m.group(2) == null && suffix.isEmpty() && !nearClockWord(t, m.start(), m.end())) continue;
            sawClock = true;
            boolean half = suffix.equals("am") || suffix.equals("pm");
            if (half) sawHalf = true;
            if (mi != M) continue;
            if (suffix.equals("am")) { if (h <= 12 && h % 12 == H) return true; continue; }
            if (suffix.equals("pm")) { if (h <= 12 && (h % 12) + 12 == H) return true; continue; }
            if (h == H || h <= 12 && h % 12 == H % 12) fitsLoose = true;
        }
        if (sawHalf) return false;
        return !sawClock || fitsLoose;
    }

    private static final Pattern CLOCK_WORD = Pattern.compile("(?:at|for|by|to|till|until|from|alarm|wake|remind|reminder|briefing|morning|evening|night|tonight|tomorrow|today|"
            + "ki|ku|ke|ko|baje|subah|shaam|raat|udayam|sayantram|ratri|gantalaki|gantaki|tak|varaku|daaka)");

    /** The word right before or right after the number is a clock word ("at 8", "alarm 8", "8 ki"). */
    private static boolean nearClockWord(String t, int start, int end) {
        String[] before = t.substring(0, start).trim().split("\\s+");
        String[] after = t.substring(end).trim().split("\\s+");
        String prev = before.length == 0 ? "" : before[before.length - 1], next = after.length == 0 ? "" : after[0];
        return CLOCK_WORD.matcher(prev).matches() || CLOCK_WORD.matcher(next).matches();
    }

    private static final Pattern DURATION = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(seconds?|secs?|sec|minutes?|mins?|min|hours?|hrs?|hr|days?)\\b");

    /**
     * True when the seconds match a length of time in the words ("5 minutes", "1 hour 30 minutes", "half an hour").
     * With no length said: true only when {@code unsaidOk} (a reminder "at 6" was turned into seconds by the AI).
     */
    static boolean durationFits(String heard, int seconds, boolean unsaidOk) {
        if (seconds <= 0) return false;
        List<Integer> said = new ArrayList<>();
        Matcher m = DURATION.matcher(heard);
        int run = 0, lastEnd = -10;
        while (m.find()) {
            double n = Double.parseDouble(m.group(1));
            String u = m.group(2);
            int s = (int) Math.round(n * (u.startsWith("s") ? 1 : u.startsWith("m") ? 60 : u.startsWith("h") ? 3600 : 86400));
            said.add(s);
            // "1 hour 30 minutes", "2 minutes and 30 seconds": the parts add up.
            run = m.start() - lastEnd <= 6 ? run + s : s;
            said.add(run);
            lastEnd = m.end();
        }
        String t = heard;
        if (t.matches(".*\\b(?:half an hour|half hour|30 minutes|aadha ghanta)\\b.*")) said.add(1800);
        if (t.matches(".*\\b(?:an hour|one hour|1 hour|ek ghanta)\\b.*")) said.add(3600);
        if (t.matches(".*\\b(?:a minute|one minute)\\b.*")) said.add(60);
        if (t.matches(".*\\b(?:quarter of an hour|quarter hour|15 minutes)\\b.*")) said.add(900);
        if (t.matches(".*\\b(?:a couple of minutes|couple of minutes)\\b.*")) said.add(120);
        if (t.matches(".*\\b(?:an hour and a half|one and a half hours?|1\\.5 hours?|dedh ghanta)\\b.*")) said.add(5400);
        if (said.isEmpty()) return unsaidOk;
        for (int s : said) if (s == seconds) return true;
        return false;
    }

    private static final Pattern NUMBER = Pattern.compile("(?<![\\d.])(\\d+(?:\\.\\d+)?)(?![\\d.])");

    /** True when the percent was said as a number, or as full/max (100), half (50), zero/mute (0). */
    static boolean percentFits(String heard, int percent) {
        if (percent < 0) return false;
        Matcher m = NUMBER.matcher(heard);
        while (m.find()) { try { if (Math.round(Double.parseDouble(m.group(1))) == percent) return true; } catch (Exception ignored) { /* not a number: try the next one */ } }
        if (percent == 100 && heard.matches(".*\\b(?:full|max|maximum|highest|poora|pura|full ga)\\b.*")) return true;
        if (percent == 50 && heard.matches(".*\\b(?:half|aadha|adha|sagam|medium)\\b.*")) return true;
        if (percent == 0 && heard.matches(".*\\b(?:zero|mute|lowest|minimum|min|silent)\\b.*")) return true;
        if (percent == 25 && heard.matches(".*\\bquarter\\b.*")) return true;
        return false;
    }

    /** True when the rupee amount was said ("250", "2k", "2 thousand", "1.5 lakh", "200 rupees"). */
    static boolean amountFits(String heard, double amount) {
        if (amount <= 0) return false;
        String t = heard.replaceAll("(\\d),(\\d{2,3})", "$1$2").replaceAll("(?:rs\\.?|₹)\\s*(\\d)", "$1");
        Matcher m = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(k|thousand|hazaar|hazar|vela|veyyi|lakh|lakhs|lac|hundred|sau|vandha|vanda|crore)?\\b").matcher(t);
        while (m.find()) {
            double n = Double.parseDouble(m.group(1));
            String u = m.group(2) == null ? "" : m.group(2);
            double x = u.isEmpty() ? n : u.matches("k|thousand|hazaar|hazar|vela|veyyi") ? n * 1000 : u.matches("lakh|lakhs|lac") ? n * 100000
                    : u.equals("crore") ? n * 10000000 : n * 100;
            if (Math.abs(x - amount) < 0.01 || Math.abs(n - amount) < 0.01) return true;
        }
        return false;
    }

    /** True when the digits of the number were said (spaces and dashes ignored). */
    static boolean digitsFit(String heard, String number) {
        String want = number.replaceAll("[^0-9]", "");
        if (want.length() < 3) return false;
        String said = heard.replaceAll("[^0-9|]", "");
        return said.contains(want) || want.length() > 10 && said.contains(want.substring(want.length() - 10));
    }

    /**
     * True when the words named this person: the name (or a sound-alike) is in the words, "him"/"her" right after
     * talking about them, a family word ("my wife") the AI resolved, or a remembered fact that names them.
     */
    static boolean personFits(String heard, String target, String recentPerson, String facts) {
        if (target == null || target.trim().isEmpty()) return false;
        String who = AppMatcher.norm(target).replaceFirst("^(?:the|my)\\s+", "");
        if (who.isEmpty()) return false;
        if (who.replaceAll("[0-9+ -]", "").isEmpty()) return digitsFit(heard, who);
        String h = AppMatcher.norm(heard);
        if ((" " + h + " ").contains(" " + who + " ")) return true;
        String compactWho = who.replace(" ", "");
        if (compactWho.length() >= 4 && h.replace(" ", "").contains(compactWho)) return true;
        String[] heardWords = h.split(" ");
        for (String w : who.split(" ")) {
            if (w.length() < 2) continue;
            String sw = NameSuggest.sound(w);
            for (String hw : heardWords) {
                if (hw.length() < 2) continue;
                if (hw.equals(w) || NameSuggest.sound(hw).equals(sw)) return true;
                if (w.length() >= 4 && hw.length() >= 4 && AppMatcher.similarity(NameSuggest.sound(hw), sw) >= 0.75) return true;
            }
        }
        if (recentPerson != null && PRONOUN.matcher(heard).find() && AppMatcher.norm(recentPerson).equals(AppMatcher.norm(target))) return true;
        if (RELATION.matcher(heard).find() || AppMatcher.isRelationWord(who)) {
            // "call my wife" → Priya: fine when a remembered fact names Priya, or the AI kept the family word itself.
            if (AppMatcher.isRelationWord(who)) return true;
            if (facts != null && (" " + AppMatcher.norm(facts) + " ").contains(" " + who.split(" ")[0] + " ")) return true;
        }
        return false;
    }

    // ---------- speaking the plan ----------

    /** "Boss, just to be sure: should I set an alarm for 7 AM, then turn on the torch?" */
    static String readBack(List<VoiceCommand> run) { return readBack(run, null); }

    static String readBack(List<VoiceCommand> run, String why) {
        StringBuilder b = new StringBuilder("Boss, ");
        if (why != null && !why.isEmpty()) b.append(why).append(' ');
        b.append(why == null || why.isEmpty() ? "just to be sure: should I " : "Should I ");
        for (int i = 0; i < run.size(); i++) b.append(i == 0 ? "" : ", then ").append(describe(run.get(i)));
        return b.append('?').toString();
    }

    /** A short spoken description of one step: "set an alarm for 7:30 PM", "call Ravi", "turn wifi off". */
    static String describe(VoiceCommand c) {
        String t = c.target, m = c.message;
        switch (c.type) {
            case ALARM: return "set an alarm for " + spokenTime(t) + AlarmDays.words(m);
            case DAILY_BRIEFING: return t.equals("off") ? "stop the daily briefing" : t.equals(MorningBrief.WAKE) ? "tell you your plan when you wake up" : "brief you every day at " + spokenTime(t);
            case TIMER: return "start a timer for " + spokenLength(VoiceCommand.number(t));
            case REMINDER: return "remind you " + (t.startsWith("+") ? "in " + spokenLength(VoiceCommand.number(t.substring(1))) : "at " + spokenTime(t)) + " " + Reminders.about(m);
            case REMINDER_PLAN: return "remind you " + Reminders.describe(t) + RepeatSpan.words(c, java.time.LocalDate.now()) + " " + Reminders.about(m);
            case CALL: return "call " + t;
            case SEND_MESSAGE: return "send " + t + " a WhatsApp message" + (m.isEmpty() ? "" : " saying " + m);
            case SMS: return "text " + t + (m.isEmpty() ? "" : " saying " + m);
            case WHATSAPP_CALL: return "WhatsApp " + ("video".equals(m) ? "video" : "voice") + " call " + t;
            case EMAIL: return "write an email" + (t.isEmpty() ? "" : " to " + t);
            case OPEN_APP: return "open " + t;
            case SEARCH: return "search " + m + (t.isEmpty() ? "" : " on " + t);
            case TORCH: return "turn the torch " + t;
            case HOME_DEVICE: return HomeSay.plan(t, m);
            case DND: return "turn Do Not Disturb " + t;
            case TOGGLE: return "turn " + t + " " + m;
            case VOLUME: return t.equals("mute") ? "mute the sound" : t.equals("unmute") ? "unmute the sound" : "turn the volume " + t;
            case VOLUME_SET: return "set the volume to " + t + " percent";
            case BRIGHTNESS: return t.startsWith("set:") ? "set the brightness to " + t.substring(4) + " percent" : "change the brightness";
            case RINGER: return "put the phone on " + t;
            case CLEAR_NOTES: return t.isEmpty() ? "delete all your notes" : "delete a note";
            case FORGET: return t.equals("everything") ? "forget everything you told me" : "forget " + t;
            case LIST_CLEAR: return "clear your " + t + " list";
            case LIST_REMOVE: return "remove " + m.replace(" | ", ", ") + " from your list";
            case LIST_ADD: return "add " + m.replace(" | ", ", ") + " to your " + t + " list";
            case REMINDER_DELETE: return "delete the reminder about " + t;
            case EXPENSE_ADD: return "note " + t + " rupees spent on " + m;
            case EXPENSE_UNDO: return "remove your last expense";
            case NOTIF_CLEAR: return "clear your notifications";
            case STOP_LISTENING: return "turn myself off";
            case LOCK: return "lock the phone";
            case CLOSE_APP: return t.isEmpty() ? "close this app" : "close " + t;
            case ALARM_CONTROL: return t.equals("all") ? "delete all your alarms" : t.startsWith("cancel:") ? "turn off your " + spokenTime(t.substring(7)) + " alarm" : "stop the alarm";
            case NOTE: return "save a note: " + m;
            case REMEMBER: return "remember that " + m;
            case NAVIGATE: return "start directions to " + t;
            case CAL_ADD: return "add " + m + " to your calendar";
            case QUIET_FOR: return "keep the phone quiet " + (m.startsWith("+") ? "for " + spokenLength(60 * VoiceCommand.number(m.substring(1))) : "until " + spokenTime(m));
            case SCREEN_TASK: return "do this on the screen: " + m;
            default: {
                String name = c.type.name().toLowerCase(Locale.ROOT).replace('_', ' ');
                return "do " + name + (t.isEmpty() ? "" : " " + t);
            }
        }
    }

    /** "07:30" → "7:30 AM", "18:00" → "6 PM". */
    static String spokenTime(String hhmm) {
        Matcher m = Pattern.compile("(\\d{1,2}):(\\d{2})").matcher(hhmm == null ? "" : hhmm);
        if (!m.matches()) return hhmm == null ? "" : hhmm;
        int h = Integer.parseInt(m.group(1)), mi = Integer.parseInt(m.group(2));
        int h12 = h % 12 == 0 ? 12 : h % 12;
        return h12 + (mi == 0 ? "" : String.format(Locale.ROOT, ":%02d", mi)) + (h < 12 ? " AM" : " PM");
    }

    /** 300 → "5 minutes", 5400 → "1 hour 30 minutes", 45 → "45 seconds". */
    static String spokenLength(int seconds) {
        if (seconds <= 0) return "0 seconds";
        int h = seconds / 3600, mi = (seconds % 3600) / 60, s = seconds % 60;
        StringBuilder b = new StringBuilder();
        if (h > 0) b.append(h).append(h == 1 ? " hour" : " hours");
        if (mi > 0) b.append(b.length() > 0 ? " " : "").append(mi).append(mi == 1 ? " minute" : " minutes");
        if (s > 0) b.append(b.length() > 0 ? " " : "").append(s).append(s == 1 ? " second" : " seconds");
        return b.toString();
    }
}
