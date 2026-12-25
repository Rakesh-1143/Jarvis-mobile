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
        final List<String> checks = new ArrayList<>(); // each label as the "Shall I?" check reads it (RiskWords.check)
        String text = "";
        final Rect screen = new Rect(); // the whole screen, for spots given in percent
        final List<int[]> rects = new ArrayList<>(); // each element's place {left, top, right, bottom}
        int unlabeled; // buttons with no words (icons) outside any labeled row, which only a screenshot shows
        int opaque; // views whose content the tree can't show (an empty web area, a Flutter or game surface)

        int find(String spoken) {
            String q = AppMatcher.norm(spoken);
            int best = -1, bestScore = 0;
            for (int i = 0; i < labels.size(); i++) {
                String l = AppMatcher.norm(labels.get(i));
                if (l.isEmpty() || !AgentFind.numbersAgree(l, q)) continue; // "Chat row 60" is never "Chat row 6"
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
            for (int i = 0; i < labels.size(); i++) {
                if (i == best || !AppMatcher.norm(labels.get(i)).equals(q)) continue;
                // A switch inside its own row says the row's words: one place, not two choices.
                if (i < rects.size() && best < rects.size() && (ScreenLine.inside(rects.get(best), rects.get(i)) || ScreenLine.inside(rects.get(i), rects.get(best)))) continue;
                return i;
            }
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
        WhatsAppSender svc = WhatsAppSender.service();
        Rect win = new Rect();
        root.getBoundsInScreen(win);
        // Spots are in percent of the whole display (what taps and screenshots use), even when a pop-up is the window.
        int[] size = svc == null ? null : ScreenGestures.screenSize(svc);
        if (size != null && size[0] > 0 && size[1] > 0) s.screen.set(0, 0, size[0], size[1]); else s.screen.set(win);
        Walk w = new Walk(s);
        walk(root, null, w, false, "", null, null, 0);
        String pkg = root.getPackageName() == null ? "" : root.getPackageName().toString();
        String app = appName(svc, pkg), title = windowTitle(root);
        StringBuilder b = new StringBuilder("App: ").append(app);
        if (!title.isEmpty() && !title.equalsIgnoreCase(app) && !title.equalsIgnoreCase(pkg)) b.append(" | window: ").append(title);
        b.append('\n');
        if (!w.pane.isEmpty() && !w.pane.equalsIgnoreCase(title)) b.append("Showing: ").append(w.pane).append('\n');
        boolean keyboard = keyboardOpen(svc);
        if (ScreenLine.popup(rect(win), rect(s.screen), keyboard)) b.append("A pop-up is open; only its contents are listed (back usually closes it).\n");
        if (keyboard) b.append("The keyboard is open.\n");
        b.append(w.b);
        if (s.nodes.isEmpty()) b.append("(nothing readable on screen)\n");
        else if (w.full) b.append("(more on screen than listed; scroll to reach the rest)\n");
        s.text = b.toString();
        return s;
    }

    /** What one look at the screen gathers while walking the tree. */
    private static final class Walk {
        final Snapshot s;
        final StringBuilder b = new StringBuilder();
        final int[] screen;
        String pos = "", pane = "", prevLabel = "";
        int rows = -1, cols = -1; // the size of the list being walked, for "item 3 of 25"
        boolean full;
        final List<int[]> textRects = new ArrayList<>(); // plain texts seen so far, to name a box or switch beside them
        final List<String> texts = new ArrayList<>();
        Walk(Snapshot s) { this.s = s; screen = rect(s.screen); }
    }

    private static int[] rect(Rect r) { return new int[] {r.left, r.top, r.right, r.bottom}; }

    private static String str(CharSequence c) { return c == null ? "" : c.toString(); }

    /**
     * One node and its children. rowLabel: the words of the tappable row this node sits in (a switch with no words
     * of its own takes its row's words). upLabel/upRect: the nearest listed element above, to skip exact repeats.
     */
    private static void walk(AccessibilityNodeInfo n, AccessibilityNodeInfo parent, Walk w, boolean insideTap, String rowLabel,
                             String upLabel, int[] upRect, int depth) {
        if (n == null || depth > 40) return;
        if (w.s.nodes.size() >= MAX_ELEMENTS) { w.full = true; return; }
        if (!n.isVisibleToUser()) return;
        Rect rr = new Rect();
        n.getBoundsInScreen(rr);
        int[] r = rect(rr);
        String cls = str(n.getClassName());
        if (!n.isEditable() && !n.isPassword() && n.getText() != null && n.getText().length() > 0 && w.texts.size() < 200) { w.texts.add(str(n.getText())); w.textRects.add(r); }
        if (android.os.Build.VERSION.SDK_INT >= 28 && w.pane.isEmpty() && n.getPaneTitle() != null) w.pane = clean(str(n.getPaneTitle()), 40);
        if (ScreenLine.opaque(cls, n.getChildCount(), ScreenLine.share(r, w.screen))) w.s.opaque++;
        AccessibilityNodeInfo.CollectionInfo ci = n.getCollectionInfo();
        AccessibilityNodeInfo.CollectionItemInfo ii = n.getCollectionItemInfo();
        int rows = w.rows, cols = w.cols;
        if (ci != null) { w.rows = ci.getRowCount(); w.cols = ci.getColumnCount(); }
        if (ii != null) w.pos = ScreenLine.position(ii.getRowIndex(), ii.getColumnIndex(), w.rows, w.cols);

        boolean tap = n.isClickable() || n.isLongClickable();
        String kind = null, label = "", near = "";
        List<String> states = new ArrayList<>();
        AccessibilityNodeInfo.RangeInfo range = n.getRangeInfo();
        if (n.isPassword()) {
            kind = "password box"; // never its contents: only what the box is for
            label = boxPurpose(n);
            if (label.isEmpty()) label = unnamedBox(n, r, w);
            if (n.isFocused()) states.add("typing here");
        } else if (n.isEditable()) {
            kind = "text box";
            String hint = str(n.getHintText()).trim();
            String now = n.isShowingHintText() ? "" : str(n.getText());
            if (now.trim().equals(hint)) now = "";
            String purpose = hint.isEmpty() ? boxPurpose(n) : hint;
            if (purpose.isEmpty()) purpose = unnamedBox(n, r, w);
            if (ScreenReading.secretBox(purpose) || ScreenReading.codeCell(now, n.getMaxTextLength())) { label = purpose.isEmpty() ? "code box" : purpose; if (!now.trim().isEmpty()) states.add("filled"); } // an OTP, PIN or card box: never its contents
            else if (now.trim().isEmpty()) label = hint.isEmpty() ? purpose : "hint: " + hint;
            else { label = now; if (!purpose.isEmpty()) states.add("hint: " + clean(purpose, 30)); }
            if (n.isFocused()) states.add("typing here");
        } else if (n.isCheckable()) {
            kind = ScreenLine.toggleKind(cls, n.isChecked());
            label = labelOrChildren(n);
            if (label.trim().isEmpty()) label = rowLabel.isEmpty() ? nearText(n, parent, true) : rowLabel;
        } else if (range != null) {
            boolean slider = has(n, AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) || has(n, AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
                    || has(n, android.R.id.accessibilityActionSetProgress);
            kind = (slider ? "slider " : "progress ") + ScreenLine.rangeValue(range.getType(), range.getMin(), range.getMax(), range.getCurrent());
            label = labelOf(n);
            if (label.trim().isEmpty()) label = rowLabel.isEmpty() ? nearText(n, parent, true) : rowLabel;
        } else if (tap) {
            kind = ScreenLine.isTab(cls, parent == null ? "" : str(parent.getClassName())) ? "tab" : "button";
            label = labelOrChildren(n);
        } else if (n.isScrollable()) {
            kind = "list";
            label = labelOf(n);
        } else if (!insideTap) {
            String t = str(n.getText()).trim(), d = str(n.getContentDescription()).trim();
            if (!t.isEmpty()) { kind = android.os.Build.VERSION.SDK_INT >= 28 && n.isHeading() ? "heading" : "text"; label = t; }
            else if (!d.isEmpty() && n.getChildCount() == 0) { kind = cls.contains("Image") ? "image" : "text"; label = d; }
        }
        String listed = upLabel;
        int[] listedRect = upRect;
        int[] spot = kind == null ? null : ScreenLine.spot(r, w.screen);
        if (kind != null && spot != null && rr.width() > 4 && rr.height() > 4) {
            boolean wordless = label.trim().isEmpty();
            if (wordless && (tap || n.isCheckable())) {
                // An icon with no words: its tooltip, else its developer name ("search", "more options").
                String tip = android.os.Build.VERSION.SDK_INT >= 28 ? str(n.getTooltipText()).trim() : "";
                String id = IdLabel.from(n.getViewIdResourceName());
                label = !tip.isEmpty() ? tip : id.isEmpty() ? "" : "icon: " + id;
            }
            // A switch or slider with no words anywhere in its row: the text just left of it or above it.
            if (label.trim().isEmpty() && (n.isCheckable() || range != null)) label = ScreenReading.nearestLabel(r, w.textRects, w.texts);
            label = clean(label, ScreenLine.MAX_LABEL);
            if (label.isEmpty() && tap) near = clean(rowLabel.isEmpty() ? nearText(n, parent, false) : rowLabel, ScreenLine.MAX_NEAR);
            boolean repeat = ScreenLine.repeats(upLabel, upRect, label, r) || (kind.equals("text") && label.equalsIgnoreCase(w.prevLabel) && !label.isEmpty());
            if (!repeat) {
                addStates(n, kind, label, ci, w, states);
                w.s.nodes.add(n);
                w.s.labels.add(label);
                w.s.checks.add(RiskWords.check(label, n.getViewIdResourceName()));
                w.s.rects.add(r);
                // A wordless icon inside a labeled row (an avatar, a small extra) doesn't need a picture: the row says
                // what it is about, and a step that misses brings a screenshot next time anyway.
                if (label.isEmpty() && n.isEnabled() && rowLabel.isEmpty() && (kind.equals("button") || kind.equals("tab"))) w.s.unlabeled++;
                w.b.append(ScreenLine.line(w.s.nodes.size(), kind, label, near, states, spot[0], spot[1])).append('\n');
                w.prevLabel = label;
                listed = label;
                listedRect = r;
            }
        }
        boolean inside = insideTap || (tap && kind != null);
        String row = tap && kind != null && !label.isEmpty() && !label.startsWith("icon: ") ? label : rowLabel;
        for (int i = 0; i < n.getChildCount(); i++) walk(n.getChild(i), n, w, inside, row, listed, listedRect, depth + 1);
        if (ci != null) { w.rows = rows; w.cols = cols; }
        if (ii != null) w.pos = "";
    }

    /** Selected, disabled, expanded, which ways it scrolls, its place in a list: what the AI needs to choose well. */
    private static void addStates(AccessibilityNodeInfo n, String kind, String label, AccessibilityNodeInfo.CollectionInfo ci, Walk w, List<String> states) {
        if (n.isSelected() && !kind.contains("selected")) states.add("selected");
        if (!n.isEnabled()) states.add("disabled");
        if (n.isLongClickable() && !n.isClickable()) states.add("long press");
        if (has(n, AccessibilityNodeInfo.ACTION_EXPAND)) states.add("collapsed");
        else if (has(n, AccessibilityNodeInfo.ACTION_COLLAPSE)) states.add("expanded");
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            String st = ScreenLine.state(clean(str(n.getStateDescription()), 40), kind, label);
            if (!st.isEmpty()) states.add(st);
        }
        if (kind.equals("list") && ci != null) {
            int count = ScreenLine.sideways(ci.getRowCount(), ci.getColumnCount()) ? ci.getColumnCount() : ci.getRowCount();
            if (count > 0) states.add(count + " items");
        }
        if (n.isScrollable()) {
            String ways = scrollWays(n, ci);
            if (!ways.isEmpty()) states.add(ways);
        }
        if (!w.pos.isEmpty()) { states.add(w.pos); w.pos = ""; }
    }

    private static String scrollWays(AccessibilityNodeInfo n, AccessibilityNodeInfo.CollectionInfo ci) {
        boolean up = false, down = false, left = false, right = false, fwd = false, back = false;
        for (AccessibilityNodeInfo.AccessibilityAction a : n.getActionList()) {
            int id = a.getId();
            if (id == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) fwd = true;
            else if (id == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) back = true;
            else if (id == android.R.id.accessibilityActionScrollDown) down = true;
            else if (id == android.R.id.accessibilityActionScrollUp) up = true;
            else if (id == android.R.id.accessibilityActionScrollLeft) left = true;
            else if (id == android.R.id.accessibilityActionScrollRight) right = true;
        }
        if (!(up || down || left || right)) {
            String cls = str(n.getClassName()).toLowerCase(java.util.Locale.ROOT);
            boolean side = (ci != null && ScreenLine.sideways(ci.getRowCount(), ci.getColumnCount())) || cls.contains("horizontal") || cls.contains("pager");
            boolean[] ways = ScreenLine.ways(fwd, back, side);
            up = ways[0]; down = ways[1]; left = ways[2]; right = ways[3];
        }
        return ScreenLine.scrollWays(up, down, left, right);
    }

    private static boolean has(AccessibilityNodeInfo n, int action) {
        for (AccessibilityNodeInfo.AccessibilityAction a : n.getActionList()) if (a.getId() == action) return true;
        return false;
    }

    /** One line, made safe for the AI: spaces tidied, long text cut, emails and long numbers hidden (AgentRules). */
    private static String clean(String s, int max) { return AgentRules.redact(ScreenLine.clip(s, max)); }

    /** All the words that say what a text box is for (never what is typed in it), for RiskWords.sendsOnEnter. */
    static String boxWords(AccessibilityNodeInfo n) { return boxPurpose(n) + " " + str(n.getContentDescription()) + " " + IdLabel.from(n.getViewIdResourceName()); }

    /** What a text box is for, never what is typed in it: its hint, the label tied to it, or its description. */
    private static String boxPurpose(AccessibilityNodeInfo n) {
        String hint = str(n.getHintText()).trim();
        if (!hint.isEmpty()) return hint;
        AccessibilityNodeInfo by = n.getLabeledBy();
        String l = by == null || by.isPassword() || by.isEditable() ? "" : labelOf(by).trim();
        return l.isEmpty() ? str(n.getContentDescription()).trim() : l;
    }

    /** A box with no hint, label or description: its tooltip, its developer name, or the text left of it or above it. */
    private static String unnamedBox(AccessibilityNodeInfo n, int[] r, Walk w) {
        String tip = android.os.Build.VERSION.SDK_INT >= 28 ? str(n.getTooltipText()).trim() : "";
        if (!tip.isEmpty()) return tip;
        String id = IdLabel.from(n.getViewIdResourceName());
        return id.isEmpty() ? ScreenReading.nearestLabel(r, w.textRects, w.texts) : id;
    }

    /**
     * The words beside a node in its row (its siblings' text), for a switch or icon with no words of its own. A
     * switch looks one level further up, since settings rows wrap it in a frame. Typed text and passwords are skipped.
     */
    private static String nearText(AccessibilityNodeInfo n, AccessibilityNodeInfo parent, boolean deeper) {
        String t = siblingText(n, parent);
        if (t.isEmpty() && deeper && parent != null) t = siblingText(parent, parent.getParent());
        return t;
    }

    private static String siblingText(AccessibilityNodeInfo n, AccessibilityNodeInfo parent) {
        if (parent == null) return "";
        List<String> texts = new ArrayList<>();
        int count = Math.min(parent.getChildCount(), 8);
        for (int i = 0; i < count; i++) {
            AccessibilityNodeInfo c = parent.getChild(i);
            if (c == null || c.equals(n) || c.isPassword() || c.isEditable() || !c.isVisibleToUser()) continue;
            String l = labelOf(c).trim();
            if (l.isEmpty()) { StringBuilder b = new StringBuilder(); childText(c, b, 4); l = b.toString(); }
            texts.add(l);
        }
        return ScreenLine.near(texts, "");
    }

    /** The window's own title ("Settings", "Share"), when Android gives one. */
    private static String windowTitle(AccessibilityNodeInfo root) {
        try {
            android.view.accessibility.AccessibilityWindowInfo win = root.getWindow();
            return win == null ? "" : clean(str(win.getTitle()), 40);
        } catch (Exception ex) { ErrorLog.ignored("AgentScreen.windowTitle", ex); return ""; }
    }

    /** True while the on-screen keyboard shows: typing goes into the focused box, and it covers the bottom of the screen. */
    private static boolean keyboardOpen(WhatsAppSender svc) {
        if (svc == null) return false;
        try {
            for (android.view.accessibility.AccessibilityWindowInfo win : svc.getWindows())
                if (win.getType() == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD) return true;
        } catch (Exception ex) { ErrorLog.ignored("AgentScreen.keyboardOpen", ex); }
        return false;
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
