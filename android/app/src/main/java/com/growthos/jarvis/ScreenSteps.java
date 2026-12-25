package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a spoken screen task into simple steps, for example
 * "open youtube then scroll down and tap the first video" or "agent: add milk to my cart".
 * Pure Java (no Android), unit-tested in ScreenStepsTest.
 */
public final class ScreenSteps {
    private ScreenSteps() { }

    public enum Kind { OPEN, TAP, TYPE, SEARCH, SCROLL_DOWN, SCROLL_UP, BACK, HOME, WAIT, READ }

    public static final class Step {
        public final Kind kind;
        public final String arg;
        Step(Kind kind, String arg) { this.kind = kind; this.arg = arg == null ? "" : arg; }
        @Override public String toString() { return arg.isEmpty() ? kind.name() : kind.name() + ":" + arg; }
    }

    private static final Pattern POLITE = Pattern.compile("^(?:(?:hey\\s+)?(?:jarvis|kalki)\\s*,?\\s+)?(?:(?:please|pls|can you|could you|now|ok|okay|boss|just)\\s+)*");
    /** "then" as speech-to-text often writes it: "than", "den", "and than", "after that"... */
    private static final Pattern SPLIT = Pattern.compile("\\s*,?\\s+(?:and then|and than|and den|then|than|den|thenn|after that|and after that|afterwards|next|and)\\s+|\\s*[,;]\\s*");
    /** "open youtube scroll down" (no "then" heard): the open part ends where a screen verb starts. */
    private static final Pattern OPEN_RUN_ON = Pattern.compile("^((?:open|launch|start)\\s+.+?)\\s+((?:scroll|swipe|tap|click|press|go back|go home)\\b.*)$");
    private static final Pattern STEP_VERB = Pattern.compile("^(?:open|launch|start|go|tap|click|press|touch|hit|select|type|enter|write|search|find|look|scroll|swipe|back|home|wait|read|what)\\b.*");

    /** Steps whose words can hold "and" ("type salt and pepper", "search tom and jerry"). */
    private static final Pattern FREE_TEXT = Pattern.compile("^(?:type|enter|write|search|find|look)\\b.*");

    private static final Pattern OPEN = Pattern.compile("^(?:open|launch|start)\\s+(?:the\\s+)?(.+?)(?:\\s+(?:app|application))?$");
    private static final Pattern TAP = Pattern.compile("^(?:tap|click|press|touch|hit|select)\\s+(?:on\\s+)?(?:the\\s+)?(.+?)(?:\\s+(?:button|icon|option|tab|link))?$");
    private static final Pattern TYPE = Pattern.compile("^(?:type|enter|write)\\s+(.+)$");
    private static final Pattern SEARCH = Pattern.compile("^(?:search|find|look)\\s+(?:for\\s+)?(.+)$");
    private static final Pattern SCROLL = Pattern.compile("^(?:scroll|swipe|go)\\s*(down|up|more|further|below|above)?(?:\\s+(?:more|again|a bit|little|please|the page|the list))*$");
    private static final Pattern BACK = Pattern.compile("^(?:go\\s+)?back$");
    private static final Pattern HOME = Pattern.compile("^(?:go\\s+(?:to\\s+)?)?(?:the\\s+)?home(?:\\s+screen)?$");
    private static final Pattern WAIT = Pattern.compile("^wait(?:\\s+(?:a\\s+)?(?:second|sec|bit|moment))?$");
    private static final Pattern READ = Pattern.compile("^(?:read|read out)\\s+(?:the\\s+|this\\s+)?screen$|^what(?:'s|s| is)\\s+on\\s+(?:the\\s+|my\\s+)?screen$");

    /** "agent ...", "screen agent ...", "do this for me ...", "automate ...": a free task for the AI agent. */
    private static final Pattern GOAL = Pattern.compile("^(?:screen\\s+agent|agent|automate|on\\s+(?:the\\s+|my\\s+)?screen|do\\s+(?:it|this|that)\\s+for\\s+me)\\s*[,:]?\\s+(.{3,})$");
    private static final Pattern STOP = Pattern.compile("^(?:stop|cancel|stop it|stop now|stop agent|stop that|enough|leave it|abort)(?:\\s+(?:please|boss|jarvis|kalki))?$");

    /**
     * Words on a button that do something that can't be undone (send, delete, buy...).
     * Jarvis asks "Tap X, Boss?" and waits for yes before tapping one of these.
     */
    private static final Pattern RISKY = Pattern.compile("(?i).*\\b(send|sent|delete|remove|erase|clear|discard|buy|pay|payment|purchase|order|checkout|check out|book|confirm|transfer|subscribe|unsubscribe|uninstall|install|post|share|publish|tweet|reply|sign out|log ?out|reset|format|block|report|accept|call|dial|submit|place|proceed|donate|upgrade|cancel order|archive|forward)\\b.*");

    static String clean(String text) {
        String t = text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("[.!?]+$", "").replaceAll("\\s+", " ").trim();
        return POLITE.matcher(t).replaceFirst("").trim();
    }

    /** The task after "agent ...", or null. */
    public static String goal(String text) {
        Matcher m = GOAL.matcher(clean(text));
        return m.matches() ? m.group(1).trim() : null;
    }

    public static boolean isStop(String text) { return STOP.matcher(clean(text)).matches(); }

    public static boolean risky(String label) { return label != null && (RISKY.matcher(label).matches() || RiskWords.in(label)); }

    /** True when the words hold two or more parts joined by "and", "then", commas... */
    public static boolean looksMulti(String text) { return pieces(clean(text)).size() >= 2; }

    /** The steps, or null if some part is not a simple screen step (then the AI agent may plan it). */
    public static List<Step> parse(String text) {
        List<String> parts = pieces(clean(text));
        if (parts.isEmpty()) return null;
        List<Step> out = new ArrayList<>();
        for (String p : parts) {
            Step s = one(p);
            if (s == null) return null;
            out.add(s);
        }
        return out;
    }

    /** Splits on "and" / "then" / commas, but keeps "type salt and pepper" as one part. */
    static List<String> pieces(String t) {
        if (t.isEmpty()) return Collections.emptyList();
        List<String> out = new ArrayList<>();
        Matcher m = SPLIT.matcher(t);
        int start = 0;
        String join = " ";
        while (true) {
            boolean found = m.find();
            String piece = t.substring(start, found ? m.start() : t.length()).trim();
            Matcher run;
            while (!piece.isEmpty() && (run = OPEN_RUN_ON.matcher(piece)).matches()) {
                out.add(run.group(1).trim());
                piece = run.group(2).trim();
            }
            if (!piece.isEmpty()) {
                // Not a new action: part of the previous one ("type salt and pepper").
                if (!out.isEmpty() && !STEP_VERB.matcher(piece).matches() && FREE_TEXT.matcher(out.get(out.size() - 1)).matches()) out.set(out.size() - 1, out.get(out.size() - 1) + join + piece);
                else out.add(piece);
            }
            if (!found) break;
            join = t.substring(m.start(), m.end());
            start = m.end();
        }
        return out;
    }

    static Step one(String p) {
        Matcher m;
        if (READ.matcher(p).matches()) return new Step(Kind.READ, null);
        if (BACK.matcher(p).matches()) return new Step(Kind.BACK, null);
        if (HOME.matcher(p).matches()) return new Step(Kind.HOME, null);
        if (WAIT.matcher(p).matches()) return new Step(Kind.WAIT, null);
        if ((m = SCROLL.matcher(p)).matches()) {
            String d = m.group(1);
            return new Step("up".equals(d) || "above".equals(d) ? Kind.SCROLL_UP : Kind.SCROLL_DOWN, null);
        }
        if ((m = OPEN.matcher(p)).matches()) return new Step(Kind.OPEN, m.group(1).trim());
        if ((m = TAP.matcher(p)).matches()) return new Step(Kind.TAP, m.group(1).trim());
        if ((m = TYPE.matcher(p)).matches()) return new Step(Kind.TYPE, m.group(1).trim());
        if ((m = SEARCH.matcher(p)).matches()) return new Step(Kind.SEARCH, m.group(1).trim());
        return null;
    }
}
