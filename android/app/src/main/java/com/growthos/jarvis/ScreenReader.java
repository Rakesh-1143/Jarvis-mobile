package com.growthos.jarvis;

import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.List;

/**
 * Walks the accessibility tree for "read the screen" / "what's on my screen" and hands the words to ScreenReading,
 * which orders and groups them. Wrapper views with no words (web pages, Compose screens) are walked through so the
 * text inside them is kept; a tappable row's or list item's texts are kept together as one sentence. Password boxes,
 * OTP/PIN/card boxes and money or password apps are never read.
 */
final class ScreenReader {
    private static final int MAX_PIECES = 160, MAX_DEPTH = 40;

    private ScreenReader() { }

    /** What is on screen as sentences to speak; null when the app is off-limits, "" when nothing can be read. */
    static String read(AccessibilityNodeInfo root) {
        if (root == null || WhatsAppSender.blocked(root.getPackageName()) || WebGuard.offLimits(root)) return null;
        Rect win = new Rect();
        root.getBoundsInScreen(win);
        Walk w = new Walk(new int[] {win.left, win.top, win.right, win.bottom});
        walk(root, w, -1, false, false, false, 0);
        return ScreenReading.speak(ScreenReading.sentences(w.pieces, w.window), ScreenReading.MAX_CHARS);
    }

    private static final class Walk {
        final int[] window;
        final List<ScreenReading.Piece> pieces = new ArrayList<>();
        int groups;
        Walk(int[] window) { this.window = window; }
    }

    private static String str(CharSequence c) { return c == null ? "" : c.toString().trim(); }

    private static void walk(AccessibilityNodeInfo n, Walk w, int group, boolean tap, boolean nav, boolean web, int depth) {
        if (n == null || depth > MAX_DEPTH || w.pieces.size() >= MAX_PIECES || !n.isVisibleToUser() || n.isPassword()) return;
        if (n.getPackageName() != null && WhatsAppSender.blocked(n.getPackageName())) return; // a money or password app's window
        String cls = str(n.getClassName());
        Rect rr = new Rect();
        n.getBoundsInScreen(rr);
        int[] r = {rr.left, rr.top, rr.right, rr.bottom};
        boolean sized = rr.width() > 0 && rr.height() > 0;
        boolean chrome = nav || ScreenReading.chrome(cls, n.getViewIdResourceName());
        if (chrome) {
            // Navigation bars and tab bars are skipped; only the tab that is chosen is worth a word.
            if (n.isSelected() && sized) {
                String l = ScreenLine.clip(AgentScreen.labelOrChildren(n), 30);
                if (!l.isEmpty()) w.pieces.add(new ScreenReading.Piece(l + ", selected tab", r, -1, false, false));
                return;
            }
        }
        boolean inWeb = web || cls.contains("WebView");
        boolean clickable = n.isClickable() || n.isLongClickable();
        int winH = w.window[3] - w.window[1], g = group;
        // A list item, or a tappable row (not a whole page that happens to be tappable), keeps its texts together.
        // Inside a web page only list items do, so links inside a sentence still read as part of it.
        boolean row = n.getCollectionItemInfo() != null || (clickable && !inWeb);
        if (g < 0 && !chrome && row && n.getChildCount() > 0 && sized && rr.height() * 4 <= winH) g = ++w.groups;
        if (!chrome && sized) {
            String text = words(n, cls, r, w.window[2] - w.window[0]);
            if (!text.isEmpty()) {
                // A switch's state with no words of its own goes at its row's end, after the row's words.
                int[] at = text.equals(ScreenLine.toggleKind(cls, n.isChecked())) && n.getChildCount() > 0 ? new int[] {r[2] - 1, r[1], r[2], r[3]} : r;
                w.pieces.add(new ScreenReading.Piece(text, at, g, tap || clickable, inWeb && !n.isEditable()));
            }
        }
        for (int i = 0; i < n.getChildCount(); i++) walk(n.getChild(i), w, g, tap || clickable, chrome, inWeb, depth + 1);
    }

    /** The words one node adds: its text, a box's purpose (never a secret's contents), a switch's state. */
    private static String words(AccessibilityNodeInfo n, String cls, int[] r, int screenW) {
        String text = str(n.getText()), desc = str(n.getContentDescription());
        if (n.isEditable()) {
            String hint = str(n.getHintText());
            AccessibilityNodeInfo by = n.getLabeledBy();
            String purpose = !hint.isEmpty() ? hint : by != null && !by.isPassword() && !by.isEditable() ? AgentScreen.labelOf(by).trim() : desc;
            if (purpose.isEmpty()) purpose = IdLabel.from(n.getViewIdResourceName());
            String typed = n.isShowingHintText() || text.equals(hint) ? "" : text;
            boolean secret = ScreenReading.secretBox(purpose) || AgentRules.looksSecret(typed) || ScreenReading.codeCell(typed, n.getMaxTextLength());
            if (!typed.isEmpty() && !secret) return typed;
            return purpose.isEmpty() ? "" : ScreenLine.clip(purpose, 40) + " box";
        }
        if (n.isCheckable()) {
            String kind = ScreenLine.toggleKind(cls, n.isChecked()), own = text.isEmpty() ? desc : text;
            return own.isEmpty() ? kind : own + ", " + kind;
        }
        AccessibilityNodeInfo.RangeInfo range = n.getRangeInfo();
        if (range != null && (!text.isEmpty() || !desc.isEmpty())) {
            return (text.isEmpty() ? desc : text) + ", " + ScreenLine.rangeValue(range.getType(), range.getMin(), range.getMax(), range.getCurrent());
        }
        if (!text.isEmpty()) return text;
        // Words only an icon or avatar carries ("Search", "Profile photo") are left out; a card's description is kept.
        if (desc.isEmpty() || ScreenReading.iconSized(r, screenW)) return "";
        return desc;
    }
}
