package com.growthos.jarvis;

import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.Locale;
import org.json.JSONObject;

/**
 * "Target not on screen", like Skyfall's scroll-to-find: when the element the AI wants isn't visible, Jarvis scrolls the
 * main list (a few times at most) and looks again after each scroll, instead of one AI round trip per scroll or giving
 * up. It only scrolls and points: the tap itself comes on the next step, with every usual check (StepCheck, "Shall I?").
 * Never in money or password apps (no control root there, and WhatsAppSender.scroll refuses).
 */
final class AgentFind {
    static final int MAX_SCROLLS = 4;
    static final int FOUND = 0, SCROLL = 1, END = 2, GIVE_UP = 3;
    static final String PROMPT = "- find: text = the words of a button or item that is not on this screen (direction = down|up, default down); "
            + "Jarvis scrolls the main list up to " + MAX_SCROLLS + " times until it shows, then you look again. Use it instead of scrolling one step at a time.\n";

    private static Handler handler;

    private AgentFind() { }

    /** What to do after a look: tries = scrolls so far; fpBefore/fpNow = the screen before and after the last scroll. */
    static int decide(boolean found, int tries, int fpBefore, int fpNow) {
        if (found) return FOUND;
        if (tries > 0 && fpBefore != 0 && fpBefore == fpNow) return END; // the list didn't move: its end
        if (tries >= MAX_SCROLLS) return GIVE_UP;
        return SCROLL;
    }

    /** The scroll direction asked for: up or down (the default). */
    static String direction(String d) { return "up".equals(d == null ? "" : d.trim().toLowerCase(Locale.ROOT)) ? "up" : "down"; }

    /** The words to look for, trimmed and kept short; empty when the AI gave none. */
    static String words(String text) {
        String t = text == null ? "" : text.trim().replaceAll("\\s+", " ");
        return t.length() > 60 ? t.substring(0, 60) : t;
    }

    /**
     * Every number in the words looked for is a whole number in the label too. Without it "Chat row 60" matched
     * "Chat row 6" (close spelling), so find stopped at row 6 as "already on this screen", and "item 1" took "item 12".
     * Both are normalized (AppMatcher.norm: lower case, words split by spaces).
     */
    static boolean numbersAgree(String label, String query) {
        if (query == null || label == null) return true;
        java.util.regex.Matcher m = DIGITS.matcher(query);
        while (m.find()) if (!java.util.regex.Pattern.compile("(?<![0-9])" + m.group() + "(?![0-9])").matcher(label).find()) return false;
        return true;
    }

    private static final java.util.regex.Pattern DIGITS = java.util.regex.Pattern.compile("[0-9]+");

    /** The note for the next step once the search ends. */
    static String note(int outcome, String words, String label, int scrolls) {
        String times = scrolls == 1 ? "once" : scrolls + " times";
        switch (outcome) {
            case FOUND: return scrolls == 0 ? "\"" + label + "\" is already on this screen; use it"
                    : "Scrolled " + times + " and found \"" + label + "\"; it is on screen now";
            case END: return "Scrolled " + times + " looking for \"" + words + "\" and reached the end of the list (not found); try another way";
            default: return "Scrolled " + times + " looking for \"" + words + "\" (not found); try another way";
        }
    }

    // ---------- on the phone ----------

    /** Runs a find step from the AI's reply. */
    static void run(JSONObject o, AgentMore.Host h) { run(o.optString("text", ""), o.optString("direction", ""), h); }

    static void run(String text, String dir, AgentMore.Host h) {
        String w = words(text);
        if (w.isEmpty()) { h.log("find: no words given"); h.later(200); return; }
        look(w, direction(dir), 0, 0, h);
    }

    private static void look(String w, String dir, int tries, int fpBefore, AgentMore.Host h) {
        if (!h.alive()) return;
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
        if (root == null) { h.log("find: I don't control this screen"); h.later(0); return; }
        h.working();
        AgentScreen.Snapshot s = AgentScreen.snapshot(root);
        int i = s.find(w);
        int fp = ScreenSettle.fingerprint(root);
        int d = decide(i >= 0, tries, fpBefore, fp);
        if (d == FOUND) {
            AgentMark.show(s.nodes.get(i), 1200);
            h.log(note(FOUND, w, s.labels.get(i), tries));
            h.later(0);
            return;
        }
        if (d != SCROLL) { h.log(note(d, w, "", tries)); h.later(0); return; }
        if (!ScreenGestures.scrollNode(null, dir)) { h.log("Could not scroll to look for \"" + w + "\" (failed); try another way"); h.later(0); return; }
        ScreenSettle.then(main(), 1000, fp, after -> look(w, dir, tries + 1, fp, h));
    }

    private static synchronized Handler main() {
        if (handler == null) handler = new Handler(Looper.getMainLooper());
        return handler;
    }
}
