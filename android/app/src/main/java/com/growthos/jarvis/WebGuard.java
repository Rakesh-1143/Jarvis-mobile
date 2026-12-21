package com.growthos.jarvis;

import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads a browser window's address bar and form fields from the accessibility tree and asks WebSafe whether the page
 * is a money or password website (or a card / OTP / payment-password form). WhatsAppSender.appRoot() skips such a
 * window like a blocked app, so the agent can't tap or read there; ScreenGestures.offLimitsOnScreen() keeps
 * screenshots and blind taps away from it. Only browser windows are looked at; other apps cost nothing.
 */
final class WebGuard {
    private static final long MEMO_MS = 300, BAR_KEEP_MS = 120_000;
    private static final int MAX_NODES = 400, MAX_DEPTH = 40, MAX_WORDS = 4000;

    // The last answer for a window, for a moment (appRoot() is asked many times per step).
    private static int memoWindow = Integer.MIN_VALUE;
    private static String memoPkg;
    private static long memoAt;
    private static boolean memoOff;
    // Per browser: the address-bar id that worked, and the last address seen (the bar hides while a page scrolls).
    private static final Map<String, String> barId = new HashMap<>();
    private static final Map<String, String> lastBar = new HashMap<>();
    private static final Map<String, Long> lastBarAt = new HashMap<>();

    private WebGuard() { }

    /** True when this window is a browser showing a money or password website or a card/OTP/payment form. */
    static boolean offLimits(AccessibilityNodeInfo root) {
        if (root == null || !WebSafe.browser(root.getPackageName())) return false;
        String pkg = root.getPackageName().toString();
        long now = SystemClock.elapsedRealtime();
        int win = root.getWindowId();
        synchronized (WebGuard.class) {
            if (win == memoWindow && pkg.equals(memoPkg) && now - memoAt < MEMO_MS) return memoOff;
        }
        boolean off;
        try { off = check(root, pkg, now); } catch (Exception e) {
            ErrorLog.ignored("WebGuard.offLimits", e);
            return true; // couldn't read the page: stay on the safe side for this look only (not remembered, so the next look reads again)
        }
        synchronized (WebGuard.class) { memoWindow = win; memoPkg = pkg; memoAt = now; memoOff = off; }
        return off;
    }

    /** True when any of these windows is such a page. */
    static boolean anyOffLimits(List<AccessibilityNodeInfo> roots) {
        for (AccessibilityNodeInfo r : roots) if (offLimits(r)) return true;
        return false;
    }

    /** What to say when a screen step can't go on: WebSafe.STOP when a money or password website is on screen, else fallback. */
    static String why(String fallback) {
        WhatsAppSender s = WhatsAppSender.instance;
        try {
            if (s != null && anyOffLimits(ScreenGestures.appRoots(s))) return WebSafe.STOP;
        } catch (Exception e) { ErrorLog.ignored("WebGuard.why", e); }
        return fallback;
    }

    /** The last bar text this browser showed within BAR_KEEP_MS, or null. */
    private static String remembered(String pkg, long now) {
        synchronized (WebGuard.class) {
            Long at = lastBarAt.get(pkg);
            return at != null && now - at < BAR_KEEP_MS ? lastBar.get(pkg) : null;
        }
    }

    private static boolean check(AccessibilityNodeInfo root, String pkg, long now) {
        String bar = barText(root, pkg), old = null;
        if (bar != null) synchronized (WebGuard.class) { lastBar.put(pkg, bar); lastBarAt.put(pkg, now); }
        else old = remembered(pkg, now);
        if (bar != null ? WebSafe.offLimitsBar(bar) : WebSafe.offLimitsUnread(old)) return true; // no page walk needed
        Form f = new Form();
        form(root, f, false, 0);
        return WebSafe.offLimitsPage(bar, old, f.cardOrOtp, f.password, f.box, f.words.toString());
    }

    /** The address bar's text: the browser's own bar id first, then any bar-like view outside the page. Null if none. */
    private static String barText(AccessibilityNodeInfo root, String pkg) {
        String known;
        synchronized (WebGuard.class) { known = barId.get(pkg); }
        if (known != null) { String t = byId(root, pkg, known); if (t != null) return t; }
        for (String id : WebSafe.URL_BAR_IDS) {
            if (id.equals(known)) continue;
            String t = byId(root, pkg, id);
            if (t != null) { synchronized (WebGuard.class) { barId.put(pkg, id); } return t; }
        }
        return generic(root, new int[] {0}, 0);
    }

    private static String byId(AccessibilityNodeInfo root, String pkg, String id) {
        List<AccessibilityNodeInfo> l = root.findAccessibilityNodeInfosByViewId(pkg + ":id/" + id);
        if (l != null) for (AccessibilityNodeInfo n : l) { String t = str(n.getText()); if (!t.isEmpty()) return t; }
        return null;
    }

    private static String generic(AccessibilityNodeInfo n, int[] seen, int depth) {
        if (n == null || depth > MAX_DEPTH || ++seen[0] > MAX_NODES || page(n)) return null;
        if (WebSafe.urlBarId(n.getViewIdResourceName())) { String t = str(n.getText()); if (!t.isEmpty()) return t; }
        for (int i = 0; i < n.getChildCount(); i++) { String t = generic(n.getChild(i), seen, depth + 1); if (t != null) return t; }
        return null;
    }

    /** The web page itself (its own element ids must not be taken for the address bar). */
    private static boolean page(AccessibilityNodeInfo n) {
        String c = str(n.getClassName());
        return c.contains("WebView") || c.contains("GeckoView");
    }

    private static final class Form {
        boolean box, password, cardOrOtp;
        final StringBuilder words = new StringBuilder();
        int seen;
    }

    /** Walks the page: its words, and whether a text box asks for a card, an OTP, a bank PIN or a password. */
    private static void form(AccessibilityNodeInfo n, Form f, boolean inPage, int depth) {
        if (n == null || depth > MAX_DEPTH || ++f.seen > MAX_NODES || f.cardOrOtp || !n.isVisibleToUser()) return;
        boolean web = inPage || page(n);
        if (n.isEditable() || n.isPassword() || str(n.getClassName()).endsWith("EditText")) {
            if (web) { f.box = true; f.password |= n.isPassword(); } // the address bar is a box too, but not the page's
            CharSequence hint = android.os.Build.VERSION.SDK_INT >= 26 ? n.getHintText() : null;
            AccessibilityNodeInfo label = n.getLabeledBy();
            String fieldWords = str(hint) + " " + str(n.getContentDescription()) + " " + str(n.getViewIdResourceName())
                    + " " + (label == null ? "" : str(label.getText()));
            if (WebSafe.cardOrOtpField(fieldWords)) { f.cardOrOtp = true; return; }
        } else if (web && f.words.length() < MAX_WORDS) {
            String t = str(n.getText());
            if (t.isEmpty()) t = str(n.getContentDescription());
            if (!t.isEmpty()) f.words.append(t).append('\n');
        }
        for (int i = 0; i < n.getChildCount(); i++) form(n.getChild(i), f, web, depth + 1);
    }

    private static String str(CharSequence c) { return c == null ? "" : c.toString().trim(); }
}
