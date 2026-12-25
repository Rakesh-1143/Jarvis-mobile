package com.growthos.jarvis;

import java.util.List;

/**
 * Tap snapping, like DroidDive: a tap the AI aims at a spot in the screenshot lands on the real button there, or the
 * nearest one within a finger's width, so it can be checked (StepCheck) and asked about (send, pay, delete) like any
 * other tap. rects holds {left, top, right, bottom} per listed element, null for ones that can't be tapped.
 */
final class TapSnap {
    private TapSnap() { }

    /** The element to tap for a spot, or -1: the smallest one holding the spot, else the nearest within slack pixels. */
    static int nearest(int x, int y, List<int[]> rects, int slack) { return nearest(x, y, rects, slack, Long.MAX_VALUE); }

    /**
     * Same, ignoring elements bigger than maxArea (a whole list row or card): a spot inside one of those is tapped as
     * it is, so an icon inside a row isn't swapped for the row itself.
     */
    static int nearest(int x, int y, List<int[]> rects, int slack, long maxArea) {
        int best = -1;
        long bestArea = Long.MAX_VALUE;
        for (int i = 0; i < rects.size(); i++) {
            int[] r = rects.get(i);
            if (r == null || area(r) > maxArea || x < r[0] || x > r[2] || y < r[1] || y > r[3]) continue;
            long area = (long) (r[2] - r[0]) * (r[3] - r[1]);
            if (area < bestArea) { bestArea = area; best = i; }
        }
        if (best >= 0) return best;
        long bestD = (long) slack * slack + 1;
        for (int i = 0; i < rects.size(); i++) {
            int[] r = rects.get(i);
            if (r == null || area(r) > maxArea) continue;
            long dx = Math.max(0, Math.max(r[0] - x, x - r[2])), dy = Math.max(0, Math.max(r[1] - y, y - r[3]));
            long d = dx * dx + dy * dy;
            if (d < bestD) { bestD = d; best = i; }
        }
        return best;
    }

    static long area(int[] r) { return (long) Math.max(0, r[2] - r[0]) * Math.max(0, r[3] - r[1]); }

    /** Elements larger than this share of the screen are rows or cards, not buttons to snap to. */
    static long maxButtonArea(int screenW, int screenH) { return (long) screenW * screenH / 20; }

    /** Percent of the screen (0-100) to a pixel inside the screen span [start, start + size). */
    static int toPixel(double percent, int start, int size) { return start + (int) Math.round(percent / 100.0 * size); }

    /**
     * True when the listed element under a spot (the smallest one holding it, any size, tappable or not) reads like
     * send, pay, delete and the like: a tap there that didn't snap to a button still asks first.
     */
    static boolean riskyAt(int x, int y, List<int[]> rects, List<String> labels) {
        int i = nearest(x, y, rects, 0);
        return i >= 0 && labels != null && i < labels.size() && AgentRules.sensitive(labels.get(i));
    }

    /** True when any listed element holding the spot (any size) reads like send, pay, delete: for drags ("slide to pay"). */
    static boolean anyRiskyAt(int x, int y, List<int[]> rects, List<String> labels) {
        for (int i = 0; rects != null && labels != null && i < rects.size() && i < labels.size(); i++) {
            int[] r = rects.get(i);
            if (r != null && x >= r[0] && x <= r[2] && y >= r[1] && y <= r[3] && AgentRules.sensitive(labels.get(i))) return true;
        }
        return false;
    }

    // ---------- on the phone ----------

    /** The tappable element of the screen at (or within a finger's width of) a spot in percent, or -1. */
    static int snap(AgentScreen.Snapshot snap, double px, double py) {
        WhatsAppSender s = WhatsAppSender.service();
        if (s == null) return -1;
        int[] size = ScreenGestures.screenSize(s); // the screenshot's space, which the AI's percent refers to
        List<int[]> rects = new java.util.ArrayList<>();
        for (android.view.accessibility.AccessibilityNodeInfo n : snap.nodes) {
            if (!(n.isClickable() || n.isLongClickable() || n.isCheckable() || n.isEditable())) { rects.add(null); continue; }
            android.graphics.Rect r = new android.graphics.Rect(); n.getBoundsInScreen(r);
            rects.add(new int[] {r.left, r.top, r.right, r.bottom});
        }
        int slack = Math.round(28 * s.getResources().getDisplayMetrics().density);
        return nearest(toPixel(px, 0, size[0]), toPixel(py, 0, size[1]), rects, slack, maxButtonArea(size[0], size[1]));
    }

    /** riskyAt for a spot in percent on this snapshot. Without Jarvis control (no screen size) it counts as risky. */
    static boolean risky(AgentScreen.Snapshot snap, double px, double py) {
        WhatsAppSender s = WhatsAppSender.service();
        if (s == null) return true;
        int[] size = ScreenGestures.screenSize(s);
        return riskyAt(toPixel(px, 0, size[0]), toPixel(py, 0, size[1]), snap.rects, snap.checks);
    }

    /** True when a drag starts or ends on an element that reads like send, pay, confirm (asks first). Unknown screen: risky. */
    static boolean riskyDrag(AgentScreen.Snapshot snap, double x, double y, double x2, double y2) {
        WhatsAppSender s = WhatsAppSender.service();
        if (s == null) return true;
        int[] size = ScreenGestures.screenSize(s);
        return anyRiskyAt(toPixel(x, 0, size[0]), toPixel(y, 0, size[1]), snap.rects, snap.checks)
                || anyRiskyAt(toPixel(x2, 0, size[0]), toPixel(y2, 0, size[1]), snap.rects, snap.checks);
    }
}
