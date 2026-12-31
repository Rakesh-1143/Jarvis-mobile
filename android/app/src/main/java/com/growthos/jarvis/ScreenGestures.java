package com.growthos.jarvis;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import java.util.ArrayList;
import android.content.Context;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.List;

/**
 * Gestures and typing on the screen through the {@link WhatsAppSender} accessibility service: long press, double
 * tap, swipe, zoom, scroll, typing and pasting into boxes, closing popups, copying shown text and screenshots.
 * Every action does nothing when the accessibility service is off.
 */
final class ScreenGestures {
    private ScreenGestures() { }

    /** Press and hold the item matching the words, or the middle of the app when no words. Its label, "" for the middle, or null. */
    static String longPress(String spoken) {
        WhatsAppSender s = WhatsAppSender.instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null) return null;
        if (spoken == null || spoken.isEmpty()) {
            Rect r = new Rect(); root.getBoundsInScreen(r);
            Path p = new Path(); p.moveTo(r.centerX(), r.centerY());
            return s.dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 800)).build(), null, null) ? "" : null;
        }
        AccessibilityNodeInfo[] best = {null};
        int[] bestScore = {0};
        WhatsAppSender.findLabel(root, AppMatcher.norm(spoken), best, bestScore, 0);
        return best[0] != null && WhatsAppSender.longPressNode(best[0]) ? WhatsAppSender.label(best[0]) : null;
    }

    /** Two quick taps on the matching item (or the middle: likes a post, zooms a photo or map). Its label, "" for the middle, or null. */
    static String doubleTap(String spoken) {
        WhatsAppSender s = WhatsAppSender.instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null) return null;
        AccessibilityNodeInfo target = root;
        if (spoken != null && !spoken.isEmpty()) {
            AccessibilityNodeInfo[] best = {null};
            int[] bestScore = {0};
            WhatsAppSender.findLabel(root, AppMatcher.norm(spoken), best, bestScore, 0);
            if (best[0] == null) return null;
            target = best[0];
        }
        Rect r = new Rect(); target.getBoundsInScreen(r);
        if (r.isEmpty()) return null;
        Path p1 = new Path(); p1.moveTo(r.centerX(), r.centerY());
        Path p2 = new Path(); p2.moveTo(r.centerX(), r.centerY());
        boolean ok = s.dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p1, 0, 40)).addStroke(new GestureDescription.StrokeDescription(p2, 140, 40)).build(), null, null);
        return ok ? (target == root ? "" : WhatsAppSender.label(target)) : null;
    }

    /** Pull to refresh: back to the top of the list first, then a slow drag down from the upper part of the app. */
    static boolean pullToRefresh() {
        WhatsAppSender s = WhatsAppSender.instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null) return false;
        AccessibilityNodeInfo list = WhatsAppSender.biggestScrollable(root, 0);
        if (list != null) for (int i = 0; i < 8 && list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD); i++) { /* to the top */ }
        Rect r = new Rect(); (list != null ? list : root).getBoundsInScreen(r);
        if (r.isEmpty()) root.getBoundsInScreen(r);
        Path p = new Path();
        p.moveTo(r.centerX(), r.top + r.height() * 0.15f);
        p.lineTo(r.centerX(), r.top + r.height() * 0.75f);
        return s.dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 300, 600)).build(), null, null);
    }

    /** A finger swipe across the app on screen: "left" shows the next photo/page, "right" the previous one. */
    static boolean swipe(String dir) {
        WhatsAppSender s = WhatsAppSender.instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null) return false;
        Rect r = new Rect(); root.getBoundsInScreen(r);
        float y = r.top + r.height() * 0.5f, left = r.left + r.width() * 0.15f, right = r.left + r.width() * 0.85f;
        Path p = new Path();
        boolean toLeft = "left".equals(dir);
        p.moveTo(toLeft ? right : left, y);
        p.lineTo(toLeft ? left : right, y);
        return s.dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 300)).build(), null, null);
    }

    /** Scrolls one list (or the whole screen) in a direction: down, up, left or right. */
    static boolean scrollNode(AccessibilityNodeInfo n, String dir) {
        if (n == null) return "up".equals(dir) ? WhatsAppSender.scroll(false) : "left".equals(dir) || "right".equals(dir) ? swipe("left".equals(dir) ? "right" : "left") : WhatsAppSender.scroll(true);
        AccessibilityNodeInfo t = n;
        boolean vertical = "up".equals(dir) || "down".equals(dir);
        while (t != null && (!t.isScrollable() || (vertical && WhatsAppSender.sideways(t)))) t = t.getParent();
        if (t == null) return scrollNode(null, dir);
        boolean back = "up".equals(dir) || "left".equals(dir);
        return t.performAction(back ? AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD : AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) || scrollNode(null, dir);
    }

    /** Types into one text box (never a password box). Enter = also press the keyboard's Search/Go key. */
    static boolean typeInto(AccessibilityNodeInfo box, String text, boolean enter) {
        if (box == null || !box.isEditable() || box.isPassword() || !WhatsAppSender.setText(box, text)) return false;
        if (enter) WhatsAppSender.main.postDelayed(() -> WhatsAppSender.pressEnter(box), 300);
        return true;
    }

    /**
     * Text box editing by voice: select_all, copy, cut, paste, clear. Works on the focused box (or the first one),
     * never on password boxes. Returns "ok", "none" (no text box), "password", "off" or "failed".
     */
    static String edit(String op) {
        WhatsAppSender s = WhatsAppSender.instance;
        if (s == null) return "off";
        AccessibilityNodeInfo root = s.appRoot();
        if (root == null) return "none";
        AccessibilityNodeInfo box = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (box == null || !box.isEditable()) box = WhatsAppSender.firstEditable(root, 0);
        if (box == null) return "none";
        if (box.isPassword()) return "password";
        CharSequence text = box.getText();
        int len = text == null || box.isShowingHintText() ? 0 : text.length();
        android.os.Bundle all = new android.os.Bundle();
        all.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0);
        all.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, len);
        boolean ok;
        switch (op) {
            case "select_all": ok = box.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, all); break;
            case "copy": box.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, all); ok = box.performAction(AccessibilityNodeInfo.ACTION_COPY); break;
            case "cut": box.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, all); ok = box.performAction(AccessibilityNodeInfo.ACTION_CUT); break;
            case "paste": box.performAction(AccessibilityNodeInfo.ACTION_FOCUS); ok = box.performAction(AccessibilityNodeInfo.ACTION_PASTE); break;
            case "backspace": case "delete_word": {
                String now = len == 0 ? "" : text.toString();
                if (now.isEmpty()) return "empty";
                String next = ScreenControl.trimLast(now, op.equals("delete_word"));
                android.os.Bundle b = new android.os.Bundle();
                b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, next);
                ok = box.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
                break;
            }
            default: {
                android.os.Bundle b = new android.os.Bundle();
                b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "");
                ok = box.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
            }
        }
        return ok ? "ok" : "failed";
    }

    /**
     * On the recent apps screen: removes the card of the app with this name, like swiping it away. Uses the card's own
     * "Dismiss"/"Close"/"Remove" action, which launchers expose for accessibility. False if not found.
     */
    static boolean dismissRecent(String appLabel) {
        WhatsAppSender s = WhatsAppSender.instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null) return false;
        AccessibilityNodeInfo[] best = {null};
        int[] bestScore = {0};
        WhatsAppSender.findLabel(root, AppMatcher.norm(appLabel), best, bestScore, 0);
        for (AccessibilityNodeInfo n = best[0]; n != null && bestScore[0] >= 60; n = n.getParent()) {
            for (AccessibilityNodeInfo.AccessibilityAction a : n.getActionList()) {
                CharSequence l = a.getLabel();
                if (l != null && l.toString().toLowerCase(java.util.Locale.ROOT).matches(".*\\b(dismiss|close|remove|clear)\\b.*")) return n.performAction(a.getId());
            }
            if (n.getParent() == root) break;
        }
        return false;
    }

    /** Taps a point given in percent of the screen (for things with no label, seen in a screenshot). */
    static boolean tapAt(float xPct, float yPct) {
        WhatsAppSender s = WhatsAppSender.instance;
        if (s == null || s.appRoot() == null || offLimitsOnScreen(s)) return false; // never over money or password apps (the tap lands on whatever is there)
        int[] size = screenSize(s);
        float x = Math.max(1, Math.min(size[0] - 1, size[0] * xPct / 100f)), y = Math.max(1, Math.min(size[1] - 1, size[1] * yPct / 100f));
        Path p = new Path(); p.moveTo(x, y);
        return s.dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 60)).build(), null, null);
    }

    /**
     * The whole display in pixels, status and navigation bars included: the space a screenshot covers, so a spot the
     * AI gives in percent of the screenshot lands in the same place. (getDisplayMetrics() leaves the bars out on many
     * phones, which put taps too high.)
     */
    @SuppressWarnings("deprecation")
    static int[] screenSize(android.content.Context c) {
        android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
        try {
            android.view.WindowManager wm = (android.view.WindowManager) c.getSystemService(android.content.Context.WINDOW_SERVICE);
            wm.getDefaultDisplay().getRealMetrics(dm);
        } catch (Exception ex) { ErrorLog.ignored("ScreenGestures.screenSize", ex); }
        if (dm.widthPixels <= 0 || dm.heightPixels <= 0) dm = c.getResources().getDisplayMetrics();
        return new int[] {dm.widthPixels, dm.heightPixels};
    }

    /** Two-finger pinch in the middle of the app: zoom in (fingers apart) or out (together). */
    static boolean zoom(boolean in) {
        WhatsAppSender s = WhatsAppSender.instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null) return false;
        Rect r = new Rect(); root.getBoundsInScreen(r);
        float cx = r.centerX(), cy = r.centerY(), near = Math.min(r.width(), r.height()) * 0.08f, far = Math.min(r.width(), r.height()) * 0.35f;
        float a = in ? near : far, b = in ? far : near;
        Path p1 = new Path(); p1.moveTo(cx - a, cy - a); p1.lineTo(cx - b, cy - b);
        Path p2 = new Path(); p2.moveTo(cx + a, cy + a); p2.lineTo(cx + b, cy + b);
        return s.dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p1, 0, 400)).addStroke(new GestureDescription.StrokeDescription(p2, 0, 400)).build(), null, null);
    }

    /** Presses the keyboard's Enter/Search/Go key in the focused text box. */
    static boolean pressEnterKey() {
        WhatsAppSender s = WhatsAppSender.instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null) return false;
        AccessibilityNodeInfo box = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (box == null || !box.isEditable()) box = WhatsAppSender.firstEditable(root, 0);
        if (box == null || android.os.Build.VERSION.SDK_INT < 30) return false;
        return box.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId());
    }

    /** Closes the on-screen keyboard if it is showing (Back closes only the keyboard then). */
    static boolean hideKeyboard() {
        WhatsAppSender s = WhatsAppSender.instance;
        if (s == null) return false;
        try {
            for (android.view.accessibility.AccessibilityWindowInfo w : s.getWindows())
                if (w.getType() == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD) return s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
        } catch (Exception ex) { ErrorLog.ignored("WhatsAppSender.hideKeyboard", ex); }
        return false;
    }

    /** Types into the text box whose label/hint matches ("search", "message", "comment"); the focused/first box if none matches. */
    static String typeIn(String field, String text) {
        WhatsAppSender s = WhatsAppSender.instance;
        if (s == null) return "off";
        AccessibilityNodeInfo root = s.appRoot();
        if (root == null) return "blocked";
        String q = AppMatcher.norm(field);
        AccessibilityNodeInfo pick = pickBox(root, q);
        if (pick == null) {
            // "search bar" often is a button that opens the real box: tap it, then type.
            String hit = q.contains("search") ? WhatsAppSender.tap("search") : null;
            return hit == null ? "none" : "tapped";
        }
        if (pick.isPassword()) return "password";
        pick.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        return WhatsAppSender.setText(pick, text) ? "ok" : "failed";
    }

    /** The text box named like this (hint, label, id or text), else the focused one, else the first. Null if none. */
    static AccessibilityNodeInfo pickBox(AccessibilityNodeInfo root, String q) {
        List<AccessibilityNodeInfo> boxes = new ArrayList<>();
        collectEditable(root, boxes, 0);
        for (AccessibilityNodeInfo b : boxes) {
            String l = AppMatcher.norm((b.getHintText() == null ? "" : b.getHintText()) + " " + (b.getContentDescription() == null ? "" : b.getContentDescription())
                    + " " + (b.getViewIdResourceName() == null ? "" : b.getViewIdResourceName().replaceAll(".*/", "").replace('_', ' ')) + " " + (b.getText() == null ? "" : b.getText()));
            if (!q.isEmpty() && (" " + l + " ").contains(" " + q.split(" ")[0])) return b;
        }
        if (boxes.isEmpty()) return null;
        AccessibilityNodeInfo f = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        return f != null && f.isEditable() ? f : boxes.get(0);
    }

    /** "paste it in the search bar": the app pastes its own clipboard into that box. ok|password|none|failed|off|blocked. */
    static String pasteIn(String field) {
        WhatsAppSender s = WhatsAppSender.instance;
        if (s == null) return "off";
        AccessibilityNodeInfo root = s.appRoot();
        if (root == null) return "blocked";
        AccessibilityNodeInfo box = pickBox(root, AppMatcher.norm(field));
        if (box == null) return "none";
        if (box.isPassword()) return "password";
        box.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        CharSequence t = box.getText();
        int len = t == null || box.isShowingHintText() ? 0 : t.length();
        android.os.Bundle end = new android.os.Bundle(); // paste after what is already there
        end.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, len);
        end.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, len);
        box.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, end);
        return box.performAction(AccessibilityNodeInfo.ACTION_PASTE) ? "ok" : "failed";
    }

    /** Closes a popup, ad or dialog: its Close/Skip/Not now button when there is one, else Back. The button's words, "back", or null. */
    static String dismissPopup() {
        WhatsAppSender s = WhatsAppSender.instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null) return null;
        AccessibilityNodeInfo[] hit = {null};
        findCloseButton(root, hit, 0);
        if (hit[0] != null && WhatsAppSender.click(s, hit[0])) return WhatsAppSender.label(hit[0]);
        return s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) ? "back" : null;
    }

    static void findCloseButton(AccessibilityNodeInfo n, AccessibilityNodeInfo[] out, int depth) {
        if (n == null || depth > 40 || out[0] != null || !n.isVisibleToUser()) return;
        if ((n.isClickable() || n.getParent() != null && n.getParent().isClickable()) && ScreenControl.closeLabel(WhatsAppSender.label(n))) { out[0] = n; return; }
        for (int i = 0; i < n.getChildCount(); i++) findCloseButton(n.getChild(i), out, depth + 1);
    }

    static void collectEditable(AccessibilityNodeInfo n, List<AccessibilityNodeInfo> out, int depth) {
        if (n == null || depth > 40) return;
        if (n.isEditable() && n.isVisibleToUser()) out.add(n);
        for (int i = 0; i < n.getChildCount(); i++) collectEditable(n.getChild(i), out, depth + 1);
    }

    /** Every text shown in the app on screen (not in money or password apps; never password boxes). Empty if none. */
    static List<String> shownText() {
        WhatsAppSender s = WhatsAppSender.instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        List<String> texts = new ArrayList<>();
        if (root != null) collectAllText(root, texts, 0);
        return texts;
    }

    /**
     * Copies text shown on screen to the clipboard: "link", "number", "email", or words that appear in it.
     * Returns the copied text, or null. Never from password boxes; only in apps Jarvis may control.
     */
    static String copyShown(String what) {
        WhatsAppSender s = WhatsAppSender.instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null) return null;
        List<String> texts = new ArrayList<>();
        collectAllText(root, texts, 0);
        String hit = ScreenControl.pickText(texts, what);
        if (hit == null) return null;
        android.content.ClipboardManager cb = (android.content.ClipboardManager) s.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cb == null) return null;
        cb.setPrimaryClip(android.content.ClipData.newPlainText("KALKI", hit));
        lastCopied = hit;
        lastCopiedAt = android.os.SystemClock.elapsedRealtime();
        return hit;
    }

    /** What Jarvis copied last, kept in memory only, for a couple of minutes ("copy the link and send it to Ravi"). */
    private static String lastCopied;
    private static long lastCopiedAt;
    static final long COPY_FRESH_MS = 120_000;

    /**
     * For "send it to Ravi": the text Jarvis just copied (then it is sent, not a screenshot), "" when the words ask for
     * something copied but nothing is ("send the copied text to Ravi"), or null for the usual screenshot.
     */
    static String copiedFor(String heard) {
        String h = heard == null ? "" : heard.toLowerCase(java.util.Locale.ROOT);
        if (h.matches(".*\\b(?:screen|screenshot|screen shot|page|video|reel|short|clip|song|post|product|article|app)\\b.*")) return null;
        boolean asks = h.matches(".*\\b(?:copied|paste)\\b.*");
        return copiedText(asks, lastCopied, android.os.SystemClock.elapsedRealtime() - lastCopiedAt);
    }

    /** The text copied in the last 2 minutes, or null. */
    static String freshCopy() { return copiedText(false, lastCopied, android.os.SystemClock.elapsedRealtime() - lastCopiedAt); }

    private static final java.util.regex.Pattern CALL_IT = java.util.regex.Pattern.compile("^(?:it|that|this|(?:the copied|copied) (?:number|phone number|mobile number)|what i copied)$");
    private static final java.util.regex.Pattern USE_IT = java.util.regex.Pattern.compile("^(?:open |search |find |look up )?(?:it|that|this|what i copied|(?:the )?copied (?:text|link|address|word|words|name|thing)|the (?:link|address))$");

    /**
     * "copy the number and call it", "copy the address and open it in maps", "search the copied text": "it" is what
     * was just copied (in the last 2 minutes). Calls only a real phone number. The command itself when nothing fits.
     */
    static VoiceCommand useCopied(VoiceCommand c, String copied) {
        if (c == null || copied == null || copied.trim().isEmpty()) return c;
        String t = c.target == null ? "" : c.target.trim().toLowerCase(java.util.Locale.ROOT);
        String m = c.message == null ? "" : c.message.trim().toLowerCase(java.util.Locale.ROOT);
        if (c.type == VoiceCommand.Type.CALL && CALL_IT.matcher(t).matches()) {
            String digits = copied.replaceAll("[^0-9+]", "");
            return digits.replace("+", "").length() >= 6 && digits.length() <= 16 && copied.matches("[0-9+()\\-\\s.]+") ? new VoiceCommand(c.type, digits) : c;
        }
        if (c.type == VoiceCommand.Type.SEARCH && USE_IT.matcher(m).matches()) return new VoiceCommand(c.type, c.target, copied.trim());
        return c;
    }

    /** Pure part of copiedFor, for tests. */
    static String copiedText(boolean asksForCopy, String copied, long ageMs) {
        if (copied != null && ageMs >= 0 && ageMs < COPY_FRESH_MS) return copied;
        return asksForCopy ? "" : null;
    }

    static void collectAllText(AccessibilityNodeInfo n, List<String> out, int depth) {
        if (n == null || depth > 40) return;
        if (n.isVisibleToUser() && !n.isPassword()) {
            if (n.getText() != null && n.getText().length() > 0) out.add(n.getText().toString());
            else if (n.getContentDescription() != null && n.getContentDescription().length() > 0) out.add(n.getContentDescription().toString());
        }
        for (int i = 0; i < n.getChildCount(); i++) collectAllText(n.getChild(i), out, depth + 1);
    }

    /** True when a password box is in any app window on screen (then no screenshot leaves the phone). */
    static boolean passwordOnScreen() {
        WhatsAppSender s = WhatsAppSender.instance;
        if (s == null) return false;
        for (AccessibilityNodeInfo r : appRoots(s)) if (hasPassword(r, 0)) return true;
        return false;
    }

    /**
     * The window in front and every other app window on screen (split screen, a pop-up over another app). A screenshot
     * or a tap at a point covers all of them, not only the one appRoot() picked.
     */
    static List<AccessibilityNodeInfo> appRoots(WhatsAppSender s) {
        List<AccessibilityNodeInfo> out = new ArrayList<>();
        AccessibilityNodeInfo a = s.getRootInActiveWindow();
        if (a != null) out.add(a);
        try {
            for (android.view.accessibility.AccessibilityWindowInfo w : s.getWindows()) {
                if (w.getType() != android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                AccessibilityNodeInfo r = w.getRoot();
                if (r != null) out.add(r);
            }
        } catch (Exception ex) { ErrorLog.ignored("ScreenGestures.appRoots", ex); }
        return out;
    }

    /** True when a money or password app (or such a website) is anywhere on screen, in front or beside the app Jarvis controls. */
    static boolean offLimitsOnScreen(WhatsAppSender s) {
        List<CharSequence> pkgs = new ArrayList<>();
        List<AccessibilityNodeInfo> roots = appRoots(s);
        for (AccessibilityNodeInfo r : roots) pkgs.add(r.getPackageName());
        return anyBlocked(pkgs, WhatsAppSender::blocked) || WebGuard.anyOffLimits(roots); // or a bank/payment website in a browser
    }

    /** True when any of these packages is off-limits (blocked = WhatsAppSender.blocked; an unknown package counts). Pure. */
    static boolean anyBlocked(List<? extends CharSequence> pkgs, java.util.function.Predicate<CharSequence> blocked) {
        for (CharSequence p : pkgs) if (blocked.test(p)) return true;
        return false;
    }

    /** True when a screenshot may be taken now: something Jarvis controls is shown, and no money/password app or password box. */
    static boolean shotAllowed(WhatsAppSender s) {
        return s != null && s.appRoot() != null && !offLimitsOnScreen(s) && !passwordOnScreen();
    }

    static boolean hasPassword(AccessibilityNodeInfo n, int depth) {
        if (n == null || depth > 40) return false;
        if (n.isPassword()) return true;
        for (int i = 0; i < n.getChildCount(); i++) if (hasPassword(n.getChild(i), depth + 1)) return true;
        return false;
    }

    /**
     * A small JPEG of the screen for Gemini to look at (Android 11+). Calls done with null when not possible:
     * older Android, Jarvis control off, a money/password app, or a password box on screen.
     */
    static void screenshot(java.util.function.Consumer<byte[]> done) { capture(done, 540, 60, null); }

    /** The same small screenshot with each element's number drawn on it (ScreenMarks); marks are screen bounds. */
    static void screenshot(List<android.graphics.Rect> marks, java.util.function.Consumer<byte[]> done) { capture(done, 540, 60, marks); }

    /** A full-size, clear screenshot for sending to someone. Same rules: never money or password apps, never a password box. */
    static void screenshotFull(java.util.function.Consumer<byte[]> done) { capture(done, 0, 88, null); }

    /**
     * width 0 = keep the screen's size (long side capped at ShotWork.MAX_FULL_SIDE). The copy, scaling, marks and
     * JPEG compression run on ShotWork's background thread; done is always called back on the main thread.
     */
    static void capture(java.util.function.Consumer<byte[]> done, int width, int quality, List<android.graphics.Rect> marks) {
        WhatsAppSender s = WhatsAppSender.instance;
        if (android.os.Build.VERSION.SDK_INT < 30 || !shotAllowed(s)) { done.accept(null); return; }
        LiveCaption.outOf(() -> shoot(s, done, width, quality, marks));
    }

    private static void shoot(WhatsAppSender s, java.util.function.Consumer<byte[]> done, int width, int quality, List<android.graphics.Rect> marks) {
        final java.util.concurrent.Executor main = s.getMainExecutor();
        try {
            s.takeScreenshot(android.view.Display.DEFAULT_DISPLAY, ShotWork.executor(), new AccessibilityService.TakeScreenshotCallback() {
                @Override public void onSuccess(AccessibilityService.ScreenshotResult r) {
                    byte[] jpeg;
                    try { jpeg = toJpeg(r, width, quality, marks); } catch (Throwable t) { jpeg = null; ErrorLog.ignored("ScreenGestures.capture", t); } // out of memory: still answer
                    final byte[] shot = jpeg;
                    // The screen may have changed while the picture was made: a money app or password box now on screen keeps it here.
                    main.execute(() -> done.accept(ShotWork.deliver(shot, () -> shotAllowed(WhatsAppSender.instance))));
                }
                @Override public void onFailure(int errorCode) { main.execute(() -> done.accept(null)); }
            });
        } catch (Exception e) { done.accept(null); }
    }

    /** The screenshot as a JPEG, or null. Runs on ShotWork's thread; always frees the screen buffer. */
    private static byte[] toJpeg(AccessibilityService.ScreenshotResult r, int width, int quality, List<android.graphics.Rect> marks) {
        android.hardware.HardwareBuffer hb = r.getHardwareBuffer();
        try {
            android.graphics.Bitmap hw = android.graphics.Bitmap.wrapHardwareBuffer(hb, r.getColorSpace());
            if (hw == null) return null;
            android.graphics.Bitmap soft = hw.copy(android.graphics.Bitmap.Config.ARGB_8888, false);
            hw.recycle();
            if (soft == null) return null;
            int[] size = ShotWork.scaledSize(soft.getWidth(), soft.getHeight(), width, width <= 0 ? ShotWork.MAX_FULL_SIDE : 0);
            android.graphics.Bitmap small = size[0] == soft.getWidth() && size[1] == soft.getHeight() ? soft
                    : android.graphics.Bitmap.createScaledBitmap(soft, size[0], size[1], true);
            android.graphics.Bitmap marked = ScreenMarks.draw(small, marks, (float) small.getWidth() / soft.getWidth());
            byte[] jpeg = ShotWork.jpeg(marked, quality);
            if (marked != small) marked.recycle();
            if (small != soft) small.recycle();
            soft.recycle();
            return jpeg;
        } catch (Exception | OutOfMemoryError ex) {
            ErrorLog.ignored("WhatsAppSender.capture", ex);
            return null;
        } finally {
            try { hb.close(); } catch (Exception ex) { ErrorLog.ignored("WhatsAppSender.capture.close", ex); }
        }
    }
}
