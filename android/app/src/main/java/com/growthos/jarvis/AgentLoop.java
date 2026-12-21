package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONObject;

/**
 * Loop guard for screen jobs, like Skyfall's: a phone agent that is lost tends to repeat itself. Two patterns end the
 * job with a clear spoken reason instead of burning every step:
 *  - the same step (same action on the same element, same words) on the same screen three times;
 *  - bouncing between the same two screens (A, B, A, B, A), e.g. opening a page and going back to it over and over.
 * Screens are known by their fingerprint (ScreenSettle); 0 means unknown and is never counted. Plain Java, unit-tested.
 */
final class AgentLoop {
    static final int SAME_STEP = 3, BOUNCE = 5;
    private static final int KEEP = 12;

    private final Map<String, Integer> seen = new HashMap<>();
    private final List<Integer> screens = new ArrayList<>();

    /** Steps that move or change the screen; asking, noting and finishing are not looped on. */
    static boolean counts(String action) {
        switch (action == null ? "" : action) {
            case "tap": case "long_press": case "type": case "scroll": case "swipe": case "back": case "home":
            case "open_app": case "open_url": case "find": return true;
            default: return false;
        }
    }

    /** What makes two steps the same: the action, the element's words (or the spot), the text and the direction. */
    static String key(JSONObject o, String label) {
        if (o == null) return "";
        String action = o.optString("action", "").trim().toLowerCase(Locale.ROOT);
        String where = label == null ? "" : label.trim().toLowerCase(Locale.ROOT);
        if (where.isEmpty() && o.optInt("id", 0) > 0) where = "#" + o.optInt("id", 0);
        if (where.isEmpty() && o.has("x")) where = "@" + Math.round(o.optDouble("x", 0) / 5) + "," + Math.round(o.optDouble("y", 0) / 5); // within 5%
        return action + "|" + where + "|" + o.optString("text", "").trim().toLowerCase(Locale.ROOT) + "|"
                + o.optString("direction", "").trim().toLowerCase(Locale.ROOT);
    }

    /** Notes a step about to run on screen fp; returns the spoken reason to stop, or null to go on. */
    String see(int fp, JSONObject o, String label) { return see(fp, o, label, false); }

    /**
     * The same; planned = a step the AI planned ahead in "then" (AgentQueue). Those are not counted: they all carry the
     * fingerprint of the one look they were planned on, not of the screen they run on, so "scroll, then scroll, scroll"
     * or "back, then back, back" would read as the same step three times on one screen and stop a job that was fine.
     * (At most two run per look, and each stops when the step before it failed.)
     */
    String see(int fp, JSONObject o, String label, boolean planned) {
        if (planned) return null;
        String action = o == null ? "" : o.optString("action", "").trim().toLowerCase(Locale.ROOT);
        if (fp == 0 || !counts(action)) return null;
        if (screens.isEmpty() || screens.get(screens.size() - 1) != fp) { // the same screen twice in a row is one visit
            screens.add(fp);
            if (screens.size() > KEEP) screens.remove(0);
        }
        String k = fp + "|" + key(o, label);
        int n = seen.containsKey(k) ? seen.get(k) + 1 : 1;
        seen.put(k, n);
        if (n >= SAME_STEP) return sameStep(action, label);
        if (bouncing(screens)) return "Boss, I kept going back and forth between the same two screens, so I stopped. Please check the screen.";
        return null;
    }

    /** True when the last BOUNCE visits alternate between exactly two screens. */
    static boolean bouncing(List<Integer> visits) {
        int n = visits.size();
        if (n < BOUNCE) return false;
        int a = visits.get(n - 1), b = visits.get(n - 2);
        if (a == b) return false;
        for (int i = 0; i < BOUNCE; i++) if (visits.get(n - 1 - i) != (i % 2 == 0 ? a : b)) return false;
        return true;
    }

    static String sameStep(String action, String label) {
        String l = label == null ? "" : label.trim();
        if (l.length() > 40) l = l.substring(0, 40);
        String what = action.replace('_', ' ') + (l.isEmpty() ? "" : " " + l);
        return "Boss, I did the same step three times on this screen (" + what + ") and it didn't get me anywhere, so I stopped. Please check the screen.";
    }
}
