package com.growthos.jarvis;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import java.util.ArrayList;
import java.util.Collections;
import java.util.regex.Pattern;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.List;

/**
 * Jarvis's optional screen helper (Android accessibility), limited to WhatsApp and YouTube in
 * res/xml/whatsapp_sender.xml. It acts only when the user gives a voice command:
 *  - WhatsApp: taps Send once, only right after the user said "yes" to "Send it, Boss?".
 *  - YouTube: scrolls, or taps the n-th video on screen, when asked by voice.
 * Taps WhatsApp's Send button once, only right after the user said "yes" to "Send it, Boss?".
 * Android limits it to WhatsApp (see res/xml/whatsapp_sender.xml). It does nothing unless armed,
 * reads no other screens, and only taps Send when the typed text is exactly the confirmed message.
 * The user turns it on or off in Android Settings > Accessibility.
 */
public final class WhatsAppSender extends AccessibilityService {
    private static final long WINDOW_MS = 60_000L;
    private static volatile String pendingPkg, pendingText;
    private static volatile long deadline;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final Runnable expire = () -> {
        if (pendingText != null) { disarm(); WakeWordService.announce("Boss, I couldn't press send. Please tap it."); }
    };

    static final String YOUTUBE = "com.google.android.youtube";
    private static volatile WhatsAppSender instance;

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        contentEvents = false;
        updateEvents();
        ScreenAgent.attach();
        // Switched back on: remove the "turned off for your payment app" note.
        try { ((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(PAY_NOTIFICATION_ID); } catch (Exception ex) { ErrorLog.ignored("WhatsAppSender.onServiceConnected", ex); }
    }
    @Override public boolean onUnbind(android.content.Intent i) { if (instance == this) { ScreenAgent.detach(); instance = null; } return super.onUnbind(i); }
    @Override public void onDestroy() { if (instance == this) { ScreenAgent.detach(); instance = null; } super.onDestroy(); }

    /** Money apps Jarvis never touches (banking, UPI, wallets, trading). */
    private static final Pattern BLOCKED = Pattern.compile("(?i).*(bank|upi|paytm|phonepe|paisa|nbu\\.|wallet|mobikwik|dreamplug|freecharge|bhim|npci|sbi|hdfc|icici|axis|kotak|zerodha|groww|upstox|angelbroking|trading|finance|loan|insurance|authenticator|password|keepass|bitwarden|1password|lastpass|\\.pay\\b|pay$).*");

    /**
     * Payment and bank apps (UPI, wallets, banks). PhonePe, Paytm, Google Pay and bank apps refuse
     * to work, or show "turn off accessibility apps", while any non-Play-Store accessibility helper
     * is switched on. Ignoring their screens in code is not enough, because they check what is
     * switched on, not what Jarvis does. So when one of them opens, Jarvis control switches itself
     * off (see payAppOpened) and the user can switch it back on from a notification.
     */
    static final Pattern PAY_APP = Pattern.compile("(?i)("
            + "com\\.phonepe\\..*|net\\.one97\\.paytm.*|com\\.paytm\\..*|com\\.google\\.android\\.apps\\.nbu\\.paisa\\..*"
            + "|in\\.org\\.npci\\..*|.*\\bbhim\\b.*|com\\.dreamplug\\..*|com\\.mobikwik.*|com\\.freecharge\\..*|money\\.super\\..*|com\\.naviapp.*"
            + "|.*\\bupi\\b.*|.*bank.*|com\\.sbi\\..*|.*yono.*|.*hdfc.*|.*icici.*|com\\.axis\\..*|.*kotak.*|com\\.msf\\.kbank.*"
            + ")");

    static boolean payApp(CharSequence pkg) { return pkg != null && pkg.length() > 0 && PAY_APP.matcher(pkg).matches(); }

    private static final String PAY_CHANNEL = "jarvis_control";
    private static final int PAY_NOTIFICATION_ID = 4107;

    /** A payment app came to the front: stop all pending actions and switch Jarvis control off. */
    private void payAppOpened(CharSequence pkg) {
        disarm();
        pendingCall = null;
        updateEvents();
        try {
            android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.createNotificationChannel(new android.app.NotificationChannel(PAY_CHANNEL, "Jarvis control", android.app.NotificationManager.IMPORTANCE_DEFAULT));
                android.content.Intent open = new android.content.Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                android.app.PendingIntent pi = android.app.PendingIntent.getActivity(this, 0, open, android.app.PendingIntent.FLAG_IMMUTABLE | android.app.PendingIntent.FLAG_UPDATE_CURRENT);
                android.app.Notification n = new android.app.Notification.Builder(this, PAY_CHANNEL)
                        .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                        .setContentTitle("Jarvis control turned off for your payment app")
                        .setContentText("So UPI and bank apps work safely. After paying, tap here to turn it back on.")
                        .setStyle(new android.app.Notification.BigTextStyle().bigText("Payment apps like PhonePe, Paytm and Google Pay block payments while a screen helper is on, so Jarvis switched its control off. Your other Jarvis features still work. After paying, tap here and switch on \"Jarvis control\" again."))
                        .setContentIntent(pi)
                        .setAutoCancel(true)
                        .build();
                nm.notify(PAY_NOTIFICATION_ID, n);
            }
        } catch (Exception ex) { ErrorLog.ignored("WhatsAppSender.payAppOpened", ex); } // no notification permission: control still turns off
        disableSelf();
    }

    static boolean blocked(CharSequence pkg) { return pkg == null || BLOCKED.matcher(pkg).matches(); }

    private static boolean allowedPkg(CharSequence p) {
        return p != null && !blocked(p) && !"com.android.systemui".contentEquals(p);
    }

    /**
     * Root of the WhatsApp/YouTube window on screen. Looks at the active window first, then at all
     * app windows (the active one can be the keyboard or a system bar). Null if neither app is on screen.
     */
    private AccessibilityNodeInfo appRoot() {
        // Jarvis's own windows (assistant overlay, setup screen) come last, so "scroll" and
        // "search" act on the app the user is looking at, not on Jarvis.
        String self = getPackageName();
        AccessibilityNodeInfo r = getRootInActiveWindow(), own = null;
        if (r != null && allowedPkg(r.getPackageName())) { if (!self.contentEquals(r.getPackageName())) return r; own = r; }
        try {
            for (android.view.accessibility.AccessibilityWindowInfo w : getWindows()) {
                if (w.getType() != android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                AccessibilityNodeInfo wr = w.getRoot();
                if (wr == null || !allowedPkg(wr.getPackageName())) continue;
                if (!self.contentEquals(wr.getPackageName())) return wr;
                if (own == null) own = wr;
            }
        } catch (Exception ex) { ErrorLog.ignored("WhatsAppSender.appRoot", ex); }
        return own;
    }

    /** Package of the app on screen, if it is one this helper may control; else null. */
    static String foregroundApp() {
        WhatsAppSender s = instance;
        if (s == null) return null;
        AccessibilityNodeInfo root = s.appRoot();
        return root == null || root.getPackageName() == null ? null : root.getPackageName().toString();
    }

    /** For the setup report: what the helper sees (package names only). */
    static String describeScreen() {
        WhatsAppSender s = instance;
        if (s == null) return "helper not connected";
        AccessibilityNodeInfo a = s.getRootInActiveWindow();
        StringBuilder b = new StringBuilder("active=").append(a == null ? "none" : a.getPackageName()).append(" windows=");
        try {
            for (android.view.accessibility.AccessibilityWindowInfo w : s.getWindows()) {
                AccessibilityNodeInfo wr = w.getRoot();
                b.append(wr == null ? "?" : wr.getPackageName()).append('/').append(w.getType()).append(' ');
            }
        } catch (Exception e) { b.append("error"); }
        return b.toString().trim();
    }

    static boolean running() { return instance != null; }

    /** Scrolls the main list of the app on screen. */
    static boolean scroll(boolean down) {
        WhatsAppSender s = instance;
        if (s == null) return false;
        AccessibilityNodeInfo root = s.appRoot();
        if (root == null) return false;
        AccessibilityNodeInfo list = biggestScrollable(root, 0);
        if (list != null && list.performAction(down ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) return true;
        // Fallback: a finger swipe in the middle of the screen.
        Rect r = new Rect();
        root.getBoundsInScreen(r);
        Path p = new Path();
        float x = r.centerX(), top = r.top + r.height() * 0.3f, bottom = r.top + r.height() * 0.75f;
        p.moveTo(x, down ? bottom : top);
        p.lineTo(x, down ? top : bottom);
        return s.dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 300)).build(), null, null);
    }

    private static final Pattern VIDEO = Pattern.compile("(?is).*(play video|\\d[\\d.,]*\\s*[kmb]?\\s+views|\\d+\\s+(?:seconds?|minutes?|hours?)\\b.*go to channel).*");

    /** Taps the n-th video (1 = top) visible in YouTube. */
    static String playVideo(int n) {
        WhatsAppSender s = instance;
        if (s == null) return null;
        AccessibilityNodeInfo root = s.appRoot();
        if (root == null || !YOUTUBE.contentEquals(root.getPackageName())) return null;
        List<AccessibilityNodeInfo> found = new ArrayList<>();
        collectVideos(root, found, 0);
        if (found.isEmpty()) return null;
        Collections.sort(found, (a, b) -> { Rect ra = new Rect(), rb = new Rect(); a.getBoundsInScreen(ra); b.getBoundsInScreen(rb); return ra.top != rb.top ? ra.top - rb.top : ra.left - rb.left; });
        AccessibilityNodeInfo v = found.get(Math.min(n, found.size()) - 1);
        CharSequence d = v.getContentDescription();
        AccessibilityNodeInfo target = v;
        while (target != null && !target.isClickable()) target = target.getParent();
        boolean ok = target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        if (!ok) {
            Rect r = new Rect(); v.getBoundsInScreen(r);
            Path p = new Path(); p.moveTo(r.centerX(), r.centerY());
            ok = s.dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 60)).build(), null, null);
        }
        if (!ok) return null;
        String title = d == null ? "" : d.toString().split(" - |, ")[0].trim();
        return title.length() > 80 ? title.substring(0, 80) : title;
    }

    /** Number of YouTube videos visible now (for the self-test). -1 if YouTube is not on screen. */
    static int countVideos() {
        WhatsAppSender s = instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null || !YOUTUBE.contentEquals(root.getPackageName())) return -1;
        List<AccessibilityNodeInfo> found = new ArrayList<>();
        collectVideos(root, found, 0);
        return found.size();
    }

    private static void collectVideos(AccessibilityNodeInfo n, List<AccessibilityNodeInfo> out, int depth) {
        if (n == null || depth > 40) return;
        CharSequence d = n.getContentDescription();
        if (d != null && n.isVisibleToUser() && VIDEO.matcher(d).matches()) {
            Rect r = new Rect(); n.getBoundsInScreen(r);
            if (r.height() > 80) { out.add(n); return; }
        }
        for (int i = 0; i < n.getChildCount(); i++) collectVideos(n.getChild(i), out, depth + 1);
    }

    private static AccessibilityNodeInfo biggestScrollable(AccessibilityNodeInfo n, int depth) {
        if (n == null || depth > 40) return null;
        AccessibilityNodeInfo best = null; int bestArea = 0;
        if (n.isScrollable() && n.isVisibleToUser()) { Rect r = new Rect(); n.getBoundsInScreen(r); best = n; bestArea = r.width() * r.height(); }
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = biggestScrollable(n.getChild(i), depth + 1);
            if (c != null) { Rect r = new Rect(); c.getBoundsInScreen(r); int a = r.width() * r.height(); if (a > bestArea) { best = c; bestArea = a; } }
        }
        return best;
    }

    // ---------- any-screen control ----------

    /** Taps the visible item whose text or label best matches the spoken words. Returns its label or null. */
    static String tap(String spoken) {
        WhatsAppSender s = instance;
        if (s == null) return null;
        AccessibilityNodeInfo root = s.appRoot();
        if (root == null) return null;
        String q = AppMatcher.norm(spoken);
        AccessibilityNodeInfo[] best = {null};
        int[] bestScore = {0};
        findLabel(root, q, best, bestScore, 0);
        AccessibilityNodeInfo n = best[0];
        if (n == null) return null;
        String label = label(n);
        AccessibilityNodeInfo t = n;
        while (t != null && !t.isClickable()) t = t.getParent();
        if (t != null && t.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return label;
        Rect r = new Rect(); n.getBoundsInScreen(r);
        Path p = new Path(); p.moveTo(r.centerX(), r.centerY());
        return s.dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 60)).build(), null, null) ? label : null;
    }

    /** The label "tap" would tap for these words, without tapping. Null if nothing matches. */
    static String peek(String spoken) {
        WhatsAppSender s = instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null) return null;
        AccessibilityNodeInfo[] best = {null};
        int[] bestScore = {0};
        findLabel(root, AppMatcher.norm(spoken), best, bestScore, 0);
        return best[0] == null ? null : label(best[0]);
    }

    private static String label(AccessibilityNodeInfo n) {
        CharSequence t = n.getText() != null && n.getText().length() > 0 ? n.getText() : n.getContentDescription();
        return t == null ? "" : t.toString();
    }

    private static void findLabel(AccessibilityNodeInfo n, String q, AccessibilityNodeInfo[] best, int[] bestScore, int depth) {
        if (n == null || depth > 40) return;
        if (n.isVisibleToUser() && !n.isPassword()) {
            String l = AppMatcher.norm(label(n));
            boolean fromId = false;
            if (l.isEmpty() && n.getViewIdResourceName() != null) { // an icon with no words: "send_button" → "send button"
                l = AppMatcher.norm(n.getViewIdResourceName().replaceAll(".*/", "").replace('_', ' '));
                fromId = true;
            }
            boolean tappable = n.isClickable() || n.getParent() != null && n.getParent().isClickable();
            int sc = ScreenControl.labelScore(l, q, tappable, fromId);
            if (sc > bestScore[0]) { bestScore[0] = sc; best[0] = n; }
        }
        for (int i = 0; i < n.getChildCount(); i++) findLabel(n.getChild(i), q, best, bestScore, depth + 1);
    }

    /** Types into the focused text box (or the first one on screen). Never into password boxes. */
    static String type(String text) {
        WhatsAppSender s = instance;
        if (s == null) return "off";
        AccessibilityNodeInfo root = s.appRoot();
        if (root == null) return "blocked";
        AccessibilityNodeInfo box = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (box == null || !box.isEditable()) box = firstEditable(root, 0);
        if (box == null) return "none";
        if (box.isPassword()) return "password";
        CharSequence old = box.getText();
        String now = old == null || box.isShowingHintText() || old.length() == 0 ? text : old + " " + text;
        android.os.Bundle b = new android.os.Bundle();
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, now);
        box.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        return box.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b) ? "ok" : "failed";
    }

    private static AccessibilityNodeInfo firstEditable(AccessibilityNodeInfo n, int depth) {
        if (n == null || depth > 40) return null;
        if (n.isEditable() && n.isVisibleToUser()) return n;
        for (int i = 0; i < n.getChildCount(); i++) { AccessibilityNodeInfo r = firstEditable(n.getChild(i), depth + 1); if (r != null) return r; }
        return null;
    }

    /** Short spoken summary of the visible text on screen (no password boxes). */
    static String readScreen() {
        WhatsAppSender s = instance;
        if (s == null) return null;
        AccessibilityNodeInfo root = s.appRoot();
        if (root == null) return null;
        List<String> out = new ArrayList<>();
        collectText(root, out, 0);
        StringBuilder b = new StringBuilder();
        for (String t : out) { if (b.length() + t.length() > 600) break; b.append(t).append(". "); }
        return b.toString().trim();
    }

    private static void collectText(AccessibilityNodeInfo n, List<String> out, int depth) {
        if (n == null || depth > 40 || out.size() > 40) return;
        if (n.isVisibleToUser() && !n.isPassword() && n.getText() != null) {
            String t = n.getText().toString().trim();
            if (t.length() > 1 && !out.contains(t)) out.add(t);
        }
        for (int i = 0; i < n.getChildCount(); i++) collectText(n.getChild(i), out, depth + 1);
    }

    // ---------- search inside the app on screen ----------

    /** AI chat apps: "search X" there means ask the app X (type it and press send). */
    static final Pattern AI_CHAT = Pattern.compile("com\\.anthropic\\.claude|com\\.openai\\.chatgpt|com\\.google\\.android\\.apps\\.bard|ai\\.perplexity\\.app\\.android|com\\.microsoft\\.copilot|com\\.deepseek\\.chat");
    /** Apps that show results while typing and whose Enter key may ask Meta AI instead: don't press Enter there. */
    private static final Pattern LIVE_RESULTS = Pattern.compile("com\\.whatsapp(?:\\.w4b)?|com\\.instagram\\.android|com\\.facebook\\.(?:katana|orca)");
    private static final Pattern SEARCH_WORD = Pattern.compile("(?i).*\\bsearch.*");
    private static final long STEP_MS = 900L;
    private static final int MAX_STEPS = 4;

    /**
     * Searches inside the app on screen, like a person would: uses its search box, or taps its
     * search button / tab first and then types. In AI chat apps it types into the chat box and sends.
     * Never types into password boxes, never acts in money apps, and in other apps never presses
     * a chat's Send button. Calls done on the main thread with: "searched", "asked", "off",
     * "blocked" (no app it may control on screen) or "none" (no search found).
     */
    static void searchInApp(String query, java.util.function.Consumer<String> done) {
        main.post(() -> searchStep(query, 0, false, false, null, done));
    }

    private static void searchStep(String query, int step, boolean tapped, boolean wentBack, String pkg0, java.util.function.Consumer<String> done) {
        WhatsAppSender s = instance;
        if (s == null) { done.accept("off"); return; }
        AccessibilityNodeInfo root = s.appRoot();
        if (root == null || root.getPackageName() == null) { done.accept("blocked"); return; }
        String pkg = root.getPackageName().toString();
        if (pkg0 != null && !pkg0.equals(pkg)) { done.accept("none"); return; } // the app closed or changed
        if (AI_CHAT.matcher(pkg).matches()) { askAi(s, root, query, done); return; }
        AccessibilityNodeInfo box = searchBox(root, tapped);
        if (box != null) {
            boolean ok = setText(box, query);
            boolean enter = !LIVE_RESULTS.matcher(pkg).matches();
            if (ok) main.postDelayed(() -> { if (enter) pressEnter(box); done.accept("searched"); }, 350);
            else done.accept("none");
            return;
        }
        if (step + 1 < MAX_STEPS) {
            AccessibilityNodeInfo btn = searchButton(root);
            if (btn != null && click(s, btn)) { main.postDelayed(() -> searchStep(query, step + 1, true, wentBack, pkg, done), STEP_MS); return; }
            // Deep inside the app (for example inside a WhatsApp chat): go back once and look again.
            if (!wentBack && !tapped && s.performGlobalAction(GLOBAL_ACTION_BACK)) { main.postDelayed(() -> searchStep(query, step + 1, false, true, pkg, done), STEP_MS); return; }
        }
        done.accept("none");
    }

    /** A visible text box for searching. After tapping a search button, the focused text box counts too. */
    private static AccessibilityNodeInfo searchBox(AccessibilityNodeInfo root, boolean tapped) {
        AccessibilityNodeInfo f = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (f != null && f.isEditable() && !f.isPassword() && (tapped || isSearchy(f))) return f;
        AccessibilityNodeInfo[] out = {null};
        findEditable(root, out, 0);
        return out[0];
    }

    private static void findEditable(AccessibilityNodeInfo n, AccessibilityNodeInfo[] out, int depth) {
        if (n == null || depth > 40 || out[0] != null) return;
        if (n.isEditable() && n.isVisibleToUser() && !n.isPassword() && isSearchy(n)) { out[0] = n; return; }
        for (int i = 0; i < n.getChildCount(); i++) findEditable(n.getChild(i), out, depth + 1);
    }

    /** The best visible "Search" button, icon or tab (short labels first). */
    private static AccessibilityNodeInfo searchButton(AccessibilityNodeInfo root) {
        AccessibilityNodeInfo[] best = {null};
        int[] bestLen = {Integer.MAX_VALUE};
        findSearchButton(root, best, bestLen, 0);
        return best[0];
    }

    private static void findSearchButton(AccessibilityNodeInfo n, AccessibilityNodeInfo[] best, int[] bestLen, int depth) {
        if (n == null || depth > 40) return;
        if (n.isVisibleToUser() && !n.isEditable() && isSearchy(n)) {
            String l = label(n);
            int len = l.isEmpty() ? 30 : l.length(); // icon found only by its view id
            // "Web search" style switches are settings, not a search box.
            if (len <= 40 && !n.isCheckable() && len < bestLen[0]) { best[0] = n; bestLen[0] = len; }
        }
        for (int i = 0; i < n.getChildCount(); i++) findSearchButton(n.getChild(i), best, bestLen, depth + 1);
    }

    private static boolean isSearchy(AccessibilityNodeInfo n) {
        CharSequence id = n.getViewIdResourceName();
        CharSequence hint = android.os.Build.VERSION.SDK_INT >= 26 ? n.getHintText() : null;
        String l = label(n);
        return SEARCH_WORD.matcher(l).matches() || (hint != null && SEARCH_WORD.matcher(hint).matches())
                || (id != null && id.toString().replaceFirst("^.*:id/", "").toLowerCase(java.util.Locale.ROOT).contains("search"));
    }

    /** Claude, ChatGPT, Gemini...: type the question into the chat box and press send. */
    private static void askAi(WhatsAppSender s, AccessibilityNodeInfo root, String query, java.util.function.Consumer<String> done) {
        AccessibilityNodeInfo box = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (box == null || !box.isEditable()) box = firstEditable(root, 0);
        if (box == null || box.isPassword() || !setText(box, query)) { done.accept("none"); return; }
        final AccessibilityNodeInfo typed = box;
        main.postDelayed(() -> {
            AccessibilityNodeInfo r = s.appRoot();
            AccessibilityNodeInfo send = r == null ? null : bySendLabel(r, 0);
            if (send != null && click(s, send)) done.accept("asked");
            else { pressEnter(typed); done.accept("asked"); }
        }, 500);
    }

    private static final Pattern SEND_LABEL = Pattern.compile("(?i)send|send message|submit|send prompt");

    private static AccessibilityNodeInfo bySendLabel(AccessibilityNodeInfo n, int depth) {
        if (n == null || depth > 40) return null;
        if (n.isVisibleToUser() && n.isEnabled() && SEND_LABEL.matcher(label(n).trim()).matches()) return n;
        for (int i = 0; i < n.getChildCount(); i++) { AccessibilityNodeInfo r = bySendLabel(n.getChild(i), depth + 1); if (r != null) return r; }
        return null;
    }

    private static boolean setText(AccessibilityNodeInfo box, String text) {
        if (box.isPassword()) return false;
        box.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        box.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        android.os.Bundle b = new android.os.Bundle();
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        return box.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
    }

    /** Presses the keyboard's Search/Enter key on the box (Android 11+). Many apps already show results while typing. */
    private static void pressEnter(AccessibilityNodeInfo box) {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            try { box.refresh(); box.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId()); } catch (Exception ex) { ErrorLog.ignored("WhatsAppSender.pressEnter", ex); }
        }
    }

    private static boolean click(WhatsAppSender s, AccessibilityNodeInfo n) {
        AccessibilityNodeInfo t = n;
        while (t != null && !t.isClickable()) t = t.getParent();
        if (t != null && t.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        Rect r = new Rect(); n.getBoundsInScreen(r);
        if (r.isEmpty()) return false;
        Path p = new Path(); p.moveTo(r.centerX(), r.centerY());
        return s.dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 60)).build(), null, null);
    }

    // ---------- used by ScreenAgent ----------

    /** The running helper, or null when Jarvis control is off. */
    static WhatsAppSender service() { return instance; }

    /** Root of the app on screen that Jarvis may control (never money or password apps), or null. */
    static AccessibilityNodeInfo controlRoot() { WhatsAppSender s = instance; return s == null ? null : s.appRoot(); }

    static boolean clickNode(AccessibilityNodeInfo n) { WhatsAppSender s = instance; return s != null && n != null && click(s, n); }

    /** Press and hold (for example to select a chat or a message). */
    static boolean longPressNode(AccessibilityNodeInfo n) {
        WhatsAppSender s = instance;
        if (s == null || n == null) return false;
        AccessibilityNodeInfo t = n;
        while (t != null && !t.isLongClickable()) t = t.getParent();
        if (t != null && t.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)) return true;
        Rect r = new Rect(); n.getBoundsInScreen(r);
        if (r.isEmpty()) return false;
        Path p = new Path(); p.moveTo(r.centerX(), r.centerY());
        return s.dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 800)).build(), null, null);
    }

    /** The n-th row (1 = top) of the main list on screen: a chat, result, product, song or setting. Null if there are fewer. */
    private static AccessibilityNodeInfo nthRow(WhatsAppSender s, int n) {
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null || n < 1) return null;
        AccessibilityNodeInfo list = biggestScrollable(root, 0);
        List<AccessibilityNodeInfo> rows = new ArrayList<>();
        float minH = 24 * s.getResources().getDisplayMetrics().density;
        collectRows(list != null ? list : root, rows, minH, 0);
        if (rows.size() < n) return null;
        Collections.sort(rows, (a, b) -> { Rect ra = new Rect(), rb = new Rect(); a.getBoundsInScreen(ra); b.getBoundsInScreen(rb); return Math.abs(ra.top - rb.top) > minH / 2 ? ra.top - rb.top : ra.left - rb.left; });
        return rows.get(n - 1);
    }

    /** Outermost clickable items with some words in them (one per chat, result, product...). */
    private static void collectRows(AccessibilityNodeInfo n, List<AccessibilityNodeInfo> out, float minH, int depth) {
        if (n == null || depth > 30 || out.size() > 60 || !n.isVisibleToUser()) return;
        if (depth > 0 && n.isClickable()) {
            Rect r = new Rect(); n.getBoundsInScreen(r);
            if (r.height() >= minH && r.width() >= minH * 2 && !rowLabel(n).isEmpty()) { out.add(n); return; }
        }
        for (int i = 0; i < n.getChildCount(); i++) collectRows(n.getChild(i), out, minH, depth + 1);
    }

    private static String rowLabel(AccessibilityNodeInfo n) {
        List<String> t = new ArrayList<>();
        collectText(n, t, 0);
        String l = t.isEmpty() ? (n.getContentDescription() == null ? "" : n.getContentDescription().toString().trim()) : t.get(0);
        return l.length() > 60 ? l.substring(0, 60) : l;
    }

    /** What the n-th item says, without tapping it. */
    static String nthLabel(int n) { AccessibilityNodeInfo r = nthRow(instance, n); return r == null ? null : rowLabel(r); }

    /** Taps the n-th item of the list on screen. Its words, or null. */
    static String tapNth(int n) {
        WhatsAppSender s = instance;
        AccessibilityNodeInfo r = nthRow(s, n);
        return r != null && click(s, r) ? rowLabel(r) : null;
    }

    /** Scrolls the main list one page; false at its end (so "scroll to the top" and "scroll down to X" know when to stop). */
    static boolean scrollMain(boolean down) {
        WhatsAppSender s = instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null) return false;
        AccessibilityNodeInfo list = biggestScrollable(root, 0);
        if (list != null) return list.performAction(down ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
        return scroll(down);
    }

    /** Press and hold the item matching the words, or the middle of the app when no words. Its label, "" for the middle, or null. */
    static String longPress(String spoken) {
        WhatsAppSender s = instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null) return null;
        if (spoken == null || spoken.isEmpty()) {
            Rect r = new Rect(); root.getBoundsInScreen(r);
            Path p = new Path(); p.moveTo(r.centerX(), r.centerY());
            return s.dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 800)).build(), null, null) ? "" : null;
        }
        AccessibilityNodeInfo[] best = {null};
        int[] bestScore = {0};
        findLabel(root, AppMatcher.norm(spoken), best, bestScore, 0);
        return best[0] != null && longPressNode(best[0]) ? label(best[0]) : null;
    }

    /** Two quick taps on the matching item (or the middle: likes a post, zooms a photo or map). Its label, "" for the middle, or null. */
    static String doubleTap(String spoken) {
        WhatsAppSender s = instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null) return null;
        AccessibilityNodeInfo target = root;
        if (spoken != null && !spoken.isEmpty()) {
            AccessibilityNodeInfo[] best = {null};
            int[] bestScore = {0};
            findLabel(root, AppMatcher.norm(spoken), best, bestScore, 0);
            if (best[0] == null) return null;
            target = best[0];
        }
        Rect r = new Rect(); target.getBoundsInScreen(r);
        if (r.isEmpty()) return null;
        Path p1 = new Path(); p1.moveTo(r.centerX(), r.centerY());
        Path p2 = new Path(); p2.moveTo(r.centerX(), r.centerY());
        boolean ok = s.dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p1, 0, 40)).addStroke(new GestureDescription.StrokeDescription(p2, 140, 40)).build(), null, null);
        return ok ? (target == root ? "" : label(target)) : null;
    }

    /** Pull to refresh: back to the top of the list first, then a slow drag down from the upper part of the app. */
    static boolean pullToRefresh() {
        WhatsAppSender s = instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null) return false;
        AccessibilityNodeInfo list = biggestScrollable(root, 0);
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
        WhatsAppSender s = instance;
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
        if (n == null) return "up".equals(dir) ? scroll(false) : "left".equals(dir) || "right".equals(dir) ? swipe("left".equals(dir) ? "right" : "left") : scroll(true);
        AccessibilityNodeInfo t = n;
        while (t != null && !t.isScrollable()) t = t.getParent();
        if (t == null) return scrollNode(null, dir);
        boolean back = "up".equals(dir) || "left".equals(dir);
        return t.performAction(back ? AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD : AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) || scrollNode(null, dir);
    }

    /** Types into one text box (never a password box). Enter = also press the keyboard's Search/Go key. */
    static boolean typeInto(AccessibilityNodeInfo box, String text, boolean enter) {
        if (box == null || !box.isEditable() || box.isPassword() || !setText(box, text)) return false;
        if (enter) main.postDelayed(() -> pressEnter(box), 300);
        return true;
    }

    /**
     * Text box editing by voice: select_all, copy, cut, paste, clear. Works on the focused box (or the first one),
     * never on password boxes. Returns "ok", "none" (no text box), "password", "off" or "failed".
     */
    static String edit(String op) {
        WhatsAppSender s = instance;
        if (s == null) return "off";
        AccessibilityNodeInfo root = s.appRoot();
        if (root == null) return "none";
        AccessibilityNodeInfo box = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (box == null || !box.isEditable()) box = firstEditable(root, 0);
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
        WhatsAppSender s = instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null) return false;
        AccessibilityNodeInfo[] best = {null};
        int[] bestScore = {0};
        findLabel(root, AppMatcher.norm(appLabel), best, bestScore, 0);
        for (AccessibilityNodeInfo n = best[0]; n != null && bestScore[0] >= 60; n = n.getParent()) {
            for (AccessibilityNodeInfo.AccessibilityAction a : n.getActionList()) {
                CharSequence l = a.getLabel();
                if (l != null && l.toString().toLowerCase(java.util.Locale.ROOT).matches(".*\\b(dismiss|close|remove|clear)\\b.*")) return n.performAction(a.getId());
            }
            if (n.getParent() == root) break;
        }
        return false;
    }

    // ---------- the screen like a person: tap anywhere, zoom, copy what is shown, enter, keyboard, screenshots ----------

    /** Taps a point given in percent of the screen (for things with no label, seen in a screenshot). */
    static boolean tapAt(float xPct, float yPct) {
        WhatsAppSender s = instance;
        if (s == null || s.appRoot() == null) return false; // never in money or password apps
        android.util.DisplayMetrics dm = s.getResources().getDisplayMetrics();
        float x = Math.max(1, Math.min(dm.widthPixels - 1, dm.widthPixels * xPct / 100f)), y = Math.max(1, Math.min(dm.heightPixels - 1, dm.heightPixels * yPct / 100f));
        Path p = new Path(); p.moveTo(x, y);
        return s.dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 60)).build(), null, null);
    }

    /** Two-finger pinch in the middle of the app: zoom in (fingers apart) or out (together). */
    static boolean zoom(boolean in) {
        WhatsAppSender s = instance;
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
        WhatsAppSender s = instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null) return false;
        AccessibilityNodeInfo box = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (box == null || !box.isEditable()) box = firstEditable(root, 0);
        if (box == null || android.os.Build.VERSION.SDK_INT < 30) return false;
        return box.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId());
    }

    /** Closes the on-screen keyboard if it is showing (Back closes only the keyboard then). */
    static boolean hideKeyboard() {
        WhatsAppSender s = instance;
        if (s == null) return false;
        try {
            for (android.view.accessibility.AccessibilityWindowInfo w : s.getWindows())
                if (w.getType() == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD) return s.performGlobalAction(GLOBAL_ACTION_BACK);
        } catch (Exception ex) { ErrorLog.ignored("WhatsAppSender.hideKeyboard", ex); }
        return false;
    }

    /** Types into the text box whose label/hint matches ("search", "message", "comment"); the focused/first box if none matches. */
    static String typeIn(String field, String text) {
        WhatsAppSender s = instance;
        if (s == null) return "off";
        AccessibilityNodeInfo root = s.appRoot();
        if (root == null) return "blocked";
        String q = AppMatcher.norm(field);
        AccessibilityNodeInfo pick = pickBox(root, q);
        if (pick == null) {
            // "search bar" often is a button that opens the real box: tap it, then type.
            String hit = q.contains("search") ? tap("search") : null;
            return hit == null ? "none" : "tapped";
        }
        if (pick.isPassword()) return "password";
        pick.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        return setText(pick, text) ? "ok" : "failed";
    }

    /** The text box named like this (hint, label, id or text), else the focused one, else the first. Null if none. */
    private static AccessibilityNodeInfo pickBox(AccessibilityNodeInfo root, String q) {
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
        WhatsAppSender s = instance;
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
        WhatsAppSender s = instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null) return null;
        AccessibilityNodeInfo[] hit = {null};
        findCloseButton(root, hit, 0);
        if (hit[0] != null && click(s, hit[0])) return label(hit[0]);
        return s.performGlobalAction(GLOBAL_ACTION_BACK) ? "back" : null;
    }

    private static void findCloseButton(AccessibilityNodeInfo n, AccessibilityNodeInfo[] out, int depth) {
        if (n == null || depth > 40 || out[0] != null || !n.isVisibleToUser()) return;
        if ((n.isClickable() || n.getParent() != null && n.getParent().isClickable()) && ScreenControl.closeLabel(label(n))) { out[0] = n; return; }
        for (int i = 0; i < n.getChildCount(); i++) findCloseButton(n.getChild(i), out, depth + 1);
    }

    private static void collectEditable(AccessibilityNodeInfo n, List<AccessibilityNodeInfo> out, int depth) {
        if (n == null || depth > 40) return;
        if (n.isEditable() && n.isVisibleToUser()) out.add(n);
        for (int i = 0; i < n.getChildCount(); i++) collectEditable(n.getChild(i), out, depth + 1);
    }

    /** Every text shown in the app on screen (not in money or password apps; never password boxes). Empty if none. */
    static List<String> shownText() {
        WhatsAppSender s = instance;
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
        WhatsAppSender s = instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null) return null;
        List<String> texts = new ArrayList<>();
        collectAllText(root, texts, 0);
        String hit = ScreenControl.pickText(texts, what);
        if (hit == null) return null;
        android.content.ClipboardManager cb = (android.content.ClipboardManager) s.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cb == null) return null;
        cb.setPrimaryClip(android.content.ClipData.newPlainText("KALKI", hit));
        return hit;
    }

    private static void collectAllText(AccessibilityNodeInfo n, List<String> out, int depth) {
        if (n == null || depth > 40) return;
        if (n.isVisibleToUser() && !n.isPassword()) {
            if (n.getText() != null && n.getText().length() > 0) out.add(n.getText().toString());
            else if (n.getContentDescription() != null && n.getContentDescription().length() > 0) out.add(n.getContentDescription().toString());
        }
        for (int i = 0; i < n.getChildCount(); i++) collectAllText(n.getChild(i), out, depth + 1);
    }

    /** True when a password box is on screen (then no screenshot leaves the phone). */
    static boolean passwordOnScreen() {
        WhatsAppSender s = instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        return root != null && hasPassword(root, 0);
    }

    private static boolean hasPassword(AccessibilityNodeInfo n, int depth) {
        if (n == null || depth > 40) return false;
        if (n.isPassword()) return true;
        for (int i = 0; i < n.getChildCount(); i++) if (hasPassword(n.getChild(i), depth + 1)) return true;
        return false;
    }

    /**
     * A small JPEG of the screen for Gemini to look at (Android 11+). Calls done with null when not possible:
     * older Android, Jarvis control off, a money/password app, or a password box on screen.
     */
    static void screenshot(java.util.function.Consumer<byte[]> done) { capture(done, 540, 60); }

    /** A full-size, clear screenshot for sending to someone. Same rules: never money or password apps, never a password box. */
    static void screenshotFull(java.util.function.Consumer<byte[]> done) { capture(done, 0, 88); }

    /** width 0 = keep the screen's size. */
    private static void capture(java.util.function.Consumer<byte[]> done, int width, int quality) {
        WhatsAppSender s = instance;
        if (s == null || android.os.Build.VERSION.SDK_INT < 30 || s.appRoot() == null || passwordOnScreen()) { done.accept(null); return; }
        try {
            s.takeScreenshot(android.view.Display.DEFAULT_DISPLAY, s.getMainExecutor(), new TakeScreenshotCallback() {
                @Override public void onSuccess(ScreenshotResult r) {
                    byte[] jpeg = null;
                    try {
                        android.graphics.Bitmap hw = android.graphics.Bitmap.wrapHardwareBuffer(r.getHardwareBuffer(), r.getColorSpace());
                        if (hw != null) {
                            android.graphics.Bitmap soft = hw.copy(android.graphics.Bitmap.Config.ARGB_8888, false);
                            android.graphics.Bitmap small = width <= 0 || width >= soft.getWidth() ? soft
                                    : android.graphics.Bitmap.createScaledBitmap(soft, width, Math.round(soft.getHeight() * ((float) width / soft.getWidth())), true);
                            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                            small.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, out);
                            jpeg = out.toByteArray();
                            hw.recycle(); if (small != soft) small.recycle(); soft.recycle();
                        }
                        r.getHardwareBuffer().close();
                    } catch (Exception ex) { ErrorLog.ignored("WhatsAppSender.capture", ex); }
                    done.accept(jpeg);
                }
                @Override public void onFailure(int errorCode) { done.accept(null); }
            });
        } catch (Exception e) { done.accept(null); }
    }

    /** Home, recent apps, notifications. These work on any screen. */
    static boolean global(int action) {
        WhatsAppSender s = instance;
        return s != null && s.performGlobalAction(action);
    }

    /** Voice unlock: types the PIN on the lock screen's PIN pad. See PinTyper. */
    static void typeLockScreenPin(String pin, PinTyper.Done done) {
        WhatsAppSender s = instance;
        if (s == null) { done.result(PinTyper.ERROR); return; }
        PinTyper.type(s, pin, done);
    }

    static boolean back() {
        WhatsAppSender s = instance;
        return s != null && s.performGlobalAction(GLOBAL_ACTION_BACK);
    }

    private static volatile String pendingCall; // "Video call" or "Voice call"
    private static volatile long callDeadline;

    /** After the user said yes to "WhatsApp video call to X, Boss?": tap the call button once in that chat. */
    static void armCall(String pkg, boolean video) {
        pendingPkg = pkg; pendingCall = video ? "Video call" : "Voice call"; callDeadline = SystemClock.elapsedRealtime() + WINDOW_MS;
        updateEvents();
        main.removeCallbacks(callExpire);
        main.postDelayed(callExpire, WINDOW_MS + 6000);
    }

    private static final Runnable callExpire = () -> { pendingCall = null; updateEvents(); };

    /**
     * Speed: "screen content changed" events arrive many times a second in every app (scrolling,
     * typing, videos). Getting all of them slowed the whole phone, so they are only switched on
     * while a confirmed WhatsApp send or call is waiting. Otherwise only app/window changes come in.
     */
    private static volatile boolean contentEvents; // res/xml/whatsapp_sender.xml starts with window changes only
    static void updateEvents() {
        main.post(() -> {
            WhatsAppSender s = instance;
            if (s == null) return;
            boolean want = pendingText != null || pendingCall != null;
            if (want == contentEvents) return;
            try {
                android.accessibilityservice.AccessibilityServiceInfo info = s.getServiceInfo();
                if (info == null) return;
                info.eventTypes = want ? (AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED | AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) : AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
                s.setServiceInfo(info);
                contentEvents = want;
            } catch (Throwable ex) { ErrorLog.ignored("WhatsAppSender.updateEvents", ex); }
        });
    }

    /** Taps WhatsApp's call button, then the "Call" button of its confirmation box if one appears. */
    private boolean handleCall(AccessibilityNodeInfo root, String pkg) {
        String want = pendingCall;
        if (want == null) return false;
        if (SystemClock.elapsedRealtime() > callDeadline) { pendingCall = null; updateEvents(); return true; }
        if (want.startsWith("tapped")) {
            // WhatsApp may ask "Start voice call?" with a CALL button.
            for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByText("call")) {
                CharSequence t = n.getText();
                if (t != null && t.toString().trim().matches("(?i)call|start call|voice call|video call") && n.isClickable() && "android.widget.Button".contentEquals(n.getClassName() == null ? "" : n.getClassName())) {
                    n.performAction(AccessibilityNodeInfo.ACTION_CLICK); pendingCall = null; updateEvents(); return true;
                }
            }
            return true;
        }
        AccessibilityNodeInfo btn = byDescription(root, want, 0);
        if (btn == null) return true;
        AccessibilityNodeInfo t = btn;
        while (t != null && !t.isClickable()) t = t.getParent();
        if (t != null && t.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            pendingCall = "tapped " + want;
            main.postDelayed(() -> { if (pendingCall != null && pendingCall.startsWith("tapped")) { pendingCall = null; updateEvents(); } }, 5000);
        }
        return true;
    }

    static void arm(String pkg, String text) {
        pendingPkg = pkg; pendingText = text.trim(); deadline = SystemClock.elapsedRealtime() + WINDOW_MS;
        main.removeCallbacks(expire);
        main.postDelayed(expire, WINDOW_MS);
        updateEvents();
    }

    private static void disarm() { pendingText = null; pendingPkg = null; main.removeCallbacks(expire); updateEvents(); }

    /** Whether the user switched this on in Android accessibility settings. */
    static boolean isOn(Context c) {
        String on = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (on == null) return false;
        ComponentName me = new ComponentName(c, WhatsAppSender.class);
        for (String s : on.split(":")) {
            ComponentName cn = ComponentName.unflattenFromString(s);
            if (me.equals(cn)) return true;
        }
        return false;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e != null && e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) ScreenAgent.windowChanged(e.getPackageName(), e.getClassName());
        if (e != null && e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && payApp(e.getPackageName())) {
            payAppOpened(e.getPackageName());
            return;
        }
        if (pendingCall != null && pendingPkg != null && e != null && pendingPkg.contentEquals(e.getPackageName() == null ? "" : e.getPackageName())) {
            AccessibilityNodeInfo r = getRootInActiveWindow();
            if (r != null && handleCall(r, pendingPkg)) return;
        }
        String text = pendingText, pkg = pendingPkg;
        if (text == null || pkg == null || e == null || !pkg.contentEquals(e.getPackageName() == null ? "" : e.getPackageName())) return;
        if (SystemClock.elapsedRealtime() > deadline) { disarm(); return; }
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        if (!typed(root, pkg, text)) return;
        AccessibilityNodeInfo send = first(root.findAccessibilityNodeInfosByViewId(pkg + ":id/send"));
        if (send == null) send = byDescription(root, "Send", 0);
        if (send == null) return;
        AccessibilityNodeInfo target = send;
        while (target != null && !target.isClickable()) target = target.getParent();
        if (target == null) return;
        disarm();
        if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) WakeWordService.announce("Message sent, Boss.");
        else WakeWordService.announce("Boss, I couldn't press send. Please tap it.");
    }

    /** True when WhatsApp's message box holds exactly the confirmed message. */
    private static boolean typed(AccessibilityNodeInfo root, String pkg, String text) {
        AccessibilityNodeInfo entry = first(root.findAccessibilityNodeInfosByViewId(pkg + ":id/entry"));
        if (entry == null || entry.getText() == null) return false;
        return entry.getText().toString().trim().equals(text);
    }

    private static AccessibilityNodeInfo first(List<AccessibilityNodeInfo> l) { return l == null || l.isEmpty() ? null : l.get(0); }

    private static AccessibilityNodeInfo byDescription(AccessibilityNodeInfo n, String desc, int depth) {
        if (n == null || depth > 30) return null;
        if (n.getContentDescription() != null && desc.equalsIgnoreCase(n.getContentDescription().toString())) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo r = byDescription(n.getChild(i), desc, depth + 1);
            if (r != null) return r;
        }
        return null;
    }

    @Override public void onInterrupt() { }
}
