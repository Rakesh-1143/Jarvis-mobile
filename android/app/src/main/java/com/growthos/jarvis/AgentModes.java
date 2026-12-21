package com.growthos.jarvis;

import android.content.Context;
import android.os.SystemClock;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONObject;

/**
 * Ways to run a screen job, from the Skydive copies:
 *  - Dry run (Freefall, open-skydive, openSkydive): "dry run order milk on blinkit" looks at the screen and says the plan,
 *    tapping nothing. "Do it now" right after runs it for real.
 *  - Review every step (openSkydive's "ask before every click", SkyDroid's step review, OpenSkydive's review mode):
 *    "review every step" makes Jarvis say each step and wait for a yes before doing it. "Stop reviewing every step" ends it.
 *    Steps that send, pay, delete and the like are always asked anyway.
 *  - Status (skydive-fold's live status): "what are you doing" during a job says the step so far and carries on.
 *  - What leaves the phone (Skydive's privacy notes): "what do you send to the AI".
 */
final class AgentModes {
    static final String DRY_TAG = "(dry run) ", KEY_REVIEW = "agent_review_steps";
    static final long DRY_FRESH_MS = 10 * 60 * 1000L;

    private AgentModes() { }

    // ---------- dry run ----------

    private static final Pattern DRY = Pattern.compile("^(?:do a |make a |just )?(?:dry run|dry-run|test run|practice run|plan only)(?: karo)?(?: for| of| to)?\\s*[:,-]?\\s+(.{3,200})$"
            + "|^(?:just )?(?:plan|tell me the steps|tell me your plan|make a plan)(?: to| for| how to| how you would)? (.{3,200}?)(?:,)? (?:without doing it|but don't do it|but do not do it|don't do it|without tapping anything)$"
            + "|^what would you do to (.{3,200})$");

    /** "dry run order milk on blinkit" -> "order milk on blinkit", or null. */
    static String dryGoal(String heard) {
        Matcher m = DRY.matcher(AgentRules.clean(heard));
        if (!m.matches()) return null;
        for (int g = 1; g <= 3; g++) if (m.group(g) != null) return m.group(g).trim();
        return null;
    }

    static final String PROMPT = "DRY RUN: the owner only wants your plan; nothing will be tapped. Reply with action \"done\" and say = the steps you would take "
            + "to do the job from this screen, at most 6, short, in one or two spoken sentences. Mention any step you would ask the owner about first.\n";

    private static String lastDry;
    private static long lastDryAt;

    /** The goal of a dry run in the last 10 minutes ("do it now" runs it), or null. */
    static String recentDry() { return lastDry != null && SystemClock.elapsedRealtime() - lastDryAt < DRY_FRESH_MS ? lastDry : null; }

    /** A dry run's reply: says the plan (or the first step) and ends the job; nothing is done on the phone. */
    static void dryStep(AgentMore.Host h, JSONObject o, String label, String say) {
        String goal = h.goal().startsWith(DRY_TAG) ? h.goal().substring(DRY_TAG.length()) : h.goal();
        lastDry = goal;
        lastDryAt = SystemClock.elapsedRealtime();
        h.finish(dryWords(o, label, say));
    }

    static String dryWords(JSONObject o, String label, String say) {
        String action = o.optString("action", "").trim().toLowerCase(Locale.ROOT);
        String tail = " That was a dry run, Boss, I tapped nothing. Say do it now to run it for real.";
        if (action.equals("done") || action.equals("fail")) return (say.isEmpty() ? "Boss, I have no plan for that from this screen." : say) + tail;
        return "My first step would be to " + describe(o, label) + (say.isEmpty() ? "." : ". " + say) + tail;
    }

    /** "tap Search", "type red shoes", "open YouTube", for the dry run and the step review. */
    static String describe(JSONObject o, String label) {
        String a = o.optString("action", "").trim().toLowerCase(Locale.ROOT), t = o.optString("text", "").trim(), l = label == null ? "" : label.trim();
        switch (a) {
            case "tap": return l.isEmpty() ? "tap there" : "tap " + l;
            case "long_press": return l.isEmpty() ? "press and hold there" : "press and hold " + l;
            case "type": return t.isEmpty() ? "type in the box" : "type " + AgentHistory.cut(AgentRules.redact(t), 60);
            case "scroll": return "scroll " + (o.optString("direction", "down").matches("up|left|right") ? o.optString("direction") : "down");
            case "find": return t.isEmpty() ? "scroll to look for it" : "scroll to find " + AgentFind.words(t);
            case "swipe": return "swipe on the screen";
            case "back": return "go back";
            case "home": return "go to the home screen";
            case "open_app": return "open " + (t.isEmpty() ? "an app" : t);
            case "open_url": return "open the link " + AgentMore.host(AgentMore.safeUrl(t) == null ? "" : AgentMore.safeUrl(t));
            case "copy": return l.isEmpty() ? "copy that text" : "copy " + l;
            case "paste": return "paste into " + (l.isEmpty() ? "the box" : l);
            case "ask": return "ask you something";
            case "hand_to_user": return "hand a step to you";
            default: return a.isEmpty() ? "look at the screen" : a.replace('_', ' ');
        }
    }

    // ---------- review every step ----------

    /** "review mode", "step review", "step review mode", with an optional "the". */
    private static final String REVIEW_MODE = "(?:the )?(?:step review(?: mode)?|review(?: every step)? mode)";
    private static final String EACH_STEP = "(?:every|each) (?:single )?(?:step|steps|tap|taps|action|actions|move|moves)";
    private static final String ASK_ME = "(?:ask(?: me)?|check with me|confirm with me) (?:first )?(?:before|for|on)";
    private static final Pattern REVIEW_ON = Pattern.compile("^(?:turn on |start )?(?:review|check|confirm|approve) (?:every|each|all) (?:step|steps|tap|taps|action|actions)(?: on)?$"
            + "|^(?:ask|check with) me (?:before|for) (?:every|each) (?:step|tap|action)$|^(?:turn on |start )?step review(?: on)?$"
            + "|^(?:turn on|switch on|start|enable|activate|put on|go into|enter|use) " + REVIEW_MODE + "$"
            + "|^(?:turn|switch|put) " + REVIEW_MODE + " on$|^" + REVIEW_MODE + " on$"
            + "|^(?:always )?" + ASK_ME + " " + EACH_STEP + "$"
            + "|^wait for my (?:ok|okay|yes|go ahead) (?:before|on) " + EACH_STEP + "$");
    private static final Pattern REVIEW_OFF = Pattern.compile("^(?:stop|don't|do not) (?:reviewing|asking (?:me )?(?:before|for)|checking (?:with me )?(?:before|for)|confirming) (?:every|each|all) (?:step|steps|tap|taps|action|actions)$"
            + "|^(?:review|check|confirm) (?:every|each|all) (?:step|steps|tap|taps|action|actions) off$|^(?:turn off |stop )step review$|^step review off$"
            + "|^(?:turn off|switch off|stop|end|exit|disable|deactivate|leave|quit|cancel) " + REVIEW_MODE + "$"
            + "|^(?:turn|switch|put) " + REVIEW_MODE + " off$|^" + REVIEW_MODE + " off$"
            + "|^(?:stop|quit) (?:asking(?: me)?|checking with me|confirming with me|reviewing) (?:first )?(?:before|for|on) " + EACH_STEP + "$"
            + "|^(?:don't|do not|no need to|you don't need to) " + ASK_ME + " " + EACH_STEP + "$");

    /** TRUE / FALSE for "review every step" / "stop reviewing every step", else null. */
    static Boolean reviewToggle(String heard) {
        String t = AgentRules.clean(heard);
        if (REVIEW_OFF.matcher(t).matches()) return Boolean.FALSE;
        if (REVIEW_ON.matcher(t).matches()) return Boolean.TRUE;
        return null;
    }

    static boolean reviewOn(Context c) { return c != null && WakeWordService.prefs(c).getBoolean(KEY_REVIEW, false); }

    static void setReview(Context c, boolean on) { WakeWordService.prefs(c).edit().putBoolean(KEY_REVIEW, on).apply(); }

    /** Actions that change something on the phone, which the step review asks about. */
    static boolean reviewed(String action) { return action.matches("tap|long_press|type|scroll|swipe|back|home|open_app|open_url|copy|paste"); }

    /**
     * With step review on, asks "Next: tap Search. Okay?" and runs go after a yes (anything else stops the job). True when it
     * asked. Not for guide mode or dry runs, not for a step already reviewed, and not when the step will be asked anyway.
     */
    static boolean review(AgentMore.Host h, JSONObject o, List<String> labels, boolean skip, Runnable go) {
        if (skip || o.optBoolean("reviewed") || !reviewOn(WhatsAppSender.service())) return false;
        String action = o.optString("action", "").trim().toLowerCase(Locale.ROOT);
        if (!reviewed(action) || o.optBoolean("sensitive")) return false;
        int id = o.optInt("id", 0);
        String label = labels != null && id >= 1 && id <= labels.size() ? labels.get(id - 1) : "";
        if (askedAnyway(action, label)) return false; // the usual "Shall I?" comes instead
        h.confirm("Next, I'll " + describe(o, AgentRules.redact(label)) + ". Okay, Boss?", go);
        return true;
    }

    /** True when the step's own "Shall I?" will come anyway: only a tap or press on a send, pay, delete button checks its label. */
    static boolean askedAnyway(String action, String label) {
        return ("tap".equals(action) || "long_press".equals(action)) && AgentRules.sensitive(label);
    }

    /** The step marked as reviewed, so it isn't asked about twice. */
    static String markReviewed(JSONObject o) {
        try { return new JSONObject(o.toString()).put("reviewed", true).toString(); } catch (Exception e) { return o.toString(); }
    }

    // ---------- status during a job ----------

    private static final Pattern STATUS = Pattern.compile("^(?:what are you doing|what're you doing|what's happening|what is happening|what step are you on|which step are you on|how far (?:are you|along are you|have you got)"
            + "|(?:job |task )?status|where are you(?: now)?|are you done|kya kar rahe ho|kahan tak pahunche|kitna hua|ekkada unnav|em chestunnav)(?: now| jarvis| boss)?$");

    static boolean asksStatus(String heard) { return STATUS.matcher(AgentRules.clean(heard)).matches(); }

    /** "Boss, I'm on step 4 of: order milk. Last I tapped Search." */
    static String status(String goal, int steps, List<String> log) {
        String last = log == null || log.isEmpty() ? "" : AgentRules.redact(AgentHistory.cut(log.get(log.size() - 1), 90));
        return "Boss, " + (steps == 0 ? "I'm just starting" : "I've done " + AgentHistory.plural(steps, "step")) + " of: "
                + AgentHistory.goalText(goal) + "." + (last.isEmpty() ? "" : " Last: " + last + ".");
    }

    // ---------- what leaves the phone ----------

    static final String KEY_TOLD = "agent_data_notice";
    static final String NOTICE = " This is your first screen job, so you know: I send the screen's text, and sometimes a screenshot, to your AI service. "
            + "Passwords are never read. Ask what do you send to the AI to hear more.";

    /** The words a job starts with; the very first job also says what goes to the AI (Freefall's consent notice), once. */
    static String opening(Context c, boolean guide, boolean dry) {
        String say = guide ? "Okay Boss, I'll point, you tap." : dry ? "Dry run, Boss. I'll only plan." : "On it, Boss.";
        if (c == null || WakeWordService.prefs(c).getBoolean(KEY_TOLD, false)) return say;
        WakeWordService.prefs(c).edit().putBoolean(KEY_TOLD, true).apply();
        return say + NOTICE;
    }

    static final String SENT = "Boss, for a screen job I send your job, the screen's text and, when needed, a screenshot to your AI service with your own key. "
            + "Long numbers and e-mail addresses are hidden first, password boxes are never read, and money and password apps are never seen. "
            + "Nothing from the screen is saved, except a short list of the steps in my job history on this phone. "
            + "Say private mode for an app to keep me in it, turn off agent history to save nothing, or forget agent history.";
}
