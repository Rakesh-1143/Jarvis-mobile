package com.growthos.jarvis;

import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.List;

/** A pretend window or view for testing code that reads the screen: only what the app looks at. */
final class FakeNode extends AccessibilityNodeInfo {
    private static int windows = 1000;
    private final List<FakeNode> kids = new ArrayList<>();
    private String app, id, type = "android.view.View", text, hint, desc;
    private boolean hidden, box, secret, broken;
    private int window;
    /** How often its children were asked for. */
    int reads;

    /** A new window of this app. */
    static FakeNode window(String app, FakeNode... kids) {
        FakeNode n = new FakeNode().with(kids);
        n.settle(app, ++windows);
        return n;
    }
    static FakeNode text(String text) { FakeNode n = new FakeNode(); n.text = text; return n; }
    /** A web page inside a browser's window. */
    static FakeNode page(FakeNode... kids) { FakeNode n = new FakeNode().with(kids); n.type = "android.webkit.WebView"; return n; }
    /** A text box with its grey hint. */
    static FakeNode box(String hint) { FakeNode n = new FakeNode(); n.hint = hint; n.box = true; n.type = "android.widget.EditText"; return n; }

    FakeNode with(FakeNode... more) { kids.addAll(List.of(more)); return this; }
    FakeNode id(String fullId) { id = fullId; return this; }
    FakeNode desc(String words) { desc = words; return this; }
    FakeNode secret() { secret = true; return this; }
    FakeNode hidden() { hidden = true; return this; }
    /** Reading its children fails, as when a page changes meanwhile. */
    FakeNode broken() { broken = true; return this; }

    private void settle(String app, int window) { this.app = app; this.window = window; for (FakeNode k : kids) k.settle(app, window); }

    @Override public CharSequence getPackageName() { return app; }
    @Override public int getWindowId() { return window; }
    @Override public CharSequence getClassName() { return type; }
    @Override public String getViewIdResourceName() { return id; }
    @Override public CharSequence getText() { return text; }
    @Override public CharSequence getHintText() { return hint; }
    @Override public CharSequence getContentDescription() { return desc; }
    @Override public AccessibilityNodeInfo getLabeledBy() { return null; }
    @Override public boolean isVisibleToUser() { return !hidden; }
    @Override public boolean isEditable() { return box; }
    @Override public boolean isPassword() { return secret; }
    @Override public int getChildCount() { reads++; if (broken) throw new IllegalStateException("the page changed"); return kids.size(); }
    @Override public AccessibilityNodeInfo getChild(int i) { return kids.get(i); }
    @Override public List<AccessibilityNodeInfo> findAccessibilityNodeInfosByViewId(String wanted) {
        reads++;
        List<AccessibilityNodeInfo> found = new ArrayList<>();
        if (wanted.equals(id)) found.add(this);
        for (FakeNode k : kids) found.addAll(k.findAccessibilityNodeInfosByViewId(wanted));
        return found;
    }
}
