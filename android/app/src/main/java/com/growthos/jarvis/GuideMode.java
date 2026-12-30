package com.growthos.jarvis;

import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONObject;

/**
 * Guide mode, like Skyfall's: "Hey Jarvis, show me how to turn on dark mode". The screen agent works out each step as
 * usual, but never does it: it draws a labelled box around the element, says what to do ("Tap Display"), and waits for
 * the owner to do it. When the screen changes and settles, it looks again and shows the next step, until the goal is
 * reached. Jarvis taps, types and swipes nothing in this mode, so no step needs a "yes".
 */
final class GuideMode {
    private GuideMode() { }

    static final long WAIT_MS = 90_000L, POLL_MS = 400L, QUIET_MS = 1200L, TYPE_QUIET_MS = 3000L, REDRAW_MS = 3500L;
    static final String TIMEOUT = "Boss, I'll stop guiding here. Say show me how again whenever you like.";
    static final String PROMPT = "Guide mode: the owner wants to learn, so they do every step themselves while you point. Reply with the next step "
            + "as usual (its id, or x and y), and in say give ONE short spoken instruction, like \"Tap Display, near the top\". "
            + "You never tap; a step counts only when the screen changes. Use done when the goal is on screen.\n";

    private static final Pattern GUIDE = Pattern.compile("^(?:guide me|walk me through|show me how|teach me how|teach me|help me learn how)"
            + "(?:\\s+(?:to|how to|through|for|on how to))?\\s+(.{3,120})$"
            + "|^(?:mujhe\\s+)?(.{3,120}?)\\s+(?:kaise karte hain|kaise karu|kaise karun|kaise kare)\\s+(?:sikhao|dikhao|batao)$");

    /** "Show me how to cook rice", "teach me Spanish": nothing to point at on the phone. */
    private static final Pattern OFF_PHONE = Pattern.compile("\\b(?:cook|bake|boil|fry|roast|grill|steam|knit|sew|draw|paint|dance|swim|drive|sing|meditate|exercise|lose weight|gain weight|sleep better|tie an?|play (?:chess|cricket|football|guitar|piano|cards|carrom|badminton|tennis)"
            + "|(?:make|prepare) (?:an? |some |the |good )?(?:tea|coffee|rice|biryani|dosa|idli|chapati|roti|curry|dal|sambar|cake|omelette|omelet|pasta|pizza|noodles|maggi|paneer|chicken|egg|eggs|juice|lassi|soup|salad|bread|paper))\\b"
            + "|\\bteach me (?:about |some |a little |basic )?(?:english|hindi|telugu|tamil|spanish|french|german|japanese|korean|chinese|arabic|urdu|sanskrit|maths?|mathematics|physics|chemistry|biology|science|history|geography|economics|grammar|coding|programming|python|java|yoga|algebra|\\w+ology)\\b");
    private static final Pattern LONG_NUMBER = Pattern.compile("\\d[\\d -]{3,}\\d");

    /** "show me how to turn on dark mode", "guide me to the wifi settings": the goal to guide, or null. */
    static String goal(String heard) {
        Matcher m = GUIDE.matcher(AgentRules.clean(heard));
        if (!m.matches()) return null;
        String g = (m.group(1) != null ? m.group(1) : m.group(2)).trim();
        return g.matches("(?:it|this|that|me|here)") || OFF_PHONE.matcher(heard.toLowerCase(Locale.ROOT)).find() ? null : g;
    }

    /** The steps the owner does themselves in guide mode; ask, show, wait, done and fail run as usual. */
    static boolean ownerDoes(String action) {
        return action != null && action.matches("tap|long_press|type|scroll|find|swipe|back|home|open_app|open_url|paste"); // find scrolls too
    }

    /** What Jarvis says for a step: the AI's own words when it gave some, otherwise one built from the step. */
    static String instruction(String action, String label, String text, String direction, String say) {
        if ("type".equals(action) && AgentRules.looksSecret(text)) return "Type it in the box yourself."; // codes are never spoken
        String s = say == null || LONG_NUMBER.matcher(say).find() ? "" : say.replaceAll("\\s+", " ").trim();
        if (!s.isEmpty()) return s.length() > 160 ? s.substring(0, 160).trim() : s;
        String l = label == null || label.trim().isEmpty() ? "the highlighted spot" : label.trim();
        if (l.length() > 40) l = l.substring(0, 40).trim();
        String a = action == null ? "" : action.toLowerCase(Locale.ROOT);
        switch (a) {
            case "tap": return "Tap " + l + ".";
            case "long_press": return "Press and hold " + l + ".";
            case "type": return text == null || text.trim().isEmpty() || LONG_NUMBER.matcher(text).find() ? "Type it in the box yourself." : "Tap the box and type " + text.trim() + ".";
            case "scroll": return "Scroll " + (direction != null && direction.matches("up|left|right") ? direction : "down") + ".";
            case "find": return "Scroll " + ("up".equals(direction) ? "up" : "down") + (text == null || text.trim().isEmpty() ? "" : " until you see " + AgentFind.words(text)) + ".";
            case "swipe": return "Swipe as shown.";
            case "back": return "Press back.";
            case "home": return "Go to the home screen.";
            case "open_app": return "Open " + (text == null || text.trim().isEmpty() ? "the app" : text.trim()) + ".";
            case "open_url": return "Open the link in your browser.";
            default: return "Do the highlighted step.";
        }
    }

    /** A finger-sized box around a spot given in percent of the screen (for a step with no element). */
    static int[] spot(double xPct, double yPct, int width, int height, int half) { // {left, top, right, bottom}; plain ints so it is testable off-device
        if (!(xPct > 0 && xPct < 100 && yPct > 0 && yPct < 100)) return null;
        int x = (int) Math.round(width * xPct / 100.0), y = (int) Math.round(height * yPct / 100.0);
        return new int[] {Math.max(0, x - half), Math.max(0, y - half), Math.min(width, x + half), Math.min(height, y + half)};
    }

    /**
     * True when the owner seems to have done the step: the screen changed since it was shown, and then stayed the same
     * for quietMs (typing changes it at every letter, so it waits longer then).
     */
    static boolean settledAfterChange(int before, int now, int last, long quietFor, long quietMs) {
        return now != before && now == last && quietFor >= quietMs;
    }

    // ---------- one guided step ----------

    /** Boxes the element (or the spot), says what to do, and looks again once the owner has done it. Taps nothing. */
    static void step(AgentMore.Host host, AccessibilityNodeInfo node, String label, JSONObject o, String say) {
        String action = o.optString("action", "").trim().toLowerCase(Locale.ROOT);
        Rect box = null;
        if (node != null) { box = new Rect(); node.getBoundsInScreen(box); }
        WhatsAppSender s = WhatsAppSender.service();
        if ((box == null || box.isEmpty()) && s != null) {
            int[] wh = ScreenGestures.screenSize(s);
            int[] b = spot(o.optDouble("x", 0), o.optDouble("y", 0), wh[0], wh[1], Math.max(24, wh[0] / 14));
            box = b == null ? null : new Rect(b[0], b[1], b[2], b[3]);
        }
        String line = instruction(action, label, o.optString("text", ""), o.optString("direction", ""), say);
        host.log("Showed the owner the next step (they do it themselves): " + line);
        final Rect at = box;
        final String tag = label == null || label.isEmpty() ? line : label;
        host.sayThen(line, () -> { if (host.alive()) waitForOwner(host, at, tag, action.equals("type")); });
    }

    // ---------- waiting for the owner ----------

    private static Handler main;

    private static Handler main() {
        if (main == null) main = new Handler(Looper.getMainLooper());
        return main;
    }

    /** Keeps the box on screen and waits until the owner has done the step; then host.next(), or stops after WAIT_MS. */
    static void waitForOwner(AgentMore.Host host, Rect box, String label, boolean typing) {
        int before = ScreenSettle.fingerprint(WhatsAppSender.controlRoot());
        long start = SystemClock.elapsedRealtime();
        if (box != null) ScreenInk.show(box, label);
        poll(host, box, label, before, before, start, start, start, typing ? TYPE_QUIET_MS : QUIET_MS);
    }

    private static void poll(AgentMore.Host host, Rect box, String label, int before, int last, long start, long lastChange, long drawn, long quietMs) {
        main().postDelayed(() -> {
            if (!host.alive()) { ScreenInk.clear(); return; }
            if (WhatsAppSender.controlRoot() == null) { ScreenInk.clear(); host.finish("Boss, I can't see this app, so I stopped guiding."); return; }
            long now = SystemClock.elapsedRealtime();
            int fp = ScreenSettle.fingerprint(WhatsAppSender.controlRoot());
            long changedAt = fp != last ? now : lastChange;
            if (settledAfterChange(before, fp, last, now - changedAt, quietMs)) { ScreenInk.clear(); host.later(300); return; }
            if (now - start > WAIT_MS) { ScreenInk.clear(); host.finish(TIMEOUT); return; }
            host.working();
            long d = drawn;
            if (fp == before && box != null && now - drawn > REDRAW_MS) { ScreenInk.show(box, label); d = now; } // keep pointing until they act
            poll(host, box, label, before, fp, start, changedAt, d, quietMs);
        }, POLL_MS);
    }
}
