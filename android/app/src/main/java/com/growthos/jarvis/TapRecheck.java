package com.growthos.jarvis;

import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.Locale;

/**
 * What a tap was aimed at when Jarvis asked "Shall I do it, Boss?", so that after the yes it can look at the screen
 * again and tap only if the same thing is still there. While Jarvis asks, a chat can scroll, a list row can be reused
 * for another message, or a new screen can open: then the old spot or the old numbered button is something else now.
 * Used by {@link ScreenGrid} (the thing under a square) and {@link TapNumbers} (a numbered button).
 */
final class TapRecheck {
    static final String CHANGED = "Boss, the screen changed, so I didn't tap. Say the number again.";

    final String label, cls, id;
    final int left, top, right, bottom;

    TapRecheck(String label, String cls, String id, int left, int top, int right, int bottom) {
        this.label = norm(label);
        this.cls = cls == null ? "" : cls;
        this.id = id == null ? "" : id;
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
    }

    /** The thing as it is on screen now; null for null. */
    static TapRecheck of(AccessibilityNodeInfo n) {
        if (n == null) return null;
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        return new TapRecheck(AgentScreen.labelOf(n), n.getClassName() == null ? null : n.getClassName().toString(),
                n.getViewIdResourceName(), r.left, r.top, r.right, r.bottom);
    }

    /**
     * True when now is still the thing that was asked about: same words, same kind, same id, and about the same place
     * and size (a reused list row with the same "Delete" button lower down is a different one). False when either is null.
     */
    static boolean same(TapRecheck before, TapRecheck now) {
        if (before == null || now == null) return false;
        if (!before.label.equals(now.label) || !before.cls.equals(now.cls) || !before.id.equals(now.id)) return false;
        int w = before.right - before.left, h = before.bottom - before.top;
        int w2 = now.right - now.left, h2 = now.bottom - now.top;
        int move = Math.max(12, Math.min(w, h) / 4);
        int dx = Math.abs((now.left + now.right) / 2 - (before.left + before.right) / 2);
        int dy = Math.abs((now.top + now.bottom) / 2 - (before.top + before.bottom) / 2);
        return dx <= move && dy <= move && Math.abs(w2 - w) <= Math.max(12, w / 4) && Math.abs(h2 - h) <= Math.max(12, h / 4);
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
