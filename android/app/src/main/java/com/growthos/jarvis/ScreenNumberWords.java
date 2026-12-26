package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The words and sums behind numbers and the grid on screen, the way Google Voice Access works: "scroll down on 3",
 * "show grid", "tap 7", "swipe left on 7", "long press 7", "which one?" when "tap X" fits two things. Pure: no Android.
 * {@link TapNumbers} and {@link ScreenGrid} use it.
 */
final class ScreenNumberWords {
    private ScreenNumberWords() { }

    /** One spoken action on a number or a square: kind is "tap", "double", "hold", "swipe" or "scroll"; dir is up/down/left/right or "". */
    static final class Act {
        final String kind, dir;
        final int n;
        Act(String kind, String dir, int n) { this.kind = kind; this.dir = dir; this.n = n; }
        @Override public String toString() { return kind + (dir.isEmpty() ? "" : " " + dir) + " " + n; }
    }

    private static final String WORDS = "one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|twenty";
    private static final String N = "(\\d{1,2}|" + WORDS + ")";
    private static final String WHICH = "(?:(?:the\\s+)?(?:number|no|square|box|cell|area|list|item)\\s+)?";
    private static final String DIR = "(up|down|left|right)";
    private static final String AT = "\\s+(?:on|in|at|inside|from)\\s+";

    /** "7", "seven", "07": 1 to 99; 0 for anything else. */
    static int number(String w) {
        if (w == null || w.isEmpty()) return 0;
        if (Character.isDigit(w.charAt(0))) { int k = Integer.parseInt(w); return k >= 1 && k <= 99 ? k : 0; }
        String[] ws = WORDS.split("\\|");
        for (int i = 0; i < ws.length; i++) if (ws[i].equals(w)) return i + 1;
        return 0;
    }

    private static final Pattern ORDINAL = Pattern.compile("^(?:tap |click |open |press |choose |select |pick )?(?:on )?(?:the )?(first|second|third|fourth|fifth|sixth|seventh|eighth|ninth|tenth)(?: one)?$");
    private static final String ORDINALS = "first second third fourth fifth sixth seventh eighth ninth tenth";

    /** The answer to "Which one, Boss?": "2", "tap 2", "number two", "the second one". 0 when it is no number. */
    static int pick(String answer) {
        int k = AgentRules.tapNumber(answer);
        if (k > 0) return k;
        Matcher m = ORDINAL.matcher(AgentRules.clean(answer));
        if (!m.matches()) return 0;
        String[] w = ORDINALS.split(" ");
        for (int i = 0; i < w.length; i++) if (w[i].equals(m.group(1))) return i + 1;
        return 0;
    }

    private static final Pattern SCROLL_ON = Pattern.compile("^(scroll|go|move|swipe)\\s+" + DIR + AT + WHICH + N + "$");
    private static final Pattern SCROLL_N = Pattern.compile("^(scroll|swipe)\\s+(?:on\\s+)?" + WHICH + N + "\\s+" + DIR + "$");

    /**
     * "scroll down on 3", "scroll up in list two", "scroll 3 down": an Act of kind "scroll" with the way the list moves.
     * "swipe left on 3" (finger direction) is the list moving right, so it comes back as scroll right. Null otherwise.
     */
    static Act scrollOn(String heard) {
        String t = AgentRules.clean(heard);
        Matcher m = SCROLL_ON.matcher(t);
        String verb, dir, n;
        if (m.matches()) { verb = m.group(1); dir = m.group(2); n = m.group(3); }
        else {
            m = SCROLL_N.matcher(t);
            if (!m.matches()) return null;
            verb = m.group(1); n = m.group(2); dir = m.group(3);
        }
        int k = number(n);
        if (k == 0) return null;
        return new Act("scroll", verb.equals("swipe") ? opposite(dir) : dir, k);
    }

    /** True for a "swipe ... on 3" (as opposed to "scroll ... on 3"): taken only while numbers show. */
    static boolean isSwipe(String heard) { return AgentRules.clean(heard).startsWith("swipe"); }

    static String opposite(String dir) {
        switch (dir) {
            case "up": return "down";
            case "down": return "up";
            case "left": return "right";
            case "right": return "left";
            default: return dir;
        }
    }

    private static final Pattern G_TAP = Pattern.compile("^(?:(?:tap|click|press|touch|select|open|choose|hit)\\s+)?(?:on\\s+)?" + WHICH + N + "$");
    private static final Pattern G_DOUBLE = Pattern.compile("^(?:double tap|double click|double press|tap twice)\\s+(?:on\\s+)?" + WHICH + N + "$");
    private static final Pattern G_HOLD = Pattern.compile("^(?:long press|long tap|long click|press and hold|hold)\\s+(?:on\\s+)?" + WHICH + N + "$");
    private static final Pattern G_SWIPE = Pattern.compile("^swipe\\s+" + DIR + "(?:" + AT + "|\\s+)" + WHICH + N + "$");
    private static final Pattern G_SWIPE_N = Pattern.compile("^swipe\\s+(?:on\\s+)?" + WHICH + N + "\\s+" + DIR + "$");
    private static final Pattern G_SCROLL = Pattern.compile("^scroll\\s+" + DIR + AT + WHICH + N + "$");

    /**
     * What to do on the grid: "7" / "tap 7" (tap), "double tap 7", "long press 7" (hold), "swipe left on 7" (swipe, the
     * finger's way), "scroll down on 7" (a swipe up: the page moves down). Null when the words are none of these.
     */
    static Act gridAct(String heard) {
        String t = AgentRules.clean(heard);
        Matcher m;
        if ((m = G_TAP.matcher(t)).matches()) return act("tap", "", m.group(1));
        if ((m = G_DOUBLE.matcher(t)).matches()) return act("double", "", m.group(1));
        if ((m = G_HOLD.matcher(t)).matches()) return act("hold", "", m.group(1));
        if ((m = G_SWIPE.matcher(t)).matches()) return act("swipe", m.group(1), m.group(2));
        if ((m = G_SWIPE_N.matcher(t)).matches()) return act("swipe", m.group(2), m.group(1));
        if ((m = G_SCROLL.matcher(t)).matches()) return act("swipe", opposite(m.group(1)), m.group(2));
        return null;
    }

    private static Act act(String kind, String dir, String n) { int k = number(n); return k == 0 ? null : new Act(kind, dir, k); }

    /** "long press 7", "press and hold number 7" while numbers show: 7. 0 otherwise. */
    static int holdNumber(String heard) {
        Matcher m = G_HOLD.matcher(AgentRules.clean(heard));
        return m.matches() ? number(m.group(1)) : 0;
    }

    private static final Pattern SHOW_GRID = Pattern.compile("^(?:(?:show|display|put|give|open|turn on|start)\\s+(?:me\\s+)?(?:the\\s+|a\\s+)?grid(?:\\s+mode)?(?:\\s+on\\s+(?:the\\s+)?screen)?|grid(?:\\s+on|\\s+mode)?)$");
    private static final Pattern HIDE_GRID = Pattern.compile("^(?:(?:hide|remove|clear|close|turn off|stop|cancel)\\s+(?:the\\s+)?(?:grid|numbers?|labels)(?:\\s+mode)?|grid off|no grid)$");

    static boolean showGrid(String heard) { return SHOW_GRID.matcher(AgentRules.clean(heard)).matches(); }
    static boolean hideGrid(String heard) { return HIDE_GRID.matcher(AgentRules.clean(heard)).matches(); }

    private static final Pattern AGENT = Pattern.compile("^(?:(?:ok|okay|yes|yeah|haan|ha)\\s+)?agent(?:\\s+mode)?(?:\\s*[,:]?\\s+(.+))?$");
    private static final Pattern AI_TRY = Pattern.compile("^(?:(?:ok|okay|yes|yeah|haan|ha)\\s+)?(?:let\\s+(?:the\\s+)?(?:ai|agent)\\s+try(?:\\s+it)?|(?:use|ask|try)\\s+(?:the\\s+)?(?:ai|agent|gemini)|(?:the\\s+)?ai(?:\\s+try)?)(?:\\s+(?:please|boss|jarvis))?$");
    private static final Pattern FILLER = Pattern.compile("^(?:please|try|try it|do it|boss|jarvis|go ahead|you try|try please)$");

    /**
     * After "I can't see X. Say a number, or say agent": "agent" or "let the AI try" gives "" (do the job as said),
     * "agent open the reel menu" gives "open the reel menu". Null when the answer doesn't ask for the AI.
     */
    static String agent(String answer) {
        String t = AgentRules.clean(answer);
        Matcher m = AGENT.matcher(t);
        if (m.matches()) {
            String rest = m.group(1) == null ? "" : m.group(1).trim();
            return FILLER.matcher(rest).matches() ? "" : rest;
        }
        return AI_TRY.matcher(t).matches() ? "" : null;
    }

    // ---------- grid geometry ----------

    /** Square k (1 = top left, counted across then down) of a cols x rows grid over the box l,t,r,b: {left, top, right, bottom}, or null. */
    static int[] cell(int k, int cols, int rows, int l, int t, int r, int b) {
        if (cols <= 0 || rows <= 0 || k < 1 || k > cols * rows || r <= l || b <= t) return null;
        int row = (k - 1) / cols, col = (k - 1) % cols;
        long w = r - l, h = b - t;
        return new int[]{(int) (l + w * col / cols), (int) (t + h * row / rows), (int) (l + w * (col + 1) / cols), (int) (t + h * (row + 1) / rows)};
    }

    /** The middle of a square: {x, y}. */
    static int[] middle(int[] cell) { return new int[]{(cell[0] + cell[2]) / 2, (cell[1] + cell[3]) / 2}; }

    /**
     * A finger swipe that starts in the middle of the square and goes that way (finger direction): about a third of
     * the screen, kept inside the box l,t,r,b. {x1, y1, x2, y2}.
     */
    static int[] swipe(int[] cell, String dir, int l, int t, int r, int b) {
        int[] c = middle(cell);
        int dx = "left".equals(dir) ? -1 : "right".equals(dir) ? 1 : 0, dy = "up".equals(dir) ? -1 : "down".equals(dir) ? 1 : 0;
        int x = c[0] + dx * ((r - l) * 35 / 100), y = c[1] + dy * ((b - t) * 3 / 10);
        x = Math.max(l + 2, Math.min(r - 2, x));
        y = Math.max(t + 2, Math.min(b - 2, y));
        return new int[]{c[0], c[1], x, y};
    }

    // ---------- "tap X" with two or more X on screen ----------

    /** How good a label match is (ScreenControl.labelScore): 3 exact, 2 starts with, 1 a whole word inside, 0 only alike. */
    static int band(int score) { return score >= 100 ? 3 : score >= 80 ? 2 : score >= 60 ? 1 : 0; }

    /**
     * Which things on screen "tap X" could mean: those in the best band of scores (an exact "Like" beats "Liked by
     * Ravi"), one per tap target (rects are where each would be tapped: two texts in one row are one), the smaller one
     * when one target holds another, in reading order. scores[i] is 0 for no match. Indexes into the arrays.
     */
    static List<Integer> choose(int[] scores, int[][] rects) {
        List<Integer> out = new ArrayList<>();
        int top = 0;
        for (int sc : scores) top = Math.max(top, sc);
        if (top <= 0) return out;
        int best = band(top);
        List<Integer> in = new ArrayList<>();
        for (int i = 0; i < scores.length; i++) {
            int[] r = rects[i];
            if (scores[i] > 0 && band(scores[i]) == best && r != null && r[2] > r[0] && r[3] > r[1]) in.add(i);
        }
        in.sort((a, b) -> Long.compare(area(rects[a]), area(rects[b])));
        for (int i : in) {
            boolean dup = false;
            for (int k : out) if (holds(rects[i], rects[k])) { dup = true; break; }
            if (!dup) out.add(i);
        }
        out.sort((a, b) -> rects[a][1] != rects[b][1] ? Integer.compare(rects[a][1], rects[b][1]) : Integer.compare(rects[a][0], rects[b][0]));
        return out;
    }

    private static long area(int[] r) { return (long) (r[2] - r[0]) * (r[3] - r[1]); }

    /** True when box a holds box b (equal boxes too). */
    private static boolean holds(int[] a, int[] b) { return a[0] <= b[0] && a[1] <= b[1] && a[2] >= b[2] && a[3] >= b[3]; }
}
