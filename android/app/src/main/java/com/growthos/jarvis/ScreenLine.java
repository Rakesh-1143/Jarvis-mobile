package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * How one screen element is written for the screen agent (AgentScreen), kept free of Android so it can be tested.
 * A line reads like: [4] switch on "Wi-Fi" (can scroll down, item 2 of 9) @(88%,31%). The richer the line, the more
 * often the AI picks the right element from the text alone, without a screenshot.
 */
final class ScreenLine {
    static final int MAX_LABEL = 80, MAX_NEAR = 40;

    private ScreenLine() { }

    /** A checkable element's kind by its Android class: "switch on", "checkbox checked", "radio button selected". */
    static String toggleKind(String cls, boolean checked) {
        String c = cls == null ? "" : cls.toLowerCase(Locale.ROOT);
        if (c.contains("checkbox") || c.endsWith("checkedtextview")) return "checkbox " + (checked ? "checked" : "unchecked");
        if (c.contains("radiobutton")) return "radio button " + (checked ? "selected" : "not selected");
        if (c.contains("chip")) return "chip " + (checked ? "selected" : "not selected");
        return "switch " + (checked ? "on" : "off");
    }

    /** A tab in a tab bar (TabLayout, TabWidget, BottomNavigation item) by its own or its parent's class. */
    static boolean isTab(String cls, String parentCls) {
        String c = cls == null ? "" : cls.toLowerCase(Locale.ROOT), p = parentCls == null ? "" : parentCls.toLowerCase(Locale.ROOT);
        return c.endsWith("tabview") || c.endsWith("$tab") || p.contains("tablayout") || p.contains("tabwidget")
                || c.contains("bottomnavigationitemview") || c.contains("navigationbaritemview");
    }

    /** A slider's or progress bar's value. type is Android's RangeInfo type: 0 whole numbers, 1 decimals, 2 percent. */
    static String rangeValue(int type, float min, float max, float cur) {
        if (type == 2) return Math.round(cur) + "%";
        if (min == 0f && max == 1f) return Math.round(cur * 100) + "%";
        if (max <= min) return num(cur);
        if (min == 0f) return num(cur) + " of " + num(max);
        return num(cur) + " (" + num(min) + " to " + num(max) + ")";
    }

    private static String num(float f) {
        return f == Math.rint(f) ? String.valueOf((long) f) : String.format(Locale.ROOT, "%.1f", f);
    }

    /** Which ways a list can still go, so the AI knows whether scrolling can show more: "can scroll down, up". */
    static String scrollWays(boolean up, boolean down, boolean left, boolean right) {
        List<String> w = new ArrayList<>();
        if (down) w.add("down");
        if (up) w.add("up");
        if (right) w.add("right");
        if (left) w.add("left");
        return w.isEmpty() ? "" : "can scroll " + String.join(", ", w);
    }

    /**
     * Ways from Android's plain forward/backward scroll actions, when the list doesn't name directions: forward is
     * down, unless the list is laid out sideways (one row of several columns). Returns {up, down, left, right}.
     */
    static boolean[] ways(boolean forward, boolean backward, boolean sideways) {
        return sideways ? new boolean[] {false, false, backward, forward} : new boolean[] {backward, forward, false, false};
    }

    /** True for a list laid out sideways: one row and several columns. */
    static boolean sideways(int rows, int cols) { return rows <= 1 && cols > 1; }

    /** An item's place in its list ("item 3 of 25", "item 3", "row 2, column 1"), from Android's 0-based indexes. */
    static String position(int row, int col, int rows, int cols) {
        if (rows > 1 && cols > 1) return row < 0 || col < 0 ? "" : "row " + (row + 1) + ", column " + (col + 1);
        boolean side = sideways(rows, cols);
        int i = side ? col : row, n = side ? cols : rows;
        if (i < 0) return "";
        return n > 0 && i < n ? "item " + (i + 1) + " of " + n : "item " + (i + 1);
    }

    /**
     * An extra state worth showing ("50 percent", "3 stars"), or "" when it only repeats the kind or label (a switch
     * that says "On" is already "switch on").
     */
    static String state(String state, String kind, String label) {
        String s = state == null ? "" : state.replaceAll("\\s+", " ").trim();
        if (s.isEmpty() || s.length() > 40) return "";
        String low = s.toLowerCase(Locale.ROOT);
        if (low.matches("on|off|checked|not checked|unchecked|selected|not selected|ticked|not ticked|enabled")) return "";
        String seen = ((kind == null ? "" : kind) + " " + (label == null ? "" : label)).toLowerCase(Locale.ROOT);
        return seen.contains(low) ? "" : s;
    }

    /** Words near an element (its row's other text), joined and kept short; duplicates and blanks dropped. */
    static String near(List<String> texts, String own) {
        StringBuilder b = new StringBuilder();
        List<String> seen = new ArrayList<>();
        String me = own == null ? "" : own.trim().toLowerCase(Locale.ROOT);
        for (String t : texts) {
            String x = t == null ? "" : t.replaceAll("\\s+", " ").trim();
            String low = x.toLowerCase(Locale.ROOT);
            if (x.isEmpty() || low.equals(me) || seen.contains(low)) continue;
            seen.add(low);
            if (b.length() > 0) b.append(", ");
            b.append(x);
            if (b.length() >= MAX_NEAR) break;
        }
        return clip(b.toString(), MAX_NEAR);
    }

    /** One line of words, at most max characters. */
    static String clip(String s, int max) {
        String t = s == null ? "" : s.replaceAll("\\s+", " ").trim();
        return t.length() > max ? t.substring(0, max) + "…" : t;
    }

    /**
     * The middle of the part of an element that is on screen, in percent of the screen; null when none of it is.
     * Rects are {left, top, right, bottom}.
     */
    static int[] spot(int[] r, int[] screen) {
        int l = Math.max(r[0], screen[0]), t = Math.max(r[1], screen[1]), rr = Math.min(r[2], screen[2]), bb = Math.min(r[3], screen[3]);
        int w = screen[2] - screen[0], h = screen[3] - screen[1];
        if (rr <= l || bb <= t || w <= 0 || h <= 0) return null;
        return new int[] {Math.round(100f * ((l + rr) / 2f - screen[0]) / w), Math.round(100f * ((t + bb) / 2f - screen[1]) / h)};
    }

    /** True when b sits inside a (both {left, top, right, bottom}), like a switch inside its settings row. */
    static boolean inside(int[] a, int[] b) {
        return a != null && b != null && b[0] >= a[0] && b[1] >= a[1] && b[2] <= a[2] && b[3] <= a[3];
    }

    /**
     * True when an element only repeats one already listed: the same words over (nearly) the same place, like a
     * clickable frame and the clickable icon inside it that both say "Search".
     */
    static boolean repeats(String labelA, int[] a, String labelB, int[] b) {
        if (a == null || b == null || labelA == null || labelB == null || labelB.isEmpty() || !labelA.equalsIgnoreCase(labelB)) return false;
        long ix = Math.max(0, Math.min(a[2], b[2]) - Math.max(a[0], b[0])), iy = Math.max(0, Math.min(a[3], b[3]) - Math.max(a[1], b[1]));
        long small = Math.min((long) (a[2] - a[0]) * (a[3] - a[1]), (long) (b[2] - b[0]) * (b[3] - b[1]));
        return small > 0 && ix * iy * 10 >= small * 8;
    }

    /** A share of the screen covered by a rect, 0..1. */
    static float share(int[] r, int[] screen) {
        long sa = (long) (screen[2] - screen[0]) * (screen[3] - screen[1]);
        if (sa <= 0) return 0f;
        long w = Math.max(0, Math.min(r[2], screen[2]) - Math.max(r[0], screen[0])), h = Math.max(0, Math.min(r[3], screen[3]) - Math.max(r[1], screen[1]));
        return (float) (w * h) / sa;
    }

    /**
     * A view whose content the accessibility tree cannot show: an empty web page area, or a drawn surface from
     * Flutter, Unity or OpenGL, big enough to matter. Only a screenshot shows what is there.
     */
    static boolean opaque(String cls, int children, float share) {
        if (children > 0) return false;
        String c = cls == null ? "" : cls.toLowerCase(Locale.ROOT);
        if (c.contains("webview")) return share >= 0.2f;
        return (c.contains("flutter") || c.contains("unity") || c.contains("glsurfaceview")) && share >= 0.3f;
    }

    /**
     * True when the window being read is a pop-up (a dialog or menu) rather than the whole app: clearly narrower than
     * the screen, or much shorter while no keyboard explains it (the keyboard shrinks the app's own window).
     */
    static boolean popup(int[] window, int[] screen, boolean keyboard) {
        int sw = screen[2] - screen[0], sh = screen[3] - screen[1], ww = window[2] - window[0], wh = window[3] - window[1];
        if (sw <= 0 || sh <= 0 || ww <= 0 || wh <= 0) return false;
        if (ww * 100L < sw * 90L) return true;
        return !keyboard && wh * 100L < sh * 70L;
    }

    /** The finished line: [n] kind "label" next to "near" (states) @(x%,y%). */
    static String line(int n, String kind, String label, String near, List<String> states, int x, int y) {
        StringBuilder b = new StringBuilder().append('[').append(n).append("] ").append(kind);
        if (label != null && !label.isEmpty()) b.append(" \"").append(label.replace('"', '\'')).append('"');
        else if (near != null && !near.isEmpty()) b.append(" (no label) next to \"").append(near.replace('"', '\'')).append('"');
        if (states != null && !states.isEmpty()) b.append(" (").append(String.join(", ", states)).append(')');
        return b.append(" @(").append(x).append("%,").append(y).append("%)").toString();
    }
}
