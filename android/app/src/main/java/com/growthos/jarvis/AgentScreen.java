package com.growthos.jarvis;

import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.List;

/** How the screen agent reads the screen: numbered elements with their labels, money and secrets left out. */
final class AgentScreen {
    static final int MAX_ELEMENTS = 80;

    private AgentScreen() { }


    /** The screen as numbered elements, plus the nodes they stand for. */
    static final class Snapshot {
        final List<AccessibilityNodeInfo> nodes = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        String text = "";
        final Rect screen = new Rect(); // the whole screen, for spots given in percent
        int unlabeled; // buttons with no words (icons), which only a screenshot shows

        int find(String spoken) {
            String q = AppMatcher.norm(spoken);
            int best = -1, bestScore = 0;
            for (int i = 0; i < labels.size(); i++) {
                String l = AppMatcher.norm(labels.get(i));
                if (l.isEmpty()) continue;
                int sc = l.equals(q) ? 100 : l.startsWith(q) ? 80 : (" " + l + " ").contains(" " + q + " ") ? 60
                        : AppMatcher.similarity(l.replace(" ", ""), q.replace(" ", "")) >= 0.8 ? 50 : 0;
                if (sc > bestScore) { bestScore = sc; best = i; }
            }
            return best;
        }

        /** Another element that fits the words exactly as well as best (same score), or -1. */
        int tie(String spoken, int best) {
            if (best < 0) return -1;
            String q = AppMatcher.norm(spoken), b = AppMatcher.norm(labels.get(best));
            if (!b.equals(q)) return -1; // only exact equals count as a tie: "Like" and "Like"
            for (int i = 0; i < labels.size(); i++) if (i != best && AppMatcher.norm(labels.get(i)).equals(q)) return i;
            return -1;
        }

        AccessibilityNodeInfo firstBox() {
            for (AccessibilityNodeInfo n : nodes) if (n.isEditable() && !n.isPassword()) return n;
            return null;
        }
    }

    private static final java.util.Map<String, String> names = new java.util.HashMap<>();

    /** The app's name for the prompt, remembered (asking Android each step slowed every step a little). */
    private static String appName(android.content.Context c, String pkg) {
        synchronized (names) {
            String known = names.get(pkg);
            if (known != null) return known;
        }
        String app = pkg;
        try { if (c != null) app = c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg, 0)).toString(); } catch (Exception ex) { ErrorLog.ignored("ScreenAgent.snapshot", ex); }
        synchronized (names) { if (names.size() > 50) names.clear(); names.put(pkg, app); }
        return app;
    }

    static Snapshot snapshot(AccessibilityNodeInfo root) {
        Snapshot s = new Snapshot();
        if (root == null) return s;
        Rect screen = s.screen;
        root.getBoundsInScreen(screen);
        StringBuilder b = new StringBuilder();
        WhatsAppSender svc = WhatsAppSender.service();
        String pkg = root.getPackageName() == null ? "" : root.getPackageName().toString();
        String app = appName(svc, pkg);
        b.append("App: ").append(app).append('\n');
        walk(root, s, b, screen, false, 0);
        if (s.nodes.isEmpty()) b.append("(nothing readable on screen)\n");
        s.text = b.toString();
        return s;
    }

    private static void walk(AccessibilityNodeInfo n, Snapshot s, StringBuilder b, Rect screen, boolean insideTap, int depth) {
        if (n == null || depth > 40 || s.nodes.size() >= MAX_ELEMENTS) return;
        if (!n.isVisibleToUser()) return;
        boolean tap = n.isClickable() || n.isLongClickable();
        String kind = null, label = "";
        if (n.isPassword()) { kind = "password box"; }
        else if (n.isEditable()) {
            kind = "text box";
            CharSequence hint = android.os.Build.VERSION.SDK_INT >= 26 ? n.getHintText() : null;
            String now = n.getText() == null || (android.os.Build.VERSION.SDK_INT >= 26 && n.isShowingHintText()) ? "" : n.getText().toString();
            label = now.isEmpty() ? (hint == null ? labelOf(n) : "hint: " + hint) : now;
        } else if (n.isCheckable()) { kind = "switch " + (n.isChecked() ? "on" : "off"); label = labelOrChildren(n); }
        else if (tap) { kind = "button"; label = labelOrChildren(n); }
        else if (n.isScrollable()) { kind = "list"; label = labelOf(n); }
        else if (!insideTap && n.getText() != null && n.getText().toString().trim().length() > 0) { kind = "text"; label = n.getText().toString(); }
        if (kind != null) {
            Rect r = new Rect(); n.getBoundsInScreen(r);
            if (r.width() > 4 && r.height() > 4) {
                // An icon with no words: its developer name, if it says something ("search", "more options").
                if (label.trim().isEmpty() && (kind.equals("button") || kind.startsWith("switch"))) {
                    String hint = IdLabel.from(n.getViewIdResourceName());
                    if (!hint.isEmpty()) label = "icon: " + hint;
                }
                label = AgentRules.redact(label.replaceAll("\\s+", " ").trim());
                if (label.length() > 80) label = label.substring(0, 80) + "…";
                s.nodes.add(n);
                s.labels.add(label);
                if (label.isEmpty() && kind.equals("button")) s.unlabeled++;
                int x = screen.width() <= 0 ? 0 : Math.round(100f * (r.centerX() - screen.left) / screen.width());
                int y = screen.height() <= 0 ? 0 : Math.round(100f * (r.centerY() - screen.top) / screen.height());
                b.append('[').append(s.nodes.size()).append("] ").append(kind);
                if (!label.isEmpty()) b.append(" \"").append(label.replace("\"", "'")).append('"');
                if (n.isSelected()) b.append(" (selected)");
                if (!n.isEnabled()) b.append(" (disabled)");
                b.append(" @(").append(x).append("%,").append(y).append("%)\n");
            }
        }
        boolean inside = insideTap || (tap && kind != null);
        for (int i = 0; i < n.getChildCount(); i++) walk(n.getChild(i), s, b, screen, inside, depth + 1);
    }

    static String labelOf(AccessibilityNodeInfo n) {
        CharSequence t = n.getText() != null && n.getText().length() > 0 ? n.getText() : n.getContentDescription();
        return t == null ? "" : t.toString();
    }

    /** A button's own label, or the text inside it ("Ravi, Hi there, 9:41"). */
    static String labelOrChildren(AccessibilityNodeInfo n) {
        String own = labelOf(n);
        if (!own.isEmpty()) return own;
        StringBuilder b = new StringBuilder();
        childText(n, b, 0);
        return b.toString();
    }

    private static void childText(AccessibilityNodeInfo n, StringBuilder b, int depth) {
        if (n == null || depth > 6 || b.length() > 80) return;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = n.getChild(i);
            if (c == null || c.isPassword()) continue;
            String l = labelOf(c).trim();
            if (!l.isEmpty()) b.append(b.length() > 0 ? ", " : "").append(l);
            childText(c, b, depth + 1);
        }
    }
}
