package com.growthos.jarvis;

import android.content.Context;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONObject;

/**
 * The spoken (and typed) words for the screen agent's Skydive-parity features: job history and usage (AgentHistory),
 * run the last job again, dry run and step review (AgentModes), notes for one app (AppNotes), private mode and excluded
 * apps (AgentPrivacy), what leaves the phone, and clearing a drawing off the screen.
 * parse() is pure; handle() does it with the phone.
 */
final class AgentExtras {
    private AgentExtras() { }

    enum Kind { LAST, LIST, CLEAR, HISTORY_OFF, HISTORY_ON, USAGE, RERUN, REAL_NOW, DRY, REVIEW_ON, REVIEW_OFF, NOTE_ADD, NOTE_READ, NOTE_CLEAR,
        PRIVATE_ON, PRIVATE_OFF, EXCLUDE, ALLOW, PRIVACY, SENT, CLEAR_INK }

    /** What was asked: the kind, and up to two words from it (an app, a note, a goal). */
    static final class Cmd {
        final Kind kind;
        final String a, b;
        Cmd(Kind kind, String a, String b) { this.kind = kind; this.a = a; this.b = b; }
    }

    /** What to do: say something, or start a screen job (goal), possibly as a dry run. */
    static final class Result {
        final String say, goal;
        final boolean dry;
        private Result(String say, String goal, boolean dry) { this.say = say; this.goal = goal; this.dry = dry; }
        static Result say(String s) { return new Result(s, null, false); }
        static Result job(String goal, boolean dry) { return new Result(null, goal, dry); }
    }

    private static final String JOB = "(?:agent |screen |task |job )";
    private static final String APP = "([a-z0-9][a-z0-9 .&'+-]{0,40}?)";
    private static final Object[][] RULES = {
            {Kind.LAST, "^what did you do (?:last time|in the last job|in your last job|just now)$|^what was (?:your|the) last (?:screen )?(?:job|task)$"
                    + "|^(?:last|previous) (?:screen )?job report$|^replay (?:the |your )?last (?:screen )?(?:job|task)$|^how did (?:the|your) last (?:screen )?(?:job|task) go$"
                    + "|^pichla (?:kaam|task|job) kya tha$"},
            {Kind.LIST, "^(?:(?:show|read|tell|open)(?: me)? (?:my |your |the )?)?" + JOB + "history$|^what (?:screen )?jobs did you do(?: today| recently)?$"
                    + "|^(?:what were|read) (?:your|my) (?:last|recent) (?:screen )?(?:jobs|tasks)$"},
            {Kind.CLEAR, "^(?:forget|clear|delete|erase|wipe) (?:my |your |the |all )?(?:of )?(?:the )?" + JOB + "(?:history|jobs)$"},
            {Kind.HISTORY_OFF, "^(?:turn off|stop|disable|switch off|pause) (?:the |my )?" + JOB + "history(?: saving)?$|^(?:stop|don't|do not) (?:save|saving|keep|keeping|record|recording) (?:my |the )?" + JOB + "(?:history|jobs)$"},
            {Kind.HISTORY_ON, "^(?:turn on|start|enable|switch on|resume) (?:the |my )?" + JOB + "history(?: saving)?$"},
            {Kind.USAGE, "^(?:agent|screen job|screen jobs|ai|api|gemini|claude) usage(?: today)?$|^how many (?:ai |api )?(?:requests|screen jobs|steps)(?: did you (?:use|make|do))?(?: today)?$"
                    + "|^how much (?:did you|have you) used? (?:the )?(?:ai|api|gemini|claude|my key|my api key)(?: today)?$|^how much ai did you use(?: today)?$"},
            {Kind.RERUN, "^(?:run|do|repeat|retry|redo|try) (?:the |your |my |that )?(?:last |previous )?(?:screen )?(?:job|task) again$"
                    + "|^(?:run|repeat|retry|redo) (?:the |your |my )?(?:last|previous) (?:screen )?(?:job|task)$|^(?:pichla|last) (?:kaam|task|job) (?:phir se|fir se|dobara) karo$"},
            {Kind.REAL_NOW, "^(?:ok |okay )?(?:now )?(?:do it|run it|go ahead and do it)(?: now| for real)$|^(?:now )?do it for real$|^ab karo$"},
            {Kind.NOTE_READ, "^(?:what are|read|show|tell)(?: me)? (?:the |my |your )?(?:agent |screen |app )?notes? for " + APP + "$"},
            {Kind.NOTE_CLEAR, "^(?:forget|clear|delete|remove|erase) (?:the |my |your |all )?(?:agent |screen |app )?notes? for " + APP + "$"},
            {Kind.NOTE_ADD, "^(?:agent|screen|app) notes? for " + APP + "\\s*[:,-]\\s*(.{3,200})$|^(?:agent|screen|app) notes? for ([a-z0-9]+) (.{3,200})$"
                    + "|^(?:when|whenever) you (?:use|open|are in|work in|are using) " + APP + "\\s*[,:-]\\s*(?:always |please )?(.{3,200})$"
                    + "|^(?:when|whenever) you (?:use|open|are in|work in|are using) ([a-z0-9]+) (?:always |please )?(.{3,200})$"},
            {Kind.PRIVATE_OFF, "^(?:turn off|stop|exit|end|leave|disable|switch off|close) (?:the )?private mode$|^private mode (?:off|band karo|band)$"},
            {Kind.PRIVATE_ON, "^(?:turn on |start |use |switch on )?private mode (?:for|in|with|on|only for) " + APP + "(?: app)?$|^(?:keep|lock) (?:the agent|screen jobs|agent mode|yourself) (?:to|in|inside) " + APP + "(?: only)?$"},
            {Kind.EXCLUDE, "^(?:never|don't|do not) (?:use|touch|open|look at|read|go into) " + APP + " in (?:screen|agent) (?:jobs|tasks|mode)$|^(?:exclude|block|hide) " + APP + " from (?:screen|agent) (?:jobs|tasks|mode|control)$"},
            {Kind.ALLOW, "^(?:allow|include|unblock) " + APP + "(?: again)? (?:in|for) (?:screen|agent) (?:jobs|tasks|mode)(?: again)?$|^stop excluding " + APP + "$|^allow " + APP + "(?: again)?$"},
            {Kind.PRIVACY, "^(?:what are )?(?:your |my |the )?(?:agent |screen job |screen )?privacy settings$|^which apps (?:are (?:excluded|blocked|private)|can't you use)(?: in screen jobs)?$|^is private mode on$"},
            {Kind.SENT, "^what (?:do|does|will) (?:you|jarvis|kalki|the agent) (?:send|share|upload)(?: to (?:the )?(?:ai|gemini|claude|cloud|internet|server))?$"
                    + "|^what leaves (?:my|the) phone$|^(?:is|are) (?:my )?(?:screen|screenshots) (?:saved|stored|sent|kept)(?: anywhere)?$"},
            {Kind.CLEAR_INK, "^(?:clear|remove|erase|hide) (?:the )?(?:ink|drawing|drawings|highlight|marks|(?:green|yellow|red) box)(?: on (?:the )?screen)?$"},
    };
    private static final Pattern[] PATTERNS = new Pattern[RULES.length];
    static { for (int i = 0; i < RULES.length; i++) PATTERNS[i] = Pattern.compile((String) RULES[i][1]); }

    /** What the words ask for, or null when they aren't one of these. Pure. */
    static Cmd parse(String heard) {
        String t = AgentRules.clean(heard);
        if (t.isEmpty()) return null;
        String dry = AgentModes.dryGoal(t);
        if (dry != null) return new Cmd(Kind.DRY, dry, null);
        Boolean review = AgentModes.reviewToggle(t);
        if (review != null) return new Cmd(review ? Kind.REVIEW_ON : Kind.REVIEW_OFF, null, null);
        for (int i = 0; i < RULES.length; i++) {
            Matcher m = PATTERNS[i].matcher(t);
            if (!m.matches()) continue;
            String a = null, b = null;
            for (int g = 1; g <= m.groupCount(); g++) {
                if (m.group(g) == null) continue;
                if (a == null) a = m.group(g).trim(); else if (b == null) b = m.group(g).trim();
            }
            return new Cmd((Kind) RULES[i][0], a, b);
        }
        return null;
    }

    /**
     * Typed on Jarvis's page: only questions (history, usage, privacy) and starting a job (again, dry run, do it now).
     * Settings that loosen privacy or delete things are changed by voice only.
     */
    static Result typed(Context c, String text) {
        Cmd cmd = parse(text);
        if (cmd == null || !java.util.EnumSet.of(Kind.LAST, Kind.LIST, Kind.USAGE, Kind.PRIVACY, Kind.SENT, Kind.RERUN, Kind.DRY, Kind.REAL_NOW).contains(cmd.kind)) return null;
        return handle(c, text);
    }

    /** Does what the words ask, or null when they aren't for the screen agent (the command goes on to the rest of Jarvis). */
    static Result handle(Context c, String heard) {
        Cmd cmd = c == null ? null : parse(heard);
        if (cmd == null) return null;
        long now = System.currentTimeMillis();
        switch (cmd.kind) {
            case LAST: return Result.say(AgentHistory.on(c) || AgentHistory.all(c).length() > 0 ? AgentHistory.lastText(AgentHistory.all(c), now) : "Boss, agent history is off, so I kept nothing.");
            case LIST: return Result.say(AgentHistory.on(c) || AgentHistory.all(c).length() > 0 ? AgentHistory.listText(AgentHistory.all(c), 5, now) : "Boss, agent history is off, so I kept nothing.");
            case CLEAR: AgentHistory.clear(c); return Result.say("Done, Boss. I forgot my screen job history.");
            case HISTORY_OFF: AgentHistory.setOn(c, false); AgentHistory.clear(c); return Result.say("Okay Boss. I won't keep a history of screen jobs, and I cleared what I had.");
            case HISTORY_ON: AgentHistory.setOn(c, true); return Result.say("Okay Boss, I'll keep a short history of my last 20 screen jobs on this phone.");
            case USAGE: return Result.say(AgentHistory.usageText(AgentHistory.usage(c), AgentHistory.day(now)));
            case RERUN: {
                String g = AgentHistory.rerunGoal(AgentHistory.all(c));
                if (g.isEmpty() && AgentModes.recentDry() != null) g = AgentModes.recentDry();
                return g.isEmpty() ? Result.say("Boss, I have no screen job to run again.") : Result.job(g, false);
            }
            case REAL_NOW: {
                String g = AgentModes.recentDry();
                return g == null ? null : Result.job(g, false);
            }
            case DRY: return Result.job(cmd.a, true);
            case REVIEW_ON: AgentModes.setReview(c, true); return Result.say("Okay Boss. In screen jobs I'll tell you each step and wait for your yes. Say stop reviewing every step to end it.");
            case REVIEW_OFF: AgentModes.setReview(c, false); return Result.say("Okay Boss. I'll only ask before steps that send, pay, delete and the like.");
            case NOTE_ADD: return noteAdd(c, cmd.a, cmd.b);
            case NOTE_READ: case NOTE_CLEAR: {
                AppMatcher.App app = app(c, cmd.a);
                if (app == null) return Result.say("Boss, I can't find the app " + cmd.a + ".");
                if (cmd.kind == Kind.NOTE_READ) return Result.say(AppNotes.spoken(AppNotes.all(c), app.packageName, app.label));
                JSONObject all = AppNotes.all(c);
                all.remove(app.packageName);
                AppNotes.save(c, all);
                return Result.say("Done, Boss. I forgot my notes for " + app.label + ".");
            }
            case PRIVATE_ON: {
                AppMatcher.App app = app(c, cmd.a);
                if (app == null) return Result.say("Boss, I can't find the app " + cmd.a + ".");
                if (moneyApp(app)) return Result.say("Boss, I never work in money or password apps, private mode or not.");
                AgentPrivacy.setPrivate(c, app.packageName, app.label);
                return Result.say("Private mode on, Boss. Screen jobs will only look at " + app.label + ", and I won't keep them in my history. Say private mode off to end it.");
            }
            case PRIVATE_OFF: AgentPrivacy.setPrivate(c, null, null); return Result.say("Private mode off, Boss. Screen jobs can use your other apps again.");
            case EXCLUDE: {
                AppMatcher.App app = app(c, cmd.a);
                if (app == null) return Result.say("Boss, I can't find the app " + cmd.a + ".");
                if (moneyApp(app)) return Result.say("Boss, I never touch " + app.label + " anyway. Money and password apps are always off limits.");
                try { AgentPrivacy.saveExcluded(c, AgentPrivacy.exclude(AgentPrivacy.excluded(c), app.packageName, app.label)); } catch (Exception e) { return Result.say("Boss, I couldn't save that."); }
                return Result.say("Okay Boss, I won't read or use " + app.label + " in screen jobs. Say allow " + app.label + " to change that.");
            }
            case ALLOW: {
                AppMatcher.App app = app(c, cmd.a);
                JSONObject ex = AgentPrivacy.excluded(c);
                if (app == null || !ex.has(app.packageName)) return heard.matches("(?i).*\\b(?:screen|agent)\\b.*") ? Result.say("Boss, " + cmd.a + " isn't excluded from screen jobs.") : null;
                ex.remove(app.packageName);
                AgentPrivacy.saveExcluded(c, ex);
                return Result.say("Okay Boss, screen jobs can use " + app.label + " again.");
            }
            case PRIVACY: return Result.say(privacy(c));
            case SENT: return Result.say(AgentModes.SENT);
            case CLEAR_INK: ScreenInk.clear(); return Result.say("Cleared, Boss.");
            default: return null;
        }
    }

    private static Result noteAdd(Context c, String appWords, String note) {
        String[] w = ((appWords == null ? "" : appWords) + " " + (note == null ? "" : note)).trim().split("\\s+");
        AppMatcher.App app = null;
        for (int k = Math.min(3, w.length - 1); k >= 2 && app == null; k--) { // "google maps avoid tolls": the longest app name that fits
            String prefix = String.join(" ", java.util.Arrays.copyOfRange(w, 0, k));
            AppMatcher.App a = app(c, prefix);
            if (a != null && covers(a.label, prefix)) { app = a; note = String.join(" ", java.util.Arrays.copyOfRange(w, k, w.length)); }
        }
        if (app == null) app = app(c, appWords);
        if (app == null) return Result.say("Boss, I can't find the app " + appWords + ".");
        String n = AppNotes.clean(note);
        if (n.isEmpty()) return Result.say("Boss, I don't keep passwords, PINs or codes as notes.");
        try { AppNotes.save(c, AppNotes.add(AppNotes.all(c), app.packageName, app.label, n)); } catch (Exception e) { return Result.say("Boss, I couldn't save that note."); }
        return Result.say("Noted, Boss. In " + app.label + " I'll remember: " + n + ".");
    }

    private static String privacy(Context c) {
        String[] p = AgentPrivacy.privateApp(c);
        String ex = AgentPrivacy.names(AgentPrivacy.excluded(c));
        return "Boss, " + (p == null ? "private mode is off" : "private mode keeps screen jobs inside " + p[1]) + ". "
                + (ex.isEmpty() ? "No apps are excluded" : "Excluded from screen jobs: " + ex) + ". Money and password apps are always off limits. "
                + "Agent history is " + (AgentHistory.on(c) ? "on" : "off") + ", and step review is " + (AgentModes.reviewOn(c) ? "on." : "off.");
    }

    /** True when every word of what was said is in the app's name ("google maps" in "Google Maps"). Pure. */
    static boolean covers(String label, String said) {
        String l = " " + AppMatcher.norm(label) + " ";
        for (String x : AppMatcher.norm(said).split(" ")) if (x.isEmpty() || !l.contains(" " + x + " ")) return false;
        return true;
    }

    private static AppMatcher.App app(Context c, String words) {
        return words == null || words.trim().isEmpty() ? null : AppMatcher.match(words, WakeWordService.launcherApps(c));
    }

    private static boolean moneyApp(AppMatcher.App app) { return WhatsAppSender.blocked(app.packageName) || WhatsAppSender.payApp(app.packageName); }

    /** The prompt lines these features add to each step: the app's notes, the job's scratchpad, and the dry-run rule. */
    static String prompt(Context c, CharSequence pkg, List<String> notes, boolean dry) {
        String app = c == null || pkg == null ? "" : AppNotes.promptLine(AppNotes.all(c), pkg.toString());
        return app + AgentClip.promptLines(notes) + (dry ? AgentModes.PROMPT : "");
    }
}
