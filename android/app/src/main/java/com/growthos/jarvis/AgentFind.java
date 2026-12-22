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
