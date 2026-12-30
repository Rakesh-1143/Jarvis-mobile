package com.growthos.jarvis;

import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.Locale;
import org.json.JSONObject;

/**
 * "Target not on screen", like Skyfall's scroll-to-find: when the element the AI wants isn't visible, Jarvis scrolls the
 * main list (a few times at most) and looks again after each scroll, instead of one AI round trip per scroll or giving
 * up. When the list can't move the way asked (already at its end, as after scrolling to the bottom earlier), it turns
 * round once and looks the other way, instead of an AI round trip only to hear "try up". It only scrolls and points: the tap itself comes on the next step, with every usual check (StepCheck, "Shall I?").
 * Never in money or password apps (no control root there, and WhatsAppSender.scroll refuses).
 */
final class AgentFind {
    /** Scrolls per direction. A scroll and a look take well under a second; an AI round trip to say "go on" takes longer. */
    static final int MAX_SCROLLS = 6;
    static final int FOUND = 0, SCROLL = 1, END = 2, GIVE_UP = 3;
    static final String PROMPT = "- find: text = the words of a button or item that is not on this screen (direction = down|up, default down); "
            + "Jarvis scrolls the main list up to " + MAX_SCROLLS + " times until it shows (the other way if the list is already at its end), then you look again. Use it instead of scrolling one step at a time.\n";

    private static Handler handler;

    private AgentFind() { }

    /** What to do after a look: tries = scrolls so far; fpBefore/fpNow = the screen before and after the last scroll. */
    static int decide(boolean found, int tries, int fpBefore, int fpNow) { return decide(found, tries, fpBefore, fpNow, MAX_SCROLLS); }

    /** The same with this many scrolls allowed (more on the way back, which passes over what was already seen). */
    static int decide(boolean found, int tries, int fpBefore, int fpNow, int limit) {
        if (found) return FOUND;
        if (tries > 0 && fpBefore != 0 && fpBefore == fpNow) return END; // the list didn't move: its end
        if (tries >= limit) return GIVE_UP;
        return SCROLL;
    }

    /**
     * Scrolls allowed on the way back after turning round: twice the way there, enough for a list of 80 rows that was at its end
     * already. It was three times as many, and in a long list (WhatsApp's chats) that looked like the phone scrolling by itself.
     */
    static final int BACK_SCROLLS = 2 * MAX_SCROLLS;
    static final String TOUCHED = "Okay Boss, you touched the screen, so I stopped.";

    /**
     * At the list's end with nothing found: whether to turn round. Only once, and only when the asked way was mostly
     * used up against the end (at most 2 scrolls that moved), so a long trip down isn't undone for a miss.
     */
    static boolean turnRound(int outcome, boolean turned, int tries) { return outcome == END && !turned && tries <= 3; }

    /**
     * Scrolls allowed after turning round to look dir. Up: the list's bottom was reached, so the way back is bounded by
     * what lies above. Down: only the top was reached, and the way down may be an endless feed (YouTube, Instagram), so
     * it gets the usual few scrolls, not the long way back.
     */
    static int backLimit(String dir, int done) { return "down".equals(dir) ? MAX_SCROLLS : BACK_SCROLLS + done; }

    static String other(String dir) { return "up".equals(dir) ? "down" : "up"; }

    /**
     * Before the first scroll: the list says it can't move the asked way but can the other (Android lists only the
     * scroll actions a list can do now), so turn round at once instead of a swipe that moves nothing and a wait.
     */
    static boolean stuck(String dir, boolean canForward, boolean canBackward) {
        return "up".equals(dir) ? !canBackward && canForward : !canForward && canBackward;
    }

    private static boolean stuck(AccessibilityNodeInfo root, String dir) {
        AccessibilityNodeInfo list = WhatsAppSender.biggestScrollable(root, 0);
        if (list == null) return false;
        java.util.List<AccessibilityNodeInfo.AccessibilityAction> a = list.getActionList();
        return stuck(dir, a.contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD), a.contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD));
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
     * Both are normalized (AppMatcher.norm: lower case, words split by spaces). Numbers compare by value ("9 05" is
     * "09 05"), a price may be written with or without its separators ("1299" is "1 299", "1 29 999"), a label's
     * number word counts ("item one" for "item 1"), and a one-letter suffix is part of the number ("row 6" is not
     * "row 6a"; "6 am", "1st" and "6am" still count as 6).
     */
    static boolean numbersAgree(String label, String query) {
        if (query == null || label == null) return true;
        java.util.List<String> raw = new java.util.ArrayList<>(), joined = new java.util.ArrayList<>();
        numbers(query, raw, joined);
        if (raw.isEmpty()) return true;
        java.util.List<String> lr = new java.util.ArrayList<>(), lj = new java.util.ArrayList<>();
        numbers(label, lr, lj);
        java.util.Set<String> have = new java.util.HashSet<>(lr);
        have.addAll(lj);
        for (String w : label.split(" ")) { int v = WORDS.indexOf(w); if (v >= 0) have.add(String.valueOf(v)); }
        // A unit letter on the label's number is not another item: "1.5x" speed, "1080p", "10k" still have 1.5, 1080, 10
        // ("row 6a" keeps its letter: a, b, c... name a different row).
        for (String v : new java.util.ArrayList<>(have)) if (v.matches("[0-9]+[xpkmgshdw]")) have.add(v.substring(0, v.length() - 1));
        return have.containsAll(raw) || (!joined.isEmpty() && have.containsAll(joined));
    }

    private static final java.util.regex.Pattern DIGITS = java.util.regex.Pattern.compile("(?<![0-9])([0-9]+)([a-z]*)");
    private static final java.util.List<String> WORDS = java.util.Arrays.asList("zero", "one", "two", "three", "four", "five", "six",
            "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen", "twenty");

    /**
     * The numbers in normalized text: raw gets each one (by value, with a one-letter suffix kept), joined the same list
     * with a written-out price or count put back together ("1 299" and "1 29 999" are one number each).
     */
    static void numbers(String text, java.util.List<String> raw, java.util.List<String> joined) {
        java.util.regex.Matcher m = DIGITS.matcher(text);
        java.util.List<String> digits = new java.util.ArrayList<>();
        java.util.List<Integer> starts = new java.util.ArrayList<>(), ends = new java.util.ArrayList<>();
        java.util.List<Boolean> plain = new java.util.ArrayList<>();
        while (m.find()) {
            String d = m.group(1), suffix = m.group(2);
            String v = d.replaceFirst("^0+(?=[0-9])", "") + (suffix.length() == 1 ? suffix : "");
            raw.add(v);
            digits.add(d); starts.add(m.start()); ends.add(m.end()); plain.add(suffix.isEmpty());
        }
        boolean any = false;
        for (int i = 0; i < digits.size(); ) {
            int j = i; // a run: "1 29 999" (1 to 3 digits, then groups of 2 or 3 split by one space, the last of 3)
            while (j + 1 < digits.size() && plain.get(j) && starts.get(j + 1) == ends.get(j) + 1 && text.charAt(ends.get(j)) == ' '
                    && digits.get(i).length() <= 3 && (digits.get(j + 1).length() == 3 || digits.get(j + 1).length() == 2)) j++;
            while (j > i && digits.get(j).length() != 3) j--;
            if (j > i) {
                StringBuilder b = new StringBuilder();
                for (int k = i; k <= j; k++) b.append(digits.get(k));
                String last = raw.get(j);
                joined.add(b.toString().replaceFirst("^0+(?=[0-9])", "") + (last.matches(".*[a-z]") ? last.substring(last.length() - 1) : ""));
                any = true;
                i = j + 1;
            } else { joined.add(raw.get(i)); i++; }
        }
        if (!any) joined.clear();
    }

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
        look(w, direction(dir), 0, 0, false, 0, TouchWatch.start(), h);
    }

    /** done = scrolls before turning round (counted in the note); turned = already looking the other way; watch = {@link TouchWatch}'s number. */
    private static void look(String w, String dir, int tries, int fpBefore, boolean turned, int done, int watch, AgentMore.Host h) {
        if (!h.alive()) { TouchWatch.stop(watch); return; }
        if (TouchWatch.touched()) { TouchWatch.stop(watch); h.finish(TOUCHED); return; } // the owner takes over
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
        if (root == null) { end(watch, "find: I don't control this screen", h); return; }
        h.working();
        AgentScreen.Snapshot s = AgentScreen.snapshot(root);
        int i = s.find(w);
        int fp = ScreenSettle.fingerprint(root);
        int d = decide(i >= 0, tries, fpBefore, fp, turned ? backLimit(dir, done) : MAX_SCROLLS);
        if (d == FOUND) {
            AgentMark.show(s.nodes.get(i), 1200);
            end(watch, note(FOUND, w, s.labels.get(i), done + tries), h);
            return;
        }
        if (d == SCROLL && tries == 0 && !turned && stuck(root, dir)) d = END; // already at the end: no wasted swipe
        if (turnRound(d, turned, tries)) { look(w, other(dir), 0, 0, true, done + tries, watch, h); return; }
        if (d != SCROLL) { end(watch, note(d, w, "", done + tries) + (turned ? "; the list was already at its end going " + other(dir) + ", so I looked " + dir + " too" : ""), h); return; }
        if (!ScreenGestures.scrollNode(null, dir)) { end(watch, "Could not scroll to look for \"" + w + "\" (failed); try another way", h); return; }
        ScreenSettle.then(main(), 1000, fp, after -> look(w, dir, tries + 1, fp, turned, done, watch, h));
    }

    private static void end(int watch, String note, AgentMore.Host h) {
        TouchWatch.stop(watch);
        h.log(note);
        h.later(0);
    }

    private static synchronized Handler main() {
        if (handler == null) handler = new Handler(Looper.getMainLooper());
        return handler;
    }
}
