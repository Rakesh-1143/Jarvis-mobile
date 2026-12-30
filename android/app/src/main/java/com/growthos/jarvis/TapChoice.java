package com.growthos.jarvis;

import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * "Tap X" without guessing, the way Google Voice Access does it:
 *  - two or more X on screen (three "Like" buttons): numbers go on just those, "Which one, Boss? Say the number.";
 *  - no X at all: numbers go on everything, "I can't see X. Say a number, or say agent to let the AI try." The AI
 *    gets the job only when the owner says "agent" (it once claimed it had changed a reel when it hadn't).
 * One X, a place or an icon ("menu at the top left"), or an app Jarvis may not control: false, and CommandRunner
 * taps as before. The tap itself goes through {@link TapNumbers} (a send, pay, delete or call button asks first).
 */
final class TapChoice {
    private TapChoice() { }

    /** True when it took the command (numbers are up and Jarvis asked). Called by CommandRunner's TAP, not for the AI's own taps. */
    static boolean handle(WakeWordService s, String heard, String target) {
        WhatsAppSender svc = WhatsAppSender.service();
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
        String q = AppMatcher.norm(target == null ? "" : target);
        if (svc == null || root == null || q.isEmpty()) return false;
        String[] wp = ScreenControl.place(q);
        if (!wp[1].isEmpty() || ScreenControl.icon(wp[0]) != null || ScreenControl.textBox(wp[0])) return false; // WhatsAppSender.target knows these
        List<AccessibilityNodeInfo> found = matches(root, q);
        VoiceBus.Turn turn = new BusTurn(s, s.turn);
        if (found.size() >= 2) {
            if (!TapNumbers.pick(turn, found, "I see " + found.size() + " of those. Which one, Boss? Say the number.", null)) return false;
            s.remember(heard, found.size() + " things called '" + target + "' on screen: numbered them and asked which");
            return true;
        }
        if (!found.isEmpty() || WhatsAppSender.peek(target) != null) return false;
        boolean ai = ScreenAgent.ready(s);
        boolean said = heard != null && heard.toLowerCase(Locale.ROOT).matches(".*\\b(?:tap|click|press|touch|hit)\\b.*");
        String goal = said || heard == null ? "find and tap " + target : heard; // "go to my profile": the AI gets the words as said
        String ask = "Boss, I can't see " + target + ". Say a number" + (ai ? ", or say agent to let the AI try." : ".");
        if (!TapNumbers.pick(turn, null, ask, ai ? job -> { s.remember(heard, "agent asked to tap '" + target + "'"); ScreenAgent.start(job.isEmpty() ? goal : job, turn); s.ensureMic(); } : null)) return false;
        s.remember(heard, "nothing called '" + target + "' on screen: numbered everything and asked; screen: " + WhatsAppSender.describeScreen());
        return true;
    }

    /** The things "tap X" could mean, scored like WhatsAppSender.findLabel, in the best band only, one per tap target. */
    static List<AccessibilityNodeInfo> matches(AccessibilityNodeInfo root, String q) {
        List<AccessibilityNodeInfo> nodes = new ArrayList<>();
        List<Integer> scores = new ArrayList<>();
        collect(root, q, nodes, scores, 0);
        int[] sc = new int[nodes.size()];
        int[][] rects = new int[nodes.size()][];
        for (int i = 0; i < sc.length; i++) {
            sc[i] = scores.get(i);
            AccessibilityNodeInfo t = nodes.get(i);
            while (t != null && !t.isClickable()) t = t.getParent();
            Rect r = new Rect();
            (t != null ? t : nodes.get(i)).getBoundsInScreen(r);
            rects[i] = new int[]{r.left, r.top, r.right, r.bottom};
        }
        List<AccessibilityNodeInfo> out = new ArrayList<>();
        for (int i : ScreenNumberWords.choose(sc, rects)) out.add(nodes.get(i));
        return out;
    }

    private static void collect(AccessibilityNodeInfo n, String q, List<AccessibilityNodeInfo> nodes, List<Integer> scores, int depth) {
        if (n == null || depth > 40 || nodes.size() >= 200) return;
        if (n.isVisibleToUser() && !n.isPassword()) {
            String text = AppMatcher.norm(n.getText() == null ? "" : n.getText().toString());
            String desc = AppMatcher.norm(n.getContentDescription() == null ? "" : n.getContentDescription().toString());
            boolean tappable = n.isClickable() || n.getParent() != null && n.getParent().isClickable();
            int sc = Math.max(ScreenControl.labelScore(text, q, tappable, false), ScreenControl.labelScore(desc, q, tappable, false));
            if (sc > 0) { nodes.add(n); scores.add(sc); }
        }
        for (int i = 0; i < n.getChildCount(); i++) collect(n.getChild(i), q, nodes, scores, depth + 1);
    }
}
