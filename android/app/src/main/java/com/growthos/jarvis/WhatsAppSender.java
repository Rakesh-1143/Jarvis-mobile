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
    static final Handler main = new Handler(Looper.getMainLooper());
    private static final Runnable expire = () -> {
        if (pendingText != null) { giveUp(); WakeWordService.announce("Boss, I couldn't press send. Please tap it."); }
    };
    /** Told once whether Send was pressed (true) or not (false), for a scheduled message. */
    private static volatile java.util.function.Consumer<Boolean> pendingDone;

    private static void done(boolean sent) {
        java.util.function.Consumer<Boolean> d = pendingDone;
        pendingDone = null;
        if (d != null) main.post(() -> d.accept(sent));
    }

    static final String YOUTUBE = "com.google.android.youtube";
    static volatile WhatsAppSender instance;

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        contentEvents = false;
        updateEvents();
        ScreenAgent.attach();
        // Switched back on: remove the "turned off for your payment app" note.
        try { ((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(PAY_NOTIFICATION_ID); } catch (Exception ex) { ErrorLog.ignored("WhatsAppSender.onServiceConnected", ex); }
        // Android restarted Jarvis in the middle of sending a scheduled WhatsApp message: carry on (or say it wasn't sent).
        Context app = getApplicationContext();
        main.post(() -> ScheduledSender.resume(app));
    }
    @Override public boolean onUnbind(android.content.Intent i) { if (instance == this) { ScreenAgent.detach(); instance = null; } return super.onUnbind(i); }
    @Override public void onDestroy() { if (instance == this) { ScreenAgent.detach(); instance = null; } super.onDestroy(); }

    /** Money apps Jarvis never touches (banking, UPI, wallets, trading). MoneyApps knows the ones these words miss. */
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

    static boolean payApp(CharSequence pkg) { return pkg != null && pkg.length() > 0 && (PAY_APP.matcher(pkg).matches() || MoneyApps.bank(pkg.toString(), MoneyApps.nameOf(pkg.toString()))); }

    private static final String PAY_CHANNEL = "jarvis_control";
    private static final String CONTROL_PREFS = "jarvis_control", KEY_PAY_OFF_AT = "pay_off_at";

    /** How long ago Jarvis control switched itself off for a payment app, or -1 if it never did. */
    static long payOffAgo(Context c) {
        long at = c.getSharedPreferences(CONTROL_PREFS, Context.MODE_PRIVATE).getLong(KEY_PAY_OFF_AT, 0L);
        return at <= 0 ? -1 : System.currentTimeMillis() - at;
    }
    private static final int PAY_NOTIFICATION_ID = 4107;

    /** A payment app came to the front: stop all pending actions and switch Jarvis control off. */
    private void payAppOpened(CharSequence pkg) {
        getSharedPreferences(CONTROL_PREFS, MODE_PRIVATE).edit().putLong(KEY_PAY_OFF_AT, System.currentTimeMillis()).apply();
        giveUp();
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

    static boolean blocked(CharSequence pkg) { return pkg == null || BLOCKED.matcher(pkg).matches() || payApp(pkg) || MoneyApps.money(pkg.toString(), MoneyApps.nameOf(pkg.toString())); }

    private static boolean allowedPkg(CharSequence p) {
        return p != null && !blocked(p) && !"com.android.systemui".contentEquals(p);
    }

    /**
     * Root of the WhatsApp/YouTube window on screen. Looks at the active window first, then at all
     * app windows (the active one can be the keyboard or a system bar). Null if neither app is on screen.
     */
    AccessibilityNodeInfo appRoot() {
        // Jarvis's own windows (assistant overlay, setup screen) come last, so "scroll" and
        // "search" act on the app the user is looking at, not on Jarvis.
        String self = getPackageName();
        AccessibilityNodeInfo r = getRootInActiveWindow(), own = null;
        if (r != null && allowedPkg(r.getPackageName()) && !WebGuard.offLimits(r)) { if (!self.contentEquals(r.getPackageName())) return r; own = r; }
        try {
            for (android.view.accessibility.AccessibilityWindowInfo w : getWindows()) {
                if (w.getType() != android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                AccessibilityNodeInfo wr = w.getRoot();
                if (wr == null || !allowedPkg(wr.getPackageName()) || WebGuard.offLimits(wr)) continue; // a money app, or a bank/payment website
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

    /** True for a list that only moves left/right: a ViewPager (app tabs, photo pager) or a horizontal row. */
    static boolean sideways(AccessibilityNodeInfo n) {
        CharSequence cls = n.getClassName();
        if (cls != null && cls.toString().contains("ViewPager")) return true;
        AccessibilityNodeInfo.CollectionInfo ci = n.getCollectionInfo();
        if (ci != null && ci.getRowCount() == 1 && ci.getColumnCount() > 1) return true;
        boolean side = false, upDown = false;
        try {
            for (AccessibilityNodeInfo.AccessibilityAction a : n.getActionList()) {
                int id = a.getId();
                if (id == android.R.id.accessibilityActionScrollLeft || id == android.R.id.accessibilityActionScrollRight) side = true;
                if (id == android.R.id.accessibilityActionScrollUp || id == android.R.id.accessibilityActionScrollDown) upDown = true;
                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    if (id == android.R.id.accessibilityActionPageLeft || id == android.R.id.accessibilityActionPageRight) side = true;
                    if (id == android.R.id.accessibilityActionPageUp || id == android.R.id.accessibilityActionPageDown) upDown = true;
                }
            }
        } catch (Exception ex) { ErrorLog.ignored("WhatsAppSender.sideways", ex); }
        return side && !upDown;
    }

    static AccessibilityNodeInfo biggestScrollable(AccessibilityNodeInfo n, int depth) {
        if (n == null || depth > 40) return null;
        AccessibilityNodeInfo best = null; int bestArea = 0;
        // Side-to-side pagers (WhatsApp's Chats/Updates/Communities/Calls tabs) are skipped: "scroll" must move
        // the list up/down, not switch tabs. Their children are still searched, so the chat list inside is found.
        if (n.isScrollable() && n.isVisibleToUser() && !sideways(n)) { Rect r = new Rect(); n.getBoundsInScreen(r); best = n; bestArea = r.width() * r.height(); }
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
        AccessibilityNodeInfo n = target(s, root, spoken);
        if (n == null) return null;
        String label = label(n);
        if (label.isEmpty()) label = AppMatcher.norm(spoken);
        if (n.isEditable()) n.performAction(AccessibilityNodeInfo.ACTION_FOCUS); // a tapped text box gets the typing focus
        return click(s, n) ? label : null;
    }

    /** The label "tap" would tap for these words, without tapping. Null if nothing matches. */
    static String peek(String spoken) {
        WhatsAppSender s = instance;
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        if (root == null) return null;
        AccessibilityNodeInfo n = target(s, root, spoken);
        if (n == null) return null;
        String l = label(n);
        return l.isEmpty() ? AppMatcher.norm(spoken) : l;
    }

    /**
     * What "tap X" means on this screen. Matches words or the icon's description ("Projects", "Code"), also when said
     * with a place ("Projects at the bottom"). Icons without words: "two lines"/"menu" (top-left), "three dots" (top-right),
     * "back arrow"; if the app gives the icon no usable name, the small button in that corner is used.
     */
    static AccessibilityNodeInfo target(WhatsAppSender s, AccessibilityNodeInfo root, String spoken) {
        String q = AppMatcher.norm(spoken);
        if (q.isEmpty()) return null;
        android.util.DisplayMetrics dm = s.getResources().getDisplayMetrics();
        float w = dm.widthPixels, h = dm.heightPixels;
        AccessibilityNodeInfo[] best = {null};
        int[] bestScore = {0};
        findLabel(root, new String[]{q}, "", w, h, best, bestScore, 0);
        if (bestScore[0] >= 100) return best[0];
        String[] wp = ScreenControl.place(q);
        String words = wp[0], place = wp[1];
        if (ScreenControl.textBox(words)) { // "click on the text area at the bottom": the typing box there (no words of its own)
            AccessibilityNodeInfo box = editableIn(root, place, w, h, 0, place.contains("bottom"));
            if (box != null) return box;
        }
        String[] icon = ScreenControl.icon(words);
        if (!place.isEmpty() || icon != null) {
            String[] qs;
            if (icon == null) qs = new String[]{words};
            else { qs = java.util.Arrays.copyOf(icon, icon.length); qs[qs.length - 1] = words; }
            AccessibilityNodeInfo[] b2 = {null};
            int[] s2 = {0};
            findLabel(root, qs, place, w, h, b2, s2, 0);
            if (b2[0] != null && s2[0] >= bestScore[0]) return b2[0];
            if (best[0] != null) return best[0];
            if (b2[0] != null) return b2[0];
            String corner = IconWords.fallbackCorner(icon, words, place); // "" = no safe guess by place
            if (!corner.isEmpty()) return cornerButton(root, corner, w, h);
        }
        return best[0];
    }

    static String label(AccessibilityNodeInfo n) {
        CharSequence t = n.getText() != null && n.getText().length() > 0 ? n.getText() : n.getContentDescription();
        return t == null ? "" : t.toString();
    }

    static void findLabel(AccessibilityNodeInfo n, String q, AccessibilityNodeInfo[] best, int[] bestScore, int depth) {
        findLabel(n, new String[]{q}, "", 0, 0, best, bestScore, depth);
    }

    /** Best match for any of the words qs, only inside the place ("" = anywhere). Text and description are both tried. */
    static void findLabel(AccessibilityNodeInfo n, String[] qs, String place, float w, float h, AccessibilityNodeInfo[] best, int[] bestScore, int depth) {
        if (n == null || depth > 40) return;
        if (n.isVisibleToUser() && !n.isPassword()) {
            String text = AppMatcher.norm(n.getText() == null ? "" : n.getText().toString());
            String desc = AppMatcher.norm(n.getContentDescription() == null ? "" : n.getContentDescription().toString());
            String id = n.getViewIdResourceName() == null ? "" : AppMatcher.norm(n.getViewIdResourceName().replaceAll(".*/", "").replace('_', ' '));
            boolean tappable = n.isClickable() || n.getParent() != null && n.getParent().isClickable();
            int sc = 0;
            for (String q : qs) {
                if (q == null || q.isEmpty()) continue;
                sc = Math.max(sc, ScreenControl.labelScore(text, q, tappable, false));
                sc = Math.max(sc, ScreenControl.labelScore(desc, q, tappable, false));
                if (text.isEmpty() && desc.isEmpty()) sc = Math.max(sc, ScreenControl.labelScore(id, q, tappable, true)); // an icon with no words: "send_button"
            }
            if (sc > bestScore[0] && !place.isEmpty()) {
                Rect r = new Rect(); n.getBoundsInScreen(r);
                if (!ScreenControl.inPlace(place, r.centerX(), r.centerY(), w, h)) sc = 0;
            }
            if (sc > bestScore[0]) { bestScore[0] = sc; best[0] = n; }
        }
        for (int i = 0; i < n.getChildCount(); i++) findLabel(n.getChild(i), qs, place, w, h, best, bestScore, depth + 1);
    }

    /** The small tappable button nearest that corner of the screen ("top-left" = the menu, "top-right" = three dots). Null if none. */
    static AccessibilityNodeInfo cornerButton(AccessibilityNodeInfo root, String corner, float w, float h) {
        List<AccessibilityNodeInfo> all = new ArrayList<>();
        collectButtons(root, all, w, h, 0);
        int[][] boxes = new int[all.size()][]; boolean[] iconOnly = new boolean[all.size()];
        for (int i = 0; i < all.size(); i++) {
            Rect r = new Rect(); all.get(i).getBoundsInScreen(r);
            boxes[i] = new int[]{r.left, r.top, r.right, r.bottom};
            iconOnly[i] = all.get(i).getText() == null || all.get(i).getText().length() == 0; // a picture, not a "Chats" tab
        }
        int i = IconWords.pickCorner(corner, boxes, iconOnly, w, h);
        return i < 0 ? null : all.get(i);
    }

    private static void collectButtons(AccessibilityNodeInfo n, List<AccessibilityNodeInfo> out, float w, float h, int depth) {
        if (n == null || depth > 40 || !n.isVisibleToUser()) return;
        if (n.isClickable() && !n.isEditable()) {
            Rect r = new Rect(); n.getBoundsInScreen(r);
            if (!r.isEmpty() && r.width() < w * 0.3f && r.height() < h * 0.12f) out.add(n); // icon-sized, not a whole bar or row
        }
        for (int i = 0; i < n.getChildCount(); i++) collectButtons(n.getChild(i), out, w, h, depth + 1);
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

    /** A visible text box (never a password box) inside the place; the lowest one when {@code last}. */
    private static AccessibilityNodeInfo editableIn(AccessibilityNodeInfo n, String place, float w, float h, int depth, boolean last) {
        if (n == null || depth > 40) return null;
        AccessibilityNodeInfo found = null;
        if (n.isEditable() && n.isVisibleToUser() && !n.isPassword()) {
            Rect r = new Rect(); n.getBoundsInScreen(r);
            if (ScreenControl.inPlace(place, r.centerX(), r.centerY(), w, h)) { if (!last) return n; found = n; }
        }
        for (int i = 0; i < n.getChildCount(); i++) { AccessibilityNodeInfo c = editableIn(n.getChild(i), place, w, h, depth + 1, last); if (c != null) { if (!last) return c; found = c; } }
        return found;
    }

    static AccessibilityNodeInfo firstEditable(AccessibilityNodeInfo n, int depth) {
        if (n == null || depth > 40) return null;
        if (n.isEditable() && n.isVisibleToUser()) return n;
        for (int i = 0; i < n.getChildCount(); i++) { AccessibilityNodeInfo r = firstEditable(n.getChild(i), depth + 1); if (r != null) return r; }
        return null;
    }

    /**
     * What is on screen, to say aloud: top to bottom by rows, a list row as one sentence, navigation bars and repeats
     * skipped, password/OTP boxes never read (ScreenReader). Null when no app Jarvis may read is on screen.
     */
    static String readScreen() {
        WhatsAppSender s = instance;
        if (s == null) return null;
        return ScreenReader.read(s.appRoot());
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
        if (!SearchHop.keepGoing(pkg0, pkg, tapped, AI_CHAT.matcher(pkg).matches())) { done.accept("none"); return; } // the app closed or changed (its search may open in another app: SearchHop)
        if (AI_CHAT.matcher(pkg).matches()) { askAi(s, root, query, done); return; }
        AccessibilityNodeInfo box = searchBox(root, SearchHop.focusedCounts(pkg0, pkg, tapped)); // in another app only a real search box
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

    static boolean setText(AccessibilityNodeInfo box, String text) {
        if (box.isPassword()) return false;
        box.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        box.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        android.os.Bundle b = new android.os.Bundle();
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        return box.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
    }

    /** Presses the keyboard's Search/Enter key on the box (Android 11+). Many apps already show results while typing. */
    static void pressEnter(AccessibilityNodeInfo box) {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            try { box.refresh(); box.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId()); } catch (Exception ex) { ErrorLog.ignored("WhatsAppSender.pressEnter", ex); }
        }
    }

    static boolean click(WhatsAppSender s, AccessibilityNodeInfo n) {
        AccessibilityNodeInfo t = n;
        while (t != null && !t.isClickable()) t = t.getParent();
        if (t != null && t.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        AccessibilityNodeInfo front = s.getRootInActiveWindow(); // a blind tap lands on whatever app is in front
        CharSequence nodePkg = n.getPackageName();
        boolean frontOff = front != null && blocked(front.getPackageName()) || ScreenGestures.offLimitsOnScreen(s); // in front, or beside it (split screen)
        if (!AgentRules.tapSafe(nodePkg != null && blocked(nodePkg), frontOff, s.appRoot() != null)) return false; // never over a money or password app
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
        CharSequence nodePkg = n.getPackageName(); // the blind hold below lands on whatever is there: same check as click()
        if (!AgentRules.tapSafe(nodePkg != null && blocked(nodePkg), ScreenGestures.offLimitsOnScreen(s), s.appRoot() != null)) return false;
        Rect r = new Rect(); n.getBoundsInScreen(r);
        if (r.isEmpty()) return false;
        Path p = new Path(); p.moveTo(r.centerX(), r.centerY());
        return s.dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 800)).build(), null, null);
    }

    /** The n-th row (1 = top) of the main list on screen: a chat, result, product, song or setting. Null if there are fewer. */
    private static AccessibilityNodeInfo nthRow(WhatsAppSender s, int n) {
        List<AccessibilityNodeInfo> rows = rows(s);
        return n < 1 || rows.size() < n ? null : rows.get(n - 1);
    }

    /** The rows of the main list on screen, top to bottom. */
    private static List<AccessibilityNodeInfo> rows(WhatsAppSender s) {
        AccessibilityNodeInfo root = s == null ? null : s.appRoot();
        List<AccessibilityNodeInfo> rows = new ArrayList<>();
        if (root == null) return rows;
        AccessibilityNodeInfo list = biggestScrollable(root, 0);
        float minH = 24 * s.getResources().getDisplayMetrics().density;
        collectRows(list != null ? list : root, rows, minH, 0);
        Collections.sort(rows, (a, b) -> { Rect ra = new Rect(), rb = new Rect(); a.getBoundsInScreen(ra); b.getBoundsInScreen(rb); return Math.abs(ra.top - rb.top) > minH / 2 ? ra.top - rb.top : ra.left - rb.left; });
        return rows;
    }

    /** All the words of each row on screen (top first, same numbering as {@link #tapNth}), like sender, time, subject of a mail. */
    static List<List<String>> rowTexts() {
        List<List<String>> out = new ArrayList<>();
        for (AccessibilityNodeInfo r : rows(instance)) {
            List<String> t = new ArrayList<>();
            collectText(r, t, 0);
            if (t.isEmpty() && r.getContentDescription() != null) t.add(r.getContentDescription().toString());
            out.add(t);
        }
        return out;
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









    // ---------- the screen like a person: tap anywhere, zoom, copy what is shown, enter, keyboard, screenshots ----------



















    // ---------- "clear all apps": the recent apps screen ----------

    private static final Pattern CLEAR_ALL = Pattern.compile("(?i)\\s*(?:clear|close|remove|dismiss)\\s+all(?:\\s+apps)?\\s*");

    /** Roots of every window on screen that may hold the recent apps (launcher or System UI), never a money app. */
    private List<AccessibilityNodeInfo> recentsRoots() {
        List<AccessibilityNodeInfo> out = new ArrayList<>();
        try {
            for (android.view.accessibility.AccessibilityWindowInfo w : getWindows()) {
                if (w.getType() != android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION
                        && w.getType() != android.view.accessibility.AccessibilityWindowInfo.TYPE_SYSTEM) continue;
                AccessibilityNodeInfo r = w.getRoot();
                if (r != null && !blocked(r.getPackageName()) && !getPackageName().contentEquals(r.getPackageName())) out.add(r);
            }
        } catch (Exception ex) { ErrorLog.ignored("WhatsAppSender.recentsRoots", ex); }
        AccessibilityNodeInfo a = getRootInActiveWindow();
        if (out.isEmpty() && a != null && !blocked(a.getPackageName())) out.add(a);
        return out;
    }

    /** Taps the "Clear all" button of the recent apps screen if it is on screen. True when tapped. */
    static boolean tapClearAll() {
        WhatsAppSender s = instance;
        if (s == null) return false;
        for (AccessibilityNodeInfo root : s.recentsRoots()) {
            AccessibilityNodeInfo b = findClearAll(root, 0);
            if (b == null) continue;
            AccessibilityNodeInfo t = b;
            while (t != null && !t.isClickable()) t = t.getParent();
            if (t != null && t.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
            Rect r = new Rect(); b.getBoundsInScreen(r);
            if (r.isEmpty()) continue;
            Path p = new Path(); p.moveTo(r.centerX(), r.centerY());
            if (s.dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 60)).build(), null, null)) return true;
        }
        return false;
    }

    private static AccessibilityNodeInfo findClearAll(AccessibilityNodeInfo n, int depth) {
        if (n == null || depth > 40) return null;
        CharSequence t = n.getText(), d = n.getContentDescription();
        String id = n.getViewIdResourceName();
        if (n.isVisibleToUser() && ((t != null && CLEAR_ALL.matcher(t).matches()) || (d != null && CLEAR_ALL.matcher(d).matches())
                || (id != null && id.matches("(?i).*[:/](?:clear_all|clear_all_button|clearall|clear_all_recents|btn_clear_all|close_all)")))) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = findClearAll(n.getChild(i), depth + 1);
            if (c != null) return c;
        }
        return null;
    }

    /** The biggest list of any kind (the recent apps row is a side-to-side one). */
    private static AccessibilityNodeInfo biggestAnyScrollable(AccessibilityNodeInfo n, int depth) {
        if (n == null || depth > 40) return null;
        AccessibilityNodeInfo best = null; int bestArea = 0;
        if (n.isScrollable() && n.isVisibleToUser()) { Rect r = new Rect(); n.getBoundsInScreen(r); best = n; bestArea = r.width() * r.height(); }
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = biggestAnyScrollable(n.getChild(i), depth + 1);
            if (c != null) { Rect r = new Rect(); c.getBoundsInScreen(r); int a = r.width() * r.height(); if (a > bestArea) { best = c; bestArea = a; } }
        }
        return best;
    }

    /**
     * Moves the recent apps row one step toward its end, where "Clear all" sits. forward = the list's own
     * "next" direction. False when it can't move that way any more. Never swipes up (that would close one app).
     */
    static boolean scrollRecents(boolean forward) {
        WhatsAppSender s = instance;
        if (s == null) return false;
        for (AccessibilityNodeInfo root : s.recentsRoots()) {
            AccessibilityNodeInfo list = biggestAnyScrollable(root, 0);
            if (list != null) return list.performAction(forward ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
        }
        // No list the helper can move: a side swipe across the middle of the screen.
        android.util.DisplayMetrics dm = s.getResources().getDisplayMetrics();
        float y = dm.heightPixels * 0.5f, a = dm.widthPixels * 0.2f, b = dm.widthPixels * 0.8f;
        Path p = new Path();
        p.moveTo(forward ? a : b, y);
        p.lineTo(forward ? b : a, y);
        return s.dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 250)).build(), null, null);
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
    static boolean contentEvents() { return contentEvents; } // ScreenSettle: events decide a wait only while these come
    static void updateEvents() {
        main.post(() -> {
            WhatsAppSender s = instance;
            if (s == null) return;
            boolean want = pendingText != null || pendingCall != null || ScreenSettle.watching();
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

    static void arm(String pkg, String text) { arm(pkg, text, null); }

    /** Like {@link #arm(String, String)}, and tells {@code result} whether Send was pressed (on the main thread). */
    static void arm(String pkg, String text, java.util.function.Consumer<Boolean> result) { arm(pkg, text, result, null); }

    /** Like above; Send is pressed only while {@code guard} holds for the screen (ChatSend: the confirmed chat is open). */
    static void arm(String pkg, String text, java.util.function.Consumer<Boolean> result, java.util.function.Predicate<AccessibilityNodeInfo> guard) {
        done(false); // an older wait that never finished
        pendingDone = result; pendingGuard = guard;
        pendingPkg = pkg; pendingText = text.trim(); deadline = SystemClock.elapsedRealtime() + WINDOW_MS;
        main.removeCallbacks(expire);
        main.postDelayed(expire, WINDOW_MS);
        updateEvents();
    }

    private static volatile java.util.function.Predicate<AccessibilityNodeInfo> pendingGuard;
    private static void disarm() { pendingText = null; pendingPkg = null; pendingGuard = null; main.removeCallbacks(expire); updateEvents(); }

    /** A scheduled message was cancelled while its chat was opening: don't press Send for it. True when that stopped it. */
    static boolean cancelArm(String text) {
        if (text == null || pendingText == null || !text.trim().equals(pendingText)) return false;
        pendingDone = null;
        disarm();
        return true;
    }

    /** True while Jarvis control is still waiting to press Send for these words. */
    static boolean armedFor(String text) { String t = pendingText; return t != null && text != null && text.trim().equals(t); }

    /** Stops waiting to press Send, and says so to whoever waits for the result. */
    private static void giveUp() { disarm(); done(false); }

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
        ScreenSettle.changed(e == null ? null : e.getPackageName()); // only a timestamp: the screen agent waits for these to stop
        // A scheduled message waits for the phone to be unlocked: the first screen after unlocking is the moment.
        if (ScheduledSender.waitingForUnlock && e != null && e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) ScheduledSender.checkUnlocked(getApplicationContext());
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
        if (SystemClock.elapsedRealtime() > deadline) { giveUp(); return; }
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        if (!typed(root, pkg, text)) return;
        java.util.function.Predicate<AccessibilityNodeInfo> guard = pendingGuard;
        if (guard != null && !guard.test(root)) return; // not the chat the owner confirmed: never press Send there
        AccessibilityNodeInfo send = first(root.findAccessibilityNodeInfosByViewId(pkg + ":id/send"));
        if (send == null) send = byDescription(root, "Send", 0);
        if (send == null) return;
        AccessibilityNodeInfo target = send;
        while (target != null && !target.isClickable()) target = target.getParent();
        if (target == null) return;
        disarm();
        boolean sent = target.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        if (sent) WakeWordService.announce("Message sent, Boss.");
        else WakeWordService.announce("Boss, I couldn't press send. Please tap it.");
        done(sent);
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

    /**
     * True when Android lets Jarvis control see key presses, needed for the Volume Down stop. After updating from an
     * older Jarvis, Android may only allow it once Jarvis control is turned off and on again.
     */
    static boolean keysAllowed() {
        WhatsAppSender s = instance;
        android.accessibilityservice.AccessibilityServiceInfo i = s == null ? null : s.getServiceInfo();
        return i != null && (i.getCapabilities() & android.accessibilityservice.AccessibilityServiceInfo.CAPABILITY_CAN_REQUEST_FILTER_KEY_EVENTS) != 0
                && (i.flags & android.accessibilityservice.AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS) != 0;
    }

    /** Two quick Volume Down presses stop a running screen job (VolumeStop). Keys are never swallowed or stored. */
    @Override protected boolean onKeyEvent(android.view.KeyEvent e) {
        if (e == null || e.getKeyCode() != android.view.KeyEvent.KEYCODE_VOLUME_DOWN || e.getAction() != android.view.KeyEvent.ACTION_DOWN
                || e.getRepeatCount() > 0 || !ScreenAgent.busy()) return false;
        if (VolumeStop.press(SystemClock.elapsedRealtime())) ScreenAgent.stopNow();
        return false; // the volume still goes down as usual
    }

    @Override public void onInterrupt() { }
}
